package com.example.engine.model

enum class SimulationMode {
    OPEN_OCEAN,
    COASTAL_SHORE
}

enum class CameraViewMode(val label: String) {
    ORBIT("Orbit"),
    BOAT_CHASE("Chase"),
    CAPTAIN_FPV("Helm"),
    SKY_FLY("Fly"),
    WATERLINE_SPLIT("Split"),
    UNDERWATER("Dive")
}

enum class QualityTier(
    val gridResolution: Int,
    val fboScale: Float,
    val cloudSteps: Int,
    val shadowMapSize: Int,
    val shadowPcfTaps: Int,
    val shadowUpdateStride: Int,
    val shadowFoliage: Boolean,
    val planarReflections: Boolean,
    val reflUpdateStride: Int,
    val reflScale: Float,
    val reflMaxDim: Int,
    val ssrSteps: Int,
    val bloomEnabled: Boolean,
    val godRaysEnabled: Boolean,
    val underwaterRaySteps: Int,
    val swashStepStride: Int,
    val fftStepStride: Int,
    val detailLevel: Int,
    val label: String
) {
    LOW(
        gridResolution = 96,
        fboScale = 0.80f,
        cloudSteps = 4,
        shadowMapSize = 512,
        shadowPcfTaps = 1,
        shadowUpdateStride = 3,
        shadowFoliage = false,
        planarReflections = false,
        reflUpdateStride = 2,
        reflScale = 0.24f,
        reflMaxDim = 320,
        ssrSteps = 0,
        bloomEnabled = false,
        godRaysEnabled = false,
        underwaterRaySteps = 3,
        swashStepStride = 3,
        fftStepStride = 2,
        detailLevel = 0,
        label = "Performance"
    ),
    MEDIUM(
        gridResolution = 128,
        fboScale = 0.88f,
        cloudSteps = 6,
        shadowMapSize = 1024,
        shadowPcfTaps = 2,
        shadowUpdateStride = 2,
        shadowFoliage = true,
        planarReflections = true,
        reflUpdateStride = 2,
        reflScale = 0.28f,
        reflMaxDim = 384,
        ssrSteps = 0,
        bloomEnabled = true,
        godRaysEnabled = false,
        underwaterRaySteps = 5,
        swashStepStride = 2,
        fftStepStride = 1,
        detailLevel = 1,
        label = "Balanced"
    ),
    HIGH(
        gridResolution = 152,
        fboScale = 0.95f,
        cloudSteps = 9,
        shadowMapSize = 1536,
        shadowPcfTaps = 4,
        shadowUpdateStride = 1,
        shadowFoliage = true,
        planarReflections = true,
        reflUpdateStride = 1,
        reflScale = 0.34f,
        reflMaxDim = 512,
        ssrSteps = 4,
        bloomEnabled = true,
        godRaysEnabled = true,
        underwaterRaySteps = 8,
        swashStepStride = 1,
        fftStepStride = 1,
        detailLevel = 2,
        label = "Ultra"
    )
}

enum class TouchMode {
    ORBIT_CAMERA,
    STIR_WATER
}

enum class PropKind {
    BUOY,
    CRATE,
    BOAT
}

enum class VesselType(
    val shortLabel: String,
    val displayName: String,
    val subtitle: String
) {
    JET_SKI("Jet-Ski", "Apex Ski Pro", "Agile Personal Watercraft"),
    INSHORE_TUNNEL("Tunnel", "F1 Tunnel Cat", "Razor-Carve Catamaran"),
    RACING_HYDROPLANE("Hydro", "Valkyrie Hydro", "3-Point 80 kt Skimmer"),
    OFFSHORE_VHULL("V-Hull", "Tempest V-42", "Offshore Wave Breaker"),
    SEAPLANE("Seaplane", "Corsair Float", "Amphibious Twin-Float")
}

enum class CloudType(
    val shaderId: Int,
    val label: String
) {
    AUTO(0, "Auto"),
    CUMULUS(1, "Cumulus"),
    STORM_ANVIL(2, "Anvil"),
    CIRRUS(3, "Cirrus"),
    STRATUS(4, "Stratus"),
    CLEAR(5, "Clear")
}

enum class SimulationPreset(
    val mode: SimulationMode,
    val titleResKey: String
) {
    TROPICAL_COVE(SimulationMode.COASTAL_SHORE, "tropical_cove"),
    GOLDEN_HOUR(SimulationMode.COASTAL_SHORE, "golden_hour"),
    OPEN_OCEAN(SimulationMode.OPEN_OCEAN, "open_ocean"),
    ATLANTIC_STORM(SimulationMode.COASTAL_SHORE, "atlantic_storm")
}

