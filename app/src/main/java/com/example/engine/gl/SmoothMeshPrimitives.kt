package com.example.engine.gl

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Smooth-shaded procedural sculpting primitives (lofted cross-sections, lathed surfaces of
 * revolution, cambered NACA airfoils, tapered limbs/tubes, and analytic ellipsoids) built on top
 * of [VesselMeshBuilder.TriBuilder] so vehicles and characters render with AAA motorsport curves.
 */
internal object SmoothMeshPrimitives {

    /**
     * Smooth-shaded ring loft connecting [rings] (each ring has identical vertex count N >= 3).
     * Automatically orients winding outward from each ring's centroid and welds vertex normals
     * across adjacent faces while emitting crisp flat end-caps when requested.
     */
    fun VesselMeshBuilder.TriBuilder.addSmoothLoft(
        rings: List<Array<FloatArray>>,
        closedLoop: Boolean = true,
        capStart: Boolean = true,
        capEnd: Boolean = true
    ) {
        val m = rings.size
        if (m < 2) return
        val n = rings[0].size
        if (n < 3) return

        // Determine consistent outward winding from ring centroids
        var flipWinding = false
        run {
            val mid = m / 2
            val r0 = rings[mid.coerceAtMost(m - 2)]
            val r1 = rings[(mid + 1).coerceAtMost(m - 1)]
            var cx = 0f; var cy = 0f; var cz = 0f
            for (j in 0 until n) {
                cx += r0[j][0] + r1[j][0]
                cy += r0[j][1] + r1[j][1]
                cz += r0[j][2] + r1[j][2]
            }
            val inv = 1f / (2f * n)
            cx *= inv; cy *= inv; cz *= inv

            var outwardSum = 0f
            val limit = if (closedLoop) n else n - 1
            for (j in 0 until limit) {
                val jn = (j + 1) % n
                val a = r0[j]; val b = r0[jn]; val c = r1[jn]
                val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
                val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
                val nx = uy * vz - uz * vy
                val ny = uz * vx - ux * vz
                val nz = ux * vy - uy * vx
                val rx = (a[0] + b[0] + c[0]) / 3f - cx
                val ry = (a[1] + b[1] + c[1]) / 3f - cy
                val rz = (a[2] + b[2] + c[2]) / 3f - cz
                outwardSum += nx * rx + ny * ry + nz * rz
            }
            if (outwardSum < 0f) flipWinding = true
        }

        // Accumulate area-weighted smooth normals per (ring, vertex)
        val normX = Array(m) { FloatArray(n) }
        val normY = Array(m) { FloatArray(n) }
        val normZ = Array(m) { FloatArray(n) }
        val limit = if (closedLoop) n else n - 1

        fun accumTri(rA: Int, jA: Int, rB: Int, jB: Int, rC: Int, jC: Int) {
            val a = rings[rA][jA]; val b = rings[rB][jB]; val c = rings[rC][jC]
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            normX[rA][jA] += nx; normY[rA][jA] += ny; normZ[rA][jA] += nz
            normX[rB][jB] += nx; normY[rB][jB] += ny; normZ[rB][jB] += nz
            normX[rC][jC] += nx; normY[rC][jC] += ny; normZ[rC][jC] += nz
        }

        for (i in 0 until m - 1) {
            for (j in 0 until limit) {
                val jn = (j + 1) % n
                if (!flipWinding) {
                    accumTri(i, j, i, jn, i + 1, jn)
                    accumTri(i, j, i + 1, jn, i + 1, j)
                } else {
                    accumTri(i, j, i + 1, jn, i, jn)
                    accumTri(i, j, i + 1, j, i + 1, jn)
                }
            }
        }

        // Emit indexed welded vertices
        val idxGrid = Array(m) { i ->
            IntArray(n) { j ->
                val p = rings[i][j]
                emitVertex(p[0], p[1], p[2], normX[i][j], normY[i][j], normZ[i][j])
            }
        }

        for (i in 0 until m - 1) {
            for (j in 0 until limit) {
                val jn = (j + 1) % n
                if (!flipWinding) {
                    emitIndexTri(idxGrid[i][j], idxGrid[i][jn], idxGrid[i + 1][jn])
                    emitIndexTri(idxGrid[i][j], idxGrid[i + 1][jn], idxGrid[i + 1][j])
                } else {
                    emitIndexTri(idxGrid[i][j], idxGrid[i + 1][jn], idxGrid[i][jn])
                    emitIndexTri(idxGrid[i][j], idxGrid[i + 1][j], idxGrid[i + 1][jn])
                }
            }
        }

        if (closedLoop && capStart) {
            addFlatRingCap(rings.first(), rings[1])
        }
        if (closedLoop && capEnd) {
            addFlatRingCap(rings.last(), rings[m - 2])
        }
    }

