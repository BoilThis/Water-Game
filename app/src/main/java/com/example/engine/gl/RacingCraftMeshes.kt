package com.example.engine.gl

import com.example.engine.gl.SmoothMeshPrimitives.addAirfoilWing
import com.example.engine.gl.SmoothMeshPrimitives.addSmoothEllipsoid
import com.example.engine.gl.SmoothMeshPrimitives.addSmoothLathe
import com.example.engine.gl.SmoothMeshPrimitives.addSmoothLoft
import com.example.engine.gl.SmoothMeshPrimitives.addSmoothTube
import com.example.engine.gl.SmoothMeshPrimitives.addVerticalFin
import com.example.engine.gl.SmoothMeshPrimitives.superEllipseRing
import com.example.engine.gl.VesselMeshBuilder.TriBuilder
import com.example.engine.gl.VesselMeshBuilder.addLoftedHullShell
import com.example.engine.gl.VesselMeshBuilder.addSponsonLoft
import com.example.engine.model.VesselType
import com.example.engine.physics.BoatHullProfile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * AAA smooth-shaded stylized motorsport procedural 3D meshes for TideForge Racing's fleet:
 *  - Apex Ski Pro (Sea-Doo RXP-X 325 inspired Jet-Ski + articulated handlebars & dash)
 *  - F1 Tunnel Cat (F1H2O tunnel catamaran + furnished cockpit & V6 racing outboard)
 *  - Corsair Float (Icon A5 / DHC-2 Beaver amphibious seaplane + cambered NACA wings,
 *    furnished glass-cockpit interior, live yoke, twin stepped floats & prop blur disc)
 *  - Dune Raid 4x4 ATV (Yamaha Raptor 700R / Baja Pro sculpted fairing, tubular cage,
 *    articulated handlebars, double-wishbone A-arms & 2-part knobby tire + deep-dish alloy rim)
 */
internal object RacingCraftMeshes {

    // =========================================================================
    // 1. APEX SKI PRO (SEA-DOO RXP-X INSPIRED JET-SKI)
    // =========================================================================

    fun createJetSkiHull(): GlMesh = TriBuilder().also(::appendJetSkiHull).upload()

    internal fun appendJetSkiHull(b: TriBuilder) {
        val spec = BoatHullProfile.specFor(VesselType.JET_SKI)
        addLoftedHullShell(b, spec.stations, capTop = true)

        // Smooth sculpted aerodynamic bow hood & aggressive brow cowl
        val hoodRings = listOf(
            superEllipseRing(0f, 0.34f, 1.38f, rx = 0.08f, ryTop = 0.05f, ryBot = 0.03f, segments = 12, superPower = 2.2f),
            superEllipseRing(0f, 0.42f, 1.04f, rx = 0.36f, ryTop = 0.14f, ryBot = 0.06f, segments = 12, superPower = 2.6f),
            superEllipseRing(0f, 0.52f, 0.64f, rx = 0.46f, ryTop = 0.18f, ryBot = 0.08f, segments = 12, superPower = 2.8f),
            superEllipseRing(0f, 0.56f, 0.34f, rx = 0.40f, ryTop = 0.15f, ryBot = 0.08f, segments = 12, superPower = 2.6f),
            superEllipseRing(0f, 0.46f, 0.10f, rx = 0.28f, ryTop = 0.09f, ryBot = 0.06f, segments = 12, superPower = 2.4f)
        )
        b.addSmoothLoft(hoodRings, closedLoop = true, capStart = true, capEnd = true)

        // Sculpted flared side gunwale wings & rear racing sponsons
        for (s in floatArrayOf(-1f, 1f)) {
            val sideWing = listOf(
                superEllipseRing(s * 0.50f, 0.37f,  0.86f, rx = 0.07f, ryTop = 0.055f, ryBot = 0.045f, segments = 8),
                superEllipseRing(s * 0.57f, 0.39f,  0.10f, rx = 0.09f, ryTop = 0.065f, ryBot = 0.055f, segments = 8),
                superEllipseRing(s * 0.55f, 0.36f, -1.08f, rx = 0.08f, ryTop = 0.055f, ryBot = 0.050f, segments = 8)
            )
            b.addSmoothLoft(sideWing, closedLoop = true, capStart = true, capEnd = true)
            // Aft hydro-carve side stabilizer fins
            b.addSlopedPrism(
                xBot = 0.045f, xTop = 0.025f,
                yBot = 0.04f, yTop = 0.24f,
                zBotFront = -0.35f, zBotBack = -1.16f,
                zTopFront = -0.45f, zTopBack = -1.14f,
                cx = s * 0.54f
            )
        }
        // Jet-pump steering nozzle & venturi shroud
        b.addSmoothLathe(
            profile = arrayOf(
                floatArrayOf(-1.12f, 0.135f),
                floatArrayOf(-1.32f, 0.112f),
                floatArrayOf(-1.48f, 0.092f)
            ),
            slices = 14, cx = 0f, cy = 0.09f, cz = 0f, axis = 2
        )
    }

    fun createJetSkiTrim(): GlMesh = TriBuilder().also(::appendJetSkiTrim).upload()

