package com.example.engine.racing

import com.example.engine.model.ActiveDomain
import com.example.engine.model.ArchipelagoDef
import com.example.engine.model.CraftId
import com.example.engine.model.SimulationParams
import com.example.engine.model.VesselType
import com.example.engine.physics.BuoyancySolver
import com.example.engine.physics.VehicleCapsizePhysics
import com.example.engine.physics.WaterSurfaceField
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sin

/**
 * Amphibious Twin-Float Seaplane flight & water-transition controller with dedicated manual
 * throttle + thumbstick steering & pitch:
 *  - SEAPLANE_WATER: manual throttle slider (0..1) drives float planing thrust; thumbstick X
 *    steers water rudders; reaching takeoff speed (~12.5 m/s) with throttle >= 0.72 smoothly
 *    rotates off the step into flight without any abrupt pitch snap.
 *  - SEAPLANE_AIR: manual throttle slider governs continuous airspeed (17.5..46 m/s + Afterburner
 *    Boost); progressive-curve thumbstick controls banked turns & climb/dive pitch with deadzone,
 *    auto-leveling wings, Wave-Skim Boost, and smooth flared lagoon splashdowns when throttle < 0.34.
 */
internal object SeaplaneController {

    const val TAKEOFF_SPEED_MPS = 12.5f
    const val WAVE_SKIM_MIN_ALT = 1.6f
    const val WAVE_SKIM_MAX_ALT = 6.5f
    const val MAX_FLIGHT_ALT = 98.0f

