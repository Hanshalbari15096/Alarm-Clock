package com.quietshield.app.data

import com.quietshield.app.engine.DecisionSource
import com.quietshield.app.engine.Reason
import com.quietshield.app.engine.SpamCategory
import com.quietshield.app.engine.Verdict

/**
 * One screened call, as stored on the device. This is QuietShield's own log:
 * the system call log is never read, which keeps the permission list short.
 */
data class CallLogEntry(
    val id: String,
    val number: String,
    val displayNumber: String,
    val displayName: String?,
    val verdict: Verdict,
    val warned: Boolean,
    val riskScore: Int,
    val categories: List<SpamCategory>,
    val reasons: List<Reason>,
    val source: DecisionSource,
    val reportCount: Int?,
    val location: String?,
    /** Phase X: MOBILE / FIXED_LINE / VOIP / TOLL_FREE / INVALID, when known. */
    val lineType: String? = null,
    val carrier: String? = null,
    val timestamp: Long,
    val latencyMs: Long,
    val markedSafe: Boolean = false
) {
    val wasBlocked: Boolean get() = verdict == Verdict.REJECT
}

/** Counters for the dashboard, always derived from the log itself. */
data class CallStats(
    val blocked: Int = 0,
    val silenced: Int = 0,
    val allowed: Int = 0,
    val rings: Int = 0
)