    internal fun appendJetSkiTrim(b: TriBuilder) {
        // Bolstered Ergolock racing saddle (sculpted waist narrows for knees, flares behind)
        val seatRings = listOf(
            superEllipseRing(0f, 0.52f,  0.16f, rx = 0.15f, ryTop = 0.12f, ryBot = 0.08f, segments = 12, superPower = 2.4f),
            superEllipseRing(0f, 0.54f, -0.18f, rx = 0.19f, ryTop = 0.13f, ryBot = 0.10f, segments = 12, superPower = 2.4f),
            superEllipseRing(0f, 0.58f, -0.62f, rx = 0.23f, ryTop = 0.15f, ryBot = 0.11f, segments = 12, superPower = 2.6f),
            superEllipseRing(0f, 0.52f, -1.04f, rx = 0.18f, ryTop = 0.09f, ryBot = 0.08f, segments = 12, superPower = 2.4f)
        )
        b.addSmoothLoft(seatRings, closedLoop = true, capStart = true, capEnd = true)

        // Recessed textured footwell pads + rear boarding swim step + grab bar
        for (s in floatArrayOf(-1f, 1f)) {
            b.addBox(s * 0.34f, 0.30f, -0.32f, 0.24f, 0.04f, 1.18f)
        }
        b.addBox(0f, 0.31f, -1.24f, 0.62f, 0.055f, 0.20f)
        b.addSmoothTube(-0.18f, 0.56f, -1.04f, 0.18f, 0.56f, -1.04f, radiusA = 0.022f, segments = 8)
    }

    /**
     * Articulated Jet-Ski handlebar assembly pivoted at local (0, 0, 0) -> placed at (0, 0.58, 0.34)
     * so it turns smoothly with steering input in both 3rd-person and 1st-person handlebar view.
     */
    fun createJetSkiHandlebar(): GlMesh = TriBuilder().also(::appendJetSkiHandlebar).upload()

    internal fun appendJetSkiHandlebar(b: TriBuilder) {
        // Raked steering stem & machined billet clamp
        b.addSmoothTube(0f, -0.04f, 0.04f, 0f, 0.17f, -0.06f, radiusA = 0.048f, radiusB = 0.038f, segments = 10)
        b.addSmoothEllipsoid(0f, 0.17f, -0.06f, 0.08f, 0.045f, 0.055f, stacks = 6, slices = 10)
        // Swept motocross-style racing handlebars + ergonomic grips + throttle trigger
        b.addSmoothTube(0f, 0.17f, -0.06f, -0.22f, 0.19f, -0.10f, radiusA = 0.022f, radiusB = 0.020f, segments = 8)
        b.addSmoothTube(-0.22f, 0.19f, -0.10f, -0.40f, 0.18f, -0.15f, radiusA = 0.024f, radiusB = 0.024f, segments = 8)
        b.addSmoothTube(0f, 0.17f, -0.06f,  0.22f, 0.19f, -0.10f, radiusA = 0.022f, radiusB = 0.020f, segments = 8)
        b.addSmoothTube( 0.22f, 0.19f, -0.10f,  0.40f, 0.18f, -0.15f, radiusA = 0.024f, radiusB = 0.024f, segments = 8)
        // Angled digital dash shroud in front of stem
        b.addSlopedPrism(
            xBot = 0.13f, xTop = 0.11f,
            yBot = 0.11f, yTop = 0.22f,
            zBotFront = 0.12f, zBotBack = -0.01f,
            zTopFront = 0.08f, zTopBack = -0.03f
        )
    }

    // =========================================================================
    // 2. F1 TUNNEL CAT (F1H2O INSHORE TUNNEL CATAMARAN)
    // =========================================================================

    fun createTunnelCatHull(): GlMesh = TriBuilder().also(::appendTunnelCatHull).upload()

    internal fun appendTunnelCatHull(b: TriBuilder) {
        // Razor-edged twin F1 tunnel sponsons: [z, innerX, outerX, topY, chineY, keelY]
        for (s in floatArrayOf(-1f, 1f)) {
            addSponsonLoft(
                b = b,
                sideSign = s,
                stations = arrayOf(
                    floatArrayOf( 2.18f, 0.64f, 0.74f, 0.26f,  0.08f,  0.00f),
                    floatArrayOf( 1.56f, 0.49f, 0.86f, 0.37f, -0.04f, -0.15f),
                    floatArrayOf( 0.68f, 0.45f, 0.90f, 0.40f, -0.06f, -0.19f),
                    floatArrayOf(-0.48f, 0.45f, 0.90f, 0.39f, -0.06f, -0.19f),
                    floatArrayOf(-1.66f, 0.48f, 0.85f, 0.34f, -0.04f, -0.16f)
                )
            )
            // Sculpted outer winglet strakes
            val strakeRings = listOf(
                superEllipseRing(s * 0.88f, 0.36f,  1.28f, rx = 0.045f, ryTop = 0.05f, ryBot = 0.04f, segments = 8),
                superEllipseRing(s * 0.92f, 0.40f,  0.10f, rx = 0.055f, ryTop = 0.07f, ryBot = 0.05f, segments = 8),
                superEllipseRing(s * 0.88f, 0.34f, -1.48f, rx = 0.048f, ryTop = 0.05f, ryBot = 0.04f, segments = 8)
            )
            b.addSmoothLoft(strakeRings, closedLoop = true, capStart = true, capEnd = true)
        }
        // Smooth cambered central compression tunnel bridge deck
        val bridgeRings = listOf(
            superEllipseRing(0f, 0.28f,  1.30f, rx = 0.50f, ryTop = 0.05f, ryBot = 0.04f, segments = 12, superPower = 3.2f),
            superEllipseRing(0f, 0.34f,  0.60f, rx = 0.52f, ryTop = 0.11f, ryBot = 0.10f, segments = 12, superPower = 3.2f),
            superEllipseRing(0f, 0.34f, -0.60f, rx = 0.52f, ryTop = 0.11f, ryBot = 0.10f, segments = 12, superPower = 3.2f),
            superEllipseRing(0f, 0.30f, -1.58f, rx = 0.50f, ryTop = 0.08f, ryBot = 0.08f, segments = 12, superPower = 3.2f)
        )
        b.addSmoothLoft(bridgeRings, closedLoop = true, capStart = true, capEnd = true)
    }