data class SimulationParams(
    val mode: SimulationMode = SimulationMode.COASTAL_SHORE,
    val activePreset: SimulationPreset = SimulationPreset.TROPICAL_COVE,
    val qualityTier: QualityTier = QualityTier.MEDIUM,
    val autoQualityEnabled: Boolean = true,
    val cameraViewMode: CameraViewMode = CameraViewMode.BOAT_CHASE,
    val paused: Boolean = false,
    // Wave & Wind
    val windSpeed: Float = 8.5f,            // 1..30 m/s
    val windDirectionDeg: Float = 215f,     // 0..360 deg
    val waveHeight: Float = 0.72f,          // 0.1..2.4 m significant-height multiplier
    val choppiness: Float = 0.62f,          // 0.0..1.35
    val peakWavelengthM: Float = 42f,       // dominant wavelength, meters
    val crossWind: Float = 0.16f,           // 0..1 secondary lobe 90 degrees off the wind
    val timeScale: Float = 1.0f,
    // Optics, Sky & Volumetric Atmosphere
    val sunElevationDeg: Float = 38f,       // -18 (midnight)..80 deg (noon)
    val sunAzimuthDeg: Float = 205f,        // 0..360 deg
    val cloudCoverage: Float = 0.44f,       // 0.0..1.0
    val cloudType: CloudType = CloudType.AUTO,
    val cloudAltitude: Float = 0.48f,       // 0.0..1.0
    val atmosphereHaze: Float = 0.42f,      // 0.0..1.0
    val cloudShadowsEnabled: Boolean = true,
    val fresnelStrength: Float = 0.94f,     // 0.2..1.5
    val foamThreshold: Float = 0.48f,       // 0.15..0.95
    val foamCrestStrength: Float = 0.90f,
    val foamWindwardStrength: Float = 0.70f,
    val foamDecayTime: Float = 4.6f,        // seconds
    val surfaceDetail: Float = 0.62f,       // 0.0..1.0
    val subsurfaceIntensity: Float = 1.02f, // 0.0..1.6
    val causticIntensity: Float = 1.25f,    // 0.0..1.8
    val waterClarity: Float = 0.86f,        // 0.15..1.0
    val godRaysIntensity: Float = 1.05f,    // 0.0..1.5
    val colorMode: WaterColorMode = WaterColorMode.ARTIST,
    val jerlov: JerlovType = JerlovType.IB,
    val ssrEnabled: Boolean = true,
    val planarReflectionsEnabled: Boolean = true,
    val bloomAndGodRaysEnabled: Boolean = true,
    val dynamicShadowsEnabled: Boolean = true,
    val causticsAndPebblesEnabled: Boolean = true,
    val rainEnabled: Boolean = false,
    val rainIntensity: Float = 0.65f,
    val sprayEnabled: Boolean = true,
    val boatAutopilot: Boolean = false,
    val boatAnchored: Boolean = false,
    val followBoatCamera: Boolean = false,
    val vesselType: VesselType = VesselType.JET_SKI,
    val boatWeightScale: Float = 1.0f,      // 0.5..3.0x displacement weight multiplier
    val boatEnginePower: Float = 1.50f      // 0.6..4.0x propulsion power multiplier
) {
    companion object {
        fun forPreset(
            preset: SimulationPreset,
            currentQuality: QualityTier = QualityTier.MEDIUM,
            autoQuality: Boolean = true,
            vesselType: VesselType = VesselType.JET_SKI
        ): SimulationParams = when (preset) {
            SimulationPreset.TROPICAL_COVE -> SimulationParams(
                mode = SimulationMode.COASTAL_SHORE,
                activePreset = preset,
                qualityTier = currentQuality,
                autoQualityEnabled = autoQuality,
                vesselType = vesselType,
                cameraViewMode = CameraViewMode.BOAT_CHASE,
                windSpeed = 8.5f,
                windDirectionDeg = 215f,
                waveHeight = 0.68f,
                choppiness = 0.60f,
                peakWavelengthM = 30f,
                crossWind = 0.08f,
                colorMode = WaterColorMode.ARTIST,
                jerlov = JerlovType.IA,
                sunElevationDeg = 38f,
                sunAzimuthDeg = 200f,
                cloudCoverage = 0.42f,
                cloudType = CloudType.CUMULUS,
                cloudAltitude = 0.52f,
                atmosphereHaze = 0.34f,
                cloudShadowsEnabled = true,
                fresnelStrength = 0.96f,
                foamThreshold = 0.50f,
                surfaceDetail = 0.56f,
                subsurfaceIntensity = 1.08f,
                causticIntensity = 1.35f,
                waterClarity = 0.88f,
                godRaysIntensity = 1.12f,
                rainEnabled = false,
                sprayEnabled = true,
                boatAutopilot = false
            )

            SimulationPreset.GOLDEN_HOUR -> SimulationParams(
                mode = SimulationMode.COASTAL_SHORE,
                activePreset = preset,
                qualityTier = currentQuality,
                autoQualityEnabled = autoQuality,
                vesselType = vesselType,
                cameraViewMode = CameraViewMode.BOAT_CHASE,
                windSpeed = 10.5f,
                windDirectionDeg = 212f,
                waveHeight = 0.92f,
                choppiness = 0.72f,
                peakWavelengthM = 38f,
                crossWind = 0.14f,
                colorMode = WaterColorMode.ARTIST,
                jerlov = JerlovType.IB,
                sunElevationDeg = 9.5f,
                sunAzimuthDeg = 192f,
                cloudCoverage = 0.46f,
                cloudType = CloudType.AUTO,
                cloudAltitude = 0.45f,
                atmosphereHaze = 0.64f,
                cloudShadowsEnabled = true,
                fresnelStrength = 1.08f,
                foamThreshold = 0.48f,
                surfaceDetail = 0.54f,
                subsurfaceIntensity = 1.24f,
                causticIntensity = 1.15f,
                waterClarity = 0.84f,
                godRaysIntensity = 1.22f,
                rainEnabled = false,
                sprayEnabled = true,
                boatAutopilot = false
            )

            SimulationPreset.OPEN_OCEAN -> SimulationParams(
                mode = SimulationMode.COASTAL_SHORE,
                activePreset = preset,
                qualityTier = currentQuality,
                autoQualityEnabled = autoQuality,
                vesselType = vesselType,
                cameraViewMode = CameraViewMode.BOAT_CHASE,
                windSpeed = 13.5f,
                windDirectionDeg = 135f,
                waveHeight = 1.25f,
                choppiness = 0.84f,
                peakWavelengthM = 62f,
                crossWind = 0.24f,
                colorMode = WaterColorMode.JERLOV,
                jerlov = JerlovType.II,
                sunElevationDeg = 26f,
                sunAzimuthDeg = 200f,
                cloudCoverage = 0.56f,
                cloudType = CloudType.AUTO,
                cloudAltitude = 0.50f,
                atmosphereHaze = 0.44f,
                cloudShadowsEnabled = true,
                fresnelStrength = 1.05f,
                foamThreshold = 0.46f,
                surfaceDetail = 0.62f,
                subsurfaceIntensity = 1.05f,
                causticIntensity = 0.55f,
                waterClarity = 0.68f,
                godRaysIntensity = 0.92f,
                rainEnabled = false,
                sprayEnabled = true,
                boatAutopilot = false
            )

            SimulationPreset.ATLANTIC_STORM -> SimulationParams(
                mode = SimulationMode.COASTAL_SHORE,
                activePreset = preset,
                qualityTier = currentQuality,
                autoQualityEnabled = autoQuality,
                vesselType = vesselType,
                cameraViewMode = CameraViewMode.BOAT_CHASE,
                windSpeed = 23.0f,
                windDirectionDeg = 160f,
                waveHeight = 1.85f,
                choppiness = 0.96f,
                peakWavelengthM = 110f,
                crossWind = 0.44f,
                colorMode = WaterColorMode.JERLOV,
                jerlov = JerlovType.III,
                sunElevationDeg = 15f,
                sunAzimuthDeg = 195f,
                cloudCoverage = 0.84f,
                cloudType = CloudType.STORM_ANVIL,
                cloudAltitude = 0.34f,
                atmosphereHaze = 0.70f,
                cloudShadowsEnabled = true,
                fresnelStrength = 1.12f,
                foamThreshold = 0.42f,
                surfaceDetail = 0.64f,
                subsurfaceIntensity = 0.94f,
                causticIntensity = 0.25f,
                waterClarity = 0.48f,
                godRaysIntensity = 0.55f,
                rainEnabled = true,
                rainIntensity = 0.78f,
                sprayEnabled = true,
                boatAutopilot = false
            )
        }
    }
}

