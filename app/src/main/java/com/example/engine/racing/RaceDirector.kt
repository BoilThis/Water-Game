package com.example.engine.racing

import com.example.engine.gl.CovePlacements
import com.example.engine.model.ActiveDomain
import com.example.engine.model.ArchipelagoDef
import com.example.engine.model.CraftCategory
import com.example.engine.model.CraftId
import com.example.engine.model.CraftTuning
import com.example.engine.model.DifficultyTier
import com.example.engine.model.GateKind
import com.example.engine.model.IslandTrailPath
import com.example.engine.model.MedalTier
import com.example.engine.model.RaceDiscipline
import com.example.engine.model.RaceEventDef
import com.example.engine.model.RaceGateDef
import com.example.engine.model.RacePhase
import com.example.engine.model.RacePlayMode
import com.example.engine.model.RaceResultSummary
import com.example.engine.model.RaceTelemetry
import com.example.engine.model.RacerAiPersonality
import com.example.engine.model.RacerMapDot
import com.example.engine.model.SimulationParams
import com.example.engine.model.VesselType
import com.example.engine.physics.BuoyancySolver
import com.example.engine.physics.WaterSurfaceField
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Authoritative race session manager for TideForge Racing.
 * Coordinates Championship (Player + 3 AI rivals), Time Trial, Free Cruise, and Live 3D Garage Showcase
 * across Boat, On-Foot/Wing-Chute, 4x4 ATV, and Amphibious Seaplane domains.
 */
class RaceDirector {

    val racers = mutableListOf<RacerEntity>()
    var activeEvent: RaceEventDef? = null
        private set
    var playMode: RacePlayMode = RacePlayMode.FREE_CRUISE
        private set
    var phase: RacePhase = RacePhase.IDLE
        private set

    var isTitleBackdrop: Boolean = true
        private set
    var isGarageShowcase: Boolean = false
        private set
    var garageShowcaseCraft: CraftId = CraftId.JET_SKI
        private set

    var invertPitch: Boolean = false
    var aiDifficultyOverride: DifficultyTier? = null

    private var countdownTimer: Float = 0f
    private var lastCountdownTickEmitted: Int = 4
    private var raceTimerSec: Float = 0f
    private var wrongWayTimer: Float = 0f
    private var playerWasCapsized: Boolean = false
    private var playerWasBoosting: Boolean = false
    private var calloutText: String? = null
    private var calloutTimer: Float = 0f
    private var activeCoachTip: String? = null
    private var coachTipTimer: Float = 0f
    private var lastResult: RaceResultSummary? = null

    /** Discrete gameplay feedback events drained by audio, haptics, and camera shake systems. */
    val feedbackEvents = ConcurrentLinkedQueue<RaceFeedbackEvent>()

    /** Active island jungle mud trail polyline (uploaded to terrain shader & queried by ATV physics). */
    val activeTrail: IslandTrailPath.ActiveTrailData = IslandTrailPath.ActiveTrailData()

    // Live camera-projected normalized screen coordinates of the single active next waypoint
    @Volatile var activeGateScreenX: Float = 0.5f
    @Volatile var activeGateScreenY: Float = 0.5f
    @Volatile var activeGateOnScreen: Boolean = false
    @Volatile var activeGateInFront: Boolean = true

    fun updateActiveGateProjection(screenX: Float, screenY: Float, onScreen: Boolean, inFront: Boolean) {
        activeGateScreenX = screenX
        activeGateScreenY = screenY
        activeGateOnScreen = onScreen
        activeGateInFront = inFront
    }

    // Persistent player loadout synced from ViewModel / Room
    private var loadoutBoat: CraftId = CraftId.JET_SKI
    private var loadoutLand: CraftId = CraftId.ATV_STOCK
    private var loadoutAir: CraftId = CraftId.SEAPLANE_TRAINER
    private var tunings: Map<CraftId, CraftTuning> = emptyMap()

    fun player(): RacerEntity? = racers.firstOrNull { it.isPlayer }

    fun updateLoadout(
        boat: CraftId,
        land: CraftId,
        air: CraftId,
        allTunings: Map<CraftId, CraftTuning>
    ) {
        loadoutBoat = boat
        loadoutLand = land
        loadoutAir = air
        tunings = allTunings
        player()?.let { p ->
            p.boatCraft = boat
            p.landCraft = land
            p.airCraft = air
            p.boatTuning = tuningFor(boat)
            p.landTuning = tuningFor(land)
            p.airTuning = tuningFor(air)
            p.boatBody?.let { b ->
                val t = p.activeTuning()
                b.speedMul = t.speedMultiplier
                b.handleMul = t.handlingMultiplier
                b.boostMul = t.boostMultiplier
            }
        }
    }

    private fun tuningFor(craftId: CraftId): CraftTuning = tunings[craftId] ?: CraftTuning(craftId)

    /**
     * Scenic live-water Title Screen backdrop: AI boats carving past Haven Highlands cove.
     */
    fun startTitleBackdrop(
        buoyancy: BuoyancySolver,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ) {
        buoyancy.clearAll()
        racers.clear()
        activeEvent = RaceEventCatalog.byId("boat_training")
        IslandTrailPath.rebuildForEvent(null, activeTrail)
        playMode = RacePlayMode.FREE_CRUISE
        phase = RacePhase.IDLE
        isTitleBackdrop = true
        isGarageShowcase = false
        lastResult = null
        calloutText = null
        activeCoachTip = null

        val demoCrafts = listOf(CraftId.HYDROPLANE, CraftId.INSHORE_TUNNEL, CraftId.OFFSHORE_VHULL)
        val startOffsets = listOf(-12f to 42f, 4f to 52f, 18f to 46f)
        for (i in demoCrafts.indices) {
            val craft = demoCrafts[i]
            val r = RacerEntity(
                index = i + 1,
                name = "Demo $i",
                isPlayer = false,
                liveryIndex = i,
                aiPersonality = RacerAiPersonality.entries[i % 3]
            )
            r.domain = ActiveDomain.BOAT
            r.boatCraft = craft
            r.aiSkillScale = 0.88f + i * 0.04f
            r.x = startOffsets[i].first
            r.z = startOffsets[i].second
            r.yaw = 0.9f
            r.boatBody = buoyancy.spawnRacingBoat(
                racerIndex = r.index,
                liveryIndex = r.liveryIndex,
                craftId = craft,
                vesselType = craft.vesselType ?: VesselType.JET_SKI,
                x = r.x,
                z = r.z,
                yaw = r.yaw,
                speedMul = 1f,
                handleMul = 1f,
                boostMul = 1f,
                surface = surface,
                params = params,
                simTime = simTime
            )
            r.syncFromBoatBody()
            racers.add(r)
        }
    }

