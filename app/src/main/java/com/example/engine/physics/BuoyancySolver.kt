package com.example.engine.physics

import com.example.engine.model.PropKind
import com.example.engine.model.SimulationMode
import com.example.engine.model.SimulationParams
import com.example.engine.model.VesselType
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Multi-point 6-DOF buoyancy solver with manual boat helm propulsion/steering, anchor rode tether,
 * realistic wind + wave-slope + Stokes drift, object-to-object & rock collisions, coastal sand
 * beaching, path-aligned Kelvin wakes, and physics-gated spray/bubbles.
 */
class BuoyancySolver {

    companion object {
        const val MAX_PROPS = 12
        const val MAX_SHADOW_CASTERS = 8
        const val MAX_SPRAY = 960
    }

    private val sprayEmitter = BuoyancySprayEmitter()
    private val hullSprayEvaluator = HullStationSprayEvaluator()
    private val hydrodynamics = BuoyancyHydrodynamics(sprayEmitter, hullSprayEvaluator)

    val bodies = mutableListOf<BuoyantBody>()
    val sprayParticles: Array<SprayParticle> = sprayEmitter.particles
    val shadowCasters = FloatArray(MAX_SHADOW_CASTERS * 4) // vec4(x, z, radius, active)
    var shadowCasterCount: Int = 0
        private set

    private var nextId = 1

    fun primaryBoat(): BuoyantBody? =
        bodies.firstOrNull { it.kind == PropKind.BOAT && it.racerIndex == 0 }
            ?: bodies.firstOrNull { it.kind == PropKind.BOAT }

    fun resetForMode(
        mode: SimulationMode,
        boatAutopilot: Boolean,
        vesselType: VesselType = VesselType.JET_SKI
    ) {
        bodies.clear()
        sprayEmitter.clear()

        if (mode == SimulationMode.COASTAL_SHORE) {
            val spawned = spawnBody(PropKind.BOAT, x = 0f, z = 28.0f, dropHeight = 0.45f, vesselType = vesselType)
            spawned.racerIndex = 0
            spawned.liveryIndex = 0
            spawned.yaw = 0.25f
        } else if (mode == SimulationMode.OPEN_OCEAN) {
            val spawned = spawnBody(PropKind.BOAT, x = 0f, z = 3.5f, dropHeight = 0.45f, vesselType = vesselType)
            spawned.racerIndex = 0
            spawned.liveryIndex = 0
        }

        if (!boatAutopilot) {
            primaryBoat()?.let {
                it.vx = 0f
                it.vz = 0f
            }
        }
        syncShadowCasters()
    }

    fun spawnRacingBoat(
        racerIndex: Int,
        liveryIndex: Int,
        craftId: com.example.engine.model.CraftId,
        vesselType: VesselType,
        x: Float,
        z: Float,
        yaw: Float,
        speedMul: Float,
        handleMul: Float,
        boostMul: Float,
        surface: WaterSurfaceField,
        params: SimulationParams,
        simTime: Float
    ): BuoyantBody {
        val spec = BoatHullProfile.specFor(vesselType)
        val sample = surface.sampleWater(x, z, simTime, params)
        val eqSub = 9.81f / (26.0f * spec.heaveSpringScale)
        val spawnY = max(sample.height + spec.baseBuoyancyOffset - eqSub, sample.seabedHeight + spec.seabedClearance)
        val body = BuoyantBody(
            id = nextId++,
            kind = PropKind.BOAT,
            x = x,
            y = spawnY,
            z = z,
            yaw = yaw,
            mass = spec.baseMass,
            radius = spec.radius,
            halfLength = spec.halfLength,
            halfWidth = spec.halfWidth,
            buoyancyOffset = spec.baseBuoyancyOffset,
            vesselType = vesselType,
            bowSliceZ = spec.sprayStations.first().z * 0.65f,
            patrolAngle = sprayEmitter.nextRand() * 6.28f,
            racerIndex = racerIndex,
            liveryIndex = liveryIndex,
            craftId = craftId,
            speedMul = speedMul,
            handleMul = handleMul,
            boostMul = boostMul,
            wasSubmerged = true
        )
        bodies.add(body)
        syncShadowCasters()
        return body
    }

    fun removeBody(body: BuoyantBody?) {
        if (body == null) return
        bodies.remove(body)
        syncShadowCasters()
    }

    /**
     * Hot-swaps the active primary boat's vessel class in place, preserving position and heading
     * while gently shifting seaward if a deeper-draft ship would clip shallow cove sand.
     */
    fun setPrimaryBoatVessel(
        vesselType: VesselType,
        params: SimulationParams,
        surface: WaterSurfaceField
    ) {
        val boat = primaryBoat() ?: return
        if (boat.vesselType == vesselType) return
        val spec = BoatHullProfile.specFor(vesselType)
        boat.applyVesselSpec(vesselType)
        boat.isAirborne = false
        boat.airTime = 0f
        boat.vx *= 0.45f
        boat.vz *= 0.45f
        boat.vy = 0f
        boat.vPitch = 0f
        boat.vRoll = 0f
        boat.vYaw = 0f
        if (params.mode == SimulationMode.COASTAL_SHORE) {
            val requiredDepth = spec.draftDepth + 0.65f
            var tries = 0
            while (tries < 24 && -surface.getSeabedHeight(boat.x, boat.z, params.mode) < requiredDepth) {
                boat.z += 1.6f
                tries++
            }
        }
        val waterSample = surface.sampleWater(boat.x, boat.z, 0f, params)
        val eqSub = 9.81f / (26.0f * spec.heaveSpringScale)
        boat.y = max(waterSample.height + spec.baseBuoyancyOffset - eqSub, waterSample.seabedHeight + spec.seabedClearance)
        syncShadowCasters()
    }

