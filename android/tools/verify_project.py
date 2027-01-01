#!/usr/bin/env python3
"""Static sanity checks for the QuietShield Android project.

No Android SDK, Gradle or JVM is required: this walks the sources and verifies
the things that most often break an Android build by hand:

  * every res/... XML file parses
  * every R.<type>.<name> used in Kotlin exists in res/
  * every @type/name used in XML exists in res/
  * every android:name in the manifest maps to a real Kotlin class
  * every package declaration matches its directory
  * every in-project import resolves to a declared type
  * braces/parens/brackets balance outside strings and comments
  * no imports of scope-only extension functions (a classic Compose trap)

Usage:  python3 android/tools/verify_project.py [--verbose]
Exit code 0 means clean.
"""

from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

ROOT = Path(__file__).resolve().parents[1]          # android/
SRC = ROOT / "app" / "src" / "main"
JAVA = SRC / "java"
RES = SRC / "res"
MANIFEST = SRC / "AndroidManifest.xml"
TEST_SRC = ROOT / "app" / "src" / "test"
TEST_JAVA = TEST_SRC / "java"

PKG = "com.quietshield.app"

# Compose extension functions that only exist inside a specific scope.
SCOPE_ONLY_IMPORTS = {
    "androidx.compose.foundation.layout.weight",
    "androidx.compose.foundation.layout.align",
    "androidx.compose.foundation.layout.matchParentSize",
}


class Report:
    def __init__(self) -> None:
        self.errors: list[str] = []
        self.notes: list[str] = []

    def error(self, message: str) -> None:
        self.errors.append(message)

    def note(self, message: str) -> None:
        self.notes.append(message)

    def ok(self, message: str) -> None:
        self.notes.append("OK  " + message)


def strip_code(text: str) -> str:
    """Remove comments and string/char literals so delimiters can be counted."""
    out: list[str] = []
    i, n = 0, len(text)
    while i < n:
        ch = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if ch == "/" and nxt == "/":
            while i < n and text[i] != "\n":
                i += 1
        elif ch == "/" and nxt == "*":
            i += 2
            while i + 1 < n and not (text[i] == "*" and text[i + 1] == "/"):
                i += 1
            i += 2
        elif text.startswith('"""', i):
            i += 3
            while i < n and not text.startswith('"""', i):
                i += 1
            i += 3
        elif ch == '"':
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    i += 1
                    break
                i += 1
        elif ch == "'":
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == "'":
                    i += 1
                    break
                i += 1
        else:
            out.append(ch)
            i += 1
    return "".join(out)


def check_balance(path: Path, report: Report) -> None:
    text = strip_code(path.read_text(encoding="utf-8"))
    pairs = {")": "(", "]": "[", "}": "{"}
    stack: list[tuple[str, int]] = []
    line = 1
    for ch in text:
        if ch == "\n":
            line += 1
        elif ch in "([{":
            stack.append((ch, line))
        elif ch in ")]}":
            if not stack:
                report.error(f"{path.relative_to(ROOT)}:{line} unmatched '{ch}'")
                return
            opener, opened_at = stack.pop()
            if opener != pairs[ch]:
                report.error(
                    f"{path.relative_to(ROOT)}:{line} '{ch}' closes '{opener}' from line {opened_at}"
                )
                return
    if stack:
        opener, opened_at = stack[-1]
        report.error(f"{path.relative_to(ROOT)}: unclosed '{opener}' from line {opened_at}")


def collect_resources(report: Report) -> dict[str, set[str]]:
    """type -> declared names, e.g. {'string': {'app_name', ...}}."""
    index: dict[str, set[str]] = defaultdict(set)
    file_backed = {"layout", "drawable", "mipmap", "xml", "anim", "raw", "menu", "font"}

    for path in sorted(RES.rglob("*.xml")):
        rel = path.relative_to(RES)
        folder = rel.parts[0]
        stem = path.stem
        if folder.startswith("values"):
            try:
                tree = ET.parse(path)
            except ET.ParseError as exc:
                report.error(f"res/{rel}: XML parse error: {exc}")
                continue
            for child in tree.getroot():
                name = child.attrib.get("name")
                if not name:
                    continue
                index[child.tag].add(name)
                if child.tag == "item" and child.attrib.get("type"):
                    index[child.attrib["type"]].add(name)
        else:
            try:
                ET.parse(path)
            except ET.ParseError as exc:
                report.error(f"res/{rel}: XML parse error: {exc}")
                continue
            base = folder.split("-")[0]
            if base in file_backed:
                index[base].add(stem)
    return index


