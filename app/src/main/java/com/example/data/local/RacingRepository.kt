package com.example.data.local

import com.example.engine.model.CraftCategory
import com.example.engine.model.CraftId
import com.example.engine.model.DifficultyTier
import com.example.engine.model.MedalTier
import com.example.engine.model.RaceDiscipline
import com.example.engine.model.RaceResultSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class UpgradeStat { ENGINE, HANDLING, BOOST }

/**
 * Offline Room repository managing TideForge Racing progression across all 4 disciplines,
 * 16 event medals/best times, 8 unlockable craft, Lv 1-4 tuning upgrades, and settings.
 */
class RacingRepository(private val dao: RacingDao) {

    val profileFlow: Flow<RacerProfileEntity> = dao.observeProfile().map { it ?: RacerProfileEntity() }
    val craftListFlow: Flow<List<CraftTuningEntity>> = dao.observeAllCraft()
    val recordsFlow: Flow<List<EventRecordEntity>> = dao.observeAllRecords()

    suspend fun ensureSeeded() {
        if (dao.getProfileOnce() == null) {
            dao.upsertProfile(RacerProfileEntity())
        }
        val seedCraft = CraftId.entries.map { id ->
            val existing = dao.getCraftOnce(id.name)
            existing ?: CraftTuningEntity(
                craftId = id.name,
                unlocked = id.unlockCost == 0,
                engineLevel = 1,
                handlingLevel = 1,
                boostLevel = 1
            )
        }
        dao.upsertAllCraft(seedCraft)
    }

    suspend fun recordRaceResult(raw: RaceResultSummary): RaceResultSummary {
        ensureSeeded()
        val profile = dao.getProfileOnce() ?: RacerProfileEntity()
        val prevRecord = dao.getRecordOnce(raw.eventId)

        val isNewBest = prevRecord == null || prevRecord.bestTimeSec <= 0f || raw.finishTimeSec < prevRecord.bestTimeSec
        val bestTime = if (isNewBest) raw.finishTimeSec else prevRecord!!.bestTimeSec
        val bestMedal = maxOf(prevRecord?.bestMedalRank ?: 0, raw.medal.rank)
        val bestPos = if (prevRecord == null || prevRecord.bestPosition == 0) {
            raw.position
        } else {
            minOf(prevRecord.bestPosition, raw.position)
        }

        dao.upsertRecord(
            EventRecordEntity(
                eventId = raw.eventId,
                bestMedalRank = bestMedal,
                bestTimeSec = bestTime,
                bestPosition = bestPos,
                timesCompleted = (prevRecord?.timesCompleted ?: 0) + 1
            )
        )

        val prevMedalRank = prevRecord?.bestMedalRank ?: 0
        val firstClearBonus = computeFirstClearMedalBonus(prevMedalRank, raw.medal.rank)
        val totalCredits = raw.creditsEarned + firstClearBonus

        var updatedProfile = profile.copy(credits = profile.credits + totalCredits)
        var newlyUnlockedTier: DifficultyTier? = null

        // Earning Bronze or better unlocks the next difficulty tier in that discipline!
        if (raw.medal.rank >= MedalTier.BRONZE.rank) {
            val nextTier = raw.tier.nextOrNull()
            if (nextTier != null && profile.unlockedTierFor(raw.discipline) < nextTier.index) {
                updatedProfile = updatedProfile.withUnlockedTier(raw.discipline, nextTier.index)
                newlyUnlockedTier = nextTier
            }
        }
        dao.upsertProfile(updatedProfile)

        return raw.copy(
            creditsEarned = totalCredits,
            firstClearBonusCredits = firstClearBonus,
            isNewBestTime = isNewBest,
            unlockedNextTier = newlyUnlockedTier
        )
    }

    suspend fun selectCraft(craftId: CraftId) {
        ensureSeeded()
        val entity = dao.getCraftOnce(craftId.name)
        if (entity?.unlocked != true) return
        val profile = dao.getProfileOnce() ?: RacerProfileEntity()
        val updated = when (craftId.category) {
            CraftCategory.BOAT -> profile.copy(selectedBoatCraft = craftId.name)
            CraftCategory.LAND -> profile.copy(selectedLandCraft = craftId.name)
            CraftCategory.AIR -> profile.copy(selectedAirCraft = craftId.name)
        }
        dao.upsertProfile(updated)
    }

