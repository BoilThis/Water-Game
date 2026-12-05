package com.example.engine.gl

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.engine.model.ActiveDomain
import com.example.engine.model.ArchipelagoDef
import com.example.engine.model.CraftId
import com.example.engine.model.GateKind
import com.example.engine.model.PropKind
import com.example.engine.model.RaceGateDef
import com.example.engine.model.SimulationParams
import com.example.engine.model.VesselType
import com.example.engine.physics.BuoyantBody
import com.example.engine.racing.RaceDirector
import com.example.engine.racing.RacerEntity
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Renders non-boat tri-domain racers (4x4 ATV, Articulated 3D Foot Racer + Wing-Chute,
 * Airborne Seaplanes) and all 3D race-course sightlines (Gate Beacon Spires, Next-Turn
 * Directional Chevrons, Hot-Swap Transition Arches, Sky Pylon Rings, Summit Target Flags,
 * and floating Slalom Buoys).
 */
internal class RaceWorldRenderer(
    private val state: RendererState,
    private val director: RaceDirector
) {
    private val dummySeaplaneBody = BuoyantBody(
        id = -10, kind = PropKind.BOAT, x = 0f, y = 0f, z = 0f,
        radius = 3.2f, halfLength = 3.3f, halfWidth = 1.6f, buoyancyOffset = 0.25f,
        vesselType = VesselType.SEAPLANE
    )

    /**
     * Draws non-boat racers in the Sun Shadow pass so ATVs, Runners, and low Seaplanes cast real shadows.
     */
    fun drawRacersShadowPass(locModel: Int) {
        val vMeshes = state.vesselMeshes ?: return
        val sphere = state.sphereMesh ?: return
        val cyl = state.cylinderMesh ?: return

        for (r in director.racers) {
            if (r.domain == ActiveDomain.BOAT || r.domain == ActiveDomain.SEAPLANE_WATER) continue
            buildRacerMatrix(r, state.modelMatrix)
            drawNonBoatRacerOpaque(r, vMeshes, sphere, cyl, locModel, -1, -1, -1, hideLocalBody = false)
        }
    }

    /**
     * Draws non-boat racers (ATV, On-Foot/Swimming/Wing-Chute, Airborne Seaplane) in the main opaque solid pass.
     */
    fun drawNonBoatRacersOpaque(
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        isFirstPerson: Boolean = false
    ) {
        val vMeshes = state.vesselMeshes ?: return
        val sphere = state.sphereMesh ?: return
        val cyl = state.cylinderMesh ?: return

        for (r in director.racers) {
            if (r.domain == ActiveDomain.BOAT || r.domain == ActiveDomain.SEAPLANE_WATER) continue
            buildRacerMatrix(r, state.modelMatrix)
            drawNonBoatRacerOpaque(
                r, vMeshes, sphere, cyl, locModel, locColor, locAccent, locPattern,
                hideLocalBody = isFirstPerson && r.isPlayer
            )
        }
    }

    /**
     * Draws glass canopies & spinning propeller blur discs for airborne seaplanes.
     */
    fun drawAirborneSeaplaneGlass(
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int
    ) {
        val vMeshes = state.vesselMeshes ?: return
        for (r in director.racers) {
            if (r.domain != ActiveDomain.SEAPLANE_AIR) continue
            buildRacerMatrix(r, state.modelMatrix)
            VesselRenderer.drawBoatGlass(
                body = dummySeaplaneBody,
                meshes = vMeshes,
                modelMatrix = state.modelMatrix,
                tempMatrix = state.tempMatrix,
                locModel = locModel,
                locColor = locColor,
                locAccent = locAccent,
                locPattern = locPattern,
                seaplaneThrottle = r.airThrottle
            )
        }
    }

    private val projIn = FloatArray(4)
    private val projOut = FloatArray(4)

    /**
     * Draws weathered jungle trail boundary stakes along island race paths, the single active
     * next waypoint (removing all other waypoints from view), a towering 145m sky beacon with
     * ascending pulse rings, and a 3D directional arrow hovering above the player's vehicle.
     * Also projects the active waypoint into screen space for the HUD Screen-Edge Marker.
     */
    fun drawRaceGatesAndSightlines(
        sunDir: FloatArray,
        stormFactor: Float,
        params: SimulationParams,
        viewProj: FloatArray,
        camPos: FloatArray
    ) {
        if (director.isTitleBackdrop || director.isGarageShowcase) return
        val vMeshes = state.vesselMeshes ?: return
        val buoyMesh = state.buoyMesh ?: return
        val solidProg = state.solidProg
        if (solidProg == 0) return

        GLES30.glUseProgram(solidProg)
        GLES30.glUniformMatrix4fv(state.uLoc(solidProg, "uViewProj"), 1, false, viewProj, 0)
        GLES30.glUniform3fv(state.uLoc(solidProg, "uCamPos"), 1, camPos, 0)
        GLES30.glUniform3fv(state.uLoc(solidProg, "uSunDir"), 1, sunDir, 0)
        GLES30.glUniform1f(state.uLoc(solidProg, "uTime"), state.simTime)
        GLES30.glUniform1f(state.uLoc(solidProg, "uStormFactor"), stormFactor)
        GLES30.glUniform1i(state.uLoc(solidProg, "uClipMode"), 0)
        GLES30.glUniform1i(state.uLoc(solidProg, "uCameraUnderwater"), if (state.camera.isUnderwater) 1 else 0)
        GLES30.glUniform1f(state.uLoc(solidProg, "uCausticIntensity"), params.causticIntensity)
        GLES30.glUniform1f(state.uLoc(solidProg, "uWaterClarity"), params.waterClarity)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, state.fftNormTex0)
        GLES30.glUniform1i(state.uLoc(solidProg, "uNormTex0"), 0)
        GLES30.glUniform1f(state.uLoc(solidProg, "uTileL0"), state.waterSurface.fftSpectrum.tileL0)
        state.bindCloudAtmosphereUniforms(solidProg, params, cloudTexUnit = 1, includeShadowToggle = false, includeWind = true, includeCoverage = true)
        state.bindSunShadowUniforms(solidProg, shadowTexUnit = 2)
        state.bindSolidWetnessTextures(solidProg, params)

        val locModel = state.uLoc(solidProg, "uModel")
        val locColor = state.uLoc(solidProg, "uColor")
        val locAccent = state.uLoc(solidProg, "uAccentColor")
        val locPattern = state.uLoc(solidProg, "uPatternType")

        // 0. Draw weathered jungle trail stakes along island dirt tracks (visible in Land, Mixed & Free Cruise)
        val stakes = director.activeTrail.stakes
        if (stakes.isNotEmpty()) {
            GLES30.glBindVertexArray(vMeshes.trailStake.vao)
            for (st in stakes) {
                val sd = hypot(st.x - camPos[0], st.z - camPos[2])
                if (sd > 260f) continue
                Matrix.setIdentityM(state.modelMatrix, 0)
                Matrix.translateM(state.modelMatrix, 0, st.x, st.y, st.z)
                Matrix.rotateM(state.modelMatrix, 0, st.yawDeg, 0f, 1f, 0f)
                GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
                if (st.isAccentCorner) {
                    GLES30.glUniform4f(locColor, 0.96f, 0.44f, 0.12f, 1f)
                    GLES30.glUniform3f(locAccent, 0.98f, 0.96f, 0.88f)
                } else {
                    GLES30.glUniform4f(locColor, 0.34f, 0.24f, 0.15f, 1f)
                    GLES30.glUniform3f(locAccent, 0.92f, 0.72f, 0.18f)
                }
                GLES30.glUniform1i(locPattern, 0)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, vMeshes.trailStake.indexCount, GLES30.GL_UNSIGNED_INT, 0)
            }
        }

        val event = director.activeEvent
        val player = director.player()
        if (event == null || player == null || event.gates.isEmpty()) {
            director.updateActiveGateProjection(0.5f, 0.5f, onScreen = false, inFront = true)
            GLES30.glBindVertexArray(0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            return
        }

        // SINGLE-WAYPOINT FOCUS: Render ONLY the active next gate — remove all other gates from view!
        val gateCount = event.gates.size
        val activeIdx = player.currentGateIndex % gateCount
        val g = event.gates[activeIdx]
        val nextGate = event.gates[(activeIdx + 1) % gateCount]
        val headingDeg = Math.toDegrees(atan2((nextGate.x - g.x).toDouble(), (nextGate.z - g.z).toDouble())).toFloat()
        val groundY = max(ArchipelagoDef.evalTerrainHeight(g.x, g.z), 0f)
        val pulse = 0.84f + 0.16f * sin(state.simTime * 5.6f)
        val (r, gr, b) = gateColor(g.kind)

        // Compute authoritative 3D target point for sky beacon, 3D roof arrow, and HUD screen projection
        val targetY = when (g.kind) {
            GateKind.SKY_PYLON_RING -> max(g.targetAltitude, groundY + 5f)
            GateKind.SUMMIT_FLAG -> groundY + 6.5f
            GateKind.LAND_CHECKPOINT -> groundY + 3.2f
            GateKind.WATER_SLALOM -> state.waterSurface.sampleWater(g.x, g.z, state.simTime, params).height + 3.0f
            else -> groundY + 4.5f
        }

        // Project active waypoint into normalized [0..1] screen coordinates for the Screen-Edge HUD Marker
        projIn[0] = g.x
        projIn[1] = targetY
        projIn[2] = g.z
        projIn[3] = 1f
        Matrix.multiplyMV(projOut, 0, viewProj, 0, projIn, 0)
        val clipW = projOut[3]
        val inFront = clipW > 0.05f
        val safeW = if (kotlin.math.abs(clipW) < 0.001f) 0.001f else kotlin.math.abs(clipW)
        val ndcX = (projOut[0] / safeW) * (if (inFront) 1f else -1f)
        val ndcY = (projOut[1] / safeW) * (if (inFront) 1f else -1f)
        val screenX = (ndcX * 0.5f + 0.5f).coerceIn(-2f, 3f)
        val screenY = (0.5f - ndcY * 0.5f).coerceIn(-2f, 3f)
        val onScreen = inFront && screenX in 0.08f..0.92f && screenY in 0.10f..0.88f
        director.updateActiveGateProjection(screenX, screenY, onScreen, inFront)

        // 1. Draw physical gate props for ONLY the single active waypoint
        when (g.kind) {
            GateKind.WATER_SLALOM -> {
                val waveY = state.waterSurface.sampleWater(g.x, g.z, state.simTime, params).height
                val halfSpan = (g.radius * 0.72f).coerceIn(7.5f, 13.5f)
                val yawRad = Math.toRadians(headingDeg.toDouble()).toFloat()
                val rx = cos(yawRad) * halfSpan
                val rz = -sin(yawRad) * halfSpan
                drawSlalomBuoy(buoyMesh, g.x - rx, waveY + 0.22f, g.z - rz, 0.98f, 0.20f, 0.18f, locModel, locColor, locAccent, locPattern)
                drawSlalomBuoy(buoyMesh, g.x + rx, waveY + 0.22f, g.z + rz, 0.12f, 0.96f, 0.58f, locModel, locColor, locAccent, locPattern)
            }
            GateKind.LAND_CHECKPOINT -> {
                val yawRad = Math.toRadians(headingDeg.toDouble()).toFloat()
                val rx = cos(yawRad) * 6.0f
                val rz = -sin(yawRad) * 6.0f
                val ly = ArchipelagoDef.evalTerrainHeight(g.x - rx, g.z - rz)
                val ry = ArchipelagoDef.evalTerrainHeight(g.x + rx, g.z + rz)
                drawSlalomBuoy(buoyMesh, g.x - rx, ly + 0.42f, g.z - rz, 1.0f, 0.72f, 0.14f, locModel, locColor, locAccent, locPattern)
                drawSlalomBuoy(buoyMesh, g.x + rx, ry + 0.42f, g.z + rz, 1.0f, 0.72f, 0.14f, locModel, locColor, locAccent, locPattern)
            }
            GateKind.SUMMIT_FLAG -> {
                Matrix.setIdentityM(state.modelMatrix, 0)
                Matrix.translateM(state.modelMatrix, 0, g.x, groundY, g.z)
                Matrix.rotateM(state.modelMatrix, 0, headingDeg + sin(state.simTime * 3.5f) * 6f, 0f, 1f, 0f)
                GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
                GLES30.glUniform4f(locColor, 1.0f, 0.78f, 0.14f, 1f)
                GLES30.glUniform3f(locAccent, 1.0f, 0.96f, 0.80f)
                GLES30.glUniform1i(locPattern, 17)
                GLES30.glBindVertexArray(vMeshes.summitFlag.vao)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, vMeshes.summitFlag.indexCount, GLES30.GL_UNSIGNED_INT, 0)
            }
            GateKind.HOTSWAP_TO_BOAT, GateKind.HOTSWAP_TO_FOOT, GateKind.HOTSWAP_TO_ATV, GateKind.HOTSWAP_TO_SEAPLANE -> {
                Matrix.setIdentityM(state.modelMatrix, 0)
                Matrix.translateM(state.modelMatrix, 0, g.x, groundY - 0.3f, g.z)
                Matrix.rotateM(state.modelMatrix, 0, headingDeg, 0f, 1f, 0f)
                GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
                GLES30.glUniform4f(locColor, r * pulse, gr * pulse, b * pulse, 1f)
                GLES30.glUniform3f(locAccent, 1f, 1f, 1f)
                GLES30.glUniform1i(locPattern, 17)
                GLES30.glBindVertexArray(vMeshes.transitionArch.vao)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, vMeshes.transitionArch.indexCount, GLES30.GL_UNSIGNED_INT, 0)
            }
            GateKind.SKY_PYLON_RING -> {
                val ringScale = (g.radius * 0.62f).coerceIn(8.5f, 14.5f)
                Matrix.setIdentityM(state.modelMatrix, 0)
                Matrix.translateM(state.modelMatrix, 0, g.x, targetY, g.z)
                Matrix.rotateM(state.modelMatrix, 0, headingDeg, 0f, 1f, 0f)
                Matrix.scaleM(state.modelMatrix, 0, ringScale, ringScale, ringScale)
                GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
                GLES30.glUniform4f(locColor, 0.16f * pulse, 0.96f * pulse, 1.0f * pulse, 0.96f)
                GLES30.glUniform3f(locAccent, 1f, 1f, 1f)
                GLES30.glUniform1i(locPattern, 17)
                GLES30.glBindVertexArray(vMeshes.skyPylonRing.vao)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, vMeshes.skyPylonRing.indexCount, GLES30.GL_UNSIGNED_INT, 0)
            }
        }

        // 2. Towering 145m Sky Beacon + Animated Ascending Pulse Rings + Gate Turn Chevron
        GLES30.glDepthMask(false)
        val baseY = when (g.kind) {
            GateKind.SKY_PYLON_RING -> (targetY - 14f).coerceAtLeast(groundY)
            else -> groundY
        }

        // Tall outer translucent sky light beam (visible over islands from 1.6 km away!)
        val distToGate = hypot(g.x - camPos[0], g.z - camPos[2])
        val farWidthBoost = (1.0f + distToGate * 0.0055f).coerceIn(1.0f, 3.6f)
        Matrix.setIdentityM(state.modelMatrix, 0)
        Matrix.translateM(state.modelMatrix, 0, g.x, baseY, g.z)
        Matrix.scaleM(state.modelMatrix, 0, 1.55f * farWidthBoost, 10.4f, 1.55f * farWidthBoost)
        GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
        GLES30.glUniform4f(locColor, r, gr, b, 0.44f * pulse)
        GLES30.glUniform3f(locAccent, 1f, 1f, 1f)
        GLES30.glUniform1i(locPattern, 17)
        GLES30.glBindVertexArray(vMeshes.beaconSpire.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, vMeshes.beaconSpire.indexCount, GLES30.GL_UNSIGNED_INT, 0)

        // Bright dense inner energy core beam
        Matrix.setIdentityM(state.modelMatrix, 0)
        Matrix.translateM(state.modelMatrix, 0, g.x, baseY, g.z)
        Matrix.scaleM(state.modelMatrix, 0, 0.65f * farWidthBoost, 11.2f, 0.65f * farWidthBoost)
        GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
        GLES30.glUniform4f(locColor, 0.92f, 0.99f, 1.0f, 0.72f * pulse)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, vMeshes.beaconSpire.indexCount, GLES30.GL_UNSIGNED_INT, 0)

        // 2 animated rising horizontal pulse rings climbing up the sky beacon
        GLES30.glBindVertexArray(vMeshes.skyPylonRing.vao)
        for (ringIdx in 0 until 2) {
            val phase = ((state.simTime * 0.55f + ringIdx * 0.5f) % 1.0f)
            val ringH = baseY + 3.0f + phase * 62.0f
            val ringRad = (2.8f + phase * 4.5f) * farWidthBoost.coerceAtMost(2.2f)
            val ringAlpha = (1f - phase) * 0.65f
            Matrix.setIdentityM(state.modelMatrix, 0)
            Matrix.translateM(state.modelMatrix, 0, g.x, ringH, g.z)
            Matrix.rotateM(state.modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(state.modelMatrix, 0, ringRad, ringRad, ringRad * 0.55f)
            GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
            GLES30.glUniform4f(locColor, r, gr, b, ringAlpha)
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, vMeshes.skyPylonRing.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        }

        // Bold Floating Next-Turn Chevron above the single active gate
        val chevronYawDeg = Math.toDegrees(atan2((nextGate.x - g.x).toDouble(), (nextGate.z - g.z).toDouble())).toFloat()
        val bob = sin(state.simTime * 4.6f) * 0.65f
        val chevY = when (g.kind) {
            GateKind.SKY_PYLON_RING -> targetY + 14.5f + bob
            else -> baseY + 13.5f + bob
        }
        Matrix.setIdentityM(state.modelMatrix, 0)
        Matrix.translateM(state.modelMatrix, 0, g.x, chevY, g.z)
        Matrix.rotateM(state.modelMatrix, 0, chevronYawDeg, 0f, 1f, 0f)
        val chevScale = (1.45f * farWidthBoost.coerceAtMost(2.1f))
        Matrix.scaleM(state.modelMatrix, 0, chevScale, chevScale, chevScale)
        GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
        GLES30.glUniform4f(locColor, 1.0f, 0.92f, 0.20f, 0.94f)
        GLES30.glUniform1i(locPattern, 17)
        GLES30.glBindVertexArray(vMeshes.turnChevron.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, vMeshes.turnChevron.indexCount, GLES30.GL_UNSIGNED_INT, 0)

        // 3. 3D Overhead / Roof Vehicle Directional Arrow hovering smoothly above the player
        GLES30.glDepthMask(true)
        drawPlayerRoofWaypointArrow(
            player = player,
            gateX = g.x,
            gateY = targetY,
            gateZ = g.z,
            gateR = r,
            gateG = gr,
            gateB = b,
            isFirstPerson = state.camera.viewMode == com.example.engine.model.CameraViewMode.CAPTAIN_FPV,
            arrowMesh = vMeshes.roofWaypointArrow,
            locModel = locModel,
            locColor = locColor,
            locAccent = locAccent,
            locPattern = locPattern
        )

        GLES30.glBindVertexArray(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    /**
     * Renders a crisp, floating 3D directional arrow directly above the player's vehicle/character
     * (or tucked cleanly near the upper forward view in 1st-person cockpit mode) continuously
     * aiming in 3D yaw + pitch toward the active next waypoint.
     */
    private fun drawPlayerRoofWaypointArrow(
        player: RacerEntity,
        gateX: Float,
        gateY: Float,
        gateZ: Float,
        gateR: Float,
        gateG: Float,
        gateB: Float,
        isFirstPerson: Boolean,
        arrowMesh: GlMesh,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int
    ) {
        val hoverOffsetY = when (player.domain) {
            ActiveDomain.SEAPLANE_AIR, ActiveDomain.SEAPLANE_WATER -> 3.85f
            ActiveDomain.BOAT -> 2.85f
            ActiveDomain.ISLAND_ATV -> 2.65f
            ActiveDomain.WING_CHUTE -> 3.60f
            ActiveDomain.ON_FOOT -> if (player.isSwimming) 1.85f else 2.65f
        }
        val bobY = sin(state.simTime * 5.2f) * 0.14f

        val ax: Float
        val ay: Float
        val az: Float
        val arrowScale: Float
        if (isFirstPerson) {
            // In 1st-person cockpit/handlebar view, place a compact floating holographic 3D pointer
            // smoothly in front & slightly above eye line so it never blocks the horizon or gauges
            val sinY = sin(player.yaw)
            val cosY = cos(player.yaw)
            val fwdDist = when (player.domain) {
                ActiveDomain.SEAPLANE_AIR, ActiveDomain.SEAPLANE_WATER -> 3.8f
                ActiveDomain.BOAT -> 3.2f
                else -> 2.4f
            }
            val eyeBoost = when (player.domain) {
                ActiveDomain.SEAPLANE_AIR, ActiveDomain.SEAPLANE_WATER -> 2.25f
                ActiveDomain.BOAT -> 1.85f
                ActiveDomain.ISLAND_ATV -> 1.72f
                else -> if (player.isSwimming) 1.05f else 1.98f
            }
            ax = player.x + sinY * fwdDist
            ay = player.y + eyeBoost + bobY * 0.35f
            az = player.z + cosY * fwdDist
            arrowScale = 0.42f
        } else {
            ax = player.x
            ay = player.y + hoverOffsetY + bobY
            az = player.z
            arrowScale = when (player.domain) {
                ActiveDomain.SEAPLANE_AIR, ActiveDomain.SEAPLANE_WATER -> 1.38f
                ActiveDomain.BOAT -> 1.12f
                ActiveDomain.ISLAND_ATV -> 0.95f
                else -> 0.80f
            }
        }

        val dx = gateX - ax
        val dy = gateY - ay
        val dz = gateZ - az
        val horizDist = hypot(dx, dz).coerceAtLeast(0.01f)
        val aimYawDeg = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
        val aimPitchDeg = Math.toDegrees(atan2(dy.toDouble(), horizDist.toDouble())).toFloat().coerceIn(-42f, 42f)

        // Shift hue toward urgent bright amber/coral when pointing far off the player's current heading
        var headingDiff = atan2(dx, dz) - player.yaw
        while (headingDiff > Math.PI) headingDiff -= (2.0 * Math.PI).toFloat()
        while (headingDiff < -Math.PI) headingDiff += (2.0 * Math.PI).toFloat()
        val offCourse = ((kotlin.math.abs(headingDiff) - 0.65f) / 1.15f).coerceIn(0f, 1f)
        val pulse = 0.85f + 0.15f * sin(state.simTime * (6.0f + offCourse * 5.0f))

        val colR = (gateR * (1f - offCourse) + 1.0f * offCourse) * pulse
        val colG = (gateG * (1f - offCourse) + 0.46f * offCourse) * pulse
        val colB = (gateB * (1f - offCourse) + 0.12f * offCourse) * pulse

        Matrix.setIdentityM(state.modelMatrix, 0)
        Matrix.translateM(state.modelMatrix, 0, ax, ay, az)
        Matrix.rotateM(state.modelMatrix, 0, aimYawDeg, 0f, 1f, 0f)
        Matrix.rotateM(state.modelMatrix, 0, -aimPitchDeg, 1f, 0f, 0f)
        Matrix.scaleM(state.modelMatrix, 0, arrowScale, arrowScale, arrowScale)
        GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
        GLES30.glUniform4f(locColor, colR, colG, colB, 0.94f)
        GLES30.glUniform3f(locAccent, 1f, 1f, 1f)
        GLES30.glUniform1i(locPattern, 17)
        GLES30.glBindVertexArray(arrowMesh.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, arrowMesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
    }

    private fun drawSlalomBuoy(
        buoyMesh: GlMesh,
        x: Float,
        y: Float,
        z: Float,
        r: Float,
        g: Float,
        b: Float,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int
    ) {
        Matrix.setIdentityM(state.modelMatrix, 0)
        Matrix.translateM(state.modelMatrix, 0, x, y, z)
        Matrix.scaleM(state.modelMatrix, 0, 1.55f, 1.85f, 1.55f)
        GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
        GLES30.glUniform4f(locColor, r, g, b, 1f)
        GLES30.glUniform3f(locAccent, 0.98f, 0.98f, 1.0f)
        GLES30.glUniform1i(locPattern, 1)
        GLES30.glBindVertexArray(buoyMesh.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, buoyMesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
    }

    private fun gateColor(kind: GateKind): Triple<Float, Float, Float> = when (kind) {
        GateKind.WATER_SLALOM -> Triple(0.08f, 0.92f, 1.0f)
        GateKind.LAND_CHECKPOINT -> Triple(1.0f, 0.72f, 0.16f)
        GateKind.SUMMIT_FLAG -> Triple(1.0f, 0.84f, 0.14f)
        GateKind.SKY_PYLON_RING -> Triple(0.28f, 0.86f, 1.0f)
        GateKind.HOTSWAP_TO_BOAT -> Triple(0.10f, 0.88f, 1.0f)
        GateKind.HOTSWAP_TO_FOOT -> Triple(1.0f, 0.56f, 0.14f)
        GateKind.HOTSWAP_TO_ATV -> Triple(0.98f, 0.70f, 0.12f)
        GateKind.HOTSWAP_TO_SEAPLANE -> Triple(0.20f, 0.96f, 0.62f)
    }

    private fun buildRacerMatrix(r: RacerEntity, out: FloatArray) {
        Matrix.setIdentityM(out, 0)
        Matrix.translateM(out, 0, r.x, r.y, r.z)
        Matrix.rotateM(out, 0, Math.toDegrees(r.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(out, 0, Math.toDegrees(-r.pitch.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(out, 0, Math.toDegrees(r.roll.toDouble()).toFloat(), 0f, 0f, 1f)
    }

    private fun drawNonBoatRacerOpaque(
        r: RacerEntity,
        vMeshes: VesselMeshBundle,
        sphere: GlMesh,
        cyl: GlMesh,
        locModel: Int,
        locColor: Int,
        locAccent: Int,
        locPattern: Int,
        hideLocalBody: Boolean
    ) {
        when (r.domain) {
            ActiveDomain.ISLAND_ATV -> {
                VesselRenderer.drawAtvOpaque(
                    meshes = vMeshes,
                    sphereMesh = sphere,
                    modelMatrix = state.modelMatrix,
                    tempMatrix = state.tempMatrix,
                    locModel = locModel,
                    locColor = locColor,
                    locAccent = locAccent,
                    locPattern = locPattern,
                    liveryIndex = r.liveryIndex,
                    wheelSpinDeg = r.wheelSpinDeg,
                    steerDeg = r.steerVisualDeg,
                    wheelOffsetY = r.wheelOffsetY,
                    isProSpec = r.landCraft == CraftId.ATV_PRO,
                    hideLocalRider = hideLocalBody
                )
            }
            ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE -> {
                val speedNorm = (r.horizSpeedMps() / 14f).coerceIn(0f, 1f)
                VesselRenderer.drawFootRunnerOpaque(
                    meshes = vMeshes,
                    modelMatrix = state.modelMatrix,
                    locModel = locModel,
                    locColor = locColor,
                    locAccent = locAccent,
                    locPattern = locPattern,
                    liveryIndex = r.liveryIndex,
                    stridePhase = r.stridePhase,
                    speedNorm = speedNorm,
                    wingChuteDeployed = r.wingChuteDeployed || r.domain == ActiveDomain.WING_CHUTE,
                    swimBlend = r.swimBlend,
                    swimPhase = r.swimPhase,
                    hideLocalBody = hideLocalBody
                )
            }
            ActiveDomain.SEAPLANE_AIR -> {
                VesselRenderer.drawBoatOpaque(
                    body = dummySeaplaneBody,
                    meshes = vMeshes,
                    sphereMesh = sphere,
                    cylinderMesh = cyl,
                    modelMatrix = state.modelMatrix,
                    tempMatrix = state.tempMatrix,
                    locModel = locModel,
                    locColor = locColor,
                    locAccent = locAccent,
                    locPattern = locPattern,
                    liveryIndex = r.liveryIndex,
                    simTime = state.simTime,
                    hideLocalRider = hideLocalBody,
                    seaplaneThrottle = r.airThrottle,
                    seaplanePitchInput = r.stickPitchSmoothed,
                    seaplaneRollInput = r.stickRollSmoothed
                )
            }
            else -> Unit
        }
    }
}
