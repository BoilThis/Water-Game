package com.example.engine.physics

import com.example.engine.model.SimulationParams
import com.example.engine.model.VesselType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sin

/**
 * Balanced-sim physics-driven rollover, blow-over, and capsize torque solver plus
 * interactive rock-to-right recovery dynamics shared across Boats, Jet-Ski, 4x4 ATV, and Seaplane.
 *
 * Design balance:
 *  - Clean, controlled driving stays rock-solid and fast.
 *  - Reckless full-lock cornering at high/boost speed, steep cross-waves, heavy storm crosswind
 *    gusts, aerodynamic bow-lift into headwinds, or uneven high-speed bump landings inject real
 *    rotational torque (`vRoll`, `vPitch`) that visibly tips the vehicle and flips it past ~100 deg.
 *  - Once capsized, alternating left/right thumbstick inputs pump resonant roll torque to rock
 *    the vehicle physically back upright (paired with an instant Recover button fallback).
 */
internal object VehicleCapsizePhysics {

    const val CAPSIZE_ROLL_RAD = 1.72f     // ~98.5 deg
    const val CAPSIZE_PITCH_RAD = 1.65f    // ~94.5 deg
    private const val TWO_PI = (2.0 * PI).toFloat()

    data class RockStepResult(
        val rightedNow: Boolean,
        val rollImpulse: Float,
        val progress: Float,
        val lastDir: Int
    )

    /**
     * Evaluates water-craft destabilizing torques (centrifugal chine-trip, crosswind gusts,
     * aerodynamic bow-lift / air friction, and steep wave flank torque) and returns
     * `(extraRollTorque, extraPitchTorque, dominantCause)`.
     */
    fun computeBoatDestabilizingTorques(
        body: BuoyantBody,
        spec: VesselHullSpec,
        fwdSpeed: Float,
        sinY: Float,
        cosY: Float,
        windDirX: Float,
        windDirZ: Float,
        waveRollSlope: Float,
        wavePitchSlope: Float,
        simTime: Float,
        params: SimulationParams
    ): Triple<Float, Float, String?> {
        // AI racers & ambient autopilot props keep a gentler instability scale so traffic stays fluid
        val isPlayerBoat = body.racerIndex == 0
        val playerScale = if (isPlayerBoat) 1.0f else 0.35f

        // Vessel-specific susceptibility (light/fast hydroplanes & ski-craft are livelier than deep-V offshore)
        val rollSuscept = when (body.vesselType) {
            VesselType.JET_SKI -> 1.18f
            VesselType.INSHORE_TUNNEL -> 1.05f
            VesselType.RACING_HYDROPLANE -> 1.12f
            VesselType.SEAPLANE -> 1.08f
            VesselType.OFFSHORE_VHULL -> 0.82f
        }
        val pitchSuscept = when (body.vesselType) {
            VesselType.RACING_HYDROPLANE -> 1.30f
            VesselType.INSHORE_TUNNEL -> 1.18f
            VesselType.JET_SKI -> 1.02f
            VesselType.SEAPLANE -> 0.92f
            VesselType.OFFSHORE_VHULL -> 0.78f
        }

        val steer = body.inputSteer.coerceIn(-1f, 1f)
        val speedAbs = abs(fwdSpeed)

        // 1. Overturning / Centrifugal Chine-Trip Torque at excessive speed + hard steer
        val excessTurnSpeed = ((speedAbs - 13.5f) / 11.5f).coerceIn(0f, 1.8f)
        val hardCut = ((abs(steer) - 0.52f) / 0.48f).coerceIn(0f, 1f)
        val boostMul = if (body.boostActive) 1.42f else 1.0f
        // Wave flank pushing the same way as centrifugal roll amplifies chine-tripping sharply
        val waveSynergy = 1f + (abs(waveRollSlope) * 2.4f).coerceAtMost(1.3f)
        val turnOverturnTorque = steer * hardCut * excessTurnSpeed * excessTurnSpeed * boostMul * waveSynergy * 15.5f * rollSuscept

        // 2. Crosswind Gust Heeling Torque (lateral wind pressure on topsides & canopy)
        val crossWind = (windDirX * cosY - windDirZ * sinY) * params.windSpeed
        val gustPulse = 0.75f + 0.55f * sin(simTime * 1.45f + body.x * 0.025f) * cos(simTime * 0.62f - body.z * 0.02f)
        val windExcess = ((abs(crossWind) - 9.5f) / 14.0f).coerceIn(0f, 1.8f)
        val windRollTorque = sign(crossWind) * windExcess * windExcess * gustPulse * (1f + body.planingFactor * 0.65f) * 9.2f * rollSuscept

        // 3. Steep Breaking Wave Beam-Sea Roll Torque
        val beamWaveExcess = ((abs(waveRollSlope) - 0.24f) / 0.30f).coerceIn(0f, 1.8f)
        val waveRollTorque = sign(waveRollSlope) * beamWaveExcess * beamWaveExcess * (1f + params.waveHeight * 0.35f) * 10.5f * rollSuscept

        // 4. Aerodynamic Bow-Lift / Air-Friction Blow-Over Torque (high speed + headwind + nose-up crest)
        val headWind = -(windDirX * sinY + windDirZ * cosY) * params.windSpeed
        val airSpeed = max(0f, fwdSpeed + max(0f, headWind) * 0.65f)
        val blowOverSpeed = ((airSpeed - 17.5f) / 11.0f).coerceIn(0f, 2.0f)
        val noseUpAngle = max(0f, body.pitch + max(0f, wavePitchSlope) * 0.65f - 0.16f)
        val aeroPitchTorque = blowOverSpeed * blowOverSpeed * (noseUpAngle * 3.8f) * boostMul * 12.8f * pitchSuscept

        val totalRoll = (turnOverturnTorque + windRollTorque + waveRollTorque) * playerScale
        val totalPitch = aeroPitchTorque * playerScale

        // Pick human-readable physics cause for the strongest contributor
        val cause = when {
            abs(aeroPitchTorque) >= abs(turnOverturnTorque) &&
                abs(aeroPitchTorque) >= abs(windRollTorque) &&
                abs(aeroPitchTorque) >= abs(waveRollTorque) &&
                abs(aeroPitchTorque) > 2.2f -> "AERO BLOW-OVER"
            abs(turnOverturnTorque) >= abs(windRollTorque) &&
                abs(turnOverturnTorque) >= abs(waveRollTorque) &&
                abs(turnOverturnTorque) > 2.2f -> "HIGH-SPEED OVERTURN"
            abs(windRollTorque) >= abs(waveRollTorque) &&
                abs(windRollTorque) > 2.0f -> "CROSSWIND CAPSIZE"
            abs(waveRollTorque) > 2.0f -> "WAVE PITCH-POLE"
            else -> null
        }
        return Triple(totalRoll, totalPitch, cause)
    }