/**
 * Reusable query response for buoyancy, hydrodynamics, and AI racing navigation.
 */
data class WaterSample(
    val height: Float,
    val normalX: Float,
    val normalY: Float,
    val normalZ: Float,
    val seabedHeight: Float,
    val waterDepth: Float,
    val foamFactor: Float
)

data class RippleEvent(
    var x: Float = 0f,
    var z: Float = 0f,
    var startTime: Float = -100f,
    var amplitude: Float = 0f,
    var speed: Float = 4.2f
)

data class EngineTelemetry(
    val fps: Int = 60,
    val frameTimeMs: Float = 16.6f,
    val cpuSimMs: Float = 0f,
    val activeMode: SimulationMode = SimulationMode.COASTAL_SHORE,
    val qualityTier: QualityTier = QualityTier.MEDIUM,
    val autoQualityEnabled: Boolean = true,
    val cameraViewMode: CameraViewMode = CameraViewMode.BOAT_CHASE,
    val isUnderwater: Boolean = false,
    val propCount: Int = 0,
    val simTick: Long = 0L,
    val hasBoat: Boolean = false,
    val activeVessel: VesselType = VesselType.JET_SKI,
    val boatSpeedKnots: Float = 0f,
    val boatAnchored: Boolean = false,
    val boatGrounded: Boolean = false,
    val boatPlaning: Boolean = false,
    val boatAirborne: Boolean = false,
    val cameraAltitudeMeters: Float = 0f,
    val shaderError: String? = null,
    val race: RaceTelemetry = RaceTelemetry()
)