    /**
     * Live 3D Garage Turntable showcasing the selected craft in Haven Highlands cove.
     */
    fun enterGarageShowcase(
        craftId: CraftId,
        buoyancy: BuoyancySolver,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ) {
        buoyancy.clearAll()
        racers.clear()
        activeEvent = null
        playMode = RacePlayMode.FREE_CRUISE
        phase = RacePhase.IDLE
        isTitleBackdrop = false
        isGarageShowcase = true
        garageShowcaseCraft = craftId
        lastResult = null
        calloutText = null
        activeCoachTip = null

        val p = RacerEntity(index = 0, name = "You", isPlayer = true, liveryIndex = 0)
        p.boatCraft = if (craftId.category == CraftCategory.BOAT) craftId else loadoutBoat
        p.landCraft = if (craftId.category == CraftCategory.LAND) craftId else loadoutLand
        p.airCraft = if (craftId.category == CraftCategory.AIR) craftId else loadoutAir

        when (craftId.category) {
            CraftCategory.BOAT -> {
                p.domain = ActiveDomain.BOAT
                p.x = 0f; p.z = 26f; p.yaw = 0.65f
                p.boatBody = buoyancy.spawnRacingBoat(
                    racerIndex = 0, liveryIndex = 0, craftId = craftId,
                    vesselType = craftId.vesselType ?: VesselType.JET_SKI,
                    x = p.x, z = p.z, yaw = p.yaw,
                    speedMul = 1f, handleMul = 1f, boostMul = 1f,
                    surface = surface, params = params, simTime = simTime
                )
                p.syncFromBoatBody()
            }
            CraftCategory.AIR -> {
                p.domain = ActiveDomain.SEAPLANE_WATER
                p.x = 0f; p.z = 30f; p.yaw = 0.72f
                p.boatBody = buoyancy.spawnRacingBoat(
                    racerIndex = 0, liveryIndex = 0, craftId = craftId,
                    vesselType = VesselType.SEAPLANE,
                    x = p.x, z = p.z, yaw = p.yaw,
                    speedMul = 1f, handleMul = 1f, boostMul = 1f,
                    surface = surface, params = params, simTime = simTime
                )
                p.syncFromBoatBody()
            }
            CraftCategory.LAND -> {
                p.domain = ActiveDomain.ISLAND_ATV
                p.x = 0f; p.z = -24f; p.yaw = 0.55f
                p.y = ArchipelagoDef.evalTerrainHeight(p.x, p.z)
            }
        }
        racers.add(p)
    }

    /**
     * Launches open-world Free Cruise across the 1.6 km 6-island archipelago.
     */
    fun startFreeCruise(
        initialDomain: ActiveDomain,
        buoyancy: BuoyancySolver,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ) {
        buoyancy.clearAll()
        racers.clear()
        activeEvent = null
        IslandTrailPath.rebuildForEvent(null, activeTrail)
        playMode = RacePlayMode.FREE_CRUISE
        phase = RacePhase.RACING
        isTitleBackdrop = false
        isGarageShowcase = false
        lastResult = null
        calloutText = "FREE CRUISE — EXPLORE ALL 6 ISLANDS"
        calloutTimer = 2.6f
        activeCoachTip = null
        coachTipTimer = 0f

        val p = createPlayerEntity()
        val haven = ArchipelagoDef.islands[0]
        when (initialDomain) {
            ActiveDomain.BOAT, ActiveDomain.SEAPLANE_WATER -> {
                p.domain = initialDomain
                p.x = haven.waterSpawnX
                p.z = haven.waterSpawnZ
                p.yaw = 0f
                val craft = if (initialDomain == ActiveDomain.BOAT) p.boatCraft else p.airCraft
                val vType = if (initialDomain == ActiveDomain.BOAT) (craft.vesselType ?: VesselType.JET_SKI) else VesselType.SEAPLANE
                val t = p.activeTuning()
                p.boatBody = buoyancy.spawnRacingBoat(
                    racerIndex = 0, liveryIndex = 0, craftId = craft, vesselType = vType,
                    x = p.x, z = p.z, yaw = p.yaw,
                    speedMul = t.speedMultiplier, handleMul = t.handlingMultiplier, boostMul = t.boostMultiplier,
                    surface = surface, params = params, simTime = simTime
                )
                p.syncFromBoatBody()
            }
            ActiveDomain.SEAPLANE_AIR -> {
                p.domain = ActiveDomain.SEAPLANE_AIR
                p.x = haven.waterSpawnX
                p.y = 22f
                p.z = haven.waterSpawnZ + 20f
                p.yaw = PI.toFloat()
                p.vx = 0f; p.vz = -28f
            }
            ActiveDomain.ISLAND_ATV, ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE -> {
                p.domain = if (initialDomain == ActiveDomain.WING_CHUTE) ActiveDomain.ON_FOOT else initialDomain
                p.x = haven.beachX
                p.z = haven.beachZ - 4f
                p.y = ArchipelagoDef.evalTerrainHeight(p.x, p.z)
                p.yaw = PI.toFloat()
            }
        }
        p.lastCheckpointX = p.x
        p.lastCheckpointY = p.y
        p.lastCheckpointZ = p.z
        p.lastCheckpointYaw = p.yaw
        p.lastCheckpointDomain = p.domain
        racers.add(p)
    }