    /**
     * Interactive rock-to-right recovery pump:
     * Alternating left/right steering inputs inject resonant roll impulse and fill `rockProgress`
     * until the vehicle splashes/thuds cleanly back upright.
     */
    fun stepInteractiveRockRecovery(
        steerInput: Float,
        isPlayer: Boolean,
        dt: Float,
        currentProgress: Float,
        lastDir: Int,
        capsizeTimer: Float
    ): RockStepResult {
        var progress = currentProgress
        var dir = lastDir
        var impulse = 0f

        if (!isPlayer) {
            // AI rivals automatically rock themselves upright smoothly after ~2.4 seconds
            val aiWave = sin(capsizeTimer * 6.5f)
            progress += dt * 0.44f
            impulse = aiWave * 4.2f
            return RockStepResult(
                rightedNow = progress >= 1.0f,
                rollImpulse = impulse,
                progress = progress.coerceIn(0f, 1f),
                lastDir = if (aiWave >= 0f) 1 else -1
            )
        }

        val inputDir = when {
            steerInput > 0.34f -> 1
            steerInput < -0.34f -> -1
            else -> 0
        }

        if (inputDir != 0) {
            // Alternating left <-> right pumps resonant energy rapidly (~4 rocks to flip upright!)
            if (dir != 0 && inputDir != dir) {
                progress += 0.27f
                impulse = inputDir * (8.5f + progress * 5.0f)
                dir = inputDir
            } else {
                if (dir == 0) {
                    dir = inputDir
                    progress += 0.14f
                    impulse = inputDir * 6.8f
                } else {
                    // Holding one direction still applies continuous rocking pressure & gentle progress
                    progress += dt * 0.18f
                    impulse = steerInput * 3.8f
                }
            }
        } else {
            // Gentle decay only if completely idle for a while, never wipes out recent rocking
            progress = (progress - dt * 0.04f).coerceAtLeast(0f)
        }

        return RockStepResult(
            rightedNow = progress >= 1.0f,
            rollImpulse = impulse,
            progress = progress.coerceIn(0f, 1f),
            lastDir = dir
        )
    }

    /** Wrap an angle smoothly into [-PI, +PI]. */
    fun wrapAngle(rad: Float): Float {
        var a = rad
        while (a > PI) a -= TWO_PI
        while (a < -PI) a += TWO_PI
        return a
    }
}
