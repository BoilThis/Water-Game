package com.example.engine.gl

import com.example.engine.gl.SmoothMeshPrimitives.addAirfoilWing
import com.example.engine.gl.SmoothMeshPrimitives.addSmoothEllipsoid
import com.example.engine.gl.SmoothMeshPrimitives.addSmoothLoft
import com.example.engine.gl.SmoothMeshPrimitives.addSmoothTube
import com.example.engine.gl.SmoothMeshPrimitives.superEllipseRing
import com.example.engine.gl.VesselMeshBuilder.TriBuilder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sculpted 12-part articulated AAA extreme-sports athlete meshes (Riders Republic / The Crew
 * stylized motorsport realism):
 *  - Smooth anatomical wetsuit torso + neck + pelvis
 *  - Sculpted impact life-vest (PFD) with straps & low-profile aero chute pack
 *  - Aerodynamic motorsport helmet shell + chin bar + rear spoiler
 *  - Wraparound polarized iridescent helmet visor
 *  - Articulated upper arm, forearm+glove, thigh, and shin+armored boot
 *  - Cambered multi-cell ram-air Wing-Chute canopy + risers
 */
internal object HeroCharacterMeshes {

    fun createHeroTorso(): GlMesh = TriBuilder().also(::appendHeroTorso).upload()

    internal fun appendHeroTorso(b: TriBuilder) {
        // Anatomical torso loft from pelvis (y = 0.0) up to collar/neck (y = 0.62)
        val rings = listOf(
            superEllipseRing(0f, -0.01f, 0.00f, rx = 0.165f, ryTop = 0.115f, ryBot = 0.110f, segments = 14, superPower = 2.2f).let {
                rotateRingXZtoXY(it, yCenter = 0.00f)
            },
            buildTorsoRing(y = 0.08f, rx = 0.160f, rzFront = 0.115f, rzBack = 0.115f, zShift = 0.00f),
            buildTorsoRing(y = 0.18f, rx = 0.148f, rzFront = 0.110f, rzBack = 0.105f, zShift = 0.008f),
            buildTorsoRing(y = 0.32f, rx = 0.186f, rzFront = 0.132f, rzBack = 0.118f, zShift = 0.012f),
            buildTorsoRing(y = 0.46f, rx = 0.222f, rzFront = 0.138f, rzBack = 0.122f, zShift = 0.006f),
            buildTorsoRing(y = 0.54f, rx = 0.185f, rzFront = 0.112f, rzBack = 0.105f, zShift = 0.000f),
            buildTorsoRing(y = 0.58f, rx = 0.082f, rzFront = 0.075f, rzBack = 0.075f, zShift = 0.004f),
            buildTorsoRing(y = 0.64f, rx = 0.068f, rzFront = 0.066f, rzBack = 0.068f, zShift = 0.008f)
        )
        b.addSmoothLoft(rings, closedLoop = true, capStart = true, capEnd = true)

        // Sculpted deltoid shoulder caps bridging torso to upper arm sockets
        for (s in floatArrayOf(-1f, 1f)) {
            b.addSmoothEllipsoid(s * 0.215f, 0.475f, 0.005f, 0.078f, 0.072f, 0.076f, stacks = 8, slices = 12)
        }
    }

    fun createHeroLifeVest(): GlMesh = TriBuilder().also(::appendHeroLifeVest).upload()

    internal fun appendHeroLifeVest(b: TriBuilder) {
        // Sculpted impact PFD / racing vest hugging mid-torso (y = 0.16..0.49)
        val vestRings = listOf(
            buildTorsoRing(y = 0.16f, rx = 0.168f, rzFront = 0.134f, rzBack = 0.130f, zShift = 0.008f),
            buildTorsoRing(y = 0.26f, rx = 0.194f, rzFront = 0.156f, rzBack = 0.146f, zShift = 0.012f),
            buildTorsoRing(y = 0.39f, rx = 0.212f, rzFront = 0.160f, rzBack = 0.148f, zShift = 0.010f),
            buildTorsoRing(y = 0.49f, rx = 0.182f, rzFront = 0.132f, rzBack = 0.130f, zShift = 0.004f)
        )
        b.addSmoothLoft(vestRings, closedLoop = true, capStart = true, capEnd = true)

        // Shoulder harness straps over trapezius
        for (s in floatArrayOf(-1f, 1f)) {
            b.addSmoothTube(s * 0.115f, 0.46f, 0.105f, s * 0.125f, 0.545f, 0.02f, radiusA = 0.032f, radiusB = 0.032f, segments = 8)
            b.addSmoothTube(s * 0.125f, 0.545f, 0.02f, s * 0.115f, 0.46f, -0.105f, radiusA = 0.032f, radiusB = 0.032f, segments = 8)
        }

        // Low-profile aerodynamic hydration / Wing-Chute pack on upper back
        val packRings = listOf(
            superEllipseRing(0f, 0.20f, -0.155f, rx = 0.110f, ryTop = 0.038f, ryBot = 0.030f, segments = 10, superPower = 2.6f).let {
                rotateRingXZtoXY(it, yCenter = 0.20f, zOverride = -0.155f)
            },
            buildBackPackRing(y = 0.24f, rx = 0.125f, zFront = -0.115f, zBack = -0.225f),
            buildBackPackRing(y = 0.42f, rx = 0.132f, zFront = -0.115f, zBack = -0.235f),
            buildBackPackRing(y = 0.50f, rx = 0.095f, zFront = -0.105f, zBack = -0.185f)
        )
        b.addSmoothLoft(packRings, closedLoop = true, capStart = true, capEnd = true)
    }

