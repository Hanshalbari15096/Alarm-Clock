#!/usr/bin/env python3
"""Keeps the HTML prototype honest.

Three checks:
  1. the prototype's scoring weights match SpamEngine.kt exactly
  2. the prototype's bundled database matches app/src/main/assets/spam_db.json
  3. both <script> blocks are syntactically valid, and the prototype engine
     reproduces every vector in engine_vectors.json (needs `node`)

Usage:  python3 android/tools/check_prototype.py
"""

from __future__ import annotations

import json
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]          # android/
REPO = ROOT.parent
HTML = REPO / "prototype" / "index.html"
ENGINE_KT = ROOT / "app/src/main/java/com/quietshield/app/engine/SpamEngine.kt"
ASSET_DB = ROOT / "app/src/main/assets/spam_db.json"
VECTORS = ROOT / "tools" / "engine_vectors.json"

WEIGHT_NAMES = {
    "unknown": "W_UNKNOWN_CALLER",
    "verificationFailed": "W_VERIFICATION_FAILED",
    "verificationPassed": "W_VERIFICATION_PASSED",
    "neighbour": "W_NEIGHBOUR_SPOOF",
    "implausible": "W_IMPLAUSIBLE",
    "repeating": "W_REPEATING",
    "sequential": "W_SEQUENTIAL",
    "international": "W_INTERNATIONAL",
    "burst": "W_BURST",
    "repeatCaller": "W_REPEAT_CALLER",
}

problems: list[str] = []


def fail(message: str) -> None:
    problems.append(message)


def kotlin_int(source: str, name: str) -> int:
    match = re.search(rf"const val {name}\s*=\s*(-?\d+)", source)
    if not match:
        raise SystemExit(f"constant {name} not found in SpamEngine.kt")
    return int(match.group(1))


