package com.quietshield.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One cached Phase X answer.
 *
 * Cache hits cost 0 credits and a few milliseconds, which is what keeps the
 * second call from the same number off the network entirely.
 */
@Entity(tableName = "phone_lookup_cache")
data class CachedPhoneLookup(
    @PrimaryKey val normalizedNumber: String,
    val isValid: Boolean,
    /** MOBILE, FIXED_LINE, VOIP, TOLL_FREE, INVALID or UNKNOWN. */
    val lineType: String,
    val carrier: String?,
    val cachedAtMillis: Long
)
