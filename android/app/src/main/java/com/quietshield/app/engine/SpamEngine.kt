package com.quietshield.app.engine

/**
 * The multi-tier spam scorer.
 *
 * Order matters, and the ordering is the safety story:
 *
 * 1. Master switch off  -> let everything ring.
 * 2. Saved contact      -> let it ring (always, when the safeguard is on).
 * 3. Personal allowlist -> let it ring.
 * 4. Personal blocklist -> hang up, no questions asked.
 * 5. Offline database   -> hang up / silence, scored by the database entry.
 * 6. Heuristics         -> graded score, only acted on above the sensitivity threshold.
 *
 * Nothing here performs I/O, so a verdict costs microseconds. Tier 3 (a cloud
 * reputation lookup) is deliberately *not* wired into this path: the service has
 * a 5 second hard limit from Android and a network stall must never decide a
 * dropped call. See docs/ARCHITECTURE.md for how to add it behind a cache.
 */
object SpamEngine {

    /** Sensitivity presets, matching the slider on the Rules screen. */
    const val LOW = 50
    const val BALANCED = 75
    const val STRICT = 95

    /** How many leading digits "neighbour spoofing" compares. */
    private const val NEIGHBOUR_PREFIX_LENGTH = 5

    /** Signal weights. Exposed for tests; tune here, not in the decision flow. */
    const val W_UNKNOWN_CALLER = 12
    const val W_VERIFICATION_FAILED = 38
    const val W_VERIFICATION_PASSED = -38
    const val W_NEIGHBOUR_SPOOF = 26
    const val W_IMPLAUSIBLE = 34
    const val W_REPEATING = 18
    const val W_SEQUENTIAL = 30
    const val W_INTERNATIONAL = 16
    const val W_BURST = 22
    const val W_REPEAT_CALLER = -30

    fun evaluate(input: ScreeningInput): ScreeningResult {
        val settings = input.settings

        // ---- 1. Master switch -------------------------------------------------
        if (!settings.protectionEnabled) {
            return ScreeningResult(
                verdict = Verdict.ALLOW,
                riskScore = 0,
                reasons = listOf(Reason(ReasonCode.PROTECTION_OFF)),
                source = DecisionSource.DISABLED
            )
        }

        val digits = PhoneNumber.digits(input.rawNumber)

        // ---- 2. Contacts and the personal allowlist always ring -----------------
        if (settings.alwaysAllowContacts && input.isContact) {
            return ScreeningResult(
                verdict = Verdict.ALLOW,
                riskScore = 0,
                reasons = listOf(Reason(ReasonCode.CONTACT)),
                source = DecisionSource.CONTACT
            )
        }
        if (containsNumber(input.allowlist, digits)) {
            return ScreeningResult(
                verdict = Verdict.ALLOW,
                riskScore = 0,
                reasons = listOf(Reason(ReasonCode.ALLOWLIST)),
                source = DecisionSource.ALLOWLIST
            )
        }

        // ---- 3. The personal blocklist is absolute ------------------------------
        if (containsNumber(input.blocklist, digits)) {
            return ScreeningResult(
                verdict = Verdict.REJECT,
                riskScore = 100,
                reasons = listOf(Reason(ReasonCode.BLOCKLIST, 100)),
                source = DecisionSource.BLOCKLIST
            )
        }

        // ---- 4. Offline database ------------------------------------------------
        val hit = input.database.lookup(digits)
        if (hit != null) {
            val activeCategories = hit.categories.filter { isFilterEnabled(it, settings) }
            if (activeCategories.isNotEmpty()) {
                val code = if (hit.matchedPrefix != null) ReasonCode.SPAM_PREFIX else ReasonCode.KNOWN_SPAM
                val reasons = mutableListOf(Reason(code, hit.score, hit.matchedPrefix))
                return decide(
                    score = hit.score,
                    categories = activeCategories,
                    reasons = reasons,
                    source = DecisionSource.DATABASE,
                    settings = settings,
                    reportCount = hit.reports,
                    location = hit.location
                )
            }
        }

        // ---- 5. Heuristics ------------------------------------------------------
        var score = 0
        val reasons = mutableListOf<Reason>()
        val categories = LinkedHashSet<SpamCategory>()
        val own = settings.ownNumber

        if (!input.isContact) {
            score += W_UNKNOWN_CALLER
            reasons += Reason(ReasonCode.UNKNOWN_CALLER, W_UNKNOWN_CALLER)
        }

        when (input.verification) {
            VerificationStatus.FAILED -> {
                score += W_VERIFICATION_FAILED
                reasons += Reason(ReasonCode.VERIFICATION_FAILED, W_VERIFICATION_FAILED)
                categories += SpamCategory.FRAUD
            }

            VerificationStatus.PASSED -> {
                score += W_VERIFICATION_PASSED
                reasons += Reason(ReasonCode.VERIFICATION_PASSED, W_VERIFICATION_PASSED)
            }

            VerificationStatus.UNKNOWN -> Unit
        }

        if (!PhoneNumber.isPlausible(digits)) {
            score += W_IMPLAUSIBLE
            reasons += Reason(ReasonCode.IMPLAUSIBLE, W_IMPLAUSIBLE)
            categories += SpamCategory.UNKNOWN
        } else {
            if (own.isNotEmpty() && PhoneNumber.sharesPrefix(digits, own, NEIGHBOUR_PREFIX_LENGTH)) {
                score += W_NEIGHBOUR_SPOOF
                reasons += Reason(ReasonCode.NEIGHBOUR_SPOOF, W_NEIGHBOUR_SPOOF)
                categories += SpamCategory.SPOOFED
            }
            if (PhoneNumber.longestRepeatRun(digits) >= 5) {
                score += W_REPEATING
                reasons += Reason(ReasonCode.REPEATING_DIGITS, W_REPEATING)
                categories += SpamCategory.ROBOCALL
            }
            if (PhoneNumber.hasSequence(digits)) {
                score += W_SEQUENTIAL
                reasons += Reason(ReasonCode.SEQUENTIAL_DIGITS, W_SEQUENTIAL)
                categories += SpamCategory.ROBOCALL
            }
            if (settings.filterInternational && PhoneNumber.isInternational(digits, own)) {
                score += W_INTERNATIONAL
                reasons += Reason(ReasonCode.INTERNATIONAL, W_INTERNATIONAL)
                categories += SpamCategory.INTERNATIONAL
            }
        }

        if (input.callsFromNumberRecently >= 3) {
            score += W_BURST
            reasons += Reason(ReasonCode.BURST, W_BURST)
            categories += SpamCategory.ROBOCALL
        } else if (input.callsFromNumberRecently >= 1 && settings.allowRepeatCallers) {
            // Someone calling back twice in a few minutes is usually a courier,
            // a hospital or a person who really needs to reach you.
            score += W_REPEAT_CALLER
            reasons += Reason(ReasonCode.REPEAT_CALLER, W_REPEAT_CALLER)
        }

        if (settings.quietHoursEnabled && input.isWithinQuietHours && !input.isContact) {
            reasons += Reason(ReasonCode.QUIET_HOURS)
            if (score < settings.threshold) score = settings.threshold
        }

        if (hit != null) {
            // The database knew the number, but every matching category was filtered off.
            reasons += Reason(ReasonCode.FILTERED_CATEGORY)
        }

        return decide(
            score = score.coerceIn(0, 100),
            categories = categories.toList(),
            reasons = reasons,
            source = DecisionSource.HEURISTICS,
            settings = settings,
            reportCount = null
        )
    }

