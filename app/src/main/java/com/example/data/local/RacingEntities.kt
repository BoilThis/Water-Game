package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.engine.model.CraftId
import com.example.engine.model.CraftTuning
import com.example.engine.model.DifficultyTier
import com.example.engine.model.MedalTier
import com.example.engine.model.RaceDiscipline

@Entity(tableName = "racer_profile")
data class RacerProfileEntity(
    @PrimaryKey val id: Int = 1,
    val credits: Int = 250,
    val boatUnlockedTier: Int = 0,   // 0=Training .. 3=Expert
    val landUnlockedTier: Int = 0,
    val airUnlockedTier: Int = 0,
    val mixedUnlockedTier: Int = 0,
    val selectedBoatCraft: String = CraftId.JET_SKI.name,
    val selectedLandCraft: String = CraftId.ATV_STOCK.name,
    val selectedAirCraft: String = CraftId.SEAPLANE_TRAINER.name,
    val invertPitch: Boolean = false
) {
    fun unlockedTierFor(discipline: RaceDiscipline): Int = when (discipline) {
        RaceDiscipline.BOAT -> boatUnlockedTier
        RaceDiscipline.LAND -> landUnlockedTier
        RaceDiscipline.AIR -> airUnlockedTier
        RaceDiscipline.MIXED -> mixedUnlockedTier
    }

    fun withUnlockedTier(discipline: RaceDiscipline, tierIndex: Int): RacerProfileEntity = when (discipline) {
        RaceDiscipline.BOAT -> copy(boatUnlockedTier = maxOf(boatUnlockedTier, tierIndex.coerceIn(0, 3)))
        RaceDiscipline.LAND -> copy(landUnlockedTier = maxOf(landUnlockedTier, tierIndex.coerceIn(0, 3)))
        RaceDiscipline.AIR -> copy(airUnlockedTier = maxOf(airUnlockedTier, tierIndex.coerceIn(0, 3)))
        RaceDiscipline.MIXED -> copy(mixedUnlockedTier = maxOf(mixedUnlockedTier, tierIndex.coerceIn(0, 3)))
    }

    fun boatCraftId(): CraftId = runCatching { CraftId.valueOf(selectedBoatCraft) }.getOrDefault(CraftId.JET_SKI)
    fun landCraftId(): CraftId = runCatching { CraftId.valueOf(selectedLandCraft) }.getOrDefault(CraftId.ATV_STOCK)
    fun airCraftId(): CraftId = runCatching { CraftId.valueOf(selectedAirCraft) }.getOrDefault(CraftId.SEAPLANE_TRAINER)
}

@Entity(tableName = "craft_tuning")
data class CraftTuningEntity(
    @PrimaryKey val craftId: String,
    val unlocked: Boolean = false,
    val engineLevel: Int = 1,
    val handlingLevel: Int = 1,
    val boostLevel: Int = 1
) {
    fun toDomain(): CraftTuning {
        val id = runCatching { CraftId.valueOf(craftId) }.getOrDefault(CraftId.JET_SKI)
        return CraftTuning(
            craftId = id,
            engineLevel = engineLevel.coerceIn(1, 4),
            handlingLevel = handlingLevel.coerceIn(1, 4),
            boostLevel = boostLevel.coerceIn(1, 4)
        )
    }
}

@Entity(tableName = "event_records")
data class EventRecordEntity(
    @PrimaryKey val eventId: String,
    val bestMedalRank: Int = 0,       // 0=None, 1=Bronze, 2=Silver, 3=Gold
    val bestTimeSec: Float = 0f,      // 0f = not yet set
    val bestPosition: Int = 0,        // 0 = not yet set
    val timesCompleted: Int = 0
) {
    fun medalTier(): MedalTier = MedalTier.entries.firstOrNull { it.rank == bestMedalRank } ?: MedalTier.NONE
}

fun DifficultyTier.nextOrNull(): DifficultyTier? =
    DifficultyTier.entries.firstOrNull { it.index == this.index + 1 }
