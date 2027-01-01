package com.quietshield.app.data.cloud

import com.quietshield.app.data.CreditStore
import com.quietshield.app.data.local.CachedPhoneLookup
import com.quietshield.app.data.local.PhoneLookupDao
import com.quietshield.app.engine.CloudLine
import com.quietshield.app.engine.LineType
import com.quietshield.app.engine.PhoneNumber

/**
 * Cache-first cloud lookup.
 *
 * 1. Room hit newer than 30 days → return it, 0 credits, no network.
 * 2. Otherwise ask Bolt Scraper (1 second cap), store the answer, count a credit.
 * 3. Any failure → null, and the caller lets the call ring.
 */
class CloudLookupRepository(
    private val dao: PhoneLookupDao,
    private val client: BoltScraperClient,
    private val credits: CreditStore
) {

    suspend fun lookup(rawNumber: String?, countryIso: String = "IN"): CloudLine? {
        val digits = PhoneNumber.digits(rawNumber)
        if (digits.length < MIN_DIGITS) return null

        val now = System.currentTimeMillis()
        val cached = dao.findFresh(digits, now - CACHE_TTL_MS)
        if (cached != null) {
            return CloudLine(
                valid = cached.isValid,
                lineType = LineType.fromRaw(cached.lineType),
                carrier = cached.carrier,
                fromCache = true
            )
        }

        if (!client.isConfigured) return null
        val e164 = toE164(rawNumber) ?: return null
        val response = client.validate(e164, countryIso) ?: return null

        credits.recordLookup()
        dao.upsert(
            CachedPhoneLookup(
                normalizedNumber = digits,
                isValid = response.valid,
                lineType = response.lineType.name,
                carrier = response.carrier,
                cachedAtMillis = System.currentTimeMillis()
            )
        )
        runCatching { dao.evictOlderThan(System.currentTimeMillis() - CACHE_TTL_MS) }

        return CloudLine(
            valid = response.valid,
            lineType = response.lineType,
            carrier = response.carrier,
            fromCache = false
        )
    }

    suspend fun cachedCount(): Int = dao.count()

    private fun toE164(rawNumber: String?): String? {
        val canonical = PhoneNumber.canonical(rawNumber)
        return if (canonical.startsWith("+") && canonical.length > MIN_DIGITS) canonical else null
    }

    companion object {
        /** The spec'd freshness window: after this, a number is looked up again. */
        const val CACHE_TTL_MS = 30L * 24L * 60L * 60L * 1000L
        private const val MIN_DIGITS = 7
    }
}
