package com.example.engine.model

/**
 * Core domain models for TideForge Racing — 4-Discipline Sea, Land & Air Championship.
 */

enum class RaceDiscipline(
    val displayName: String,
    val subtitle: String,
    val badgeShort: String
) {
    BOAT("Boat Racing", "Offshore & Cove Circuit", "SEA"),
    LAND("Land Racing", "Island Trail & Summit Rally", "LAND"),
    AIR("Air Racing", "Seaplane Sky Pylon Cup", "AIR"),
    MIXED("Mixed Tri-Domain", "Archipelago Rally-Raid", "MIXED")
}

enum class DifficultyTier(
    val index: Int,
    val displayName: String,
    val aiSkillBase: Float,
    val rewardMultiplier: Float
) {
    TRAINING(0, "Training", 0.74f, 1.0f),
    AMATEUR(1, "Amateur", 0.87f, 1.4f),
    PRO(2, "Pro", 0.98f, 1.9f),
    EXPERT(3, "Expert", 1.09f, 2.5f);

    companion object {
        fun fromIndex(idx: Int): DifficultyTier = entries.getOrElse(idx.coerceIn(0, 3)) { TRAINING }
    }
}

enum class RacePlayMode(val label: String) {
    CHAMPIONSHIP("Championship"),
    TIME_TRIAL("Time Trial"),
    FREE_CRUISE("Free Cruise")
}

enum class ActiveDomain(val label: String, val speedUnit: String) {
    BOAT("Boat", "kt"),
    ON_FOOT("Sprint", "km/h"),
    WING_CHUTE("Wing-Chute", "km/h"),
    ISLAND_ATV("4x4 ATV", "km/h"),
    SEAPLANE_WATER("Taxi", "kt"),
    SEAPLANE_AIR("Airborne", "kt")
}

enum class CraftCategory {
    BOAT,
    LAND,
    AIR
}

enum class CraftId(
    val displayName: String,
    val category: CraftCategory,
    val unlockTier: DifficultyTier,
    val unlockCost: Int,
    val perkName: String,
    val perkDescription: String,
    val baseSpeedStat: Int,
    val baseHandlingStat: Int,
    val baseBoostStat: Int,
    val vesselType: VesselType? = null,
    val isProSpec: Boolean = false
) {
    JET_SKI(
        displayName = "Apex Ski Pro",
        category = CraftCategory.BOAT,
        unlockTier = DifficultyTier.TRAINING,
        unlockCost = 0,
        perkName = "Shallow Skim",
        perkDescription = "Zero drag over shallow reefs and sandbars",
        baseSpeedStat = 64,
        baseHandlingStat = 94,
        baseBoostStat = 76,
        vesselType = VesselType.JET_SKI
    ),
    INSHORE_TUNNEL(
        displayName = "F1 Tunnel Cat",
        category = CraftCategory.BOAT,
        unlockTier = DifficultyTier.AMATEUR,
        unlockCost = 650,
        perkName = "Rail Carve",
        perkDescription = "+18% cornering grip with no drift speed loss",
        baseSpeedStat = 78,
        baseHandlingStat = 90,
        baseBoostStat = 82,
        vesselType = VesselType.INSHORE_TUNNEL
    ),
    HYDROPLANE(
        displayName = "Valkyrie Hydro",
        category = CraftCategory.BOAT,
        unlockTier = DifficultyTier.PRO,
        unlockCost = 1400,
        perkName = "Skyline Launch",
        perkDescription = "+25% wave-jump boost charge on clean landings",
        baseSpeedStat = 94,
        baseHandlingStat = 76,
        baseBoostStat = 92,
        vesselType = VesselType.RACING_HYDROPLANE
    ),
    OFFSHORE_VHULL(
        displayName = "Tempest V-42",
        category = CraftCategory.BOAT,
        unlockTier = DifficultyTier.EXPERT,
        unlockCost = 2200,
        perkName = "Wave Breaker",
        perkDescription = "Cuts cleanly through heavy storm swells",
        baseSpeedStat = 96,
        baseHandlingStat = 82,
        baseBoostStat = 90,
        vesselType = VesselType.OFFSHORE_VHULL
    ),
    ATV_STOCK(
        displayName = "Dune Raid 4x4",
        category = CraftCategory.LAND,
        unlockTier = DifficultyTier.TRAINING,
        unlockCost = 0,
        perkName = "Dune Bite",
        perkDescription = "Confident sandy beach traction and smooth landings",
        baseSpeedStat = 72,
        baseHandlingStat = 86,
        baseBoostStat = 78,
        isProSpec = false
    ),
    ATV_PRO(
        displayName = "Dune Raid Pro-Spec",
        category = CraftCategory.LAND,
        unlockTier = DifficultyTier.PRO,
        unlockCost = 1150,
        perkName = "Summit Torque",
        perkDescription = "+20% steep incline climb speed & rapid Dirt Turbo",
        baseSpeedStat = 92,
        baseHandlingStat = 90,
        baseBoostStat = 92,
        isProSpec = true
    ),
    SEAPLANE_TRAINER(
        displayName = "Corsair Float Trainer",
        category = CraftCategory.AIR,
        unlockTier = DifficultyTier.TRAINING,
        unlockCost = 0,
        perkName = "Ground Effect",
        perkDescription = "Extra Wave-Skim lift & forgiving lagoon landings",
        baseSpeedStat = 78,
        baseHandlingStat = 88,
        baseBoostStat = 80,
        vesselType = VesselType.SEAPLANE,
        isProSpec = false
    ),
    SEAPLANE_PRO(
        displayName = "Corsair Pro-Aero",
        category = CraftCategory.AIR,
        unlockTier = DifficultyTier.PRO,
        unlockCost = 1500,
        perkName = "Skyline Afterburn",
        perkDescription = "+22% climb authority & double Wave-Skim boost charge",
        baseSpeedStat = 96,
        baseHandlingStat = 92,
        baseBoostStat = 96,
        vesselType = VesselType.SEAPLANE,
        isProSpec = true
    );

    companion object {
        fun boats(): List<CraftId> = entries.filter { it.category == CraftCategory.BOAT }
        fun landCraft(): List<CraftId> = entries.filter { it.category == CraftCategory.LAND }
        fun airCraft(): List<CraftId> = entries.filter { it.category == CraftCategory.AIR }
    }
}

