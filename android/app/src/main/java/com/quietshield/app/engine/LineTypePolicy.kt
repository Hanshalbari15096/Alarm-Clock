package com.quietshield.app.engine

/**
 * Phase X filter rules: what to do about the line type the cloud reported.
 *
 * These switches are explicit opt-ins, so they deliberately **bypass the
 * sensitivity slider**: a user who switches on "Block VoIP callers" expects VoIP
 * calls blocked at Balanced and at Strict alike. The chosen action still applies,
 * so "Silence & Send to Voicemail" silences rather than hangs up.
 *
 * Pure Kotlin with no I/O, so every branch is unit-tested on the JVM.
 */
object LineTypePolicy {

    /** Risk scores used by the report UI; not compared against the threshold. */
    const val SCORE_INVALID = 95
    const val SCORE_VOIP = 88
    const val SCORE_TOLL_FREE = 85

    /**
     * @return a blocking [ScreeningResult] when a Phase X switch fires, or null
     *         when the call should keep whatever verdict the local engine gave it.
     */
    fun evaluate(line: CloudLine, settings: GuardSettings): ScreeningResult? {
        if (!line.valid && settings.blockInvalidNumbers) {
            return decision(SCORE_INVALID, ReasonCode.CLOUD_INVALID, settings)
        }
        when (line.lineType) {
            LineType.VOIP -> if (settings.blockVoipCalls) {
                return decision(SCORE_VOIP, ReasonCode.CLOUD_VOIP, settings)
            }

            LineType.TOLL_FREE -> if (settings.blockTollFreeCalls) {
                return decision(SCORE_TOLL_FREE, ReasonCode.CLOUD_TOLL_FREE, settings)
            }

            else -> Unit
        }
        return null
    }

    private fun decision(score: Int, code: ReasonCode, settings: GuardSettings): ScreeningResult {
        val verdict = when (settings.action) {
            BlockAction.HANG_UP -> Verdict.REJECT
            BlockAction.SILENCE -> Verdict.SILENCE
            BlockAction.WARN -> Verdict.ALLOW
        }
        return ScreeningResult(
            verdict = verdict,
            riskScore = score,
            reasons = listOf(Reason(code, score)),
            source = DecisionSource.CLOUD,
            warned = settings.action == BlockAction.WARN
        )
    }
}
