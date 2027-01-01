package com.quietshield.app

import android.app.Application
import android.app.RoleManager
import android.content.Context
import com.quietshield.app.data.BlockNotifier
import com.quietshield.app.data.CallLogStore
import com.quietshield.app.data.ContactsResolver
import com.quietshield.app.data.CreditStore
import com.quietshield.app.data.SettingsStore
import com.quietshield.app.data.SpamDatabaseLoader
import com.quietshield.app.data.cloud.BoltScraperClient
import com.quietshield.app.data.cloud.CloudLookupRepository
import com.quietshield.app.data.local.QuietShieldDatabase
import com.quietshield.app.engine.SpamDatabaseIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Process-wide singletons.
 *
 * The screening service is created fresh for calls but lives in this same
 * process, so parsing the database and opening SharedPreferences once here keeps
 * every verdict fast.
 */
class QuietShieldApplication : Application() {

    val settings: SettingsStore by lazy { SettingsStore(this) }
    val callLog: CallLogStore by lazy { CallLogStore(this) }
    val contacts: ContactsResolver by lazy { ContactsResolver(this) }
    val notifier: BlockNotifier by lazy { BlockNotifier(this) }
    val database: SpamDatabaseIndex by lazy { SpamDatabaseLoader.load(this) }
    val backgroundExecutor: ExecutorService by lazy { Executors.newSingleThreadExecutor() }

    // ---- Phase X ---------------------------------------------------------
    val credits: CreditStore by lazy { CreditStore(this) }

    val boltClient: BoltScraperClient by lazy {
        BoltScraperClient(
            apiKey = BuildConfig.BOLTSCRAPER_API_KEY,
            endpoint = BuildConfig.BOLTSCRAPER_ENDPOINT
        )
    }

    val lookupDatabase: QuietShieldDatabase by lazy { QuietShieldDatabase.get(this) }

    val cloudLookup: CloudLookupRepository by lazy {
        CloudLookupRepository(lookupDatabase.phoneLookupDao(), boltClient, credits)
    }

    /**
     * Application-scoped so a verdict that is still in flight is not cancelled
     * when the screening service instance is torn down.
     */
    val cloudScope: CoroutineScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.IO) }

    private val _roleHeld = MutableStateFlow(false)
    val roleHeld: StateFlow<Boolean> = _roleHeld.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        // Warm the slow bits so the first real call does not pay for them.
        notifier.ensureChannel()
        database
        settings
        callLog
        refreshRole()
    }

    fun refreshRole() {
        _roleHeld.value = isScreeningRoleHeld(this)
    }

    companion object {

        fun of(context: Context): QuietShieldApplication = context.applicationContext as QuietShieldApplication

        fun isRoleAvailable(context: Context): Boolean {
            val manager = context.getSystemService(RoleManager::class.java) ?: return false
            return manager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)
        }

        fun isScreeningRoleHeld(context: Context): Boolean {
            val manager = context.getSystemService(RoleManager::class.java) ?: return false
            return manager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
                manager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        }
    }
}