data class CraftTuning(
    val craftId: CraftId,
    val engineLevel: Int = 1,
    val handlingLevel: Int = 1,
    val boostLevel: Int = 1
) {
    val speedMultiplier: Float get() = 1f + (engineLevel - 1) * 0.06f
    val handlingMultiplier: Float get() = 1f + (handlingLevel - 1) * 0.07f
    val boostMultiplier: Float get() = 1f + (boostLevel - 1) * 0.09f
}

enum class GateKind {
    WATER_SLALOM,
    LAND_CHECKPOINT,
    SUMMIT_FLAG,
    SKY_PYLON_RING,
    HOTSWAP_TO_BOAT,
    HOTSWAP_TO_FOOT,
    HOTSWAP_TO_ATV,
    HOTSWAP_TO_SEAPLANE
}

data class RaceGateDef(
    val x: Float,
    val z: Float,
    val targetAltitude: Float = 0f,
    val radius: Float = 14f,
    val kind: GateKind = GateKind.WATER_SLALOM,
    val coachTip: String? = null
)

data class RaceEventDef(
    val id: String,
    val discipline: RaceDiscipline,
    val tier: DifficultyTier,
    val title: String,
    val subtitle: String,
    val islandSummary: String,
    val laps: Int,
    val startDomain: ActiveDomain,
    val weatherPreset: SimulationPreset,
    val goldTimeSec: Float,
    val silverTimeSec: Float,
    val bronzeTimeSec: Float,
    val firstPlaceCredits: Int,
    val gates: List<RaceGateDef>,
    val trainingTip: String
)

enum class RacerAiPersonality(val displayName: String, val liveryIndex: Int) {
    WAVE_JUMPER("Koa \"Air\" Vance", 1),
    APEX_CARVER("Mina Sato", 2),
    STORM_BRUISER("Bram Calder", 3)
}

enum class RacePhase {
    IDLE,
    COUNTDOWN,
    RACING,
    FINISHED
}