    private fun VesselMeshBuilder.TriBuilder.addFlatRingCap(
        capRing: Array<FloatArray>,
        innerRing: Array<FloatArray>
    ) {
        val n = capRing.size
        var cx = 0f; var cy = 0f; var cz = 0f
        var ix = 0f; var iy = 0f; var iz = 0f
        for (j in 0 until n) {
            cx += capRing[j][0]; cy += capRing[j][1]; cz += capRing[j][2]
            ix += innerRing[j][0]; iy += innerRing[j][1]; iz += innerRing[j][2]
        }
        val inv = 1f / n
        cx *= inv; cy *= inv; cz *= inv
        ix *= inv; iy *= inv; iz *= inv
        val hx = cx - ix; val hy = cy - iy; val hz = cz - iz
        val center = floatArrayOf(cx, cy, cz)
        for (j in 0 until n) {
            val jn = (j + 1) % n
            addOrientedTri(center, capRing[j], capRing[jn], hx, hy, hz)
        }
    }

    /**
     * Smooth surface of revolution around axis 0 (X), 1 (Y), or 2 (Z).
     * Each entry in [profile] is `floatArrayOf(axialPos, radius)` ordered monotonically.
     */
    fun VesselMeshBuilder.TriBuilder.addSmoothLathe(
        profile: Array<FloatArray>,
        slices: Int = 20,
        cx: Float = 0f,
        cy: Float = 0f,
        cz: Float = 0f,
        axis: Int = 1,
        capStart: Boolean = true,
        capEnd: Boolean = true
    ) {
        if (profile.size < 2) return
        val rings = ArrayList<Array<FloatArray>>(profile.size)
        for (pt in profile) {
            val axial = pt[0]
            val r = pt[1].coerceAtLeast(0.0015f)
            val ring = Array(slices) { j ->
                val a = (2.0 * PI * j / slices).toFloat()
                val c = cos(a) * r
                val s = sin(a) * r
                when (axis) {
                    0 -> floatArrayOf(cx + axial, cy + c, cz + s)
                    2 -> floatArrayOf(cx + c, cy + s, cz + axial)
                    else -> floatArrayOf(cx + c, cy + axial, cz + s)
                }
            }
            rings.add(ring)
        }
        addSmoothLoft(rings, closedLoop = true, capStart = capStart, capEnd = capEnd)
    }

