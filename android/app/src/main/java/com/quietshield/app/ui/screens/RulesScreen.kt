package com.quietshield.app.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietshield.app.QuietShieldApplication
import com.quietshield.app.R
import com.quietshield.app.engine.BlockAction
import com.quietshield.app.engine.PhoneNumber
import com.quietshield.app.ui.components.ActionCard
import com.quietshield.app.ui.components.AppCard
import com.quietshield.app.ui.components.RiskPill
import com.quietshield.app.ui.components.SectionLabel
import com.quietshield.app.ui.components.ToggleRow
import com.quietshield.app.ui.components.TopBarDark
import com.quietshield.app.ui.theme.Ink
import com.quietshield.app.ui.theme.InkSoft
import com.quietshield.app.ui.theme.Indigo
import com.quietshield.app.ui.theme.Lavender
import com.quietshield.app.ui.theme.Red
import com.quietshield.app.ui.theme.RedSoft
import com.quietshield.app.ui.theme.TrackGrey
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun RulesScreen(
    app: QuietShieldApplication,
    onBack: () -> Unit
) {
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var ownNumberDraft by remember(settings.ownNumber) { mutableStateOf(settings.ownNumber) }
    var sliderValue by remember(settings.threshold) { mutableFloatStateOf(settings.threshold.toFloat()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        TopBarDark(
            title = stringResource(R.string.rules_title),
            onBack = onBack
        )

        Column(modifier = Modifier.padding(16.dp)) {

            // ---- Action ---------------------------------------------------
            SectionLabel(stringResource(R.string.rules_section_action))
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionCard(
                    selected = settings.action == BlockAction.HANG_UP,
                    title = stringResource(R.string.rules_action_hangup_title),
                    body = stringResource(R.string.rules_action_hangup_body),
                    icon = Icons.Filled.CallEnd,
                    onClick = { app.settings.update { it.copy(action = BlockAction.HANG_UP) } }
                )
                ActionCard(
                    selected = settings.action == BlockAction.SILENCE,
                    title = stringResource(R.string.rules_action_silence_title),
                    body = stringResource(R.string.rules_action_silence_body),
                    icon = Icons.Filled.Phone,
                    onClick = { app.settings.update { it.copy(action = BlockAction.SILENCE) } }
                )
                ActionCard(
                    selected = settings.action == BlockAction.WARN,
                    title = stringResource(R.string.rules_action_warn_title),
                    body = stringResource(R.string.rules_action_warn_body),
                    icon = Icons.Filled.Warning,
                    onClick = { app.settings.update { it.copy(action = BlockAction.WARN) } }
                )
            }
            if (settings.action == BlockAction.WARN) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.rules_action_warn_note),
                    color = InkSoft,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }

            Spacer(Modifier.height(22.dp))

            // ---- Smart filters --------------------------------------------
            SectionLabel(stringResource(R.string.rules_section_filters))
            Spacer(Modifier.height(8.dp))
            AppCard {
                ToggleRow(
                    title = stringResource(R.string.rules_filter_high_risk_title),
                    body = stringResource(R.string.rules_filter_high_risk_body),
                    checked = settings.filterHighRisk,
                    onCheckedChange = { value -> app.settings.update { it.copy(filterHighRisk = value) } },
                    icon = Icons.Filled.VerifiedUser,
                    iconTint = Red,
                    iconBackground = RedSoft,
                    showDivider = true
                )
                ToggleRow(
                    title = stringResource(R.string.rules_filter_telemarketer_title),
                    body = stringResource(R.string.rules_filter_telemarketer_body),
                    checked = settings.filterTelemarketer,
                    onCheckedChange = { value -> app.settings.update { it.copy(filterTelemarketer = value) } },
                    icon = Icons.Filled.Headset,
                    showDivider = true
                )
                ToggleRow(
                    title = stringResource(R.string.rules_filter_international_title),
                    body = stringResource(R.string.rules_filter_international_body),
                    checked = settings.filterInternational,
                    onCheckedChange = { value -> app.settings.update { it.copy(filterInternational = value) } },
                    icon = Icons.Filled.Public,
                    showDivider = true
                )
                ToggleRow(
                    title = stringResource(R.string.rules_filter_contacts_title),
                    body = stringResource(R.string.rules_filter_contacts_body),
                    checked = true,
                    onCheckedChange = { },
                    icon = Icons.Filled.Person,
                    locked = true,
                    lockedLabel = stringResource(R.string.rules_locked_on)
                )
            }

            Spacer(Modifier.height(22.dp))

            // ---- Sensitivity ----------------------------------------------
            SectionLabel(stringResource(R.string.rules_section_threshold))
            Spacer(Modifier.height(8.dp))
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.rules_sensitivity),
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    RiskPill(
                        text = thresholdLabel(settings.threshold),
                        background = Indigo,
                        foreground = Color.White
                    )
                }
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    onValueChangeFinished = {
                        app.settings.update { current ->
                            current.copy(threshold = snapThreshold(sliderValue))
                        }
                    },
                    valueRange = 50f..95f,
                    colors = SliderDefaults.colors(
                        thumbColor = Indigo,
                        activeTrackColor = Indigo,
                        inactiveTrackColor = TrackGrey
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.rules_sensitivity_low), color = InkSoft, fontSize = 11.sp)
                    Text(stringResource(R.string.rules_sensitivity_balanced), color = InkSoft, fontSize = 11.sp)
                    Text(stringResource(R.string.rules_sensitivity_strict), color = InkSoft, fontSize = 11.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = thresholdDescription(settings.threshold),
                    color = InkSoft,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }

            Spacer(Modifier.height(22.dp))

            // ---- Quiet hours ----------------------------------------------
            SectionLabel(stringResource(R.string.rules_section_quiet))
            Spacer(Modifier.height(8.dp))
            AppCard {
                ToggleRow(
                    title = stringResource(R.string.rules_quiet_title),
                    body = stringResource(
                        R.string.rules_quiet_body,
                        formatHour(settings.quietHoursStart),
                        formatHour(settings.quietHoursEnd)
                    ),
                    checked = settings.quietHoursEnabled,
                    onCheckedChange = { value -> app.settings.update { it.copy(quietHoursEnabled = value) } },
                    icon = Icons.Filled.Lock,
                    iconTint = Indigo,
                    iconBackground = Lavender
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TimeChip(
                        label = formatHour(settings.quietHoursStart),
                        modifier = Modifier.weight(1f),
                        enabled = settings.quietHoursEnabled,
                        onClick = {
                            TimePickerDialog(context, { _, hour, _ ->
                                app.settings.update { it.copy(quietHoursStart = hour) }
                            }, settings.quietHoursStart, 0, true).show()
                        }
                    )
                    TimeChip(
                        label = formatHour(settings.quietHoursEnd),
                        modifier = Modifier.weight(1f),
                        enabled = settings.quietHoursEnabled,
                        onClick = {
                            TimePickerDialog(context, { _, hour, _ ->
                                app.settings.update { it.copy(quietHoursEnd = hour) }
                            }, settings.quietHoursEnd, 0, true).show()
                        }
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // ---- Own number ------------------------------------------------
            SectionLabel(stringResource(R.string.rules_your_number_title))
            Spacer(Modifier.height(8.dp))
            AppCard {
                Text(
                    text = stringResource(R.string.rules_your_number_body),
                    color = InkSoft,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = ownNumberDraft,
                    onValueChange = { ownNumberDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text(stringResource(R.string.lookup_hint), color = InkSoft, fontSize = 14.sp) }
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        app.settings.update { current ->
                            current.copy(ownNumber = PhoneNumber.canonical(ownNumberDraft))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo)
                ) {
                    Text(stringResource(R.string.rules_save), fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.rules_latency_note),
                color = InkSoft,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun TimeChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Lavender,
            contentColor = Indigo
        )
    ) {
        Text(text = label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun thresholdLabel(value: Int): String = when {
    value <= 55 -> stringResource(R.string.rules_sensitivity_low)
    value >= 90 -> stringResource(R.string.rules_sensitivity_strict)
    else -> stringResource(R.string.rules_sensitivity_balanced)
}

@Composable
private fun thresholdDescription(value: Int): String = when {
    value <= 55 -> stringResource(R.string.rules_sensitivity_desc_low)
    value >= 90 -> stringResource(R.string.rules_sensitivity_desc_strict)
    else -> stringResource(R.string.rules_sensitivity_desc_balanced)
}

private fun snapThreshold(value: Float): Int = ((value / 5f).roundToInt() * 5).coerceIn(50, 95)

private fun formatHour(hour: Int): String = String.format(Locale.getDefault(), "%02d:00", hour)
