package com.example.engine.gl

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.engine.model.VesselType
import com.example.engine.physics.BoatHullProfile
import com.example.engine.physics.BuoyantBody
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * OpenGL ES 3.0 PBR renderer for TideForge Racing's redesigned AAA stylized-motorsport fleet:
 *  - Apex Ski Pro (Jet-Ski with articulated handlebars + 12-part seated rider)
 *  - F1 Tunnel Cat (F1H2O tunnel catamaran with furnished cockpit yoke & carbon outboard)
 *  - Valkyrie Hydro (Unlimited 3-Point Hydroplane with clearcoat livery & carbon accents)
 *  - Tempest V-42 (Offshore Deep-V Hull with marine teak & twin outboards)
 *  - Corsair Float (Amphibious Twin-Float Seaplane with glass cockpit, live yoke & prop blur)
 *  - Dune Raid 4x4 ATV (independent 4-wheel suspension travel, double-wishbone A-arms,
 *    2-part knobby tires + billet alloy rims, turning handlebars & 12-part rider)
 *  - Articulated 12-part Hero Athlete (running, automatic freestyle swimming & Wing-Chute)
 */
object VesselRenderer {

    private data class LiveryPalette(
        val r: Float, val g: Float, val b: Float,
        val ar: Float, val ag: Float, val ab: Float
    )

    // 0 = Player Electric Cyan/Ice, 1 = Rival Solar Amber, 2 = Rival Coral Crimson, 3 = Rival Emerald Lime
    private val liveries = arrayOf(
        LiveryPalette(0.05f, 0.78f, 0.94f, 0.96f, 0.98f, 1.00f),
        LiveryPalette(0.98f, 0.64f, 0.10f, 0.12f, 0.14f, 0.20f),
        LiveryPalette(0.95f, 0.20f, 0.28f, 0.98f, 0.96f, 0.94f),
        LiveryPalette(0.16f, 0.85f, 0.46f, 0.10f, 0.16f, 0.22f)
    )

    private fun liveryFor(index: Int): LiveryPalette = liveries[index.coerceIn(0, liveries.lastIndex)]

    fun drawBoatOpaque(
        body: BuoyantBody,
        meshes: VesselMeshBundle,
        sphereMesh: GlMesh,
        cylinderMesh: GlMesh,
        modelMatrix: FloatArray,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        liveryIndex: Int = 0,
        simTime: Float = 0f,
        hideLocalRider: Boolean = false,
        seaplaneThrottle: Float = 0.78f,
        seaplanePitchInput: Float = 0f,
        seaplaneRollInput: Float = 0f
    ) {
        val liv = liveryFor(liveryIndex)
        when (body.vesselType) {
            VesselType.JET_SKI -> drawJetSkiOpaque(
                body, meshes, liv, modelMatrix, tempMatrix, locModel, locColor, locAccent, locPattern, hideLocalRider
            )
            VesselType.INSHORE_TUNNEL -> drawTunnelCatOpaque(
                body, meshes, liv, sphereMesh, modelMatrix, tempMatrix, locModel, locColor, locAccent, locPattern
            )
            VesselType.RACING_HYDROPLANE -> drawRacingHydroplaneOpaque(
                body, meshes, liv, sphereMesh, modelMatrix, tempMatrix, locModel, locColor, locAccent, locPattern
            )
            VesselType.OFFSHORE_VHULL -> drawOffshoreVHullOpaque(
                body, meshes, liv, sphereMesh, modelMatrix, tempMatrix, locModel, locColor, locAccent, locPattern
            )
            VesselType.SEAPLANE -> drawSeaplaneOpaque(
                meshes, liv, sphereMesh, modelMatrix, tempMatrix, locModel, locColor, locAccent, locPattern,
                simTime, seaplaneThrottle, seaplanePitchInput, seaplaneRollInput
            )
        }

        if (body.anchored) {
            drawAnchorRode(body, cylinderMesh, tempMatrix, locModel, locColor, locPattern)
        }
    }

