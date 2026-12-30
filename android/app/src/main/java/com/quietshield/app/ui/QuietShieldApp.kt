package com.quietshield.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietshield.app.QuietShieldApplication
import com.quietshield.app.R
import com.quietshield.app.ui.screens.CallerReportScreen
import com.quietshield.app.ui.screens.HomeScreen
import com.quietshield.app.ui.screens.LogScreen
import com.quietshield.app.ui.screens.LookupScreen
import com.quietshield.app.ui.screens.OnboardingScreen
import com.quietshield.app.ui.screens.RulesScreen
import com.quietshield.app.ui.screens.SettingsScreen
import com.quietshield.app.ui.theme.InkSoft
import com.quietshield.app.ui.theme.Indigo
import com.quietshield.app.ui.theme.Lavender
import com.quietshield.app.ui.theme.ScreenBackground

private const val ROUTE_ONBOARDING = "onboarding"
private const val ROUTE_HOME = "home"
private const val ROUTE_RULES = "rules"
private const val ROUTE_LOOKUP = "lookup"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_LOG = "log"
private const val ROUTE_REPORT = "report"

/**
 * Single-activity navigation. A sealed route graph would be nicer, but plain
 * string routes keep the APK dependency-free and survive rotation via
 * [rememberSaveable].
 */
@Composable
fun QuietShieldApp(
    app: QuietShieldApplication,
    initialEntryId: String?,
    permissionTick: Int,
    onRequestRole: () -> Unit,
    onRequestContacts: () -> Unit,
    onRequestNotifications: () -> Unit
) {
    val context = LocalContext.current
    val roleHeld by app.roleHeld.collectAsStateWithLifecycle()

    val contactsGranted = remember(permissionTick) { app.contacts.hasPermission() }
    val notificationsGranted = remember(permissionTick) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    var route by rememberSaveable { mutableStateOf(if (roleHeld) ROUTE_HOME else ROUTE_ONBOARDING) }
    var reportId by rememberSaveable { mutableStateOf(initialEntryId.orEmpty()) }

    LaunchedEffect(initialEntryId) {
        if (!initialEntryId.isNullOrEmpty()) {
            reportId = initialEntryId
            route = ROUTE_REPORT
        }
    }

    val showBottomBar = route == ROUTE_HOME || route == ROUTE_RULES ||
        route == ROUTE_LOOKUP || route == ROUTE_SETTINGS
    val selectedTab = when (route) {
        ROUTE_RULES -> 1
        ROUTE_LOOKUP -> 2
        ROUTE_SETTINGS -> 3
        else -> 0
    }

    BackHandler(enabled = route != ROUTE_HOME) {
        route = ROUTE_HOME
    }

    Surface(modifier = Modifier.fillMaxSize(), color = ScreenBackground) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f)) {
                when (route) {
                    ROUTE_ONBOARDING -> OnboardingScreen(
                        roleHeld = roleHeld,
                        contactsGranted = contactsGranted,
                        onEnableProtection = onRequestRole,
                        onRequestContacts = onRequestContacts,
                        onContinue = { route = ROUTE_HOME }
                    )

                    ROUTE_RULES -> RulesScreen(
                        app = app,
                        onBack = { route = ROUTE_HOME }
                    )

                    ROUTE_LOOKUP -> LookupScreen(app = app)

                    ROUTE_SETTINGS -> SettingsScreen(
                        app = app,
                        roleHeld = roleHeld,
                        contactsGranted = contactsGranted,
                        notificationsGranted = notificationsGranted,
                        onRequestRole = onRequestRole,
                        onRequestContacts = onRequestContacts,
                        onRequestNotifications = onRequestNotifications
                    )

                    ROUTE_LOG -> LogScreen(
                        app = app,
                        onBack = { route = ROUTE_HOME },
                        onOpenReport = { id ->
                            reportId = id
                            route = ROUTE_REPORT
                        }
                    )

                    ROUTE_REPORT -> CallerReportScreen(
                        app = app,
                        entryId = reportId,
                        onBack = { route = ROUTE_HOME }
                    )

                    else -> HomeScreen(
                        app = app,
                        roleHeld = roleHeld,
                        onEnableProtection = onRequestRole,
                        onOpenReport = { id ->
                            reportId = id
                            route = ROUTE_REPORT
                        },
                        onViewAll = { route = ROUTE_LOG }
                    )
                }
            }

            if (showBottomBar) {
                BottomBar(
                    selected = selectedTab,
                    onSelect = { index ->
                        route = when (index) {
                            1 -> ROUTE_RULES
                            2 -> ROUTE_LOOKUP
                            3 -> ROUTE_SETTINGS
                            else -> ROUTE_HOME
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val items: List<Pair<Int, ImageVector>> = listOf(
        R.string.nav_home to Icons.Filled.Home,
        R.string.nav_rules to Icons.Filled.VerifiedUser,
        R.string.nav_lookup to Icons.Filled.Search,
        R.string.nav_settings to Icons.Filled.Settings
    )

    NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
        items.forEachIndexed { index, item ->
            NavigationBarItem(
                selected = selected == index,
                onClick = { onSelect(index) },
                icon = {
                    Icon(
                        imageVector = item.second,
                        contentDescription = null
                    )
                },
                label = {
                    Text(text = stringResource(item.first), fontSize = 11.sp)
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Indigo,
                    selectedTextColor = Indigo,
                    indicatorColor = Lavender,
                    unselectedIconColor = InkSoft,
                    unselectedTextColor = InkSoft
                )
            )
        }
    }
}
