package com.example.engine.gl

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.example.engine.model.ActiveDomain
import com.example.engine.model.CameraViewMode
import com.example.engine.model.CraftCategory
import com.example.engine.model.CraftId
import com.example.engine.model.CraftTuning
import com.example.engine.model.DifficultyTier
import com.example.engine.model.EngineTelemetry
import com.example.engine.model.PropKind
import com.example.engine.model.QualityTier
import com.example.engine.model.RacePlayMode
import com.example.engine.model.SimulationMode
import com.example.engine.model.SimulationParams
import com.example.engine.model.SimulationPreset
import com.example.engine.model.VesselType
import com.example.engine.physics.BoatControlInput
import com.example.engine.physics.BoatHullProfile
import com.example.engine.racing.RaceDirector
import com.example.engine.racing.RaceEventCatalog
import com.example.engine.racing.RaceFeedbackEvent
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

sealed interface EngineCommand {
    data class Orbit(val dxNorm: Float, val dyNorm: Float) : EngineCommand
    data class Zoom(val scale: Float) : EngineCommand
    data class Stir(val normX: Float, val normY: Float, val dxNorm: Float, val dyNorm: Float) : EngineCommand
    data class SetCameraViewMode(val mode: CameraViewMode, val preserveFromChase: Boolean = false) : EngineCommand
    data object ResetCamera : EngineCommand

    // Racing lifecycle & tri-domain commands
    data object EnterTitleBackdrop : EngineCommand
    data class EnterGarageShowcase(val craftId: CraftId) : EngineCommand
    data class StartRace(val eventId: String, val playMode: RacePlayMode) : EngineCommand
    data class StartFreeCruise(val domain: ActiveDomain = ActiveDomain.BOAT) : EngineCommand
    data class SwapPlayerDomain(val domain: ActiveDomain) : EngineCommand
    data object RecoverPlayer : EngineCommand
    data class TeleportPlayer(val x: Float, val z: Float, val forceDomain: ActiveDomain? = null) : EngineCommand
    data class UpdateLoadout(
        val boat: CraftId,
        val land: CraftId,
        val air: CraftId,
        val tunings: Map<CraftId, CraftTuning>
    ) : EngineCommand
    data class SetInvertPitch(val invert: Boolean) : EngineCommand
    data class SetAiDifficultyOverride(val tier: DifficultyTier?) : EngineCommand
    data object DismissCoachTip : EngineCommand
}

/**
 * High-FPS OpenGL ES 3.0 TideForge Racing Engine Renderer.
 * Drives the 1.6 km 6-island archipelago, live JONSWAP 2D FFT swells, coastal SWE swash,
 * tri-domain Boat/Land/Air physics, 3 AI rivals, Dual-Gate Sightlines, and cinematic post-processing.
 */
