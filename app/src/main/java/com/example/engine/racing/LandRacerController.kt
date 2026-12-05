package com.example.engine.racing

import com.example.engine.gl.CovePlacements
import com.example.engine.model.ActiveDomain
import com.example.engine.model.ArchipelagoDef
import com.example.engine.model.CraftId
import com.example.engine.model.IslandTrailPath
import com.example.engine.model.SimulationParams
import com.example.engine.physics.BuoyancySolver
import com.example.engine.physics.VehicleCapsizePhysics
import com.example.engine.physics.WaterSurfaceField
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sin

/**
 * Responsive semi-realistic land & swimming physics for:
 *  - ON_FOOT: athletic island ridge sprints (13.5-19.5 m/s) + seamless shoreline wading +
 *    automatic freestyle swimming in deep water (> 0.85m) with arm-entry ripples, splashes & sprint kick
 *  - WING_CHUTE: exhilarating cliffside parasail descent (24-34 m/s) from summits back to shoreline arches
 *  - ISLAND_ATV: Dune Raid 4x4 ATV with true 4-wheel terrain contact, right-handed slope plane-fitting,
 *    independent per-wheel vertical suspension travel, and Dirt Turbo
 */
internal object LandRacerController {

    private val scratchNormal = FloatArray(3)
    private val scratchWheelGroundY = FloatArray(4)

    // Wheel local coordinates matching VesselRenderer: 0=FL, 1=FR, 2=RL, 3=RR
    private val WHEEL_LOCAL_X = floatArrayOf(-0.64f,  0.64f, -0.66f,  0.66f)
    private val WHEEL_LOCAL_Z = floatArrayOf( 0.70f,  0.70f, -0.70f, -0.70f)
    private const val ATV_WHEELBASE = 1.40f
    private const val ATV_TRACK_WIDTH = 1.30f

    private const val SWIM_ENTER_DEPTH = 0.85f
    private const val SWIM_EXIT_DEPTH = 0.68f

    fun step(
        racer: RacerEntity,
        dt: Float,
        simTime: Float,
        params: SimulationParams,
        surface: WaterSurfaceField,
        buoyancy: BuoyancySolver? = null,
        trail: IslandTrailPath.ActiveTrailData? = null
    ) {
        when (racer.domain) {
            ActiveDomain.ON_FOOT -> stepOnFoot(racer, dt, simTime, params, surface, buoyancy)
            ActiveDomain.WING_CHUTE -> stepWingChute(racer, dt, simTime, params, surface)
            ActiveDomain.ISLAND_ATV -> stepAtv(racer, dt, simTime, params, surface, buoyancy, trail)
            else -> Unit
        }
    }

