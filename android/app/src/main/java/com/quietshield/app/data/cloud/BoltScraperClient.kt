package com.quietshield.app.data.cloud

import com.quietshield.app.engine.LineType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** A validated answer from Bolt Scraper. */
data class BoltLookupResult(
    val valid: Boolean,
    val lineType: LineType,
    val carrier: String?
)

/**
 * Bolt Scraper phone validation (`POST /api/v1/phone/validate`).
 *
 * The whole point of this class is the timeout: Android's screening service must
 * answer within 5 seconds or the call is handed back to the platform, so the HTTP
 * client is capped at [TIMEOUT_MS] *including* DNS, connect, read and the full
 * call. Every failure path returns null, which the caller turns into "let it ring".
 */
class BoltScraperClient(
    apiKey: String,
    endpoint: String = DEFAULT_ENDPOINT
) {

    private val key: String = apiKey.trim()
    private val url: String = endpoint.trim().ifEmpty { DEFAULT_ENDPOINT }

    /** False when no key was baked in, or when the placeholder from the example file was copied. */
    val isConfigured: Boolean
        get() = key.isNotEmpty() && !key.contains("YOUR_API_KEY", ignoreCase = true)

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    /**
     * Blocking call — always invoke from a background dispatcher.
     * @return the result, or null on timeout, offline, auth failure or malformed JSON.
     */
    fun validate(phoneE164: String, countryIso: String): BoltLookupResult? {
        if (!isConfigured) return null

        val payload = JSONObject()
            .put("phone", phoneE164)
            .put("country", countryIso)
            .toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $key")
            .addHeader("Accept", "application/json")
            .post(payload.toRequestBody(JSON_MEDIA))
            .build()

        return try {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val text = response.body?.string().orEmpty()
                if (text.isBlank()) return null
                parse(text)
            }
        } catch (e: Exception) {
            // Timeout, no connectivity, TLS failure: fail safe (let the call ring).
            null
        }
    }

    private fun parse(text: String): BoltLookupResult? {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        // Tolerate { "data": { ... } } as well as a flat object.
        val payload = root.optJSONObject("data") ?: root
        val rawType = payload.optString("line_type", payload.optString("lineType", "UNKNOWN"))
        return BoltLookupResult(
            valid = payload.optBoolean("valid", true),
            lineType = LineType.fromRaw(rawType),
            carrier = payload.optString("carrier", "").trim().ifEmpty { null }
        )
    }

    companion object {
        const val DEFAULT_ENDPOINT = "https://boltscraper.com/api/v1/phone/validate"
        const val TIMEOUT_MS = 1_000L
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
