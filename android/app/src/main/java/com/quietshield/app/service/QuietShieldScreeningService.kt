package com.quietshield.app.service

import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.CallScreeningService.CallResponse
import com.quietshield.app.QuietShieldApplication
import com.quietshield.app.data.CallLogEntry
import com.quietshield.app.engine.CloudLine
import com.quietshield.app.engine.DecisionSource
import com.quietshield.app.engine.GuardSettings
import com.quietshield.app.engine.LineTypePolicy
import com.quietshield.app.engine.PhoneNumber
import com.quietshield.app.engine.Reason
import com.quietshield.app.engine.ReasonCode
import com.quietshield.app.engine.ScreeningInput
import com.quietshield.app.engine.ScreeningResult
import com.quietshield.app.engine.SpamEngine
import com.quietshield.app.engine.Verdict
import com.quietshield.app.engine.VerificationStatus
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Where spam actually stops ringing.
 *
 * Android calls [onScreenCall] the instant an incoming call arrives, *before* the
 * ringtone starts. We answer with a [CallResponse] that either rejects the call
 * outright (`setDisallowCall(true)` + `setRejectCall(true)`) or leaves it alone.
 *
 * Screening runs in two stages:
 *
 *  1. **Local (synchronous).** Rules, allow/block lists, the offline database and
 *     heuristics. Anything this stage blocks is answered immediately, so known
 *     spam is still rejected with zero ringing and zero latency.
 *  2. **Phase X (only for calls that would otherwise ring).** A 30-day Room cache
 *     first, then a network lookup capped at 1,000 ms. An
 *     unknown number may therefore ring up to ~1.5 s late, and never later: every
 *     failure path answers with the stage-1 verdict.
 *
 * Invariants: `respondToCall` is invoked exactly once per call (guarded by an
 * [AtomicBoolean] per call), and any exception fails *open* — the call rings.
 */
class QuietShieldScreeningService : CallScreeningService() {

    private val app: QuietShieldApplication
        get() = QuietShieldApplication.of(this)

    override fun onScreenCall(callDetails: Call.Details) {
        val startedAt = SystemClock.elapsedRealtime()
        val responded = AtomicBoolean(false)
        val rawNumber: String? = callDetails.handle?.schemeSpecificPart
        val displayName: String? = callDetails.callerDisplayName?.toString()

        fun respond(result: ScreeningResult, cloud: CloudLine?) {
            if (!responded.compareAndSet(false, true)) return
            try {
                respondToCall(callDetails, responseFor(result))
            } catch (t: Throwable) {
                // Nothing useful to do: the platform falls back to its own handling.
            }
            val latencyMs = SystemClock.elapsedRealtime() - startedAt
            try {
                app.backgroundExecutor.execute {
                    record(rawNumber, displayName, result, cloud, latencyMs)
                }
            } catch (t: Throwable) {
                // Rejected execution during shutdown only.
            }
        }

        // ---- Stage 1: local rules, answered synchronously --------------------
        val digits = PhoneNumber.digits(rawNumber)
        val screenable = callDetails.callDirection == Call.Details.DIRECTION_INCOMING &&
            digits.length >= MIN_DIGITS_TO_SCREEN &&
            digits !in EMERGENCY_NUMBERS

        val local: ScreeningResult? = if (screenable) {
            try {
                evaluateLocal(callDetails, rawNumber)
            } catch (t: Throwable) {
                null
            }
        } else {
            null
        }

        if (local == null) {
            respond(allowResult(), null)
            return
        }
        if (local.verdict != Verdict.ALLOW || local.warned) {
            respond(local, null)
            return
        }

        // ---- Stage 2: Phase X, only for calls that would ring ---------------
        // Trusted callers are answered from local evidence alone: a saved contact
        // or an allowlisted number must never be turned into a rejection by a
        // line-type switch (and never has its number sent anywhere).
        val trusted = local.source == DecisionSource.CONTACT ||
            local.source == DecisionSource.ALLOWLIST ||
            local.reasons.any { it.code == ReasonCode.VERIFICATION_PASSED }
        if (trusted) {
            respond(local, null)
            return
        }

        val settings = app.settings.current
        val cloudUsable = settings.protectionEnabled && settings.cloudLookupEnabled && app.boltClient.isConfigured
        if (!cloudUsable) {
            respond(local, null)
            return
        }

        app.cloudScope.launch {
            val cloud: CloudLine? = try {
                withTimeoutOrNull(CLOUD_BUDGET_MS) {
                    app.cloudLookup.lookup(rawNumber, countryIso(settings))
                }
            } catch (t: Throwable) {
                null
            }
            val overridden = cloud?.let { LineTypePolicy.evaluate(it, settings) }
            respond(overridden ?: local, cloud)
        }
    }

    private fun evaluateLocal(callDetails: Call.Details, rawNumber: String?): ScreeningResult {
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
        cloud: CloudLine?,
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
            lineType = cloud?.lineType?.name,
            carrier = cloud?.carrier,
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

    /** Best-effort ISO country for the API call, from the user's own number. */
    private fun countryIso(settings: GuardSettings): String {
        val code = PhoneNumber.countryCode(settings.ownNumber)
        return ISO_BY_DIAL_CODE[code] ?: DEFAULT_ISO
    }

    companion object {
        /** Anything shorter than this is a service code or an emergency number. */
        private const val MIN_DIGITS_TO_SCREEN = 4
        private const val REPEAT_WINDOW_MS = 3L * 60L * 1000L

        /**
         * Outer guard around the whole Phase X step. BoltScraperClient caps the
         * HTTP call itself at 1,000 ms; this catches a pathological slowdown
         * (cache contention, thread starvation) so we never approach Android's
         * 5 second limit.
         */
        private const val CLOUD_BUDGET_MS = 1_500L

        private const val DEFAULT_ISO = "IN"

        private val ISO_BY_DIAL_CODE = mapOf(
            "91" to "IN", "1" to "US", "44" to "GB", "61" to "AU",
            "65" to "SG", "971" to "AE", "27" to "ZA", "234" to "NG",
            "254" to "KE", "92" to "PK", "880" to "BD", "94" to "LK"
        )

        /** Never touch emergency numbers, whatever the rules say. */
        private val EMERGENCY_NUMBERS = setOf("112", "911", "108", "100", "101", "102", "999", "000")
    }
}
