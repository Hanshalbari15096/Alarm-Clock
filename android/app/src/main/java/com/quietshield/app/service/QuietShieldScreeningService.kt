package com.quietshield.app.service

import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.CallScreeningService.CallResponse
import com.quietshield.app.QuietShieldApplication
import com.quietshield.app.data.CallLogEntry
import com.quietshield.app.engine.PhoneNumber
import com.quietshield.app.engine.Reason
import com.quietshield.app.engine.ReasonCode
import com.quietshield.app.engine.ScreeningInput
import com.quietshield.app.engine.ScreeningResult
import com.quietshield.app.engine.SpamEngine
import com.quietshield.app.engine.Verdict
import com.quietshield.app.engine.VerificationStatus
import java.time.LocalTime
import java.util.UUID

/**
 * Where spam actually stops ringing.
 *
 * Android calls [onScreenCall] the instant an incoming call arrives, *before* the
 * ringtone starts. We answer with a [CallResponse] that either rejects the call
 * outright (`setDisallowCall(true)` + `setRejectCall(true)`) or leaves it alone.
 *
 * Two invariants:
 *  - `respondToCall` is always called exactly once, as fast as possible
 *    (Android gives us 5 seconds; we typically answer in single-digit ms).
 *  - Any failure fails *open*: an exception means the call rings normally.
 */
class QuietShieldScreeningService : CallScreeningService() {

    private val app: QuietShieldApplication
        get() = QuietShieldApplication.of(this)

    override fun onScreenCall(callDetails: Call.Details) {
        val startedAt = SystemClock.elapsedRealtime()
        var outcome: ScreeningResult? = null
        val rawNumber: String? = callDetails.handle?.schemeSpecificPart

        try {
            if (callDetails.callDirection == Call.Details.DIRECTION_INCOMING) {
                val digits = PhoneNumber.digits(rawNumber)
                if (digits.length >= MIN_DIGITS_TO_SCREEN && digits !in EMERGENCY_NUMBERS) {
                    outcome = evaluate(callDetails, rawNumber)
                }
            }
        } catch (t: Throwable) {
            outcome = null
        }

        val result = outcome ?: allowResult()
        try {
            respondToCall(callDetails, responseFor(result))
        } catch (t: Throwable) {
            // Nothing useful to do: the platform will fall back to its own handling.
        }

        if (outcome != null) {
            val latencyMs = SystemClock.elapsedRealtime() - startedAt
            try {
                app.backgroundExecutor.execute {
                    record(rawNumber, callDetails.callerDisplayName?.toString(), result, latencyMs)
                }
            } catch (t: Throwable) {
                // Rejected execution during shutdown only.
            }
        }
    }

    private fun evaluate(callDetails: Call.Details, rawNumber: String?): ScreeningResult {
        val settings = app.settings.current
        val hour = LocalTime.now().hour
        val quietNow = settings.quietHoursEnabled &&
            SpamEngine.isWithinQuietHours(hour, settings.quietHoursStart, settings.quietHoursEnd)

        return SpamEngine.evaluate(
            ScreeningInput(
                rawNumber = rawNumber,
                displayName = callDetails.callerDisplayName?.toString(),
                isContact = app.contacts.isContact(rawNumber),
                verification = verificationStatus(callDetails),
                callsFromNumberRecently = app.callLog.recentCount(rawNumber, REPEAT_WINDOW_MS),
                isWithinQuietHours = quietNow,
                settings = settings,
                blocklist = app.settings.blocklist.value,
                allowlist = app.settings.allowlist.value,
                database = app.database
            )
        )
    }

    /** STIR/SHAKEN attestation, available from Android 11 (API 30). */
    private fun verificationStatus(details: Call.Details): VerificationStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return VerificationStatus.UNKNOWN
        return when (details.callerNumberVerificationStatus) {
            Call.Details.VERIFICATION_STATUS_FAILED -> VerificationStatus.FAILED
            Call.Details.VERIFICATION_STATUS_PASSED -> VerificationStatus.PASSED
            else -> VerificationStatus.UNKNOWN
        }
    }

    private fun responseFor(result: ScreeningResult): CallResponse {
        val builder = CallResponse.Builder()
            .setSkipCallLog(false)
            .setSkipNotification(result.verdict == Verdict.REJECT)

        return when (result.verdict) {
            Verdict.REJECT -> builder
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSilenceCall(true)
                .build()

            Verdict.SILENCE -> builder
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSilenceCall(true)
                .build()

            Verdict.ALLOW -> builder
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSilenceCall(false)
                .build()
        }
    }

    private fun record(
        rawNumber: String?,
        displayName: String?,
        result: ScreeningResult,
        latencyMs: Long
    ) {
        val entry = CallLogEntry(
            id = UUID.randomUUID().toString(),
            number = rawNumber.orEmpty(),
            displayNumber = PhoneNumber.display(rawNumber),
            displayName = displayName,
            verdict = result.verdict,
            warned = result.warned,
            riskScore = result.riskScore,
            categories = result.categories,
            reasons = result.reasons,
            source = result.source,
            reportCount = result.reportCount,
            location = result.location,
            timestamp = System.currentTimeMillis(),
            latencyMs = latencyMs
        )
        app.callLog.add(entry)
        if (result.verdict != Verdict.ALLOW || result.warned) {
            app.notifier.notify(entry)
        }
    }

    private fun allowResult(): ScreeningResult = ScreeningResult(
        verdict = Verdict.ALLOW,
        riskScore = 0,
        reasons = listOf(Reason(ReasonCode.PROTECTION_OFF))
    )

    companion object {
        /** Anything shorter than this is a service code or an emergency number. */
        private const val MIN_DIGITS_TO_SCREEN = 4
        private const val REPEAT_WINDOW_MS = 3L * 60L * 1000L

        /** Never touch emergency numbers, whatever the rules say. */
        private val EMERGENCY_NUMBERS = setOf("112", "911", "108", "100", "101", "102", "999", "000")
    }
}
