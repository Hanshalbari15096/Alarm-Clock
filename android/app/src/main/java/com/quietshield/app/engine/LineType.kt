package com.quietshield.app.engine

import java.util.Locale

/** What kind of line the carrier says a number is (Phase X). */
enum class LineType {
    MOBILE,
    FIXED_LINE,
    VOIP,
    TOLL_FREE,
    INVALID,
    UNKNOWN;

    /** Line types that are worth acting on, depending on the user's switches. */
    val isRisky: Boolean
        get() = this == VOIP || this == TOLL_FREE || this == INVALID

    companion object {
        /**
         * Tolerant parser: the API is not perfectly consistent about casing or
         * separator style, and an unknown value must never be treated as risky.
         */
        fun fromRaw(raw: String?): LineType {
            val cleaned = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return when (cleaned) {
                "MOBILE", "CELL", "CELLULAR", "WIRELESS" -> MOBILE
                "FIXED_LINE", "FIXED LINE", "FIXEDLINE", "LANDLINE", "FIXED" -> FIXED_LINE
                "VOIP", "VOIP_NUMBER" -> VOIP
                "TOLL_FREE", "TOLL FREE", "TOLLFREE", "TOLL-FREE" -> TOLL_FREE
                "INVALID", "NOT_VALID", "INVALID_NUMBER" -> INVALID
                else -> UNKNOWN
            }
        }
    }
}

/**
 * One cloud answer about a number.
 *
 * @param fromCache true when this came out of the 30-day Room cache (0 credits).
 */
data class CloudLine(
    val valid: Boolean,
    val lineType: LineType,
    val carrier: String?,
    val fromCache: Boolean
)
