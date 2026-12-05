package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        RacerProfileEntity::class,
        CraftTuningEntity::class,
        EventRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RacingDatabase : RoomDatabase() {
    abstract fun racingDao(): RacingDao

    companion object {
        @Volatile
        private var INSTANCE: RacingDatabase? = null

        fun getInstance(context: Context): RacingDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RacingDatabase::class.java,
                    "tideforge_racing.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