    /**
     * Launches a Championship or Time Trial event from the 16-event catalog.
     */
    fun startRace(
        event: RaceEventDef,
        mode: RacePlayMode,
        buoyancy: BuoyancySolver,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ) {
        buoyancy.clearAll()
        racers.clear()
        activeEvent = event
        IslandTrailPath.rebuildForEvent(event, activeTrail)
        playMode = mode
        phase = RacePhase.COUNTDOWN
        countdownTimer = 3.2f
        lastCountdownTickEmitted = 4
        raceTimerSec = 0f
        wrongWayTimer = 0f
        playerWasCapsized = false
        playerWasBoosting = false
        feedbackEvents.clear()
        isTitleBackdrop = false
        isGarageShowcase = false
        lastResult = null
        calloutText = event.title.uppercase()
        calloutTimer = 2.2f
        activeCoachTip = event.trainingTip
        coachTipTimer = if (event.tier == DifficultyTier.TRAINING) 8.5f else 5.0f

        val g0 = event.gates.first()
        val g1 = event.gates.getOrElse(1) { g0 }
        // Start slightly behind gate 0 facing gate 0 -> gate 1
        val dirX = g1.x - g0.x
        val dirZ = g1.z - g0.z
        val dirLen = hypot(dirX, dirZ).coerceAtLeast(1f)
        val fwdX = dirX / dirLen
        val fwdZ = dirZ / dirLen
        val startYaw = atan2(fwdX, fwdZ)

        val backDist = when (event.startDomain) {
            ActiveDomain.SEAPLANE_AIR -> 52f
            ActiveDomain.BOAT, ActiveDomain.SEAPLANE_WATER -> 24f
            ActiveDomain.ISLAND_ATV -> 12f
            ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE -> 8f
        }
        val baseStartX = ArchipelagoDef.clampToWorld(g0.x - fwdX * backDist)
        val baseStartZ = ArchipelagoDef.clampToWorld(g0.z - fwdZ * backDist)
        val rightX = fwdZ
        val rightZ = -fwdX

        val racerCount = if (mode == RacePlayMode.CHAMPIONSHIP) 4 else 1
        val effectiveTier = aiDifficultyOverride ?: event.tier

        for (i in 0 until racerCount) {
            val racer = if (i == 0) {
                createPlayerEntity()
            } else {
                val pers = RacerAiPersonality.entries[(i - 1) % RacerAiPersonality.entries.size]
                RacerEntity(
                    index = i,
                    name = pers.displayName,
                    isPlayer = false,
                    liveryIndex = pers.liveryIndex,
                    aiPersonality = pers
                ).apply {
                    boatCraft = pickAiBoatCraft(event.tier, i)
                    landCraft = if (event.tier.index >= 2) CraftId.ATV_PRO else CraftId.ATV_STOCK
                    airCraft = if (event.tier.index >= 2) CraftId.SEAPLANE_PRO else CraftId.SEAPLANE_TRAINER
                    aiSkillScale = (effectiveTier.aiSkillBase + (i - 2) * 0.035f).coerceIn(0.68f, 1.15f)
                    aiLateralBias = (i - 2) * 2.8f
                }
            }

            val colOffset = when (i) {
                0 -> -1.5f
                1 -> 1.5f
                2 -> -4.2f
                else -> 4.2f
            }
            val rowOffset = (i / 2) * 5.2f
            val spacing = if (event.startDomain == ActiveDomain.SEAPLANE_AIR) 4.2f else if (event.startDomain == ActiveDomain.ON_FOOT) 1.3f else 2.2f

            var sx = ArchipelagoDef.clampToWorld(baseStartX + rightX * colOffset * spacing - fwdX * rowOffset)
            var sz = ArchipelagoDef.clampToWorld(baseStartZ + rightZ * colOffset * spacing - fwdZ * rowOffset)
            // Keep water starts in navigable water & land starts on dry, rock-free ground
            if (event.startDomain == ActiveDomain.BOAT || event.startDomain == ActiveDomain.SEAPLANE_WATER) {
                if (ArchipelagoDef.evalTerrainHeight(sx, sz) > -0.75f) {
                    sx = g0.x - fwdX * 14f + rightX * colOffset * 1.4f
                    sz = g0.z - fwdZ * 14f + rightZ * colOffset * 1.4f
                }
            } else if (event.startDomain == ActiveDomain.ISLAND_ATV || event.startDomain == ActiveDomain.ON_FOOT || event.startDomain == ActiveDomain.WING_CHUTE) {
                // Pull inward toward Gate 0 if an outer grid slot dips into shallow water or shoreline
                for (step in 0 until 6) {
                    if (ArchipelagoDef.evalTerrainHeight(sx, sz) >= 0.35f) break
                    sx = sx * 0.65f + g0.x * 0.35f
                    sz = sz * 0.65f + g0.z * 0.35f
                }
                // Push clear of any coastal boulder so nobody spawns embedded in rock
                for (rock in CovePlacements.coveRockObstacles) {
                    val rdx = sx - rock.x
                    val rdz = sz - rock.z
                    val minClear = rock.radius + 2.0f
                    val d2 = rdx * rdx + rdz * rdz
                    if (d2 < minClear * minClear && d2 > 1e-4f) {
                        val dist = sqrt(d2)
                        sx = rock.x + (rdx / dist) * minClear
                        sz = rock.z + (rdz / dist) * minClear
                    }
                }
            }

            racer.domain = event.startDomain
            racer.x = sx
            racer.z = sz
            racer.yaw = startYaw
            racer.boostCharge = 0.55f
            racer.currentLap = 1
            racer.currentGateIndex = 0
            racer.totalGatesCleared = 0
            racer.finished = false

            when (event.startDomain) {
                ActiveDomain.BOAT, ActiveDomain.SEAPLANE_WATER -> {
                    val craft = if (event.startDomain == ActiveDomain.BOAT) racer.boatCraft else racer.airCraft
                    val vType = if (event.startDomain == ActiveDomain.BOAT) (craft.vesselType ?: VesselType.JET_SKI) else VesselType.SEAPLANE
                    val t = racer.activeTuning()
                    val skillMul = if (racer.isPlayer) 1f else racer.aiSkillScale
                    racer.boatBody = buoyancy.spawnRacingBoat(
                        racerIndex = racer.index,
                        liveryIndex = racer.liveryIndex,
                        craftId = craft,
                        vesselType = vType,
                        x = sx, z = sz, yaw = startYaw,
                        speedMul = t.speedMultiplier * skillMul,
                        handleMul = t.handlingMultiplier,
                        boostMul = t.boostMultiplier,
                        surface = surface, params = params, simTime = simTime
                    )
                    racer.syncFromBoatBody()
                }
                ActiveDomain.SEAPLANE_AIR -> {
                    racer.y = max(g0.targetAltitude, 16f) + (i * 1.5f)
                    // Hold stationary in aerial grid formation during 3-2-1 countdown; surge forward on GO!
                    racer.vx = 0f
                    racer.vy = 0f
                    racer.vz = 0f
                }
                ActiveDomain.ISLAND_ATV, ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE -> {
                    racer.y = max(ArchipelagoDef.evalTerrainHeight(sx, sz), 0.1f)
                }
            }

            racer.lastCheckpointX = racer.x
            racer.lastCheckpointY = racer.y
            racer.lastCheckpointZ = racer.z
            racer.lastCheckpointYaw = racer.yaw
            racer.lastCheckpointDomain = racer.domain
            racers.add(racer)
        }
    }

    private fun createPlayerEntity(): RacerEntity = RacerEntity(
        index = 0, name = "You", isPlayer = true, liveryIndex = 0
    ).apply {
        boatCraft = loadoutBoat
        landCraft = loadoutLand
        airCraft = loadoutAir
        boatTuning = tuningFor(loadoutBoat)
        landTuning = tuningFor(loadoutLand)
        airTuning = tuningFor(loadoutAir)
    }

    private fun pickAiBoatCraft(tier: DifficultyTier, idx: Int): CraftId = when (tier) {
        DifficultyTier.TRAINING -> if (idx == 1) CraftId.INSHORE_TUNNEL else CraftId.JET_SKI
        DifficultyTier.AMATEUR -> if (idx == 1) CraftId.HYDROPLANE else CraftId.INSHORE_TUNNEL
        DifficultyTier.PRO -> if (idx == 2) CraftId.OFFSHORE_VHULL else CraftId.HYDROPLANE
        DifficultyTier.EXPERT -> if (idx == 1) CraftId.HYDROPLANE else CraftId.OFFSHORE_VHULL
    }

    /**
     * Free Cruise / Debug instant domain & craft swap at the player's current location.
     */
    fun swapPlayerDomain(
        targetDomain: ActiveDomain,
        buoyancy: BuoyancySolver,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ) {
        val p = player() ?: return
        transitionRacerDomain(p, targetDomain, centerBonus = false, buoyancy = buoyancy, surface = surface, params = params, simTime = simTime)
        showCallout("SWITCHED TO ${targetDomain.label.uppercase()}")
    }

    /**
     * Teleports the player to any world (x, z) — used by the Full 1.6 km Archipelago Map & Debug Config.
     */
    fun teleportPlayer(
        worldX: Float,
        worldZ: Float,
        forceDomain: ActiveDomain? = null,
        buoyancy: BuoyancySolver,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ) {
        val p = player() ?: return
        val cx = ArchipelagoDef.clampToWorld(worldX)
        val cz = ArchipelagoDef.clampToWorld(worldZ)
        val terrainY = ArchipelagoDef.evalTerrainHeight(cx, cz)
        val desiredDomain = forceDomain ?: when {
            p.domain == ActiveDomain.SEAPLANE_AIR -> ActiveDomain.SEAPLANE_AIR
            terrainY > 0.35f -> if (p.domain == ActiveDomain.ON_FOOT) ActiveDomain.ON_FOOT else ActiveDomain.ISLAND_ATV
            else -> if (p.domain == ActiveDomain.SEAPLANE_WATER) ActiveDomain.SEAPLANE_WATER else ActiveDomain.BOAT
        }

        buoyancy.removeBody(p.boatBody)
        p.boatBody = null
        p.x = cx
        p.z = cz
        p.vx = 0f; p.vy = 0f; p.vz = 0f
        p.domain = desiredDomain

        when (desiredDomain) {
            ActiveDomain.BOAT, ActiveDomain.SEAPLANE_WATER -> {
                val craft = if (desiredDomain == ActiveDomain.BOAT) p.boatCraft else p.airCraft
                val vType = if (desiredDomain == ActiveDomain.BOAT) (craft.vesselType ?: VesselType.JET_SKI) else VesselType.SEAPLANE
                val t = p.activeTuning()
                p.boatBody = buoyancy.spawnRacingBoat(
                    racerIndex = 0, liveryIndex = 0, craftId = craft, vesselType = vType,
                    x = cx, z = cz, yaw = p.yaw,
                    speedMul = t.speedMultiplier, handleMul = t.handlingMultiplier, boostMul = t.boostMultiplier,
                    surface = surface, params = params, simTime = simTime
                )
                p.syncFromBoatBody()
            }
            ActiveDomain.SEAPLANE_AIR -> {
                p.y = max(terrainY + 18f, 26f)
                p.vx = sin(p.yaw) * 28f
                p.vz = cos(p.yaw) * 28f
            }
            ActiveDomain.ISLAND_ATV, ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE -> {
                p.y = max(terrainY, 0.15f)
            }
        }
        p.lastCheckpointX = p.x
        p.lastCheckpointY = p.y
        p.lastCheckpointZ = p.z
        p.lastCheckpointYaw = p.yaw
        p.lastCheckpointDomain = p.domain
        showCallout("WARPED TO ${ArchipelagoDef.nearestIsland(cx, cz).name.uppercase()}")
    }