    fun spawnBody(
        kind: PropKind,
        x: Float,
        z: Float,
        dropHeight: Float = 4.8f,
        vesselType: VesselType = VesselType.JET_SKI
    ): BuoyantBody {
        if (bodies.size >= MAX_PROPS) {
            val removeIdx = bodies.indexOfFirst { it.kind != PropKind.BOAT }.takeIf { it >= 0 } ?: 0
            bodies.removeAt(removeIdx)
        }
        val body = when (kind) {
            PropKind.BUOY -> BuoyantBody(
                id = nextId++,
                kind = PropKind.BUOY,
                x = x,
                y = dropHeight,
                z = z,
                yaw = sprayEmitter.nextRand() * 6.28f,
                mass = 1.35f,
                radius = 0.68f,
                halfLength = 0.55f,
                halfWidth = 0.55f,
                buoyancyOffset = 0.24f
            )
            PropKind.CRATE -> BuoyantBody(
                id = nextId++,
                kind = PropKind.CRATE,
                x = x,
                y = dropHeight,
                z = z,
                yaw = sprayEmitter.nextRand() * 6.28f,
                mass = 0.85f,
                radius = 0.78f,
                halfLength = 0.65f,
                halfWidth = 0.65f,
                buoyancyOffset = 0.16f
            )
            PropKind.BOAT -> {
                val spec = BoatHullProfile.specFor(vesselType)
                BuoyantBody(
                    id = nextId++,
                    kind = PropKind.BOAT,
                    x = x,
                    y = dropHeight,
                    z = z,
                    yaw = 0.4f,
                    mass = spec.baseMass,
                    radius = spec.radius,
                    halfLength = spec.halfLength,
                    halfWidth = spec.halfWidth,
                    buoyancyOffset = spec.baseBuoyancyOffset,
                    vesselType = vesselType,
                    bowSliceZ = spec.sprayStations.first().z * 0.65f,
                    patrolAngle = sprayEmitter.nextRand() * 6.28f
                )
            }
        }
        bodies.add(body)
        return body
    }

    fun clearAll() {
        bodies.clear()
        sprayEmitter.clear()
        syncShadowCasters()
    }

    fun step(
        dt: Float,
        simTime: Float,
        params: SimulationParams,
        surface: WaterSurfaceField,
        boatControl: BoatControlInput = BoatControlInput(),
        rockObstacles: List<RockObstacle> = emptyList()
    ) {
        val windRad = Math.toRadians(params.windDirectionDeg.toDouble()).toFloat()
        val windDirX = cos(windRad)
        val windDirZ = sin(windRad)
        val primaryBoatId = primaryBoat()?.id ?: -1

        hydrodynamics.stepBodies(
            bodies = bodies,
            dt = dt,
            simTime = simTime,
            params = params,
            surface = surface,
            boatControl = boatControl,
            rockObstacles = rockObstacles,
            primaryBoatId = primaryBoatId
        )

        // Ambient wind-sheared spindrift mist off steep breaking crests only in gale/storm winds
        sprayEmitter.emitStormSpindrift(
            simTime = simTime,
            windDirX = windDirX,
            windDirZ = windDirZ,
            params = params,
            surface = surface
        )

        // Integrate active fine spray droplets, aerodynamic wind-sheared mist, splashdown ripples & 3D bubbles
        sprayEmitter.integrateParticles(
            dt = dt,
            simTime = simTime,
            windDirX = windDirX,
            windDirZ = windDirZ,
            windSpeed = params.windSpeed,
            params = params,
            surface = surface
        )

        syncShadowCasters()
    }

    fun emitSplashBurst(x: Float, y: Float, z: Float, count: Int, strength: Float) {
        sprayEmitter.emitSplashBurst(x, y, z, count, strength)
    }

    fun emitBowSpray(
        x: Float,
        y: Float,
        z: Float,
        fwdX: Float,
        fwdZ: Float,
        boatVx: Float,
        boatVz: Float,
        count: Int,
        strength: Float
    ) {
        sprayEmitter.emitBowSpray(x, y, z, fwdX, fwdZ, boatVx, boatVz, count, strength)
    }

    fun emitDirectionalPlume(
        x: Float,
        y: Float,
        z: Float,
        dirX: Float,
        dirZ: Float,
        count: Int,
        strength: Float
    ) {
        sprayEmitter.emitDirectionalPlume(x, y, z, dirX, dirZ, count, strength)
    }

    fun emitRockSurfPlume(
        x: Float,
        y: Float,
        z: Float,
        dirX: Float,
        dirZ: Float,
        mistCount: Int,
        dropletCount: Int,
        strength: Float
    ) {
        sprayEmitter.emitRockSurfPlume(x, y, z, dirX, dirZ, mistCount, dropletCount, strength)
    }

    fun emitImpactSprayStages(
        x: Float,
        y: Float,
        z: Float,
        outX: Float,
        outZ: Float,
        launchVy: Float,
        launchHoriz: Float,
        spanWidth: Float,
        dropletCount: Int,
        mistCount: Int
    ) {
        sprayEmitter.emitImpactSprayStages(
            x = x, y = y, z = z,
            outX = outX, outZ = outZ,
            launchVy = launchVy, launchHoriz = launchHoriz,
            spanWidth = spanWidth,
            dropletCount = dropletCount, mistCount = mistCount
        )
    }

    fun emitUnderwaterBubbles(x: Float, y: Float, z: Float, count: Int) {
        sprayEmitter.emitUnderwaterBubbles(x, y, z, count)
    }

    private fun syncShadowCasters() {
        shadowCasterCount = hydrodynamics.syncShadowCasters(bodies, shadowCasters)
    }
}
