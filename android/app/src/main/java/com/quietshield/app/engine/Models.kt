package com.quietshield.app.engine

/** What QuietShield is allowed to do when the score crosses the threshold. */
enum class BlockAction {
    /** Hang up before the phone rings. */
    HANG_UP,

    /** Let the call connect but keep the phone silent; voicemail picks it up. */
    SILENCE,

    /** Let it ring and post a silent warning instead. */
    WARN
}

/** The final instruction handed to Android's telecom stack. */
enum class Verdict { ALLOW, SILENCE, REJECT }

/** STIR/SHAKEN attestation reported by the carrier (Android 11+). */
enum class VerificationStatus { UNKNOWN, PASSED, FAILED }

enum class SpamCategory {
    LOAN_SCAM,
    TELEMARKETER,
    ROBOCALL,
    FRAUD,
    PHISHING,
    PREMIUM,
    SPOOFED,
    INTERNATIONAL,
    UNKNOWN
}

/** Where a verdict came from — shown in the caller report so decisions are auditable. */
enum class DecisionSource { CONTACT, ALLOWLIST, BLOCKLIST, DATABASE, HEURISTICS, CLOUD, DISABLED }

/** Every signal the engine can record, so the UI can explain a verdict in plain words. */
enum class ReasonCode {
    CONTACT,
    ALLOWLIST,
    BLOCKLIST,
    KNOWN_SPAM,
    SPAM_PREFIX,
    VERIFICATION_PASSED,
    VERIFICATION_FAILED,
    NEIGHBOUR_SPOOF,
    IMPLAUSIBLE,
    REPEATING_DIGITS,
    SEQUENTIAL_DIGITS,
    INTERNATIONAL,
    UNKNOWN_CALLER,
    REPEAT_CALLER,
    BURST,
    QUIET_HOURS,
    FILTERED_CATEGORY,
    PROTECTION_OFF,
    CLOUD_INVALID,
    CLOUD_VOIP,
    CLOUD_TOLL_FREE
}

/**
 * One scored signal.
 *
 * @param points how much this signal moved the risk score (negative = trust).
 * @param detail optional context, e.g. the database prefix that matched.
 */
data class Reason(
    val code: ReasonCode,
    val points: Int = 0,
    val detail: String? = null
)

/** A hit from the bundled offline database. */
data class SpamEntry(
    val number: String,
    val score: Int,
    val categories: List<SpamCategory>,
    val reports: Int,
    val location: String?,
    val matchedPrefix: String? = null
)

/** Immutable, already-parsed view of the offline spam database. */
class SpamDatabaseIndex(
    val version: String,
    val updated: String,
    private val numbers: Map<String, SpamEntry>,
    prefixes: List<SpamEntry>
) {

    /** Longest prefix first, so "1409" always beats a generic "140". */
    private val prefixes: List<SpamEntry> =
        prefixes.sortedByDescending { it.matchedPrefix?.length ?: 0 }

    val numberCount: Int get() = numbers.size
    val prefixCount: Int get() = this.prefixes.size

    /**
     * Exact-number hit first, then the longest matching prefix. Prefixes are
     * compared against the national significant number, so "140" catches
     * "+91 14091 33820".
     */
    fun lookup(rawNumber: String?): SpamEntry? {
        val digits = PhoneNumber.digits(rawNumber)
        if (digits.isEmpty()) return null

        numbers[digits]?.let { return it }

        val nsn = PhoneNumber.nationalSignificant(digits)
        for (prefix in prefixes) {
            val key = PhoneNumber.digits(prefix.matchedPrefix)
            if (key.isEmpty()) continue
            if (nsn.startsWith(key) || digits.startsWith(key)) return prefix
        }
        return null
    }

    companion object {
        val EMPTY = SpamDatabaseIndex(
            version = "0",
            updated = "",
            numbers = emptyMap(),
            prefixes = emptyList()
        )
    }
}

/** User-controlled behaviour, persisted by the settings repository. */
data class GuardSettings(
    val protectionEnabled: Boolean = true,
    val action: BlockAction = BlockAction.HANG_UP,
    val threshold: Int = SpamEngine.BALANCED,
    val filterHighRisk: Boolean = true,
    val filterTelemarketer: Boolean = true,
    val filterInternational: Boolean = false,
    val alwaysAllowContacts: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStart: Int = 22,
    val quietHoursEnd: Int = 7,
    val allowRepeatCallers: Boolean = true,
    val ownNumber: String = "",
    /** Phase X master switch. Inert unless an API key was baked in at build time. */
    val cloudLookupEnabled: Boolean = true,
    val blockVoipCalls: Boolean = true,
    val blockTollFreeCalls: Boolean = false,
    val blockInvalidNumbers: Boolean = true
)

/** Everything the engine needs to score one call. No Android types, no I/O. */
data class ScreeningInput(
    val rawNumber: String?,
    val displayName: String? = null,
    val isContact: Boolean = false,
    val verification: VerificationStatus = VerificationStatus.UNKNOWN,
    val callsFromNumberRecently: Int = 0,
    val isWithinQuietHours: Boolean = false,
    val settings: GuardSettings = GuardSettings(),
    val blocklist: Set<String> = emptySet(),
    val allowlist: Set<String> = emptySet(),
    val database: SpamDatabaseIndex = SpamDatabaseIndex.EMPTY
)

/** The engine's answer. */
data class ScreeningResult(
    val verdict: Verdict,
    val riskScore: Int,
    val categories: List<SpamCategory> = emptyList(),
    val reasons: List<Reason> = emptyList(),
    val source: DecisionSource = DecisionSource.HEURISTICS,
    val reportCount: Int? = null,
    /** Where the number is registered, when the offline database knows it. */
    val location: String? = null,
    /** True when the action is "warn": the call rings, but the user is told about it. */
    val warned: Boolean = false
) {
    val isBlocking: Boolean get() = verdict == Verdict.REJECT || verdict == Verdict.SILENCE
}