    private fun stepOnFoot(
        racer: RacerEntity,
        dt: Float,
        simTime: Float,
        params: SimulationParams,
        surface: WaterSurfaceField,
        buoyancy: BuoyancySolver?
    ) {
        racer.wingChuteDeployed = false
        racer.wakeSurfing = false
        racer.waveSkimming = false

        val throttle = racer.inputThrottle.coerceIn(-1f, 1f)
        val steer = racer.inputSteer.coerceIn(-1f, 1f)

        val currentGround = ArchipelagoDef.evalTerrainHeight(racer.x, racer.z)
        val currentWater = surface.sampleWater(racer.x, racer.z, simTime, params).height
        val currentDepth = (currentWater - currentGround).coerceAtLeast(0f)

        // Hysteresis transition between running/wading and automatic freestyle swimming
        if (!racer.isSwimming && currentDepth > SWIM_ENTER_DEPTH) {
            racer.isSwimming = true
            racer.lastSwimSplashCycle = floor((racer.swimPhase / PI).toDouble()).toInt()
            buoyancy?.emitSplashBurst(racer.x, currentWater + 0.08f, racer.z, count = 10, strength = 1.4f)
            surface.injectRipple(racer.x, racer.z, simTime, amplitude = 0.24f)
        } else if (racer.isSwimming && currentDepth < SWIM_EXIT_DEPTH) {
            racer.isSwimming = false
        }

        val targetBlend = if (racer.isSwimming) 1f else 0f
        racer.swimBlend += (targetBlend - racer.swimBlend) * (dt * 5.8f).coerceAtMost(1f)

        val turnRate = (if (racer.isSwimming) 2.25f else 3.15f) * racer.landTuning.handlingMultiplier
        racer.yaw -= steer * turnRate * dt

        val sinY = sin(racer.yaw)
        val cosY = cos(racer.yaw)
        val boostMul = if (racer.boostActive) (1.36f * racer.landTuning.boostMultiplier.coerceAtMost(1.35f)) else 1.0f

        val maxSpeed = if (racer.isSwimming) {
            val swimBase = if (racer.boostActive) 9.8f else 6.4f
            swimBase * racer.landTuning.speedMultiplier * (if (racer.isPlayer) 1f else racer.aiSkillScale)
        } else {
            val wadeFactor = if (currentDepth > 0.20f) {
                (1f - 0.34f * ((currentDepth - 0.20f) / (SWIM_ENTER_DEPTH - 0.20f))).coerceIn(0.64f, 1f)
            } else 1f
            13.8f * wadeFactor * racer.landTuning.speedMultiplier * boostMul * (if (racer.isPlayer) 1f else racer.aiSkillScale)
        }

        val desiredSpeed = when {
            racer.boostActive && throttle > -0.1f -> maxSpeed
            throttle >= 0f -> throttle * maxSpeed
            else -> throttle * (if (racer.isSwimming) 3.4f else 6.5f)
        }

        val targetVx = sinY * desiredSpeed
        val targetVz = cosY * desiredSpeed
        val accelLerp = (dt * (if (racer.isSwimming) 4.6f else 8.5f)).coerceIn(0.04f, 1f)
        racer.vx += (targetVx - racer.vx) * accelLerp
        racer.vz += (targetVz - racer.vz) * accelLerp

        racer.x = ArchipelagoDef.clampToWorld(racer.x + racer.vx * dt)
        racer.z = ArchipelagoDef.clampToWorld(racer.z + racer.vz * dt)
        resolveLandRockCollision(racer, bodyRadius = 0.65f)

        val newGround = ArchipelagoDef.evalTerrainHeight(racer.x, racer.z)
        val newWater = surface.sampleWater(racer.x, racer.z, simTime, params).height
        val newDepth = (newWater - newGround).coerceAtLeast(0f)

        if (racer.isSwimming) {
            // Buoyant waterline float right at chest/shoulder height (head stays clear above waves)
            val floatY = max(newGround + 0.10f, newWater - 0.14f)
            racer.y += (floatY - racer.y) * (dt * 10.5f).coerceAtMost(1f)
            racer.vy = 0f

            val swimSpeed = hypot(racer.vx, racer.vz)
            val strokeRate = if (racer.boostActive) 0.96f else 0.74f
            racer.swimPhase += dt * (2.4f + swimSpeed * strokeRate)

            // Emit rhythmic hand-entry ripples & splash bursts on every alternating arm catch!
            val halfCycle = floor((racer.swimPhase / PI).toDouble()).toInt()
            if (halfCycle != racer.lastSwimSplashCycle && swimSpeed > 0.75f) {
                racer.lastSwimSplashCycle = halfCycle
                val handSide = if (halfCycle % 2 == 0) -0.34f else 0.34f
                val hx = racer.x + cosY * handSide + sinY * 0.52f
                val hz = racer.z - sinY * handSide + cosY * 0.52f
                val splashStrength = if (racer.boostActive) 0.26f else 0.17f
                surface.injectRipple(hx, hz, simTime, amplitude = splashStrength)
                buoyancy?.emitSplashBurst(
                    hx, newWater + 0.05f, hz,
                    count = if (racer.boostActive) 7 else 4,
                    strength = if (racer.boostActive) 1.25f else 0.85f
                )
            }
        } else {
            // Feet solidly planted on terrain/seabed during running & shallow shoreline wading
            racer.y += (newGround - racer.y) * (dt * 18f).coerceAtMost(1f)
            racer.vy = 0f

            val speed = hypot(racer.vx, racer.vz)
            val prevStrideCycle = floor((racer.stridePhase / PI).toDouble()).toInt()
            racer.stridePhase += dt * (2.5f + speed * 0.92f)
            val nextStrideCycle = floor((racer.stridePhase / PI).toDouble()).toInt()
            if (newDepth > 0.16f && nextStrideCycle != prevStrideCycle && speed > 1.2f) {
                surface.injectRipple(racer.x, racer.z, simTime, amplitude = 0.14f)
                buoyancy?.emitSplashBurst(racer.x, newWater + 0.04f, racer.z, count = 3, strength = 0.7f)
            }
        }

        // Smooth athletic lean
        racer.pitch += (0f - racer.pitch) * (dt * 10f).coerceAtMost(1f)
        val targetRoll = if (racer.isSwimming) (-steer * 0.20f) else (-steer * 0.14f)
        racer.roll += (targetRoll - racer.roll) * (dt * 9.5f).coerceAtMost(1f)
    }