    fun createHeroHelmetShell(): GlMesh = TriBuilder().also(::appendHeroHelmetShell).upload()

    internal fun appendHeroHelmetShell(b: TriBuilder) {
        // Sculpted full-face extreme-sports / motocross aero helmet centered at (0, 0, 0)
        b.addSmoothEllipsoid(0f, 0.02f, -0.01f, rx = 0.138f, ry = 0.148f, rz = 0.168f, stacks = 10, slices = 16)
        // Extended aerodynamic chin bar & jaw guard
        val chinRings = listOf(
            superEllipseRing(0f, -0.072f, 0.055f, rx = 0.124f, ryTop = 0.044f, ryBot = 0.046f, segments = 12, superPower = 2.6f),
            superEllipseRing(0f, -0.076f, 0.135f, rx = 0.102f, ryTop = 0.040f, ryBot = 0.040f, segments = 12, superPower = 2.6f),
            superEllipseRing(0f, -0.074f, 0.192f, rx = 0.068f, ryTop = 0.030f, ryBot = 0.026f, segments = 12, superPower = 2.4f)
        )
        b.addSmoothLoft(chinRings, closedLoop = true, capStart = true, capEnd = true)

        // Sculpted aero sun-peak / brow spoiler (Riders Republic / Baja helmet silhouette)
        val peakRings = listOf(
            superEllipseRing(0f, 0.128f, 0.04f, rx = 0.118f, ryTop = 0.016f, ryBot = 0.010f, segments = 10, superPower = 3.0f),
            superEllipseRing(0f, 0.140f, 0.14f, rx = 0.108f, ryTop = 0.012f, ryBot = 0.008f, segments = 10, superPower = 3.0f),
            superEllipseRing(0f, 0.134f, 0.215f, rx = 0.074f, ryTop = 0.008f, ryBot = 0.006f, segments = 10, superPower = 2.8f)
        )
        b.addSmoothLoft(peakRings, closedLoop = true, capStart = true, capEnd = true)

        // Rear aero drag-reduction winglet on back of helmet
        val spoilerRings = listOf(
            superEllipseRing(0f, 0.065f, -0.11f, rx = 0.105f, ryTop = 0.024f, ryBot = 0.018f, segments = 10, superPower = 2.6f),
            superEllipseRing(0f, 0.055f, -0.205f, rx = 0.078f, ryTop = 0.014f, ryBot = 0.010f, segments = 10, superPower = 2.6f)
        )
        b.addSmoothLoft(spoilerRings, closedLoop = true, capStart = true, capEnd = true)
    }

    fun createHeroHelmetVisor(): GlMesh = TriBuilder().also(::appendHeroHelmetVisor).upload()

    internal fun appendHeroHelmetVisor(b: TriBuilder) {
        // Curved panoramic polarized goggle / visor shield spanning front arc of helmet
        val segs = 12
        val topRing = Array(segs) { j ->
            val t = -1f + 2f * j / (segs - 1)
            val ang = t * 1.08f
            floatArrayOf(sin(ang) * 0.140f, 0.076f - t * t * 0.012f, cos(ang) * 0.158f + 0.012f)
        }
        val midRing = Array(segs) { j ->
            val t = -1f + 2f * j / (segs - 1)
            val ang = t * 1.12f
            floatArrayOf(sin(ang) * 0.145f, 0.022f - t * t * 0.008f, cos(ang) * 0.168f + 0.016f)
        }
        val botRing = Array(segs) { j ->
            val t = -1f + 2f * j / (segs - 1)
            val ang = t * 1.04f
            floatArrayOf(sin(ang) * 0.136f, -0.028f + t * t * 0.010f, cos(ang) * 0.154f + 0.010f)
        }
        b.addSmoothLoft(listOf(topRing, midRing, botRing), closedLoop = false, capStart = false, capEnd = false)
    }

