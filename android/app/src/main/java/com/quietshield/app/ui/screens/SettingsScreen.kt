package com.quietshield.app.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietshield.app.QuietShieldApplication
import com.quietshield.app.R
import com.quietshield.app.data.CreditStore
import com.quietshield.app.engine.PhoneNumber
import com.quietshield.app.ui.components.AppCard
import com.quietshield.app.ui.components.DetailRow
import com.quietshield.app.ui.components.RiskPill
import com.quietshield.app.ui.components.SectionLabel
import com.quietshield.app.ui.components.ToggleRow
import com.quietshield.app.ui.components.TopBarDark
import com.quietshield.app.ui.theme.GreenDeep
import com.quietshield.app.ui.theme.GreenSoft
import com.quietshield.app.ui.theme.Hairline
import com.quietshield.app.ui.theme.Indigo
import com.quietshield.app.ui.theme.Ink
import com.quietshield.app.ui.theme.InkSoft
import com.quietshield.app.ui.theme.Red
import java.util.Locale

private enum class NumberList { BLOCK, ALLOW }

private const val APP_VERSION = "1.1.0"

@Composable
fun SettingsScreen(
    app: QuietShieldApplication,
    roleHeld: Boolean,
    contactsGranted: Boolean,
    notificationsGranted: Boolean,
    onRequestRole: () -> Unit,
    onRequestContacts: () -> Unit,
    onRequestNotifications: () -> Unit
) {
    val context = LocalContext.current
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val blocklist by app.settings.blocklist.collectAsStateWithLifecycle()
    val allowlist by app.settings.allowlist.collectAsStateWithLifecycle()
    val callsThisMonth by app.credits.callsThisPeriod.collectAsStateWithLifecycle(initialValue = 0)

    var addTo by remember { mutableStateOf<NumberList?>(null) }
    var draft by remember { mutableStateOf("") }
    var confirmReset by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        TopBarDark(title = stringResource(R.string.settings_title))

        Column(modifier = Modifier.padding(16.dp)) {

            // ---- Permissions -----------------------------------------------
            SectionLabel(stringResource(R.string.settings_section_permissions))
            Spacer(Modifier.height(8.dp))
            AppCard {
                PermissionRow(
                    title = stringResource(R.string.settings_role_title),
                    body = stringResource(R.string.settings_role_body),
                    granted = roleHeld,
                    onAction = onRequestRole,
                    showDivider = true
                )
                PermissionRow(
                    title = stringResource(R.string.settings_contacts_title),
                    body = stringResource(R.string.settings_contacts_body),
                    granted = contactsGranted,
                    onAction = onRequestContacts,
                    showDivider = true
                )
                PermissionRow(
                    title = stringResource(R.string.settings_notifications_title),
                    body = stringResource(R.string.settings_notifications_body),
                    granted = notificationsGranted,
                    onAction = onRequestNotifications,
                    showDivider = false
                )
            }

            Spacer(Modifier.height(22.dp))

            // ---- Lists -----------------------------------------------------
            SectionLabel(stringResource(R.string.settings_section_lists))
            Spacer(Modifier.height(8.dp))
            NumberListCard(
                title = stringResource(R.string.settings_blocklist_title),
                numbers = blocklist,
                removeLabel = stringResource(R.string.settings_remove),
                onRemove = { app.settings.removeFromBlocklist(it) },
                onAdd = { addTo = NumberList.BLOCK; draft = "" }
            )
            Spacer(Modifier.height(10.dp))
            NumberListCard(
                title = stringResource(R.string.settings_allowlist_title),
                numbers = allowlist,
                removeLabel = stringResource(R.string.settings_remove),
                onRemove = { app.settings.removeFromAllowlist(it) },
                onAdd = { addTo = NumberList.ALLOW; draft = "" }
            )

            Spacer(Modifier.height(22.dp))

            // ---- Phase X: cloud line-type lookup ----------------------------
            SectionLabel(stringResource(R.string.settings_section_cloud))
            Spacer(Modifier.height(8.dp))
            AppCard {
                ToggleRow(
                    title = stringResource(R.string.settings_cloud_master_title),
                    body = stringResource(R.string.settings_cloud_master_body),
                    checked = settings.cloudLookupEnabled,
                    onCheckedChange = { on ->
                        app.settings.update { it.copy(cloudLookupEnabled = on) }
                    },
                    icon = Icons.Filled.Public,
                    showDivider = true
                )
                Text(
                    text = stringResource(
                        if (app.boltClient.isConfigured) {
                            R.string.settings_cloud_key_present
                        } else {
                            R.string.settings_cloud_key_missing
                        }
                    ),
                    color = if (app.boltClient.isConfigured) GreenDeep else Red,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = Hairline)
                ToggleRow(
                    title = stringResource(R.string.settings_cloud_block_voip_title),
                    body = stringResource(R.string.settings_cloud_block_voip_body),
                    checked = settings.blockVoipCalls,
                    onCheckedChange = { on ->
                        app.settings.update { it.copy(blockVoipCalls = on) }
                    },
                    icon = Icons.Filled.Phone,
                    showDivider = true
                )
                ToggleRow(
                    title = stringResource(R.string.settings_cloud_block_tollfree_title),
                    body = stringResource(R.string.settings_cloud_block_tollfree_body),
                    checked = settings.blockTollFreeCalls,
                    onCheckedChange = { on ->
                        app.settings.update { it.copy(blockTollFreeCalls = on) }
                    },
                    icon = Icons.Filled.Call,
                    showDivider = true
                )
                ToggleRow(
                    title = stringResource(R.string.settings_cloud_block_invalid_title),
                    body = stringResource(R.string.settings_cloud_block_invalid_body),
                    checked = settings.blockInvalidNumbers,
                    onCheckedChange = { on ->
                        app.settings.update { it.copy(blockInvalidNumbers = on) }
                    },
                    icon = Icons.Filled.Warning
                )
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = Hairline)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (callsThisMonth == 0) {
                        stringResource(R.string.settings_cloud_usage_none)
                    } else {
                        stringResource(
                            R.string.settings_cloud_usage,
                            callsThisMonth,
                            CreditStore.FREE_CHECKS_PER_PERIOD,
                            String.format(
                                Locale.getDefault(),
                                "%.1f",
                                callsThisMonth * CreditStore.CREDITS_PER_CHECK
                            )
                        )
                    },
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_cloud_privacy),
                    color = InkSoft,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }

            Spacer(Modifier.height(20.dp))

            // ---- Data -------------------------------------------------------
            SectionLabel(stringResource(R.string.settings_section_data))
            Spacer(Modifier.height(8.dp))
            AppCard {
                Text(
                    text = stringResource(R.string.settings_database_title),
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.settings_database_body,
                        app.database.version,
                        app.database.numberCount,
                        app.database.prefixCount
                    ),
                    color = InkSoft,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_sample_data_note),
                    color = InkSoft,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = Hairline)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.settings_clear_log_title),
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.settings_clear_log_body),
                    color = InkSoft,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { app.callLog.clear() },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.settings_clear_log_action), fontSize = 13.sp)
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = Hairline)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.settings_reset_title),
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.settings_reset_body),
                    color = InkSoft,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { confirmReset = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_reset_action),
                        color = Red,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // ---- About -----------------------------------------------------
            SectionLabel(stringResource(R.string.settings_section_about))
            Spacer(Modifier.height(8.dp))
            AppCard {
                Text(
                    text = stringResource(R.string.settings_privacy_title),
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_privacy_body),
                    color = InkSoft,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(12.dp))
                DetailRow(
                    label = stringResource(R.string.settings_version, APP_VERSION),
                    value = stringResource(R.string.app_name)
                )
            }

            Spacer(Modifier.height(28.dp))
        }
    }

    val target = addTo
    if (target != null) {
        AlertDialog(
            onDismissRequest = { addTo = null },
            title = {
                Text(
                    text = if (target == NumberList.BLOCK) {
                        stringResource(R.string.settings_blocklist_title)
                    } else {
                        stringResource(R.string.settings_allowlist_title)
                    }
                )
            },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.settings_add_number_hint)) }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val added = if (target == NumberList.BLOCK) {
                        app.settings.addToBlocklist(draft)
                    } else {
                        app.settings.addToAllowlist(draft)
                    }
                    if (!added) {
                        Toast.makeText(context, R.string.settings_add_number_hint, Toast.LENGTH_SHORT).show()
                    }
                    addTo = null
                    draft = ""
                }) {
                    Text(stringResource(R.string.generic_add), color = Indigo)
                }
            },
            dismissButton = {
                TextButton(onClick = { addTo = null }) {
                    Text(stringResource(R.string.generic_cancel), color = InkSoft)
                }
            }
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.settings_reset_title)) },
            text = { Text(stringResource(R.string.settings_reset_body)) },
            confirmButton = {
                TextButton(onClick = {
                    app.settings.reset()
                    app.callLog.clear()
                    confirmReset = false
                    Toast.makeText(context, R.string.settings_reset_done, Toast.LENGTH_SHORT).show()
                }) {
                    Text(stringResource(R.string.settings_reset_action), color = Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(stringResource(R.string.generic_cancel), color = InkSoft)
                }
            }
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    body: String,
    granted: Boolean,
    onAction: () -> Unit,
    showDivider: Boolean
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(text = body, color = InkSoft, fontSize = 11.sp, lineHeight = 15.sp)
            }
            Spacer(Modifier.width(8.dp))
            if (granted) {
                RiskPill(
                    text = stringResource(R.string.settings_granted),
                    background = GreenSoft,
                    foreground = GreenDeep
                )
            } else {
                TextButton(onClick = onAction) {
                    Text(
                        text = stringResource(R.string.settings_open),
                        color = Indigo,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        if (showDivider) HorizontalDivider(color = Hairline)
    }
}

@Composable
private fun NumberListCard(
    title: String,
    numbers: Set<String>,
    removeLabel: String,
    onRemove: (String) -> Unit,
    onAdd: () -> Unit
) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                color = Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAdd) {
                Text(
                    text = stringResource(R.string.settings_add_number),
                    color = Indigo,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (numbers.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_list_empty),
                color = InkSoft,
                fontSize = 12.sp
            )
        } else {
            for (number in numbers.take(8)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = PhoneNumber.display(number),
                        color = Ink,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onRemove(number) }) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = removeLabel,
                            tint = InkSoft,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
