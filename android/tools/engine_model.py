#!/usr/bin/env python3
"""A Python mirror of SpamEngine.kt, used to validate the decision vectors.

The signal weights, thresholds and the neighbour-prefix length are read straight
out of the Kotlin source, so this model cannot silently drift from the code it is
checking. It is *not* a replacement for the JVM unit tests — it exists so the
expected scores in engine_vectors.json are derived from one authority instead of
being hand-guessed.
"""

from __future__ import annotations

import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]  # android/
ENGINE = ROOT / "app/src/main/java/com/quietshield/app/engine/SpamEngine.kt"
ASSET_DB = ROOT / "app/src/main/assets/spam_db.json"

DEFAULTS = {
    "protectionEnabled": True,
    "action": "HANG_UP",
    "threshold": 75,
    "filterHighRisk": True,
    "filterTelemarketer": True,
    "filterInternational": False,
    "alwaysAllowContacts": True,
    "quietHoursEnabled": False,
    "allowRepeatCallers": True,
}

HIGH_RISK = {"LOAN_SCAM", "FRAUD", "PHISHING"}
TELEMARKETING = {"TELEMARKETER", "ROBOCALL"}


def read_int(source: str, name: str) -> int:
    match = re.search(rf"const val {name}\s*=\s*(-?\d+)", source)
    if not match:
        raise SystemExit(f"could not find constant {name} in {ENGINE}")
    return int(match.group(1))


def load_weights() -> dict[str, int]:
    source = ENGINE.read_text(encoding="utf-8")
    return {
        "unknown": read_int(source, "W_UNKNOWN_CALLER"),
        "verification_failed": read_int(source, "W_VERIFICATION_FAILED"),
        "verification_passed": read_int(source, "W_VERIFICATION_PASSED"),
        "neighbour": read_int(source, "W_NEIGHBOUR_SPOOF"),
        "implausible": read_int(source, "W_IMPLAUSIBLE"),
        "repeating": read_int(source, "W_REPEATING"),
        "sequential": read_int(source, "W_SEQUENTIAL"),
        "international": read_int(source, "W_INTERNATIONAL"),
        "burst": read_int(source, "W_BURST"),
        "repeat_caller": read_int(source, "W_REPEAT_CALLER"),
        "neighbour_prefix_length": read_int(source, "NEIGHBOUR_PREFIX_LENGTH"),
    }


WEIGHTS = load_weights()


# --------------------------------------------------------------------------- #
# PhoneNumber.kt
# --------------------------------------------------------------------------- #
def digits(raw: str | None) -> str:
    return "".join(ch for ch in (raw or "") if ch.isdigit())


def national_significant(raw: str | None) -> str:
    d = digits(raw)
    return d[-10:] if len(d) > 10 else d


def country_code(raw: str | None) -> str:
    d = digits(raw)
    if len(d) <= 10:
        return ""
    return d[:-10].lstrip("0")


def matches(a: str | None, b: str | None) -> bool:
    da, db = digits(a), digits(b)
    if not da or not db:
        return False
    if da == db:
        return True
    na, nb = national_significant(da), national_significant(db)
    return len(na) >= 7 and na == nb


def shares_prefix(a: str | None, b: str | None, length: int) -> bool:
    na, nb = national_significant(a), national_significant(b)
    if len(na) < length + 3 or len(nb) < length + 3:
        return False
    return na[:length] == nb[:length]


def is_plausible(raw: str | None) -> bool:
    return 7 <= len(digits(raw)) <= 15


def longest_repeat_run(raw: str | None) -> int:
    best = run = 0
    previous = " "
    for ch in digits(raw):
        run = run + 1 if ch == previous else 1
        previous = ch
        best = max(best, run)
    return best


def has_sequence(raw: str | None, min_run: int = 6) -> bool:
    d = digits(raw)
    if len(d) < min_run:
        return False
    up = down = 1
    for index in range(1, len(d)):
        delta = int(d[index]) - int(d[index - 1])
        up = up + 1 if delta == 1 else 1
        down = down + 1 if delta == -1 else 1
        if up >= min_run or down >= min_run:
            return True
    return False


def is_international(caller: str | None, own: str | None) -> bool:
    caller_code, own_code = country_code(caller), country_code(own)
    if not caller_code or not own_code:
        return False
    return caller_code != own_code


# --------------------------------------------------------------------------- #
# SpamDatabaseIndex
# --------------------------------------------------------------------------- #
def load_database() -> tuple[dict[str, dict], list[dict]]:
    data = json.loads(ASSET_DB.read_text(encoding="utf-8"))
    numbers = {}
    for entry in data.get("numbers", []):
        key = digits(entry.get("number"))
        if key:
            numbers[key] = entry
    prefixes = sorted(
        (dict(entry, matchedPrefix=digits(entry.get("prefix")))
         for entry in data.get("prefixes", [])
         if digits(entry.get("prefix"))),
        key=lambda e: -len(e["matchedPrefix"]),
    )
    return numbers, prefixes


NUMBERS, PREFIXES = load_database()


def lookup(raw: str | None) -> dict | None:
    d = digits(raw)
    if not d:
        return None
    if d in NUMBERS:
        return NUMBERS[d]
    nsn = national_significant(d)
    for prefix in PREFIXES:
        key = prefix["matchedPrefix"]
        if nsn.startswith(key) or d.startswith(key):
            return prefix
    return None


