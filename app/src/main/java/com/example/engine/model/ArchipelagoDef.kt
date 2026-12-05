package com.example.engine.model

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Single source of truth for TideForge Racing's 1.6 km x 1.6 km ([-800..+800]m)
 * Six-Island Archipelago: island centers, bounding radii, beach landing ramps,
 * summit targets, navigable Driftwood water gorge, and analytical heightfield math
 * mirrored 1:1 in GLSL `CommonShadowShaders.GLSL_NOISE_COMMON`.
 */
data class IslandDef(
    val index: Int,
    val id: String,
    val name: String,
    val subtitle: String,
    val centerX: Float,
    val centerZ: Float,
    val boundRadius: Float,
    val landRadiusX: Float,
    val landRadiusZ: Float,
    val peakElevation: Float,
    val beachX: Float,
    val beachZ: Float,
    val summitX: Float,
    val summitZ: Float,
    val waterSpawnX: Float,
    val waterSpawnZ: Float,
    val mapColorHex: Long
)

object ArchipelagoDef {
    const val WORLD_HALF_EXTENT = 800f
    const val WORLD_SIZE = 1600f
    const val BASE_OCEAN_FLOOR = -10.2f

    val islands: List<IslandDef> = listOf(
        IslandDef(
            index = 0,
            id = "haven",
            name = "Haven Highlands",
            subtitle = "Golden Cove & Twin Headlands",
            centerX = 0f,
            centerZ = -65f,
            boundRadius = 215f,
            landRadiusX = 135f,
            landRadiusZ = 95f,
            peakElevation = 19.5f,
            beachX = 0f,
            beachZ = -20f,
            summitX = 0f,
            summitZ = -110f,
            waterSpawnX = 0f,
            waterSpawnZ = 42f,
            mapColorHex = 0xFF38C9A5
        ),
        IslandDef(
            index = 1,
            id = "emerald",
            name = "Emerald Atoll",
            subtitle = "Lagoon Runway & Sandbar Ring",
            centerX = -360f,
            centerZ = -260f,
            boundRadius = 205f,
            landRadiusX = 128f,
            landRadiusZ = 115f,
            peakElevation = 14.5f,
            beachX = -305f,
            beachZ = -205f,
            summitX = -410f,
            summitZ = -310f,
            waterSpawnX = -255f,
            waterSpawnZ = -165f,
            mapColorHex = 0xFF2ED47A
        ),
        IslandDef(
            index = 2,
            id = "caldera",
            name = "Caldera Spires",
            subtitle = "Twin Volcanic Peaks & Ridge Jump",
            centerX = 380f,
            centerZ = -250f,
            boundRadius = 220f,
            landRadiusX = 140f,
            landRadiusZ = 120f,
            peakElevation = 40.0f,
            beachX = 312f,
            beachZ = -172f,
            summitX = 384f,
            summitZ = -272f,
            waterSpawnX = 250f,
            waterSpawnZ = -130f,
            mapColorHex = 0xFFFF8A4C
        ),
        IslandDef(
            index = 3,
            id = "sunstone",
            name = "Sunstone Peninsula",
            subtitle = "Sweeping Beach Dunes & Reef Flats",
            centerX = -350f,
            centerZ = 290f,
            boundRadius = 200f,
            landRadiusX = 120f,
            landRadiusZ = 95f,
            peakElevation = 17.0f,
            beachX = -295f,
            beachZ = 242f,
            summitX = -362f,
            summitZ = 296f,
            waterSpawnX = -225f,
            waterSpawnZ = 195f,
            mapColorHex = 0xFFF5B942
        ),
        IslandDef(
            index = 4,
            id = "driftwood",
            name = "Driftwood Canyon",
            subtitle = "Navigable Sea-Gorge & Split Cliffs",
            centerX = 360f,
            centerZ = 280f,
            boundRadius = 210f,
            landRadiusX = 125f,
            landRadiusZ = 105f,
            peakElevation = 25.0f,
            beachX = 285f,
            beachZ = 235f,
            summitX = 315f,
            summitZ = 255f,
            waterSpawnX = 240f,
            waterSpawnZ = 175f,
            mapColorHex = 0xFF42B6E6
        ),
        IslandDef(
            index = 5,
            id = "stormwatch",
            name = "Stormwatch Fortress",
            subtitle = "Northern Sea Cliffs & Summit Beacon",
            centerX = 0f,
            centerZ = -540f,
            boundRadius = 215f,
            landRadiusX = 135f,
            landRadiusZ = 105f,
            peakElevation = 34.0f,
            beachX = -54f,
            beachZ = -458f,
            summitX = 6f,
            summitZ = -562f,
            waterSpawnX = -110f,
            waterSpawnZ = -395f,
            mapColorHex = 0xFF8C9EFF
        )
    )

