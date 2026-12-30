package com.quietshield.app.data

import android.content.Context
import com.quietshield.app.engine.PhoneNumber
import com.quietshield.app.engine.SpamCategory
import com.quietshield.app.engine.SpamDatabaseIndex
import com.quietshield.app.engine.SpamEntry
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads the bundled, offline spam database from assets.
 *
 * The database is a plain JSON asset on purpose: parsing a few kilobytes into
 * memory costs single-digit milliseconds, so tier 2 of the pipeline never needs
 * a disk or network round-trip while a call is waiting for a verdict.
 */
object SpamDatabaseLoader {

    private const val ASSET_NAME = "spam_db.json"

    fun load(context: Context): SpamDatabaseIndex {
        return try {
            val json = context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
            parse(json)
        } catch (t: Exception) {
            SpamDatabaseIndex.EMPTY
        }
    }

    fun parse(json: String): SpamDatabaseIndex {
        val root = JSONObject(json)
        val version = root.optString("version", "0")
        val updated = root.optString("updated", "")

        val numbers = LinkedHashMap<String, SpamEntry>()
        val numberArray = root.optJSONArray("numbers") ?: JSONArray()
        for (index in 0 until numberArray.length()) {
            val item = numberArray.optJSONObject(index) ?: continue
            val raw = item.optString("number", "")
            val key = PhoneNumber.digits(raw)
            if (key.isEmpty()) continue
            numbers[key] = SpamEntry(
                number = raw,
                score = item.optInt("score", 0).coerceIn(0, 100),
                categories = readCategories(item),
                reports = item.optInt("reports", 0),
                location = item.optString("location", "").ifEmpty { null }
            )
        }

        val prefixes = mutableListOf<SpamEntry>()
        val prefixArray = root.optJSONArray("prefixes") ?: JSONArray()
        for (index in 0 until prefixArray.length()) {
            val item = prefixArray.optJSONObject(index) ?: continue
            val prefix = PhoneNumber.digits(item.optString("prefix", ""))
            if (prefix.isEmpty()) continue
            prefixes += SpamEntry(
                number = prefix,
                score = item.optInt("score", 0).coerceIn(0, 100),
                categories = readCategories(item),
                reports = item.optInt("reports", 0),
                location = item.optString("location", "").ifEmpty { null },
                matchedPrefix = prefix
            )
        }
        // Longest prefix wins, so "1409" can override a generic "140".
        prefixes.sortByDescending { it.number.length }

        return SpamDatabaseIndex(
            version = version,
            updated = updated,
            numbers = numbers,
            prefixes = prefixes
        )
    }

    private fun readCategories(item: JSONObject): List<SpamCategory> {
        val array = item.optJSONArray("categories") ?: JSONArray()
        val result = mutableListOf<SpamCategory>()
        for (index in 0 until array.length()) {
            val name = array.optString(index, "")
            val category = runCatching { SpamCategory.valueOf(name) }.getOrNull()
            result += category ?: SpamCategory.UNKNOWN
        }
        return result.ifEmpty { listOf(SpamCategory.UNKNOWN) }
    }
}
