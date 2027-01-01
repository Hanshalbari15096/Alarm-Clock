package com.quietshield.app.data

import android.content.Context
import com.quietshield.app.engine.BlockAction
import com.quietshield.app.engine.GuardSettings
import com.quietshield.app.engine.PhoneNumber
import com.quietshield.app.engine.SpamEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * User settings, the personal blocklist and the personal allowlist.
 *
 * Everything is cached in StateFlows so the screening service can read the
 * current rules synchronously, without touching disk during a call.
 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<GuardSettings> = _settings.asStateFlow()

    private val _blocklist = MutableStateFlow(readNumbers(KEY_BLOCKLIST))
    val blocklist: StateFlow<Set<String>> = _blocklist.asStateFlow()

    private val _allowlist = MutableStateFlow(readNumbers(KEY_ALLOWLIST))
    val allowlist: StateFlow<Set<String>> = _allowlist.asStateFlow()

    val current: GuardSettings get() = _settings.value

    fun save(settings: GuardSettings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, settings.protectionEnabled)
            .putString(KEY_ACTION, settings.action.name)
            .putInt(KEY_THRESHOLD, settings.threshold)
            .putBoolean(KEY_HIGH_RISK, settings.filterHighRisk)
            .putBoolean(KEY_TELEMARKETER, settings.filterTelemarketer)
            .putBoolean(KEY_INTERNATIONAL, settings.filterInternational)
            .putBoolean(KEY_ALLOW_CONTACTS, settings.alwaysAllowContacts)
            .putBoolean(KEY_QUIET_ENABLED, settings.quietHoursEnabled)
            .putInt(KEY_QUIET_START, settings.quietHoursStart)
            .putInt(KEY_QUIET_END, settings.quietHoursEnd)
            .putBoolean(KEY_REPEAT_CALLERS, settings.allowRepeatCallers)
            .putString(KEY_OWN_NUMBER, settings.ownNumber)
            .putBoolean(KEY_CLOUD_ENABLED, settings.cloudLookupEnabled)
            .putBoolean(KEY_BLOCK_VOIP, settings.blockVoipCalls)
            .putBoolean(KEY_BLOCK_TOLL_FREE, settings.blockTollFreeCalls)
            .putBoolean(KEY_BLOCK_INVALID, settings.blockInvalidNumbers)
            .apply()
        _settings.value = settings
    }

    fun update(transform: (GuardSettings) -> GuardSettings) = save(transform(current))

    fun addToBlocklist(rawNumber: String): Boolean = addNumber(KEY_BLOCKLIST, _blocklist, rawNumber)

    fun addToAllowlist(rawNumber: String): Boolean = addNumber(KEY_ALLOWLIST, _allowlist, rawNumber)

    fun removeFromBlocklist(rawNumber: String) = removeNumber(KEY_BLOCKLIST, _blocklist, rawNumber)

    fun removeFromAllowlist(rawNumber: String) = removeNumber(KEY_ALLOWLIST, _allowlist, rawNumber)

    fun isAllowlisted(rawNumber: String?): Boolean = _allowlist.value.any { PhoneNumber.matches(it, rawNumber) }

    fun isBlocklisted(rawNumber: String?): Boolean = _blocklist.value.any { PhoneNumber.matches(it, rawNumber) }

    fun reset() {
        prefs.edit().clear().apply()
        _settings.value = GuardSettings()
        _blocklist.value = emptySet()
        _allowlist.value = emptySet()
    }

    private fun addNumber(key: String, flow: MutableStateFlow<Set<String>>, rawNumber: String): Boolean {
        val digits = PhoneNumber.digits(rawNumber)
        if (digits.length < MIN_NUMBER_LENGTH) return false
        val next = flow.value.toMutableSet()
        next += digits
        prefs.edit().putStringSet(key, next).apply()
        flow.value = next.toSet()
        return true
    }

    private fun removeNumber(key: String, flow: MutableStateFlow<Set<String>>, rawNumber: String) {
        val digits = PhoneNumber.digits(rawNumber)
        val next = flow.value.filterNot { PhoneNumber.matches(it, digits) }.toSet()
        prefs.edit().putStringSet(key, next).apply()
        flow.value = next
    }

    private fun readSettings(): GuardSettings {
        val defaults = GuardSettings()
        val action = runCatching {
            BlockAction.valueOf(prefs.getString(KEY_ACTION, defaults.action.name) ?: defaults.action.name)
        }.getOrDefault(defaults.action)

        return GuardSettings(
            protectionEnabled = prefs.getBoolean(KEY_ENABLED, defaults.protectionEnabled),
            action = action,
            threshold = prefs.getInt(KEY_THRESHOLD, defaults.threshold).coerceIn(1, 100),
            filterHighRisk = prefs.getBoolean(KEY_HIGH_RISK, defaults.filterHighRisk),
            filterTelemarketer = prefs.getBoolean(KEY_TELEMARKETER, defaults.filterTelemarketer),
            filterInternational = prefs.getBoolean(KEY_INTERNATIONAL, defaults.filterInternational),
            alwaysAllowContacts = prefs.getBoolean(KEY_ALLOW_CONTACTS, defaults.alwaysAllowContacts),
            quietHoursEnabled = prefs.getBoolean(KEY_QUIET_ENABLED, defaults.quietHoursEnabled),
            quietHoursStart = prefs.getInt(KEY_QUIET_START, defaults.quietHoursStart).coerceIn(0, 23),
            quietHoursEnd = prefs.getInt(KEY_QUIET_END, defaults.quietHoursEnd).coerceIn(0, 23),
            allowRepeatCallers = prefs.getBoolean(KEY_REPEAT_CALLERS, defaults.allowRepeatCallers),
            ownNumber = prefs.getString(KEY_OWN_NUMBER, defaults.ownNumber).orEmpty(),
            cloudLookupEnabled = prefs.getBoolean(KEY_CLOUD_ENABLED, defaults.cloudLookupEnabled),
            blockVoipCalls = prefs.getBoolean(KEY_BLOCK_VOIP, defaults.blockVoipCalls),
            blockTollFreeCalls = prefs.getBoolean(KEY_BLOCK_TOLL_FREE, defaults.blockTollFreeCalls),
            blockInvalidNumbers = prefs.getBoolean(KEY_BLOCK_INVALID, defaults.blockInvalidNumbers)
        )
    }

    private fun readNumbers(key: String): Set<String> {
        val stored = prefs.getStringSet(key, emptySet()) ?: emptySet()
        // Copy: SharedPreferences hands back a set it still owns.
        return stored.mapNotNull { entry ->
            PhoneNumber.digits(entry).takeIf { it.length >= MIN_NUMBER_LENGTH }
        }.toSet()
    }

    companion object {
        private const val PREFS = "quietshield_settings"
        private const val KEY_ENABLED = "protection_enabled"
        private const val KEY_ACTION = "action"
        private const val KEY_THRESHOLD = "threshold"
        private const val KEY_HIGH_RISK = "filter_high_risk"
        private const val KEY_TELEMARKETER = "filter_telemarketer"
        private const val KEY_INTERNATIONAL = "filter_international"
        private const val KEY_ALLOW_CONTACTS = "always_allow_contacts"
        private const val KEY_QUIET_ENABLED = "quiet_enabled"
        private const val KEY_QUIET_START = "quiet_start"
        private const val KEY_QUIET_END = "quiet_end"
        private const val KEY_REPEAT_CALLERS = "allow_repeat_callers"
        private const val KEY_OWN_NUMBER = "own_number"
        private const val KEY_CLOUD_ENABLED = "cloud_lookup_enabled"
        private const val KEY_BLOCK_VOIP = "block_voip"
        private const val KEY_BLOCK_TOLL_FREE = "block_toll_free"
        private const val KEY_BLOCK_INVALID = "block_invalid"
        private const val KEY_BLOCKLIST = "blocklist"
        private const val KEY_ALLOWLIST = "allowlist"
        private const val MIN_NUMBER_LENGTH = 4

        /** Labels used by the Rules screen for the three sensitivity stops. */
        fun thresholdPresets(): List<Int> = listOf(SpamEngine.LOW, SpamEngine.BALANCED, SpamEngine.STRICT)
    }
}
