package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RacingDao {

    @Query("SELECT * FROM racer_profile WHERE id = 1")
    fun observeProfile(): Flow<RacerProfileEntity?>

    @Query("SELECT * FROM racer_profile WHERE id = 1")
    suspend fun getProfileOnce(): RacerProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: RacerProfileEntity)

    @Query("SELECT * FROM craft_tuning")
    fun observeAllCraft(): Flow<List<CraftTuningEntity>>

    @Query("SELECT * FROM craft_tuning WHERE craftId = :craftId")
    suspend fun getCraftOnce(craftId: String): CraftTuningEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCraft(craft: CraftTuningEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllCraft(crafts: List<CraftTuningEntity>)

    @Query("SELECT * FROM event_records")
    fun observeAllRecords(): Flow<List<EventRecordEntity>>

    @Query("SELECT * FROM event_records WHERE eventId = :eventId")
    suspend fun getRecordOnce(eventId: String): EventRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(record: EventRecordEntity)

    @Query("DELETE FROM event_records")
    suspend fun clearAllRecords()

    @Query("DELETE FROM craft_tuning")
    suspend fun clearAllCraft()

    @Query("DELETE FROM racer_profile")
    suspend fun clearProfile()
}
