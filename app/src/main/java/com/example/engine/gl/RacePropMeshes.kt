package com.example.engine.gl

import com.example.engine.gl.VesselMeshBuilder.TriBuilder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural 3D race-course sightline and landmark meshes:
 *  - Translucent glowing Gate Beacon Spires (tall vertical energy pillars for 500m+ readability)
 *  - Floating Next-Turn Directional Chevrons (telegraphs upcoming corner direction)
 *  - Beachside Hot-Swap Transition Arches (momentum-preserving Boat <-> Land <-> Seaplane portals)
 *  - Glowing Sky Pylon Rings (3D aerial gates for Seaplane races)
 *  - Island Summit Target Flags (checkered/colored summit markers for Foot & ATV sprints)
 */
internal object RacePropMeshes {

    /**
     * Towering dual-sheath vertical light column (unit height = 14m, scaled up to ~145m sky beam)
     * rendered with `uPatternType = 17` glowing translucent racing beacon shader.
     */
    internal fun appendBeaconSpire(b: TriBuilder) {
        // Bright inner beam core
        b.addTube(0f, 0f, 0f, 0f, 14.0f, 0f, radius = 0.34f, segments = 10)
        // Wide translucent outer halo column
        b.addTube(0f, 0f, 0f, 0f, 13.5f, 0f, radius = 1.12f, segments = 12)
    }

    fun createBeaconSpireMesh(): GlMesh = TriBuilder().also(::appendBeaconSpire).upload()

    /**
     * Sleek, sculpted 3D directional arrow hovering above the player's vehicle/character,
     * pointing cleanly along +Z toward the single active next waypoint.
     */
    internal fun appendRoofWaypointArrow(b: TriBuilder) {
        // Tapered tail shaft (-Z to mid)
        b.addTaperedBox(
            cx = 0f,
            yBot = -0.075f,
            yTop = 0.075f,
            zFront = 0.02f,
            zBack = -0.78f,
            wFront = 0.44f,
            wBack = 0.34f
        )
        // Wide barbed arrowhead tapering to a razor-sharp pointer tip (+Z)
        b.addTaperedBox(
            cx = 0f,
            yBot = -0.105f,
            yTop = 0.105f,
            zFront = 0.96f,
            zBack = 0.00f,
            wFront = 0.06f,
            wBack = 1.38f
        )
        // Raised dorsal centerline spine + bevel wing tubes for unmistakable 3D silhouette
        b.addTube(0f, 0.11f, -0.70f, 0f, 0.07f, 0.84f, radius = 0.062f, segments = 8)
        b.addTube(-0.68f, 0f, 0.02f, 0f, 0f, 0.96f, radius = 0.075f, segments = 6)
        b.addTube( 0.68f, 0f, 0.02f, 0f, 0f, 0.96f, radius = 0.075f, segments = 6)
    }

    fun createRoofWaypointArrowMesh(): GlMesh = TriBuilder().also(::appendRoofWaypointArrow).upload()

    /**
     * Weathered jungle trail wooden boundary stake with angled reflective rally board.
     */
    internal fun appendTrailStake(b: TriBuilder) {
        // Rough timber post driven into mud embankment
        b.addTube(0f, -0.22f, 0f, 0.03f, 1.12f, 0f, radius = 0.068f, segments = 7)
        // Angled high-visibility painted trail marker slat
        b.addBox(0f, 0.88f, 0.06f, 0.28f, 0.34f, 0.05f)
    }

    fun createTrailStakeMesh(): GlMesh = TriBuilder().also(::appendTrailStake).upload()

    /**
     * Bold 3D floating directional arrow chevron pointing along +Z so players can read the
     * upcoming corner angle 180m ahead of the current gate.
     */
    fun createTurnChevronMesh(): GlMesh {
        val b = TriBuilder()
        // Outer arrow chevron wings
        b.addTube(-1.85f, 0f, -1.10f, 0f, 0f,  0.85f, radius = 0.22f, segments = 6)
        b.addTube( 1.85f, 0f, -1.10f, 0f, 0f,  0.85f, radius = 0.22f, segments = 6)
        // Secondary trailing chevron bar
        b.addTube(-1.35f, 0f, -2.05f, 0f, 0f, -0.55f, radius = 0.16f, segments = 6)
        b.addTube( 1.35f, 0f, -2.05f, 0f, 0f, -0.55f, radius = 0.16f, segments = 6)
        return b.upload()
    }

    /**
     * Dramatic wide Hot-Swap Transition Arch gantry spanning 14m across the shoreline/pad
     * (local X in [-7..+7], height 7.5m).
     */
    fun createTransitionArchMesh(): GlMesh {
        val b = TriBuilder()
        // Twin sturdy angled base pylons
        for (s in floatArrayOf(-1f, 1f)) {
            b.addTube(s * 7.2f, -0.8f, 0f, s * 6.5f, 5.8f, 0f, radius = 0.58f, segments = 8)
            b.addBox(s * 7.2f, 0.2f, 0f, 1.7f, 1.4f, 1.7f)
        }
        // Sweeping curved overhead arch beam
        val segs = 12
        for (i in 0 until segs) {
            val a0 = (PI * i / segs).toFloat()
            val a1 = (PI * (i + 1) / segs).toFloat()
            val x0 = cos(a0) * 6.5f
            val y0 = 5.6f + sin(a0) * 2.5f
            val x1 = cos(a1) * 6.5f
            val y1 = 5.6f + sin(a1) * 2.5f
            b.addTube(x0, y0, 0f, x1, y1, 0f, radius = 0.52f, segments = 8)
        }
        return b.upload()
    }

    /**
     * Glowing 3D aerial torus ring (unit radius = 1.0, scaled per Sky Pylon Gate radius ~10-14m)
     * oriented in the XY plane so planes fly cleanly through its Z axis.
     */
    fun createSkyPylonRingMesh(majorSegs: Int = 22, tubeRadius: Float = 0.085f): GlMesh {
        val b = TriBuilder()
        for (i in 0 until majorSegs) {
            val a0 = (2.0 * PI * i / majorSegs).toFloat()
            val a1 = (2.0 * PI * (i + 1) / majorSegs).toFloat()
            b.addTube(
                cos(a0), sin(a0), 0f,
                cos(a1), sin(a1), 0f,
                radius = tubeRadius,
                segments = 6
            )
        }
        // 4 cardinal accent fins around the ring for crisp depth cues
        for (k in 0 until 4) {
            val a = (PI * 0.5 * k).toFloat()
            val cx = cos(a)
            val cy = sin(a)
            b.addTube(cx * 0.96f, cy * 0.96f, 0f, cx * 1.24f, cy * 1.24f, 0f, radius = tubeRadius * 0.95f, segments = 6)
        }
        return b.upload()
    }

    /**
     * Tall island Summit Target flagpole + wide pennant banner.
     */
    fun createSummitFlagMesh(): GlMesh {
        val b = TriBuilder()
        b.addTube(0f, -0.4f, 0f, 0f, 8.6f, 0f, radius = 0.16f, segments = 8)
        b.addSphere(0f, 8.75f, 0f, 0.34f, stacks = 6, slices = 8)
        // Fluttering triangular pennant flag extending along +X
        b.addBox(1.85f, 7.25f, 0f, 3.60f, 1.95f, 0.10f)
        return b.upload()
    }
}