    fun createTunnelCatCanopyFrame(): GlMesh = TriBuilder().also(::appendTunnelCatCanopyFrame).upload()

    internal fun appendTunnelCatCanopyFrame(b: TriBuilder) {
        // Smooth fighter-style survival cell cockpit & rear dorsal air-scoop spine
        val cowlRings = listOf(
            superEllipseRing(0f, 0.44f,  0.88f, rx = 0.24f, ryTop = 0.08f, ryBot = 0.04f, segments = 12, superPower = 2.4f),
            superEllipseRing(0f, 0.50f,  0.34f, rx = 0.34f, ryTop = 0.15f, ryBot = 0.06f, segments = 12, superPower = 2.4f),
            superEllipseRing(0f, 0.54f, -0.32f, rx = 0.33f, ryTop = 0.24f, ryBot = 0.08f, segments = 12, superPower = 2.4f),
            superEllipseRing(0f, 0.52f, -1.04f, rx = 0.24f, ryTop = 0.22f, ryBot = 0.08f, segments = 12, superPower = 2.2f),
            superEllipseRing(0f, 0.46f, -1.46f, rx = 0.14f, ryTop = 0.14f, ryBot = 0.06f, segments = 12, superPower = 2.2f)
        )
        b.addSmoothLoft(cowlRings, closedLoop = true, capStart = true, capEnd = true)

        // Sculpted F1H2O V6 Carbon Outboard powerhead cowling + hydro-skeg
        val obRings = listOf(
            superEllipseRing(0f, 0.72f, -1.58f, rx = 0.18f, ryTop = 0.24f, ryBot = 0.18f, segments = 12, superPower = 2.6f),
            superEllipseRing(0f, 0.74f, -1.82f, rx = 0.19f, ryTop = 0.26f, ryBot = 0.20f, segments = 12, superPower = 2.6f),
            superEllipseRing(0f, 0.68f, -2.04f, rx = 0.14f, ryTop = 0.19f, ryBot = 0.15f, segments = 12, superPower = 2.4f)
        )
        b.addSmoothLoft(obRings, closedLoop = true, capStart = true, capEnd = true)
        b.addVerticalFin(0f, -0.18f, -1.80f, 0.34f, 0.07f, 0.52f, -1.78f, 0.36f, 0.09f)
    }

    fun createTunnelCatGlass(): GlMesh = TriBuilder().also(::appendTunnelCatGlass).upload()

    internal fun appendTunnelCatGlass(b: TriBuilder) {
        // Smooth teardrop polycarbonate canopy dome
        val glassRings = listOf(
            superEllipseRing(0f, 0.54f,  0.72f, rx = 0.18f, ryTop = 0.05f, ryBot = 0.02f, segments = 12, superPower = 2.2f),
            superEllipseRing(0f, 0.62f,  0.34f, rx = 0.30f, ryTop = 0.18f, ryBot = 0.04f, segments = 12, superPower = 2.1f),
            superEllipseRing(0f, 0.65f, -0.12f, rx = 0.29f, ryTop = 0.20f, ryBot = 0.04f, segments = 12, superPower = 2.1f),
            superEllipseRing(0f, 0.62f, -0.42f, rx = 0.24f, ryTop = 0.14f, ryBot = 0.03f, segments = 12, superPower = 2.1f)
        )
        b.addSmoothLoft(glassRings, closedLoop = true, capStart = true, capEnd = true)
    }

    fun createTunnelCatDisplays(): GlMesh {
        val b = TriBuilder()
        // Backlit steering telemetry screen ahead of F1 Tunnel yoke
        b.addSlopedPrism(
            xBot = 0.14f, xTop = 0.12f,
            yBot = 0.52f, yTop = 0.61f,
            zBotFront = 0.38f, zBotBack = 0.32f,
            zTopFront = 0.35f, zTopBack = 0.29f
        )
        return b.upload()
    }

    // =========================================================================
    // 3. CORSAIR FLOAT (ICON A5 / DHC-2 BEAVER AMPHIBIOUS SEAPLANE)
    // =========================================================================