    /**
     * Player Recover button: snaps back to last cleared checkpoint / safe ground or water.
     */
    fun recoverPlayer(
        buoyancy: BuoyancySolver,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ) {
        val p = player() ?: return
        if (p.isCapsized) {
            // Instant upright recovery right in place so the Recover button acts as an immediate capsize fallback
            p.clearCapsizeState()
            val b = p.boatBody
            if (b != null) {
                val waterY = surface.sampleWater(b.x, b.z, simTime, params).height
                b.y = max(b.y, waterY + 0.55f)
                b.vy = 1.6f
                b.vx *= 0.45f
                b.vz *= 0.45f
                buoyancy.emitSplashBurst(b.x, waterY + 0.12f, b.z, count = 14, strength = 1.8f)
                p.syncFromBoatBody()
            } else {
                val groundY = ArchipelagoDef.evalTerrainHeight(p.x, p.z)
                p.y = max(p.y, groundY + 0.55f)
                p.vy = 2.2f
                p.vx *= 0.45f
                p.vz *= 0.45f
            }
            showCallout("UPRIGHT! BACK ON POWER!")
            feedbackEvents.add(RaceFeedbackEvent.UprightRecovered)
            playerWasCapsized = false
            return
        }
        p.clearCapsizeState()
        teleportPlayer(p.lastCheckpointX, p.lastCheckpointZ, p.lastCheckpointDomain, buoyancy, surface, params, simTime)
        p.yaw = p.lastCheckpointYaw
        p.boatBody?.yaw = p.lastCheckpointYaw
        showCallout("RECOVERED TO TRACK")
    }

    /**
     * Step 1 (before BuoyancySolver.step): write player & AI inputs into BuoyantBodies.
     */
    fun stepPreBuoyancy(
        dt: Float,
        playerThrottle: Float,
        playerSteer: Float,
        playerBoostPressed: Boolean,
        playerAirThrottle: Float = 0.78f
    ) {
        if (isGarageShowcase) {
            for (r in racers) {
                r.boatBody?.let {
                    it.inputThrottle = 0f
                    it.inputSteer = 0f
                    it.boostActive = false
                    it.vx *= 0.88f
                    it.vz *= 0.88f
                }
            }
            return
        }

        if (phase == RacePhase.COUNTDOWN) {
            countdownTimer -= dt
            val tickNow = kotlin.math.ceil(countdownTimer.toDouble()).toInt().coerceIn(0, 3)
            if (tickNow in 1..3 && tickNow < lastCountdownTickEmitted) {
                lastCountdownTickEmitted = tickNow
                feedbackEvents.add(RaceFeedbackEvent.CountdownTick(tickNow))
            }
            if (countdownTimer <= 0f) {
                phase = RacePhase.RACING
                showCallout("GO!")
                dismissCoachTip()
                feedbackEvents.add(RaceFeedbackEvent.RaceGo)
                // Launch airborne seaplanes cleanly in tight formation the instant GO fires!
                for (r in racers) {
                    if (r.domain == ActiveDomain.SEAPLANE_AIR) {
                        r.vx = sin(r.yaw) * 26f
                        r.vz = cos(r.yaw) * 26f
                        r.vy = 0f
                    }
                }
            }
            for (r in racers) {
                r.inputThrottle = 0f
                r.inputSteer = 0f
                r.inputBoostPressed = false
                r.boostActive = false
                if (r.domain == ActiveDomain.SEAPLANE_AIR && phase == RacePhase.COUNTDOWN) {
                    r.vx = 0f; r.vy = 0f; r.vz = 0f
                }
                r.boatBody?.let {
                    it.inputThrottle = 0f
                    it.inputSteer = 0f
                    it.boostActive = false
                    it.vx *= 0.82f
                    it.vz *= 0.82f
                }
            }
            return
        }

        if (phase == RacePhase.RACING && playMode != RacePlayMode.FREE_CRUISE) {
            raceTimerSec += dt
        }

        for (r in racers) {
            if (r.isPlayer && !r.finished) {
                r.inputThrottle = playerThrottle
                r.inputSteer = playerSteer
                r.inputBoostPressed = playerBoostPressed
                r.airThrottle = playerAirThrottle.coerceIn(0f, 1f)
            } else {
                computeAiInputs(r, dt)
            }

            // Update boost tank & surge state
            if (r.hotSwapTimer > 0f) {
                r.hotSwapTimer = (r.hotSwapTimer - dt).coerceAtLeast(0f)
            }
            val wantBoost = r.inputBoostPressed && r.boostCharge > 0.04f && !r.isCapsized
            if (wantBoost) {
                r.boostActive = true
                r.boostCharge = (r.boostCharge - dt * 0.34f).coerceAtLeast(0f)
            } else {
                r.boostActive = false
                // Gentle passive regen + faster regen when wake-surfing
                val passive = if (r.wakeSurfing) 0.14f else 0.055f
                r.boostCharge = (r.boostCharge + dt * passive).coerceAtMost(1f)
            }
            if (r.isPlayer) {
                if (r.boostActive && !playerWasBoosting) {
                    feedbackEvents.add(RaceFeedbackEvent.BoostIgnite)
                }
                playerWasBoosting = r.boostActive
            }

            r.boatBody?.let { b ->
                // In SEAPLANE_WATER, forward engine thrust comes from the dedicated aviation throttle slider!
                b.inputThrottle = if (r.domain == ActiveDomain.SEAPLANE_WATER) r.airThrottle else r.inputThrottle
                b.inputSteer = r.inputSteer
                b.boostActive = r.boostActive
            }
        }
    }