    private fun stepWingChute(
        racer: RacerEntity,
        dt: Float,
        simTime: Float,
        params: SimulationParams,
        surface: WaterSurfaceField
    ) {
        racer.wingChuteDeployed = true
        racer.isSwimming = false
        racer.swimBlend = 0f
        racer.wakeSurfing = false
        racer.waveSkimming = false

        val throttle = racer.inputThrottle.coerceIn(-1f, 1f)
        val steer = racer.inputSteer.coerceIn(-1f, 1f)
        val turnRate = 2.05f * racer.landTuning.handlingMultiplier
        racer.yaw -= steer * turnRate * dt

        val sinY = sin(racer.yaw)
        val cosY = cos(racer.yaw)
        val boostMul = if (racer.boostActive) 1.32f else 1.0f
        val glideSpeed = (24.0f + throttle * 4.5f) * racer.landTuning.speedMultiplier * boostMul * (if (racer.isPlayer) 1f else racer.aiSkillScale)

        val targetVx = sinY * glideSpeed
        val targetVz = cosY * glideSpeed
        val lerp = (dt * 5.2f).coerceIn(0.05f, 1f)
        racer.vx += (targetVx - racer.vx) * lerp
        racer.vz += (targetVz - racer.vz) * lerp

        // Controlled smooth glide descent (nose down slightly when pushing forward, flare when pulling back)
        val sinkRate = (3.4f + throttle * 1.4f).coerceIn(1.9f, 5.2f)
        racer.vy += (-sinkRate - racer.vy) * lerp

        racer.x = ArchipelagoDef.clampToWorld(racer.x + racer.vx * dt)
        racer.z = ArchipelagoDef.clampToWorld(racer.z + racer.vz * dt)
        racer.y += racer.vy * dt

        val groundY = ArchipelagoDef.evalTerrainHeight(racer.x, racer.z)
        val waterY = surface.sampleWater(racer.x, racer.z, simTime, params).height
        val surfaceY = max(groundY, waterY)
        if (racer.y <= surfaceY + 0.15f) {
            racer.y = if (waterY - groundY > SWIM_ENTER_DEPTH) waterY - 0.14f else groundY
            racer.vy = 0f
            racer.wingChuteDeployed = false
            racer.domain = ActiveDomain.ON_FOOT
            if (waterY - groundY > SWIM_ENTER_DEPTH) {
                racer.isSwimming = true
                racer.swimBlend = 1f
            }
        }

        val targetRoll = (-steer * 0.42f).coerceIn(-0.48f, 0.48f)
        val targetPitch = (-0.14f - throttle * 0.12f).coerceIn(-0.30f, 0.10f)
        racer.roll += (targetRoll - racer.roll) * (dt * 6.5f).coerceAtMost(1f)
        racer.pitch += (targetPitch - racer.pitch) * (dt * 6.5f).coerceAtMost(1f)
        racer.stridePhase += dt * 4.0f
    }