    fun createSeaplaneAirframe(): GlMesh = TriBuilder().also(::appendSeaplaneAirframe).upload()

    internal fun appendSeaplaneAirframe(b: TriBuilder) {
        // 9-station smooth oval-to-cylindrical lofted fuselage (nose cowling -> wide cabin -> tapered tail cone)
        val fuseRings = listOf(
            superEllipseRing(0f, 1.12f,  2.36f, rx = 0.22f, ryTop = 0.20f, ryBot = 0.19f, segments = 16, superPower = 2.0f),
            superEllipseRing(0f, 1.12f,  2.14f, rx = 0.38f, ryTop = 0.28f, ryBot = 0.27f, segments = 16, superPower = 2.2f),
            superEllipseRing(0f, 1.12f,  1.68f, rx = 0.52f, ryTop = 0.34f, ryBot = 0.36f, segments = 16, superPower = 2.5f),
            superEllipseRing(0f, 1.16f,  1.05f, rx = 0.58f, ryTop = 0.44f, ryBot = 0.40f, segments = 16, superPower = 2.6f),
            superEllipseRing(0f, 1.16f,  0.12f, rx = 0.58f, ryTop = 0.44f, ryBot = 0.40f, segments = 16, superPower = 2.6f),
            superEllipseRing(0f, 1.14f, -0.78f, rx = 0.50f, ryTop = 0.38f, ryBot = 0.34f, segments = 16, superPower = 2.4f),
            superEllipseRing(0f, 1.14f, -1.75f, rx = 0.36f, ryTop = 0.28f, ryBot = 0.24f, segments = 16, superPower = 2.2f),
            superEllipseRing(0f, 1.18f, -2.72f, rx = 0.22f, ryTop = 0.20f, ryBot = 0.16f, segments = 16, superPower = 2.1f),
            superEllipseRing(0f, 1.24f, -3.52f, rx = 0.08f, ryTop = 0.12f, ryBot = 0.10f, segments = 16, superPower = 2.0f)
        )
        b.addSmoothLoft(fuseRings, closedLoop = true, capStart = true, capEnd = true)

        // Lower chin air-intake scoop under turboprop cowling
        val scoopRings = listOf(
            superEllipseRing(0f, 0.85f, 2.24f, rx = 0.16f, ryTop = 0.07f, ryBot = 0.08f, segments = 10, superPower = 2.6f),
            superEllipseRing(0f, 0.80f, 1.82f, rx = 0.20f, ryTop = 0.08f, ryBot = 0.09f, segments = 10, superPower = 2.6f),
            superEllipseRing(0f, 0.82f, 1.38f, rx = 0.12f, ryTop = 0.05f, ryBot = 0.05f, segments = 10, superPower = 2.4f)
        )
        b.addSmoothLoft(scoopRings, closedLoop = true, capStart = true, capEnd = true)

        // True cambered NACA high monoplane wings (8.4m full wingspan with dihedral & upturned winglets!)
        for (s in floatArrayOf(-1f, 1f)) {
            b.addAirfoilWing(
                rootX = s * 0.42f, rootY = 1.56f, rootZ = 0.34f, rootChord = 1.32f, rootThick = 0.18f,
                tipX = s * 4.18f, tipY = 1.72f, tipZ = 0.14f, tipChord = 0.84f, tipThick = 0.11f,
                camber = 0.052f, profilePts = 14
            )
            // Swept upturned blended winglets
            b.addAirfoilWing(
                rootX = s * 4.16f, rootY = 1.72f, rootZ = 0.14f, rootChord = 0.82f, rootThick = 0.10f,
                tipX = s * 4.38f, tipY = 2.18f, tipZ = -0.10f, tipChord = 0.42f, tipThick = 0.06f,
                camber = 0.02f, profilePts = 10
            )
            // Streamlined wing lift struts (fuselage lower chine -> mid-wing spar)
            b.addSmoothTube(s * 0.50f, 0.84f, 0.36f, s * 2.26f, 1.60f, 0.28f, radiusA = 0.040f, radiusB = 0.036f, segments = 8)
            // Cambered horizontal tailplane stabilizer
            b.addAirfoilWing(
                rootX = s * 0.10f, rootY = 1.32f, rootZ = -3.10f, rootChord = 0.78f, rootThick = 0.09f,
                tipX = s * 1.52f, tipY = 1.34f, tipZ = -3.26f, tipChord = 0.46f, tipThick = 0.055f,
                camber = 0.01f, profilePts = 10
            )
        }
        // Swept airfoil vertical tail fin + dorsal fairing
        b.addVerticalFin(
            cx = 0f,
            baseY = 1.24f, baseZ = -2.86f, baseChord = 1.24f, baseThick = 0.12f,
            topY = 2.58f, topZ = -3.30f, topChord = 0.56f, topThick = 0.065f,
            profilePts = 12
        )
    }

    fun createSeaplanePontoons(): GlMesh = TriBuilder().also(::appendSeaplanePontoons).upload()