    /**
     * Step 2 (after BuoyancySolver.step): sync boat bodies, step Land & Air racers, check gates,
     * transitions, wave-jump rewards, and standings.
     */
    fun stepPostBuoyancy(
        dt: Float,
        simTime: Float,
        params: SimulationParams,
        surface: WaterSurfaceField,
        buoyancy: BuoyancySolver
    ) {
        if (calloutTimer > 0f) {
            calloutTimer = (calloutTimer - dt).coerceAtLeast(0f)
            if (calloutTimer <= 0f) calloutText = null
        }
        if (coachTipTimer > 0f) {
            coachTipTimer = (coachTipTimer - dt).coerceAtLeast(0f)
            if (coachTipTimer <= 0f) activeCoachTip = null
        }

        if (isGarageShowcase) {
            player()?.syncFromBoatBody()
            return
        }

        for (r in racers) {
            when (r.domain) {
                ActiveDomain.BOAT -> {
                    r.syncFromBoatBody()
                    val body = r.boatBody
                    if (body != null) {
                        if (body.landedJumpAirTime > 0.28f) {
                            val air = body.landedJumpAirTime
                            body.landedJumpAirTime = 0f
                            val perkMul = if (r.boatCraft == CraftId.HYDROPLANE) 1.25f else 1.0f
                            val bonus = (0.14f + (air - 0.28f) * 0.28f).coerceIn(0.14f, 0.34f) * perkMul
                            r.boostCharge = (r.boostCharge + bonus).coerceAtMost(1f)
                            if (r.isPlayer) {
                                showCallout("WAVE JUMP +${(bonus * 100).toInt()}% BOOST!")
                                feedbackEvents.add(RaceFeedbackEvent.LandingImpact((air / 1.1f).coerceIn(0.35f, 1f), isWater = true))
                            }
                        }
                        if (body.lastCollisionImpact > 1.8f) {
                            val imp = body.lastCollisionImpact
                            body.lastCollisionImpact = 0f
                            if (r.isPlayer) {
                                feedbackEvents.add(RaceFeedbackEvent.CollisionBump(((imp - 1.5f) / 6.5f).coerceIn(0.25f, 1f)))
                            }
                        }
                        if (body.justRightedFromCapsize) {
                            body.justRightedFromCapsize = false
                            if (r.isPlayer) {
                                showCallout("UPRIGHT! BACK ON POWER!")
                                feedbackEvents.add(RaceFeedbackEvent.UprightRecovered)
                            }
                        }
                    }
                    if (r.isPlayer && r.wakeSurfing && calloutTimer <= 0f) {
                        showCallout("WAKE SURF SLIPSTREAM!", duration = 1.0f)
                    }
                }
                ActiveDomain.SEAPLANE_WATER -> {
                    r.syncFromBoatBody()
                    val body = r.boatBody
                    if (body != null && body.lastCollisionImpact > 1.8f) {
                        val imp = body.lastCollisionImpact
                        body.lastCollisionImpact = 0f
                        if (r.isPlayer) {
                            feedbackEvents.add(RaceFeedbackEvent.CollisionBump(((imp - 1.5f) / 6.5f).coerceIn(0.25f, 1f)))
                        }
                    }
                    if (phase == RacePhase.RACING || playMode == RacePlayMode.FREE_CRUISE) {
                        val nextGate = currentGateFor(r)
                        val wantLift = if (r.isPlayer) {
                            r.airThrottle >= 0.78f || r.inputBoostPressed
                        } else {
                            nextGate == null || nextGate.kind == GateKind.SKY_PYLON_RING
                        }
                        if (SeaplaneController.checkWaterTakeoff(r, dt, buoyancy, wantLift, invertPitch) && r.isPlayer) {
                            showCallout("AIRBORNE!")
                            feedbackEvents.add(RaceFeedbackEvent.HotSwapBlast(ActiveDomain.SEAPLANE_AIR))
                        }
                    }
                }
                ActiveDomain.SEAPLANE_AIR -> {
                    // Hold airborne seaplanes steady on their start grid during 3-2-1 countdown!
                    if (phase != RacePhase.COUNTDOWN) {
                        val nextGate = currentGateFor(r)
                        val targetPitchOverride = if (!r.isPlayer && nextGate != null) {
                            val targetAlt = max(nextGate.targetAltitude, ArchipelagoDef.evalTerrainHeight(nextGate.x, nextGate.z) + 5f)
                            ((targetAlt - r.y) / 16f).coerceIn(-0.85f, 0.90f)
                        } else null
                        val allowSplash = r.isPlayer && r.airThrottle < 0.34f
                        val splashed = SeaplaneController.stepAirborne(
                            racer = r, dt = dt, simTime = simTime, params = params,
                            surface = surface, buoyancy = buoyancy,
                            invertPitch = invertPitch,
                            targetPitchOverride = targetPitchOverride,
                            allowSplashdown = allowSplash
                        )
                        if (splashed && r.isPlayer) {
                            showCallout("LAGOON SPLASHDOWN!")
                            feedbackEvents.add(RaceFeedbackEvent.LandingImpact(0.65f, isWater = true))
                        } else if (r.isPlayer && r.waveSkimming && calloutTimer <= 0f) {
                            showCallout("WAVE-SKIM BOOST!", duration = 1.0f)
                        }
                    }
                }
                ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE, ActiveDomain.ISLAND_ATV -> {
                    if (phase != RacePhase.COUNTDOWN) {
                        LandRacerController.step(r, dt, simTime, params, surface, buoyancy, trail = activeTrail)
                    }
                }
            }

            // Drain non-boat player impact & capsize-transition feedback signals
            if (r.isPlayer) {
                if (r.lastHardLandingImpact > 3.0f) {
                    val imp = r.lastHardLandingImpact
                    r.lastHardLandingImpact = 0f
                    feedbackEvents.add(
                        RaceFeedbackEvent.LandingImpact(
                            intensity = ((imp - 2.5f) / 7.0f).coerceIn(0.28f, 1f),
                            isWater = r.domain == ActiveDomain.SEAPLANE_WATER || r.domain == ActiveDomain.BOAT
                        )
                    )
                }
                if (r.lastCollisionImpact > 2.0f) {
                    val imp = r.lastCollisionImpact
                    r.lastCollisionImpact = 0f
                    feedbackEvents.add(RaceFeedbackEvent.CollisionBump(((imp - 1.5f) / 7.5f).coerceIn(0.25f, 1f)))
                }
                if (r.justRightedFromCapsize) {
                    r.justRightedFromCapsize = false
                    showCallout("UPRIGHT! BACK ON POWER!")
                    feedbackEvents.add(RaceFeedbackEvent.UprightRecovered)
                }
                if (r.isCapsized && !playerWasCapsized) {
                    feedbackEvents.add(RaceFeedbackEvent.CapsizeTriggered)
                }
                playerWasCapsized = r.isCapsized
            }

            // Gate progression & Hot-Swap Transition Arches
            val ev = activeEvent
            if (ev != null && (phase == RacePhase.RACING || isTitleBackdrop) && !r.finished) {
                checkGateClearance(r, ev, buoyancy, surface, params, simTime)
                if (!r.isPlayer) {
                    checkAiStuckRecovery(r, dt, buoyancy, surface, params, simTime)
                }
            }
        }

        // Update Wrong-Way detection for active racing player
        val p = player()
        val ev = activeEvent
        if (p != null && ev != null && phase == RacePhase.RACING && playMode != RacePlayMode.FREE_CRUISE && !p.finished && !p.isCapsized) {
            val gate = ev.gates[p.currentGateIndex % ev.gates.size]
            val dx = gate.x - p.x
            val dz = gate.z - p.z
            val gateDist = hypot(dx, dz)
            val targetYaw = atan2(dx, dz)
            var diff = targetYaw - p.yaw
            while (diff > PI) diff -= (2.0 * PI).toFloat()
            while (diff < -PI) diff += (2.0 * PI).toFloat()
            val relDeg = abs(Math.toDegrees(diff.toDouble()).toFloat())
            if (relDeg > 118f && p.horizSpeedMps() > 2.2f && gateDist > gate.radius * 1.4f) {
                wrongWayTimer = (wrongWayTimer + dt).coerceAtMost(5f)
            } else {
                wrongWayTimer = (wrongWayTimer - dt * 3.0f).coerceAtLeast(0f)
            }
        } else {
            wrongWayTimer = 0f
        }

        if (activeEvent != null && !isTitleBackdrop) {
            updateRankings()
        }
    }