    /**
     * Turns a risk score into the verdict Android is told about.
     * Below the threshold nothing at all happens to the call.
     */
    private fun decide(
        score: Int,
        categories: List<SpamCategory>,
        reasons: List<Reason>,
        source: DecisionSource,
        settings: GuardSettings,
        reportCount: Int?,
        location: String? = null
    ): ScreeningResult {
        val safeScore = score.coerceIn(0, 100)
        val overThreshold = safeScore >= settings.threshold
        val verdict = when {
            !overThreshold -> Verdict.ALLOW
            settings.action == BlockAction.HANG_UP -> Verdict.REJECT
            settings.action == BlockAction.SILENCE -> Verdict.SILENCE
            else -> Verdict.ALLOW
        }
        return ScreeningResult(
            verdict = verdict,
            riskScore = safeScore,
            categories = categories,
            reasons = reasons,
            source = source,
            reportCount = reportCount,
            location = location,
            warned = overThreshold && settings.action == BlockAction.WARN
        )
    }

    private fun containsNumber(set: Set<String>, digits: String): Boolean {
        if (digits.isEmpty() || set.isEmpty()) return false
        for (entry in set) {
            if (PhoneNumber.matches(entry, digits)) return true
        }
        return false
    }

    /** Smart-filter switches from the Rules screen, applied per category. */
    private fun isFilterEnabled(category: SpamCategory, settings: GuardSettings): Boolean = when (category) {
        SpamCategory.LOAN_SCAM, SpamCategory.FRAUD, SpamCategory.PHISHING -> settings.filterHighRisk
        SpamCategory.TELEMARKETER, SpamCategory.ROBOCALL -> settings.filterTelemarketer
        SpamCategory.INTERNATIONAL -> settings.filterInternational
        SpamCategory.PREMIUM, SpamCategory.SPOOFED, SpamCategory.UNKNOWN -> true
    }

    /** True when [hour] (0..23) falls inside the quiet-hours window. */
    fun isWithinQuietHours(hour: Int, startHour: Int, endHour: Int): Boolean {
        if (startHour == endHour) return false
        return if (startHour < endHour) {
            hour in startHour until endHour
        } else {
            hour >= startHour || hour < endHour
        }
    }
}