    internal fun appendSeaplanePontoons(b: TriBuilder) {
        // Twin stepped amphibious DHC-2 style floats with spray rails & water rudders
        for (s in floatArrayOf(-1f, 1f)) {
            addSponsonLoft(
                b = b,
                sideSign = s,
                stations = arrayOf(
                    floatArrayOf( 2.60f, 0.98f, 1.04f, 0.26f,  0.08f,  0.02f),
                    floatArrayOf( 1.88f, 0.77f, 1.25f, 0.32f, -0.08f, -0.21f),
                    floatArrayOf( 0.42f, 0.75f, 1.27f, 0.34f, -0.10f, -0.23f),
                    floatArrayOf(-0.20f, 0.76f, 1.25f, 0.32f, -0.05f, -0.14f), // hydrodynamic planing step!
                    floatArrayOf(-1.12f, 0.79f, 1.21f, 0.29f, -0.04f, -0.12f),
                    floatArrayOf(-2.32f, 0.90f, 1.10f, 0.24f,  0.02f, -0.04f)
                )
            )
            // Curved float nose bumper cones
            b.addSmoothEllipsoid(s * 1.01f, 0.16f, 2.58f, 0.055f, 0.09f, 0.12f, stacks = 6, slices = 10)
            // Retracted aft water rudder blade
            b.addVerticalFin(s * 1.00f, -0.08f, -2.38f, 0.24f, 0.025f, 0.24f, -2.34f, 0.22f, 0.025f, profilePts = 8)
            // Aerodynamic V-pylon struts connecting floats to fuselage
            b.addSmoothTube(s * 1.00f, 0.26f,  0.98f, s * 0.46f, 0.88f,  0.90f, radiusA = 0.044f, radiusB = 0.040f, segments = 8)
            b.addSmoothTube(s * 1.00f, 0.26f, -0.82f, s * 0.46f, 0.88f, -0.74f, radiusA = 0.044f, radiusB = 0.040f, segments = 8)
            b.addSmoothTube(s * 1.00f, 0.26f,  0.98f, s * 0.46f, 0.88f, -0.74f, radiusA = 0.030f, radiusB = 0.028f, segments = 8)
        }
        // Streamlined transverse spreader bars between pontoons
        b.addSmoothTube(-1.00f, 0.28f,  0.94f, 1.00f, 0.28f,  0.94f, radiusA = 0.036f, segments = 8)
        b.addSmoothTube(-1.00f, 0.28f, -0.78f, 1.00f, 0.28f, -0.78f, radiusA = 0.036f, segments = 8)
    }

    fun createSeaplaneInterior(): GlMesh = TriBuilder().also(::appendSeaplaneInterior).upload()

    internal fun appendSeaplaneInterior(b: TriBuilder) {
        // Glare-shield instrument coaming & center avionics console (visible in 1st-person cockpit!)
        b.addSlopedPrism(
            xBot = 0.48f, xTop = 0.44f,
            yBot = 0.96f, yTop = 1.24f,
            zBotFront = 1.48f, zBotBack = 1.06f,
            zTopFront = 1.38f, zTopBack = 1.02f
        )
        // Center throttle pedestal & side sill rails
        b.addBox(0f, 0.94f, 0.72f, 0.16f, 0.24f, 0.72f)
        // Twin bolstered pilot & copilot seats
        for (sx in floatArrayOf(-0.24f, 0.24f)) {
            b.addBox(sx, 0.92f, 0.34f, 0.32f, 0.08f, 0.38f)
            b.addSlopedPrism(
                xBot = 0.15f, xTop = 0.13f,
                yBot = 0.94f, yTop = 1.34f,
                zBotFront = 0.20f, zBotBack = 0.12f,
                zTopFront = 0.15f, zTopBack = 0.08f,
                cx = sx
            )
        }
    }

    fun createSeaplaneDisplays(): GlMesh = TriBuilder().also(::appendSeaplaneDisplays).upload()

    internal fun appendSeaplaneDisplays(b: TriBuilder) {
        // Dual glass-cockpit PFD / MFD avionics screens recessed into the seaplane dash
        for (sx in floatArrayOf(-0.21f, 0.21f)) {
            b.addSlopedPrism(
                xBot = 0.15f, xTop = 0.15f,
                yBot = 1.05f, yTop = 1.21f,
                zBotFront = 1.10f, zBotBack = 1.04f,
                zTopFront = 1.07f, zTopBack = 1.01f,
                cx = sx
            )
        }
    }

    fun createSeaplaneGlass(): GlMesh = TriBuilder().also(::appendSeaplaneGlass).upload()

    internal fun appendSeaplaneGlass(b: TriBuilder) {
        // Smooth panoramic wraparound windshield & side canopy glazing
        val canopyRings = listOf(
            superEllipseRing(0f, 1.26f, 1.66f, rx = 0.38f, ryTop = 0.08f, ryBot = 0.04f, segments = 14, superPower = 2.4f),
            superEllipseRing(0f, 1.36f, 1.18f, rx = 0.54f, ryTop = 0.26f, ryBot = 0.12f, segments = 14, superPower = 2.5f),
            superEllipseRing(0f, 1.38f, 0.54f, rx = 0.56f, ryTop = 0.28f, ryBot = 0.14f, segments = 14, superPower = 2.5f),
            superEllipseRing(0f, 1.36f, 0.04f, rx = 0.52f, ryTop = 0.24f, ryBot = 0.12f, segments = 14, superPower = 2.4f)
        )
        b.addSmoothLoft(canopyRings, closedLoop = true, capStart = true, capEnd = true)
    }

