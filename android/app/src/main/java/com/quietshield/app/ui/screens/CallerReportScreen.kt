package com.quietshield.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietshield.app.QuietShieldApplication
import com.quietshield.app.R
import com.quietshield.app.engine.LineType
import com.quietshield.app.engine.Reason
import com.quietshield.app.engine.Verdict
import com.quietshield.app.ui.categoryColors
import com.quietshield.app.ui.categoryLabel
import com.quietshield.app.ui.clockTime
import com.quietshield.app.ui.components.AppCard
import com.quietshield.app.ui.components.RiskPill
import com.quietshield.app.ui.components.ScoreRing
import com.quietshield.app.ui.components.TopBarDark
import com.quietshield.app.ui.lineTypeColors
import com.quietshield.app.ui.lineTypeLabel
import com.quietshield.app.ui.reasonLabel
import com.quietshield.app.ui.relativeTime
import com.quietshield.app.ui.riskColor
import com.quietshield.app.ui.riskHeadline
import com.quietshield.app.ui.theme.Green
import com.quietshield.app.ui.theme.GreenDeep
import com.quietshield.app.ui.theme.Hairline
import com.quietshield.app.ui.theme.Indigo
import com.quietshield.app.ui.theme.Ink
import com.quietshield.app.ui.theme.InkSoft
import com.quietshield.app.ui.theme.Lavender

