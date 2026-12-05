package com.example.engine.gl

import com.example.engine.model.ArchipelagoDef
import com.example.engine.model.SimulationMode
import com.example.engine.physics.RockObstacle
import com.example.engine.physics.WaterSurfaceField
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal data class PalmPlacement(val x: Float, val z: Float, val scale: Float, val yawDeg: Float, val phase: Float, val variant: Int = 0)
internal data class GrassPlacement(val x: Float, val z: Float, val groundY: Float, val scaleXZ: Float, val scaleY: Float, val yawDeg: Float, val phase: Float, val tone: Float)
internal data class RockPlacement(val x: Float, val z: Float, val sx: Float, val sy: Float, val sz: Float, val yawDeg: Float, val variant: Int = 0, val tone: Float = 0.5f, val groundY: Float = 0f)

/**
 * Deterministic procedural foliage & coastal boulder scatter across all 6 islands
 * of the 1.6 km TideForge Archipelago while keeping beach landing ramps, ATV trails,
 * and Driftwood Canyon's navigable water gorge clean and obstacle-free.
 */
internal object CovePlacements {

    val covePalms: List<PalmPlacement> by lazy { buildArchipelagoPalms() }
    val coveRocks: List<RockPlacement> by lazy { buildArchipelagoRocks() }

    val coveRockObstacles: List<RockObstacle> by lazy {
        coveRocks.map {
            RockObstacle(it.x, it.z, maxOf(it.sx, it.sz) * 0.74f)
        } + ArchipelagoProps.pierCollisionObstacles()
    }

    private fun nextRand(seedRef: IntArray): Float {
        var s = seedRef[0]
        s = s xor (s shl 13)
        s = s xor (s ushr 17)
        s = s xor (s shl 5)
        seedRef[0] = s
        return ((s ushr 8) and 0xFFFFFF) / 16777216f
    }

    private fun isNearTrailOrBeach(x: Float, z: Float, beachX: Float, beachZ: Float, summitX: Float, summitZ: Float): Boolean {
        if (hypot(x - beachX, z - beachZ) < 18f) return true
        if (hypot(x - summitX, z - summitZ) < 14f) return true
        // Keep the direct beach -> summit line clear of trees & boulders for smooth ATV/foot runs
        val vx = summitX - beachX
        val vz = summitZ - beachZ
        val len2 = vx * vx + vz * vz
        if (len2 > 1f) {
            val t = (((x - beachX) * vx + (z - beachZ) * vz) / len2).coerceIn(0f, 1f)
            val px = beachX + vx * t
            val pz = beachZ + vz * t
            if (hypot(x - px, z - pz) < 11.5f) return true
        }
        return false
    }

    private fun buildArchipelagoPalms(): List<PalmPlacement> {
        val list = ArrayList<PalmPlacement>(220)
        val seed = intArrayOf(0x6C42A913)
        for (isl in ArchipelagoDef.islands) {
            // Caldera Spires & Stormwatch Fortress have sparser hardy coastal palms; Haven/Emerald/Sunstone are lush
            val targetCount = when (isl.index) {
                0 -> 44 // Haven Highlands
                1 -> 38 // Emerald Atoll
                2 -> 24 // Caldera Spires
                3 -> 36 // Sunstone Peninsula
                4 -> 28 // Driftwood Canyon
                else -> 22 // Stormwatch Fortress
            }
            var placed = 0
            var attempts = 0
            while (placed < targetCount && attempts < targetCount * 8) {
                attempts++
                val ang = nextRand(seed) * 6.283185f
                val rad = (0.14f + 0.84f * kotlin.math.sqrt(nextRand(seed))) * maxOf(isl.landRadiusX, isl.landRadiusZ)
                val x = isl.centerX + cos(ang) * rad * (isl.landRadiusX / maxOf(isl.landRadiusX, isl.landRadiusZ))
                val z = isl.centerZ + sin(ang) * rad * (isl.landRadiusZ / maxOf(isl.landRadiusX, isl.landRadiusZ))
                if (isNearTrailOrBeach(x, z, isl.beachX, isl.beachZ, isl.summitX, isl.summitZ)) continue

                val y = ArchipelagoDef.evalTerrainHeight(x, z)
                val maxPalmElev = if (isl.index == 2 || isl.index == 5) 16.5f else 18.0f
                if (y !in 1.15f..maxPalmElev) continue

                // Skip overly steep cliffs so palms stand naturally on benches and dunes
                val slopeX = ArchipelagoDef.evalTerrainHeight(x + 1.5f, z) - ArchipelagoDef.evalTerrainHeight(x - 1.5f, z)
                val slopeZ = ArchipelagoDef.evalTerrainHeight(x, z + 1.5f) - ArchipelagoDef.evalTerrainHeight(x, z - 1.5f)
                if (hypot(slopeX, slopeZ) > 2.2f) continue

                val variant = (nextRand(seed) * 3f).toInt().coerceIn(0, 2)
                list.add(
                    PalmPlacement(
                        x = x,
                        z = z,
                        scale = 0.88f + nextRand(seed) * 0.44f,
                        yawDeg = nextRand(seed) * 360f,
                        phase = nextRand(seed) * 6.283f,
                        variant = variant
                    )
                )
                placed++
            }
        }
        return list
    }