    fun drawBoatGlass(
        body: BuoyantBody,
        meshes: VesselMeshBundle,
        modelMatrix: FloatArray,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        seaplaneThrottle: Float = 0.78f
    ) {
        GLES30.glUniformMatrix4fv(locModel, 1, false, modelMatrix, 0)
        GLES30.glUniform1i(locPattern, 14)
        GLES30.glUniform3f(locAccent, 0.85f, 0.96f, 1.0f)
        when (body.vesselType) {
            VesselType.JET_SKI -> Unit
            VesselType.INSHORE_TUNNEL -> {
                GLES30.glUniform4f(locColor, 0.42f, 0.82f, 0.94f, 0.22f)
                drawMesh(meshes.tunnelGlass)
            }
            VesselType.RACING_HYDROPLANE -> {
                GLES30.glUniform4f(locColor, 0.56f, 0.82f, 0.88f, 0.20f)
                drawMesh(meshes.hydroCanopyGlass)
            }
            VesselType.OFFSHORE_VHULL -> {
                GLES30.glUniform4f(locColor, 0.64f, 0.88f, 0.90f, 0.16f)
                drawMesh(meshes.vHullGlass)
            }
            VesselType.SEAPLANE -> {
                GLES30.glUniform4f(locColor, 0.60f, 0.86f, 0.95f, 0.20f)
                drawMesh(meshes.seaplaneGlass)
                // Translucent spinning propeller blur disc ahead of spinner!
                if (seaplaneThrottle > 0.12f) {
                    Matrix.translateM(tempMatrix, 0, modelMatrix, 0, 0f, 1.12f, 2.40f)
                    GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
                    GLES30.glUniform1i(locPattern, 7)
                    val blurAlpha = (0.14f + 0.18f * seaplaneThrottle).coerceIn(0.10f, 0.34f)
                    GLES30.glUniform4f(locColor, 0.76f, 0.82f, 0.88f, blurAlpha)
                    drawMesh(meshes.seaplanePropBlur)
                }
            }
        }
    }