    private fun currentGateFor(racer: RacerEntity): RaceGateDef? {
        val ev = activeEvent ?: return null
        if (ev.gates.isEmpty()) return null
        return ev.gates[racer.currentGateIndex % ev.gates.size]
    }

    private fun gateWorldY(gate: RaceGateDef): Float = when (gate.kind) {
        GateKind.SKY_PYLON_RING -> max(gate.targetAltitude, ArchipelagoDef.evalTerrainHeight(gate.x, gate.z) + 5f)
        GateKind.LAND_CHECKPOINT, GateKind.SUMMIT_FLAG ->
            max(ArchipelagoDef.evalTerrainHeight(gate.x, gate.z), 0f) + max(gate.targetAltitude, 0f)
        GateKind.HOTSWAP_TO_FOOT, GateKind.HOTSWAP_TO_ATV, GateKind.HOTSWAP_TO_BOAT, GateKind.HOTSWAP_TO_SEAPLANE ->
            max(ArchipelagoDef.evalTerrainHeight(gate.x, gate.z), 0f)
        GateKind.WATER_SLALOM -> 0.5f
    }

    private fun checkGateClearance(
        racer: RacerEntity,
        event: RaceEventDef,
        buoyancy: BuoyancySolver,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ) {
        val gate = event.gates[racer.currentGateIndex]
        val dx = racer.x - gate.x
        val dz = racer.z - gate.z
        val horizDist = hypot(dx, dz)

        val cleared = when (gate.kind) {
            GateKind.SKY_PYLON_RING -> {
                val gy = gateWorldY(gate)
                val dy = abs(racer.y - gy)
                horizDist <= gate.radius + 4f && dy <= (gate.radius * 0.85f + 5f)
            }
            else -> horizDist <= gate.radius
        }
        if (!cleared) return

        // Center-line bonus for clean gate & Hot-Swap Arch entries
        val centerBonus = horizDist <= gate.radius * 0.52f
        racer.streakCount++
        if (racer.streakCount > racer.bestStreak) racer.bestStreak = racer.streakCount
        racer.totalGatesCleared++
        racer.stuckTimer = 0f

        val gateBoostReward = if (centerBonus) 0.16f else 0.08f
        racer.boostCharge = (racer.boostCharge + gateBoostReward).coerceAtMost(1f)

        // Handle Summit Wing-Chute auto-deploy & Hot-Swap Transition Arches!
        var isHotSwapGate = false
        when (gate.kind) {
            GateKind.SUMMIT_FLAG -> {
                if (racer.domain == ActiveDomain.ON_FOOT) {
                    racer.domain = ActiveDomain.WING_CHUTE
                    racer.wingChuteDeployed = true
                    racer.y += 2.2f
                    racer.vy = 2.0f
                    isHotSwapGate = true
                    if (racer.isPlayer) {
                        showCallout("WING-CHUTE OPEN!")
                        feedbackEvents.add(RaceFeedbackEvent.HotSwapBlast(ActiveDomain.WING_CHUTE))
                    }
                }
            }
            GateKind.HOTSWAP_TO_FOOT -> {
                isHotSwapGate = true
                transitionRacerDomain(racer, ActiveDomain.ON_FOOT, centerBonus, buoyancy, surface, params, simTime)
                if (racer.isPlayer) {
                    showCallout(if (centerBonus) "HOT-SWAP BOOST! SPRINT!" else "HOT-SWAP: ON FOOT!")
                    feedbackEvents.add(RaceFeedbackEvent.HotSwapBlast(ActiveDomain.ON_FOOT))
                }
            }
            GateKind.HOTSWAP_TO_ATV -> {
                isHotSwapGate = true
                transitionRacerDomain(racer, ActiveDomain.ISLAND_ATV, centerBonus, buoyancy, surface, params, simTime)
                if (racer.isPlayer) {
                    showCallout(if (centerBonus) "HOT-SWAP BOOST! 4x4 ATV!" else "HOT-SWAP: 4x4 ATV!")
                    feedbackEvents.add(RaceFeedbackEvent.HotSwapBlast(ActiveDomain.ISLAND_ATV))
                }
            }
            GateKind.HOTSWAP_TO_BOAT -> {
                isHotSwapGate = true
                transitionRacerDomain(racer, ActiveDomain.BOAT, centerBonus, buoyancy, surface, params, simTime)
                if (racer.isPlayer) {
                    showCallout(if (centerBonus) "HOT-SWAP BOOST! FULL THROTTLE!" else "HOT-SWAP: BOAT!")
                    feedbackEvents.add(RaceFeedbackEvent.HotSwapBlast(ActiveDomain.BOAT))
                }
            }
            GateKind.HOTSWAP_TO_SEAPLANE -> {
                isHotSwapGate = true
                transitionRacerDomain(racer, ActiveDomain.SEAPLANE_AIR, centerBonus, buoyancy, surface, params, simTime)
                if (racer.isPlayer) {
                    showCallout(if (centerBonus) "AIR LAUNCH BOOST!" else "HOT-SWAP: SEAPLANE!")
                    feedbackEvents.add(RaceFeedbackEvent.HotSwapBlast(ActiveDomain.SEAPLANE_AIR))
                }
            }
            else -> {
                if (racer.isPlayer && racer.streakCount >= 3 && racer.streakCount % 2 == 1) {
                    showCallout("STREAK x${racer.streakCount.coerceAtMost(5)}!")
                }
            }
        }

        if (racer.isPlayer && !isHotSwapGate) {
            feedbackEvents.add(RaceFeedbackEvent.GateCleared(racer.streakCount, centerBonus))
        }

        // Save checkpoint
        racer.lastCheckpointX = racer.x
        racer.lastCheckpointY = racer.y
        racer.lastCheckpointZ = racer.z
        racer.lastCheckpointYaw = racer.yaw
        racer.lastCheckpointDomain = racer.domain

        // Advance gate / lap / finish
        val nextIndex = racer.currentGateIndex + 1
        if (nextIndex >= event.gates.size) {
            if (isTitleBackdrop) {
                racer.currentGateIndex = 0
                return
            }
            if (racer.currentLap < event.laps) {
                racer.currentLap++
                racer.currentGateIndex = 0
                if (racer.isPlayer) {
                    showCallout("FINAL LAP!")
                    feedbackEvents.add(RaceFeedbackEvent.LapCompleted)
                }
            } else {
                racer.finished = true
                racer.finishTimeSec = raceTimerSec
                if (racer.isPlayer) {
                    finalizePlayerRace(racer, event)
                }
            }
        } else {
            racer.currentGateIndex = nextIndex
        }
    }