    /**
     * Smooth tapered tube between A and B with smooth welded radial normals and optional end caps.
     */
    fun VesselMeshBuilder.TriBuilder.addSmoothTube(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        radiusA: Float,
        radiusB: Float = radiusA,
        segments: Int = 12,
        capA: Boolean = true,
        capB: Boolean = true
    ) {
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 1e-5f) return
        val ux = dx / len; val uy = dy / len; val uz = dz / len
        val refX = if (abs(uy) > 0.9f) 1f else 0f
        val refY = if (abs(uy) > 0.9f) 0f else 1f
        var sx = -uz * refY
        var sy = uz * refX
        var sz = ux * refY - uy * refX
        val sLen = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-5f)
        sx /= sLen; sy /= sLen; sz /= sLen
        val tx = uy * sz - uz * sy
        val ty = uz * sx - ux * sz
        val tz = ux * sy - uy * sx

        val ringA = Array(segments) { i ->
            val ang = (2.0 * PI * i / segments).toFloat()
            val ca = cos(ang) * radiusA
            val sa = sin(ang) * radiusA
            floatArrayOf(ax + sx * ca + tx * sa, ay + sy * ca + ty * sa, az + sz * ca + tz * sa)
        }
        val ringB = Array(segments) { i ->
            val ang = (2.0 * PI * i / segments).toFloat()
            val ca = cos(ang) * radiusB
            val sa = sin(ang) * radiusB
            floatArrayOf(bx + sx * ca + tx * sa, by + sy * ca + ty * sa, bz + sz * ca + tz * sa)
        }
        addSmoothLoft(listOf(ringA, ringB), closedLoop = true, capStart = capA, capEnd = capB)
    }

    /**
     * Analytic smooth-normal ellipsoid (ideal for sculpted helmets, shoulder joints, headlights,
     * wheel center caps, and aerodynamic pods).
     */
    fun VesselMeshBuilder.TriBuilder.addSmoothEllipsoid(
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        stacks: Int = 10,
        slices: Int = 16
    ) {
        val grid = Array(stacks + 1) { i ->
            val phi = (PI * i / stacks).toFloat()
            val sp = sin(phi)
            val cp = cos(phi)
            IntArray(slices + 1) { j ->
                val theta = (2.0 * PI * j / slices).toFloat()
                val ct = cos(theta)
                val st = sin(theta)
                val px = cx + ct * sp * rx
                val py = cy + cp * ry
                val pz = cz + st * sp * rz
                val nx = (ct * sp) / rx.coerceAtLeast(1e-4f)
                val ny = cp / ry.coerceAtLeast(1e-4f)
                val nz = (st * sp) / rz.coerceAtLeast(1e-4f)
                emitVertex(px, py, pz, nx, ny, nz)
            }
        }
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val v00 = grid[i][j]
                val v10 = grid[i + 1][j]
                val v11 = grid[i + 1][j + 1]
                val v01 = grid[i][j + 1]
                // Right-handed outward winding for (cos(theta)*sin(phi), cos(phi), sin(theta)*sin(phi))
                if (i > 0) emitIndexTri(v00, v01, v10)
                if (i < stacks - 1) emitIndexTri(v10, v01, v11)
            }
        }
    }

    /**
     * Generates a smooth elliptical/superellipse cross-section ring at longitudinal coordinate [z]
     * for lofted vehicle hulls, fuselages, cowlings, and anatomical torsos.
     * [superPower] = 2.0 gives a pure ellipse; 2.8..3.5 gives a sculpted chamfered-square automotive section.
     */
    fun superEllipseRing(
        cx: Float,
        cy: Float,
        z: Float,
        rx: Float,
        ryTop: Float,
        ryBot: Float = ryTop,
        segments: Int = 16,
        superPower: Float = 2.0f
    ): Array<FloatArray> {
        val invExp = 2.0 / superPower.coerceAtLeast(1.2f)
        return Array(segments) { j ->
            val a = (2.0 * PI * j / segments).toFloat()
            val c = cos(a)
            val s = sin(a)
            val sx = kotlin.math.sign(c) * Math.pow(abs(c).toDouble(), invExp).toFloat()
            val sy = kotlin.math.sign(s) * Math.pow(abs(s).toDouble(), invExp).toFloat()
            val ry = if (sy >= 0f) ryTop else ryBot
            floatArrayOf(cx + sx * rx, cy + sy * ry, z)
        }
    }

    /**
     * Smooth NACA-inspired cambered airfoil loft between a root rib and tip rib.
     * Oriented along local Z (leading edge at +z, trailing edge at -z) spanning from root to tip.
     */
    fun VesselMeshBuilder.TriBuilder.addAirfoilWing(
        rootX: Float, rootY: Float, rootZ: Float,
        rootChord: Float, rootThick: Float,
        tipX: Float, tipY: Float, tipZ: Float,
        tipChord: Float, tipThick: Float,
        camber: Float = 0.045f,
        profilePts: Int = 14
    ) {
        fun buildRib(cx: Float, cy: Float, cz: Float, chord: Float, thick: Float): Array<FloatArray> {
            val pts = Array(profilePts) { idx ->
                val a = (2.0 * PI * idx / profilePts).toFloat()
                // t in [0..1] from leading edge (+0.5 chord) to trailing edge (-0.5 chord)
                val t = (1f - cos(a)) * 0.5f
                val zLocal = (0.5f - t) * chord
                // NACA 4-digit thickness envelope
                val yt = 5f * thick * (
                    0.2969f * sqrt(t.coerceAtLeast(0.0001f)) -
                        0.1260f * t -
                        0.3516f * t * t +
                        0.2843f * t * t * t -
                        0.1015f * t * t * t * t
                    )
                val yc = camber * chord * 4f * t * (1f - t)
                val yOff = if (sin(a) >= 0f) yc + yt else yc - yt * 0.72f
                floatArrayOf(cx, cy + yOff, cz + zLocal)
            }
            return pts
        }

        val midX = (rootX + tipX) * 0.5f
        val midY = (rootY + tipY) * 0.5f
        val midZ = (rootZ + tipZ) * 0.5f
        val midChord = (rootChord + tipChord) * 0.5f
        val midThick = (rootThick + tipThick) * 0.5f

        val rings = listOf(
            buildRib(rootX, rootY, rootZ, rootChord, rootThick),
            buildRib(midX, midY, midZ, midChord, midThick),
            buildRib(tipX, tipY, tipZ, tipChord, tipThick)
        )
        addSmoothLoft(rings, closedLoop = true, capStart = true, capEnd = true)
    }

    /**
     * Smooth swept vertical fin (e.g., seaplane tail stabilizer or hydroplane vertical tail wing)
     * with cambered symmetrical airfoil profile spanning from baseY to topY.
     */
    fun VesselMeshBuilder.TriBuilder.addVerticalFin(
        cx: Float,
        baseY: Float, baseZ: Float, baseChord: Float, baseThick: Float,
        topY: Float, topZ: Float, topChord: Float, topThick: Float,
        profilePts: Int = 12
    ) {
        fun buildSection(y: Float, cz: Float, chord: Float, thick: Float): Array<FloatArray> {
            return Array(profilePts) { idx ->
                val a = (2.0 * PI * idx / profilePts).toFloat()
                val t = (1f - cos(a)) * 0.5f
                val zLocal = (0.5f - t) * chord
                val yt = 5f * thick * (
                    0.2969f * sqrt(t.coerceAtLeast(0.0001f)) -
                        0.1260f * t -
                        0.3516f * t * t +
                        0.2843f * t * t * t -
                        0.1015f * t * t * t * t
                    )
                val xOff = if (sin(a) >= 0f) yt else -yt
                floatArrayOf(cx + xOff, y, cz + zLocal)
            }
        }
        val rings = listOf(
            buildSection(baseY, baseZ, baseChord, baseThick),
            buildSection((baseY + topY) * 0.5f, (baseZ + topZ) * 0.5f, (baseChord + topChord) * 0.5f, (baseThick + topThick) * 0.5f),
            buildSection(topY, topZ, topChord, topThick)
        )
        addSmoothLoft(rings, closedLoop = true, capStart = true, capEnd = true)
    }
}
