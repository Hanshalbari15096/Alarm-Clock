package com.quietshield.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quietshield.app.R
import com.quietshield.app.data.CallLogEntry
import com.quietshield.app.engine.LineType
import com.quietshield.app.engine.Verdict
import com.quietshield.app.ui.clockTime
import com.quietshield.app.ui.lineTypeLabel
import com.quietshield.app.ui.pillColors
import com.quietshield.app.ui.riskColor
import com.quietshield.app.ui.theme.CardWhite
import com.quietshield.app.ui.theme.Green
import com.quietshield.app.ui.theme.Hairline
import com.quietshield.app.ui.theme.Indigo
import com.quietshield.app.ui.theme.Ink
import com.quietshield.app.ui.theme.InkFaint
import com.quietshield.app.ui.theme.InkSoft
import com.quietshield.app.ui.theme.Lavender
import com.quietshield.app.ui.theme.TrackGrey
import java.util.Locale

/** Standard white card used across every screen. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp), content = content)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(Locale.getDefault()),
        modifier = modifier,
        color = InkFaint,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.9.sp
    )
}

@Composable
fun RiskPill(
    text: String,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text = text, color = foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun StatTile(
    value: String,
    label: String,
    background: Color,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(background)
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = value, color = accent, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(text = label, color = InkSoft, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

/** The circular 0-100 risk gauge from the caller report. */
@Composable
fun ScoreRing(
    score: Int,
    label: String,
    modifier: Modifier = Modifier,
    ringColor: Color = riskColor(score)
) {
    val safeScore = score.coerceIn(0, 100)
    Box(modifier = modifier.size(190.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 16.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            drawArc(
                color = TrackGrey,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * (safeScore / 100f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = safeScore.toString(),
                    color = ringColor,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.report_score_suffix),
                    color = InkFaint,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(bottom = 8.dp, start = 2.dp)
                )
            }
            Text(
                text = label,
                color = ringColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Round shield mark used in headers and the protection card. */
@Composable
fun ShieldBadge(modifier: Modifier = Modifier, size: Int = 64, glowing: Boolean = true) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (glowing) Green.copy(alpha = 0.14f) else Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size((size * 0.74f).dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Green, Color(0xFF059669)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.VerifiedUser,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size((size * 0.34f).dp)
            )
        }
    }
}

@Composable
fun ToggleRow(
    title: String,
    body: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = Indigo,
    iconBackground: Color = Lavender,
    locked: Boolean = false,
    lockedLabel: String? = null,
    showDivider: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (body != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(text = body, color = InkSoft, fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
            Spacer(Modifier.width(10.dp))
            if (locked) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = lockedLabel,
                    tint = InkFaint,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Switch(
                    checked = true,
                    onCheckedChange = null,
                    enabled = false,
                    colors = switchColors()
                )
            } else {
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    colors = switchColors()
                )
            }
        }
        if (showDivider) HorizontalDivider(color = Hairline)
    }
}

@Composable
fun switchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = Green,
    uncheckedThumbColor = Color.White,
    uncheckedTrackColor = TrackGrey,
    uncheckedBorderColor = Color.Transparent
)

@Composable
fun ActionCard(
    selected: Boolean,
    title: String,
    body: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Lavender else CardWhite)
            .border(1.5.dp, if (selected) Indigo else Hairline, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = Indigo, unselectedColor = InkFaint)
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Indigo else InkSoft,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(text = body, color = InkSoft, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

/** One row in the recent-calls list. */
@Composable
fun CallerRow(
    entry: CallLogEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (pillBackground, pillForeground) = pillColors(entry.verdict, entry.warned)
    val (pillText, actionText) = when {
        entry.verdict == Verdict.REJECT -> stringResource(
            R.string.badge_blocked,
            entry.riskScore
        ) to stringResource(R.string.row_rejected_instantly)

        entry.verdict == Verdict.SILENCE -> stringResource(
            R.string.badge_silenced,
            entry.riskScore
        ) to stringResource(R.string.row_silenced)

        entry.source == com.quietshield.app.engine.DecisionSource.CONTACT -> stringResource(
            R.string.badge_allowed_contact
        ) to stringResource(R.string.row_rang)

        else -> stringResource(R.string.badge_allowed) to stringResource(R.string.row_rang)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(CardWhite)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(if (entry.verdict == Verdict.REJECT) pillBackground else Lavender),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Phone,
                contentDescription = null,
                tint = if (entry.verdict == Verdict.REJECT) pillForeground else Indigo,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.displayName?.takeIf { it.isNotEmpty() }
                    ?: entry.displayNumber.takeIf { it.isNotEmpty() }
                    ?: stringResource(R.string.report_unknown_caller),
                color = Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            val lineLabel = entry.lineType
                ?.let { LineType.fromRaw(it) }
                ?.takeIf { it != LineType.UNKNOWN }
                ?.let { lineTypeLabel(it) }
            Text(
                text = listOfNotNull(actionText, lineLabel, clockTime(entry.timestamp))
                    .joinToString(" · "),
                color = InkSoft,
                fontSize = 12.sp
            )
        }
        Spacer(Modifier.width(8.dp))
        RiskPill(text = pillText, background = pillBackground, foreground = pillForeground)
    }
}

/** Compact label/value row used in settings. */
@Composable
fun DetailRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = InkSoft, fontSize = 13.sp)
        Text(text = value, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