def main() -> int:
    if not HTML.exists():
        print("FAIL: prototype/index.html not found")
        return 1

    html = HTML.read_text(encoding="utf-8")
    engine_kt = ENGINE_KT.read_text(encoding="utf-8")

    engine_match = re.search(r"/\* ENGINE-START.*?\*/(.*?)/\* ENGINE-END \*/", html, re.DOTALL)
    if not engine_match:
        print("FAIL: ENGINE-START / ENGINE-END markers missing from prototype/index.html")
        return 1
    engine_js = engine_match.group(1)

    # ---- 1. weights -------------------------------------------------------
    js_weights = dict(
        (name, int(value))
        for name, value in re.findall(r"(\w+):\s*(-?\d+)\s*,?", engine_js.split("var THRESHOLDS")[0])
    )
    for js_name, kt_name in WEIGHT_NAMES.items():
        if js_name not in js_weights:
            fail(f"prototype is missing weight '{js_name}'")
            continue
        expected = kotlin_int(engine_kt, kt_name)
        if js_weights[js_name] != expected:
            fail(f"weight {js_name}: prototype {js_weights[js_name]} != SpamEngine {expected}")

    # ---- thresholds & prefix length ---------------------------------------
    for name in ("LOW", "BALANCED", "STRICT"):
        js_value = re.search(rf"{name}:\s*(\d+)", engine_js)
        if not js_value:
            fail(f"prototype is missing threshold {name}")
            continue
        if int(js_value.group(1)) != kotlin_int(engine_kt, name):
            fail(f"threshold {name}: prototype {js_value.group(1)} != SpamEngine {kotlin_int(engine_kt, name)}")

    prefix = re.search(r"NEIGHBOUR_PREFIX_LENGTH\s*=\s*(\d+)", engine_js)
    if not prefix or int(prefix.group(1)) != kotlin_int(engine_kt, "NEIGHBOUR_PREFIX_LENGTH"):
        fail("NEIGHBOUR_PREFIX_LENGTH differs between prototype and SpamEngine.kt")

    # ---- 2. database ------------------------------------------------------
    asset = json.loads(ASSET_DB.read_text(encoding="utf-8"))
    js_numbers = dict(
        (number, int(score))
        for number, score in re.findall(r'"(\d{10,13})":\s*\{\s*number:[^,]+,\s*score:\s*(\d+)', engine_js)
    )
    expected_numbers = {
        "".join(ch for ch in entry["number"] if ch.isdigit()): entry["score"]
        for entry in asset["numbers"]
    }
    if js_numbers != expected_numbers:
        fail(f"prototype database numbers differ from spam_db.json: {js_numbers} vs {expected_numbers}")

    for prefix_entry in asset["prefixes"]:
        if f'prefix: "{prefix_entry["prefix"]}"' not in engine_js:
            fail(f"prototype is missing database prefix {prefix_entry['prefix']}")

    # ---- 3. syntax + vectors ---------------------------------------------
    node = shutil.which("node")
    if node is None:
        print("note: node not available, skipping JavaScript execution checks")
    else:
        scripts = re.findall(r"<script>(.*?)</script>", html, re.DOTALL)
        for index, script in enumerate(scripts):
            with tempfile.NamedTemporaryFile("w", suffix=".js", delete=False) as handle:
                handle.write(script)
                path = handle.name
            result = subprocess.run([node, "--check", path], capture_output=True, text=True)
            if result.returncode != 0:
                fail(f"script block #{index + 1} has a syntax error: {result.stderr.strip().splitlines()[-1]}")
            Path(path).unlink(missing_ok=True)

        # Plain string (not an f-string): the JS uses template literals with braces.
        harness = engine_js + """
const vectors = require("__VECTORS_PATH__");
let failures = 0;
for (const c of vectors.cases) {
  const result = QuietShieldEngine.evaluate({
    number: c.number,
    isContact: !!c.isContact,
    verification: c.verification || "UNKNOWN",
    recentCalls: c.recentCalls || 0,
    withinQuietHours: !!c.withinQuietHours,
    ownNumber: c.ownNumber || "",
    settings: c.settings || {},
    blocklist: c.blocklist || [],
    allowlist: c.allowlist || []
  });
  const problems = [];
  if (result.verdict !== c.expected.verdict) problems.push("verdict " + result.verdict + " != " + c.expected.verdict);
  if (result.score !== c.expected.score) problems.push("score " + result.score + " != " + c.expected.score);
  for (const reason of (c.expected.reasons || [])) {
    if (!result.reasons.includes(reason)) problems.push("missing reason " + reason);
  }
  if (!!c.expected.warned !== !!result.warned) problems.push("warned " + result.warned + " != " + c.expected.warned);
  if (problems.length) { failures += 1; console.log("FAIL " + c.name + ": " + problems.join(", ")); }
}
console.log("PROTOTYPE_VECTOR_RESULT " + failures + "/" + vectors.cases.length);
"""
        harness = harness.replace("__VECTORS_PATH__", str(VECTORS))
        with tempfile.NamedTemporaryFile("w", suffix=".js", delete=False) as handle:
            handle.write(harness)
            harness_path = handle.name
        result = subprocess.run([node, harness_path], capture_output=True, text=True)
        Path(harness_path).unlink(missing_ok=True)

        out = result.stdout.strip()
        if result.returncode != 0:
            fail(f"prototype engine exited with an error: {result.stderr.strip()[:400]}")
        match = re.search(r"PROTOTYPE_VECTOR_RESULT (\d+)/(\d+)", out)
        if not match:
            fail(f"could not read vector results from the prototype engine: {out[-300:]}")
        elif match.group(1) != "0":
            fail(f"prototype engine disagrees with {match.group(1)} of {match.group(2)} vectors")
            for line in out.splitlines():
                if line.startswith("FAIL"):
                    print("  " + line)
        else:
            print(f"prototype engine matches all {match.group(2)} vectors")

    if problems:
        print(f"FAILED with {len(problems)} problem(s):")
        for problem in problems:
            print("  - " + problem)
        return 1

    print("Prototype matches SpamEngine.kt, spam_db.json and the decision vectors.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