    fun createHeroUpperArm(): GlMesh = TriBuilder().also(::appendHeroUpperArm).upload()

    internal fun appendHeroUpperArm(b: TriBuilder) {
        // Smooth sculpted upper arm from shoulder pivot (0,0,0) down to elbow (0,-0.30,0)
        b.addSmoothEllipsoid(0f, -0.01f, 0f, 0.064f, 0.066f, 0.064f, stacks = 6, slices = 10)
        b.addSmoothTube(0f, -0.02f, 0f, 0f, -0.16f, 0.006f, radiusA = 0.060f, radiusB = 0.056f, segments = 12, capA = false, capB = false)
        b.addSmoothTube(0f, -0.16f, 0.006f, 0f, -0.30f, 0f, radiusA = 0.056f, radiusB = 0.047f, segments = 12, capA = false, capB = true)
        b.addSmoothEllipsoid(0f, -0.30f, 0f, 0.047f, 0.047f, 0.047f, stacks = 6, slices = 10)
    }

    fun createHeroForearmHand(): GlMesh = TriBuilder().also(::appendHeroForearmHand).upload()

    internal fun appendHeroForearmHand(b: TriBuilder) {
        // Tapered athletic forearm (0 -> -0.25) + sculpted gloved racing hand (-0.25 -> -0.36)
        b.addSmoothTube(0f, 0f, 0f, 0f, -0.12f, 0.004f, radiusA = 0.048f, radiusB = 0.044f, segments = 12, capA = true, capB = false)
        b.addSmoothTube(0f, -0.12f, 0.004f, 0f, -0.25f, 0.004f, radiusA = 0.044f, radiusB = 0.035f, segments = 12, capA = false, capB = true)
        // Armored riding glove & palm
        b.addSmoothEllipsoid(0f, -0.305f, 0.012f, 0.038f, 0.058f, 0.044f, stacks = 6, slices = 10)
    }

    fun createHeroThigh(): GlMesh = TriBuilder().also(::appendHeroThigh).upload()

    internal fun appendHeroThigh(b: TriBuilder) {
        // Sculpted athletic quadricep thigh from hip pivot (0,0,0) down to knee (0,-0.40,0)
        b.addSmoothEllipsoid(0f, 0f, 0f, 0.088f, 0.086f, 0.090f, stacks = 6, slices = 12)
        b.addSmoothTube(0f, -0.02f, 0f, 0f, -0.20f, 0.010f, radiusA = 0.086f, radiusB = 0.076f, segments = 12, capA = false, capB = false)
        b.addSmoothTube(0f, -0.20f, 0.010f, 0f, -0.40f, 0f, radiusA = 0.076f, radiusB = 0.060f, segments = 12, capA = false, capB = true)
        // Molded knee guard cap
        b.addSmoothEllipsoid(0f, -0.40f, 0.014f, 0.062f, 0.064f, 0.064f, stacks = 6, slices = 10)
    }

    fun createHeroShinBoot(): GlMesh = TriBuilder().also(::appendHeroShinBoot).upload()

    internal fun appendHeroShinBoot(b: TriBuilder) {
        // Sculpted calf + moto/aqua boot (0 -> -0.40) + forward athletic boot foot
        b.addSmoothTube(0f, 0f, 0f, 0f, -0.14f, -0.010f, radiusA = 0.060f, radiusB = 0.064f, segments = 12, capA = true, capB = false)
        b.addSmoothTube(0f, -0.14f, -0.010f, 0f, -0.36f, -0.004f, radiusA = 0.064f, radiusB = 0.048f, segments = 12, capA = false, capB = true)
        // Sculpted armored boot & toe box pointing along +Z
        val bootRings = listOf(
            superEllipseRing(0f, -0.375f, -0.055f, rx = 0.056f, ryTop = 0.046f, ryBot = 0.045f, segments = 10, superPower = 2.6f),
            superEllipseRing(0f, -0.382f,  0.045f, rx = 0.058f, ryTop = 0.044f, ryBot = 0.038f, segments = 10, superPower = 2.6f),
            superEllipseRing(0f, -0.392f,  0.148f, rx = 0.054f, ryTop = 0.032f, ryBot = 0.028f, segments = 10, superPower = 2.5f),
            superEllipseRing(0f, -0.402f,  0.195f, rx = 0.034f, ryTop = 0.018f, ryBot = 0.018f, segments = 10, superPower = 2.2f)
        )
        b.addSmoothLoft(bootRings, closedLoop = true, capStart = true, capEnd = true)
    }

