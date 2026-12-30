package com.quietshield.app.engine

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


    @Test
    fun `saved contact always rings`() {
        val input = ScreeningInput(
            rawNumber = "+919812345678",
            isContact = true,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(0, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.CONTACT))
    }

    @Test
    fun `personal allowlist rings even for an unknown number`() {
        val input = ScreeningInput(
            rawNumber = "+919812345679",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(),
            blocklist = emptySet(),
            allowlist = setOf("+919812345679"),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(0, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.ALLOWLIST))
    }

    @Test
    fun `personal blocklist hangs up with a perfect score`() {
        val input = ScreeningInput(
            rawNumber = "+919812345680",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(),
            blocklist = setOf("9812345680"),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.REJECT, result.verdict)
        assertEquals(100, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.BLOCKLIST))
    }

    @Test
    fun `exact spam database hit is rejected`() {
        val input = ScreeningInput(
            rawNumber = "+918045219201",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.REJECT, result.verdict)
        assertEquals(96, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.KNOWN_SPAM))
    }

    @Test
    fun `telemarketing prefix hit is rejected`() {
        val input = ScreeningInput(
            rawNumber = "+911409199999",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.REJECT, result.verdict)
        assertEquals(95, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.SPAM_PREFIX))
    }

    @Test
    fun `premium-rate prefix hit is rejected`() {
        val input = ScreeningInput(
            rawNumber = "1900123456",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.REJECT, result.verdict)
        assertEquals(92, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.SPAM_PREFIX))
    }

    @Test
    fun `database hit is ignored when its category filter is off`() {
        val input = ScreeningInput(
            rawNumber = "+918045219201",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(
                filterHighRisk = false,
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(12, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.UNKNOWN_CALLER))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.FILTERED_CATEGORY))
    }

    @Test
    fun `failed caller-ID verification plus neighbour spoofing is rejected`() {
        val input = ScreeningInput(
            rawNumber = "+919876523456",
            isContact = false,
            verification = VerificationStatus.FAILED,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(
                ownNumber = "+919876543210",
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.REJECT, result.verdict)
        assertEquals(76, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.UNKNOWN_CALLER))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.VERIFICATION_FAILED))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.NEIGHBOUR_SPOOF))
    }

    @Test
    fun `a second call from the same number is allowed through`() {
        val input = ScreeningInput(
            rawNumber = "+919876523456",
            isContact = false,
            verification = VerificationStatus.FAILED,
            callsFromNumberRecently = 1,
            isWithinQuietHours = false,
            settings = GuardSettings(
                ownNumber = "+919876543210",
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(46, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.UNKNOWN_CALLER))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.VERIFICATION_FAILED))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.NEIGHBOUR_SPOOF))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.REPEAT_CALLER))
    }

    @Test
    fun `repeat-caller passthrough can be switched off`() {
        val input = ScreeningInput(
            rawNumber = "+919876523456",
            isContact = false,
            verification = VerificationStatus.FAILED,
            callsFromNumberRecently = 1,
            isWithinQuietHours = false,
            settings = GuardSettings(
                allowRepeatCallers = false,
                ownNumber = "+919876543210",
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.REJECT, result.verdict)
        assertEquals(76, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.VERIFICATION_FAILED))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.NEIGHBOUR_SPOOF))
    }

    @Test
    fun `carrier-verified caller is trusted`() {
        val input = ScreeningInput(
            rawNumber = "+919812347777",
            isContact = false,
            verification = VerificationStatus.PASSED,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(0, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.VERIFICATION_PASSED))
    }

    @Test
    fun `sequential digits score as a machine dialler`() {
        val input = ScreeningInput(
            rawNumber = "+911234567890",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(42, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.UNKNOWN_CALLER))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.SEQUENTIAL_DIGITS))
    }

    @Test
    fun `impossible number stays below a balanced threshold`() {
        val input = ScreeningInput(
            rawNumber = "12345",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(
                threshold = 50,
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(46, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.UNKNOWN_CALLER))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.IMPLAUSIBLE))
    }

    @Test
    fun `impossible number plus failed verification is rejected`() {
        val input = ScreeningInput(
            rawNumber = "12345",
            isContact = false,
            verification = VerificationStatus.FAILED,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.REJECT, result.verdict)
        assertEquals(84, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.IMPLAUSIBLE))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.VERIFICATION_FAILED))
    }

    @Test
    fun `strict sensitivity lets the same call ring`() {
        val input = ScreeningInput(
            rawNumber = "+919876523456",
            isContact = false,
            verification = VerificationStatus.FAILED,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(
                threshold = 95,
                ownNumber = "+919876543210",
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(76, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.VERIFICATION_FAILED))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.NEIGHBOUR_SPOOF))
    }

    @Test
    fun `silence mode does not hang up`() {
        val input = ScreeningInput(
            rawNumber = "+918045219201",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(
                action = BlockAction.SILENCE,
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.SILENCE, result.verdict)
        assertEquals(96, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.KNOWN_SPAM))
    }

    @Test
    fun `warn mode lets the call ring and flags it`() {
        val input = ScreeningInput(
            rawNumber = "+918045219201",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(
                action = BlockAction.WARN,
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(96, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.KNOWN_SPAM))
        assertTrue(result.warned)
    }

    @Test
    fun `master switch off means nothing is touched`() {
        val input = ScreeningInput(
            rawNumber = "+918045219201",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(
                protectionEnabled = false,
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(0, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.PROTECTION_OFF))
    }

    @Test
    fun `quiet hours lift an unknown caller to the threshold`() {
        val input = ScreeningInput(
            rawNumber = "+919822556622",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = true,
            settings = GuardSettings(
                quietHoursEnabled = true,
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.REJECT, result.verdict)
        assertEquals(75, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.UNKNOWN_CALLER))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.QUIET_HOURS))
    }

    @Test
    fun `international caller scores but stays allowed`() {
        val input = ScreeningInput(
            rawNumber = "+12025550199",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 0,
            isWithinQuietHours = false,
            settings = GuardSettings(
                filterInternational = true,
                ownNumber = "+919876543210",
            ),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(28, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.UNKNOWN_CALLER))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.INTERNATIONAL))
    }

    @Test
    fun `burst calling scores as an auto-dialler`() {
        val input = ScreeningInput(
            rawNumber = "+919822556611",
            isContact = false,
            verification = VerificationStatus.UNKNOWN,
            callsFromNumberRecently = 3,
            isWithinQuietHours = false,
            settings = GuardSettings(),
            blocklist = emptySet(),
            allowlist = emptySet(),
            database = database
        )

        val result = SpamEngine.evaluate(input)

        assertEquals(Verdict.ALLOW, result.verdict)
        assertEquals(34, result.riskScore)
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.UNKNOWN_CALLER))
        assertTrue(result.reasons.map { it.code }.contains(ReasonCode.BURST))
    }
}
