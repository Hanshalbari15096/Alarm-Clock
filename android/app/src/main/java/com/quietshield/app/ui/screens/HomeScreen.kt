package com.quietshield.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietshield.app.QuietShieldApplication
import com.quietshield.app.R
import com.quietshield.app.ui.components.AppCard
import com.quietshield.app.ui.components.CallerRow
import com.quietshield.app.ui.components.ShieldBadge
import com.quietshield.app.ui.components.StatTile
import com.quietshield.app.ui.components.switchColors
import com.quietshield.app.ui.theme.Green
import com.quietshield.app.ui.theme.GreenDeep
import com.quietshield.app.ui.theme.GreenSoft
import com.quietshield.app.ui.theme.Ink
import com.quietshield.app.ui.theme.InkFaint
import com.quietshield.app.ui.theme.InkSoft
import com.quietshield.app.ui.theme.Indigo
import com.quietshield.app.ui.theme.Navy
import com.quietshield.app.ui.theme.NavyDeep
import com.quietshield.app.ui.theme.TrackGrey

@Composable
fun HomeScreen(
    app: QuietShieldApplication,
    roleHeld: Boolean,
    onEnableProtection: () -> Unit,
    onOpenReport: (String) -> Unit,
    onViewAll: () -> Unit
) {
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val entries by app.callLog.entries.collectAsStateWithLifecycle()
    val stats = remember(entries) { app.callLog.stats() }
    val protected = settings.protectionEnabled && roleHeld

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        HomeHeader(protected = protected, onEnableProtection = onEnableProtection)

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(16.dp))

            AppCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ShieldBadge(size = 92)
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(
                                if (protected) R.string.home_auto_reject else R.string.home_auto_reject_off
                            ),
                            color = Ink,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (protected) Green else InkFaint)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Switch(
                        checked = settings.protectionEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !roleHeld) onEnableProtection()
                            else app.settings.update { it.copy(protectionEnabled = enabled) }
                        },
                        colors = switchColors()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            if (protected) R.string.home_auto_reject_body
                            else R.string.home_auto_reject_body_off
                        ),
                        color = InkSoft,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(18.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(
                        value = stats.blocked.toString(),
                        label = stringResource(R.string.stat_blocked_today),
                        background = GreenSoft,
                        accent = GreenDeep,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        value = stats.rings.toString(),
                        label = stringResource(R.string.stat_rings),
                        background = TrackGrey,
                        accent = Ink,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (!roleHeld) {
                Spacer(Modifier.height(12.dp))
                AppCard {
                    Text(
                        text = stringResource(R.string.onboarding_why_role),
                        color = InkSoft,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onEnableProtection,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Indigo)
                    ) {
                        Text(stringResource(R.string.home_enable_cta), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.home_recent_title),
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onViewAll) {
                    Text(
                        text = stringResource(R.string.home_view_all),
                        color = Indigo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            if (entries.isEmpty()) {
                AppCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = InkFaint,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.home_empty_title),
                            color = Ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.home_empty_body),
                            color = InkSoft,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 17.sp
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    entries.take(5).forEach { entry ->
                        CallerRow(entry = entry, onClick = { onOpenReport(entry.id) })
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun HomeHeader(protected: Boolean, onEnableProtection: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp))
            .background(Brush.verticalGradient(listOf(Navy, NavyDeep)))
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.VerifiedUser,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.app_name),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(16.dp))
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.12f))
                .clickable(enabled = !protected, onClick = onEnableProtection)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = stringResource(
                    if (protected) R.string.home_status_active else R.string.home_status_inactive
                ),
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 12.sp
            )
        }
    }
}