    private fun shapeAxis(raw: Float, deadzone: Float = 0.06f): Float {
        val a = abs(raw)
        if (a <= deadzone) return 0f
        val norm = ((a - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
        // Progressive response: fine precision near center, brisk authority at full throw
        return sign(raw) * norm * (0.42f + 0.58f * norm)
    }

    /**
     * Checks whether a taxiing seaplane (`SEAPLANE_WATER`) has built enough speed to lift off
     * the planing step. Returns true if transitioned to `SEAPLANE_AIR`.
     */
    fun checkWaterTakeoff(
        racer: RacerEntity,
        dt: Float,
        buoyancy: BuoyancySolver,
        wantTakeoff: Boolean,
        invertPitch: Boolean = false
    ): Boolean {
        val body = racer.boatBody ?: return false
        val speed = hypot(body.vx, body.vz)
        val pitchSign = if (invertPitch) -1f else 1f
        val stickPullUp = (racer.inputThrottle * pitchSign) > 0.16f
        val highPower = racer.airThrottle >= 0.72f || racer.inputBoostPressed
        val shouldLift = speed >= TAKEOFF_SPEED_MPS && (
            (highPower && (wantTakeoff || stickPullUp || speed >= 15.2f)) ||
            (!racer.isPlayer && wantTakeoff)
        )
        if (!shouldLift) return false

        racer.syncFromBoatBody()
        racer.domain = ActiveDomain.SEAPLANE_AIR
        racer.y = max(racer.y + 0.45f, 1.35f)
        // Gentle, natural climb rate off the floats instead of an abrupt snap
        racer.vy = max(body.vy, 3.8f)
        racer.pitch = (racer.pitch + 0.14f).coerceIn(0.10f, 0.22f)
        val launchSpeed = max(speed * 1.18f, 22.0f)
        racer.vx = sin(racer.yaw) * launchSpeed
        racer.vz = cos(racer.yaw) * launchSpeed
        buoyancy.removeBody(body)
        racer.boatBody = null
        return true
    }

    /**
     * Steps an airborne seaplane (`SEAPLANE_AIR`), returning true if it executed a clean flared
     * water splashdown back into `SEAPLANE_WATER`.
     */
    fun stepAirborne(
        racer: RacerEntity,
        dt: Float,
        simTime: Float,
        params: SimulationParams,
        surface: WaterSurfaceField,
        buoyancy: BuoyancySolver,
        invertPitch: Boolean,
        targetPitchOverride: Float? = null,
        allowSplashdown: Boolean = false
    ): Boolean {
        racer.wakeSurfing = false
        racer.wingChuteDeployed = false
        racer.isSwimming = false
        racer.swimBlend = 0f

        val isPro = racer.airCraft == CraftId.SEAPLANE_PRO
        val tuning = racer.airTuning

        val shapedSteer = shapeAxis(racer.inputSteer.coerceIn(-1f, 1f))
        val rawPitchInput = if (targetPitchOverride != null) {
            targetPitchOverride.coerceIn(-1f, 1f)
        } else {
            val pitchSign = if (invertPitch) -1f else 1f
            shapeAxis((racer.inputThrottle * pitchSign).coerceIn(-1f, 1f))
        }

        // Smooth stick state for live cockpit yoke animation
        val yokeLerp = (dt * 10.5f).coerceAtMost(1f)
        racer.stickRollSmoothed += (shapedSteer - racer.stickRollSmoothed) * yokeLerp
        racer.stickPitchSmoothed += (rawPitchInput - racer.stickPitchSmoothed) * yokeLerp

        val throttle = racer.airThrottle.coerceIn(0f, 1f)

        // Aerodynamic stall/gust inverted roll & interactive rock-to-level recovery
        if (racer.isCapsized) {
            racer.capsizeTimer += dt
            val rock = VehicleCapsizePhysics.stepInteractiveRockRecovery(
                steerInput = racer.inputSteer.coerceIn(-1f, 1f),
                isPlayer = racer.isPlayer,
                dt = dt,
                currentProgress = racer.rockProgress,
                lastDir = racer.rockLastDir,
                capsizeTimer = racer.capsizeTimer
            )
            // Gentle aerodynamic auto-level assist after 2.2s so players never get permanently stuck inverted
            val assistedProgress = if (racer.capsizeTimer > 2.2f) {
                (rock.progress + dt * 0.55f).coerceAtMost(1f)
            } else {
                rock.progress
            }
            racer.rockProgress = assistedProgress
            racer.rockLastDir = rock.lastDir
            racer.stabilityRisk = 1.0f
            if (rock.rightedNow || assistedProgress >= 1f) {
                racer.isCapsized = false
                racer.capsizeCause = null
                racer.rockProgress = 0f
                racer.rockLastDir = 0
                racer.capsizeTimer = 0f
                racer.stabilityRisk = 0f
                racer.roll = 0.22f
                racer.rollVel = 0f
                racer.pitch = 0.08f
                racer.justRightedFromCapsize = true
            } else {
                val invertedTarget = if (racer.roll >= 0f) PI.toFloat() else -PI.toFloat()
                val err = VehicleCapsizePhysics.wrapAngle(invertedTarget - racer.roll)
                racer.rollVel += (err * 3.8f + rock.rollImpulse * 0.85f) * dt
                racer.rollVel *= (1f - 2.4f * dt).coerceAtLeast(0.3f)
                racer.roll = VehicleCapsizePhysics.wrapAngle(racer.roll + racer.rollVel * dt)
                // Stabilize pitch gently level (+0.04 rad) instead of nose-diving into terrain/waves!
                racer.pitch += (0.04f - racer.pitch) * (dt * 3.8f).coerceAtMost(1f)
            }
        } else {
            // Coordinated banked turns with automatic wing-leveling when stick X is centered
            val turnAuthority = (1.52f * tuning.handlingMultiplier) * (if (isPro) 1.08f else 1.0f)
            racer.yaw -= shapedSteer * turnAuthority * dt

            // Crosswind storm gust & low-throttle stall wing-drop torque
            val windRad = Math.toRadians(params.windDirectionDeg.toDouble()).toFloat()
            val crossWind = (cos(windRad) * cos(racer.yaw) - sin(windRad) * sin(racer.yaw)) * params.windSpeed
            val gustWave = sin(simTime * 1.9f + racer.x * 0.02f)
            val stallRisk = if (throttle < 0.16f && rawPitchInput > 0.45f && abs(shapedSteer) > 0.65f) 1.0f else 0f
            val stormGustRoll = if (racer.isPlayer && abs(crossWind) > 13.5f && abs(shapedSteer) > 0.72f) {
                sign(crossWind) * ((abs(crossWind) - 13.5f) / 10f) * (0.65f + 0.55f * abs(gustWave)) * 2.2f
            } else 0f
            val targetRoll = (-shapedSteer * 0.70f).coerceIn(-0.82f, 0.82f)
            val rollLerp = (dt * (if (abs(shapedSteer) < 0.04f) 5.8f else 7.6f)).coerceAtMost(1f)
            racer.roll += (targetRoll - racer.roll) * rollLerp + (stormGustRoll - shapedSteer * stallRisk * 2.8f) * dt
            racer.stabilityRisk = (abs(racer.roll) / VehicleCapsizePhysics.CAPSIZE_ROLL_RAD).coerceIn(0f, 1f)

            if (racer.isPlayer && abs(racer.roll) >= VehicleCapsizePhysics.CAPSIZE_ROLL_RAD) {
                racer.isCapsized = true
                racer.capsizeTimer = 0f
                racer.rockProgress = 0f
                racer.rockLastDir = 0
                racer.capsizeCause = if (stallRisk > 0.5f) "AERODYNAMIC STALL ROLL" else "STORM GUST WING-FLIP"
            }

            // Smooth progressive pitch control (neutral stick gently settles to level flight or slight descent at idle)
            val lowPowerTrim = if (throttle < 0.34f && targetPitchOverride == null) -0.10f * (1f - throttle / 0.34f) else 0f
            val climbGain = if (isPro) 1.18f else 1.0f
            val targetPitch = (rawPitchInput * 0.52f * climbGain + lowPowerTrim).coerceIn(-0.52f, 0.58f)
            val pitchRate = if (abs(rawPitchInput) < 0.04f) 4.4f else 6.4f
            racer.pitch += (targetPitch - racer.pitch) * (dt * pitchRate).coerceAtMost(1f)
        }

        // Sample ground & waves below seaplane
        val waterSample = surface.sampleWater(racer.x, racer.z, simTime, params)
        val terrainY = ArchipelagoDef.evalTerrainHeight(racer.x, racer.z)
        val overWater = terrainY < waterSample.height - 0.15f
        val clearanceBase = max(waterSample.height, terrainY)
        val altAboveSurface = racer.y - clearanceBase

        // Manual throttle below 0.34 over water enables smooth flared lagoon splashdowns anytime (disabled while inverted)
        val canSplash = !racer.isCapsized && (allowSplashdown || (overWater && throttle < 0.34f && !racer.boostActive))

        // Soft Wave-Skim Cushion (prevents accidental nose-dives unless landing at low throttle)
        val cushionHeight = if (racer.isCapsized) 7.5f else if (!isPro) 2.3f else 1.8f
        if (!canSplash && altAboveSurface < cushionHeight && racer.pitch < 0.10f) {
            val strength = ((cushionHeight - altAboveSurface) / cushionHeight).coerceIn(0f, 1f)
            racer.pitch += (0.16f - racer.pitch) * (dt * (6.2f + strength * 9.0f)).coerceAtMost(1f)
        }

        // Wave-Skim Boost detection (1.6..6.5m over open water swells)
        val isWaveSkimming = !racer.isCapsized && overWater && altAboveSurface in WAVE_SKIM_MIN_ALT..WAVE_SKIM_MAX_ALT && throttle >= 0.45f
        racer.waveSkimming = isWaveSkimming
        if (isWaveSkimming) {
            val chargeRate = if (isPro) 0.28f else 0.15f
            racer.boostCharge = (racer.boostCharge + chargeRate * dt).coerceAtMost(1f)
        }

        // Continuous Manual-Throttle Airspeed envelope (Idle Flare 17.5 m/s -> Cruise 33 m/s -> Max 44 m/s -> Afterburn 56 m/s)
        val minAir = if (isPro) 18.5f else 17.2f
        val maxPowerAir = (if (isPro) 44.5f else 39.0f) * tuning.speedMultiplier * (if (racer.isPlayer) 1f else racer.aiSkillScale)
        val effectiveThrottle = if (racer.isCapsized) 0.28f else if (racer.boostActive) max(throttle, 0.96f) else throttle
        val throttleSpeed = minAir + (maxPowerAir - minAir) * effectiveThrottle
        val skimBonus = if (isWaveSkimming) (if (isPro) 1.15f else 1.10f) else 1.0f
        val boostSurge = if (racer.boostActive && !racer.isCapsized) (1.30f * (0.88f + 0.12f * tuning.boostMultiplier)) else 1.0f
        val diveSpeedMod = (1f - sin(racer.pitch) * 0.15f).coerceIn(0.84f, 1.18f)
        val targetAirSpeed = if (racer.isCapsized) {
            21.0f
        } else {
            (throttleSpeed * skimBonus * boostSurge * diveSpeedMod).coerceIn(16.5f, 57.5f)
        }

        val sinY = sin(racer.yaw)
        val cosY = cos(racer.yaw)
        val cosP = cos(racer.pitch)
        val sinP = sin(racer.pitch)

        val desiredVx = sinY * cosP * targetAirSpeed
        // Subtle sink assist when below 34% throttle so landing approaches settle onto the lagoon naturally
        val sinkBias = if (canSplash && throttle < 0.34f) -2.4f * (1f - throttle / 0.34f) else 0f
        val capsizedLift = if (racer.isCapsized && altAboveSurface < 6.5f) (6.5f - altAboveSurface) * 1.1f else 0f
        val desiredVy = sinP * targetAirSpeed + sinkBias + capsizedLift
        val desiredVz = cosY * cosP * targetAirSpeed

        val velLerp = (dt * 4.4f).coerceAtMost(1f)
        racer.vx += (desiredVx - racer.vx) * velLerp
        racer.vy += (desiredVy - racer.vy) * velLerp
        racer.vz += (desiredVz - racer.vz) * velLerp

        racer.x = ArchipelagoDef.clampToWorld(racer.x + racer.vx * dt)
        racer.z = ArchipelagoDef.clampToWorld(racer.z + racer.vz * dt)
        racer.y = (racer.y + racer.vy * dt).coerceAtMost(MAX_FLIGHT_ALT)

        // Terrain clearance safety floor + clean flared lagoon splashdown
        val nextTerrain = ArchipelagoDef.evalTerrainHeight(racer.x, racer.z)
        val nextWater = surface.sampleWater(racer.x, racer.z, simTime, params).height
        val nextOverWater = nextTerrain < nextWater - 0.15f

        if (nextOverWater && canSplash && racer.y <= nextWater + 1.35f && racer.vy < 0.6f) {
            racer.domain = ActiveDomain.SEAPLANE_WATER
            racer.waveSkimming = false
            val body = buoyancy.spawnRacingBoat(
                racerIndex = racer.index,
                liveryIndex = racer.liveryIndex,
                craftId = racer.airCraft,
                vesselType = VesselType.SEAPLANE,
                x = racer.x,
                z = racer.z,
                yaw = racer.yaw,
                speedMul = tuning.speedMultiplier,
                handleMul = tuning.handlingMultiplier,
                boostMul = tuning.boostMultiplier,
                surface = surface,
                params = params,
                simTime = simTime
            )
            body.vx = racer.vx * 0.72f
            body.vz = racer.vz * 0.72f
            body.vy = -1.4f
            racer.boatBody = body
            racer.lastHardLandingImpact = max(racer.lastHardLandingImpact, 4.2f)
            buoyancy.emitSplashBurst(racer.x, nextWater + 0.15f, racer.z, count = 16, strength = 2.1f)
            surface.injectRipple(racer.x, racer.z, simTime, amplitude = 0.20f)
            return true
        }

        if (!(nextOverWater && canSplash)) {
            val minSafeY = when {
                racer.isCapsized -> max(nextWater, nextTerrain) + 5.8f
                nextOverWater -> nextWater + 1.55f
                else -> nextTerrain + 2.4f
            }
            if (racer.y < minSafeY) {
                racer.y = minSafeY
                if (racer.vy < 0f) racer.vy = if (racer.isCapsized) 0.6f else max(1.8f, -racer.vy * 0.25f)
                if (racer.pitch < 0.08f) racer.pitch = 0.08f
            }
        }
        return false
    }
}
