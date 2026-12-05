package com.example.engine.model

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Analytical island dirt-trail spline & wear-and-tear builder.
 *
 * Converts land/mixed island race checkpoints (or scenic default trails in Free Cruise)
 * into a compact array of up to [MAX_TRAIL_SEGMENTS] polyline segments that are:
 *  1. Uploaded directly to the island terrain fragment shader (`uTrailSegs[24]`) so
 *     every pixel evaluates razor-sharp twin muddy tire ruts, mossy center strip, wet clay
 *     normal grooves, and reflective rainwater puddles conforming exactly to island hills.
 *  2. Queried on the CPU by `LandRacerController` for subtle rut micro-bumps and muddy
 *     tire-spray bursts.
 *  3. Converted into weathered timber trail-edge corner stakes for 3D visual framing.
 */
object IslandTrailPath {

    const val MAX_TRAIL_SEGMENTS = 24
    const val TRAIL_HALF_WIDTH = 3.55f

    data class TrailStake(
        val x: Float,
        val y: Float,
        val z: Float,
        val yawDeg: Float,
        val isAccentCorner: Boolean
    )

    data class TrailSample(
        val onTrail: Boolean,
        val inRut: Boolean,
        val inPuddle: Boolean,
        val lateralDist: Float,
        val rutBumpY: Float
    )

    class ActiveTrailData {
        /** Packed vec4 array (x0, z0, x1, z1) * MAX_TRAIL_SEGMENTS for GL uniform upload. */
        val segmentsUniform = FloatArray(MAX_TRAIL_SEGMENTS * 4)
        /** Padded AABB (minX, minZ, maxX, maxZ) for fast fragment-shader early-out. */
        val boundsUniform = floatArrayOf(1e6f, 1e6f, -1e6f, -1e6f)
        @Volatile
        var segmentCount: Int = 0
        @Volatile
        var stakes: List<TrailStake> = emptyList()
        @Volatile
        var eventKey: String = ""

        fun sampleWear(x: Float, z: Float): TrailSample {
            val count = segmentCount
            if (count <= 0) {
                return TrailSample(false, false, false, 999f, 0f)
            }
            var bestDistSq = 1e9f
            var bestAlong = 0f
            for (i in 0 until count) {
                val base = i * 4
                val ax = segmentsUniform[base]
                val az = segmentsUniform[base + 1]
                val bx = segmentsUniform[base + 2]
                val bz = segmentsUniform[base + 3]
                val abx = bx - ax
                val abz = bz - az
                val lenSq = abx * abx + abz * abz
                if (lenSq < 1e-4f) continue
                val t = (((x - ax) * abx + (z - az) * abz) / lenSq).coerceIn(0f, 1f)
                val px = ax + abx * t
                val pz = az + abz * t
                val dx = x - px
                val dz = z - pz
                val dSq = dx * dx + dz * dz
                if (dSq < bestDistSq) {
                    bestDistSq = dSq
                    bestAlong = i.toFloat() + t
                }
            }
            val dist = sqrt(bestDistSq)
            if (dist > TRAIL_HALF_WIDTH) {
                return TrailSample(false, false, false, dist, 0f)
            }
            // Twin muddy tire ruts centered around +/- 0.98m from trail centerline
            val rutDelta = kotlin.math.abs(dist - 0.98f)
            val inRut = rutDelta < 0.42f
            // Deterministic puddle pockets matching shader noise frequency inside ruts
            val puddleWave = sin(x * 0.24f + z * 0.19f) * cos(x * 0.13f - z * 0.27f)
            val inPuddle = inRut && puddleWave > 0.28f
            val rutDepth = if (inRut) -0.055f * (1f - rutDelta / 0.42f) else 0f
            val chatter = sin(bestAlong * 21.0f) * 0.025f * (1f - (dist / TRAIL_HALF_WIDTH))
            return TrailSample(
                onTrail = true,
                inRut = inRut,
                inPuddle = inPuddle,
                lateralDist = dist,
                rutBumpY = rutDepth + chatter
            )
        }
    }