enum class MedalTier(val rank: Int, val label: String) {
    NONE(0, "None"),
    BRONZE(1, "Bronze"),
    SILVER(2, "Silver"),
    GOLD(3, "Gold")
}

data class RacerMapDot(
    val id: Int,
    val name: String,
    val isPlayer: Boolean,
    val x: Float,
    val y: Float,
    val z: Float,
    val yawRad: Float,
    val domain: ActiveDomain,
    val liveryIndex: Int,
    val positionRank: Int
)

data class RaceResultSummary(
    val eventId: String,
    val discipline: RaceDiscipline,
    val tier: DifficultyTier,
    val playMode: RacePlayMode,
    val position: Int,
    val finishTimeSec: Float,
    val medal: MedalTier,
    val creditsEarned: Int,
    val isNewBestTime: Boolean,
    val unlockedNextTier: DifficultyTier? = null,
    val unlockedCraft: CraftId? = null,
    val bestStreak: Int = 0,
    val baseFinishCredits: Int = creditsEarned,
    val medalBonusCredits: Int = 0,
    val firstClearBonusCredits: Int = 0,
    val streakBonusCredits: Int = 0
)

data class RaceTelemetry(
    val phase: RacePhase = RacePhase.IDLE,
    val playMode: RacePlayMode = RacePlayMode.FREE_CRUISE,
    val eventId: String? = null,
    val discipline: RaceDiscipline = RaceDiscipline.BOAT,
    val tier: DifficultyTier = DifficultyTier.TRAINING,
    val activeDomain: ActiveDomain = ActiveDomain.BOAT,
    val countdownValue: Int = 0,
    val position: Int = 1,
    val totalRacers: Int = 4,
    val currentLap: Int = 1,
    val totalLaps: Int = 1,
    val currentGateIndex: Int = 0,
    val totalGates: Int = 0,
    val raceTimeSec: Float = 0f,
    val goldTimeSec: Float = 0f,
    val silverTimeSec: Float = 0f,
    val bronzeTimeSec: Float = 0f,
    val speedDisplay: Float = 0f,
    val speedUnit: String = "kt",
    val altitudeMeters: Float = 0f,
    val boostCharge: Float = 0.5f,
    val boostActive: Boolean = false,
    val streakCount: Int = 0,
    val isWrongWay: Boolean = false,
    val nextGateX: Float = 0f,
    val nextGateY: Float = 0f,
    val nextGateZ: Float = 0f,
    val nextGateDistMeters: Float = 0f,
    val nextGateBearingDeg: Float = 0f,
    val nextGateTargetAlt: Float = 0f,
    val nextGateKind: GateKind = GateKind.WATER_SLALOM,
    val nextGateScreenX: Float = 0.5f,
    val nextGateScreenY: Float = 0.5f,
    val nextGateOnScreen: Boolean = false,
    val nextGateInFront: Boolean = true,
    val nextGateAltDeltaMeters: Float = 0f,
    val calloutText: String? = null,
    val coachTip: String? = null,
    val hotSwapTimer: Float = 0f,
    val wakeSurfing: Boolean = false,
    val waveSkimming: Boolean = false,
    val isSwimming: Boolean = false,
    val seaplaneThrottle: Float = 0.78f,
    val playerPitchDeg: Float = 0f,
    val playerRollDeg: Float = 0f,
    val isCapsized: Boolean = false,
    val stabilityRisk: Float = 0f,
    val capsizeCause: String? = null,
    val rockRecoveryProgress: Float = 0f,
    val rockTargetDir: Int = 0,
    val playerX: Float = 0f,
    val playerY: Float = 0f,
    val playerZ: Float = 0f,
    val playerYawRad: Float = 0f,
    val racers: List<RacerMapDot> = emptyList(),
    val finishedResult: RaceResultSummary? = null
)

enum class AppScreen {
    TITLE,
    RACE_MODE_SELECT,
    GARAGE,
    RACING,
    RESULTS
}

enum class DebugConfigTab(val label: String) {
    CONTROLS("Controls"),
    PERFORMANCE("Perf"),
    OCEAN("Ocean"),
    SKY("Sky"),
    RACE_DEBUG("Tools")
}
