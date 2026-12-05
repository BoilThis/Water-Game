package com.example.engine.physics

import com.example.engine.model.VesselType
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sin

/**
 * Single longitudinal cross-section of a lofted racing vessel hull, shared 1:1 between
 * 3D mesh generation and multi-station hydrodynamic spray/immersion physics.
 */
data class HullStation(
    val z: Float,
    val deckHalfW: Float,
    val deckY: Float,
    val chineHalfW: Float,
    val chineY: Float,
    val keelY: Float,
    val deadriseRad: Float,
    val cotDeadrise: Float,
    val flareTan: Float,
    val entrySin: Float
)

/**
 * Live hydrodynamic spray-sheet state for a single hull station on port or starboard,
 * anchored directly to the exact hull-to-water contact line.
 */
class SpraySheetStation {
    var rootX: Float = 0f
    var rootY: Float = 0f
    var rootZ: Float = 0f
    var outX: Float = 1f
    var outZ: Float = 0f
    var aftX: Float = 0f
    var aftZ: Float = -1f
    var reach: Float = 0f
    var peakHeight: Float = 0f
    var aftSweep: Float = 0f
    var alpha: Float = 0f
    var jetSpeed: Float = 0f
    var splashLandX: Float = 0f
    var splashLandZ: Float = 0f
}

data class CaptainHelmSpec(
    val eyeLocalX: Float,
    val eyeLocalY: Float,
    val eyeLocalZ: Float,
    val defaultLookPitchDeg: Float,
    val wheelPivotX: Float,
    val wheelPivotY: Float,
    val wheelPivotZ: Float,
    val wheelTiltDeg: Float,
    val wheelMaxTurnDeg: Float,
    val throttlePivotX: Float,
    val throttlePivotY: Float,
    val throttlePivotZ: Float
)

/**
 * Complete naval architecture, hull geometry, and hydrodynamic physics specification for a racing vessel.
 */