    fun createSeaplanePropeller(): GlMesh = TriBuilder().also(::appendSeaplanePropeller).upload()

    internal fun appendSeaplanePropeller(b: TriBuilder) {
        // Sculpted conical aerodynamic spinner + 3 pitched scimitar blades centered at local origin
        b.addSmoothLathe(
            profile = arrayOf(
                floatArrayOf(-0.04f, 0.17f),
                floatArrayOf( 0.06f, 0.155f),
                floatArrayOf( 0.18f, 0.105f),
                floatArrayOf( 0.28f, 0.020f)
            ),
            slices = 16, cx = 0f, cy = 0f, cz = 0f, axis = 2
        )
        for (i in 0 until 3) {
            val ang = (2.0 * PI * i / 3.0).toFloat()
            val cx = cos(ang); val sy = sin(ang)
            val tx = -sy; val ty = cx
            val r0 = 0.12f; val r1 = 0.50f; val r2 = 0.90f
            val rings = listOf(
                propBladeRing(cx * r0, sy * r0, tx, ty, chord = 0.055f, thick = 0.022f, zTwist = 0.015f),
                propBladeRing(cx * r1, sy * r1, tx, ty, chord = 0.095f, thick = 0.016f, zTwist = 0.020f),
                propBladeRing(cx * r2, sy * r2, tx, ty, chord = 0.048f, thick = 0.008f, zTwist = 0.010f)
            )
            b.addSmoothLoft(rings, closedLoop = true, capStart = true, capEnd = true)
        }
    }

    fun createSeaplanePropBlur(): GlMesh = TriBuilder().also(::appendSeaplanePropBlur).upload()

    internal fun appendSeaplanePropBlur(b: TriBuilder) {
        // Thin translucent spinning propeller motion-blur disc rendered in the glass pass
        b.addSmoothLathe(
            profile = arrayOf(
                floatArrayOf(-0.008f, 0.16f),
                floatArrayOf(-0.005f, 0.88f),
                floatArrayOf( 0.005f, 0.88f),
                floatArrayOf( 0.008f, 0.16f)
            ),
            slices = 24, cx = 0f, cy = 0f, cz = 0f, axis = 2, capStart = false, capEnd = false
        )
    }

    private fun propBladeRing(
        px: Float, py: Float, tx: Float, ty: Float, chord: Float, thick: Float, zTwist: Float
    ): Array<FloatArray> {
        val pts = 8
        return Array(pts) { j ->
            val a = (2.0 * PI * j / pts).toFloat()
            val c = cos(a) * chord
            val s = sin(a) * thick
            floatArrayOf(px + tx * c, py + ty * c, zTwist * cos(a) + s)
        }
    }

    // =========================================================================
    // 4. DUNE RAID 4x4 ATV (YAMAHA RAPTOR 700R / BAJA PRO)
    // =========================================================================

    fun createAtvChassis(): GlMesh = TriBuilder().also(::appendAtvChassis).upload()

    internal fun appendAtvChassis(b: TriBuilder) {
        // Lower armored steel spine & engine crankcase block
        b.addBox(0f, 0.44f, -0.02f, 0.54f, 0.26f, 1.48f)

        // Sculpted Yamaha Raptor-inspired angular nose fairing + contoured fuel tank + tail cowl
        val bodyRings = listOf(
            superEllipseRing(0f, 0.66f,  1.06f, rx = 0.20f, ryTop = 0.08f, ryBot = 0.06f, segments = 12, superPower = 2.6f),
            superEllipseRing(0f, 0.76f,  0.76f, rx = 0.36f, ryTop = 0.14f, ryBot = 0.12f, segments = 12, superPower = 2.8f),
            superEllipseRing(0f, 0.84f,  0.34f, rx = 0.32f, ryTop = 0.17f, ryBot = 0.14f, segments = 12, superPower = 2.6f),
            superEllipseRing(0f, 0.78f, -0.18f, rx = 0.25f, ryTop = 0.14f, ryBot = 0.14f, segments = 12, superPower = 2.4f),
            superEllipseRing(0f, 0.82f, -0.76f, rx = 0.34f, ryTop = 0.12f, ryBot = 0.10f, segments = 12, superPower = 2.8f),
            superEllipseRing(0f, 0.80f, -1.04f, rx = 0.22f, ryTop = 0.07f, ryBot = 0.06f, segments = 12, superPower = 2.5f)
        )
        b.addSmoothLoft(bodyRings, closedLoop = true, capStart = true, capEnd = true)

        // Swept flared off-road wheel-arch mud fenders over all 4 tires
        for (s in floatArrayOf(-1f, 1f)) {
            // Front sculpted wing fenders
            val frontFender = listOf(
                superEllipseRing(s * 0.50f, 0.80f, 0.98f, rx = 0.17f, ryTop = 0.04f, ryBot = 0.03f, segments = 8, superPower = 2.8f),
                superEllipseRing(s * 0.62f, 0.85f, 0.66f, rx = 0.21f, ryTop = 0.045f, ryBot = 0.035f, segments = 8, superPower = 2.8f),
                superEllipseRing(s * 0.56f, 0.76f, 0.32f, rx = 0.18f, ryTop = 0.04f, ryBot = 0.03f, segments = 8, superPower = 2.8f)
            )
            b.addSmoothLoft(frontFender, closedLoop = true, capStart = true, capEnd = true)

            // Rear wide Baja mud fenders
            val rearFender = listOf(
                superEllipseRing(s * 0.54f, 0.78f, -0.34f, rx = 0.19f, ryTop = 0.04f, ryBot = 0.03f, segments = 8, superPower = 2.8f),
                superEllipseRing(s * 0.64f, 0.87f, -0.68f, rx = 0.22f, ryTop = 0.048f, ryBot = 0.038f, segments = 8, superPower = 2.8f),
                superEllipseRing(s * 0.56f, 0.82f, -1.02f, rx = 0.18f, ryTop = 0.04f, ryBot = 0.03f, segments = 8, superPower = 2.8f)
            )
            b.addSmoothLoft(rearFender, closedLoop = true, capStart = true, capEnd = true)
        }
    }

