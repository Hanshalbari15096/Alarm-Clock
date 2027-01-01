package com.quietshield.app.ui

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.quietshield.app.R
import com.quietshield.app.engine.LineType
import com.quietshield.app.engine.ReasonCode
import com.quietshield.app.engine.SpamCategory
import com.quietshield.app.engine.Verdict
import com.quietshield.app.ui.theme.Amber
import com.quietshield.app.ui.theme.AmberDeep
import com.quietshield.app.ui.theme.AmberSoft
import com.quietshield.app.ui.theme.Green
import com.quietshield.app.ui.theme.GreenDeep
import com.quietshield.app.ui.theme.GreenSoft
import com.quietshield.app.ui.theme.InkSoft
import com.quietshield.app.ui.theme.Lavender
import com.quietshield.app.ui.theme.Red
import com.quietshield.app.ui.theme.RedDeep
import com.quietshield.app.ui.theme.RedSoft
import com.quietshield.app.ui.theme.TrackGrey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Plain-language label for an engine signal. */
@Composable
fun reasonLabel(code: ReasonCode): String = stringResource(
    when (code) {
        ReasonCode.CONTACT -> R.string.reason_contact
        ReasonCode.ALLOWLIST -> R.string.reason_allowlist
        ReasonCode.BLOCKLIST -> R.string.reason_blocklist
        ReasonCode.KNOWN_SPAM -> R.string.reason_known_spam
        ReasonCode.SPAM_PREFIX -> R.string.reason_spam_prefix
        ReasonCode.VERIFICATION_PASSED -> R.string.reason_verification_passed
        ReasonCode.VERIFICATION_FAILED -> R.string.reason_verification_failed
        ReasonCode.NEIGHBOUR_SPOOF -> R.string.reason_neighbour_spoof
        ReasonCode.IMPLAUSIBLE -> R.string.reason_implausible
        ReasonCode.REPEATING_DIGITS -> R.string.reason_repeating_digits
        ReasonCode.SEQUENTIAL_DIGITS -> R.string.reason_sequential_digits
        ReasonCode.INTERNATIONAL -> R.string.reason_international
        ReasonCode.UNKNOWN_CALLER -> R.string.reason_unknown_caller
        ReasonCode.REPEAT_CALLER -> R.string.reason_repeat_caller
        ReasonCode.BURST -> R.string.reason_burst
        ReasonCode.QUIET_HOURS -> R.string.reason_quiet_hours
        ReasonCode.FILTERED_CATEGORY -> R.string.reason_filters_off
        ReasonCode.PROTECTION_OFF -> R.string.reason_protection_off
        ReasonCode.CLOUD_INVALID -> R.string.reason_cloud_invalid
        ReasonCode.CLOUD_VOIP -> R.string.reason_cloud_voip
        ReasonCode.CLOUD_TOLL_FREE -> R.string.reason_cloud_toll_free
    }
)

@Composable
fun categoryLabel(category: SpamCategory): String = stringResource(
    when (category) {
        SpamCategory.LOAN_SCAM -> R.string.category_loan_scam
        SpamCategory.TELEMARKETER -> R.string.category_telemarketer
        SpamCategory.ROBOCALL -> R.string.category_robocall
        SpamCategory.FRAUD -> R.string.category_fraud
        SpamCategory.PHISHING -> R.string.category_phishing
        SpamCategory.PREMIUM -> R.string.category_premium
        SpamCategory.SPOOFED -> R.string.category_spoofed
        SpamCategory.INTERNATIONAL -> R.string.category_international
        SpamCategory.UNKNOWN -> R.string.category_unknown
    }
)

/** Background / foreground for a category pill. */
fun categoryColors(category: SpamCategory): Pair<Color, Color> = when (category) {
    SpamCategory.LOAN_SCAM, SpamCategory.FRAUD, SpamCategory.PHISHING -> RedSoft to RedDeep
    SpamCategory.TELEMARKETER, SpamCategory.ROBOCALL -> AmberSoft to AmberDeep
    SpamCategory.PREMIUM -> RedSoft to RedDeep
    SpamCategory.SPOOFED -> Lavender to com.quietshield.app.ui.theme.IndigoDeep
    SpamCategory.INTERNATIONAL -> Lavender to com.quietshield.app.ui.theme.IndigoDeep
    SpamCategory.UNKNOWN -> TrackGrey to InkSoft
}

@Composable
fun lineTypeLabel(type: LineType): String = stringResource(
    when (type) {
        LineType.MOBILE -> R.string.line_type_mobile
        LineType.FIXED_LINE -> R.string.line_type_fixed
        LineType.VOIP -> R.string.line_type_voip
        LineType.TOLL_FREE -> R.string.line_type_toll_free
        LineType.INVALID -> R.string.line_type_invalid
        LineType.UNKNOWN -> R.string.line_type_unknown
    }
)

fun lineTypeColors(type: LineType): Pair<Color, Color> = when (type) {
    LineType.VOIP, LineType.INVALID -> RedSoft to RedDeep
    LineType.TOLL_FREE -> AmberSoft to AmberDeep
    LineType.MOBILE, LineType.FIXED_LINE -> GreenSoft to GreenDeep
    LineType.UNKNOWN -> TrackGrey to InkSoft
}

fun riskColor(score: Int): Color = when {
    score >= 75 -> Red
    score >= 50 -> Amber
    else -> Green
}

@Composable
fun riskHeadline(score: Int): String = when {
    score >= 75 -> stringResource(R.string.report_high_risk)
    score >= 50 -> stringResource(R.string.report_medium_risk)
    else -> stringResource(R.string.report_low_risk)
}

fun pillColors(verdict: Verdict, warned: Boolean): Pair<Color, Color> = when {
    verdict == Verdict.REJECT -> RedSoft to RedDeep
    verdict == Verdict.SILENCE -> AmberSoft to AmberDeep
    warned -> AmberSoft to AmberDeep
    else -> GreenSoft to GreenDeep
}

fun clockTime(timestamp: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestamp))

fun relativeTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return DateUtils.getRelativeTimeSpanString(
        timestamp,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS
    ).toString()
}
