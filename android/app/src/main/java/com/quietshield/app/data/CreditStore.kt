package com.quietshield.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.creditDataStore by preferencesDataStore(name = "cloud_credits")

/**
 * Local accounting for Phase X spend: one API call = 0.1 credit, and the free
 * tier is 10,000 checks per rolling 30-day period.
 *
 * Nothing here talks to the network — it is a counter so the user can see how
 * much of the quota is left without leaving the app.
 */
class CreditStore(private val context: Context) {

    val callsThisPeriod: Flow<Int> = context.creditDataStore.data.map { prefs ->
        if (isExpired(prefs[PERIOD_KEY], System.currentTimeMillis())) 0
        else prefs[CALLS_KEY] ?: 0
    }

    suspend fun recordLookup() {
        context.creditDataStore.edit { prefs ->
            val now = System.currentTimeMillis()
            if (isExpired(prefs[PERIOD_KEY], now)) {
                prefs[PERIOD_KEY] = now
                prefs[CALLS_KEY] = 0
            }
            prefs[CALLS_KEY] = (prefs[CALLS_KEY] ?: 0) + 1
        }
    }

    private fun isExpired(periodStart: Long?, now: Long): Boolean {
        if (periodStart == null) return true
        return now - periodStart >= PERIOD_MS
    }

    companion object {
        const val FREE_CHECKS_PER_PERIOD = 10_000
        const val CREDITS_PER_CHECK = 0.1

        private const val PERIOD_MS = 30L * 24L * 60L * 60L * 1000L
        private val CALLS_KEY = intPreferencesKey("calls_this_period")
        private val PERIOD_KEY = longPreferencesKey("period_started_millis")
    }
}