    /**
     * 0.35s momentum-preserving Hot-Swap Transition Arch between Sea, Land, and Air.
     */
    private fun transitionRacerDomain(
        racer: RacerEntity,
        targetDomain: ActiveDomain,
        centerBonus: Boolean,
        buoyancy: BuoyancySolver,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ) {
        val carriedSpeed = max(racer.horizSpeedMps(), 10.5f) * (if (centerBonus) 1.24f else 1.0f)
        if (centerBonus) {
            racer.boostCharge = (racer.boostCharge + 0.22f).coerceAtMost(1f)
        }
        racer.hotSwapTimer = 0.35f

        buoyancy.removeBody(racer.boatBody)
        racer.boatBody = null
        racer.domain = targetDomain
        racer.wingChuteDeployed = false

        val sinY = sin(racer.yaw)
        val cosY = cos(racer.yaw)

        when (targetDomain) {
            ActiveDomain.BOAT, ActiveDomain.SEAPLANE_WATER -> {
                // Nudge slightly seaward if arch sat on shoreline sand
                var bx = racer.x
                var bz = racer.z
                for (step in 0 until 8) {
                    if (ArchipelagoDef.evalTerrainHeight(bx, bz) < -0.65f) break
                    bx += sinY * 2.5f
                    bz += cosY * 2.5f
                }
                val craft = if (targetDomain == ActiveDomain.BOAT) racer.boatCraft else racer.airCraft
                val vType = if (targetDomain == ActiveDomain.BOAT) (craft.vesselType ?: VesselType.JET_SKI) else VesselType.SEAPLANE
                val t = racer.activeTuning()
                val skillMul = if (racer.isPlayer) 1f else racer.aiSkillScale
                val body = buoyancy.spawnRacingBoat(
                    racerIndex = racer.index, liveryIndex = racer.liveryIndex, craftId = craft, vesselType = vType,
                    x = bx, z = bz, yaw = racer.yaw,
                    speedMul = t.speedMultiplier * skillMul,
                    handleMul = t.handlingMultiplier,
                    boostMul = t.boostMultiplier,
                    surface = surface, params = params, simTime = simTime
                )
                body.vx = sinY * carriedSpeed.coerceAtMost(20f)
                body.vz = cosY * carriedSpeed.coerceAtMost(20f)
                racer.boatBody = body
                racer.syncFromBoatBody()
                buoyancy.emitSplashBurst(bx, 0.2f, bz, count = 12, strength = 1.8f)
            }
            ActiveDomain.SEAPLANE_AIR -> {
                racer.y = max(ArchipelagoDef.evalTerrainHeight(racer.x, racer.z) + 6f, 9f)
                val airLaunch = max(carriedSpeed, 28f)
                racer.vx = sinY * airLaunch
                racer.vz = cosY * airLaunch
                racer.vy = 5.5f
                racer.pitch = 0.22f
                buoyancy.emitSplashBurst(racer.x, 0.3f, racer.z, count = 14, strength = 2.0f)
            }
            ActiveDomain.ISLAND_ATV, ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE -> {
                val gy = max(ArchipelagoDef.evalTerrainHeight(racer.x, racer.z), 0.1f)
                racer.y = gy
                val landCarry = carriedSpeed.coerceIn(8f, if (targetDomain == ActiveDomain.ISLAND_ATV) 20f else 13f)
                racer.vx = sinY * landCarry
                racer.vz = cosY * landCarry
                racer.vy = 0f
            }
        }
    }

    private fun computeAiInputs(racer: RacerEntity, dt: Float) {
        val gate = currentGateFor(racer) ?: return
        val nextGateIdx = (racer.currentGateIndex + 1) % (activeEvent?.gates?.size ?: 1)
        val nextGate = activeEvent?.gates?.getOrNull(nextGateIdx)

        // Blend slightly toward next gate for smooth apex carving
        var targetX = gate.x + racer.aiLateralBias
        var targetZ = gate.z
        val distToGate = hypot(targetX - racer.x, targetZ - racer.z)
        if (nextGate != null && distToGate < 26f) {
            val blend = (1f - distToGate / 26f) * 0.25f
            targetX += (nextGate.x - gate.x) * blend
            targetZ += (nextGate.z - gate.z) * blend
        }

        val dx = targetX - racer.x
        val dz = targetZ - racer.z
        val desiredYaw = atan2(dx, dz)
        var yawDiff = desiredYaw - racer.yaw
        while (yawDiff > PI) yawDiff -= (2.0 * PI).toFloat()
        while (yawDiff < -PI) yawDiff += (2.0 * PI).toFloat()

        // Negative steer turns right (+yaw in our coordinate frame), positive turns left
        val steerGain = when (racer.aiPersonality) {
            RacerAiPersonality.APEX_CARVER -> 1.85f
            RacerAiPersonality.WAVE_JUMPER -> 1.50f
            RacerAiPersonality.STORM_BRUISER -> 1.35f
            null -> 1.55f
        }
        // Distance-damped pack pacing keeps wheel-to-wheel tension exciting without unfair runaway gaps
        val playerRef = player()
        var packPaceMul = 1.0f
        var playerAhead = false
        if (playerRef != null && !isTitleBackdrop && !playerRef.finished) {
            val gateDelta = playerRef.totalGatesCleared - racer.totalGatesCleared
            playerAhead = gateDelta > 0
            packPaceMul = when {
                gateDelta <= -2 -> 0.87f // AI well ahead (e.g. player capsized) -> ease slightly
                gateDelta == -1 -> 0.94f
                gateDelta >= 2 -> 1.06f  // AI far behind -> push harder to keep pressure on
                else -> 1.0f
            }
        }

        racer.inputSteer = (-yawDiff * steerGain).coerceIn(-1f, 1f)
        val turnSlowdown = (1f - (abs(yawDiff) / 2.2f)).coerceIn(0.45f, 1f)
        racer.inputThrottle = (0.94f * turnSlowdown * packPaceMul).coerceIn(0.45f, 1f)
        racer.airThrottle = (0.86f * turnSlowdown * packPaceMul).coerceIn(0.56f, 0.96f)

        // Personality boost usage + fair rubber-banding for exciting pack finishes
        racer.inputBoostPressed = abs(yawDiff) < 0.26f && (
            (racer.boostCharge > 0.68f && distToGate > 45f && packPaceMul >= 0.94f) ||
            (playerAhead && racer.boostCharge > 0.35f)
        )
    }

    private fun checkAiStuckRecovery(
        racer: RacerEntity,
        dt: Float,
        buoyancy: BuoyancySolver,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ) {
        if (racer.horizSpeedMps() < 1.35f) {
            racer.stuckTimer += dt
            if (racer.stuckTimer >= 2.5f) {
                racer.stuckTimer = 0f
                val gate = currentGateFor(racer) ?: return
                val dirX = gate.x - racer.x
                val dirZ = gate.z - racer.z
                val d = hypot(dirX, dirZ).coerceAtLeast(1f)
                racer.yaw = atan2(dirX / d, dirZ / d)
                val nudgeX = racer.x + (dirX / d) * 6.5f
                val nudgeZ = racer.z + (dirZ / d) * 6.5f
                if (racer.boatBody != null) {
                    racer.boatBody!!.x = nudgeX
                    racer.boatBody!!.z = nudgeZ
                    racer.boatBody!!.yaw = racer.yaw
                    racer.boatBody!!.vx = (dirX / d) * 8f
                    racer.boatBody!!.vz = (dirZ / d) * 8f
                    racer.syncFromBoatBody()
                } else {
                    racer.x = nudgeX
                    racer.z = nudgeZ
                    racer.y = max(ArchipelagoDef.evalTerrainHeight(nudgeX, nudgeZ), if (racer.domain == ActiveDomain.SEAPLANE_AIR) 18f else 0.1f)
                    racer.vx = (dirX / d) * 9f
                    racer.vz = (dirZ / d) * 9f
                }
            }
        } else {
            racer.stuckTimer = (racer.stuckTimer - dt * 2f).coerceAtLeast(0f)
        }
    }

    private fun updateRankings() {
        val ev = activeEvent ?: return
        val scored = racers.map { r ->
            val gate = ev.gates[r.currentGateIndex % ev.gates.size]
            val dist = hypot(gate.x - r.x, gate.z - r.z)
            val progressScore = if (r.finished) {
                1_000_000f - r.finishTimeSec
            } else {
                r.totalGatesCleared * 1000f - dist
            }
            r to progressScore
        }.sortedByDescending { it.second }

        for (i in scored.indices) {
            scored[i].first.rank = i + 1
        }
    }