    /**
     * Rebuilds [out] from the currently active race event (or scenic Haven Highlands +
     * Sunstone dirt trails when in Free Cruise / Title mode).
     */
    fun rebuildForEvent(event: RaceEventDef?, out: ActiveTrailData) {
        val key = event?.id ?: "__scenic_free_cruise__"
        if (out.eventKey == key && out.segmentCount > 0) return

        val controlPoints = mutableListOf<Pair<Float, Float>>()
        var closedLoop = false

        if (event != null) {
            val landGates = event.gates.filter { g ->
                g.kind == GateKind.LAND_CHECKPOINT ||
                    g.kind == GateKind.SUMMIT_FLAG ||
                    g.kind == GateKind.HOTSWAP_TO_FOOT ||
                    g.kind == GateKind.HOTSWAP_TO_ATV
            }
            // Only extract land polyline if at least 2 gates lie on dry island terrain
            val groundedLand = landGates.filter { g ->
                ArchipelagoDef.evalTerrainHeight(g.x, g.z) > -0.15f && g.targetAltitude < 4.0f
            }
            if (groundedLand.size >= 2) {
                for (g in groundedLand) {
                    controlPoints.add(g.x to g.z)
                }
                closedLoop = (event.discipline == RaceDiscipline.LAND && event.laps > 1)
            }
        }

        // Fallback scenic muddy jungle rally track on Haven Highlands & Sunstone Peninsula in Free Cruise
        if (controlPoints.size < 2) {
            controlPoints.addAll(
                listOf(
                    4f to -22f,
                    -22f to -48f,
                    -24f to -82f,
                    0f to -108f,
                    24f to -76f,
                    18f to -34f
                )
            )
            closedLoop = true
        }

        // Subdivide control points with Catmull-Rom smoothing up to MAX_TRAIL_SEGMENTS
        val segs = mutableListOf<FloatArray>()
        val n = controlPoints.size
        val numSpans = if (closedLoop) n else (n - 1)
        val stepsPerSpan = (MAX_TRAIL_SEGMENTS / max(1, numSpans)).coerceIn(1, 4)

        for (i in 0 until numSpans) {
            val p0 = controlPoints[if (closedLoop) (i - 1 + n) % n else max(0, i - 1)]
            val p1 = controlPoints[i]
            val p2 = controlPoints[(i + 1) % n]
            val p3 = controlPoints[if (closedLoop) (i + 2) % n else min(n - 1, i + 2)]

            // Skip spans that jump across deep open water between two different islands
            val midX = 0.5f * (p1.first + p2.first)
            val midZ = 0.5f * (p1.second + p2.second)
            if (hypot(p2.first - p1.first, p2.second - p1.second) > 165f ||
                ArchipelagoDef.evalTerrainHeight(midX, midZ) < -1.1f
            ) {
                continue
            }

            var prevX = p1.first
            var prevZ = p1.second
            for (s in 1..stepsPerSpan) {
                if (segs.size >= MAX_TRAIL_SEGMENTS) break
                val t = s.toFloat() / stepsPerSpan.toFloat()
                val sx = catmullRom(p0.first, p1.first, p2.first, p3.first, t)
                val sz = catmullRom(p0.second, p1.second, p2.second, p3.second, t)
                if (ArchipelagoDef.evalTerrainHeight(0.5f * (prevX + sx), 0.5f * (prevZ + sz)) > -0.35f) {
                    segs.add(floatArrayOf(prevX, prevZ, sx, sz))
                }
                prevX = sx
                prevZ = sz
            }
        }

        val finalCount = min(segs.size, MAX_TRAIL_SEGMENTS)
        var minX = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        for (i in 0 until finalCount) {
            val s = segs[i]
            val base = i * 4
            out.segmentsUniform[base] = s[0]
            out.segmentsUniform[base + 1] = s[1]
            out.segmentsUniform[base + 2] = s[2]
            out.segmentsUniform[base + 3] = s[3]
            if (s[0] < minX) minX = s[0]
            if (s[2] < minX) minX = s[2]
            if (s[0] > maxX) maxX = s[0]
            if (s[2] > maxX) maxX = s[2]
            if (s[1] < minZ) minZ = s[1]
            if (s[3] < minZ) minZ = s[3]
            if (s[1] > maxZ) maxZ = s[1]
            if (s[3] > maxZ) maxZ = s[3]
        }
        val pad = TRAIL_HALF_WIDTH + 2.5f
        if (finalCount > 0) {
            out.boundsUniform[0] = minX - pad
            out.boundsUniform[1] = minZ - pad
            out.boundsUniform[2] = maxX + pad
            out.boundsUniform[3] = maxZ + pad
        } else {
            out.boundsUniform[0] = 1e6f
            out.boundsUniform[1] = 1e6f
            out.boundsUniform[2] = -1e6f
            out.boundsUniform[3] = -1e6f
        }
        out.segmentCount = finalCount

        // Place weathered jungle trail stakes along outer trail shoulders
        val stakeList = mutableListOf<TrailStake>()
        for (i in 0 until finalCount) {
            val s = segs[i]
            val dx = s[2] - s[0]
            val dz = s[3] - s[1]
            val len = hypot(dx, dz)
            if (len < 3.0f) continue
            val inv = 1f / len
            val nx = -dz * inv
            val nz = dx * inv
            val yawDeg = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()

            // Alternate sides or double-stake sharp corners
            val mx = 0.5f * (s[0] + s[2])
            val mz = 0.5f * (s[1] + s[3])
            val sideSign = if (i % 2 == 0) 1f else -1f
            val sx = mx + nx * (TRAIL_HALF_WIDTH + 0.55f) * sideSign
            val sz = mz + nz * (TRAIL_HALF_WIDTH + 0.55f) * sideSign
            val sy = ArchipelagoDef.evalTerrainHeight(sx, sz)
            if (sy > 0.45f) {
                stakeList.add(
                    TrailStake(
                        x = sx,
                        y = sy,
                        z = sz,
                        yawDeg = yawDeg,
                        isAccentCorner = (i % 3 == 0)
                    )
                )
            }
        }
        out.stakes = stakeList
        out.eventKey = key
    }

    private fun catmullRom(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return 0.5f * (
            (2f * p1) +
                (-p0 + p2) * t +
                (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
                (-p0 + 3f * p1 - 3f * p2 + p3) * t3
            )
    }
}
