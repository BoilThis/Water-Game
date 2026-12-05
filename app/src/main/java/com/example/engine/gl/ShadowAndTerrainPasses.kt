package com.example.engine.gl

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.engine.model.ArchipelagoDef
import com.example.engine.model.CameraViewMode
import com.example.engine.model.IslandTrailPath
import com.example.engine.model.PropKind
import com.example.engine.model.SimulationMode
import com.example.engine.model.SimulationParams
import com.example.engine.physics.BuoyancySolver
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

internal class ShadowAndTerrainPasses(
    private val state: RendererState
) {

    private val terrainFrustum = FrustumCuller()

    private val shadowRocksY: FloatArray by lazy {
        FloatArray(CovePlacements.coveRocks.size) { i ->
            val r = CovePlacements.coveRocks[i]
            state.waterSurface.getSeabedHeight(r.x, r.z, SimulationMode.COASTAL_SHORE)
        }
    }

    private val shadowPalmsY: FloatArray by lazy {
        FloatArray(CovePlacements.covePalms.size) { i ->
            val p = CovePlacements.covePalms[i]
            state.waterSurface.getSeabedHeight(p.x, p.z, SimulationMode.COASTAL_SHORE)
        }
    }

    /**
     * Pass 0: Real-time directional sun shadow depth map covering the tropical island cliffs,
     * wind-swaying coconut palms, weathered timber pier, headland boulders, and buoyant vessels.
     * Uses texel-snapped orthographic light-space framing to prevent shadow-edge swimming.
     */
    fun drawSunShadowPass(
        sunDir: FloatArray,
        params: SimulationParams,
        anchorX: Float? = null,
        anchorZ: Float? = null,
        raceRenderer: RaceWorldRenderer? = null
    ) {
        val tier = state.governor.effectiveTier
        if (!params.dynamicShadowsEnabled || !state.targets.shadowReady || state.shadowProg == 0 || sunDir[1] <= 0.06f) {
            state.hasActiveSunShadow = false
            return
        }
        // Amortize sun shadow map updates on Performance/Balanced tiers (reuse previous shadow map on intermediate frames)
        if (state.hasActiveSunShadow && (state.renderFrameIndex - state.lastShadowFrame) < tier.shadowUpdateStride) {
            return
        }
        state.lastShadowFrame = state.renderFrameIndex

        // Clamp shadow ray elevation gently near sunset so depth precision remains crisp
        val clampedY = sunDir[1].coerceAtLeast(0.24f)
        val dirLen = sqrt(sunDir[0] * sunDir[0] + clampedY * clampedY + sunDir[2] * sunDir[2]).coerceAtLeast(1e-4f)
        val sx = sunDir[0] / dirLen
        val sy = clampedY / dirLen
        val sz = sunDir[2] / dirLen

        val anchorBoat = state.buoyancy.primaryBoat()
        val isSkyFly = params.cameraViewMode == CameraViewMode.SKY_FLY
        val halfExtent = computeShadowHalfExtent(isSkyFly, state.camera.camPos[1])
        val cullRadius = halfExtent + 18f
        val centerX: Float
        val centerZ: Float
        if (anchorX != null && anchorZ != null) {
            centerX = anchorX
            centerZ = anchorZ
        } else if (isSkyFly) {
            val lookY = state.camera.skyLookForward[1]
            val tGround = if (lookY < -0.10f) (-state.camera.camPos[1] / lookY).coerceIn(3.5f, 70f) else 22f
            centerX = (state.camera.camPos[0] + state.camera.skyLookForward[0] * tGround).coerceIn(-780f, 780f)
            centerZ = (state.camera.camPos[2] + state.camera.skyLookForward[2] * tGround).coerceIn(-780f, 780f)
        } else if (anchorBoat != null) {
            centerX = anchorBoat.x
            centerZ = anchorBoat.z
        } else {
            centerX = state.camera.camPos[0]
            centerZ = state.camera.camPos[2]
        }

        // Light view matrix anchored at origin with texel-snapped orthographic bounds
        val upX = if (abs(sy) > 0.96f) 0f else 0f
        val upY = if (abs(sy) > 0.96f) 0f else 1f
        val upZ = if (abs(sy) > 0.96f) 1f else 0f
        Matrix.setLookAtM(state.lightViewMatrix, 0, sx * 90f, sy * 90f, sz * 90f, 0f, 0f, 0f, upX, upY, upZ)

        state.lightCenterVec[0] = centerX
        state.lightCenterVec[1] = 0f
        state.lightCenterVec[2] = centerZ
        state.lightCenterVec[3] = 1f
        Matrix.multiplyMV(state.lightCenterVec, 0, state.lightViewMatrix, 0, state.lightCenterVec, 0)

        val texelWorld = (halfExtent * 2f) / state.targets.shadowSize.coerceAtLeast(256)
        val snapX = floor(state.lightCenterVec[0] / texelWorld) * texelWorld
        val snapY = floor(state.lightCenterVec[1] / texelWorld) * texelWorld
        Matrix.orthoM(
            state.lightProjMatrix, 0,
            snapX - halfExtent, snapX + halfExtent,
            snapY - halfExtent, snapY + halfExtent,
            10f, 220f
        )
        Matrix.multiplyMM(state.lightViewProjMatrix, 0, state.lightProjMatrix, 0, state.lightViewMatrix, 0)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, state.targets.shadowFbo)
        GLES30.glViewport(0, 0, state.targets.shadowSize, state.targets.shadowSize)
        GLES30.glColorMask(false, false, false, false)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(2.1f, 4.0f)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)

        // 1. Static & rigid shadow casters (Island seabed/cliffs, pier, headland rocks, boats & buoys)
        val shadowProg = state.shadowProg
        GLES30.glUseProgram(shadowProg)
        GLES30.glUniformMatrix4fv(state.uLoc(shadowProg, "uLightViewProj"), 1, false, state.lightViewProjMatrix, 0)
        val locModel = state.uLoc(shadowProg, "uModel")

        if (params.mode == SimulationMode.COASTAL_SHORE) {
            Matrix.setIdentityM(state.modelMatrix, 0)
            GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
            for (isl in ArchipelagoDef.islands) {
                val mesh = state.islandMeshes[isl.index] ?: continue
                if (abs(isl.centerX - centerX) > isl.boundRadius + cullRadius ||
                    abs(isl.centerZ - centerZ) > isl.boundRadius + cullRadius
                ) continue
                GLES30.glBindVertexArray(mesh.vao)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
            }
            if (abs(ArchipelagoProps.PIER_CENTER_X - centerX) < cullRadius + 24f &&
                abs(-10f - centerZ) < cullRadius + 24f
            ) {
                state.pierMeshes?.let { pier ->
                    Matrix.setIdentityM(state.modelMatrix, 0)
                    GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
                    GLES30.glBindVertexArray(pier.deckMesh.vao)
                    GLES30.glDrawElements(GLES30.GL_TRIANGLES, pier.deckMesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
                    GLES30.glBindVertexArray(pier.pilingMesh.vao)
                    GLES30.glDrawElements(GLES30.GL_TRIANGLES, pier.pilingMesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
                }
            }
            state.coastalRockMesh?.let { rock ->
                if (state.shadowInstancedProg != 0 && state.sceneryInstanceVbo != 0) {
                    var count = 0
                    val maxInst = state.maxSceneryInstances
                    val data = state.sceneryInstanceData
                    for (i in CovePlacements.coveRocks.indices) {
                        if (count >= maxInst) break
                        val r = CovePlacements.coveRocks[i]
                        if (abs(r.x - centerX) > cullRadius || abs(r.z - centerZ) > cullRadius) continue
                        val gy = shadowRocksY[i]
                        val off = count * 8
                        data[off] = r.x
                        data[off + 1] = gy + r.sy * 0.22f
                        data[off + 2] = r.z
                        data[off + 3] = r.sx
                        data[off + 4] = (r.yawDeg * (Math.PI / 180.0)).toFloat()
                        data[off + 5] = r.sy
                        data[off + 6] = r.sz
                        data[off + 7] = 0f
                        count++
                    }
                    if (count > 0) {
                        state.uploadSceneryInstances(count)
                        GLES30.glUseProgram(state.shadowInstancedProg)
                        GLES30.glUniformMatrix4fv(state.uLoc(state.shadowInstancedProg, "uLightViewProj"), 1, false, state.lightViewProjMatrix, 0)
                        GLES30.glBindVertexArray(rock.vao)
                        GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, rock.indexCount, GLES30.GL_UNSIGNED_INT, 0, count)
                        GLES30.glUseProgram(shadowProg)
                        GLES30.glUniformMatrix4fv(state.uLoc(shadowProg, "uLightViewProj"), 1, false, state.lightViewProjMatrix, 0)
                    }
                } else {
                    GLES30.glBindVertexArray(rock.vao)
                    for (i in CovePlacements.coveRocks.indices) {
                        val r = CovePlacements.coveRocks[i]
                        if (abs(r.x - centerX) > cullRadius || abs(r.z - centerZ) > cullRadius) continue
                        val gy = shadowRocksY[i]
                        Matrix.setIdentityM(state.modelMatrix, 0)
                        Matrix.translateM(state.modelMatrix, 0, r.x, gy + r.sy * 0.22f, r.z)
                        Matrix.rotateM(state.modelMatrix, 0, r.yawDeg, 0f, 1f, 0f)
                        Matrix.scaleM(state.modelMatrix, 0, r.sx, r.sy, r.sz)
                        GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
                        GLES30.glDrawElements(GLES30.GL_TRIANGLES, rock.indexCount, GLES30.GL_UNSIGNED_INT, 0)
                    }
                }
            }
        }

        // Floating boats, buoys & crates cast crisp sun shadows onto the water and seabed caustics
        for (body in state.buoyancy.bodies) {
            Matrix.setIdentityM(state.modelMatrix, 0)
            Matrix.translateM(state.modelMatrix, 0, body.x, body.y, body.z)
            Matrix.rotateM(state.modelMatrix, 0, Math.toDegrees(body.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(state.modelMatrix, 0, Math.toDegrees(-body.pitch.toDouble()).toFloat(), 1f, 0f, 0f)
            Matrix.rotateM(state.modelMatrix, 0, Math.toDegrees(body.roll.toDouble()).toFloat(), 0f, 0f, 1f)
            when (body.kind) {
                PropKind.BUOY -> {
                    val mesh = state.buoyMesh ?: continue
                    GLES30.glUniformMatrix4fv(locModel, 1, false, state.modelMatrix, 0)
                    GLES30.glBindVertexArray(mesh.vao)
                    GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
                }
                PropKind.CRATE -> {
                    val mesh = state.cubeMesh ?: continue
                    Matrix.scaleM(state.tempMatrix, 0, state.modelMatrix, 0, 1.15f, 0.95f, 1.15f)
                    GLES30.glUniformMatrix4fv(locModel, 1, false, state.tempMatrix, 0)
                    GLES30.glBindVertexArray(mesh.vao)
                    GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
                }
                PropKind.BOAT -> {
                    val vMeshes = state.vesselMeshes ?: continue
                    val cyl = state.cylinderMesh ?: continue
                    val sphere = state.sphereMesh ?: continue
                    VesselRenderer.drawBoatOpaque(
                        body = body,
                        meshes = vMeshes,
                        sphereMesh = sphere,
                        cylinderMesh = cyl,
                        modelMatrix = state.modelMatrix,
                        tempMatrix = state.tempMatrix,
                        locModel = locModel,
                        locColor = -1,
                        locAccent = -1,
                        locPattern = -1,
                        liveryIndex = body.liveryIndex,
                        simTime = state.simTime
                    )
                }
            }
        }
        raceRenderer?.drawRacersShadowPass(locModel)

        // 2. Instanced wind-swaying coconut palm trunks & canopies (skipped on Performance tier for 60 FPS)
        if (tier.shadowFoliage && params.mode == SimulationMode.COASTAL_SHORE && state.palmTrunkMeshes[0] != null) {
            val windRad = Math.toRadians(params.windDirectionDeg.toDouble()).toFloat()
            if (state.shadowFoliageInstancedProg != 0 && state.sceneryInstanceVbo != 0) {
                val prog = state.shadowFoliageInstancedProg
                GLES30.glUseProgram(prog)
                GLES30.glUniformMatrix4fv(state.uLoc(prog, "uLightViewProj"), 1, false, state.lightViewProjMatrix, 0)
                GLES30.glUniform1f(state.uLoc(prog, "uTime"), state.simTime)
                GLES30.glUniform2f(state.uLoc(prog, "uWindDir"), cos(windRad), sin(windRad))
                GLES30.glUniform1f(state.uLoc(prog, "uWindSpeed"), params.windSpeed)
                val locSwayH = state.uLoc(prog, "uSwayRefHeight")
                val data = state.sceneryInstanceData
                val maxInst = state.maxSceneryInstances
                for (variant in 0..2) {
                    val trunk = state.palmTrunkMeshes[variant] ?: continue
                    val fronds = state.palmFrondMeshes[variant] ?: continue
                    var count = 0
                    for (i in CovePlacements.covePalms.indices) {
                        if (count >= maxInst) break
                        val palm = CovePlacements.covePalms[i]
                        if (palm.variant.coerceIn(0, 2) != variant) continue
                        if (abs(palm.x - centerX) > cullRadius || abs(palm.z - centerZ) > cullRadius) continue
                        val groundY = shadowPalmsY[i]
                        if (groundY < 0.30f) continue
                        val off = count * 8
                        data[off] = palm.x
                        data[off + 1] = groundY - 0.16f
                        data[off + 2] = palm.z
                        data[off + 3] = palm.scale
                        data[off + 4] = (palm.yawDeg * (Math.PI / 180.0)).toFloat()
                        data[off + 5] = palm.phase
                        data[off + 6] = palm.scale
                        data[off + 7] = 0f
                        count++
                    }
                    if (count == 0) continue
                    val swayH = when (variant) {
                        1 -> 5.2f
                        2 -> 3.0f
                        else -> 4.1f
                    }
                    state.uploadSceneryInstances(count)
                    GLES30.glUniform1f(locSwayH, swayH)
                    GLES30.glBindVertexArray(trunk.vao)
                    GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, trunk.indexCount, GLES30.GL_UNSIGNED_INT, 0, count)
                    GLES30.glBindVertexArray(fronds.vao)
                    GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, fronds.indexCount, GLES30.GL_UNSIGNED_INT, 0, count)
                }
            } else if (state.shadowFoliageProg != 0) {
                val shadowFoliageProg = state.shadowFoliageProg
                GLES30.glUseProgram(shadowFoliageProg)
                GLES30.glUniformMatrix4fv(state.uLoc(shadowFoliageProg, "uLightViewProj"), 1, false, state.lightViewProjMatrix, 0)
                GLES30.glUniform1f(state.uLoc(shadowFoliageProg, "uTime"), state.simTime)
                GLES30.glUniform2f(state.uLoc(shadowFoliageProg, "uWindDir"), cos(windRad), sin(windRad))
                GLES30.glUniform1f(state.uLoc(shadowFoliageProg, "uWindSpeed"), params.windSpeed)
                val locFModel = state.uLoc(shadowFoliageProg, "uModel")
                val locFPhase = state.uLoc(shadowFoliageProg, "uPhaseOffset")
                val locFSwayH = state.uLoc(shadowFoliageProg, "uSwayRefHeight")
                for (i in CovePlacements.covePalms.indices) {
                    val palm = CovePlacements.covePalms[i]
                    if (abs(palm.x - centerX) > cullRadius || abs(palm.z - centerZ) > cullRadius) continue
                    val groundY = shadowPalmsY[i]
                    if (groundY < 0.30f) continue
                    val trunk = state.palmTrunkMeshes[palm.variant.coerceIn(0, 2)] ?: continue
                    val fronds = state.palmFrondMeshes[palm.variant.coerceIn(0, 2)] ?: continue
                    val swayH = when (palm.variant) {
                        1 -> 5.2f
                        2 -> 3.0f
                        else -> 4.1f
                    }
                    Matrix.setIdentityM(state.modelMatrix, 0)
                    Matrix.translateM(state.modelMatrix, 0, palm.x, groundY - 0.16f, palm.z)
                    Matrix.rotateM(state.modelMatrix, 0, palm.yawDeg, 0f, 1f, 0f)
                    Matrix.scaleM(state.modelMatrix, 0, palm.scale, palm.scale, palm.scale)
                    GLES30.glUniformMatrix4fv(locFModel, 1, false, state.modelMatrix, 0)
                    GLES30.glUniform1f(locFPhase, palm.phase)
                    GLES30.glUniform1f(locFSwayH, swayH)
                    GLES30.glBindVertexArray(trunk.vao)
                    GLES30.glDrawElements(GLES30.GL_TRIANGLES, trunk.indexCount, GLES30.GL_UNSIGNED_INT, 0)
                    GLES30.glBindVertexArray(fronds.vao)
                    GLES30.glDrawElements(GLES30.GL_TRIANGLES, fronds.indexCount, GLES30.GL_UNSIGNED_INT, 0)
                }
            }
        }

        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glColorMask(true, true, true, true)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        state.hasActiveSunShadow = true
    }

    fun drawSky(
        sunDir: FloatArray,
        stormFactor: Float,
        params: SimulationParams,
        invViewProj: FloatArray,
        camPos: FloatArray,
        cloudStepsOverride: Int = -1
    ) {
        val quad = state.quadMesh ?: return
        val skyProg = state.skyProg
        // Drawn LAST with depth=1.0 and GL_LEQUAL so Early-Z rejects all pixels covered by terrain/scenery/vessels
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(skyProg)
        GLES30.glUniformMatrix4fv(state.uLoc(skyProg, "uInvViewProj"), 1, false, invViewProj, 0)
        GLES30.glUniform3fv(state.uLoc(skyProg, "uCamPos"), 1, camPos, 0)
        GLES30.glUniform3fv(state.uLoc(skyProg, "uSunDir"), 1, sunDir, 0)
        GLES30.glUniform1f(state.uLoc(skyProg, "uTime"), state.simTime)
        GLES30.glUniform1f(state.uLoc(skyProg, "uStormFactor"), stormFactor)
        val steps = if (cloudStepsOverride >= 0) cloudStepsOverride else state.governor.effectiveTier.cloudSteps
        GLES30.glUniform1i(state.uLoc(skyProg, "uCloudSteps"), steps)
        state.bindCloudAtmosphereUniforms(
            program = skyProg,
            params = params,
            cloudTexUnit = 0,
            includeShadowToggle = false,
            includeWind = true,
            includeCoverage = true
        )

        GLES30.glBindVertexArray(quad.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, quad.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glDepthMask(true)
    }

    fun drawSceneCopyPass() {
        val quad = state.quadMesh ?: return
        val sceneCopyProg = state.sceneCopyProg
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_ALWAYS)
        GLES30.glDepthMask(true)

        GLES30.glUseProgram(sceneCopyProg)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, state.targets.sceneColorTex)
        GLES30.glUniform1i(state.uLoc(sceneCopyProg, "uSceneColorTex"), 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, state.targets.sceneDepthTex)
        GLES30.glUniform1i(state.uLoc(sceneCopyProg, "uSceneDepthTex"), 1)

        GLES30.glBindVertexArray(quad.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, quad.indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)

        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    fun drawSeabed(
        sunDir: FloatArray,
        stormFactor: Float,
        params: SimulationParams,
        viewProj: FloatArray,
        camPos: FloatArray,
        clipMode: Int,
        cameraUnderwater: Boolean,
        activeTrail: IslandTrailPath.ActiveTrailData? = null
    ) {
        val mesh = state.seabedMesh ?: return
        val seabedProg = state.seabedProg
        GLES30.glUseProgram(seabedProg)
        GLES30.glUniformMatrix4fv(state.uLoc(seabedProg, "uViewProj"), 1, false, viewProj, 0)
        GLES30.glUniform3fv(state.uLoc(seabedProg, "uCamPos"), 1, camPos, 0)
        GLES30.glUniform3fv(state.uLoc(seabedProg, "uSunDir"), 1, sunDir, 0)
        GLES30.glUniform1f(state.uLoc(seabedProg, "uTime"), state.simTime)
        GLES30.glUniform1f(state.uLoc(seabedProg, "uStormFactor"), stormFactor)
        GLES30.glUniform1f(state.uLoc(seabedProg, "uCausticIntensity"), params.causticIntensity)
        GLES30.glUniform1f(state.uLoc(seabedProg, "uWaterClarity"), params.waterClarity)
        GLES30.glUniform1i(state.uLoc(seabedProg, "uClipMode"), clipMode)
        GLES30.glUniform1i(state.uLoc(seabedProg, "uCameraUnderwater"), if (cameraUnderwater) 1 else 0)
        GLES30.glUniform1i(state.uLoc(seabedProg, "uDetailLevel"), state.governor.effectiveTier.detailLevel)
        GLES30.glUniform1i(state.uLoc(seabedProg, "uCausticsEnabled"), if (params.causticsAndPebblesEnabled) 1 else 0)
        GLES30.glUniform4fv(state.uLoc(seabedProg, "uShadowCasters"), BuoyancySolver.MAX_SHADOW_CASTERS, state.buoyancy.shadowCasters, 0)
        GLES30.glUniform1i(state.uLoc(seabedProg, "uShadowCount"), state.buoyancy.shadowCasterCount)
        val trailCount = activeTrail?.segmentCount ?: 0
        GLES30.glUniform1i(state.uLoc(seabedProg, "uTrailSegCount"), trailCount)
        if (trailCount > 0 && activeTrail != null) {
            GLES30.glUniform4fv(state.uLoc(seabedProg, "uTrailSegs"), IslandTrailPath.MAX_TRAIL_SEGMENTS, activeTrail.segmentsUniform, 0)
            GLES30.glUniform4fv(state.uLoc(seabedProg, "uTrailBounds"), 1, activeTrail.boundsUniform, 0)
        } else {
            GLES30.glUniform4f(state.uLoc(seabedProg, "uTrailBounds"), 1f, 1f, -1f, -1f)
        }

        // Bind live FFT swell normal map & displacement height map for caustics + wave-synced wet sand
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, state.fftNormTex0)
        GLES30.glUniform1i(state.uLoc(seabedProg, "uNormTex0"), 0)
        GLES30.glUniform1f(state.uLoc(seabedProg, "uTileL0"), state.waterSurface.fftSpectrum.tileL0)
        GLES30.glUniform1f(state.uLoc(seabedProg, "uWaveHeight"), params.waveHeight)

        state.bindCloudAtmosphereUniforms(
            program = seabedProg,
            params = params,
            cloudTexUnit = 1,
            includeShadowToggle = true,
            includeWind = true,
            includeCoverage = true
        )

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, state.fftDispTex0)
        GLES30.glUniform1i(state.uLoc(seabedProg, "uDispTex0"), 2)

        // Second FFT cascade for dual-scale refractive Voronoi seabed caustics
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, state.fftNormTex1)
        GLES30.glUniform1i(state.uLoc(seabedProg, "uNormTex1"), 3)
        GLES30.glUniform1f(state.uLoc(seabedProg, "uTileL1"), state.waterSurface.fftSpectrum.tileL1)

        // Directional sun shadow map (unit 4)
        state.bindSunShadowUniforms(seabedProg, shadowTexUnit = 4)

        // Dynamic swash & drying wet-sand hysteresis texture (unit 5) + baked coastal SDF (unit 7)
        val hasCoastalSwash = params.mode == SimulationMode.COASTAL_SHORE && state.coastalTex != 0 && state.swashTex != 0
        val swash = state.waterSurface.coastalSwash
        GLES30.glUniform1i(state.uLoc(seabedProg, "uHasCoastalSwash"), if (hasCoastalSwash) 1 else 0)
        GLES30.glUniform2f(state.uLoc(seabedProg, "uSwashOrigin"), swash.domainMinX, swash.domainMinZ)
        GLES30.glUniform2f(state.uLoc(seabedProg, "uSwashSize"), swash.domainWidth, swash.domainDepth)
        if (hasCoastalSwash) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE5)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, state.swashTex)
            GLES30.glUniform1i(state.uLoc(seabedProg, "uSwashTex"), 5)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE7)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, state.coastalTex)
            GLES30.glUniform1i(state.uLoc(seabedProg, "uCoastalTex"), 7)
        }
        val hasBathy = params.mode == SimulationMode.COASTAL_SHORE && state.bathyTex != 0
        GLES30.glUniform1i(state.uLoc(seabedProg, "uHasBathyTex"), if (hasBathy) 1 else 0)
        if (hasBathy) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE6)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, state.bathyTex)
            GLES30.glUniform1i(state.uLoc(seabedProg, "uBathyTex"), 6)
        }

        // Draw deep ocean floor apron first, then frustum-culled 6 archipelago islands
        GLES30.glBindVertexArray(mesh.vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)

        if (params.mode == SimulationMode.COASTAL_SHORE) {
            terrainFrustum.extract(viewProj)
            for (isl in ArchipelagoDef.islands) {
                val islMesh = state.islandMeshes[isl.index] ?: continue
                if (!terrainFrustum.intersectsSphere(isl.centerX, 6f, isl.centerZ, isl.boundRadius + 16f)) {
                    continue
                }
                GLES30.glBindVertexArray(islMesh.vao)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, islMesh.indexCount, GLES30.GL_UNSIGNED_INT, 0)
            }
        }
        GLES30.glBindVertexArray(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    companion object {
        /**
         * Adaptive orthographic shadow frustum half-extent: tightens smoothly to 22m at low
         * Sky Fly altitudes (<= 2m) for ~2.1–4.3 cm/texel close-up beach shadows, expanding
         * smoothly to 38m at 12m altitude and 58m at high aerial viewpoints.
         */
        internal fun computeShadowHalfExtent(isSkyFly: Boolean, camY: Float): Float {
            if (!isSkyFly) return 38f
            return if (camY <= 12f) {
                val t = ((camY - 2f) / 10f).coerceIn(0f, 1f)
                val smooth = t * t * (3f - 2f * t)
                22f + 16f * smooth
            } else {
                (38f + (camY - 12f).coerceIn(0f, 36f) * 0.55f).coerceIn(38f, 58f)
            }
        }
    }
}
