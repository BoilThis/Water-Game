package com.example.engine.physics

import com.example.engine.model.PropKind
import com.example.engine.model.SimulationParams
import com.example.engine.model.WaterSample
import com.example.engine.model.SimulationMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sqrt

internal class BuoyancySubmergedDynamics(
    private val sprayEmitter: BuoyancySprayEmitter,
    private val hullSprayEvaluator: HullStationSprayEvaluator
) {
    private val scratchCoastalFlow = FloatArray(5)

    fun stepSubmergedDynamics(
        body: BuoyantBody,
        spec: VesselHullSpec?,
        isBoat: Boolean,
        dt: Float,
        safeDt: Float,
        simTime: Float,
        gravity: Float,
        sinY: Float,
        cosY: Float,
        windDirX: Float,
        windDirZ: Float,
        bow: WaterSample,
        stern: WaterSample,
        portSide: WaterSample,
        starbSide: WaterSample,
        bowWaveRise: Float,
        avgWaterY: Float,
        fwdSpeedPre: Float,
        submergence: Float,
        weightScale: Float,
        weightInertia: Float,
        humpFactor: Float,
        dynamicTrimPitch: Float,
        turnBankRoll: Float,
        params: SimulationParams,
        surface: WaterSurfaceField
    ) {
        val reEnteringFromJump = body.isAirborne || (!body.wasSubmerged && body.vy < -1.75f)
        val splashThreshold = if (isBoat) -1.75f else -2.1f
        if (reEnteringFromJump && body.vy < splashThreshold) {
            val impactSpeed = (-body.vy).coerceIn(1.75f, 12.5f)
            val impactScale = ((impactSpeed - 1.5f) / 6.5f).coerceIn(0.28f, 1.35f)
            val massSplashBoost = if (isBoat) (0.82f + weightScale * 0.18f) else 1.0f
            surface.injectRipple(
                body.x,
                body.z,
                simTime,
                amplitude = ((0.06f + impactScale * 0.12f) * massSplashBoost).coerceAtMost(0.24f)
            )
            if (params.sprayEnabled) {
                if (isBoat) {
                    hullSprayEvaluator.emitHullSplashdownSheets(
                        body = body,
                        sinY = sinY,
                        cosY = cosY,
                        waterY = avgWaterY,
                        impactSpeed = impactSpeed,
                        weightScale = weightScale,
                        emitter = sprayEmitter
                    )
                    surface.foamField.stampFoam(
                        body.x,
                        body.z,
                        (0.65f + impactScale * 0.30f).coerceAtMost(0.96f),
                        radiusMeters = (1.6f + impactScale * 0.85f).coerceAtMost(2.8f)
                    )
                } else {
                    sprayEmitter.emitSplashBurst(
                        body.x,
                        avgWaterY + 0.14f,
                        body.z,
                        count = (6 + (impactScale * 11f * massSplashBoost).toInt()).coerceIn(6, 22),
                        strength = (1.25f + impactScale * 1.55f) * (0.9f + weightScale * 0.08f)
                    )
                }
            }
            // Absorb part of vertical impact energy with realistic bow slap + oblique wave-landing roll impulse
            if (isBoat) {
                body.vPitch -= (impactScale * 0.42f / weightInertia).coerceAtMost(0.65f)
                if (body.racerIndex >= 0 && impactSpeed > 3.6f && (abs(body.roll) > 0.28f || abs(body.inputSteer) > 0.55f)) {
                    val obliqueRoll = (body.roll * 1.45f + body.inputSteer * 0.95f) * impactScale * (if (body.racerIndex == 0) 1.0f else 0.35f)
                    body.vRoll += obliqueRoll.coerceIn(-2.8f, 2.8f)
                }
            }
        }
        if (reEnteringFromJump && isBoat && body.airTime > 0.28f) {
            body.landedJumpAirTime = body.airTime
        }
        body.wasSubmerged = true
        body.isAirborne = false
        body.airTime = 0f

        val heaveSpring = if (spec != null) (26.0f * spec.heaveSpringScale) / (0.76f + 0.24f * sqrt(weightScale)) else 26.0f
        val heaveDamp = if (spec != null) (3.6f * (0.85f + 0.15f * weightInertia)) else 3.6f
        val lift = submergence * heaveSpring
        body.vy += (gravity + lift) * dt
        // When cresting a steep wave at planing speed, avoid artificially sucking the hull back down
        val effectiveHeaveDamp = if (spec != null && spec.waveJumpGain > 0.05f && body.planingFactor > 0.35f && body.vy > 1.2f && submergence < 0.26f) {
            heaveDamp * 0.30f
        } else {
            heaveDamp
        }
        body.vy *= (1f - effectiveHeaveDamp * dt).coerceAtLeast(0.2f)

        // Wave-crest ramp launching when hydroplaning at high speed over steep swells
        val isAutoOnly = params.boatAutopilot && body.racerIndex < 0
        if (spec != null && spec.waveJumpGain > 0.05f && !isAutoOnly && !body.anchored && !body.isGrounded && body.planingFactor > 0.25f && fwdSpeedPre > 6.0f) {
            val waveRampSlope = (bow.height - stern.height) / (body.halfLength * 2f)
            if (waveRampSlope > 0.036f) {
                val perkJump = if (body.vesselType == com.example.engine.model.VesselType.RACING_HYDROPLANE) 1.18f else 1.0f
                val rampVy = (fwdSpeedPre * waveRampSlope * 0.82f + max(0f, bowWaveRise) * 0.38f) *
                    body.planingFactor * spec.waveJumpGain * perkJump / (0.72f + 0.28f * weightInertia)
                if (rampVy > body.vy && rampVy > 0.85f) {
                    body.vy += (rampVy - body.vy) * (dt * 10.5f).coerceAtMost(0.85f)
                }
            }
        }

        if (spec != null && !isAutoOnly) {
            val fwdV = body.vx * sinY + body.vz * cosY
            val latV = body.vx * cosY - body.vz * sinY
            val headingDotWind = sinY * windDirX + cosY * windDirZ
            // Tempest V-42 signature perk "Wave Breaker": slices cleanly through heavy storm swells
            val headSeaCut = if (body.vesselType == com.example.engine.model.VesselType.OFFSHORE_VHULL) 0.35f else 1.0f
            val headSeaDrag = if (fwdV > 0.2f && headingDotWind < 0f) {
                (-headingDotWind) * headSeaCut * (params.windSpeed * 0.012f + params.waveHeight * 0.14f) / (0.72f + 0.28f * weightInertia)
            } else {
                0f
            }
            val boostDragCut = if (body.boostActive) 0.80f else 1.0f
            val wettedDragBase = spec.baseDrag * boostDragCut * (1f - 0.39f * body.planingFactor) * (0.86f + 0.14f * sqrt(weightScale))
            val humpDrag = if (fwdV > 0f && spec.canPlane) humpFactor * (0.34f * (0.55f + 0.45f * sqrt(weightScale))) else 0f
            val linearFwdDrag = wettedDragBase + humpDrag + headSeaDrag + spec.quadDrag * boostDragCut * abs(fwdV)
            val newFwd = fwdV * (1f - linearFwdDrag * dt).coerceAtLeast(0.18f)
            // F1 Tunnel Cat signature perk "Rail Carve": +30% lateral bite in turns
            val railCarveMul = if (body.vesselType == com.example.engine.model.VesselType.INSHORE_TUNNEL) 1.30f else 1.0f
            val latDrag = (spec.latDrag * railCarveMul * (1f - 0.18f * body.planingFactor)) / (0.82f + 0.18f * sqrt(weightScale))
            val newLat = latV * (1f - latDrag * dt).coerceAtLeast(0.15f)
            body.vx = sinY * newFwd + cosY * newLat
            body.vz = cosY * newFwd - sinY * newLat
            body.vYaw *= (1f - (spec.yawDamp / (0.80f + 0.20f * sqrt(weightScale))) * dt).coerceAtLeast(0.2f)
        } else {
            val waterDrag = if (body.kind == PropKind.CRATE) 1.05f else 0.92f
            body.vx *= (1f - waterDrag * dt).coerceAtLeast(0.2f)
            body.vz *= (1f - waterDrag * dt).coerceAtLeast(0.2f)
            body.vYaw *= (1f - 2.4f * dt).coerceAtLeast(0.2f)
        }

        // Real shallow-water swash/backwash horizontal current drag in Coastal Shore mode
        if (params.mode == SimulationMode.COASTAL_SHORE && !body.anchored && !isAutoOnly) {
            surface.sampleCoastalFlow(body.x, body.z, scratchCoastalFlow)
            val sweDepth = scratchCoastalFlow[0]
            if (sweDepth > 0.02f) {
                val flowCouple = if (isBoat) (0.45f / weightInertia) else 1.25f
                body.vx += (scratchCoastalFlow[1] - body.vx) * (flowCouple * dt).coerceAtMost(0.32f)
                body.vz += (scratchCoastalFlow[2] - body.vz) * (flowCouple * dt).coerceAtMost(0.32f)
            }
        }

        // Sand beaching friction — Apex Ski Pro "Shallow Skim" glides over shallow reefs/sandbars!
        val seabedNow = surface.getSeabedHeight(body.x, body.z, params.mode)
        val skipShallowDrag = body.vesselType == com.example.engine.model.VesselType.JET_SKI && seabedNow < -0.05f
        val beachPitchHint = if (skipShallowDrag) {
            body.isGrounded = false
            0f
        } else {
            MarineCollisionSolver.applyShoreBeaching(body, dt, avgWaterY, params, surface)
        }

        val waveTiltCut = if (body.vesselType == com.example.engine.model.VesselType.OFFSHORE_VHULL) 0.72f else 1.0f
        val waveTiltScale = if (spec != null) (spec.waveTiltDamping * waveTiltCut / (0.74f + 0.26f * sqrt(weightScale))) else 0.78f
        val rawWavePitch = atan2(bow.height - stern.height, body.halfLength * 2f)
        val rawWaveRoll = atan2(portSide.height - starbSide.height, body.halfWidth * 2f)
        val wavePitch = rawWavePitch * waveTiltScale
        val targetPitch = if (body.isGrounded && isBoat) {
            wavePitch * 0.35f + beachPitchHint + dynamicTrimPitch * 0.3f
        } else {
            wavePitch + dynamicTrimPitch
        }
        val targetRoll = rawWaveRoll * waveTiltScale + turnBankRoll

        val rotSpring = if (spec != null) (18f * spec.rotSpringScale) / sqrt(weightScale) else 18f
        val rotDamp = if (spec != null) 4.2f * (0.85f + 0.15f * weightInertia) else 4.2f

        if (isBoat && spec != null && body.racerIndex >= 0 && !isAutoOnly) {
            if (body.isCapsized) {
                body.capsizeTimer += dt
                val invertedTargetRoll = if (body.roll >= 0f) PI.toFloat() else -PI.toFloat()
                val rock = VehicleCapsizePhysics.stepInteractiveRockRecovery(
                    steerInput = body.inputSteer,
                    isPlayer = body.racerIndex == 0,
                    dt = dt,
                    currentProgress = body.rockProgress,
                    lastDir = body.rockLastDir,
                    capsizeTimer = body.capsizeTimer
                )
                body.rockProgress = rock.progress
                body.rockLastDir = rock.lastDir

                if (rock.rightedNow) {
                    body.isCapsized = false
                    body.capsizeCause = null
                    body.rockProgress = 0f
                    body.rockLastDir = 0
                    body.capsizeTimer = 0f
                    body.stabilityRisk = 0f
                    body.justRightedFromCapsize = true
                    val rightSign = if (body.roll >= 0f) -1f else 1f
                    body.roll = rightSign * 0.38f
                    body.pitch = 0f
                    body.vRoll = rightSign * 2.4f
                    body.vPitch = 0f
                    body.vy = max(body.vy, 1.75f)
                    if (params.sprayEnabled) {
                        sprayEmitter.emitSplashBurst(body.x, avgWaterY + 0.14f, body.z, count = 14, strength = 1.9f)
                    }
                    surface.injectRipple(body.x, body.z, simTime, amplitude = 0.22f)
                } else {
                    // Inverted hull bobs realistically hull-up, rocking wider as the player pumps left/right
                    val rollErr = VehicleCapsizePhysics.wrapAngle(invertedTargetRoll - body.roll)
                    body.vRoll += (rollErr * 5.2f + rock.rollImpulse) * dt
                    body.vPitch += (wavePitch * 0.45f - body.pitch) * 6.5f * dt
                    body.vRoll *= (1f - 2.6f * dt).coerceAtLeast(0.25f)
                    body.vPitch *= (1f - 3.6f * dt).coerceAtLeast(0.25f)
                    body.roll = VehicleCapsizePhysics.wrapAngle(body.roll + body.vRoll * dt)
                    body.pitch = (body.pitch + body.vPitch * dt).coerceIn(-1.45f, 1.45f)
                    body.stabilityRisk = 1.0f
                }
            } else {
                // Balanced-sim upright stability: natural righting curve weakens past ~48 deg so real
                // oversteering, storm crosswinds, wave slams, or aero bow-lift can tip the hull over!
                val (extraRollT, extraPitchT, cause) = VehicleCapsizePhysics.computeBoatDestabilizingTorques(
                    body = body,
                    spec = spec,
                    fwdSpeed = fwdSpeedPre,
                    sinY = sinY,
                    cosY = cosY,
                    windDirX = windDirX,
                    windDirZ = windDirZ,
                    waveRollSlope = rawWaveRoll,
                    wavePitchSlope = rawWavePitch,
                    simTime = simTime,
                    params = params
                )
                val rollNorm = (abs(body.roll) / 1.40f).coerceIn(0f, 1f)
                val pitchNorm = (abs(body.pitch) / 1.35f).coerceIn(0f, 1f)
                val rightingRollScale = (1f - rollNorm * rollNorm * 0.78f).coerceAtLeast(0.18f)
                val rightingPitchScale = (1f - pitchNorm * pitchNorm * 0.72f).coerceAtLeast(0.22f)

                body.vPitch += ((targetPitch - body.pitch) * rotSpring * rightingPitchScale + extraPitchT) * dt
                body.vRoll += ((targetRoll - body.roll) * rotSpring * rightingRollScale + extraRollT) * dt
                body.vPitch *= (1f - rotDamp * dt).coerceAtLeast(0.2f)
                body.vRoll *= (1f - rotDamp * dt).coerceAtLeast(0.2f)
                body.pitch = VehicleCapsizePhysics.wrapAngle(body.pitch + body.vPitch * dt)
                body.roll = VehicleCapsizePhysics.wrapAngle(body.roll + body.vRoll * dt)

                val risk = max(abs(body.roll) / VehicleCapsizePhysics.CAPSIZE_ROLL_RAD, abs(body.pitch) / VehicleCapsizePhysics.CAPSIZE_PITCH_RAD).coerceIn(0f, 1f)
                body.stabilityRisk = risk

                if (abs(body.roll) >= VehicleCapsizePhysics.CAPSIZE_ROLL_RAD || abs(body.pitch) >= VehicleCapsizePhysics.CAPSIZE_PITCH_RAD) {
                    body.isCapsized = true
                    body.capsizeTimer = 0f
                    body.rockProgress = 0f
                    body.rockLastDir = 0
                    body.capsizeCause = cause ?: if (abs(body.pitch) >= VehicleCapsizePhysics.CAPSIZE_PITCH_RAD) "AERO BLOW-OVER" else "HIGH-SPEED OVERTURN"
                    // Convert pitch-over cleanly into inverted turtle roll so inverted hull floats naturally
                    if (abs(body.pitch) >= VehicleCapsizePhysics.CAPSIZE_PITCH_RAD && abs(body.roll) < 1.2f) {
                        body.roll = (if (body.roll >= 0f) 1f else -1f) * 2.55f
                        body.pitch *= 0.35f
                    }
                    if (params.sprayEnabled) {
                        sprayEmitter.emitSplashBurst(body.x, avgWaterY + 0.16f, body.z, count = 18, strength = 2.2f)
                    }
                    surface.injectRipple(body.x, body.z, simTime, amplitude = 0.26f)
                }
            }
        } else {
            body.vPitch += (targetPitch - body.pitch) * rotSpring * dt
            body.vRoll += (targetRoll - body.roll) * rotSpring * dt
            body.vPitch *= (1f - rotDamp * dt).coerceAtLeast(0.2f)
            body.vRoll *= (1f - rotDamp * dt).coerceAtLeast(0.2f)
            body.pitch = (body.pitch + body.vPitch * dt).coerceIn(-0.62f, 0.62f)
            body.roll = (body.roll + body.vRoll * dt).coerceIn(-0.62f, 0.62f)
        }

        if (!(isBoat && params.boatAutopilot)) {
            body.yaw += body.vYaw * dt
        }

        // Boat-only path-aligned Kelvin V-wake, rooster-tail planing spray & physics-gated bow spray
        if (spec != null) {
            stepBoatWakeAndSpray(
                body = body,
                spec = spec,
                sinY = sinY,
                cosY = cosY,
                bow = bow,
                stern = stern,
                bowWaveRise = bowWaveRise,
                avgWaterY = avgWaterY,
                fwdSpeedPre = fwdSpeedPre,
                weightScale = weightScale,
                dt = dt,
                safeDt = safeDt,
                simTime = simTime,
                params = params,
                surface = surface
            )
        }
    }

    private fun stepBoatWakeAndSpray(
        body: BuoyantBody,
        spec: VesselHullSpec,
        sinY: Float,
        cosY: Float,
        bow: WaterSample,
        stern: WaterSample,
        bowWaveRise: Float,
        avgWaterY: Float,
        fwdSpeedPre: Float,
        weightScale: Float,
        dt: Float,
        safeDt: Float,
        simTime: Float,
        params: SimulationParams,
        surface: WaterSurfaceField
    ) {
        val horizSpeed = sqrt(body.vx * body.vx + body.vz * body.vz)
        val hydro = WaterSurfaceField.computeHydroWakeMetrics(
            spec = spec,
            speed = horizSpeed,
            weightScale = weightScale,
            planingFactor = body.planingFactor,
            yawRate = body.vYaw
        )
        val sternDist = abs(spec.sternZ)
        val sternX = body.x - sinY * sternDist
        val sternZ = body.z - cosY * sternDist
        val distMoved = if (body.lastWakeX.isNaN()) {
            hydro.sternStepMeters + 1f
        } else {
            val dx = sternX - body.lastWakeX
            val dz = sternZ - body.lastWakeZ
            sqrt(dx * dx + dz * dz)
        }
        body.wakeTimer += dt
        if (horizSpeed > 0.35f) {
            val pathX = body.vx / horizSpeed
            val pathZ = body.vz / horizSpeed
            // Pin live stern anchor directly to the moving transom every physics tick (zero stern-to-wake lag gap!)
            surface.updateLiveWakeHead(
                x = sternX,
                z = sternZ,
                fwdX = pathX,
                fwdZ = pathZ,
                simTime = simTime,
                speedNorm = hydro.foamEnergy,
                widthScale = hydro.widthScale,
                persistScale = hydro.persistScale,
                shipSpeedMps = horizSpeed,
                halfBeamMeters = hydro.halfBeamMeters,
                kelvinAmpMeters = hydro.kelvinAmpMeters
            )
            if (horizSpeed > 0.55f &&
                (distMoved >= hydro.sternStepMeters || (body.wakeTimer >= 0.75f && distMoved >= hydro.sternStepMeters * 0.45f))
            ) {
                body.wakeTimer = 0f
                body.lastWakeX = sternX
                body.lastWakeZ = sternZ
                surface.injectWakeNode(
                    x = sternX,
                    z = sternZ,
                    fwdX = pathX,
                    fwdZ = pathZ,
                    simTime = simTime,
                    speedNorm = hydro.foamEnergy,
                    widthScale = hydro.widthScale,
                    persistScale = hydro.persistScale,
                    shipSpeedMps = horizSpeed,
                    halfBeamMeters = hydro.halfBeamMeters,
                    kelvinAmpMeters = hydro.kelvinAmpMeters
                )
                if (params.sprayEnabled && horizSpeed > 1.2f && !body.isGrounded) {
                    sprayEmitter.emitUnderwaterBubbles(sternX, stern.height - spec.draftDepth * 1.05f, sternZ, count = spec.sternBubbleCount)
                }
            }
        }

        // Vessel-specific transom rooster-tail plume (dense atomized jet fan for Hydroplane, crisp for Cruiser, 0 for Freighter)
        val roosterMinSpeed = if (spec.roosterTailScale > 2.0f) 5.2f else 8.5f
        val roosterMinPlan = if (spec.roosterTailScale > 2.0f) 0.20f else 0.45f
        if (params.sprayEnabled && spec.roosterTailScale > 0.05f && body.planingFactor > roosterMinPlan &&
            horizSpeed > roosterMinSpeed && !body.isGrounded && body.roosterCooldown <= 0f
        ) {
            val roosterDist = abs(spec.sternZ) + (if (spec.roosterTailScale > 2.0f) 0.02f else 0.16f)
            val roosterX = body.x - sinY * roosterDist
            val roosterZ = body.z - cosY * roosterDist
            val pathX = body.vx / horizSpeed
            val pathZ = body.vz / horizSpeed
            val baseStrength = (0.68f + (horizSpeed - roosterMinSpeed) * 0.075f).coerceIn(0.68f, 2.05f)
            val plumeStrength = (baseStrength * (0.65f + 0.35f * spec.roosterTailScale)).coerceIn(0.45f, 3.85f)
            val plumeCount = when {
                spec.roosterTailScale > 2.0f -> if (horizSpeed > 13f) 14 else 9
                horizSpeed > 15f -> 3
                else -> 2
            }
            sprayEmitter.emitRoosterTail(
                x = roosterX,
                y = stern.height + 0.02f,
                z = roosterZ,
                fwdX = pathX,
                fwdZ = pathZ,
                boatVx = body.vx,
                boatVz = body.vz,
                count = plumeCount,
                strength = plumeStrength,
                roosterScale = spec.roosterTailScale
            )
            val baseCooldown = if (spec.roosterTailScale > 2.0f) 0.020f else (0.11f - body.planingFactor * 0.04f)
            body.roosterCooldown = baseCooldown.coerceIn(0.018f, 0.12f)
        }

        // Multi-station V-hull hydrodynamic spray & bow-shoulder slicing calculation
        // driven by VesselHullSpec (stations, deadrise, flare, beam), weight, speed, turns, and live FFT waves
        hullSprayEvaluator.evaluateHullStationSpray(
            body = body,
            spec = spec,
            sinY = sinY,
            cosY = cosY,
            fwdSpeed = fwdSpeedPre,
            weightScale = weightScale,
            safeDt = safeDt,
            simTime = simTime,
            params = params,
            surface = surface,
            emitter = sprayEmitter
        )

        // Track live bow wave-plunge velocity (dot(eta_wave) - dot(y_hull_bow)) for Archimedes plunge-wake amplification
        val bowVertVel = body.vy + body.vPitch * body.halfLength
        val relativePlunge = max(0f, bowWaveRise - bowVertVel)
        body.bowPlungeSpeed = relativePlunge

        // Natural physics-gated bow spray on real wave crest impacts
        if (params.sprayEnabled && horizSpeed > 1.8f && !body.isGrounded && body.sprayCooldown <= 0f) {
            val waveSlopeBump = max(0f, bow.height - avgWaterY)
            val seaStateEnergy = params.waveHeight * 0.65f + params.windSpeed * 0.025f
            val plungeImpact = relativePlunge + waveSlopeBump * 1.6f
            if (seaStateEnergy > 0.42f && plungeImpact > 0.92f) {
                val bowX = body.x + sinY * spec.bowAnchorZ
                val bowZ = body.z + cosY * spec.bowAnchorZ
                val pathX = body.vx / horizSpeed
                val pathZ = body.vz / horizSpeed
                val sprayStrength = ((0.75f + (plungeImpact - 0.85f) * 0.55f + seaStateEnergy * 0.25f) *
                    (0.85f + weightScale * 0.12f) * spec.sprayHeightScale)
                    .coerceIn(0.8f, 2.8f)
                val count = (2 + ((plungeImpact - 0.85f) * 3.5f * spec.sprayFluxScale).toInt()).coerceIn(2, 9)
                sprayEmitter.emitBowSpray(
                    x = bowX,
                    y = bow.height + 0.10f,
                    z = bowZ,
                    fwdX = pathX,
                    fwdZ = pathZ,
                    boatVx = body.vx,
                    boatVz = body.vz,
                    count = count,
                    strength = sprayStrength
                )
                body.sprayCooldown = (0.28f + sprayEmitter.nextRand() * 0.34f).coerceIn(0.24f, 0.70f)
            }
        }
    }

    fun stepAirborneDynamics(
        body: BuoyantBody,
        spec: VesselHullSpec?,
        isBoat: Boolean,
        dt: Float,
        gravity: Float,
        bow: WaterSample,
        stern: WaterSample,
        portSide: WaterSample,
        starbSide: WaterSample,
        submergence: Float,
        weightScale: Float
    ) {
        // Airborne ballistic arc (wave jump or initial drop): pure gravity + mild aerodynamic stability
        body.vy += gravity * dt
        body.isGrounded = false
        body.bowSliceIntensity = 0f
        val airborneClearance = if (spec != null) {
            if (spec.waveJumpGain <= 0.01f) {
                // Full-displacement heavy ships (e.g. Container Freighter) only go airborne if dropped completely clear of water
                -(spec.draftDepth + 0.35f)
            } else {
                -(0.10f + max(0f, spec.draftDepth - 0.48f))
            }
        } else {
            -0.10f
        }
        val isClearOfWater = !isBoat || submergence < airborneClearance
        if (isBoat && isClearOfWater) {
            val sheetFade = (1f - dt * 14f).coerceAtLeast(0f)
            for (sideArr in body.spraySheetStations) {
                for (st in sideArr) {
                    st.alpha *= sheetFade
                    st.reach *= sheetFade
                    st.peakHeight *= sheetFade
                }
            }
        }
        body.airTime += dt
        if (isBoat && body.airTime > 0.06f && submergence < airborneClearance) {
            body.isAirborne = true
            if (body.airTime > 0.08f && submergence < airborneClearance - 0.06f) {
                body.wasSubmerged = false // re-arm full splashdown ripple + spray on landing
            }
            // Aerodynamic pitch-up & air-friction tumble while jumping big wave crests at high speed
            val airDrag = (1f - 0.08f * dt).coerceAtLeast(0.85f)
            body.vx *= airDrag
            body.vz *= airDrag
            val airSpeed = sqrt(body.vx * body.vx + body.vz * body.vz)
            if (body.racerIndex == 0 && !body.isCapsized && airSpeed > 18.0f && body.pitch > 0.26f) {
                val aeroLift = ((airSpeed - 18.0f) / 10.0f).coerceIn(0f, 1.6f) * (body.pitch - 0.22f) * 9.5f
                body.vPitch += aeroLift * dt
            } else if (!body.isCapsized) {
                body.vPitch += (0.04f - body.pitch) * 2.0f * dt
                body.vRoll += (0f - body.roll) * 2.2f * dt
            }
            body.vPitch *= (1f - 1.4f * dt).coerceAtLeast(0.4f)
            body.vRoll *= (1f - 1.6f * dt).coerceAtLeast(0.4f)
            body.vYaw *= (1f - 1.2f * dt).coerceAtLeast(0.4f)
            body.pitch = VehicleCapsizePhysics.wrapAngle(body.pitch + body.vPitch * dt)
            body.roll = VehicleCapsizePhysics.wrapAngle(body.roll + body.vRoll * dt)
            body.yaw += body.vYaw * dt
        } else if (isBoat && spec != null && !isClearOfWater) {
            // Deep keel still immersed in wave trough: gently damp heave & settle back without airborne snap
            body.vy *= (1f - 1.8f * dt).coerceAtLeast(0.4f)
            val waveTiltScale = spec.waveTiltDamping / (0.74f + 0.26f * sqrt(weightScale))
            val targetPitch = atan2(bow.height - stern.height, body.halfLength * 2f) * waveTiltScale
            val targetRoll = atan2(portSide.height - starbSide.height, body.halfWidth * 2f) * waveTiltScale
            val rotSpring = (12f * spec.rotSpringScale) / sqrt(weightScale)
            body.vPitch += (targetPitch - body.pitch) * rotSpring * dt
            body.vRoll += (targetRoll - body.roll) * rotSpring * dt
            body.vPitch *= (1f - 3.6f * dt).coerceAtLeast(0.3f)
            body.vRoll *= (1f - 3.6f * dt).coerceAtLeast(0.3f)
            body.pitch = (body.pitch + body.vPitch * dt).coerceIn(-0.62f, 0.62f)
            body.roll = (body.roll + body.vRoll * dt).coerceIn(-0.62f, 0.62f)
        }
    }
}
