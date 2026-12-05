package com.example

import com.example.engine.gl.ArchipelagoProps
import com.example.engine.gl.ClipmapBuilder
import com.example.engine.gl.HeroCharacterMeshes
import com.example.engine.gl.RacePropMeshes
import com.example.engine.gl.RacingCraftMeshes
import com.example.engine.gl.ShaderLibrary
import com.example.engine.gl.VesselMeshBuilder
import com.example.engine.model.ActiveDomain
import com.example.engine.model.ArchipelagoDef
import com.example.engine.model.CraftId
import com.example.engine.model.DifficultyTier
import com.example.engine.model.IslandTrailPath
import com.example.engine.model.PropKind
import com.example.engine.model.QualityTier
import com.example.engine.model.RaceDiscipline
import com.example.engine.model.RacePlayMode
import com.example.engine.model.SimulationMode
import com.example.engine.model.SimulationParams
import com.example.engine.model.SimulationPreset
import com.example.engine.model.VesselType
import com.example.engine.physics.AdaptiveFrameGovernor
import com.example.engine.physics.BoatControlInput
import com.example.engine.physics.BoatHullProfile
import com.example.engine.physics.BuoyancySolver
import com.example.engine.physics.FftOceanSpectrum
import com.example.engine.physics.VehicleCapsizePhysics
import com.example.engine.physics.WaterSurfaceField
import com.example.engine.physics.WaveImpactSplashSolver
import com.example.engine.racing.LandRacerController
import com.example.engine.racing.RaceDirector
import com.example.engine.racing.RaceEventCatalog
import com.example.engine.racing.RacerEntity
import com.example.engine.racing.SeaplaneController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class ExampleUnitTest {

    @Test
    fun archipelagoDef_hasSixDistinctIslandsAcross1600mArena() {
        assertEquals(6, ArchipelagoDef.islands.size)
        assertEquals(1600f, ArchipelagoDef.WORLD_SIZE, 1e-3f)

        for (isl in ArchipelagoDef.islands) {
            val summitH = ArchipelagoDef.evalTerrainHeight(isl.summitX, isl.summitZ)
            val waterH = ArchipelagoDef.evalTerrainHeight(isl.waterSpawnX, isl.waterSpawnZ)
            assertTrue("${isl.name} summit should rise above sea level, got $summitH", summitH > 4.0f)
            assertTrue("${isl.name} water spawn should be navigable water, got $waterH", waterH < -1.0f)
        }

        // Driftwood Canyon gorge center (360, 280) is carved below water for boat racing
        val gorgeDepth = ArchipelagoDef.evalTerrainHeight(360f, 280f)
        assertTrue("Driftwood Canyon gorge should be navigable water, got $gorgeDepth", gorgeDepth < -0.5f)
    }

    @Test
    fun raceEventCatalog_coversAll4DisciplinesAnd4Tiers() {
        assertEquals(16, RaceEventCatalog.allEvents.size)
        for (disc in RaceDiscipline.entries) {
            val events = RaceEventCatalog.forDiscipline(disc)
            assertEquals("Expected 4 tiers for $disc", 4, events.size)
            for (tier in DifficultyTier.entries) {
                val ev = RaceEventCatalog.find(disc, tier)
                assertEquals(disc, ev.discipline)
                assertEquals(tier, ev.tier)
                assertTrue("${ev.id} should have >= 5 gates", ev.gates.size >= 5)
                assertTrue("${ev.id} gold < silver < bronze", ev.goldTimeSec < ev.silverTimeSec && ev.silverTimeSec < ev.bronzeTimeSec)
            }
        }
    }

    @Test
    fun allGlslShaders_declareMatchingHighpFloatAndIntPrecision() {
        val shaders = ShaderLibrary.allShaderSources()
        assertTrue("Expected at least 18 GLSL shaders", shaders.size >= 18)
        for ((name, src) in shaders) {
            assertTrue("$name must start with #version 300 es", src.startsWith("#version 300 es"))
            assertTrue("$name must declare precision highp float;", src.contains("precision highp float;"))
            assertTrue("$name must declare precision highp int;", src.contains("precision highp int;"))
            if (src.contains("sampler2DShadow")) {
                assertTrue("$name must declare precision highp sampler2DShadow;", src.contains("precision highp sampler2DShadow;"))
            }
        }
    }

    @Test
    fun fftOceanSpectrum_andWaterSurfaceField_produceFiniteWaves() {
        val field = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        field.stepFftSpectrum(2.0f, params)

        val sample = field.sampleWater(0f, 45f, 2.0f, params)
        assertFalse(sample.height.isNaN())
        assertTrue("Water normal should point upward", sample.normalY > 0.3f)

        val fft = FftOceanSpectrum()
        fft.step(1.5f, SimulationParams.forPreset(SimulationPreset.OPEN_OCEAN))
        assertFalse(fft.height0[0].isNaN())
    }

    @Test
    fun racingBoats_accelerateAndSteerAcrossAllVesselClasses() {
        val field = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        field.stepFftSpectrum(0f, params)

        for (vessel in VesselType.entries) {
            val spec = BoatHullProfile.specFor(vessel)
            assertTrue("${vessel.name} hull halfLength > 0", spec.halfLength > 0.5f)
            assertTrue("${vessel.name} helm eye height > 0", spec.captainHelm.eyeLocalY > 0.30f)
        }

        val solver = BuoyancySolver()
        val boat = solver.spawnRacingBoat(
            racerIndex = 0,
            liveryIndex = 0,
            craftId = CraftId.JET_SKI,
            vesselType = VesselType.JET_SKI,
            x = 0f,
            z = 45f,
            yaw = 0f,
            speedMul = 1f,
            handleMul = 1f,
            boostMul = 1f,
            surface = field,
            params = params,
            simTime = 0f
        )
        boat.wasSubmerged = true
        boat.inputThrottle = 1f

        var t = 0f
        repeat(60) {
            t += 0.016f
            solver.step(0.016f, t, params, field, boatControl = BoatControlInput(throttle = 1f, steer = 0f))
        }
        assertTrue("Jet-Ski should accelerate along +Z, vz=${boat.vz}", boat.vz > 4.0f)
    }

    @Test
    fun sculptedVehicleAndHeroCharacterMeshes_emitRichValidGeometry() {
        val builders = listOf(
            "jetSkiHull" to RacingCraftMeshes::appendJetSkiHull,
            "jetSkiTrim" to RacingCraftMeshes::appendJetSkiTrim,
            "jetSkiHandlebar" to RacingCraftMeshes::appendJetSkiHandlebar,
            "tunnelCatHull" to RacingCraftMeshes::appendTunnelCatHull,
            "tunnelCatCanopyFrame" to RacingCraftMeshes::appendTunnelCatCanopyFrame,
            "tunnelCatGlass" to RacingCraftMeshes::appendTunnelCatGlass,
            "seaplaneAirframe" to RacingCraftMeshes::appendSeaplaneAirframe,
            "seaplanePontoons" to RacingCraftMeshes::appendSeaplanePontoons,
            "seaplaneInterior" to RacingCraftMeshes::appendSeaplaneInterior,
            "seaplaneDisplays" to RacingCraftMeshes::appendSeaplaneDisplays,
            "seaplaneGlass" to RacingCraftMeshes::appendSeaplaneGlass,
            "seaplanePropeller" to RacingCraftMeshes::appendSeaplanePropeller,
            "seaplanePropBlur" to RacingCraftMeshes::appendSeaplanePropBlur,
            "atvChassis" to RacingCraftMeshes::appendAtvChassis,
            "atvCageAndBars" to RacingCraftMeshes::appendAtvCageAndBars,
            "atvHandlebar" to RacingCraftMeshes::appendAtvHandlebar,
            "atvWishbone" to RacingCraftMeshes::appendAtvWishbone,
            "atvTire" to RacingCraftMeshes::appendAtvTire,
            "atvRim" to RacingCraftMeshes::appendAtvRim,
            "heroTorso" to HeroCharacterMeshes::appendHeroTorso,
            "heroLifeVest" to HeroCharacterMeshes::appendHeroLifeVest,
            "heroHelmetShell" to HeroCharacterMeshes::appendHeroHelmetShell,
            "heroHelmetVisor" to HeroCharacterMeshes::appendHeroHelmetVisor,
            "heroUpperArm" to HeroCharacterMeshes::appendHeroUpperArm,
            "heroForearmHand" to HeroCharacterMeshes::appendHeroForearmHand,
            "heroThigh" to HeroCharacterMeshes::appendHeroThigh,
            "heroShinBoot" to HeroCharacterMeshes::appendHeroShinBoot,
            "wingChuteCanopy" to HeroCharacterMeshes::appendWingChuteCanopy
        )
        for ((name, fn) in builders) {
            val tb = VesselMeshBuilder.TriBuilder().also(fn)
            assertTrue("$name should emit vertices (got ${tb.vertexCount})", tb.vertexCount >= 16)
        }
    }

    @Test
    fun atvFourWheelSuspension_keepsAllWheelsGroundedAndAlignsToSlope() {
        val field = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        field.stepFftSpectrum(0f, params)

        val atv = RacerEntity(
            index = 0,
            name = "Baja",
            isPlayer = true,
            liveryIndex = 0
        ).apply {
            domain = ActiveDomain.ISLAND_ATV
            // Slope on Palm Lagoon island away from flat center
            x = 12f
            z = -24f
            y = ArchipelagoDef.evalTerrainHeight(12f, -24f)
            yaw = 0.6f
            inputThrottle = 0.85f
            inputSteer = 0.1f
        }
        repeat(60) {
            LandRacerController.step(
                racer = atv,
                dt = 0.016f,
                simTime = it * 0.016f,
                params = params,
                surface = field
            )
        }
        assertFalse(atv.x.isNaN())
        assertFalse(atv.pitch.isNaN())
        assertFalse(atv.roll.isNaN())
        assertTrue("ATV should build forward speed", hypot(atv.vx, atv.vz) > 3.0f)
        for (i in 0 until 4) {
            assertFalse("Wheel $i offset must be finite", atv.wheelOffsetY[i].isNaN())
            assertTrue("Wheel $i travel within suspension limits", abs(atv.wheelOffsetY[i]) <= 0.30f)
        }
        assertTrue("At least 3 wheels should be grounded on steady slope", atv.wheelGrounded.count { it } >= 3)
    }

    @Test
    fun onFootRacer_automaticallyEntersAndExitsFreestyleSwimming() {
        val field = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        field.stepFftSpectrum(0f, params)
        val buoyancy = BuoyancySolver()

        val swimmer = RacerEntity(
            index = 0,
            name = "Athlete",
            isPlayer = true,
            liveryIndex = 0
        ).apply {
            domain = ActiveDomain.ON_FOOT
            // Open lagoon water well below sea level
            x = 0f
            z = 70f
            y = 0f
            yaw = 0f
            inputThrottle = 1f
            inputBoostPressed = true
        }
        repeat(45) {
            LandRacerController.step(
                racer = swimmer,
                dt = 0.016f,
                simTime = it * 0.016f,
                params = params,
                surface = field,
                buoyancy = buoyancy
            )
        }
        assertTrue("Character should automatically enter swimming in deep water", swimmer.isSwimming)
        assertTrue("Swim blend should converge toward horizontal crawl", swimmer.swimBlend > 0.75f)
        assertTrue("Swim phase should advance during freestyle strokes", swimmer.swimPhase > 1.5f)
        assertTrue("Swimmer should float near waterline, got y=${swimmer.y}", swimmer.y > -1.2f && swimmer.y < 1.2f)
        assertTrue("Boost sprint kick should sustain speed", hypot(swimmer.vx, swimmer.vz) > 5.0f)

        // Move back onto Palm Lagoon dry beach/summit — should cleanly exit swimming
        swimmer.x = 0f
        swimmer.z = -30f
        repeat(30) {
            LandRacerController.step(
                racer = swimmer,
                dt = 0.016f,
                simTime = (45 + it) * 0.016f,
                params = params,
                surface = field,
                buoyancy = buoyancy
            )
        }
        assertFalse("Character should exit swimming on dry land", swimmer.isSwimming)
        assertTrue("Swim blend should return toward upright running", swimmer.swimBlend < 0.3f)
    }

    @Test
    fun seaplaneManualThrottle_controlsAirspeedClimbAndFlaredSplashdown() {
        val field = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        field.stepFftSpectrum(0f, params)
        val solver = BuoyancySolver()

        val plane = RacerEntity(
            index = 1,
            name = "Pilot",
            isPlayer = true,
            liveryIndex = 0
        ).apply {
            domain = ActiveDomain.SEAPLANE_AIR
            x = 0f
            y = 14f
            z = 90f
            vx = 0f
            vz = 26f
            yaw = 0f
            airThrottle = 0.92f
            inputThrottle = 0.45f // pull back to climb
            inputSteer = 0.15f
            inputBoostPressed = true
        }
        repeat(90) {
            SeaplaneController.stepAirborne(
                racer = plane,
                dt = 0.016f,
                simTime = it * 0.016f,
                params = params,
                surface = field,
                buoyancy = solver,
                invertPitch = false
            )
        }
        assertEquals(ActiveDomain.SEAPLANE_AIR, plane.domain)
        assertTrue("Airborne seaplane should climb cleanly above water, y=${plane.y}", plane.y > 16.0f)
        assertFalse(plane.x.isNaN())

        // Now reduce throttle into landing band over open lagoon and descend smoothly to splashdown
        plane.x = 0f
        plane.z = 110f
        plane.y = 4.2f
        plane.airThrottle = 0.18f
        plane.inputThrottle = -0.35f
        plane.inputSteer = 0f
        plane.inputBoostPressed = false
        repeat(240) {
            if (plane.domain == ActiveDomain.SEAPLANE_AIR) {
                SeaplaneController.stepAirborne(
                    racer = plane,
                    dt = 0.016f,
                    simTime = (90 + it) * 0.016f,
                    params = params,
                    surface = field,
                    buoyancy = solver,
                    invertPitch = false
                )
            }
        }
        assertEquals("Low throttle over water should execute flared lagoon splashdown", ActiveDomain.SEAPLANE_WATER, plane.domain)
        assertTrue("Splashdown should spawn a floating seaplane body", plane.boatBody != null)
    }

    @Test
    fun raceDirector_startsChampionshipAndSpawns4Racers() {
        val field = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        field.stepFftSpectrum(0f, params)
        val solver = BuoyancySolver()
        val director = RaceDirector()

        director.startRace(
            event = RaceEventCatalog.byId("boat_training"),
            mode = RacePlayMode.CHAMPIONSHIP,
            buoyancy = solver,
            surface = field,
            params = params,
            simTime = 0f
        )
        assertEquals(4, director.racers.size)
        assertEquals(4, solver.bodies.count { it.kind == PropKind.BOAT })

        val gov = AdaptiveFrameGovernor(QualityTier.HIGH)
        gov.recordFrame(0.016f, autoEnabled = true, manualTier = QualityTier.HIGH)
        assertEquals(QualityTier.HIGH, gov.effectiveTier)
        assertEquals(SimulationMode.COASTAL_SHORE, params.mode)
    }

    @Test
    fun startupMeshesAndTitleBackdropSimulation_completeWithoutCrashing() {
        val tunnelCat = VesselMeshBuilder.TriBuilder().also(RacingCraftMeshes::appendTunnelCatHull)
        assertTrue("Tunnel Cat hull should emit vertices", tunnelCat.vertexCount > 100)

        val seaplaneFloats = VesselMeshBuilder.TriBuilder().also(RacingCraftMeshes::appendSeaplanePontoons)
        assertTrue("Seaplane pontoons should emit vertices", seaplaneFloats.vertexCount > 100)

        val clipGeo = ClipmapBuilder.build(rings = 8, segments = 40, baseSpacing = 0.72f)
        assertTrue("Clipmap water mesh should be non-empty", clipGeo.indices.isNotEmpty())

        val surface = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        surface.ensureCoastalBaked()
        val buoyancy = BuoyancySolver()
        val splash = WaveImpactSplashSolver()
        val flock = ArchipelagoProps.ReefFishFlock()
        val director = RaceDirector()
        director.startTitleBackdrop(buoyancy, surface, params, 0f)

        var simTime = 0f
        val dt = 0.016f
        repeat(30) {
            simTime += dt
            surface.stepFftSpectrum(simTime, params)
            surface.stepCoastalSwash(dt, simTime, params, buoyancy.bodies)
            director.stepPreBuoyancy(dt, 0f, 0f, false)
            buoyancy.step(dt, simTime, params, surface, BoatControlInput())
            director.stepPostBuoyancy(dt, simTime, params, surface, buoyancy)
            splash.step(dt, simTime, params, surface, buoyancy)
            flock.update(simTime, surface)
        }
        val telemetry = director.buildTelemetry()
        assertFalse(telemetry.playerX.isNaN())
        assertFalse(telemetry.playerZ.isNaN())
        assertTrue(telemetry.racers.isNotEmpty())
    }

    @Test
    fun waypointBeaconRoofArrowAndTrailStakeMeshes_emitValidGeometry() {
        val beacon = VesselMeshBuilder.TriBuilder().also(RacePropMeshes::appendBeaconSpire)
        val roofArrow = VesselMeshBuilder.TriBuilder().also(RacePropMeshes::appendRoofWaypointArrow)
        val stake = VesselMeshBuilder.TriBuilder().also(RacePropMeshes::appendTrailStake)

        assertTrue("Dual-sheath sky beacon should emit vertices, got ${beacon.vertexCount}", beacon.vertexCount >= 24)
        assertTrue("3D roof directional arrow should emit vertices, got ${roofArrow.vertexCount}", roofArrow.vertexCount >= 24)
        assertTrue("Jungle trail stake should emit vertices, got ${stake.vertexCount}", stake.vertexCount >= 18)
    }

    @Test
    fun islandTrailPath_buildsWornMuddyJungleTrackAndStakesForIslandRaces() {
        val trail = IslandTrailPath.ActiveTrailData()
        val landEvents = listOf("land_training", "land_amateur", "land_pro")
        for (id in landEvents) {
            val ev = RaceEventCatalog.byId(id)
            IslandTrailPath.rebuildForEvent(ev, trail)
            assertTrue("$id should generate muddy trail segments", trail.segmentCount > 0)
            assertTrue("$id should place weathered trail stakes", trail.stakes.isNotEmpty())

            // Midpoint of first segment must be on trail, and offsetting by ~0.98m hits a tire rut
            val ax = trail.segmentsUniform[0]
            val az = trail.segmentsUniform[1]
            val bx = trail.segmentsUniform[2]
            val bz = trail.segmentsUniform[3]
            val mx = 0.5f * (ax + bx)
            val mz = 0.5f * (az + bz)
            val centerSample = trail.sampleWear(mx, mz)
            assertTrue("Segment midpoint should register onTrail", centerSample.onTrail)
            assertFalse("Trail bump must be finite", centerSample.rutBumpY.isNaN())

            val dx = bx - ax
            val dz = bz - az
            val len = hypot(dx, dz).coerceAtLeast(1e-3f)
            val rx = mx + (-dz / len) * 0.98f
            val rz = mz + (dx / len) * 0.98f
            val rutSample = trail.sampleWear(rx, rz)
            assertTrue("Offsetting +/-0.98m from centerline should land in a muddy rut", rutSample.onTrail && rutSample.inRut)
        }

        // Free cruise (null event) should also provide a scenic Haven Highlands trail
        IslandTrailPath.rebuildForEvent(null, trail)
        assertTrue("Free cruise scenic trail should have segments", trail.segmentCount > 0)
    }

    @Test
    fun vehicleCapsizePhysics_rocksBackUprightAndRecoverFlipsInPlace() {
        // 1. Verify interactive rock-to-right alternating left/right fills progress to 1.0 and rights vehicle
        var progress = 0f
        var lastDir = 0
        var righted = false
        val inputs = listOf(-0.9f, 0.9f, -0.9f, 0.9f, -0.9f)
        for (steer in inputs) {
            val res = VehicleCapsizePhysics.stepInteractiveRockRecovery(
                steerInput = steer,
                isPlayer = true,
                dt = 0.1f,
                currentProgress = progress,
                lastDir = lastDir,
                capsizeTimer = 1.0f
            )
            progress = res.progress
            lastDir = res.lastDir
            if (res.rightedNow) {
                righted = true
                break
            }
        }
        assertTrue("Alternating left/right thumbstick rocks should flip capsized vehicle back upright", righted)

        // 2. Verify high-speed hard cut in storm conditions generates significant destabilizing overturn torque
        val stormParams = SimulationParams.forPreset(SimulationPreset.ATLANTIC_STORM)
        val field = WaterSurfaceField()
        field.stepFftSpectrum(0f, stormParams)
        val solver = BuoyancySolver()
        val boat = solver.spawnRacingBoat(
            racerIndex = 0,
            liveryIndex = 0,
            craftId = CraftId.JET_SKI,
            vesselType = VesselType.JET_SKI,
            x = 0f,
            z = 45f,
            yaw = 0f,
            speedMul = 1f,
            handleMul = 1f,
            boostMul = 1f,
            surface = field,
            params = stormParams,
            simTime = 0f
        ).apply {
            inputSteer = 1.0f
            boostActive = true
            planingFactor = 1.0f
        }
        val (rollTorque, _, cause) = VehicleCapsizePhysics.computeBoatDestabilizingTorques(
            body = boat,
            spec = BoatHullProfile.specFor(VesselType.JET_SKI),
            fwdSpeed = 24.0f,
            sinY = 0f,
            cosY = 1f,
            windDirX = 1f,
            windDirZ = 0f,
            waveRollSlope = 0.42f,
            wavePitchSlope = 0.10f,
            simTime = 1.0f,
            params = stormParams
        )
        assertTrue("Reckless full-lock boost cut in storm should inject strong roll torque, got $rollTorque", abs(rollTorque) > 12f)
        assertTrue("Destabilizing torque should report a physics cause", !cause.isNullOrBlank())

        // 3. Verify RaceDirector.recoverPlayer flips a capsized craft upright right in place
        val director = RaceDirector()
        director.startRace(
            event = RaceEventCatalog.byId("boat_training"),
            mode = RacePlayMode.TIME_TRIAL,
            buoyancy = solver,
            surface = field,
            params = stormParams,
            simTime = 0f
        )
        val player = director.racers.first()
        val startX = player.x
        val startZ = player.z
        player.isCapsized = true
        player.roll = 3.0f
        player.boatBody?.isCapsized = true
        player.boatBody?.roll = 3.0f

        director.recoverPlayer(solver, field, stormParams, 1.0f)
        assertFalse("recoverPlayer should clear capsized state immediately", player.isCapsized)
        assertTrue("recoverPlayer should flip craft upright in place", hypot(player.x - startX, player.z - startZ) < 1.0f)
        assertTrue("recoverPlayer should level roll angle", abs(player.roll) < 0.05f)
    }

    @Test
    fun adaptiveFrameGovernor_targets60FpsAndHandlesManualPresets() {
        val gov = AdaptiveFrameGovernor()
        assertEquals("Default tier should be Balanced (MEDIUM)", QualityTier.MEDIUM, gov.effectiveTier)
        assertEquals("Performance", QualityTier.LOW.label)
        assertEquals("Balanced", QualityTier.MEDIUM.label)
        assertEquals("Ultra", QualityTier.HIGH.label)

        // Sustained 40 FPS (25 ms/frame) past initial 1.2s warmup + 1.2s rolling window should step down to Performance (LOW)
        var steppedDown = false
        repeat(110) {
            if (gov.recordFrame(0.025f, autoEnabled = true, manualTier = QualityTier.MEDIUM)) {
                steppedDown = true
            }
        }
        assertTrue("Governor should step down below 53 FPS", steppedDown)
        assertEquals(QualityTier.LOW, gov.effectiveTier)

        // Sustained 60+ FPS (16 ms/frame) past 1.5s cooldown + 1.2s window should step back up to Balanced (MEDIUM)
        var steppedUp = false
        repeat(200) {
            if (gov.recordFrame(0.016f, autoEnabled = true, manualTier = QualityTier.MEDIUM)) {
                steppedUp = true
            }
        }
        assertTrue("Governor should step up above 58.5 FPS", steppedUp)
        assertEquals(QualityTier.MEDIUM, gov.effectiveTier)

        // Manual preset override when autoEnabled = false should switch immediately and return true
        val changed = gov.recordFrame(0.016f, autoEnabled = false, manualTier = QualityTier.HIGH)
        assertTrue("Manual tier change should signal dirty", changed)
        assertEquals(QualityTier.HIGH, gov.effectiveTier)
    }

    @Test
    fun islandTrailPath_computesEnclosingBoundsUniformAabb() {
        val trail = IslandTrailPath.ActiveTrailData()
        val ev = RaceEventCatalog.byId("land_amateur")
        IslandTrailPath.rebuildForEvent(ev, trail)
        assertTrue("Trail must have active segments", trail.segmentCount > 0)

        val minX = trail.boundsUniform[0]
        val minZ = trail.boundsUniform[1]
        val maxX = trail.boundsUniform[2]
        val maxZ = trail.boundsUniform[3]
        assertTrue("AABB maxX > minX", maxX > minX)
        assertTrue("AABB maxZ > minZ", maxZ > minZ)

        for (i in 0 until trail.segmentCount) {
            val base = i * 4
            val ax = trail.segmentsUniform[base]
            val az = trail.segmentsUniform[base + 1]
            val bx = trail.segmentsUniform[base + 2]
            val bz = trail.segmentsUniform[base + 3]
            assertTrue("Segment $i A within padded AABB", ax in minX..maxX && az in minZ..maxZ)
            assertTrue("Segment $i B within padded AABB", bx in minX..maxX && bz in minZ..maxZ)
        }
    }

    @Test
    fun fftAndWakeCompaction_amortizedStepAndActiveWakeBoundsWorkCleanly() {
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        val fft = FftOceanSpectrum()
        // Stride = 2 executes on first call and every 2nd call thereafter, emitting finite waves
        fft.step(1.0f, params, stepStride = 2)
        val h1 = fft.height0[0]
        assertFalse(h1.isNaN())
        fft.step(1.016f, params, stepStride = 2) // amortized skip
        assertEquals(h1, fft.height0[0], 1e-6f)
        fft.step(1.032f, params, stepStride = 2) // recomputed
        assertFalse(fft.height0[0].isNaN())

        // Compact active Kelvin wake nodes only
        val field = WaterSurfaceField()
        field.syncWakeUniforms(simTime = 1.0f)
        assertEquals("Fresh surface has 0 active wake nodes", 0, field.activeWakeNodeCount)

        field.injectWakeNode(x = 10f, z = 20f, fwdX = 0f, fwdZ = 1f, simTime = 1.0f, speedNorm = 0.8f)
        field.injectWakeNode(x = 12f, z = 24f, fwdX = 0f, fwdZ = 1f, simTime = 1.2f, speedNorm = 0.9f)
        field.syncWakeUniforms(simTime = 1.3f)
        assertEquals("Two recent wake nodes should be packed into active count", 2, field.activeWakeNodeCount)

        // Advance well past wake lifetime so all nodes expire and compact back to 0
        field.syncWakeUniforms(simTime = 40.0f)
        assertEquals("Expired wake nodes should compact to 0", 0, field.activeWakeNodeCount)
    }
}
