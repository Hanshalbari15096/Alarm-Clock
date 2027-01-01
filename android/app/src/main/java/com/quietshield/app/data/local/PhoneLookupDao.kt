package com.quietshield.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PhoneLookupDao {

    /** Only returns rows newer than [minTimestamp], so expiry is a SQL predicate. */
    @Query(
        "SELECT * FROM phone_lookup_cache " +
            "WHERE normalizedNumber = :number AND cachedAtMillis >= :minTimestamp LIMIT 1"
    )
    suspend fun findFresh(number: String, minTimestamp: Long): CachedPhoneLookup?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: CachedPhoneLookup)

    @Query("DELETE FROM phone_lookup_cache WHERE cachedAtMillis < :cutoff")
    suspend fun evictOlderThan(cutoff: Long)

    @Query("SELECT COUNT(*) FROM phone_lookup_cache")
    suspend fun count(): Int
}
