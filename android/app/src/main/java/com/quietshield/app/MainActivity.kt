package com.quietshield.app

import android.Manifest
import android.app.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.quietshield.app.ui.QuietShieldApp
import com.quietshield.app.ui.theme.QuietShieldTheme

/**
 * Hosts the Compose UI and owns the two things only an Activity can do:
 * ask for ROLE_CALL_SCREENING and ask for runtime permissions.
 */
class MainActivity : ComponentActivity() {

    private lateinit var app: QuietShieldApplication

    private val pendingReportId = mutableStateOf<String?>(null)
    private val permissionTick = mutableIntStateOf(0)

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        app.refreshRole()
    }

    private val contactsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        app.contacts.invalidate()
        permissionTick.intValue += 1
    }

    private val notificationsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissionTick.intValue += 1
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        app = QuietShieldApplication.of(this)
        pendingReportId.value = intent?.getStringExtra(EXTRA_ENTRY_ID)

        setContent {
            QuietShieldTheme {
                QuietShieldApp(
                    app = app,
                    initialEntryId = pendingReportId.value,
                    permissionTick = permissionTick.intValue,
                    onRequestRole = ::requestScreeningRole,
                    onRequestContacts = ::requestContacts,
                    onRequestNotifications = ::requestNotifications
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingReportId.value = intent.getStringExtra(EXTRA_ENTRY_ID)
    }

    override fun onResume() {
        super.onResume()
        if (::app.isInitialized) {
            app.refreshRole()
            permissionTick.intValue += 1
        }
    }

    private fun requestScreeningRole() {
        val manager = getSystemService(RoleManager::class.java)
        if (manager == null || !manager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            Toast.makeText(this, R.string.role_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        if (manager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
            app.refreshRole()
            return
        }
        try {
            roleLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
        } catch (e: Exception) {
            Toast.makeText(this, R.string.role_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun requestContacts() {
        if (app.contacts.hasPermission()) {
            app.contacts.invalidate()
            permissionTick.intValue += 1
            return
        }
        contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        private const val EXTRA_ENTRY_ID = "extra_entry_id"

        /** Deep link into a specific caller report; used by the silent block notification. */
        fun intent(context: Context, entryId: String?): Intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (!entryId.isNullOrEmpty()) putExtra(EXTRA_ENTRY_ID, entryId)
            }
    }
}
