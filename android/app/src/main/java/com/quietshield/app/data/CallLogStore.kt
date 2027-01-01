package com.quietshield.app.data

import android.content.Context
import com.quietshield.app.engine.DecisionSource
import com.quietshield.app.engine.PhoneNumber
import com.quietshield.app.engine.Reason
import com.quietshield.app.engine.ReasonCode
import com.quietshield.app.engine.SpamCategory
import com.quietshield.app.engine.Verdict
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Persistent screening log.
 *
 * Backed by SharedPreferences + JSON: the write volume is a handful of calls a
 * day, so a full SQLite stack would add build complexity for no benefit. Swapping
 * in Room later only touches this class.
 */
class CallLogStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(readEntries())
    val entries: StateFlow<List<CallLogEntry>> = _entries.asStateFlow()

    @Synchronized
    fun add(entry: CallLogEntry) {
        val next = (listOf(entry) + _entries.value).take(MAX_ENTRIES)
        persist(next)
        _entries.value = next
    }

    @Synchronized
    fun markSafe(id: String) {
        val next = _entries.value.map { if (it.id == id) it.copy(markedSafe = true) else it }
        persist(next)
        _entries.value = next
    }

    fun find(id: String): CallLogEntry? = _entries.value.firstOrNull { it.id == id }

    /** How many times this number called inside [windowMillis] — powers the repeat-caller rule. */
    fun recentCount(number: String?, windowMillis: Long, now: Long = System.currentTimeMillis()): Int {
        if (number.isNullOrEmpty()) return 0
        return _entries.value.count { it.timestamp >= now - windowMillis && PhoneNumber.matches(it.number, number) }
    }

    @Synchronized
    fun clear() {
        persist(emptyList())
        _entries.value = emptyList()
    }

    /** Counters for "today", computed from the log rather than kept in sync separately. */
    fun stats(now: Long = System.currentTimeMillis()): CallStats {
        val dayStart = now - (now % MILLIS_PER_DAY) - java.util.TimeZone.getDefault().getOffset(now)
        var blocked = 0
        var silenced = 0
        var allowed = 0
        var rings = 0
        for (entry in _entries.value) {
            if (entry.timestamp < dayStart) continue
            when (entry.verdict) {
                Verdict.REJECT -> blocked++
                Verdict.SILENCE -> silenced++
                Verdict.ALLOW -> {
                    allowed++
                    if (entry.warned || entry.riskScore >= SUSPICIOUS_ENOUGH_TO_COUNT_AS_RING) rings++
                }
            }
        }
        return CallStats(blocked = blocked, silenced = silenced, allowed = allowed, rings = rings)
    }

    private fun persist(entries: List<CallLogEntry>) {
        val array = JSONArray()
        for (entry in entries) array.put(toJson(entry))
        prefs.edit().putString(KEY_ENTRIES, array.toString()).apply()
    }

    private fun readEntries(): List<CallLogEntry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = CopyOnWriteArrayList<CallLogEntry>()
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                fromJson(item)?.let { result += it }
            }
            result.toList()
        } catch (t: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val PREFS = "quietshield_log"
        private const val KEY_ENTRIES = "entries"
        private const val MAX_ENTRIES = 200
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
        private const val SUSPICIOUS_ENOUGH_TO_COUNT_AS_RING = 50

        internal fun toJson(entry: CallLogEntry): JSONObject {
            val reasons = JSONArray()
            for (reason in entry.reasons) {
                reasons.put(
                    JSONObject().apply {
                        put("code", reason.code.name)
                        put("points", reason.points)
                        reason.detail?.let { put("detail", it) }
                    }
                )
            }
            val categories = JSONArray()
            for (category in entry.categories) categories.put(category.name)

            return JSONObject().apply {
                put("id", entry.id)
                put("number", entry.number)
                put("displayNumber", entry.displayNumber)
                put("displayName", entry.displayName ?: "")
                put("verdict", entry.verdict.name)
                put("warned", entry.warned)
                put("riskScore", entry.riskScore)
                put("categories", categories)
                put("reasons", reasons)
                put("source", entry.source.name)
                put("reportCount", entry.reportCount ?: -1)
                put("location", entry.location ?: "")
                put("lineType", entry.lineType ?: "")
                put("carrier", entry.carrier ?: "")
                put("timestamp", entry.timestamp)
                put("latencyMs", entry.latencyMs)
                put("markedSafe", entry.markedSafe)
            }
        }

        internal fun fromJson(item: JSONObject): CallLogEntry? {
            val id = item.optString("id", "")
            if (id.isEmpty()) return null

            val reasons = mutableListOf<Reason>()
            val reasonArray = item.optJSONArray("reasons") ?: JSONArray()
            for (index in 0 until reasonArray.length()) {
                val reason = reasonArray.optJSONObject(index) ?: continue
                val code = runCatching { ReasonCode.valueOf(reason.optString("code", "")) }.getOrNull() ?: continue
                reasons += Reason(
                    code = code,
                    points = reason.optInt("points", 0),
                    detail = reason.optString("detail", "").ifEmpty { null }
                )
            }

            val categories = mutableListOf<SpamCategory>()
            val categoryArray = item.optJSONArray("categories") ?: JSONArray()
            for (index in 0 until categoryArray.length()) {
                val name = categoryArray.optString(index, "")
                runCatching { SpamCategory.valueOf(name) }.getOrNull()?.let { categories += it }
            }

            val reports = item.optInt("reportCount", -1)
            return CallLogEntry(
                id = id,
                number = item.optString("number", ""),
                displayNumber = item.optString("displayNumber", ""),
                displayName = item.optString("displayName", "").ifEmpty { null },
                verdict = runCatching { Verdict.valueOf(item.optString("verdict", "")) }.getOrDefault(Verdict.ALLOW),
                warned = item.optBoolean("warned", false),
                riskScore = item.optInt("riskScore", 0),
                categories = categories,
                reasons = reasons,
                source = runCatching { DecisionSource.valueOf(item.optString("source", "")) }
                    .getOrDefault(DecisionSource.HEURISTICS),
                reportCount = if (reports >= 0) reports else null,
                location = item.optString("location", "").ifEmpty { null },
                lineType = item.optString("lineType", "").ifEmpty { null },
                carrier = item.optString("carrier", "").ifEmpty { null },
                timestamp = item.optLong("timestamp", 0L),
                latencyMs = item.optLong("latencyMs", 0L),
                markedSafe = item.optBoolean("markedSafe", false)
            )
        }
    }
}
