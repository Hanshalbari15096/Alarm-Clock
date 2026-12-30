#!/usr/bin/env python3
"""Generates SpamEngineTest.kt from engine_vectors.json.

One source of truth (the vectors), two consumers:
  * engine_model.py validates the expectations against the weights in SpamEngine.kt
  * this script writes the JVM unit test that asserts exactly those expectations

Run:  python3 android/tools/gen_engine_tests.py
"""

from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
VECTORS = ROOT / "tools" / "engine_vectors.json"
OUTPUT = ROOT / "app/src/test/java/com/quietshield/app/engine/SpamEngineTest.kt"

HEADER = '''package com.quietshield.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GENERATED FILE - do not edit by hand.
 *
 * Source of truth: android/tools/engine_vectors.json
 * Expectations validated by: android/tools/engine_model.py (reads the real weights
 * out of SpamEngine.kt), then this file is written by android/tools/gen_engine_tests.py.
 *
 * Run with:  ./gradlew :app:testDebugUnitTest
 */
class SpamEngineTest {

    /**
     * A trimmed copy of the bundled database so the test never touches Android
     * APIs (assets + org.json are unavailable in a plain JVM unit test).
     */
    private val database = SpamDatabaseIndex(
        version = "test",
        updated = "2026-12-28",
        numbers = mapOf(
            "918045219201" to SpamEntry(
                number = "+918045219201",
                score = 96,
                categories = listOf(SpamCategory.LOAN_SCAM),
                reports = 428,
                location = "Bengaluru, India"
            ),
            "911409133820" to SpamEntry(
                number = "+911409133820",
                score = 92,
                categories = listOf(SpamCategory.TELEMARKETER),
                reports = 156,
                location = "India"
            )
        ),
        prefixes = listOf(
            SpamEntry("1900", 92, listOf(SpamCategory.PREMIUM), 0, "United States", matchedPrefix = "1900"),
            SpamEntry("140", 95, listOf(SpamCategory.TELEMARKETER), 0, "India", matchedPrefix = "140")
        )
    )
'''


def kotlin_literal(value) -> str:
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, int):
        return str(value)
    if isinstance(value, str):
        if value in {"HANG_UP", "SILENCE", "WARN"}:
            return f"BlockAction.{value}"
        return '"' + value.replace('"', '\\"') + '"'
    raise TypeError(f"unsupported literal {value!r}")


def settings_expression(case: dict) -> list[str]:
    overrides = case.get("settings", {})
    args = [f"                {key} = {kotlin_literal(value)}" for key, value in overrides.items()]
    if "ownNumber" not in overrides and case.get("ownNumber"):
        args.append(f'                ownNumber = "{case["ownNumber"]}"')
    if not args:
        return ["            settings = GuardSettings(),"]
    return ["            settings = GuardSettings("] + [a + "," for a in args] + ["            ),"]


def set_expression(name: str, values: list[str]) -> str:
    if not values:
        return f"            {name} = emptySet(),"
    inner = ", ".join(f'"{v}"' for v in values)
    return f"            {name} = setOf({inner}),"


def render_case(case: dict) -> str:
    name = case["name"].replace("`", "'").replace("$", "\\$")
    expected = case["expected"]

    lines = ["", "    @Test", f"    fun `{name}`() {{"]
    lines.append("        val input = ScreeningInput(")
    lines.append(f'            rawNumber = "{case["number"]}",')
    lines.append(f"            isContact = {'true' if case.get('isContact') else 'false'},")
    lines.append(f"            verification = VerificationStatus.{case.get('verification', 'UNKNOWN')},")
    lines.append(f"            callsFromNumberRecently = {case.get('recentCalls', 0)},")
    lines.append(f"            isWithinQuietHours = {'true' if case.get('withinQuietHours') else 'false'},")
    lines.extend(settings_expression(case))
    lines.append(set_expression("blocklist", case.get("blocklist", [])))
    lines.append(set_expression("allowlist", case.get("allowlist", [])))
    lines.append("            database = database")
    lines.append("        )")
    lines.append("")
    lines.append("        val result = SpamEngine.evaluate(input)")
    lines.append("")
    lines.append(f"        assertEquals(Verdict.{expected['verdict']}, result.verdict)")
    lines.append(f"        assertEquals({expected['score']}, result.riskScore)")
    for reason in expected.get("reasons", []):
        lines.append(f"        assertTrue(result.reasons.map {{ it.code }}.contains(ReasonCode.{reason}))")
    if expected.get("warned"):
        lines.append("        assertTrue(result.warned)")
    lines.append("    }")
    return "\n".join(lines)


def main() -> None:
    data = json.loads(VECTORS.read_text(encoding="utf-8"))
    body = [render_case(case) for case in data["cases"]]
    text = HEADER + "\n" + "\n".join(body) + "\n}\n"
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(text, encoding="utf-8")
    print(f"wrote {OUTPUT.relative_to(ROOT.parent)} ({len(data['cases'])} tests)")


if __name__ == "__main__":
    main()