data class VesselHullSpec(
    val vesselType: VesselType,
    val stations: List<HullStation>,
    val halfLength: Float,
    val halfWidth: Float,
    val radius: Float,
    val sternZ: Float,
    val bowAnchorZ: Float,
    val bowAnchorY: Float,
    val baseMass: Float,
    val displayTonsAt1x: Float,
    val baseBuoyancyOffset: Float,
    val draftDepth: Float,
    val seabedClearance: Float,
    // Planing vs displacement hydrodynamics
    val canPlane: Boolean,
    val planingHumpSpeed: Float,
    val planingFullSpeed: Float,
    val planingLiftMax: Float,
    val ramAirLiftGain: Float,
    val maxTrimPitchRad: Float,
    val thrustScale: Float,
    val reverseThrustScale: Float,
    val baseDrag: Float,
    val quadDrag: Float,
    val latDrag: Float,
    val yawTorque: Float,
    val yawDamp: Float,
    val turnBankFactor: Float,
    val waveTiltDamping: Float,
    val heaveSpringScale: Float,
    val rotSpringScale: Float,
    val waveJumpGain: Float,
    // Water reaction signatures
    val wakeWidthScale: Float,
    val wakeIntensityScale: Float,
    val sprayFluxScale: Float,
    val sprayReachScale: Float,
    val sprayHeightScale: Float,
    val roosterTailScale: Float,
    val sternBubbleCount: Int,
    val cameraFollowDistance: Float,
    val cameraFollowPivotY: Float,
    val autopilotOrbitRadius: Float,
    val autopilotCruiseSpeed: Float,
    val captainHelm: CaptainHelmSpec,
    val sprayAftScale: Float = 1.0f
) {
    /** 5 active spray-generating hull stations from forward bow shoulder to aft cockpit/hull. */
    val sprayStations: List<HullStation> = stations.subList(1, 6)

    /** Interpolated outer chine half-beam at any longitudinal local Z along the hull. */
    fun chineHalfBeamAt(localZ: Float): Float {
        if (localZ >= stations.first().z) return stations.first().chineHalfW
        if (localZ <= stations.last().z) return stations.last().chineHalfW
        for (i in 0 until stations.size - 1) {
            val a = stations[i]
            val b = stations[i + 1]
            if (localZ <= a.z && localZ >= b.z) {
                val t = ((a.z - localZ) / (a.z - b.z).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                return a.chineHalfW + (b.chineHalfW - a.chineHalfW) * t
            }
        }
        return stations.last().chineHalfW
    }
}

/**
 * Canonical racing fleet hull catalog shared 1:1 between 3D procedural meshes and
 * multi-station hydrodynamic buoyancy, wave-jump boosts, wake-surfing, and spray physics.
 */
object BoatHullProfile {

    const val SPRAY_STATION_COUNT = 5

    private fun buildStations(raw: Array<FloatArray>): List<HullStation> = raw.indices.map { i ->
        val s = raw[i]
        val z = s[0]
        val deckHalfW = s[1]
        val deckY = s[2]
        val chineHalfW = s[3]
        val chineY = s[4]
        val keelY = s[5]

        val rise = (chineY - keelY).coerceAtLeast(0.08f)
        val deadriseRad = atan2(rise, chineHalfW.coerceAtLeast(0.05f))
        val cotDeadrise = (chineHalfW / rise).coerceIn(0.35f, 2.4f)
        val flareTan = ((deckHalfW - chineHalfW).coerceAtLeast(0f) / (deckY - chineY).coerceAtLeast(0.10f))
            .coerceIn(0f, 1.25f)

        val prev = raw[(i - 1).coerceAtLeast(0)]
        val dz = abs(prev[0] - z).coerceAtLeast(0.25f)
        val dBeam = (chineHalfW - prev[3]).coerceAtLeast(0f)
        val entryAngle = atan2(dBeam, dz)
        val entrySin = sin(entryAngle).coerceIn(0.05f, 0.68f)

        HullStation(
            z = z,
            deckHalfW = deckHalfW,
            deckY = deckY,
            chineHalfW = chineHalfW,
            chineY = chineY,
            keelY = keelY,
            deadriseRad = deadriseRad,
            cotDeadrise = cotDeadrise,
            flareTan = flareTan,
            entrySin = entrySin
        )
    }

    // 1. Apex Ski Pro (Jet-Ski) — 2.65m razor-agile PWC with Shallow Skim perk
    private val jetSkiSpec = VesselHullSpec(
        vesselType = VesselType.JET_SKI,
        stations = buildStations(
            arrayOf(
                floatArrayOf( 1.42f, 0.03f, 0.44f, 0.02f, 0.16f, -0.02f),
                floatArrayOf( 1.02f, 0.34f, 0.40f, 0.25f, 0.10f, -0.14f),
                floatArrayOf( 0.52f, 0.54f, 0.36f, 0.44f, 0.06f, -0.18f),
                floatArrayOf( 0.00f, 0.58f, 0.34f, 0.48f, 0.05f, -0.19f),
                floatArrayOf(-0.48f, 0.56f, 0.33f, 0.47f, 0.05f, -0.17f),
                floatArrayOf(-0.92f, 0.52f, 0.32f, 0.44f, 0.06f, -0.15f),
                floatArrayOf(-1.26f, 0.46f, 0.30f, 0.40f, 0.07f, -0.13f)
            )
        ),
        halfLength = 1.32f,
        halfWidth = 0.56f,
        radius = 1.12f,
        sternZ = -1.26f,
        bowAnchorZ = 1.38f,
        bowAnchorY = 0.28f,
        baseMass = 3.2f,
        displayTonsAt1x = 0.42f,
        baseBuoyancyOffset = 0.20f,
        draftDepth = 0.18f,
        seabedClearance = 0.08f, // Shallow Skim perk!
        canPlane = true,
        planingHumpSpeed = 2.8f,
        planingFullSpeed = 8.2f,
        planingLiftMax = 0.22f,
        ramAirLiftGain = 0f,
        maxTrimPitchRad = 0.16f,
        thrustScale = 1.55f,
        reverseThrustScale = 0.72f,
        baseDrag = 0.72f,
        quadDrag = 0.0155f,
        latDrag = 4.40f,
        yawTorque = 6.2f,
        yawDamp = 4.4f,
        turnBankFactor = 0.38f, // Aggressive athletic lean into turns
        waveTiltDamping = 0.85f,
        heaveSpringScale = 1.32f,
        rotSpringScale = 1.35f,
        waveJumpGain = 1.48f, // Playful wave-crest launches
        wakeWidthScale = 0.52f,
        wakeIntensityScale = 0.58f,
        sprayFluxScale = 0.76f,
        sprayReachScale = 0.72f,
        sprayHeightScale = 0.70f,
        roosterTailScale = 2.45f,
        sternBubbleCount = 2,
        cameraFollowDistance = 10.5f,
        cameraFollowPivotY = 0.46f,
        autopilotOrbitRadius = 8.5f,
        autopilotCruiseSpeed = 9.0f,
        captainHelm = CaptainHelmSpec(
            eyeLocalX = 0f, eyeLocalY = 1.04f, eyeLocalZ = -0.14f,
            defaultLookPitchDeg = -7.5f,
            wheelPivotX = 0f, wheelPivotY = 0.58f, wheelPivotZ = 0.34f,
            wheelTiltDeg = 22f, wheelMaxTurnDeg = 42f,
            throttlePivotX = -0.22f, throttlePivotY = 0.66f, throttlePivotZ = 0.34f
        )
    )

    // 2. F1 Tunnel Cat (Inshore Tunnel) — 3.55m twin-sponson catamaran with Rail Carve perk
    private val inshoreTunnelSpec = VesselHullSpec(
        vesselType = VesselType.INSHORE_TUNNEL,
        stations = buildStations(
            arrayOf(
                floatArrayOf( 1.92f, 0.68f, 0.34f, 0.64f, 0.10f, -0.10f),
                floatArrayOf( 1.38f, 0.78f, 0.36f, 0.74f, 0.07f, -0.16f),
                floatArrayOf( 0.72f, 0.84f, 0.37f, 0.80f, 0.05f, -0.18f),
                floatArrayOf( 0.05f, 0.85f, 0.37f, 0.81f, 0.05f, -0.18f),
                floatArrayOf(-0.56f, 0.84f, 0.36f, 0.80f, 0.05f, -0.17f),
                floatArrayOf(-1.14f, 0.82f, 0.35f, 0.78f, 0.06f, -0.15f),
                floatArrayOf(-1.64f, 0.78f, 0.34f, 0.74f, 0.07f, -0.14f)
            )
        ),
        halfLength = 1.72f,
        halfWidth = 0.84f,
        radius = 1.48f,
        sternZ = -1.64f,
        bowAnchorZ = 1.80f,
        bowAnchorY = 0.32f,
        baseMass = 5.2f,
        displayTonsAt1x = 0.68f,
        baseBuoyancyOffset = 0.25f,
        draftDepth = 0.22f,
        seabedClearance = 0.16f,
        canPlane = true,
        planingHumpSpeed = 3.4f,
        planingFullSpeed = 10.2f,
        planingLiftMax = 0.24f,
        ramAirLiftGain = 0.06f,
        maxTrimPitchRad = 0.10f,
        thrustScale = 1.68f,
        reverseThrustScale = 0.58f,
        baseDrag = 0.66f,
        quadDrag = 0.0132f,
        latDrag = 5.45f, // Rail Carve — ultra-high lateral grip!
        yawTorque = 5.6f,
        yawDamp = 4.6f,
        turnBankFactor = 0.08f, // Flat F1 cornering
        waveTiltDamping = 0.90f,
        heaveSpringScale = 1.20f,
        rotSpringScale = 1.24f,
        waveJumpGain = 1.22f,
        wakeWidthScale = 0.72f,
        wakeIntensityScale = 0.66f,
        sprayFluxScale = 0.64f,
        sprayReachScale = 0.70f,
        sprayHeightScale = 0.60f,
        roosterTailScale = 3.20f,
        sternBubbleCount = 3,
        cameraFollowDistance = 13.5f,
        cameraFollowPivotY = 0.48f,
        autopilotOrbitRadius = 11.0f,
        autopilotCruiseSpeed = 11.5f,
        captainHelm = CaptainHelmSpec(
            eyeLocalX = 0f, eyeLocalY = 0.70f, eyeLocalZ = -0.04f,
            defaultLookPitchDeg = -4.5f,
            wheelPivotX = 0f, wheelPivotY = 0.51f, wheelPivotZ = 0.24f,
            wheelTiltDeg = 18f, wheelMaxTurnDeg = 52f,
            throttlePivotX = -0.22f, throttlePivotY = 0.44f, throttlePivotZ = 0.22f
        )
    )

    // 3. Valkyrie Hydro (3-Point Racing Hydroplane) — blazing top speed + Skyline Launch perk
    private val hydroplaneSpec = VesselHullSpec(
        vesselType = VesselType.RACING_HYDROPLANE,
        stations = buildStations(
            arrayOf(
                floatArrayOf( 1.70f, 0.66f, 0.19f, 0.63f, 0.06f, -0.04f),
                floatArrayOf( 1.20f, 0.76f, 0.21f, 0.72f, 0.03f, -0.10f),
                floatArrayOf( 0.62f, 0.79f, 0.22f, 0.75f, 0.02f, -0.12f),
                floatArrayOf( 0.04f, 0.64f, 0.23f, 0.60f, 0.04f, -0.09f),
                floatArrayOf(-0.48f, 0.53f, 0.22f, 0.50f, 0.04f, -0.08f),
                floatArrayOf(-0.96f, 0.49f, 0.21f, 0.46f, 0.05f, -0.07f),
                floatArrayOf(-1.40f, 0.46f, 0.20f, 0.43f, 0.05f, -0.07f)
            )
        ),
        halfLength = 1.52f,
        halfWidth = 0.78f,
        radius = 1.26f,
        sternZ = -1.40f,
        bowAnchorZ = 1.12f,
        bowAnchorY = 0.20f,
        baseMass = 4.4f,
        displayTonsAt1x = 2.8f,
        baseBuoyancyOffset = 0.30f,
        draftDepth = 0.19f,
        seabedClearance = 0.14f,
        canPlane = true,
        planingHumpSpeed = 3.2f,
        planingFullSpeed = 9.5f,
        planingLiftMax = 0.15f,
        ramAirLiftGain = 0.07f,
        maxTrimPitchRad = 0.085f,
        thrustScale = 1.92f,
        reverseThrustScale = 0.48f,
        baseDrag = 0.56f,
        quadDrag = 0.0108f, // Fastest water straight-line top speed!
        latDrag = 4.80f,
        yawTorque = 4.9f,
        yawDamp = 4.3f,
        turnBankFactor = 0.06f,
        waveTiltDamping = 0.92f,
        heaveSpringScale = 1.26f,
        rotSpringScale = 1.28f,
        waveJumpGain = 1.55f, // Skyline Launch perk!
        wakeWidthScale = 0.58f,
        wakeIntensityScale = 0.56f,
        sprayFluxScale = 0.48f,
        sprayReachScale = 0.62f,
        sprayHeightScale = 0.52f,
        roosterTailScale = 4.60f,
        sprayAftScale = 0.30f,
        sternBubbleCount = 3,
        cameraFollowDistance = 14.0f,
        cameraFollowPivotY = 0.38f,
        autopilotOrbitRadius = 12.0f,
        autopilotCruiseSpeed = 13.0f,
        captainHelm = CaptainHelmSpec(
            eyeLocalX = 0f, eyeLocalY = 0.39f, eyeLocalZ = -0.02f,
            defaultLookPitchDeg = -4.5f,
            wheelPivotX = 0f, wheelPivotY = 0.24f, wheelPivotZ = 0.26f,
            wheelTiltDeg = 18f, wheelMaxTurnDeg = 48f,
            throttlePivotX = -0.16f, throttlePivotY = 0.19f, throttlePivotZ = 0.16f
        )
    )

    // 4. Tempest V-42 (Offshore Deep-V Hull) — rough-sea Wave Breaker champion
    private val offshoreVHullSpec = VesselHullSpec(
        vesselType = VesselType.OFFSHORE_VHULL,
        stations = buildStations(
            arrayOf(
                floatArrayOf( 2.32f, 0.025f, 0.74f, 0.018f, 0.28f,  0.04f),
                floatArrayOf( 1.78f, 0.45f,  0.66f, 0.28f,  0.17f, -0.22f),
                floatArrayOf( 1.12f, 0.78f,  0.58f, 0.56f,  0.11f, -0.32f),
                floatArrayOf( 0.35f, 0.94f,  0.50f, 0.72f,  0.07f, -0.36f),
                floatArrayOf(-0.45f, 0.92f,  0.46f, 0.71f,  0.07f, -0.34f),
                floatArrayOf(-1.18f, 0.86f,  0.44f, 0.66f,  0.09f, -0.30f),
                floatArrayOf(-1.82f, 0.78f,  0.42f, 0.60f,  0.11f, -0.25f)
            )
        ),
        halfLength = 1.85f,
        halfWidth = 0.82f,
        radius = 1.78f,
        sternZ = -1.82f,
        bowAnchorZ = 2.26f,
        bowAnchorY = 0.42f,
        baseMass = 7.8f,
        displayTonsAt1x = 4.6f,
        baseBuoyancyOffset = 0.29f,
        draftDepth = 0.44f,
        seabedClearance = 0.32f,
        canPlane = true,
        planingHumpSpeed = 4.4f,
        planingFullSpeed = 12.6f,
        planingLiftMax = 0.36f,
        ramAirLiftGain = 0f,
        maxTrimPitchRad = 0.145f,
        thrustScale = 1.66f,
        reverseThrustScale = 0.85f,
        baseDrag = 0.76f,
        quadDrag = 0.0138f,
        latDrag = 3.85f,
        yawTorque = 4.3f,
        yawDamp = 3.8f,
        turnBankFactor = 0.24f,
        waveTiltDamping = 0.52f, // Wave Breaker — cuts cleanly through heavy storm swells
        heaveSpringScale = 1.05f,
        rotSpringScale = 1.02f,
        waveJumpGain = 1.08f,
        wakeWidthScale = 0.96f,
        wakeIntensityScale = 0.94f,
        sprayFluxScale = 1.15f,
        sprayReachScale = 1.12f,
        sprayHeightScale = 1.08f,
        roosterTailScale = 1.85f,
        sternBubbleCount = 3,
        cameraFollowDistance = 16.5f,
        cameraFollowPivotY = 0.62f,
        autopilotOrbitRadius = 13.0f,
        autopilotCruiseSpeed = 11.5f,
        captainHelm = CaptainHelmSpec(
            eyeLocalX = -0.22f, eyeLocalY = 0.96f, eyeLocalZ = -0.14f,
            defaultLookPitchDeg = -4.5f,
            wheelPivotX = -0.22f, wheelPivotY = 0.69f, wheelPivotZ = 0.22f,
            wheelTiltDeg = 36f, wheelMaxTurnDeg = 135f,
            throttlePivotX = -0.43f, throttlePivotY = 0.67f, throttlePivotZ = 0.25f
        )
    )

    // 5. Corsair Float (Amphibious Twin-Float Seaplane) — stepped pontoons for fast water takeoff & splashdown
    private val seaplaneSpec = VesselHullSpec(
        vesselType = VesselType.SEAPLANE,
        stations = buildStations(
            arrayOf(
                floatArrayOf( 2.40f, 1.02f, 0.22f, 0.98f, 0.06f, -0.12f),
                floatArrayOf( 1.72f, 1.08f, 0.24f, 1.04f, 0.05f, -0.18f),
                floatArrayOf( 0.86f, 1.10f, 0.26f, 1.06f, 0.05f, -0.20f),
                floatArrayOf( 0.00f, 1.10f, 0.26f, 1.06f, 0.05f, -0.20f),
                floatArrayOf(-0.82f, 1.06f, 0.24f, 1.02f, 0.06f, -0.16f),
                floatArrayOf(-1.56f, 1.00f, 0.22f, 0.96f, 0.08f, -0.12f),
                floatArrayOf(-2.24f, 0.94f, 0.20f, 0.90f, 0.10f, -0.08f)
            )
        ),
        halfLength = 2.35f,
        halfWidth = 1.15f,
        radius = 2.25f,
        sternZ = -2.24f,
        bowAnchorZ = 2.30f,
        bowAnchorY = 0.26f,
        baseMass = 6.2f,
        displayTonsAt1x = 1.45f,
        baseBuoyancyOffset = 0.24f,
        draftDepth = 0.22f,
        seabedClearance = 0.16f,
        canPlane = true,
        planingHumpSpeed = 4.2f,
        planingFullSpeed = 11.5f,
        planingLiftMax = 0.28f,
        ramAirLiftGain = 0.12f,
        maxTrimPitchRad = 0.11f,
        thrustScale = 1.85f,
        reverseThrustScale = 0.45f,
        baseDrag = 0.58f,
        quadDrag = 0.0112f,
        latDrag = 4.20f,
        yawTorque = 3.8f,
        yawDamp = 3.9f,
        turnBankFactor = 0.10f,
        waveTiltDamping = 0.80f,
        heaveSpringScale = 1.12f,
        rotSpringScale = 1.10f,
        waveJumpGain = 1.15f,
        wakeWidthScale = 1.15f,
        wakeIntensityScale = 0.82f,
        sprayFluxScale = 0.92f,
        sprayReachScale = 0.88f,
        sprayHeightScale = 0.78f,
        roosterTailScale = 0.85f,
        sternBubbleCount = 2,
        cameraFollowDistance = 17.5f,
        cameraFollowPivotY = 1.05f,
        autopilotOrbitRadius = 22.0f,
        autopilotCruiseSpeed = 14.0f,
        captainHelm = CaptainHelmSpec(
            eyeLocalX = 0f, eyeLocalY = 1.38f, eyeLocalZ = 0.50f,
            defaultLookPitchDeg = -4.0f,
            wheelPivotX = 0f, wheelPivotY = 1.07f, wheelPivotZ = 0.96f,
            wheelTiltDeg = 10f, wheelMaxTurnDeg = 42f,
            throttlePivotX = 0f, throttlePivotY = 1.02f, throttlePivotZ = 0.86f
        )
    )

    fun specFor(vesselType: VesselType): VesselHullSpec = when (vesselType) {
        VesselType.JET_SKI -> jetSkiSpec
        VesselType.INSHORE_TUNNEL -> inshoreTunnelSpec
        VesselType.RACING_HYDROPLANE -> hydroplaneSpec
        VesselType.OFFSHORE_VHULL -> offshoreVHullSpec
        VesselType.SEAPLANE -> seaplaneSpec
    }

    val stations: List<HullStation> = offshoreVHullSpec.stations
    val sprayStations: List<HullStation> = offshoreVHullSpec.sprayStations
    fun chineHalfBeamAt(localZ: Float, vesselType: VesselType = VesselType.OFFSHORE_VHULL): Float =
        specFor(vesselType).chineHalfBeamAt(localZ)

    fun localToWorld(
        lx: Float, ly: Float, lz: Float,
        bodyX: Float, bodyY: Float, bodyZ: Float,
        sinY: Float, cosY: Float,
        sinP: Float, cosP: Float,
        sinR: Float, cosR: Float,
        out: FloatArray
    ) {
        val x1 = lx * cosR - ly * sinR
        val y1 = lx * sinR + ly * cosR
        val z1 = lz
        val y2 = y1 * cosP + z1 * sinP
        val z2 = -y1 * sinP + z1 * cosP
        out[0] = bodyX + x1 * cosY + z2 * sinY
        out[1] = bodyY + y2
        out[2] = bodyZ - x1 * sinY + z2 * cosY
    }

    fun localDirToWorld(
        dx: Float, dy: Float, dz: Float,
        sinY: Float, cosY: Float,
        sinP: Float, cosP: Float,
        sinR: Float, cosR: Float,
        out: FloatArray
    ) {
        val x1 = dx * cosR - dy * sinR
        val y1 = dx * sinR + dy * cosR
        val y2 = y1 * cosP + dz * sinP
        val z2 = -y1 * sinP + dz * cosP
        out[0] = x1 * cosY + z2 * sinY
        out[1] = y2
        out[2] = -x1 * sinY + z2 * cosY
    }
}