def collect_xml_refs() -> list[tuple[Path, str, str]]:
    refs: list[tuple[Path, str, str]] = []
    pattern = re.compile(r"@(?:string|color|drawable|mipmap|layout|xml|style|dimen|anim|menu|font|bool|integer)/([A-Za-z0-9_.]+)")
    for path in sorted(list(RES.rglob("*.xml")) + [MANIFEST]):
        text = path.read_text(encoding="utf-8")
        for match in pattern.finditer(text):
            refs.append((path, match.group(1).split("/")[0], match.group(0)))
    return refs


R_REF = re.compile(r"\bR\.(string|color|drawable|mipmap|layout|xml|style|dimen|bool|integer|id)\.([A-Za-z0-9_]+)")
# Types, plus top-level vals and functions (top-level declarations start at column 0,
# which is what makes this cheap and good enough).
TYPE_DECL = re.compile(
    r"^(?:@\w+\s*)*"
    r"(?:public\s+|internal\s+|private\s+|abstract\s+|open\s+|sealed\s+|const\s+|"
    r"data\s+|enum\s+|annotation\s+)*"
    r"(?:class|interface|object)\s+([A-Za-z0-9_]+)",
    re.MULTILINE,
)

TOP_LEVEL_DECL = re.compile(
    r"^(?:@\w+(?:\([^)]*\))?\s*)*"
    r"(?:public\s+|internal\s+|private\s+)?"
    r"(?:val|var|fun)\s+(?:<[^>]+>\s*)?(?:[A-Za-z0-9_.]+\.)?([A-Za-z0-9_]+)",
    re.MULTILINE,
)


def collect_kotlin() -> list[Path]:
    return sorted(list(JAVA.rglob("*.kt")) + list(TEST_JAVA.rglob("*.kt")))