    fun createWingChuteCanopy(): GlMesh = TriBuilder().also(::appendWingChuteCanopy).upload()

    internal fun appendWingChuteCanopy(b: TriBuilder) {
        // Smooth cambered multi-cell ram-air speed-wing parasail arched 2.65m above harness
        val cells = 8
        val spanHalf = 2.55f
        for (i in 0 until cells) {
            val t0 = -1f + 2f * i / cells
            val t1 = -1f + 2f * (i + 1) / cells
            val x0 = t0 * spanHalf
            val x1 = t1 * spanHalf
            val y0 = 2.70f - t0 * t0 * 0.68f
            val y1 = 2.70f - t1 * t1 * 0.68f
            val z0 = -t0 * t0 * 0.28f
            val z1 = -t1 * t1 * 0.28f
            val c0 = 1.32f * (1f - 0.36f * t0 * t0)
            val c1 = 1.32f * (1f - 0.36f * t1 * t1)
            val th0 = 0.16f * (1f - 0.42f * t0 * t0)
            val th1 = 0.16f * (1f - 0.42f * t1 * t1)
            b.addAirfoilWing(
                rootX = x0, rootY = y0, rootZ = z0, rootChord = c0, rootThick = th0,
                tipX = x1, tipY = y1, tipZ = z1, tipChord = c1, tipThick = th1,
                camber = 0.07f, profilePts = 10
            )
        }
        // Aerodynamic suspension risers & bridle lines down to shoulder harness
        for (s in floatArrayOf(-1f, 1f)) {
            b.addSmoothTube(s * 0.20f, 0.52f, 0.00f, s * 1.15f, 2.52f,  0.34f, radiusA = 0.013f, radiusB = 0.011f, segments = 6)
            b.addSmoothTube(s * 0.20f, 0.52f, 0.00f, s * 1.15f, 2.52f, -0.34f, radiusA = 0.013f, radiusB = 0.011f, segments = 6)
            b.addSmoothTube(s * 0.20f, 0.52f, 0.00f, s * 2.15f, 2.20f,  0.14f, radiusA = 0.011f, radiusB = 0.009f, segments = 6)
            b.addSmoothTube(s * 0.20f, 0.52f, 0.00f, s * 2.15f, 2.20f, -0.26f, radiusA = 0.011f, radiusB = 0.009f, segments = 6)
        }
    }

    private fun buildTorsoRing(
        y: Float,
        rx: Float,
        rzFront: Float,
        rzBack: Float,
        zShift: Float,
        segments: Int = 14
    ): Array<FloatArray> {
        return Array(segments) { j ->
            val a = (2.0 * PI * j / segments).toFloat()
            val c = cos(a)
            val s = sin(a)
            val rz = if (s >= 0f) rzFront else rzBack
            // Subtle athletic chest/back sculpting (slightly squared shoulders & sternum)
            val x = kotlin.math.sign(c) * Math.pow(kotlin.math.abs(c).toDouble(), 0.88).toFloat() * rx
            val z = zShift + kotlin.math.sign(s) * Math.pow(kotlin.math.abs(s).toDouble(), 0.90).toFloat() * rz
            floatArrayOf(x, y, z)
        }
    }

    private fun buildBackPackRing(
        y: Float,
        rx: Float,
        zFront: Float,
        zBack: Float,
        segments: Int = 10
    ): Array<FloatArray> {
        val zCenter = (zFront + zBack) * 0.5f
        val rz = (zFront - zBack) * 0.5f
        return Array(segments) { j ->
            val a = (2.0 * PI * j / segments).toFloat()
            floatArrayOf(cos(a) * rx, y, zCenter + sin(a) * rz)
        }
    }

    private fun rotateRingXZtoXY(
        ring: Array<FloatArray>,
        yCenter: Float,
        zOverride: Float? = null
    ): Array<FloatArray> {
        return Array(ring.size) { j ->
            val p = ring[j]
            floatArrayOf(p[0], yCenter, (zOverride ?: 0f) + p[1])
        }
    }
}
