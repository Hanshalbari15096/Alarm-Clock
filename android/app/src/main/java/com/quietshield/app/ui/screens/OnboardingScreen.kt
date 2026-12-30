package com.quietshield.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quietshield.app.R
import com.quietshield.app.ui.components.AppCard
import com.quietshield.app.ui.components.ShieldBadge
import com.quietshield.app.ui.theme.GreenDeep
import com.quietshield.app.ui.theme.GreenSoft
import com.quietshield.app.ui.theme.Ink
import com.quietshield.app.ui.theme.InkSoft
import com.quietshield.app.ui.theme.Indigo
import com.quietshield.app.ui.theme.Lavender
import com.quietshield.app.ui.theme.Navy
import com.quietshield.app.ui.theme.NavyDeep

@Composable
fun OnboardingScreen(
    roleHeld: Boolean,
    contactsGranted: Boolean,
    onEnableProtection: () -> Unit,
    onRequestContacts: () -> Unit,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(Brush.verticalGradient(listOf(Navy, NavyDeep)))
                .statusBarsPadding()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ShieldBadge(size = 84)
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.onboarding_title),
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.onboarding_subtitle),
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )
        }

        Column(modifier = Modifier.padding(16.dp)) {

            PointCard(
                icon = Icons.Filled.Phone,
                title = stringResource(R.string.onboarding_point_1_title),
                body = stringResource(R.string.onboarding_point_1_body)
            )
            Spacer(Modifier.height(10.dp))
            PointCard(
                icon = Icons.Filled.Person,
                title = stringResource(R.string.onboarding_point_2_title),
                body = stringResource(R.string.onboarding_point_2_body)
            )
            Spacer(Modifier.height(10.dp))
            PointCard(
                icon = Icons.Filled.VerifiedUser,
                title = stringResource(R.string.onboarding_point_3_title),
                body = stringResource(R.string.onboarding_point_3_body)
            )

            Spacer(Modifier.height(16.dp))

            AppCard {
                Text(
                    text = if (roleHeld) {
                        stringResource(R.string.onboarding_status_active)
                    } else {
                        stringResource(R.string.onboarding_why_role)
                    },
                    color = if (roleHeld) GreenDeep else InkSoft,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(14.dp))

                if (!roleHeld) {
                    Button(
                        onClick = onEnableProtection,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Indigo)
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_cta),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (!contactsGranted) {
                    TextButton(
                        onClick = onRequestContacts,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_contacts_cta),
                            color = Indigo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                TextButton(
                    onClick = onContinue,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (roleHeld) {
                            stringResource(R.string.onboarding_continue)
                        } else {
                            stringResource(R.string.onboarding_skip)
                        },
                        color = InkSoft,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PointCard(icon: ImageVector, title: String, body: String) {
    AppCard {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Lavender),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Indigo,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(text = body, color = InkSoft, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}