    fun createAtvCageAndBars(): GlMesh = TriBuilder().also(::appendAtvCageAndBars).upload()

    internal fun appendAtvCageAndBars(b: TriBuilder) {
        // Bolstered grippy motocross saddle seat
        val seatRings = listOf(
            superEllipseRing(0f, 0.90f,  0.18f, rx = 0.15f, ryTop = 0.08f, ryBot = 0.06f, segments = 10, superPower = 2.4f),
            superEllipseRing(0f, 0.89f, -0.22f, rx = 0.19f, ryTop = 0.09f, ryBot = 0.06f, segments = 10, superPower = 2.4f),
            superEllipseRing(0f, 0.91f, -0.64f, rx = 0.20f, ryTop = 0.09f, ryBot = 0.06f, segments = 10, superPower = 2.4f)
        )
        b.addSmoothLoft(seatRings, closedLoop = true, capStart = true, capEnd = true)

        // Heavy-duty tubular front Baja bull-bar + aluminum bash plate
        b.addSmoothTube(-0.46f, 0.50f, 1.12f, 0.46f, 0.50f, 1.12f, radiusA = 0.032f, segments = 8)
        b.addSmoothTube(-0.40f, 0.74f, 1.06f, 0.40f, 0.74f, 1.06f, radiusA = 0.028f, segments = 8)
        for (s in floatArrayOf(-1f, 1f)) {
            b.addSmoothTube(s * 0.46f, 0.50f, 1.12f, s * 0.40f, 0.74f, 1.06f, radiusA = 0.028f, segments = 8)
            b.addSmoothTube(s * 0.46f, 0.50f, 1.12f, s * 0.28f, 0.44f, 0.84f, radiusA = 0.026f, segments = 8)
            // Side nerf-bar heel guards & footpegs
            b.addSmoothTube(s * 0.28f, 0.36f,  0.22f, s * 0.52f, 0.36f,  0.18f, radiusA = 0.024f, segments = 8)
            b.addSmoothTube(s * 0.52f, 0.36f,  0.18f, s * 0.52f, 0.36f, -0.32f, radiusA = 0.024f, segments = 8)
            b.addSmoothTube(s * 0.52f, 0.36f, -0.32f, s * 0.28f, 0.38f, -0.34f, radiusA = 0.024f, segments = 8)
            // Twin chrome rear dual-canister performance exhaust pipes
            b.addSmoothTube(s * 0.22f, 0.62f, -0.56f, s * 0.24f, 0.68f, -1.06f, radiusA = 0.048f, radiusB = 0.054f, segments = 10)
            // Rear sport grab bar & whip antenna mount
            b.addSmoothTube(s * 0.26f, 0.78f, -0.96f, s * 0.24f, 0.82f, -1.16f, radiusA = 0.024f, segments = 8)
        }
        b.addSmoothTube(-0.24f, 0.82f, -1.16f, 0.24f, 0.82f, -1.16f, radiusA = 0.024f, segments = 8)
        // Exposed chassis frame rails & front skid plate
        b.addSlopedPrism(0.24f, 0.22f, 0.34f, 0.54f, 0.84f, 0.72f, 1.08f, 0.96f)
    }

    /**
     * Articulated ATV handlebar assembly pivoted at local (0, 0, 0) -> placed at (0, 0.90, 0.44)
     * so handlebars, handguards, and speedo dash pod rotate smoothly with steering in 1st-person!
     */
    fun createAtvHandlebar(): GlMesh = TriBuilder().also(::appendAtvHandlebar).upload()