@Composable
fun CallerReportScreen(
    app: QuietShieldApplication,
    entryId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val entries by app.callLog.entries.collectAsStateWithLifecycle()
    val entry = remember(entries, entryId) { entries.firstOrNull { it.id == entryId } }
    var showMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        TopBarDark(
            title = stringResource(R.string.report_title),
            onBack = onBack,
            trailing = {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = null,
                        tint = Color.White
                    )
                }
            }
        )

        val current = entry
        if (current == null) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = stringResource(R.string.report_not_found),
                    color = InkSoft,
                    fontSize = 13.sp
                )
            }
        } else {

        Column(modifier = Modifier.padding(16.dp)) {

            // ---- Score card ------------------------------------------------
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(riskColor(current.riskScore).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CallEnd,
                            contentDescription = null,
                            tint = riskColor(current.riskScore),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = current.displayName?.takeIf { it.isNotEmpty() }
                                ?: current.displayNumber.takeIf { it.isNotEmpty() }
                                ?: stringResource(R.string.report_unknown_caller),
                            color = Ink,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = subtitleFor(current.categories.firstOrNull()?.let { categoryLabel(it) }, current.location, relativeTime(current.timestamp)),
                            color = InkSoft,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ScoreRing(score = current.riskScore, label = riskHeadline(current.riskScore))
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (category in current.categories) {
                        val (background, foreground) = categoryColors(category)
                        RiskPill(
                            text = categoryLabel(category),
                            background = background,
                            foreground = foreground
                        )
                    }
                    val reports = current.reportCount
                    if (reports != null && reports > 0) {
                        RiskPill(
                            text = stringResource(R.string.report_reports, reports),
                            background = Lavender,
                            foreground = Indigo
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = {
                        app.settings.addToBlocklist(current.number)
                        app.settings.removeFromAllowlist(current.number)
                        Toast.makeText(context, R.string.report_kept_blocked_toast, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CallEnd,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.report_keep_blocked), fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        app.settings.addToAllowlist(current.number)
                        app.settings.removeFromBlocklist(current.number)
                        app.callLog.markSafe(current.id)
                        Toast.makeText(context, R.string.report_marked_safe_toast, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GreenDeep)
                ) {
                    Text(stringResource(R.string.report_mark_safe), fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(14.dp))

            // ---- Timeline --------------------------------------------------
            AppCard {
                Text(
                    text = stringResource(R.string.report_timeline),
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(14.dp))

                TimelineRow(
                    icon = Icons.Filled.Phone,
                    title = stringResource(R.string.report_incoming),
                    value = clockTime(current.timestamp),
                    accent = InkSoft
                )
                Spacer(Modifier.height(12.dp))
                TimelineRow(
                    icon = Icons.Filled.Speed,
                    title = stringResource(R.string.report_screened_in, current.latencyMs.toInt()),
                    value = relativeTime(current.timestamp),
                    accent = InkSoft
                )
                Spacer(Modifier.height(12.dp))
                TimelineRow(
                    icon = Icons.Filled.CallEnd,
                    title = verdictTitle(current.verdict, current.warned),
                    value = verdictBody(current.verdict, current.warned),
                    accent = riskColor(current.riskScore)
                )

                // Phase X: what the line database said about this number.
                val lineType = current.lineType?.let { LineType.fromRaw(it) }
                if (lineType != null && lineType != LineType.UNKNOWN) {
                    Spacer(Modifier.height(12.dp))
                    TimelineRow(
                        icon = Icons.Filled.Public,
                        title = stringResource(R.string.report_line_type),
                        value = listOfNotNull(lineTypeLabel(lineType), current.carrier)
                            .joinToString(" · "),
                        accent = lineTypeColors(lineType).second
                    )
                }

                if (current.reasons.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = Hairline)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.lookup_result_title),
                        color = InkSoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    for (reason in current.reasons) {
                        ReasonRow(reason)
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
        }
    }

    if (showMenu) {
        val current = entry
        AlertDialog(
            onDismissRequest = { showMenu = false },
            title = { Text(stringResource(R.string.report_title)) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            if (current != null) app.settings.addToBlocklist(current.number)
                            showMenu = false
                            Toast.makeText(context, R.string.report_kept_blocked_toast, Toast.LENGTH_SHORT).show()
                        }
                    ) { Text(stringResource(R.string.settings_blocklist_title)) }
                    TextButton(
                        onClick = {
                            if (current != null) {
                                app.settings.addToAllowlist(current.number)
                                app.settings.removeFromBlocklist(current.number)
                            }
                            showMenu = false
                            Toast.makeText(context, R.string.report_marked_safe_toast, Toast.LENGTH_SHORT).show()
                        }
                    ) { Text(stringResource(R.string.settings_allowlist_title)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMenu = false }) {
                    Text(stringResource(R.string.generic_close))
                }
            }
        )
    }
}

private fun subtitleFor(lead: String?, location: String?, ago: String): String {
    val parts = mutableListOf<String>()
    if (!lead.isNullOrEmpty()) parts += lead
    if (!location.isNullOrEmpty()) parts += location
    if (ago.isNotEmpty()) parts += ago
    return parts.joinToString(" · ")
}

@Composable
private fun TimelineRow(
    icon: ImageVector,
    title: String,
    value: String,
    accent: Color
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = value,
                color = InkSoft,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Start
            )
        }
    }
}

@Composable
private fun verdictTitle(verdict: Verdict, warned: Boolean): String = when {
    verdict == Verdict.REJECT -> stringResource(R.string.report_auto_rejected)
    verdict == Verdict.SILENCE -> stringResource(R.string.report_silenced)
    warned -> stringResource(R.string.report_warned)
    else -> stringResource(R.string.report_allowed)
}

@Composable
private fun verdictBody(verdict: Verdict, warned: Boolean): String = when {
    verdict == Verdict.REJECT -> stringResource(R.string.report_auto_rejected_body)
    verdict == Verdict.SILENCE -> stringResource(R.string.report_silenced_body)
    warned -> stringResource(R.string.report_warned_body)
    else -> stringResource(R.string.report_allowed_body)
}

@Composable
private fun ReasonRow(reason: Reason) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = reasonLabel(reason.code),
            color = InkSoft,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        if (reason.points != 0) {
            Text(
                text = if (reason.points > 0) "+${reason.points}" else reason.points.toString(),
                color = if (reason.points > 0) riskColor(80) else Green,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