class WaterEngineRenderer(
    private val onTelemetry: (EngineTelemetry) -> Unit,
    private val onFeedbackEvent: (RaceFeedbackEvent) -> Unit = {}
) : GLSurfaceView.Renderer {

    @Volatile
    private var latestParams: SimulationParams = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
    private var appliedMode: SimulationMode? = null
    private var appliedEffectiveQuality: QualityTier? = null
    private var appliedCamView: CameraViewMode = CameraViewMode.BOAT_CHASE

    private val commands = ConcurrentLinkedQueue<EngineCommand>()

    private val state = RendererState()
    private val raceDirector = RaceDirector()
    private val raceRenderer = RaceWorldRenderer(state, raceDirector)
    private val scenery = CoveSceneryAndWeatherRenderer(state)
    private val shadowAndTerrain = ShadowAndTerrainPasses(state)
    private val waterAndVessels = WaterAndVesselPasses(state)
    private val tankAndSpray = TankAndSprayPasses(state)
    private val postPasses = PostProcessPasses(state)

    // Real-time player single-thumbstick + turbo boost + seaplane manual throttle inputs streamed lock-free from Compose
    @Volatile private var inputThrottle = 0f
    @Volatile private var inputSteer = 0f
    @Volatile private var inputBoost = false
    @Volatile private var inputAirThrottle = 0.78f

    // Telemetry timing
    private var lastFrameNanos = 0L
    private var fpsAccumFrames = 0
    private var fpsAccumTime = 0f
    private var smoothedFps = 60
    private var smoothedFrameMs = 16.6f
    private var smoothedCpuSimMs = 0f
    private var telemetryTimer = 0f

    fun updateParams(params: SimulationParams) {
        latestParams = params
    }

    fun setPlayerControl(throttle: Float, steer: Float, boost: Boolean) {
        inputThrottle = throttle.coerceIn(-1f, 1f)
        inputSteer = steer.coerceIn(-1f, 1f)
        inputBoost = boost
    }

    fun setSeaplaneThrottle(throttle: Float) {
        inputAirThrottle = throttle.coerceIn(0f, 1f)
    }

    fun setSkyFlightControl(forward: Float, strafe: Float, vertical: Float, boost: Boolean) {
        state.camera.setSkyFlightInput(forward, strafe, vertical, boost)
    }

    fun setCameraShakeEnabled(enabled: Boolean) {
        state.camera.cameraShakeEnabled = enabled
    }

    fun enqueue(cmd: EngineCommand) {
        commands.add(cmd)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        state.uniformCache.clear()
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glClearColor(0.02f, 0.07f, 0.11f, 1.0f)

        state.compileAllShaders()
        state.initAllMeshes()
        state.initSceneryInstancing()
        state.initInstancedSprayVbo()
        state.initSpraySheetMesh()
        state.initImpactCurtainMesh()
        state.initWeatherBuffer()
        scenery.initRainDrops()
        state.initFftTextures()
        state.initWorldFieldTextures()
        state.cloudVolTex = VolumetricSkyAssets.create3dCloudNoiseTexture()

        val initial = latestParams
        state.governor.reset(initial.qualityTier)
        state.rebuildTerrainAndWaterMeshes(state.governor.effectiveTier, initial.mode)
        state.waterSurface.ensureCoastalBaked()
        state.waterSurface.stepFftSpectrum(state.simTime, initial, 0.016f)
        state.waterSurface.stepCoastalSwash(0.016f, state.simTime, initial)
        state.reefFishFlock.update(state.simTime, state.waterSurface)
        state.uploadFftTextures(forceMicro = true)
        state.uploadCoastalSwashTextures(forceBaked = true)

        raceDirector.startTitleBackdrop(state.buoyancy, state.waterSurface, initial, state.simTime)
        state.camera.applyViewMode(CameraViewMode.ORBIT, initial.mode, immediate = true)

        appliedMode = initial.mode
        appliedEffectiveQuality = state.governor.effectiveTier
        appliedCamView = initial.cameraViewMode
        lastFrameNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        state.viewportWidth = width.coerceAtLeast(1)
        state.viewportHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, state.viewportWidth, state.viewportHeight)
        state.camera.setViewport(state.viewportWidth, state.viewportHeight)
        val tier = state.governor.effectiveTier
        state.targets.ensureSceneTarget(state.viewportWidth, state.viewportHeight, state.governor.fboScale)
        state.targets.ensureReflectionTarget(state.viewportWidth, state.viewportHeight, tier.reflScale, tier.reflMaxDim)
        state.targets.ensureShadowTarget(tier.shadowMapSize)
        state.targets.ensureBloomTargets(state.viewportWidth, state.viewportHeight, state.governor.fboScale)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val rawDt = if (lastFrameNanos == 0L) 0.016f else ((now - lastFrameNanos) * 1e-9f)
        lastFrameNanos = now
        val dt = rawDt.coerceIn(0.001f, 0.050f)

        val params = latestParams
        val tierChangedByGovernor = state.governor.recordFrame(rawDt, params.autoQualityEnabled, params.qualityTier)
        if (tierChangedByGovernor) {
            val tier = state.governor.effectiveTier
            state.targets.ensureSceneTarget(state.viewportWidth, state.viewportHeight, state.governor.fboScale)
            state.targets.ensureReflectionTarget(state.viewportWidth, state.viewportHeight, tier.reflScale, tier.reflMaxDim)
            state.targets.ensureShadowTarget(tier.shadowMapSize)
            state.targets.ensureBloomTargets(state.viewportWidth, state.viewportHeight, state.governor.fboScale)
        }

        handleModeOrQualityChanges(params)
        processCommands(params)

        state.renderFrameIndex++
        val simStartNanos = System.nanoTime()
        val effectiveTier = state.governor.effectiveTier

        val scaledDt = if (params.paused) 0f else dt * params.timeScale
        if (!params.paused) {
            state.simTime += scaledDt
            state.simTick++
        }

        if (state.waterSurface.stepFftSpectrum(state.simTime, params, scaledDt, stepStride = effectiveTier.fftStepStride)) {
            state.uploadFftTextures(forceMicro = false)
        }

        if (!params.paused) {
            val helmInput = BoatControlInput(throttle = inputThrottle, steer = inputSteer)
            val obstacles = if (params.mode == SimulationMode.COASTAL_SHORE) CovePlacements.coveRockObstacles else emptyList()

            // Break CPU substep death spiral: cap physics dt to 33ms & max 2 substeps
            val physicsDt = scaledDt.coerceAtMost(0.033f)
            val subSteps = if (physicsDt > 0.025f) 2 else 1
            val stepDt = physicsDt / subSteps
            var stepTime = state.simTime - physicsDt
            for (s in 0 until subSteps) {
                stepTime += stepDt
                raceDirector.stepPreBuoyancy(stepDt, inputThrottle, inputSteer, inputBoost, inputAirThrottle)
                state.buoyancy.step(stepDt, stepTime, params, state.waterSurface, helmInput, obstacles)
                raceDirector.stepPostBuoyancy(stepDt, stepTime, params, state.waterSurface, state.buoyancy)
                state.waterSurface.stepWakeDrift(stepDt, params)
                scenery.stepRain(stepDt, params)
            }

            // Drain discrete race/physics feedback events -> camera trauma shake + audio/haptics callback
            while (true) {
                val ev = raceDirector.feedbackEvents.poll() ?: break
                when (ev) {
                    is RaceFeedbackEvent.LandingImpact -> state.camera.addCameraShake(0.28f + ev.intensity * 0.44f)
                    is RaceFeedbackEvent.CollisionBump -> state.camera.addCameraShake(0.24f + ev.intensity * 0.36f)
                    is RaceFeedbackEvent.HotSwapBlast -> state.camera.addCameraShake(0.45f)
                    is RaceFeedbackEvent.CapsizeTriggered -> state.camera.addCameraShake(0.55f)
                    is RaceFeedbackEvent.BoostIgnite -> state.camera.addCameraShake(0.18f)
                    is RaceFeedbackEvent.RaceGo -> state.camera.addCameraShake(0.16f)
                    else -> Unit
                }
                onFeedbackEvent(ev)
            }

            // Anchor wake/foam fields and dynamic coastal swash around the active player (or lead demo boat)
            val activePlayer = raceDirector.player()
            val anchorX: Float
            val anchorZ: Float
            if (activePlayer != null) {
                val aftBias = if (activePlayer.domain == ActiveDomain.BOAT || activePlayer.domain == ActiveDomain.SEAPLANE_WATER) 22.0f else 0f
                anchorX = activePlayer.x - sin(activePlayer.yaw) * aftBias
                anchorZ = activePlayer.z - cos(activePlayer.yaw) * aftBias
            } else {
                val leadBoat = state.buoyancy.primaryBoat()
                anchorX = leadBoat?.x ?: 0f
                anchorZ = leadBoat?.z ?: 30f
            }

            state.waterSurface.recenterWorldFields(anchorX, anchorZ, packNow = false)
            for (body in state.buoyancy.bodies) {
                if (body.kind == PropKind.BOAT && !body.isAirborne) {
                    state.waterSurface.stampWake(
                        body.x, body.z, body.vx, body.vz, body.yaw,
                        physicsDt, params.boatWeightScale,
                        bowSliceZ = body.bowSliceZ,
                        bowSliceIntensity = body.bowSliceIntensity,
                        vesselType = body.vesselType,
                        planingFactor = body.planingFactor,
                        yawRate = body.vYaw,
                        bowPlungeSpeed = body.bowPlungeSpeed
                    )
                }
            }
            if (physicsDt > 0f) {
                state.waterSurface.stepSurfaceFields(physicsDt, anchorX, anchorZ, params)
            }

            // Dynamically track nearest island asynchronously & amortize 160x160 coastal SWE stepping by quality tier
            if (params.mode == SimulationMode.COASTAL_SHORE) {
                val trackX = activePlayer?.x ?: anchorX
                val trackZ = activePlayer?.z ?: anchorZ
                state.waterSurface.coastalSwash.ensureCenteredForPosition(trackX, trackZ, state.waterSurface)
                if (state.waterSurface.coastalSwash.isNearActiveIsland(trackX, trackZ, maxDistMeters = 175f)) {
                    state.swashFrameCounter++
                    state.swashDtAccum += physicsDt
                    if (state.swashFrameCounter >= effectiveTier.swashStepStride) {
                        state.waterSurface.stepCoastalSwash(
                            dt = state.swashDtAccum.coerceAtMost(0.055f),
                            simTime = state.simTime,
                            params = params,
                            bodies = state.buoyancy.bodies
                        )
                        state.swashFrameCounter = 0
                        state.swashDtAccum = 0f
                    }
                }
                if (effectiveTier.detailLevel >= 1) {
                    state.reefFishFlock.update(state.simTime, state.waterSurface)
                }
            }

            var splashTime = state.simTime - physicsDt
            for (s in 0 until subSteps) {
                splashTime += stepDt
                state.impactSplash.step(stepDt, splashTime, params, state.waterSurface, state.buoyancy)
            }

            state.waterSurface.syncRippleUniforms()
            state.waterSurface.syncWakeUniforms(state.simTime)
        } else {
            val activePlayer = raceDirector.player()
            state.waterSurface.recenterWorldFields(
                activePlayer?.x ?: state.camera.camPos[0],
                activePlayer?.z ?: state.camera.camPos[2]
            )
        }

        val cpuSimMsNow = (System.nanoTime() - simStartNanos) * 1e-6f
        smoothedCpuSimMs = smoothedCpuSimMs * 0.85f + cpuSimMsNow * 0.15f

        if (params.mode == SimulationMode.COASTAL_SHORE) {
            state.uploadCoastalSwashTextures(forceBaked = false)
        }
        state.uploadWorldFieldTextures()

        // Update camera according to active app experience (Title Backdrop / Live 3D Garage / Tri-Domain Chase)
        val activePlayer = raceDirector.player()
        when {
            raceDirector.isTitleBackdrop -> {
                state.camera.updateScenicTurntable(
                    dt = dt, simTime = state.simTime, params = params, surface = state.waterSurface,
                    centerX = 0f, centerY = 1.6f, centerZ = 18f,
                    orbitRadius = 56f, pitchDegFixed = 19f, spinSpeedDegPerSec = 5.5f
                )
            }
            raceDirector.isGarageShowcase && activePlayer != null -> {
                val dist = when (raceDirector.garageShowcaseCraft.category) {
                    CraftCategory.AIR -> 13.5f
                    CraftCategory.LAND -> 6.8f
                    CraftCategory.BOAT -> if (raceDirector.garageShowcaseCraft == CraftId.JET_SKI) 6.5f else 9.8f
                }
                state.camera.updateScenicTurntable(
                    dt = dt, simTime = state.simTime, params = params, surface = state.waterSurface,
                    centerX = activePlayer.x, centerY = activePlayer.y + 0.9f, centerZ = activePlayer.z,
                    orbitRadius = dist, pitchDegFixed = 16f, spinSpeedDegPerSec = 14f
                )
            }
            activePlayer != null -> {
                state.camera.updateRacerChase(dt, state.simTime, params, state.waterSurface, activePlayer)
            }
            else -> {
                state.camera.update(dt, state.simTime, params, state.waterSurface, primaryBoat = state.buoyancy.primaryBoat())
            }
        }

        val sunDir = computeSunDir(params.sunElevationDeg, params.sunAzimuthDeg)
        val stormFactor = computeStormFactor(params)

        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glColorMask(true, true, true, true)

        // Pass 0: Real-Time Directional Sun Shadow Map
        shadowAndTerrain.drawSunShadowPass(
            sunDir = sunDir,
            params = params,
            anchorX = activePlayer?.x,
            anchorZ = activePlayer?.z,
            raceRenderer = raceRenderer
        )

        val useRefractionPass = state.targets.sceneReady && state.sceneCopyProg != 0 && !state.camera.isUnderwater
        val allowPlanarRefl = effectiveTier.planarReflections && params.planarReflectionsEnabled &&
            state.targets.reflReady && !state.camera.isUnderwater
        val usePostProcess = effectiveTier.bloomEnabled && params.bloomAndGodRaysEnabled &&
            state.targets.mainReady && state.targets.bloomReady &&
            state.bloomExtractProg != 0 && state.bloomBlurProg != 0 && state.bloomCompositeProg != 0
        val enableGodRays = usePostProcess && effectiveTier.godRaysEnabled && params.bloomAndGodRaysEnabled

        // Pass 1: Mirrored Planar Reflection FBO (amortized on Balanced, disabled on Performance/toggle off)
        if (allowPlanarRefl) {
            val shouldRenderRefl = !state.hasValidPlanarRefl ||
                (state.renderFrameIndex - state.lastReflFrame) >= effectiveTier.reflUpdateStride
            if (shouldRenderRefl) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, state.targets.reflFbo)
                GLES30.glViewport(0, 0, state.targets.reflWidth, state.targets.reflHeight)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
                drawBackgroundScene(
                    sunDir, stormFactor, params,
                    viewProj = state.camera.reflViewProjMatrix,
                    invViewProj = state.camera.reflInvViewProjMatrix,
                    camPos = state.camera.reflCamPos,
                    clipMode = 1,
                    cameraUnderwater = false
                )
                state.targets.invalidateDepthAttachment(state.targets.reflFbo)
                state.lastReflFrame = state.renderFrameIndex
                state.hasValidPlanarRefl = true
            }
        } else {
            state.hasValidPlanarRefl = false
        }
        val usePlanarRefl = allowPlanarRefl && state.hasValidPlanarRefl

        // Pass 2: Scene Refraction + 24-Bit Depth FBO
        if (useRefractionPass) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, state.targets.sceneFbo)
            GLES30.glViewport(0, 0, state.targets.sceneWidth, state.targets.sceneHeight)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            drawBackgroundScene(
                sunDir, stormFactor, params,
                viewProj = state.camera.viewProjMatrix,
                invViewProj = state.camera.invViewProjMatrix,
                camPos = state.camera.camPos,
                clipMode = 0,
                cameraUnderwater = false
            )
        }

        // Pass 3: Main Composite Target
        val useScaledMain = state.targets.mainReady && (usePostProcess || state.governor.fboScale < 0.99f)
        val pass3Fbo = if (useScaledMain) state.targets.mainFbo else 0
        val pass3W = if (useScaledMain) state.targets.mainWidth else state.viewportWidth
        val pass3H = if (useScaledMain) state.targets.mainHeight else state.viewportHeight
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, pass3Fbo)
        GLES30.glViewport(0, 0, pass3W, pass3H)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        if (useRefractionPass) {
            if (state.targets.sceneWidth == pass3W && state.targets.sceneHeight == pass3H) {
                GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, state.targets.sceneFbo)
                GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, pass3Fbo)
                GLES30.glBlitFramebuffer(
                    0, 0, state.targets.sceneWidth, state.targets.sceneHeight,
                    0, 0, pass3W, pass3H,
                    GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT,
                    GLES30.GL_NEAREST
                )
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, pass3Fbo)
            } else {
                shadowAndTerrain.drawSceneCopyPass()
            }
            waterAndVessels.drawWaterSurface(
                sunDir, stormFactor, params,
                hasSceneRefraction = true, hasPlanarRefl = usePlanarRefl,
                targetWidth = pass3W, targetHeight = pass3H
            )
        } else {
            drawBackgroundScene(
                sunDir, stormFactor, params,
                viewProj = state.camera.viewProjMatrix,
                invViewProj = state.camera.invViewProjMatrix,
                camPos = state.camera.camPos,
                clipMode = 0,
                cameraUnderwater = state.camera.isUnderwater
            )
            waterAndVessels.drawWaterSurface(
                sunDir, stormFactor, params,
                hasSceneRefraction = false, hasPlanarRefl = false,
                targetWidth = pass3W, targetHeight = pass3H
            )
        }

        // 3D Race Gates, Dual-Gate Sightline Beacons, Next-Turn Chevrons, Sky Pylon Rings & Transition Arches
        raceRenderer.drawRaceGatesAndSightlines(
            sunDir = sunDir,
            stormFactor = stormFactor,
            params = params,
            viewProj = state.camera.viewProjMatrix,
            camPos = state.camera.camPos
        )

        // Hull spray sheets, Stage 1 wave-impact splash curtains, silky droplets/bubbles & cockpit glass
        tankAndSpray.drawHullSpraySheets(sunDir, stormFactor, params, hasDepth = useRefractionPass, targetWidth = pass3W, targetHeight = pass3H)
        tankAndSpray.drawImpactSplashCurtains(sunDir, stormFactor, params, hasDepth = useRefractionPass, targetWidth = pass3W, targetHeight = pass3H)
        tankAndSpray.drawVolumetricSprayAndBubbles(sunDir, stormFactor, params, hasDepth = useRefractionPass, targetWidth = pass3W, targetHeight = pass3H)
        waterAndVessels.drawBoatGlass(sunDir, stormFactor, params, raceRenderer = raceRenderer)
        tankAndSpray.drawRainStreaks(sunDir, params)

        if (params.cameraViewMode != CameraViewMode.SKY_FLY &&
            (state.camera.isUnderwater || params.cameraViewMode == CameraViewMode.WATERLINE_SPLIT || state.camera.lensWetness > 0.01f)
        ) {
            postPasses.drawUnderwaterPost(sunDir, stormFactor, params)
        }

        if (useScaledMain) {
            state.targets.invalidateDepthAttachment(state.targets.mainFbo)
        }

        // Pass 4: Consolidated HDR Bloom + optional Crepuscular God Rays -> FBO 0 (zero mainFbo reload!)
        if (usePostProcess) {
            postPasses.drawBloomPass(
                sunDir = sunDir,
                stormFactor = stormFactor,
                params = params,
                enableGodRays = enableGodRays,
                hasDepth = useRefractionPass
            )
        } else if (useScaledMain) {
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, state.targets.mainFbo)
            GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0)
            GLES30.glBlitFramebuffer(
                0, 0, state.targets.mainWidth, state.targets.mainHeight,
                0, 0, state.viewportWidth, state.viewportHeight,
                GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_LINEAR
            )
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, state.viewportWidth, state.viewportHeight)
        }

        updateTelemetry(rawDt, params)
    }

    private fun drawBackgroundScene(
        sunDir: FloatArray,
        stormFactor: Float,
        params: SimulationParams,
        viewProj: FloatArray,
        invViewProj: FloatArray,
        camPos: FloatArray,
        clipMode: Int,
        cameraUnderwater: Boolean
    ) {
        // Draw opaque terrain, scenery, and vessels FIRST, then Sky LAST at depth=1.0 so hardware
        // Early-Z rejects 100% of occluded pixels before the volumetric cloud raymarcher executes!
        if (clipMode == 0 || params.mode == SimulationMode.COASTAL_SHORE) {
            shadowAndTerrain.drawSeabed(
                sunDir, stormFactor, params, viewProj, camPos, clipMode, cameraUnderwater,
                activeTrail = raceDirector.activeTrail
            )
        }
        if (params.mode == SimulationMode.COASTAL_SHORE) {
            scenery.drawTropicalCoveScenery(sunDir, stormFactor, params, viewProj, camPos, clipMode, cameraUnderwater)
        }
        waterAndVessels.drawBuoyantProps(
            sunDir, stormFactor, params, viewProj, camPos, clipMode, cameraUnderwater,
            raceRenderer = raceRenderer
        )
        val cloudOverride = if (clipMode == 1) 0 else -1
        shadowAndTerrain.drawSky(sunDir, stormFactor, params, invViewProj, camPos, cloudStepsOverride = cloudOverride)
    }

    private fun handleModeOrQualityChanges(params: SimulationParams) {
        val effectiveTier = state.governor.effectiveTier
        val modeChanged = appliedMode != params.mode
        val camViewChanged = appliedCamView != params.cameraViewMode

        if (modeChanged || state.waterMesh == null) {
            state.rebuildTerrainAndWaterMeshes(effectiveTier, params.mode, rebuildWater = state.waterMesh == null)
        }
        if (!modeChanged && camViewChanged && !raceDirector.isTitleBackdrop && !raceDirector.isGarageShowcase) {
            if (params.cameraViewMode == CameraViewMode.CAPTAIN_FPV) {
                val activeBoatType = raceDirector.player()?.boatBody?.vesselType ?: VesselType.JET_SKI
                state.camera.resetFpvLook(BoatHullProfile.specFor(activeBoatType).captainHelm.defaultLookPitchDeg)
            }
            state.camera.applyViewMode(params.cameraViewMode, params.mode, immediate = false)
        }

        appliedMode = params.mode
        appliedEffectiveQuality = effectiveTier
        appliedCamView = params.cameraViewMode
    }

    private fun processCommands(params: SimulationParams) {
        while (true) {
            val cmd = commands.poll() ?: break
            when (cmd) {
                is EngineCommand.Orbit -> state.camera.orbitBy(cmd.dxNorm, cmd.dyNorm, params.mode)
                is EngineCommand.Zoom -> state.camera.zoomBy(cmd.scale, params.mode)
                is EngineCommand.ResetCamera -> state.camera.applyViewMode(params.cameraViewMode, params.mode, immediate = false)
                is EngineCommand.SetCameraViewMode -> state.camera.applyViewMode(cmd.mode, params.mode, immediate = false, preserveFromChase = cmd.preserveFromChase)
                is EngineCommand.Stir -> {
                    val hit = state.camera.raycastToPlaneY(cmd.normX, cmd.normY, 0f)
                    if (hit != null) {
                        state.waterSurface.injectRipple(hit[0], hit[2], state.simTime, amplitude = 0.16f)
                        if (params.sprayEnabled) {
                            state.buoyancy.emitSplashBurst(hit[0], 0.14f, hit[2], count = 4, strength = 1.25f)
                        }
                    }
                }
                is EngineCommand.EnterTitleBackdrop -> {
                    state.waterSurface.clearRipples()
                    state.impactSplash.clear()
                    raceDirector.startTitleBackdrop(state.buoyancy, state.waterSurface, params, state.simTime)
                }
                is EngineCommand.EnterGarageShowcase -> {
                    state.waterSurface.clearRipples()
                    state.impactSplash.clear()
                    raceDirector.enterGarageShowcase(cmd.craftId, state.buoyancy, state.waterSurface, params, state.simTime)
                }
                is EngineCommand.StartRace -> {
                    state.waterSurface.clearRipples()
                    state.impactSplash.clear()
                    val ev = RaceEventCatalog.byId(cmd.eventId)
                    raceDirector.startRace(ev, cmd.playMode, state.buoyancy, state.waterSurface, params, state.simTime)
                    state.camera.applyViewMode(CameraViewMode.BOAT_CHASE, params.mode, immediate = true)
                }
                is EngineCommand.StartFreeCruise -> {
                    state.waterSurface.clearRipples()
                    state.impactSplash.clear()
                    raceDirector.startFreeCruise(cmd.domain, state.buoyancy, state.waterSurface, params, state.simTime)
                    state.camera.applyViewMode(CameraViewMode.BOAT_CHASE, params.mode, immediate = true)
                }
                is EngineCommand.SwapPlayerDomain -> {
                    raceDirector.swapPlayerDomain(cmd.domain, state.buoyancy, state.waterSurface, params, state.simTime)
                }
                is EngineCommand.RecoverPlayer -> {
                    raceDirector.recoverPlayer(state.buoyancy, state.waterSurface, params, state.simTime)
                }
                is EngineCommand.TeleportPlayer -> {
                    raceDirector.teleportPlayer(cmd.x, cmd.z, cmd.forceDomain, state.buoyancy, state.waterSurface, params, state.simTime)
                }
                is EngineCommand.UpdateLoadout -> {
                    raceDirector.updateLoadout(cmd.boat, cmd.land, cmd.air, cmd.tunings)
                }
                is EngineCommand.SetInvertPitch -> {
                    raceDirector.invertPitch = cmd.invert
                }
                is EngineCommand.SetAiDifficultyOverride -> {
                    raceDirector.aiDifficultyOverride = cmd.tier
                }
                is EngineCommand.DismissCoachTip -> {
                    raceDirector.dismissCoachTip()
                }
            }
        }
    }

    private fun computeSunDir(elevDeg: Float, azimDeg: Float): FloatArray {
        val e = Math.toRadians(elevDeg.toDouble()).toFloat()
        val a = Math.toRadians(azimDeg.toDouble()).toFloat()
        return floatArrayOf(cos(e) * sin(a), sin(e), cos(e) * cos(a))
    }

    private fun computeStormFactor(params: SimulationParams): Float {
        val windStorm = ((params.windSpeed - 13f) / 14f).coerceIn(0f, 1f)
        val rainBoost = if (params.rainEnabled) 0.42f * params.rainIntensity else 0f
        return (windStorm * 0.72f + rainBoost).coerceIn(0f, 1f)
    }

    private fun updateTelemetry(rawDt: Float, params: SimulationParams) {
        fpsAccumFrames++
        fpsAccumTime += rawDt
        telemetryTimer += rawDt
        val frameMsNow = (rawDt * 1000f).coerceIn(1f, 200f)
        smoothedFrameMs = smoothedFrameMs * 0.85f + frameMsNow * 0.15f
        if (fpsAccumTime >= 0.4f) {
            val instantFps = (fpsAccumFrames / fpsAccumTime).toInt().coerceIn(1, 120)
            smoothedFps = ((smoothedFps * 0.6f) + (instantFps * 0.4f)).toInt()
            fpsAccumFrames = 0
            fpsAccumTime = 0f
        }
        // Stream crisp 15 Hz telemetry for smooth HUD speedometer, minimap dots & countdown!
        if (telemetryTimer >= 0.066f) {
            telemetryTimer = 0f
            val boat = state.buoyancy.primaryBoat()
            val boatSpeedKt = if (boat != null) hypot(boat.vx, boat.vz) * 1.94384f else 0f
            onTelemetry(
                EngineTelemetry(
                    fps = smoothedFps,
                    frameTimeMs = smoothedFrameMs,
                    cpuSimMs = smoothedCpuSimMs,
                    activeMode = params.mode,
                    qualityTier = state.governor.effectiveTier,
                    autoQualityEnabled = params.autoQualityEnabled,
                    cameraViewMode = params.cameraViewMode,
                    isUnderwater = state.camera.isUnderwater,
                    propCount = state.buoyancy.bodies.size,
                    simTick = state.simTick,
                    hasBoat = boat != null,
                    activeVessel = boat?.vesselType ?: params.vesselType,
                    boatSpeedKnots = boatSpeedKt,
                    boatAnchored = boat?.anchored == true,
                    boatGrounded = boat?.isGrounded == true,
                    boatPlaning = boat != null && boat.planingFactor >= 0.48f && !boat.isAirborne && !boat.isGrounded && !boat.anchored,
                    boatAirborne = boat?.isAirborne == true,
                    cameraAltitudeMeters = state.camera.cameraAltitudeMeters,
                    shaderError = ShaderLibrary.lastError,
                    race = raceDirector.buildTelemetry()
                )
            )
        }
    }
}