def main() -> int:
    report = Report()
    if not MANIFEST.exists():
        print("FAIL: AndroidManifest.xml not found")
        return 1

    resources = collect_resources(report)

    kotlin_files = collect_kotlin()
    if not kotlin_files:
        report.error("no Kotlin sources found")

    declared_types: dict[str, Path] = {}
    declared_symbols: set[str] = set()
    for path in kotlin_files:
        text = path.read_text(encoding="utf-8")
        for name in TYPE_DECL.findall(text):
            declared_types.setdefault(name, path)
            declared_symbols.add(name)
        for name in TOP_LEVEL_DECL.findall(text):
            declared_symbols.add(name)

    # ---- package / directory agreement -----------------------------------
    for path in kotlin_files:
        text = path.read_text(encoding="utf-8")
        package_match = re.search(r"^package\s+([\w.]+)", text, re.MULTILINE)
        if not package_match:
            report.error(f"{path.relative_to(ROOT)}: missing package declaration")
            continue
        package = package_match.group(1)
        base = JAVA if JAVA in path.parents else TEST_JAVA
        expected = path.parent.relative_to(base).as_posix().replace("/", ".")
        if package != expected:
            report.error(
                f"{path.relative_to(ROOT)}: package '{package}' does not match directory '{expected}'"
            )

    # ---- R.* references ---------------------------------------------------
    for path in kotlin_files:
        text = path.read_text(encoding="utf-8")
        for kind, name in R_REF.findall(text):
            if kind == "id":
                continue  # ids are declared inline in layouts and code
            if name not in resources.get(kind, set()):
                report.error(f"{path.relative_to(ROOT)}: R.{kind}.{name} is not declared in res/")

    # ---- XML resource references -----------------------------------------
    for path, kind, raw in collect_xml_refs():
        if kind == "style" and raw.startswith("@style/Theme.") and "Theme.QuietShield" in raw:
            continue
        if kind in resources and raw.split("/", 1)[1] not in resources[kind]:
            report.error(f"{path.relative_to(ROOT)}: {raw} is not declared in res/")

    # ---- manifest components ---------------------------------------------
    manifest_text = MANIFEST.read_text(encoding="utf-8")
    try:
        tree = ET.parse(MANIFEST)
    except ET.ParseError as exc:
        report.error(f"AndroidManifest.xml: parse error: {exc}")
        return finish(report)
    for element in tree.getroot().iter():
        name = element.attrib.get(ANDROID_NS + "name", "")
        if name.startswith("."):
            full = PKG + name
            simple = full.rsplit(".", 1)[1]
            if simple not in declared_types:
                report.error(f"manifest references {full}, but no Kotlin class '{simple}' exists")
    for permission in ("READ_CONTACTS", "POST_NOTIFICATIONS", "READ_CALL_LOG"):
        declared = f"android.permission.{permission}" in manifest_text
        wanted = permission != "READ_CALL_LOG"
        if declared != wanted:
            report.error(f"manifest permission {permission}: expected declared={wanted}")

    # ---- imports ----------------------------------------------------------
    for path in kotlin_files:
        text = path.read_text(encoding="utf-8")
        for match in re.finditer(r"^import\s+([\w.]+)(?:\s+as\s+(\w+))?$", text, re.MULTILINE):
            fq = match.group(1)
            if fq in SCOPE_ONLY_IMPORTS:
                report.error(f"{path.relative_to(ROOT)}: '{fq}' is a scope extension, not importable")
                continue
            if not fq.startswith(PKG + "."):
                continue
            if fq == PKG + ".R":
                continue  # generated by the Android resource compiler
            simple = fq.rsplit(".", 1)[1]
            if simple not in declared_symbols:
                report.error(f"{path.relative_to(ROOT)}: import '{fq}' resolves to no declared symbol")

    # ---- sources referenced by the manifest exist -------------------------
    for required in (
        "QuietShieldApplication.kt",
        "MainActivity.kt",
        "service/QuietShieldScreeningService.kt",
        "engine/SpamEngine.kt",
        "data/CallLogStore.kt",
        "data/SettingsStore.kt",
    ):
        if not (JAVA / PKG.replace(".", "/") / required).exists():
            report.error(f"missing source file {required}")

    # ---- assets -----------------------------------------------------------
    asset = SRC / "assets" / "spam_db.json"
    if not asset.exists():
        report.error("assets/spam_db.json is missing")
    else:
        import json

        try:
            db = json.loads(asset.read_text(encoding="utf-8"))
            if not db.get("numbers") or not db.get("prefixes"):
                report.error("spam_db.json needs non-empty 'numbers' and 'prefixes'")
            else:
                report.ok(
                    f"spam_db.json: {len(db['numbers'])} numbers, {len(db['prefixes'])} prefixes"
                )
        except json.JSONDecodeError as exc:
            report.error(f"spam_db.json is not valid JSON: {exc}")

    # ---- brace balance ----------------------------------------------------
    for path in kotlin_files:
        check_balance(path, report)

    # ---- gradle wiring ----------------------------------------------------
    app_gradle = (ROOT / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    for needle in ("compose = true", "kotlinCompilerExtensionVersion", "minSdk = 29"):
        if needle not in app_gradle:
            report.error(f"app/build.gradle.kts is missing '{needle}'")

    # ---- Phase X ----------------------------------------------------------
    check_phase_x(report, kotlin_files)

    report.ok(f"{len(kotlin_files)} Kotlin files, {len(resources.get('string', set()))} strings")
    return finish(report)


# ---------------------------------------------------------------------------
# Phase X: Bolt Scraper line-type lookup
# ---------------------------------------------------------------------------

API_KEY_PATTERN = re.compile(r"bs_[A-Za-z0-9]{16,}")
TIMEOUT_CAP_MS = 1_000


def check_phase_x(report: Report, kotlin_files: list[Path]) -> None:
    """Guards the Phase X invariants that are easy to break by accident.

    The expensive failure mode here is a call that rings *late*, so the timeout
    cap, the fail-safe direction and the "key never enters the source tree"
    rule are all checked mechanically.
    """
    app_gradle = (ROOT / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    sources = {path: path.read_text(encoding="utf-8") for path in kotlin_files}

    def source(name: str) -> str | None:
        return next((text for path, text in sources.items() if path.name == name), None)

    # ---- 1. the key comes from local.properties, not from source ----------
    for needle in ("BOLTSCRAPER_API_KEY", "BOLTSCRAPER_ENDPOINT", "buildConfigField", "buildConfig = true"):
        if needle not in app_gradle:
            report.error(f"app/build.gradle.kts is missing '{needle}'")
    if "local.properties" not in app_gradle:
        report.error("app/build.gradle.kts does not read local.properties")

    everything = "\n".join([app_gradle, *(sources.values())])
    if "BuildConfig.BOLTSCRAPER_API_KEY" not in everything:
        report.error("no Kotlin source reads BuildConfig.BOLTSCRAPER_API_KEY")

    gitignore = (ROOT.parent / ".gitignore").read_text(encoding="utf-8")
    if "android/local.properties" not in gitignore:
        report.error(".gitignore must keep android/local.properties out of git")
    if not (ROOT / "local.properties.example").exists():
        report.error("android/local.properties.example is missing")

    for path, text in sources.items():
        if API_KEY_PATTERN.search(text):
            report.error(f"{path.relative_to(ROOT)} contains what looks like a real API key")
    if API_KEY_PATTERN.search(app_gradle):
        report.error("app/build.gradle.kts contains what looks like a real API key")

    # ---- 2. the timeout cap ----------------------------------------------
    client = source("BoltScraperClient.kt")
    if client is None:
        report.error("data/cloud/BoltScraperClient.kt is missing")
    else:
        match = re.search(r"const val TIMEOUT_MS\s*=\s*([0-9_]+)L", client)
        if match is None:
            report.error("BoltScraperClient.kt must declare 'const val TIMEOUT_MS'")
        else:
            timeout = int(match.group(1).replace("_", ""))
            if timeout > TIMEOUT_CAP_MS:
                report.error(
                    f"cloud timeout {timeout} ms exceeds the {TIMEOUT_CAP_MS} ms call-path cap"
                )
            else:
                report.ok(f"cloud lookup timeout capped at {timeout} ms")
        for call in ("connectTimeout", "readTimeout", "writeTimeout", "callTimeout"):
            if call not in client:
                report.error(f"BoltScraperClient.kt does not set {call}")
        if "retryOnConnectionFailure(false)" not in client:
            report.error("BoltScraperClient.kt must not retry: a retry doubles the call delay")

    # ---- 3. cache TTL and skeleton ---------------------------------------
    repo = source("CloudLookupRepository.kt")
    if repo is None:
        report.error("data/cloud/CloudLookupRepository.kt is missing")
    else:
        if not re.search(r"CACHE_TTL_MS\s*=\s*30L", repo):
            report.error("CloudLookupRepository.kt must keep the 30-day cache TTL")
        if "?: return null" not in repo:
            report.error("CloudLookupRepository.kt must fail safe (return null) on errors")

    dao = source("PhoneLookupDao.kt")
    if dao is None:
        report.error("data/local/PhoneLookupDao.kt is missing")
    elif "phone_lookup_cache" not in dao:
        report.error("PhoneLookupDao.kt must query the phone_lookup_cache table")

    # ---- 4. permissions ---------------------------------------------------
    manifest = MANIFEST.read_text(encoding="utf-8")
    if "android.permission.INTERNET" not in manifest:
        report.error("AndroidManifest.xml must declare INTERNET for the cloud lookup")

    # ---- 5. switch defaults ----------------------------------------------
    models = source("Models.kt") or ""
    for declaration in (
        "val cloudLookupEnabled: Boolean = true",
        "val blockVoipCalls: Boolean = true",
        "val blockTollFreeCalls: Boolean = false",
        "val blockInvalidNumbers: Boolean = true",
    ):
        if declaration not in models:
            report.error(f"Models.kt must declare '{declaration}'")

    # ---- 6. the switches actually persist --------------------------------
    settings_store = source("SettingsStore.kt") or ""
    for field in ("cloudLookupEnabled", "blockVoipCalls", "blockTollFreeCalls", "blockInvalidNumbers"):
        if settings_store.count(field) < 2:
            report.error(f"SettingsStore.kt does not both save and load '{field}'")

    # ---- 7. every enum value has a label and a branch --------------------
    labels = source("Labels.kt") or ""
    for enum_name in ("ReasonCode", "LineType"):
        block = re.search(rf"enum class {enum_name}\s*\{{(.*?)\}}", models if enum_name == "ReasonCode" else (source("LineType.kt") or ""), re.S)
        if block is None:
            report.error(f"cannot find 'enum class {enum_name}' to cross-check labels")
            continue
        body = re.sub(r"//.*", "", block.group(1))
        constants = [part.strip().split("(")[0].strip() for part in body.split(",")]
        for constant in filter(None, constants):
            if not constant.isidentifier():
                continue
            if f"{enum_name}.{constant} ->" not in (labels if enum_name == "LineType" else labels):
                report.error(f"Labels.kt has no label for {enum_name}.{constant}")

    # ---- 8. the service never blocks the screening thread on the network --
    service = source("QuietShieldScreeningService.kt") or ""
    if "withTimeoutOrNull" not in service:
        report.error("QuietShieldScreeningService.kt must bound the cloud step with a timeout")
    if "AtomicBoolean" not in service:
        report.error("QuietShieldScreeningService.kt must answer the call exactly once")


def finish(report: Report) -> int:
    if report.errors:
        print(f"FAILED with {len(report.errors)} problem(s):")
        for err in report.errors:
            print("  - " + err)
        return 1
    print("All static checks passed.")
    for note in report.notes:
        print("  " + note)
    return 0


if __name__ == "__main__":
    sys.exit(main())