    fun nearestIsland(x: Float, z: Float): IslandDef {
        var best = islands[0]
        var bestD2 = Float.MAX_VALUE
        for (isl in islands) {
            val dx = x - isl.centerX
            val dz = z - isl.centerZ
            val d2 = dx * dx + dz * dz
            if (d2 < bestD2) {
                bestD2 = d2
                best = isl
            }
        }
        return best
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun gauss2(dx: Float, dz: Float, rx: Float, rz: Float): Float {
        val ux = dx / rx
        val uz = dz / rz
        return exp(-(ux * ux + uz * uz))
    }

    /**
     * Analytical seabed & island terrain heightfield (meters) matching GLSL `getSeabedHeight` 1:1.
     */
    fun evalTerrainHeight(x: Float, z: Float): Float {
        var elev = 0f

        // --- Island 0: Haven Highlands (0, -65) ---
        run {
            val dx = x
            val dz = z + 65f
            val d2 = dx * dx + dz * dz
            if (d2 < 215f * 215f) {
                val env = 1f - smoothstep(148f * 148f, 215f * 215f, d2)
                val shelf = 8.4f * gauss2(dx, dz, 148f, 108f)
                val beach = 4.6f * gauss2(dx, dz - 36f, 92f, 52f)
                val crown = 16.8f * gauss2(dx, dz + 44f, 68f, 44f)
                val westHead = 8.8f * gauss2(dx + 86f, dz - 18f, 44f, 34f)
                val eastHead = 9.2f * gauss2(dx - 88f, dz - 16f, 44f, 34f)
                val bayCarve = 4.2f * gauss2(dx, dz - 78f, 42f, 28f)
                val sandbar = 1.6f * gauss2(dx - 8f, dz - 102f, 36f, 14f)
                elev += (shelf + beach + crown + westHead + eastHead - bayCarve + sandbar) * env
            }
        }

        // --- Island 1: Emerald Atoll (-360, -260) ---
        run {
            val dx = x + 360f
            val dz = z + 260f
            val d2 = dx * dx + dz * dz
            if (d2 < 205f * 205f) {
                val env = 1f - smoothstep(145f * 145f, 205f * 205f, d2)
                val r = sqrt(d2)
                val shelf = 8.6f * gauss2(dx, dz, 138f, 126f)
                // Raised coral atoll rim around r ~ 76m
                val rimDelta = (r - 76f) / 28f
                val rimRing = 12.8f * exp(-(rimDelta * rimDelta))
                // High palm crown on NW arc
                val nwCrown = 5.4f * gauss2(dx + 46f, dz + 48f, 46f, 40f)
                // Carve SE navigable boat/seaplane lagoon channel so players can enter the turquoise atoll!
                val seChannel = 12.2f * gauss2(dx - 64f, dz - 52f, 34f, 32f)
                // Carve central crystal lagoon (-3.2m)
                val lagoon = 3.2f * gauss2(dx, dz, 48f, 44f)
                elev += (shelf + rimRing + nwCrown - seChannel - lagoon) * env
            }
        }

        // --- Island 2: Caldera Spires (380, -250) ---
        run {
            val dx = x - 380f
            val dz = z + 250f
            val d2 = dx * dx + dz * dz
            if (d2 < 220f * 220f) {
                val env = 1f - smoothstep(155f * 155f, 220f * 220f, d2)
                val apron = 8.8f * gauss2(dx, dz, 148f, 128f)
                val basePlateau = 14.5f * gauss2(dx, dz + 8f, 88f, 76f)
                val swRamp = 5.6f * gauss2(dx + 68f, dz - 74f, 52f, 44f)
                // Twin volcanic spires flanking a flyable central saddle!
                val westSpire = 28.0f * gauss2(dx + 38f, dz + 30f, 32f, 28f)
                val eastSpire = 25.5f * gauss2(dx - 44f, dz + 18f, 30f, 26f)
                val saddleCarve = 6.5f * gauss2(dx + 2f, dz + 24f, 22f, 24f)
                elev += (apron + basePlateau + swRamp + westSpire + eastSpire - saddleCarve) * env
            }
        }

        // --- Island 3: Sunstone Peninsula (-350, 290) ---
        run {
            val dx = x + 350f
            val dz = z - 290f
            val d2 = dx * dx + dz * dz
            if (d2 < 200f * 200f) {
                val env = 1f - smoothstep(140f * 140f, 200f * 200f, d2)
                // Rotate -28 deg for sweeping NW-SE peninsula spine
                val u = dx * 0.8829f + dz * 0.4695f
                val v = -dx * 0.4695f + dz * 0.8829f
                val shelf = 8.4f * gauss2(u, v, 134f, 96f)
                val mainDune = 15.2f * gauss2(u, v, 86f, 44f)
                val beachBench = 5.2f * gauss2(u - 32f, v + 42f, 64f, 36f)
                val eastSpur = 9.4f * gauss2(u - 68f, v - 14f, 38f, 28f)
                val sandbar = 1.8f * gauss2(u - 95f, v + 12f, 32f, 18f)
                elev += (shelf + mainDune + beachBench + eastSpur + sandbar) * env
            }
        }

        // --- Island 4: Driftwood Canyon (360, 280) ---
        run {
            val dx = x - 360f
            val dz = z - 280f
            val d2 = dx * dx + dz * dz
            if (d2 < 210f * 210f) {
                val env = 1f - smoothstep(148f * 148f, 210f * 210f, d2)
                // Rotate +35 deg so navigable canyon gorge runs cleanly SW -> NE
                val u = dx * 0.8192f - dz * 0.5736f  // along canyon axis
                val v = dx * 0.5736f + dz * 0.8192f  // across canyon walls
                val shelf = 8.6f * gauss2(u, v, 138f, 118f)
                val nwWall = 23.0f * gauss2(u + 6f, v + 52f, 82f, 36f)
                val seWall = 21.5f * gauss2(u - 6f, v - 54f, 80f, 36f)
                val nwBeach = 4.8f * gauss2(u + 68f, v + 48f, 44f, 32f)
                // Deep navigable water gorge right through v = 0!
                val gorgeCarve = 11.2f * gauss2(u, v, 128f, 19f)
                elev += (shelf + nwWall + seWall + nwBeach - gorgeCarve) * env
            }
        }

        // --- Island 5: Stormwatch Fortress (0, -540) ---
        run {
            val dx = x
            val dz = z + 540f
            val d2 = dx * dx + dz * dz
            if (d2 < 215f * 215f) {
                val env = 1f - smoothstep(150f * 150f, 215f * 215f, d2)
                val shelf = 8.6f * gauss2(dx, dz, 146f, 114f)
                val fortress = 24.0f * gauss2(dx - 6f, dz + 20f, 78f, 56f)
                val summitCap = 12.8f * gauss2(dx - 8f, dz + 26f, 42f, 32f)
                val swBeachRamp = 8.2f * gauss2(dx + 58f, dz - 72f, 52f, 44f)
                val eastCliff = 16.5f * gauss2(dx - 76f, dz + 6f, 34f, 38f)
                elev += (shelf + fortress + summitCap + swBeachRamp + eastCliff) * env
            }
        }

        val duneUndul = 0.24f * sin(x * 0.09f + 0.6f) * cos(z * 0.10f - 0.4f)
        val microSand = 0.06f * sin(x * 0.65f + z * 0.45f) * cos(z * 0.55f)
        return BASE_OCEAN_FLOOR + elev + duneUndul + microSand
    }

    /**
     * Analytical ground normal on land or seabed (central differences).
     */
    fun evalTerrainNormal(x: Float, z: Float, out: FloatArray) {
        val eps = 0.45f
        val hx = evalTerrainHeight(x + eps, z) - evalTerrainHeight(x - eps, z)
        val hz = evalTerrainHeight(x, z + eps) - evalTerrainHeight(x, z - eps)
        var nx = -hx
        var ny = 2f * eps
        var nz = -hz
        val inv = 1f / max(sqrt(nx * nx + ny * ny + nz * nz), 1e-4f)
        out[0] = nx * inv
        out[1] = ny * inv
        out[2] = nz * inv
    }

    /** Returns true if (x, z) is dry/driveable island land (elevation > 0.08m). */
    fun isOnLand(x: Float, z: Float): Boolean = evalTerrainHeight(x, z) > 0.08f

    /** Clamp world position gently inside the 1.6 km racing arena. */
    fun clampToWorld(v: Float): Float = min(WORLD_HALF_EXTENT - 24f, max(-WORLD_HALF_EXTENT + 24f, v))
}