    private fun stepAtv(
        racer: RacerEntity,
        dt: Float,
        simTime: Float,
        params: SimulationParams,
        surface: WaterSurfaceField,
        buoyancy: BuoyancySolver?,
        trail: IslandTrailPath.ActiveTrailData?
    ) {
        racer.wingChuteDeployed = false
        racer.isSwimming = false
        racer.swimBlend = 0f
        racer.wakeSurfing = false
        racer.waveSkimming = false
        if (racer.mudSplashCooldown > 0f) {
            racer.mudSplashCooldown = (racer.mudSplashCooldown - dt).coerceAtLeast(0f)
        }

        val isPro = racer.landCraft == CraftId.ATV_PRO
        val throttle = racer.inputThrottle.coerceIn(-1f, 1f)
        val steer = racer.inputSteer.coerceIn(-1f, 1f)
        val tuning = racer.landTuning

        val sinY = sin(racer.yaw)
        val cosY = cos(racer.yaw)
        val fwdSpeed = racer.vx * sinY + racer.vz * cosY
        val latSpeed = racer.vx * cosY - racer.vz * sinY

        // Sample muddy jungle trail wear (ruts, puddle splash pockets & mud drag)
        val trailWear = trail?.sampleWear(racer.x, racer.z)
        val groundY = ArchipelagoDef.evalTerrainHeight(racer.x, racer.z)
        val waterY = surface.sampleWater(racer.x, racer.z, simTime, params).height
        val minWaterFloor = waterY - 0.65f

        // ---------------------------------------------------------------------
        // CAPSIZED / UPSIDE-DOWN ATV ROLL-CAGE SKID & INTERACTIVE ROCK-TO-RIGHT
        // ---------------------------------------------------------------------
        if (racer.isCapsized) {
            racer.capsizeTimer += dt
            val skidDrag = (1f - 3.2f * dt).coerceAtLeast(0.25f)
            racer.vx *= skidDrag
            racer.vz *= skidDrag
            racer.x = ArchipelagoDef.clampToWorld(racer.x + racer.vx * dt)
            racer.z = ArchipelagoDef.clampToWorld(racer.z + racer.vz * dt)
            resolveLandRockCollision(racer, bodyRadius = 1.25f)

            val restGround = max(ArchipelagoDef.evalTerrainHeight(racer.x, racer.z), minWaterFloor)
            val rollCageY = restGround + 0.56f
            racer.y += (rollCageY - racer.y) * (dt * 12f).coerceAtMost(1f)
            racer.vy = 0f

            val rock = VehicleCapsizePhysics.stepInteractiveRockRecovery(
                steerInput = steer,
                isPlayer = racer.isPlayer,
                dt = dt,
                currentProgress = racer.rockProgress,
                lastDir = racer.rockLastDir,
                capsizeTimer = racer.capsizeTimer
            )
            racer.rockProgress = rock.progress
            racer.rockLastDir = rock.lastDir
            racer.stabilityRisk = 1.0f

            if (rock.rightedNow) {
                racer.isCapsized = false
                racer.capsizeCause = null
                racer.rockProgress = 0f
                racer.rockLastDir = 0
                racer.capsizeTimer = 0f
                racer.stabilityRisk = 0f
                racer.justRightedFromCapsize = true
                val rightSign = if (racer.roll >= 0f) -1f else 1f
                racer.roll = rightSign * 0.25f
                racer.pitch = 0f
                racer.rollVel = rightSign * 2.1f
                racer.pitchVel = 0f
                racer.y = restGround + 0.45f
                racer.vy = 3.2f
                buoyancy?.emitSplashBurst(racer.x, restGround + 0.2f, racer.z, count = 8, strength = 1.1f)
            } else {
                val invertedTarget = if (racer.roll >= 0f) PI.toFloat() else -PI.toFloat()
                val err = VehicleCapsizePhysics.wrapAngle(invertedTarget - racer.roll)
                racer.rollVel += (err * 6.5f + rock.rollImpulse) * dt
                racer.pitchVel += (0f - racer.pitch) * 7.5f * dt
                racer.rollVel *= (1f - 3.2f * dt).coerceAtLeast(0.25f)
                racer.pitchVel *= (1f - 4.0f * dt).coerceAtLeast(0.25f)
                racer.roll = VehicleCapsizePhysics.wrapAngle(racer.roll + racer.rollVel * dt)
                racer.pitch = (racer.pitch + racer.pitchVel * dt).coerceIn(-1.45f, 1.45f)
                for (i in 0 until 4) {
                    racer.wheelOffsetY[i] = -0.14f
                    racer.wheelGrounded[i] = false
                }
            }
            return
        }

        // Sample terrain normal for hill-climb slope physics
        ArchipelagoDef.evalTerrainNormal(racer.x, racer.z, scratchNormal)
        val nx = scratchNormal[0]
        val nz = scratchNormal[2]
        // Slope along heading: negative means climbing uphill
        val slopeDot = sinY * nx + cosY * nz

        val baseTopSpeed = (if (isPro) 27.5f else 23.0f) * tuning.speedMultiplier * (if (racer.isPlayer) 1f else racer.aiSkillScale)
        val boostSurge = if (racer.boostActive) (if (isPro) 1.38f else 1.28f) * (0.85f + 0.15f * tuning.boostMultiplier) else 1.0f
        val maxSpeed = baseTopSpeed * boostSurge

        val waterDepth = (waterY - groundY).coerceAtLeast(0f)
        val waterDrag = when {
            waterDepth > 0.75f -> 2.8f
            waterDepth > 0.15f -> 0.9f
            else -> 0f
        }
        val mudRutDrag = when {
            trailWear?.inPuddle == true -> 0.34f
            trailWear?.inRut == true -> 0.16f
            else -> 0f
        }

        val climbPenalty = if (slopeDot < -0.05f) {
            val steep = (-slopeDot).coerceAtMost(0.55f)
            if (isPro) steep * 2.2f else steep * 5.2f
        } else 0f
        val downhillAssist = if (slopeDot > 0.05f) slopeDot * 6.5f else 0f

        val accelRate = (if (isPro) 19.5f else 16.0f) * tuning.speedMultiplier * boostSurge
        val effectiveThrottle = if (racer.boostActive && throttle < 0.7f) 0.95f else throttle
        var newFwd = fwdSpeed
        if (abs(effectiveThrottle) > 0.04f) {
            newFwd += effectiveThrottle * accelRate * dt
        }
        newFwd += (downhillAssist - climbPenalty) * dt
        val rollingDrag = (0.62f + waterDrag + mudRutDrag + if (abs(effectiveThrottle) < 0.05f) 1.65f else 0f)
        newFwd *= (1f - rollingDrag * dt).coerceAtLeast(0.15f)
        newFwd = newFwd.coerceIn(-9.5f, maxSpeed)

        // Emit tactile rainwater puddle splashes when blasting through muddy jungle ruts
        if (trailWear?.inPuddle == true && abs(newFwd) > 5.5f && racer.mudSplashCooldown <= 0f) {
            buoyancy?.emitSplashBurst(racer.x, groundY + 0.16f, racer.z, count = 5, strength = (0.75f + abs(newFwd) * 0.04f).coerceAtMost(1.65f))
            racer.mudSplashCooldown = 0.22f
        }

        // Responsive off-road steering with controlled mud/sand drift
        val speedAuth = (abs(newFwd) / 5.5f).coerceIn(0.32f, 1.22f)
        val revSign = if (newFwd < -0.4f) -1f else 1f
        val steerRate = (2.35f * tuning.handlingMultiplier) * speedAuth
        racer.yaw -= steer * revSign * steerRate * dt

        val mudGripScale = if (trailWear?.inPuddle == true) 0.80f else if (trailWear?.inRut == true) 0.92f else 1.0f
        val latGrip = (if (!isPro) 7.4f else 6.4f) * tuning.handlingMultiplier * mudGripScale
        val newLat = latSpeed * (1f - latGrip * dt).coerceAtLeast(0.12f)

        val newSin = sin(racer.yaw)
        val newCos = cos(racer.yaw)
        racer.vx = newSin * newFwd + newCos * newLat
        racer.vz = newCos * newFwd - newSin * newLat

        racer.x = ArchipelagoDef.clampToWorld(racer.x + racer.vx * dt)
        racer.z = ArchipelagoDef.clampToWorld(racer.z + racer.vz * dt)
        resolveLandRockCollision(racer, bodyRadius = 1.25f)

        // ---------------------------------------------------------------------
        // TRUE 4-WHEEL TERRAIN CONTACT & INDEPENDENT WISHBONE SUSPENSION SOLVER
        // ---------------------------------------------------------------------
        val rutBump = trailWear?.rutBumpY ?: 0f
        for (i in 0 until 4) {
            val wx = WHEEL_LOCAL_X[i]
            val wz = WHEEL_LOCAL_Z[i]
            val worldX = racer.x + newCos * wx + newSin * wz
            val worldZ = racer.z - newSin * wx + newCos * wz
            val wheelRut = if (i % 2 == 0) rutBump else -rutBump * 0.45f
            scratchWheelGroundY[i] = max(ArchipelagoDef.evalTerrainHeight(worldX, worldZ) + wheelRut, minWaterFloor)
        }

        val yFL = scratchWheelGroundY[0] // local (-X, +Z)
        val yFR = scratchWheelGroundY[1] // local (+X, +Z)
        val yRL = scratchWheelGroundY[2] // local (-X, -Z)
        val yRR = scratchWheelGroundY[3] // local (+X, -Z)

        val frontAvgY = (yFL + yFR) * 0.5f
        val rearAvgY = (yRL + yRR) * 0.5f
        val plusXAvgY = (yFR + yRR) * 0.5f
        val minusXAvgY = (yFL + yRL) * 0.5f
        val fourWheelAvgY = (yFL + yFR + yRL + yRR) * 0.25f
        val centerGroundY = max(ArchipelagoDef.evalTerrainHeight(racer.x, racer.z), minWaterFloor)
        val targetChassisY = max(fourWheelAvgY, centerGroundY - 0.06f)

        var airborne = false
        var hardLandingImpact = 0f
        if (racer.y > targetChassisY + 0.14f) {
            airborne = true
            racer.vy -= 15.5f * dt
            racer.y += racer.vy * dt
            if (racer.y <= targetChassisY) {
                hardLandingImpact = (-racer.vy).coerceAtLeast(0f)
                if (hardLandingImpact > 3.2f) {
                    racer.lastHardLandingImpact = max(racer.lastHardLandingImpact, hardLandingImpact)
                }
                racer.y = targetChassisY
                racer.vy = 0f
                airborne = false
            }
        } else {
            val prevY = racer.y
            racer.y += (targetChassisY - racer.y) * (dt * 24f).coerceAtMost(1f)
            val riseRate = (racer.y - prevY) / dt.coerceAtLeast(0.004f)
            racer.vy = riseRate.coerceIn(-6f, 5.2f)
        }

        // Exact right-handed plane-fit angles matching RaceWorldRenderer.buildRacerMatrix
        val rawGroundPitch = atan2(frontAvgY - rearAvgY, ATV_WHEELBASE).coerceIn(-0.62f, 0.62f)
        val rawGroundRoll = atan2(plusXAvgY - minusXAvgY, ATV_TRACK_WIDTH).coerceIn(-0.62f, 0.62f)
        val turnBodyRoll = (steer * 0.12f * (abs(newFwd) / 16f).coerceIn(0f, 1.25f))
        val targetPitch = rawGroundPitch
        val targetRoll = rawGroundRoll + turnBodyRoll

        // Balanced-sim ATV rollover & bump-endo dynamics (stable cleanly; tips on reckless high-speed cuts,
        // off-camber mud ruts, steep bumps, or crosswind airborne tumble!)
        val playerScale = if (racer.isPlayer) 1.0f else 0.25f
        val speedAbs = abs(newFwd)
        val excessTurnSpeed = ((speedAbs - 14.5f) / 11.5f).coerceIn(0f, 1.85f)
        val hardCut = ((abs(steer) - 0.55f) / 0.45f).coerceIn(0f, 1f)
        val offCamberBoost = 1f + max(0f, sign(steer) * rawGroundRoll * 2.8f)
        val boostFactor = if (racer.boostActive) 1.38f else 1.0f
        val rutCatchBoost = if (trailWear?.inRut == true) 1.18f else 1.0f
        val centrifugalRollT = steer * hardCut * excessTurnSpeed * excessTurnSpeed * offCamberBoost * boostFactor * rutCatchBoost * 18.0f

        // Uneven terrain bump / hard landing kick into roll & pitch
        val diagTwist = abs((yFL - yRR) - (yFR - yRL))
        val bumpRollT = if (speedAbs > 15.0f && diagTwist > 0.28f) {
            sign(plusXAvgY - minusXAvgY) * (diagTwist - 0.28f) * ((speedAbs - 15f) / 10f) * 14.5f
        } else 0f
        val landingPitchT = if (hardLandingImpact > 4.6f) {
            (rawGroundPitch - racer.pitch) * hardLandingImpact * 1.35f
        } else 0f

        // Crosswind + air friction tumble torque when launched high off island cliffs
        val windRad = Math.toRadians(params.windDirectionDeg.toDouble()).toFloat()
        val windDirX = cos(windRad)
        val windDirZ = sin(windRad)
        val crossWind = (windDirX * newCos - windDirZ * newSin) * params.windSpeed
        val airWindRollT = if (airborne && abs(crossWind) > 10f) {
            sign(crossWind) * ((abs(crossWind) - 10f) / 12f) * 6.5f
        } else 0f
        val airAeroPitchT = if (airborne && speedAbs > 18f && abs(racer.pitch) > 0.30f) {
            sign(racer.pitch) * ((speedAbs - 18f) / 10f) * 5.2f
        } else 0f

        val extraRollT = (centrifugalRollT + bumpRollT + airWindRollT) * playerScale
        val extraPitchT = (landingPitchT + airAeroPitchT) * playerScale

        // Spring-damper restores smoothly on normal terrain, weakens past ~48 deg tipping point
        val rollExcess = (abs(racer.roll - rawGroundRoll) / 1.35f).coerceIn(0f, 1f)
        val pitchExcess = (abs(racer.pitch - rawGroundPitch) / 1.35f).coerceIn(0f, 1f)
        val rollSpring = (if (airborne) 3.4f else 24.0f) * (1f - rollExcess * rollExcess * 0.78f).coerceAtLeast(0.18f)
        val pitchSpring = (if (airborne) 3.4f else 24.0f) * (1f - pitchExcess * pitchExcess * 0.74f).coerceAtLeast(0.20f)
        val angDamp = if (airborne) 1.5f else 5.8f

        racer.rollVel += ((targetRoll - racer.roll) * rollSpring + extraRollT) * dt
        racer.pitchVel += ((targetPitch - racer.pitch) * pitchSpring + extraPitchT) * dt
        racer.rollVel *= (1f - angDamp * dt).coerceAtLeast(0.2f)
        racer.pitchVel *= (1f - angDamp * dt).coerceAtLeast(0.2f)
        racer.roll = VehicleCapsizePhysics.wrapAngle(racer.roll + racer.rollVel * dt)
        racer.pitch = VehicleCapsizePhysics.wrapAngle(racer.pitch + racer.pitchVel * dt)

        val relRoll = abs(racer.roll - rawGroundRoll)
        val relPitch = abs(racer.pitch - rawGroundPitch)
        racer.stabilityRisk = max(
            relRoll / VehicleCapsizePhysics.CAPSIZE_ROLL_RAD,
            relPitch / VehicleCapsizePhysics.CAPSIZE_PITCH_RAD
        ).coerceIn(0f, 1f)

        if (racer.isPlayer && (abs(racer.roll) >= VehicleCapsizePhysics.CAPSIZE_ROLL_RAD || abs(racer.pitch) >= VehicleCapsizePhysics.CAPSIZE_PITCH_RAD)) {
            racer.isCapsized = true
            racer.capsizeTimer = 0f
            racer.rockProgress = 0f
            racer.rockLastDir = 0
            racer.capsizeCause = when {
                abs(racer.pitch) >= VehicleCapsizePhysics.CAPSIZE_PITCH_RAD -> "BUMP ENDO FLIP"
                abs(airWindRollT) > abs(centrifugalRollT) -> "CROSSWIND TUMBLE"
                abs(bumpRollT) > abs(centrifugalRollT) -> "RUT / BUMP ROLLOVER"
                else -> "HIGH-SPEED ROLLOVER"
            }
            if (abs(racer.pitch) >= VehicleCapsizePhysics.CAPSIZE_PITCH_RAD && abs(racer.roll) < 1.2f) {
                racer.roll = (if (racer.roll >= 0f) 1f else -1f) * 2.55f
                racer.pitch *= 0.35f
            }
            buoyancy?.emitSplashBurst(racer.x, groundY + 0.25f, racer.z, count = 10, strength = 1.3f)
        }

        // Per-wheel independent vertical suspension travel (keeps all 4 tires planted on uneven dunes!)
        val sinP = sin(racer.pitch)
        val sinR = sin(racer.roll)
        val suspLerp = (dt * 22f).coerceAtMost(1f)
        for (i in 0 until 4) {
            val wx = WHEEL_LOCAL_X[i]
            val wz = WHEEL_LOCAL_Z[i]
            val wheelChassisY = racer.y + sinP * wz + sinR * wx
            val deltaY = scratchWheelGroundY[i] - wheelChassisY
            val targetOffset = if (airborne) {
                -0.15f
            } else {
                deltaY.coerceIn(-0.18f, 0.22f)
            }
            racer.wheelOffsetY[i] += (targetOffset - racer.wheelOffsetY[i]) * suspLerp
            racer.wheelGrounded[i] = !airborne && deltaY >= -0.18f
        }

        // Wheel spin & front tire steer angles
        racer.wheelSpinDeg = (racer.wheelSpinDeg + (newFwd / 0.37f) * 57.2958f * dt) % 360f
        val targetSteerVisual = -steer * 28f
        racer.steerVisualDeg += (targetSteerVisual - racer.steerVisualDeg) * (dt * 12f).coerceAtMost(1f)
    }

    private fun resolveLandRockCollision(racer: RacerEntity, bodyRadius: Float) {
        for (rock in CovePlacements.coveRockObstacles) {
            val dx = racer.x - rock.x
            val dz = racer.z - rock.z
            val minDist = rock.radius * 0.85f + bodyRadius
            val d2 = dx * dx + dz * dz
            if (d2 < minDist * minDist && d2 > 1e-4f) {
                val dist = kotlin.math.sqrt(d2)
                val nx = dx / dist
                val nz = dz / dist
                val push = minDist - dist
                racer.x += nx * push
                racer.z += nz * push
                val vn = racer.vx * nx + racer.vz * nz
                if (vn < 0f) {
                    if (-vn > 2.2f) {
                        racer.lastCollisionImpact = max(racer.lastCollisionImpact, -vn)
                    }
                    racer.vx -= nx * vn * 1.15f
                    racer.vz -= nz * vn * 1.15f
                }
            }
        }
    }
}
