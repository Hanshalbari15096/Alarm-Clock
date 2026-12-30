package com.quietshield.app.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietshield.app.QuietShieldApplication
import com.quietshield.app.R
import com.quietshield.app.engine.Reason
import com.quietshield.app.engine.ScreeningInput
import com.quietshield.app.engine.ScreeningResult
import com.quietshield.app.engine.SpamEngine
import com.quietshield.app.engine.Verdict
import com.quietshield.app.ui.reasonLabel
import com.quietshield.app.ui.riskColor
import com.quietshield.app.ui.riskHeadline
import com.quietshield.app.ui.components.AppCard
import com.quietshield.app.ui.components.ScoreRing
import com.quietshield.app.ui.components.TopBarDark
import com.quietshield.app.ui.components.switchColors
import com.quietshield.app.ui.theme.Green
import com.quietshield.app.ui.theme.Hairline
import com.quietshield.app.ui.theme.Ink
import com.quietshield.app.ui.theme.InkFaint
import com.quietshield.app.ui.theme.InkSoft
import com.quietshield.app.ui.theme.Indigo

@Composable
fun LookupScreen(app: QuietShieldApplication) {
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val blocklist by app.settings.blocklist.collectAsStateWithLifecycle()
    val allowlist by app.settings.allowlist.collectAsStateWithLifecycle()

    var number by remember { mutableStateOf("") }
    var asContact by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ScreeningResult?>(null) }
    var latency by remember { mutableLongStateOf(0L) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        TopBarDark(
            title = stringResource(R.string.lookup_title),
            subtitle = stringResource(R.string.lookup_subtitle)
        )

        Column(modifier = Modifier.padding(16.dp)) {
            AppCard {
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text(stringResource(R.string.lookup_hint), fontSize = 14.sp) }
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = asContact,
                        onCheckedChange = { asContact = it },
                        colors = switchColors()
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.lookup_as_contact),
                        color = InkSoft,
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        val startedAt = SystemClock.elapsedRealtime()
                        result = SpamEngine.evaluate(
                            ScreeningInput(
                                rawNumber = number,
                                isContact = asContact,
                                settings = settings,
                                blocklist = blocklist,
                                allowlist = allowlist,
                                database = app.database
                            )
                        )
                        latency = SystemClock.elapsedRealtime() - startedAt
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo)
                ) {
                    Text(stringResource(R.string.lookup_button), fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(16.dp))

            val current = result
            if (current == null) {
                AppCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.lookup_empty_title),
                            color = Ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.lookup_empty_body),
                            color = InkSoft,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 17.sp
                        )
                    }
                }
            } else {
                AppCard {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        ScoreRing(score = current.riskScore, label = riskHeadline(current.riskScore))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = lookupVerdict(current),
                        color = riskColor(current.riskScore),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.lookup_measured, latency.toInt()),
                        color = InkFaint,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = Hairline)
                    Spacer(Modifier.height(10.dp))
                    for (reason in current.reasons) {
                        LookupReasonRow(reason)
                    }
                    if (current.reasons.isEmpty()) {
                        Text(
                            text = stringResource(R.string.report_no_signals),
                            color = InkSoft,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun lookupVerdict(result: ScreeningResult): String = when {
    result.warned -> stringResource(R.string.lookup_warned)
    result.verdict == Verdict.REJECT -> stringResource(R.string.lookup_blocked)
    result.verdict == Verdict.SILENCE -> stringResource(R.string.lookup_silenced)
    else -> stringResource(R.string.lookup_allowed)
}

@Composable
private fun LookupReasonRow(reason: Reason) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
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