    /**
     * Draws a Dune Raid 4x4 ATV with independent per-wheel vertical suspension travel, articulating
     * double-wishbone A-arms, turning handlebars + dash pod, 2-part knobby rubber tires + billet
     * alloy rims, twin LED headlights, and a 12-part sculpted rider (hidden in 1st-person view!).
     */
    fun drawAtvOpaque(
        meshes: VesselMeshBundle,
        sphereMesh: GlMesh,
        modelMatrix: FloatArray,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        liveryIndex: Int,
        wheelSpinDeg: Float,
        steerDeg: Float,
        wheelOffsetY: FloatArray,
        isProSpec: Boolean = false,
        hideLocalRider: Boolean = false
    ) {
        val liv = liveryFor(liveryIndex)

        // 1. Sculpted Clearcoat Motorsport Fairing & Flared Mud Fenders
        GLES30.glUniformMatrix4fv(locModel, 1, false, modelMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, liv.r, liv.g, liv.b, 1f)
            GLES30.glUniform3f(locAccent, liv.ar, liv.ag, liv.ab)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(meshes.atvChassis)

        // 2. Tubular Bull-Bar, Saddle, Skid Plate, Nerf Bars & Twin Exhausts
        if (locColor >= 0) {
            if (isProSpec) {
                GLES30.glUniform4f(locColor, 0.96f, 0.76f, 0.16f, 1f)
                GLES30.glUniform1i(locPattern, 21)
            } else {
                GLES30.glUniform4f(locColor, 0.16f, 0.19f, 0.24f, 1f)
                GLES30.glUniform3f(locAccent, liv.r, liv.g, liv.b)
                GLES30.glUniform1i(locPattern, 19)
            }
        }
        drawMesh(meshes.atvCage)

        // 3. Articulated Turning Handlebars + Rally Handguards + Speedo Dash Pod
        Matrix.translateM(tempMatrix, 0, modelMatrix, 0, 0f, 0.90f, 0.44f)
        Matrix.rotateM(tempMatrix, 0, steerDeg * 0.85f, 0f, 1f, 0f)
        GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.82f, 0.86f, 0.91f, 1f)
            GLES30.glUniform1i(locPattern, 21)
        }
        drawMesh(meshes.atvHandlebar)

        // 4. 12-Part Sculpted Rider (hidden in 1st-person handlebar view so view is crystal-clear!)
        if (!hideLocalRider) {
            HeroCharacterRenderer.drawSeatedMotorsportRider(
                m = meshes,
                vehicleMatrix = modelMatrix,
                locModel = locModel, locColor = locColor, locAccent = locAccent, locPattern = locPattern,
                livR = liv.r, livG = liv.g, livB = liv.b,
                livAR = liv.ar, livAG = liv.ag, livAB = liv.ab,
                seatY = 0.94f,
                seatZ = -0.22f,
                torsoLeanForwardDeg = 18f,
                bankLeanDeg = (-steerDeg * 0.42f).coerceIn(-16f, 16f),
                steerVisualDeg = steerDeg
            )
        }

        // 5. Four Independent Wheels + Articulating Double-Wishbone Suspension A-Arms!
        // Order: 0=FL (-X, +Z), 1=FR (+X, +Z), 2=RL (-X, -Z), 3=RR (+X, -Z)
        val wheelSpecs = arrayOf(
            floatArrayOf(-0.64f, 0.37f,  0.70f, 1f, -1f),
            floatArrayOf( 0.64f, 0.37f,  0.70f, 1f,  1f),
            floatArrayOf(-0.66f, 0.38f, -0.70f, 0f, -1f),
            floatArrayOf( 0.66f, 0.38f, -0.70f, 0f,  1f)
        )
        for (i in 0 until 4) {
            val w = wheelSpecs[i]
            val travelY = if (i < wheelOffsetY.size) wheelOffsetY[i].coerceIn(-0.22f, 0.24f) else 0f
            val sideSign = w[4]

            // Articulated Double-Wishbone A-arm + Coil-Over Shock pivoting from chassis inner mount to hub
            val armTiltDeg = Math.toDegrees(atan2(travelY.toDouble(), 0.40)).toFloat() * sideSign
            Matrix.translateM(tempMatrix, 0, modelMatrix, 0, sideSign * 0.24f, w[1] + 0.02f, w[2])
            Matrix.rotateM(tempMatrix, 0, armTiltDeg, 0f, 0f, 1f)
            Matrix.scaleM(tempMatrix, 0, sideSign, 1f, 1f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, if (isProSpec) 0.98f else liv.r, if (isProSpec) 0.72f else liv.g, if (isProSpec) 0.12f else liv.b, 1f)
                GLES30.glUniform1i(locPattern, 21)
            }
            drawMesh(meshes.atvWishbone)

            // 2-Part Off-Road Wheel (Knobby Tire Rubber + Deep-Dish Billet Alloy Rim)
            Matrix.translateM(tempMatrix, 0, modelMatrix, 0, w[0], w[1] + travelY, w[2])
            if (w[3] > 0.5f) {
                Matrix.rotateM(tempMatrix, 0, steerDeg, 0f, 1f, 0f)
            }
            Matrix.rotateM(tempMatrix, 0, wheelSpinDeg, 1f, 0f, 0f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, 0.11f, 0.12f, 0.14f, 1f)
                GLES30.glUniform1i(locPattern, 20)
            }
            drawMesh(meshes.atvTire)

            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, 0.84f, 0.87f, 0.92f, 1f)
                GLES30.glUniform1i(locPattern, 21)
            }
            drawMesh(meshes.atvRim)
        }

        // 6. Twin High-Intensity LED Headlights + Rear Brake Strip
        if (locColor >= 0) {
            GLES30.glBindVertexArray(sphereMesh.vao)
            GLES30.glUniform1i(locPattern, 7)
            GLES30.glUniform4f(locColor, 1.0f, 0.97f, 0.84f, 1f)
            for (sx in floatArrayOf(-0.26f, 0.26f)) {
                Matrix.translateM(tempMatrix, 0, modelMatrix, 0, sx, 0.74f, 1.04f)
                Matrix.scaleM(tempMatrix, 0, 0.085f, 0.065f, 0.075f)
                GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, sphereMesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
            }
            GLES30.glUniform4f(locColor, 1.0f, 0.16f, 0.14f, 1f)
            Matrix.translateM(tempMatrix, 0, modelMatrix, 0, 0f, 0.80f, -1.04f)
            Matrix.scaleM(tempMatrix, 0, 0.16f, 0.032f, 0.04f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, sphereMesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        }
    }

    /**
     * Draws the 12-part sculpted Hero Athlete (Running, Automatic Freestyle Swimming, or Wing-Chute).
     */
    fun drawFootRunnerOpaque(
        meshes: VesselMeshBundle,
        modelMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        liveryIndex: Int,
        stridePhase: Float,
        speedNorm: Float,
        wingChuteDeployed: Boolean,
        swimBlend: Float = 0f,
        swimPhase: Float = 0f,
        hideLocalBody: Boolean = false
    ) {
        val liv = liveryFor(liveryIndex)
        HeroCharacterRenderer.drawFootAndSwimAthlete(
            m = meshes,
            modelMatrix = modelMatrix,
            locModel = locModel, locColor = locColor, locAccent = locAccent, locPattern = locPattern,
            livR = liv.r, livG = liv.g, livB = liv.b,
            livAR = liv.ar, livAG = liv.ag, livAB = liv.ab,
            stridePhase = stridePhase,
            speedNorm = speedNorm,
            wingChuteDeployed = wingChuteDeployed,
            swimBlend = swimBlend,
            swimPhase = swimPhase,
            hideLocalBody = hideLocalBody
        )
    }

    private fun drawJetSkiOpaque(
        body: BuoyantBody,
        m: VesselMeshBundle,
        liv: LiveryPalette,
        modelMatrix: FloatArray,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        hideLocalRider: Boolean
    ) {
        // Clearcoat metallic Jet-Ski racing hull + hood cowl
        GLES30.glUniformMatrix4fv(locModel, 1, false, modelMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, liv.r, liv.g, liv.b, 1f)
            GLES30.glUniform3f(locAccent, liv.ar, liv.ag, liv.ab)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(m.jetSkiHull)

        // Carbon-fiber racing saddle & traction footwells
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.13f, 0.16f, 0.21f, 1f)
            GLES30.glUniform3f(locAccent, liv.r, liv.g, liv.b)
            GLES30.glUniform1i(locPattern, 19)
        }
        drawMesh(m.jetSkiTrim)

        // Articulated turning moto handlebars + backlit dash pod
        val barSteerDeg = (-body.helmSteerSmoothed * 28f).coerceIn(-30f, 30f)
        Matrix.translateM(tempMatrix, 0, modelMatrix, 0, 0f, 0.58f, 0.34f)
        Matrix.rotateM(tempMatrix, 0, barSteerDeg, 0f, 1f, 0f)
        GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.80f, 0.85f, 0.91f, 1f)
            GLES30.glUniform1i(locPattern, 21)
        }
        drawMesh(m.jetSkiHandlebar)

        // 12-Part Sculpted Athlete leaning into carving turns (hidden in 1st-person!)
        if (!hideLocalRider) {
            val leanDeg = (body.roll * 56f).coerceIn(-24f, 24f)
            HeroCharacterRenderer.drawSeatedMotorsportRider(
                m = m,
                vehicleMatrix = modelMatrix,
                locModel = locModel, locColor = locColor, locAccent = locAccent, locPattern = locPattern,
                livR = liv.r, livG = liv.g, livB = liv.b,
                livAR = liv.ar, livAG = liv.ag, livAB = liv.ab,
                seatY = 0.60f,
                seatZ = -0.24f,
                torsoLeanForwardDeg = 22f,
                bankLeanDeg = leanDeg,
                steerVisualDeg = barSteerDeg
            )
        }
    }

    private fun drawTunnelCatOpaque(
        body: BuoyantBody,
        m: VesselMeshBundle,
        liv: LiveryPalette,
        sphere: GlMesh,
        modelMatrix: FloatArray,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int
    ) {
        GLES30.glUniformMatrix4fv(locModel, 1, false, modelMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, liv.r, liv.g, liv.b, 1f)
            GLES30.glUniform3f(locAccent, liv.ar, liv.ag, liv.ab)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(m.tunnelHull)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.12f, 0.14f, 0.18f, 1f)
            GLES30.glUniform3f(locAccent, liv.r, liv.g, liv.b)
            GLES30.glUniform1i(locPattern, 19)
        }
        drawMesh(m.tunnelCanopyFrame)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.12f, 0.90f, 0.96f, 1f)
            GLES30.glUniform3f(locAccent, 0.04f, 0.18f, 0.26f)
            GLES30.glUniform1i(locPattern, 12)
        }
        drawMesh(m.tunnelDisplays)

        // Articulated F1 racing yoke visible in 1st-person cockpit!
        val helm = BoatHullProfile.specFor(VesselType.INSHORE_TUNNEL).captainHelm
        Matrix.translateM(tempMatrix, 0, modelMatrix, 0, helm.wheelPivotX, helm.wheelPivotY, helm.wheelPivotZ)
        Matrix.rotateM(tempMatrix, 0, helm.wheelTiltDeg, 1f, 0f, 0f)
        Matrix.rotateM(tempMatrix, 0, body.helmSteerSmoothed * helm.wheelMaxTurnDeg, 0f, 0f, 1f)
        GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.18f, 0.20f, 0.24f, 1f)
            GLES30.glUniform1i(locPattern, 19)
        }
        drawMesh(m.tunnelWheel)

        if (locColor >= 0) {
            drawNavLights(
                sphere, modelMatrix, tempMatrix, locModel, locColor, locPattern,
                portPos = floatArrayOf(0.86f, 0.44f, 1.54f),
                starbPos = floatArrayOf(-0.86f, 0.44f, 1.54f),
                mastPos = null, lightRadius = 0.042f
            )
        }
    }

    private fun drawRacingHydroplaneOpaque(
        body: BuoyantBody,
        m: VesselMeshBundle,
        liv: LiveryPalette,
        sphere: GlMesh,
        modelMatrix: FloatArray,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int
    ) {
        GLES30.glUniformMatrix4fv(locModel, 1, false, modelMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, liv.r, liv.g, liv.b, 1f)
            GLES30.glUniform3f(locAccent, liv.ar, liv.ag, liv.ab)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(m.hydroHull)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.16f, 0.18f, 0.21f, 1f)
            GLES30.glUniform3f(locAccent, liv.r, liv.g, liv.b)
            GLES30.glUniform1i(locPattern, 19)
        }
        drawMesh(m.hydroInterior)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.18f, 0.92f, 0.72f, 1f)
            GLES30.glUniform3f(locAccent, 0.05f, 0.18f, 0.14f)
            GLES30.glUniform1i(locPattern, 12)
        }
        drawMesh(m.hydroDisplays)

        drawHelmControls(
            body, m.hydroWheel, m.hydroThrottle, modelMatrix, tempMatrix,
            locModel, locColor, locAccent, locPattern, 0.14f, 0.16f, 0.19f
        )

        GLES30.glUniformMatrix4fv(locModel, 1, false, modelMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.11f, 0.13f, 0.16f, 1f)
            GLES30.glUniform1i(locPattern, 19)
        }
        drawMesh(m.hydroCanopy)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.96f, 0.97f, 0.99f, 1f)
            GLES30.glUniform3f(locAccent, liv.r, liv.g, liv.b)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(m.hydroWings)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.84f, 0.88f, 0.93f, 1f)
            GLES30.glUniform1i(locPattern, 21)
        }
        drawMesh(m.hydroTurnFin)

        if (locColor >= 0) {
            drawNavLights(
                sphere, modelMatrix, tempMatrix, locModel, locColor, locPattern,
                portPos = floatArrayOf(0.45f, 0.73f, -1.18f),
                starbPos = floatArrayOf(-0.45f, 0.73f, -1.18f),
                mastPos = null, lightRadius = 0.036f
            )
        }
    }

    private fun drawOffshoreVHullOpaque(
        body: BuoyantBody,
        m: VesselMeshBundle,
        liv: LiveryPalette,
        sphere: GlMesh,
        modelMatrix: FloatArray,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int
    ) {
        GLES30.glUniformMatrix4fv(locModel, 1, false, modelMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.96f, 0.97f, 0.99f, 1f)
            GLES30.glUniform3f(locAccent, liv.r, liv.g, liv.b)
            GLES30.glUniform1i(locPattern, 3)
        }
        drawMesh(m.vHull)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.94f, 0.96f, 0.98f, 1f)
            GLES30.glUniform3f(locAccent, liv.r, liv.g, liv.b)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(m.vHullCabin)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.88f, 0.84f, 0.76f, 1f)
            GLES30.glUniform3f(locAccent, 0.42f, 0.28f, 0.16f)
            GLES30.glUniform1i(locPattern, 13)
        }
        drawMesh(m.vHullInterior)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.10f, 0.82f, 0.92f, 1f)
            GLES30.glUniform3f(locAccent, 0.04f, 0.22f, 0.34f)
            GLES30.glUniform1i(locPattern, 12)
        }
        drawMesh(m.vHullDisplays)

        drawHelmControls(
            body, m.vHullWheel, m.vHullThrottle, modelMatrix, tempMatrix,
            locModel, locColor, locAccent, locPattern
        )

        GLES30.glUniformMatrix4fv(locModel, 1, false, modelMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, liv.r, liv.g, liv.b, 1f)
            GLES30.glUniform3f(locAccent, liv.ar, liv.ag, liv.ab)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(m.vHullHardtop)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.84f, 0.88f, 0.93f, 1f)
            GLES30.glUniform1i(locPattern, 21)
        }
        drawMesh(m.vHullRigging)

        for (side in floatArrayOf(-0.28f, 0.28f)) {
            Matrix.translateM(tempMatrix, 0, modelMatrix, 0, side, 0.36f, -1.94f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
            if (locColor >= 0) {
                GLES30.glUniform4f(locColor, 0.13f, 0.16f, 0.22f, 1f)
                GLES30.glUniform1i(locPattern, 19)
            }
            drawMesh(m.vHullOutboard)
        }

        GLES30.glUniformMatrix4fv(locModel, 1, false, modelMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.86f, 0.90f, 0.95f, 1f)
            GLES30.glLineWidth(2.2f)
            drawLines(m.vHullRails)
            drawNavLights(
                sphere, modelMatrix, tempMatrix, locModel, locColor, locPattern,
                portPos = floatArrayOf(0.58f, 1.21f, 0.42f),
                starbPos = floatArrayOf(-0.58f, 1.21f, 0.42f),
                mastPos = floatArrayOf(0f, 2.04f, -0.92f),
                lightRadius = 0.055f
            )
        }
    }

    private fun drawSeaplaneOpaque(
        m: VesselMeshBundle,
        liv: LiveryPalette,
        sphere: GlMesh,
        modelMatrix: FloatArray,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        simTime: Float,
        throttle: Float,
        pitchInput: Float,
        rollInput: Float
    ) {
        // 1. Sleek Clearcoat Metallic High-Wing Seaplane Fuselage, Cambered NACA Wings & Tail
        GLES30.glUniformMatrix4fv(locModel, 1, false, modelMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, liv.r, liv.g, liv.b, 1f)
            GLES30.glUniform3f(locAccent, liv.ar, liv.ag, liv.ab)
            GLES30.glUniform1i(locPattern, 18)
        }
        drawMesh(m.seaplaneAirframe)

        // 2. Brushed Billet Aluminum Twin Stepped Amphibious Floats & V-Struts
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.86f, 0.90f, 0.95f, 1f)
            GLES30.glUniform3f(locAccent, 0.14f, 0.18f, 0.24f)
            GLES30.glUniform1i(locPattern, 21)
        }
        drawMesh(m.seaplanePontoons)

        // 3. Furnished Cockpit Glare-Shield, Seats & Backlit Glass-Cockpit MFD Displays
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.15f, 0.17f, 0.21f, 1f)
            GLES30.glUniform3f(locAccent, liv.r, liv.g, liv.b)
            GLES30.glUniform1i(locPattern, 19)
        }
        drawMesh(m.seaplaneInterior)

        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.14f, 0.88f, 0.96f, 1f)
            GLES30.glUniform3f(locAccent, 0.04f, 0.20f, 0.30f)
            GLES30.glUniform1i(locPattern, 12)
        }
        drawMesh(m.seaplaneDisplays)

        // 4. Live Articulated Pilot Flight Yoke (banks with roll & slides aft/fwd with pitch!)
        val yokePitchShift = -pitchInput.coerceIn(-1f, 1f) * 0.055f
        Matrix.translateM(tempMatrix, 0, modelMatrix, 0, 0f, 1.07f, 0.96f + yokePitchShift)
        Matrix.rotateM(tempMatrix, 0, -rollInput.coerceIn(-1f, 1f) * 38f, 0f, 0f, 1f)
        GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.18f, 0.20f, 0.24f, 1f)
            GLES30.glUniform1i(locPattern, 19)
        }
        drawMesh(m.seaplaneYoke)

        // 5. RPM-coupled Spinning 3-Blade Nose Propeller + Chrome Spinner
        val rpmDegPerSec = 320f + throttle.coerceIn(0f, 1.2f) * 1420f
        Matrix.translateM(tempMatrix, 0, modelMatrix, 0, 0f, 1.12f, 2.38f)
        Matrix.rotateM(tempMatrix, 0, (simTime * rpmDegPerSec) % 360f, 0f, 0f, 1f)
        GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.22f, 0.24f, 0.28f, 1f)
            GLES30.glUniform1i(locPattern, 21)
        }
        drawMesh(m.seaplanePropeller)

        // 6. Wingtip Aviation Nav Strobes + Tail Beacon
        if (locColor >= 0) {
            drawNavLights(
                sphere, modelMatrix, tempMatrix, locModel, locColor, locPattern,
                portPos = floatArrayOf(4.36f, 2.18f, -0.06f),
                starbPos = floatArrayOf(-4.36f, 2.18f, -0.06f),
                mastPos = floatArrayOf(0f, 2.60f, -3.30f),
                lightRadius = 0.085f
            )
        }
    }

    private fun drawHelmControls(
        body: BuoyantBody,
        wheelMesh: GlMesh,
        throttleMesh: GlMesh,
        modelMatrix: FloatArray,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        wheelColorR: Float = 0.84f,
        wheelColorG: Float = 0.88f,
        wheelColorB: Float = 0.93f
    ) {
        val helm = BoatHullProfile.specFor(body.vesselType).captainHelm
        Matrix.translateM(tempMatrix, 0, modelMatrix, 0, helm.wheelPivotX, helm.wheelPivotY, helm.wheelPivotZ)
        Matrix.rotateM(tempMatrix, 0, helm.wheelTiltDeg, 1f, 0f, 0f)
        Matrix.rotateM(tempMatrix, 0, body.helmSteerSmoothed * helm.wheelMaxTurnDeg, 0f, 0f, 1f)
        GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, wheelColorR, wheelColorG, wheelColorB, 1f)
            GLES30.glUniform3f(locAccent, 0.22f, 0.25f, 0.29f)
            GLES30.glUniform1i(locPattern, 21)
        }
        drawMesh(wheelMesh)

        Matrix.translateM(tempMatrix, 0, modelMatrix, 0, helm.throttlePivotX, helm.throttlePivotY, helm.throttlePivotZ)
        Matrix.rotateM(tempMatrix, 0, body.helmThrottleSmoothed * 38f, 1f, 0f, 0f)
        GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.88f, 0.90f, 0.94f, 1f)
            GLES30.glUniform1i(locPattern, 21)
        }
        drawMesh(throttleMesh)
    }

    private fun drawNavLights(
        sphere: GlMesh,
        modelMatrix: FloatArray,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locPattern: Int,
        portPos: FloatArray,
        starbPos: FloatArray,
        mastPos: FloatArray?,
        lightRadius: Float
    ) {
        GLES30.glBindVertexArray(sphere.vao)
        GLES30.glUniform1i(locPattern, 7)

        Matrix.translateM(tempMatrix, 0, modelMatrix, 0, portPos[0], portPos[1], portPos[2])
        Matrix.scaleM(tempMatrix, 0, lightRadius, lightRadius, lightRadius)
        GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
        GLES30.glUniform4f(locColor, 1.0f, 0.18f, 0.14f, 1f)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, sphere.indexCount, GLES30.GL_UNSIGNED_INT, 0)

        Matrix.translateM(tempMatrix, 0, modelMatrix, 0, starbPos[0], starbPos[1], starbPos[2])
        Matrix.scaleM(tempMatrix, 0, lightRadius, lightRadius, lightRadius)
        GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
        GLES30.glUniform4f(locColor, 0.18f, 1.0f, 0.42f, 1f)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, sphere.indexCount, GLES30.GL_UNSIGNED_INT, 0)

        if (mastPos != null) {
            Matrix.translateM(tempMatrix, 0, modelMatrix, 0, mastPos[0], mastPos[1], mastPos[2])
            Matrix.scaleM(tempMatrix, 0, lightRadius * 0.92f, lightRadius * 0.92f, lightRadius * 0.92f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
            GLES30.glUniform4f(locColor, 1.0f, 0.96f, 0.86f, 1f)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, sphere.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        }
    }

    private fun drawAnchorRode(
        body: BuoyantBody,
        cyl: GlMesh,
        tempMatrix: FloatArray,
        locModel: Int,
        locColor: Int,
        locPattern: Int
    ) {
        val spec = BoatHullProfile.specFor(body.vesselType)
        val sinY = sin(body.yaw)
        val cosY = cos(body.yaw)
        val bowX = body.x + sinY * spec.bowAnchorZ
        val bowY = body.y + spec.bowAnchorY + sin(body.pitch) * spec.bowAnchorZ
        val bowZ = body.z + cosY * spec.bowAnchorZ
        val dx = body.anchorX - bowX
        val dy = body.anchorY - bowY
        val dz = body.anchorZ - bowZ
        val segLen = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.05f)
        val midX = (bowX + body.anchorX) * 0.5f
        val midY = (bowY + body.anchorY) * 0.5f
        val midZ = (bowZ + body.anchorZ) * 0.5f

        val ux = dx / segLen
        val uy = dy / segLen
        val uz = dz / segLen
        Matrix.setIdentityM(tempMatrix, 0)
        Matrix.translateM(tempMatrix, 0, midX, midY, midZ)
        val dotUp = uy.coerceIn(-1f, 1f)
        val angleDeg = Math.toDegrees(acos(dotUp.toDouble())).toFloat()
        val axisX = uz
        val axisZ = -ux
        val axisLen = hypot(axisX, axisZ)
        if (axisLen > 1e-4f) {
            Matrix.rotateM(tempMatrix, 0, angleDeg, axisX / axisLen, 0f, axisZ / axisLen)
        } else if (dotUp < 0f) {
            Matrix.rotateM(tempMatrix, 0, 180f, 1f, 0f, 0f)
        }
        Matrix.scaleM(tempMatrix, 0, 0.045f, segLen, 0.045f)
        GLES30.glUniformMatrix4fv(locModel, 1, false, tempMatrix, 0)
        if (locColor >= 0) {
            GLES30.glUniform4f(locColor, 0.24f, 0.27f, 0.30f, 1f)
            GLES30.glUniform1i(locPattern, 0)
        }
        GLES30.glBindVertexArray(cyl.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, cyl.indexCount, GLES30.GL_UNSIGNED_INT, 0)
    }

    private fun drawMesh(mesh: GlMesh) {
        GLES30.glBindVertexArray(mesh.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
    }

    private fun drawLines(mesh: GlMesh) {
        GLES30.glBindVertexArray(mesh.vao)
        GLES30.glDrawElements(GLES30.GL_LINES, mesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
    }
}
