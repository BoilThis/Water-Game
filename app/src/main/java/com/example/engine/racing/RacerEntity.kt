package com.example.engine.racing

import com.example.engine.model.ActiveDomain
import com.example.engine.model.CraftId
import com.example.engine.model.CraftTuning
import com.example.engine.model.RacerAiPersonality
import com.example.engine.physics.BuoyantBody

/**
 * Runtime state for a single racing participant (Player index 0 or AI rivals 1..3)
 * capable of seamlessly transitioning across Boat, On-Foot, Wing-Chute, 4x4 ATV, and Seaplane.
 */
class RacerEntity(
    val index: Int,
    val name: String,
    val isPlayer: Boolean,
    val liveryIndex: Int,
    val aiPersonality: RacerAiPersonality? = null
) {
    var domain: ActiveDomain = ActiveDomain.BOAT

    // Loadout per category (used on hot-swap transition arches)
    var boatCraft: CraftId = CraftId.JET_SKI
    var landCraft: CraftId = CraftId.ATV_STOCK
    var airCraft: CraftId = CraftId.SEAPLANE_TRAINER

    var boatTuning: CraftTuning = CraftTuning(CraftId.JET_SKI)
    var landTuning: CraftTuning = CraftTuning(CraftId.ATV_STOCK)
    var airTuning: CraftTuning = CraftTuning(CraftId.SEAPLANE_TRAINER)

    // Linked buoyancy body when domain is BOAT or SEAPLANE_WATER
    var boatBody: BuoyantBody? = null

    // World kinematics (synced from boatBody when on water, authoritative on land/air)
    var x: Float = 0f
    var y: Float = 0.4f
    var z: Float = 40f
    var vx: Float = 0f
    var vy: Float = 0f
    var vz: Float = 0f
    var yaw: Float = 0f
    var pitch: Float = 0f
    var roll: Float = 0f
    var pitchVel: Float = 0f
    var rollVel: Float = 0f

    // Physics-driven rollover / capsize & interactive rock-to-right state
    var isCapsized: Boolean = false
    var stabilityRisk: Float = 0f
    var capsizeCause: String? = null
    var rockProgress: Float = 0f
    var rockLastDir: Int = 0
    var capsizeTimer: Float = 0f
    var mudSplashCooldown: Float = 0f
    var lastHardLandingImpact: Float = 0f
    var lastCollisionImpact: Float = 0f
    var justRightedFromCapsize: Boolean = false

    // Visual animation state
    var wheelSpinDeg: Float = 0f
    var steerVisualDeg: Float = 0f
    var stridePhase: Float = 0f
    var wingChuteDeployed: Boolean = false

    // Independent 4-wheel ATV suspension travel (0=FL, 1=FR, 2=RL, 3=RR)
    val wheelOffsetY: FloatArray = FloatArray(4)
    val wheelGrounded: BooleanArray = BooleanArray(4) { true }

    // Automatic freestyle swimming state (ON_FOOT in deep water)
    var isSwimming: Boolean = false
    var swimBlend: Float = 0f
    var swimPhase: Float = 0f
    var lastSwimSplashCycle: Int = -1

    // Inputs (written by player thumbstick, seaplane throttle slider, or AI controller)
    var inputThrottle: Float = 0f
    var inputSteer: Float = 0f
    var inputBoostPressed: Boolean = false
    var airThrottle: Float = 0.78f
    var stickPitchSmoothed: Float = 0f
    var stickRollSmoothed: Float = 0f

    // Boost & momentum mechanics
    var boostCharge: Float = 0.55f
    var boostActive: Boolean = false
    var hotSwapTimer: Float = 0f
    var waveSkimming: Boolean = false
    var wakeSurfing: Boolean = false
    var streakCount: Int = 0
    var bestStreak: Int = 0

    // Race progress
    var currentLap: Int = 1
    var currentGateIndex: Int = 0
    var totalGatesCleared: Int = 0
    var finished: Boolean = false
    var finishTimeSec: Float = 0f
    var rank: Int = 1
    var lastCheckpointX: Float = 0f
    var lastCheckpointY: Float = 0.4f
    var lastCheckpointZ: Float = 40f
    var lastCheckpointYaw: Float = 0f
    var lastCheckpointDomain: ActiveDomain = ActiveDomain.BOAT

    // AI stuck recovery timer
    var stuckTimer: Float = 0f
    var aiSkillScale: Float = 0.85f
    var aiLateralBias: Float = 0f

    fun activeCraft(): CraftId = when (domain) {
        ActiveDomain.BOAT -> boatCraft
        ActiveDomain.ISLAND_ATV, ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE -> landCraft
        ActiveDomain.SEAPLANE_WATER, ActiveDomain.SEAPLANE_AIR -> airCraft
    }

    fun activeTuning(): CraftTuning = when (domain) {
        ActiveDomain.BOAT -> boatTuning
        ActiveDomain.ISLAND_ATV, ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE -> landTuning
        ActiveDomain.SEAPLANE_WATER, ActiveDomain.SEAPLANE_AIR -> airTuning
    }

    fun speedMps(): Float = kotlin.math.sqrt(vx * vx + vy * vy + vz * vz)
    fun horizSpeedMps(): Float = kotlin.math.hypot(vx, vz)

    fun clearCapsizeState() {
        isCapsized = false
        stabilityRisk = 0f
        capsizeCause = null
        rockProgress = 0f
        rockLastDir = 0
        capsizeTimer = 0f
        pitch = 0f
        roll = 0f
        pitchVel = 0f
        rollVel = 0f
        boatBody?.clearCapsizeState()
    }

    fun syncFromBoatBody() {
        val b = boatBody ?: return
        x = b.x
        y = b.y
        z = b.z
        vx = b.vx
        vy = b.vy
        vz = b.vz
        yaw = b.yaw
        pitch = b.pitch
        roll = b.roll
        pitchVel = b.vPitch
        rollVel = b.vRoll
        wakeSurfing = b.isWakeSurfing
        isCapsized = b.isCapsized
        stabilityRisk = b.stabilityRisk
        capsizeCause = b.capsizeCause
        rockProgress = b.rockProgress
        rockLastDir = b.rockLastDir
        capsizeTimer = b.capsizeTimer
    }
}