    private fun finalizePlayerRace(player: RacerEntity, event: RaceEventDef) {
        updateRankings()
        phase = RacePhase.FINISHED
        val time = player.finishTimeSec
        val medal = when {
            playMode == RacePlayMode.CHAMPIONSHIP && player.rank == 1 && time <= event.goldTimeSec * 1.08f -> MedalTier.GOLD
            time <= event.goldTimeSec -> MedalTier.GOLD
            playMode == RacePlayMode.CHAMPIONSHIP && player.rank <= 2 -> MedalTier.SILVER
            time <= event.silverTimeSec -> MedalTier.SILVER
            playMode == RacePlayMode.CHAMPIONSHIP && player.rank <= 3 -> MedalTier.BRONZE
            time <= event.bronzeTimeSec -> MedalTier.BRONZE
            else -> MedalTier.NONE
        }
        val rankMult = when (player.rank) {
            1 -> 1.0f
            2 -> 0.72f
            3 -> 0.50f
            else -> 0.30f
        }
        val baseFinishCredits = (event.firstPlaceCredits * rankMult).toInt().coerceAtLeast(60)
        val medalBonusCredits = when (medal) {
            MedalTier.GOLD -> (event.firstPlaceCredits * 0.25f).toInt()
            MedalTier.SILVER -> (event.firstPlaceCredits * 0.12f).toInt()
            MedalTier.BRONZE -> (event.firstPlaceCredits * 0.05f).toInt()
            MedalTier.NONE -> 0
        }
        val streakBonusCredits = (player.bestStreak * 15).coerceAtMost(150)
        val credits = baseFinishCredits + medalBonusCredits + streakBonusCredits
        lastResult = RaceResultSummary(
            eventId = event.id,
            discipline = event.discipline,
            tier = event.tier,
            playMode = playMode,
            position = player.rank,
            finishTimeSec = time,
            medal = medal,
            creditsEarned = credits,
            isNewBestTime = false,
            bestStreak = player.bestStreak,
            baseFinishCredits = baseFinishCredits,
            medalBonusCredits = medalBonusCredits,
            firstClearBonusCredits = 0,
            streakBonusCredits = streakBonusCredits
        )
        showCallout(if (player.rank == 1) "VICTORY! 1ST PLACE!" else "FINISHED #${player.rank}!")
        feedbackEvents.add(RaceFeedbackEvent.RaceFinished(medal, player.rank))
    }

    private fun showCallout(text: String, duration: Float = 1.9f) {
        calloutText = text
        calloutTimer = duration
    }

    fun dismissCoachTip() {
        activeCoachTip = null
        coachTipTimer = 0f
    }

    fun buildTelemetry(): RaceTelemetry {
        val p = player()
        val ev = activeEvent
        val gate = if (p != null && ev != null && !isTitleBackdrop && !isGarageShowcase) {
            ev.gates[p.currentGateIndex % ev.gates.size]
        } else null

        val gx = gate?.x ?: 0f
        val gz = gate?.z ?: 0f
        val gy = if (gate != null) gateWorldY(gate) else 0f

        var gateDist = 0f
        var relBearingDeg = 0f
        if (p != null && gate != null) {
            val dx = gx - p.x
            val dz = gz - p.z
            gateDist = hypot(dx, dz)
            val targetYaw = atan2(dx, dz)
            var diff = targetYaw - p.yaw
            while (diff > PI) diff -= (2.0 * PI).toFloat()
            while (diff < -PI) diff += (2.0 * PI).toFloat()
            // Positive = turn right, negative = turn left
            relBearingDeg = Math.toDegrees(-diff.toDouble()).toFloat()
        }

        val speedMps = p?.speedMps() ?: 0f
        val domain = p?.domain ?: ActiveDomain.BOAT
        val speedDisplay = when (domain) {
            ActiveDomain.BOAT, ActiveDomain.SEAPLANE_WATER, ActiveDomain.SEAPLANE_AIR -> speedMps * 1.94384f
            ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE, ActiveDomain.ISLAND_ATV -> speedMps * 3.6f
        }

        val dots = racers.map { r ->
            RacerMapDot(
                id = r.index,
                name = r.name,
                isPlayer = r.isPlayer,
                x = r.x,
                y = r.y,
                z = r.z,
                yawRad = r.yaw,
                domain = r.domain,
                liveryIndex = r.liveryIndex,
                positionRank = r.rank
            )
        }

        return RaceTelemetry(
            phase = phase,
            playMode = playMode,
            eventId = ev?.id,
            discipline = ev?.discipline ?: RaceDiscipline.BOAT,
            tier = ev?.tier ?: DifficultyTier.TRAINING,
            activeDomain = domain,
            countdownValue = if (phase == RacePhase.COUNTDOWN) kotlin.math.ceil(countdownTimer.toDouble()).toInt().coerceIn(1, 3) else 0,
            position = p?.rank ?: 1,
            totalRacers = racers.size.coerceAtLeast(1),
            currentLap = p?.currentLap ?: 1,
            totalLaps = ev?.laps ?: 1,
            currentGateIndex = p?.currentGateIndex ?: 0,
            totalGates = ev?.gates?.size ?: 0,
            raceTimeSec = raceTimerSec,
            goldTimeSec = ev?.goldTimeSec ?: 0f,
            silverTimeSec = ev?.silverTimeSec ?: 0f,
            bronzeTimeSec = ev?.bronzeTimeSec ?: 0f,
            speedDisplay = speedDisplay,
            speedUnit = domain.speedUnit,
            altitudeMeters = (p?.y ?: 0f).coerceAtLeast(0f),
            boostCharge = p?.boostCharge ?: 0.5f,
            boostActive = p?.boostActive ?: false,
            streakCount = p?.streakCount ?: 0,
            isWrongWay = wrongWayTimer >= 1.35f,
            nextGateX = gx,
            nextGateY = gy,
            nextGateZ = gz,
            nextGateDistMeters = gateDist,
            nextGateBearingDeg = relBearingDeg,
            nextGateTargetAlt = gate?.targetAltitude ?: 0f,
            nextGateKind = gate?.kind ?: GateKind.WATER_SLALOM,
            nextGateScreenX = activeGateScreenX,
            nextGateScreenY = activeGateScreenY,
            nextGateOnScreen = activeGateOnScreen && gate != null,
            nextGateInFront = activeGateInFront,
            nextGateAltDeltaMeters = if (gate != null && p != null) (gy - p.y) else 0f,
            calloutText = calloutText,
            coachTip = activeCoachTip,
            hotSwapTimer = p?.hotSwapTimer ?: 0f,
            wakeSurfing = p?.wakeSurfing ?: false,
            waveSkimming = p?.waveSkimming ?: false,
            isSwimming = p?.isSwimming ?: false,
            seaplaneThrottle = p?.airThrottle ?: 0.78f,
            playerPitchDeg = Math.toDegrees((p?.pitch ?: 0f).toDouble()).toFloat(),
            playerRollDeg = Math.toDegrees((p?.roll ?: 0f).toDouble()).toFloat(),
            isCapsized = p?.isCapsized ?: false,
            stabilityRisk = p?.stabilityRisk ?: 0f,
            capsizeCause = p?.capsizeCause,
            rockRecoveryProgress = p?.rockProgress ?: 0f,
            rockTargetDir = if (p != null && p.isCapsized) (if (p.rockLastDir >= 0) -1 else 1) else 0,
            playerX = p?.x ?: 0f,
            playerY = p?.y ?: 0f,
            playerZ = p?.z ?: 0f,
            playerYawRad = p?.yaw ?: 0f,
            racers = dots,
            finishedResult = lastResult
        )
    }
}
