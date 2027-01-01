package com.quietshield.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase X: the line-type parser and the three cloud switches.
 *
 * These run as plain JVM tests (`./gradlew :app:testDebugUnitTest`) because the
 * policy is pure: no Android, no network, no Room.
 */
class LineTypePolicyTest {

    private fun line(
        valid: Boolean = true,
        type: LineType = LineType.MOBILE,
        carrier: String? = "Airtel"
    ) = CloudLine(valid = valid, lineType = type, carrier = carrier, fromCache = false)

    // ---- parsing ---------------------------------------------------------

    @Test
    fun `mobile spellings all parse to MOBILE`() {
        for (raw in listOf("MOBILE", "mobile", " Cell ", "CELLULAR", "wireless")) {
            assertEquals("raw=$raw", LineType.MOBILE, LineType.fromRaw(raw))
        }
    }

    @Test
    fun `fixed line spellings parse to FIXED_LINE`() {
        for (raw in listOf("FIXED_LINE", "FIXED LINE", "landline", "Fixed")) {
            assertEquals("raw=$raw", LineType.FIXED_LINE, LineType.fromRaw(raw))
        }
    }

    @Test
    fun `voip and toll free parse despite separator style`() {
        assertEquals(LineType.VOIP, LineType.fromRaw("voip"))
        assertEquals(LineType.VOIP, LineType.fromRaw(" VOIP_NUMBER "))
        assertEquals(LineType.TOLL_FREE, LineType.fromRaw("TOLL_FREE"))
        assertEquals(LineType.TOLL_FREE, LineType.fromRaw("toll free"))
        assertEquals(LineType.TOLL_FREE, LineType.fromRaw("Toll-Free"))
    }

    @Test
    fun `invalid number spellings parse to INVALID`() {
        for (raw in listOf("INVALID", "invalid_number", "NOT_VALID")) {
            assertEquals("raw=$raw", LineType.INVALID, LineType.fromRaw(raw))
        }
    }

    @Test
    fun `anything unrecognised is UNKNOWN and never risky`() {
        for (raw in listOf(null, "", "   ", "PAGER", "SATELLITE", "???")) {
            val type = LineType.fromRaw(raw)
            assertEquals("raw=$raw", LineType.UNKNOWN, type)
            assertFalse("UNKNOWN must never be risky (raw=$raw)", type.isRisky)
        }
    }

    @Test
    fun `only voip toll free and invalid count as risky`() {
        assertTrue(LineType.VOIP.isRisky)
        assertTrue(LineType.TOLL_FREE.isRisky)
        assertTrue(LineType.INVALID.isRisky)
        assertFalse(LineType.MOBILE.isRisky)
        assertFalse(LineType.FIXED_LINE.isRisky)
    }

    // ---- switches --------------------------------------------------------

    @Test
    fun `voip is blocked by default`() {
        val result = LineTypePolicy.evaluate(line(type = LineType.VOIP), GuardSettings())
        assertNotNull(result)
        assertEquals(Verdict.REJECT, result!!.verdict)
        assertEquals(LineTypePolicy.SCORE_VOIP, result.riskScore)
        assertEquals(DecisionSource.CLOUD, result.source)
        assertEquals(ReasonCode.CLOUD_VOIP, result.reasons.single().code)
        assertFalse(result.warned)
    }

    @Test
    fun `toll free is allowed by default`() {
        val result = LineTypePolicy.evaluate(line(type = LineType.TOLL_FREE), GuardSettings())
        assertNull("toll-free blocking is off by default", result)
    }

    @Test
    fun `toll free is blocked once the switch is on`() {
        val result = LineTypePolicy.evaluate(
            line(type = LineType.TOLL_FREE),
            GuardSettings(blockTollFreeCalls = true)
        )
        assertNotNull(result)
        assertEquals(LineTypePolicy.SCORE_TOLL_FREE, result!!.riskScore)
        assertEquals(ReasonCode.CLOUD_TOLL_FREE, result.reasons.single().code)
    }

    @Test
    fun `an invalid number is blocked even when its type is unknown`() {
        val result = LineTypePolicy.evaluate(
            line(valid = false, type = LineType.UNKNOWN),
            GuardSettings()
        )
        assertNotNull(result)
        assertEquals(LineTypePolicy.SCORE_INVALID, result!!.riskScore)
        assertEquals(ReasonCode.CLOUD_INVALID, result.reasons.single().code)
    }

    @Test
    fun `invalid number blocking can be switched off`() {
        val result = LineTypePolicy.evaluate(
            line(valid = false, type = LineType.INVALID),
            GuardSettings(blockInvalidNumbers = false)
        )
        assertNull(result)
    }

    @Test
    fun `mobile and fixed lines are never touched by the cloud switches`() {
        for (type in listOf(LineType.MOBILE, LineType.FIXED_LINE)) {
            assertNull(type.name, LineTypePolicy.evaluate(line(type = type), GuardSettings()))
        }
    }

    @Test
    fun `the chosen action still applies to a cloud block`() {
        val voiced = LineTypePolicy.evaluate(
            line(type = LineType.VOIP),
            GuardSettings(action = BlockAction.SILENCE)
        )
        assertEquals(Verdict.SILENCE, voiced!!.verdict)
        assertFalse(voiced.warned)

        val warn = LineTypePolicy.evaluate(
            line(type = LineType.VOIP),
            GuardSettings(action = BlockAction.WARN)
        )
        assertEquals(Verdict.ALLOW, warn!!.verdict)
        assertTrue("warn mode must flag the call", warn.warned)
    }

    @Test
    fun `switches bypass the sensitivity threshold`() {
        // Strict sensitivity would normally let an 88-point call ring; an explicit
        // "block VoIP" switch outranks the slider.
        val strict = GuardSettings(threshold = SpamEngine.STRICT)
        assertEquals(Verdict.REJECT, LineTypePolicy.evaluate(line(type = LineType.VOIP), strict)!!.verdict)
    }
}