    private fun buildArchipelagoRocks(): List<RockPlacement> {
        val list = ArrayList<RockPlacement>(110)
        val seed = intArrayOf(0x2F8B11D5)
        for (isl in ArchipelagoDef.islands) {
            val targetCount = when (isl.index) {
                0 -> 20
                1 -> 14
                2 -> 20
                3 -> 14
                4 -> 18
                else -> 18
            }
            var placed = 0
            var attempts = 0
            while (placed < targetCount && attempts < targetCount * 10) {
                attempts++
                val ang = nextRand(seed) * 6.283185f
                val rad = (0.48f + 0.56f * nextRand(seed)) * maxOf(isl.landRadiusX, isl.landRadiusZ)
                val x = isl.centerX + cos(ang) * rad
                val z = isl.centerZ + sin(ang) * rad
                if (isNearTrailOrBeach(x, z, isl.beachX, isl.beachZ, isl.summitX, isl.summitZ)) continue

                // Keep Haven Highlands pier & central beach lane clear
                if (isl.index == 0 && z > -26f && kotlin.math.abs(x) < 28f) continue
                // Keep Driftwood Canyon navigable water gorge clear!
                if (isl.index == 4) {
                    val dx = x - isl.centerX
                    val dz = z - isl.centerZ
                    val vAcross = dx * 0.5736f + dz * 0.8192f
                    if (kotlin.math.abs(vAcross) < 26f) continue
                }
                // Keep Emerald Atoll SE entrance channel clear!
                if (isl.index == 1 && x > isl.centerX + 18f && z > isl.centerZ + 12f) continue

                val y = ArchipelagoDef.evalTerrainHeight(x, z)
                if (y !in -1.65f..4.2f) continue

                val base = 1.65f + nextRand(seed) * 1.45f
                list.add(
                    RockPlacement(
                        x = x,
                        z = z,
                        sx = base * (0.9f + nextRand(seed) * 0.35f),
                        sy = base * (0.58f + nextRand(seed) * 0.25f),
                        sz = base * (0.85f + nextRand(seed) * 0.35f),
                        yawDeg = nextRand(seed) * 360f,
                        variant = 0,
                        tone = nextRand(seed),
                        groundY = y
                    )
                )
                placed++
            }
        }
        return list
    }

    fun createCoveGrasses(waterSurface: WaterSurfaceField): List<GrassPlacement> {
        val list = ArrayList<GrassPlacement>(260)
        val seed = intArrayOf(0x5A17C0DE)
        for (p in covePalms) {
            val tufts = 1 + (nextRand(seed) * 2f).toInt()
            for (k in 0 until tufts) {
                val ang = nextRand(seed) * 6.283f
                val rad = 0.85f + nextRand(seed) * 2.6f
                val gx = p.x + cos(ang) * rad
                val gz = p.z + sin(ang) * rad
                val gy = waterSurface.getSeabedHeight(gx, gz, SimulationMode.COASTAL_SHORE)
                if (gy > 0.95f) {
                    list.add(
                        GrassPlacement(
                            x = gx,
                            z = gz,
                            groundY = gy,
                            scaleXZ = 0.85f + nextRand(seed) * 0.65f,
                            scaleY = 0.80f + nextRand(seed) * 0.60f,
                            yawDeg = nextRand(seed) * 360f,
                            phase = nextRand(seed) * 6.28f,
                            tone = nextRand(seed)
                        )
                    )
                }
            }
        }
        return list
    }

    fun createCoveSmallRocks(waterSurface: WaterSurfaceField): List<RockPlacement> {
        val list = ArrayList<RockPlacement>(180)
        val seed = intArrayOf(0x3B9ACA07)
        for (b in coveRocks) {
            for (k in 0 until 2) {
                val ang = nextRand(seed) * 6.283f
                val rad = maxOf(b.sx, b.sz) * (0.95f + nextRand(seed) * 1.4f)
                val rx = b.x + cos(ang) * rad
                val rz = b.z + sin(ang) * rad
                val gy = waterSurface.getSeabedHeight(rx, rz, SimulationMode.COASTAL_SHORE)
                if (gy in -0.55f..4.6f) {
                    val baseS = 0.24f + nextRand(seed) * 0.44f
                    list.add(
                        RockPlacement(
                            x = rx,
                            z = rz,
                            sx = baseS * (0.88f + nextRand(seed) * 0.35f),
                            sy = baseS * (0.52f + nextRand(seed) * 0.32f),
                            sz = baseS * (0.85f + nextRand(seed) * 0.35f),
                            yawDeg = nextRand(seed) * 360f,
                            variant = if (nextRand(seed) > 0.45f) 0 else 1,
                            tone = nextRand(seed),
                            groundY = gy
                        )
                    )
                }
            }
        }
        return list
    }
}
