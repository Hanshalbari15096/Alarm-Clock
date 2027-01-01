package com.quietshield.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The only database in the app: a 30-day cache of Phase X line-type answers.
 * The screening log stays in SharedPreferences (see CallLogStore).
 */
@Database(entities = [CachedPhoneLookup::class], version = 1, exportSchema = false)
abstract class QuietShieldDatabase : RoomDatabase() {

    abstract fun phoneLookupDao(): PhoneLookupDao

    companion object {
        private const val NAME = "quietshield.db"

        @Volatile
        private var instance: QuietShieldDatabase? = null

        fun get(context: Context): QuietShieldDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    QuietShieldDatabase::class.java,
                    NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