    suspend fun purchaseCraft(craftId: CraftId): Boolean {
        ensureSeeded()
        val profile = dao.getProfileOnce() ?: RacerProfileEntity()
        val entity = dao.getCraftOnce(craftId.name) ?: CraftTuningEntity(craftId.name)
        if (entity.unlocked) return true
        if (profile.credits < craftId.unlockCost) return false

        dao.upsertCraft(entity.copy(unlocked = true))
        val updated = when (craftId.category) {
            CraftCategory.BOAT -> profile.copy(credits = profile.credits - craftId.unlockCost, selectedBoatCraft = craftId.name)
            CraftCategory.LAND -> profile.copy(credits = profile.credits - craftId.unlockCost, selectedLandCraft = craftId.name)
            CraftCategory.AIR -> profile.copy(credits = profile.credits - craftId.unlockCost, selectedAirCraft = craftId.name)
        }
        dao.upsertProfile(updated)
        return true
    }

    suspend fun upgradeCraft(craftId: CraftId, stat: UpgradeStat): Boolean {
        ensureSeeded()
        val profile = dao.getProfileOnce() ?: RacerProfileEntity()
        val entity = dao.getCraftOnce(craftId.name) ?: return false
        if (!entity.unlocked) return false
        val currentLevel = when (stat) {
            UpgradeStat.ENGINE -> entity.engineLevel
            UpgradeStat.HANDLING -> entity.handlingLevel
            UpgradeStat.BOOST -> entity.boostLevel
        }
        if (currentLevel >= 4) return false
        val cost = upgradeCostForLevel(currentLevel)
        if (profile.credits < cost) return false

        val upgraded = when (stat) {
            UpgradeStat.ENGINE -> entity.copy(engineLevel = currentLevel + 1)
            UpgradeStat.HANDLING -> entity.copy(handlingLevel = currentLevel + 1)
            UpgradeStat.BOOST -> entity.copy(boostLevel = currentLevel + 1)
        }
        dao.upsertCraft(upgraded)
        dao.upsertProfile(profile.copy(credits = profile.credits - cost))
        return true
    }

    suspend fun setInvertPitch(invert: Boolean) {
        ensureSeeded()
        val profile = dao.getProfileOnce() ?: RacerProfileEntity()
        dao.upsertProfile(profile.copy(invertPitch = invert))
    }

    suspend fun debugUnlockAll() {
        ensureSeeded()
        val profile = dao.getProfileOnce() ?: RacerProfileEntity()
        dao.upsertProfile(
            profile.copy(
                boatUnlockedTier = 3,
                landUnlockedTier = 3,
                airUnlockedTier = 3,
                mixedUnlockedTier = 3
            )
        )
        val allUnlocked = CraftId.entries.map { id ->
            val prev = dao.getCraftOnce(id.name)
            (prev ?: CraftTuningEntity(id.name)).copy(unlocked = true)
        }
        dao.upsertAllCraft(allUnlocked)
    }

    suspend fun debugAddCredits(amount: Int) {
        ensureSeeded()
        val profile = dao.getProfileOnce() ?: RacerProfileEntity()
        dao.upsertProfile(profile.copy(credits = profile.credits + amount))
    }

    suspend fun resetSaveData() {
        dao.clearAllRecords()
        dao.clearAllCraft()
        dao.clearProfile()
        ensureSeeded()
    }

    companion object {
        fun upgradeCostForLevel(currentLevel: Int): Int = when (currentLevel) {
            1 -> 200
            2 -> 420
            3 -> 750
            else -> 0
        }

        /**
         * Incremental first-clear medal bonus per event:
         *  - Bronze threshold: +60 cr
         *  - Silver threshold: +120 cr cumulative (+60 over Bronze)
         *  - Gold threshold:   +200 cr cumulative (+80 over Silver, +140 over Bronze)
         * Repeat runs at the same or lower medal earn 0 first-clear bonus.
         */
        fun computeFirstClearMedalBonus(prevMedalRank: Int, newMedalRank: Int): Int {
            fun cumulativeFor(rank: Int): Int = when {
                rank >= 3 -> 200
                rank == 2 -> 120
                rank == 1 -> 60
                else -> 0
            }
            return (cumulativeFor(newMedalRank) - cumulativeFor(prevMedalRank)).coerceAtLeast(0)
        }
    }
}