    internal fun appendAtvHandlebar(b: TriBuilder) {
        // Steering stem & anodized riser clamp
        b.addSmoothTube(0f, -0.10f, 0.05f, 0f, 0.22f, -0.08f, radiusA = 0.032f, radiusB = 0.028f, segments = 8)
        b.addBox(0f, 0.22f, -0.08f, 0.14f, 0.045f, 0.055f)
        // Wide tapered moto fatbar + crossbar + ergonomic grips
        for (s in floatArrayOf(-1f, 1f)) {
            b.addSmoothTube(0f, 0.22f, -0.08f, s * 0.24f, 0.27f, -0.12f, radiusA = 0.020f, radiusB = 0.018f, segments = 8)
            b.addSmoothTube(s * 0.24f, 0.27f, -0.12f, s * 0.46f, 0.26f, -0.18f, radiusA = 0.024f, radiusB = 0.024f, segments = 8)
            // Wraparound rally handguards
            b.addBox(s * 0.36f, 0.26f, -0.09f, 0.16f, 0.075f, 0.024f)
        }
        // Angled digital dash cluster right ahead of handlebar clamp
        b.addSlopedPrism(0.11f, 0.10f, 0.19f, 0.28f, 0.05f, -0.03f, 0.02f, -0.05f)
    }

    /**
     * Articulated double-wishbone A-arm + concentric coil-over shock absorber unit spanning
     * from inner chassis pivot (0, 0, 0) out to outer wheel hub at (+0.42, 0, 0).
     * Scaled by ±1 in X and rotated in Z per wheel to track live 4-wheel suspension travel!
     */
    fun createAtvWishbone(): GlMesh = TriBuilder().also(::appendAtvWishbone).upload()

    internal fun appendAtvWishbone(b: TriBuilder) {
        // Lower V-shaped tubular A-arm
        b.addSmoothTube(0f, -0.05f,  0.14f, 0.40f, -0.04f, 0.00f, radiusA = 0.022f, radiusB = 0.020f, segments = 8)
        b.addSmoothTube(0f, -0.05f, -0.14f, 0.40f, -0.04f, 0.00f, radiusA = 0.022f, radiusB = 0.020f, segments = 8)
        // Upper tubular A-arm
        b.addSmoothTube(0f,  0.09f,  0.11f, 0.38f,  0.08f, 0.00f, radiusA = 0.018f, radiusB = 0.017f, segments = 8)
        b.addSmoothTube(0f,  0.09f, -0.11f, 0.38f,  0.08f, 0.00f, radiusA = 0.018f, radiusB = 0.017f, segments = 8)
        // Angled coil-over spring-damper strut
        b.addSmoothTube(0.06f, 0.30f, 0f, 0.28f, -0.02f, 0f, radiusA = 0.042f, radiusB = 0.038f, segments = 10)
    }

    /**
     * Wide sculpted off-road knobby ATV rubber tire (outer radius 0.37m, axle along X).
     */
    fun createAtvTire(): GlMesh = TriBuilder().also(::appendAtvTire).upload()

    internal fun appendAtvTire(b: TriBuilder) {
        b.addSmoothLathe(
            profile = arrayOf(
                floatArrayOf(-0.185f, 0.195f),
                floatArrayOf(-0.195f, 0.285f),
                floatArrayOf(-0.165f, 0.352f),
                floatArrayOf(-0.105f, 0.372f),
                floatArrayOf( 0.000f, 0.376f),
                floatArrayOf( 0.105f, 0.372f),
                floatArrayOf( 0.165f, 0.352f),
                floatArrayOf( 0.195f, 0.285f),
                floatArrayOf( 0.185f, 0.195f)
            ),
            slices = 24, cx = 0f, cy = 0f, cz = 0f, axis = 0, capStart = false, capEnd = false
        )
    }

    /**
     * Deep-dish 6-spoke brushed billet alloy off-road wheel rim + beadlock ring + center hub cap.
     */
    fun createAtvRim(): GlMesh = TriBuilder().also(::appendAtvRim).upload()

    internal fun appendAtvRim(b: TriBuilder) {
        // Inner barrel & outer beadlock lip
        b.addSmoothLathe(
            profile = arrayOf(
                floatArrayOf(-0.175f, 0.198f),
                floatArrayOf(-0.120f, 0.180f),
                floatArrayOf( 0.120f, 0.180f),
                floatArrayOf( 0.175f, 0.198f)
            ),
            slices = 18, cx = 0f, cy = 0f, cz = 0f, axis = 0, capStart = false, capEnd = false
        )
        // Central machined lug hub
        b.addSmoothLathe(
            profile = arrayOf(
                floatArrayOf(-0.13f, 0.075f),
                floatArrayOf( 0.00f, 0.085f),
                floatArrayOf( 0.15f, 0.068f),
                floatArrayOf( 0.18f, 0.045f)
            ),
            slices = 12, cx = 0f, cy = 0f, cz = 0f, axis = 0
        )
        // 6 sculpted alloy spokes on both faces
        for (i in 0 until 6) {
            val ang = (2.0 * PI * i / 6.0).toFloat()
            val cy = cos(ang) * 0.185f
            val cz = sin(ang) * 0.185f
            b.addSmoothTube( 0.06f, 0f, 0f,  0.13f, cy, cz, radiusA = 0.022f, radiusB = 0.018f, segments = 6)
            b.addSmoothTube(-0.06f, 0f, 0f, -0.13f, cy, cz, radiusA = 0.022f, radiusB = 0.018f, segments = 6)
        }
    }
}