# --------------------------------------------------------------------------- #
# SpamEngine.evaluate
# --------------------------------------------------------------------------- #
def filter_enabled(category: str, settings: dict) -> bool:
    if category in HIGH_RISK:
        return settings["filterHighRisk"]
    if category in TELEMARKETING:
        return settings["filterTelemarketer"]
    if category == "INTERNATIONAL":
        return settings["filterInternational"]
    return True


def evaluate(case: dict) -> dict:
    settings = dict(DEFAULTS)
    settings.update(case.get("settings", {}))
    number = case.get("number")
    is_contact = case.get("isContact", False)
    verification = case.get("verification", "UNKNOWN")
    recent = case.get("recentCalls", 0)
    blocklist = case.get("blocklist", [])
    allowlist = case.get("allowlist", [])
    own = case.get("ownNumber", "")
    quiet_now = case.get("withinQuietHours", False)

    def result(verdict, score, reasons, warned=False):
        return {"verdict": verdict, "score": score, "reasons": reasons, "warned": warned}

    if not settings["protectionEnabled"]:
        return result("ALLOW", 0, ["PROTECTION_OFF"])

    d = digits(number)

    if settings["alwaysAllowContacts"] and is_contact:
        return result("ALLOW", 0, ["CONTACT"])
    if any(matches(entry, d) for entry in allowlist):
        return result("ALLOW", 0, ["ALLOWLIST"])
    if any(matches(entry, d) for entry in blocklist):
        return result("REJECT", 100, ["BLOCKLIST"])

    hit = lookup(d)
    if hit is not None:
        active = [c for c in hit.get("categories", []) if filter_enabled(c, settings)]
        if active:
            code = "SPAM_PREFIX" if hit.get("matchedPrefix") else "KNOWN_SPAM"
            db_verdict, db_score, db_warned = decide(hit.get("score", 0), settings)
            return result(db_verdict, db_score, [code], db_warned)

    score = 0
    reasons: list[str] = []

    if not is_contact:
        score += WEIGHTS["unknown"]
        reasons.append("UNKNOWN_CALLER")

    if verification == "FAILED":
        score += WEIGHTS["verification_failed"]
        reasons.append("VERIFICATION_FAILED")
    elif verification == "PASSED":
        score += WEIGHTS["verification_passed"]
        reasons.append("VERIFICATION_PASSED")

    if not is_plausible(d):
        score += WEIGHTS["implausible"]
        reasons.append("IMPLAUSIBLE")
    else:
        if own and shares_prefix(d, own, WEIGHTS["neighbour_prefix_length"]):
            score += WEIGHTS["neighbour"]
            reasons.append("NEIGHBOUR_SPOOF")
        if longest_repeat_run(d) >= 5:
            score += WEIGHTS["repeating"]
            reasons.append("REPEATING_DIGITS")
        if has_sequence(d):
            score += WEIGHTS["sequential"]
            reasons.append("SEQUENTIAL_DIGITS")
        if settings["filterInternational"] and is_international(d, own):
            score += WEIGHTS["international"]
            reasons.append("INTERNATIONAL")

    if recent >= 3:
        score += WEIGHTS["burst"]
        reasons.append("BURST")
    elif recent >= 1 and settings["allowRepeatCallers"]:
        score += WEIGHTS["repeat_caller"]
        reasons.append("REPEAT_CALLER")

    if settings["quietHoursEnabled"] and quiet_now and not is_contact:
        reasons.append("QUIET_HOURS")
        if score < settings["threshold"]:
            score = settings["threshold"]

    if hit is not None:
        reasons.append("FILTERED_CATEGORY")

    score = max(0, min(100, score))
    verdict, saved_score, warned = decide(score, settings)
    return result(verdict, saved_score, reasons, warned)


def decide(score: int, settings: dict):
    safe = max(0, min(100, score))
    over = safe >= settings["threshold"]
    if not over:
        verdict = "ALLOW"
    elif settings["action"] == "HANG_UP":
        verdict = "REJECT"
    elif settings["action"] == "SILENCE":
        verdict = "SILENCE"
    else:
        verdict = "ALLOW"
    warned = over and settings["action"] == "WARN"
    return verdict, safe, warned


def main() -> int:
    data = json.loads((Path(__file__).parent / "engine_vectors.json").read_text(encoding="utf-8"))
    failures = 0
    for case in data["cases"]:
        actual = evaluate(case)
        expected = case["expected"]
        problems = []
        if actual["verdict"] != expected["verdict"]:
            problems.append(f"verdict {actual['verdict']} != {expected['verdict']}")
        if actual["score"] != expected["score"]:
            problems.append(f"score {actual['score']} != {expected['score']}")
        missing = [r for r in expected.get("reasons", []) if r not in actual["reasons"]]
        if missing:
            problems.append(f"missing reasons {missing} (got {actual['reasons']})")
        if expected.get("warned", False) != actual["warned"]:
            problems.append(f"warned {actual['warned']} != {expected.get('warned', False)}")
        if problems:
            failures += 1
            print(f"FAIL  {case['name']}")
            for problem in problems:
                print(f"        {problem}")
        else:
            print(f"ok    {case['name']:<55} {actual['verdict']:<8} {actual['score']:>3}")

    print()
    if failures:
        print(f"{failures} of {len(data['cases'])} vectors disagree with the engine model.")
        return 1
    print(f"All {len(data['cases'])} vectors match the engine model (weights read from SpamEngine.kt).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
