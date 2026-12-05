package com.example

import com.example.data.local.RacingRepository
import com.example.engine.gl.CovePlacements
import com.example.engine.model.ActiveDomain
import com.example.engine.model.ArchipelagoDef
import com.example.engine.model.MedalTier
import com.example.engine.model.RacePhase
import com.example.engine.model.RacePlayMode
import com.example.engine.model.SimulationParams
import com.example.engine.model.SimulationPreset
import com.example.engine.physics.BoatControlInput
import com.example.engine.physics.BuoyancySolver
import com.example.engine.physics.WaterSurfaceField
import com.example.engine.racing.RaceDirector
import com.example.engine.racing.RaceEventCatalog
import com.example.engine.racing.RaceFeedbackEvent
import com.example.engine.racing.RacerEntity
import com.example.engine.racing.SeaplaneController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/**
 * Automated headless playtest simulation verifying spawn safety, countdown grid holds,
 * full multi-domain race completion, feedback events, capsize safety, wrong-way detection,
 * and incremental progression rewards.
 */
class PlaytestSimulationTest {

    @Test
    fun allSixteenEvents_spawnSafelyAndHoldAerialFormationDuringCountdown() {
        val surface = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        surface.ensureCoastalBaked()
        surface.stepFftSpectrum(0f, params)

        for (event in RaceEventCatalog.allEvents) {
            val buoyancy = BuoyancySolver()
            val director = RaceDirector()
            director.startRace(
                event = event,
                mode = RacePlayMode.CHAMPIONSHIP,
                buoyancy = buoyancy,
                surface = surface,
                params = params,
                simTime = 0f
            )

            assertEquals("${event.id} should spawn 4 racers", 4, director.racers.size)
            assertEquals("${event.id} should begin in COUNTDOWN", RacePhase.COUNTDOWN, director.phase)

            for (r in director.racers) {
                assertFalse("${event.id} racer ${r.index} x is NaN", r.x.isNaN())
                assertFalse("${event.id} racer ${r.index} y is NaN", r.y.isNaN())
                assertFalse("${event.id} racer ${r.index} z is NaN", r.z.isNaN())

                val terrainH = ArchipelagoDef.evalTerrainHeight(r.x, r.z)
                when (event.startDomain) {
                    ActiveDomain.BOAT, ActiveDomain.SEAPLANE_WATER -> {
                        assertTrue(
                            "${event.id} water racer ${r.index} spawned too shallow: terrainH=$terrainH",
                            terrainH < 0.05f
                        )
                    }
                    ActiveDomain.ISLAND_ATV, ActiveDomain.ON_FOOT, ActiveDomain.WING_CHUTE -> {
                        assertTrue(
                            "${event.id} land racer ${r.index} spawned in water: terrainH=$terrainH",
                            terrainH >= 0.05f
                        )
                        for (rock in CovePlacements.coveRockObstacles) {
                            val dist = hypot(r.x - rock.x, r.z - rock.z)
                            assertTrue(
                                "${event.id} racer ${r.index} overlaps rock (${rock.x}, ${rock.z}) dist=$dist",
                                dist >= rock.radius + 1.4f
                            )
                        }
                    }
                    ActiveDomain.SEAPLANE_AIR -> {
                        assertTrue(
                            "${event.id} airborne racer ${r.index} too low: y=${r.y}",
                            r.y >= 16f
                        )
                        assertEquals(0f, r.vx, 1e-4f)
                        assertEquals(0f, r.vz, 1e-4f)
                    }
                }
            }

            if (event.startDomain == ActiveDomain.SEAPLANE_AIR) {
                var simTime = 0f
                val dt = 0.02f
                // 2.0s into 3.2s countdown -> still holding stationary formation
                repeat(100) {
                    simTime += dt
                    director.stepPreBuoyancy(dt, 0f, 0f, false, 0.78f)
                    buoyancy.step(dt, simTime, params, surface, BoatControlInput())
                    director.stepPostBuoyancy(dt, simTime, params, surface, buoyancy)
                }
                assertEquals(RacePhase.COUNTDOWN, director.phase)
                for (r in director.racers) {
                    assertEquals("${event.id} racer ${r.index} drifted during countdown", 0f, hypot(r.vx, r.vz), 1e-3f)
                }

                // Advance another 1.5s past GO! -> launches forward in formation
                repeat(75) {
                    simTime += dt
                    director.stepPreBuoyancy(dt, 0f, 0f, false, 0.85f)
                    buoyancy.step(dt, simTime, params, surface, BoatControlInput())
                    director.stepPostBuoyancy(dt, simTime, params, surface, buoyancy)
                }
                assertEquals("${event.id} should transition to RACING on GO", RacePhase.RACING, director.phase)
                for (r in director.racers) {
                    assertTrue(
                        "${event.id} airborne racer ${r.index} should launch at > 20 m/s, got ${hypot(r.vx, r.vz)}",
                        hypot(r.vx, r.vz) > 20f
                    )
                }
            }
        }
    }

    @Test
    fun headlessAutopilot_completesBoatLandAirAndMixedRacesWithValidRewards() {
        val eventIds = listOf("boat_training", "land_training", "air_training", "mixed_pro")

        for (eventId in eventIds) {
            val event = RaceEventCatalog.byId(eventId)
            val surface = WaterSurfaceField()
            val params = SimulationParams.forPreset(event.weatherPreset)
            surface.ensureCoastalBaked()
            surface.stepFftSpectrum(0f, params)
            val buoyancy = BuoyancySolver()
            val director = RaceDirector()
            director.startRace(
                event = event,
                mode = RacePlayMode.CHAMPIONSHIP,
                buoyancy = buoyancy,
                surface = surface,
                params = params,
                simTime = 0f
            )

            val eventsSeen = mutableListOf<RaceFeedbackEvent>()
            val domainsVisited = mutableSetOf<ActiveDomain>()
            var simTime = 0f
            val dt = 0.02f
            val maxTicks = 12000 // up to 240s simulated time

            for (tick in 0 until maxTicks) {
                val tel = director.buildTelemetry()
                domainsVisited.add(tel.activeDomain)
                if (tel.phase == RacePhase.FINISHED) break

                val dx = tel.nextGateX - tel.playerX
                val dz = tel.nextGateZ - tel.playerZ
                val desiredYaw = atan2(dx, dz)
                var yawDiff = desiredYaw - tel.playerYawRad
                while (yawDiff > PI) yawDiff -= (2.0 * PI).toFloat()
                while (yawDiff < -PI) yawDiff += (2.0 * PI).toFloat()

                val steer = (-yawDiff * 1.9f).coerceIn(-1f, 1f)
                val turnFactor = (1f - abs(yawDiff) / 2.2f).coerceIn(0.45f, 1f)
                val throttle: Float
                val airThrottle: Float

                if (tel.activeDomain == ActiveDomain.SEAPLANE_AIR) {
                    val altDelta = tel.nextGateY - tel.playerY
                    throttle = (altDelta / 12f).coerceIn(-0.65f, 0.85f)
                    airThrottle = 0.88f
                } else {
                    throttle = (0.96f * turnFactor).coerceIn(0.45f, 1f)
                    airThrottle = 0.86f
                }
                val boost = abs(yawDiff) < 0.25f && tel.boostCharge > 0.45f

                simTime += dt
                if (tick % 4 == 0) {
                    surface.stepFftSpectrum(simTime, params)
                }
                director.stepPreBuoyancy(dt, throttle, steer, boost, airThrottle)
                buoyancy.step(dt, simTime, params, surface, BoatControlInput(throttle = throttle, steer = steer))
                director.stepPostBuoyancy(dt, simTime, params, surface, buoyancy)

                while (true) {
                    val ev = director.feedbackEvents.poll() ?: break
                    eventsSeen.add(ev)
                }
            }

            val finalTel = director.buildTelemetry()
            assertEquals("$eventId autopilot must finish the race", RacePhase.FINISHED, finalTel.phase)
            val summary = finalTel.finishedResult
            assertNotNull("$eventId should produce RaceResultSummary", summary)
            assertTrue("$eventId finish time should be positive", summary!!.finishTimeSec > 4f)
            assertTrue("$eventId baseFinishCredits > 0", summary.baseFinishCredits >= 60)
            assertTrue("$eventId total credits >= base", summary.creditsEarned >= summary.baseFinishCredits)

            assertTrue("$eventId should emit CountdownTick", eventsSeen.any { it is RaceFeedbackEvent.CountdownTick })
            assertTrue("$eventId should emit RaceGo", eventsSeen.any { it is RaceFeedbackEvent.RaceGo })
            assertTrue("$eventId should emit RaceFinished", eventsSeen.any { it is RaceFeedbackEvent.RaceFinished })
            if (eventId == "mixed_pro") {
                assertTrue("$eventId should visit multiple domains via hot-swaps, got $domainsVisited", domainsVisited.size >= 3)
                assertTrue("$eventId should emit HotSwapBlast", eventsSeen.any { it is RaceFeedbackEvent.HotSwapBlast })
            } else {
                assertTrue("$eventId should emit GateCleared", eventsSeen.any { it is RaceFeedbackEvent.GateCleared })
            }
        }
    }

    @Test
    fun airborneSeaplaneCapsize_maintainsSafeAltitudeAndRecoversUpright() {
        val surface = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.ATLANTIC_STORM)
        surface.ensureCoastalBaked()
        surface.stepFftSpectrum(0f, params)
        val buoyancy = BuoyancySolver()

        val plane = RacerEntity(
            index = 0,
            name = "Pilot",
            isPlayer = true,
            liveryIndex = 0
        ).apply {
            domain = ActiveDomain.SEAPLANE_AIR
            x = 0f
            y = 11f
            z = 80f
            vx = 0f
            vz = 26f
            yaw = 0f
            pitch = -0.38f
            roll = PI.toFloat()
            isCapsized = true
            capsizeCause = "STORM GUST WING-FLIP"
            airThrottle = 0.55f
        }

        val dt = 0.02f
        var simTime = 0f
        var sawRighted = false
        repeat(220) { // 4.4s (2.2s interactive rock window + ~1.8s aerodynamic auto-level assist)
            simTime += dt
            SeaplaneController.stepAirborne(
                racer = plane,
                dt = dt,
                simTime = simTime,
                params = params,
                surface = surface,
                buoyancy = buoyancy,
                invertPitch = false
            )
            val waterY = surface.sampleWater(plane.x, plane.z, simTime, params).height
            val terrainY = ArchipelagoDef.evalTerrainHeight(plane.x, plane.z)
            val floorY = max(waterY, terrainY)
            assertFalse("Seaplane y became NaN", plane.y.isNaN())
            assertTrue(
                "Capsized seaplane dipped dangerously close to surface: y=${plane.y}, floor=$floorY",
                plane.y >= floorY + 1.5f
            )
            if (plane.justRightedFromCapsize) {
                sawRighted = true
            }
        }
        assertFalse("Seaplane auto-level assist should right capsized aircraft within 4.4s", plane.isCapsized)
        assertTrue("Seaplane should signal justRightedFromCapsize", sawRighted)
    }

    @Test
    fun wrongWayAlert_triggersWhenFacingOppositeGateAndClearsWhenCorrected() {
        val surface = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        surface.ensureCoastalBaked()
        surface.stepFftSpectrum(0f, params)
        val buoyancy = BuoyancySolver()
        val director = RaceDirector()

        director.startRace(
            event = RaceEventCatalog.byId("boat_training"),
            mode = RacePlayMode.TIME_TRIAL,
            buoyancy = buoyancy,
            surface = surface,
            params = params,
            simTime = 0f
        )

        val dt = 0.02f
        var simTime = 0f
        // Clear 3.2s countdown
        repeat(170) {
            simTime += dt
            director.stepPreBuoyancy(dt, 0f, 0f, false)
            buoyancy.step(dt, simTime, params, surface, BoatControlInput())
            director.stepPostBuoyancy(dt, simTime, params, surface, buoyancy)
        }
        assertEquals(RacePhase.RACING, director.phase)

        // Drive away from Gate 0 (+PI opposite bearing) for 2.2s
        val player = director.player()!!
        val startTel = director.buildTelemetry()
        val gateBearing = atan2(startTel.nextGateX - player.x, startTel.nextGateZ - player.z)
        val wrongYaw = gateBearing + PI.toFloat()
        player.yaw = wrongYaw
        player.boatBody?.yaw = wrongYaw

        repeat(110) {
            simTime += dt
            director.stepPreBuoyancy(dt, 1.0f, 0f, false)
            buoyancy.step(dt, simTime, params, surface, BoatControlInput(throttle = 1f, steer = 0f))
            director.stepPostBuoyancy(dt, simTime, params, surface, buoyancy)
        }
        assertTrue("Wrong-way warning should activate when moving away from next gate", director.buildTelemetry().isWrongWay)

        // Point directly toward Gate 0 and drive forward for 1.0s
        val midTel = director.buildTelemetry()
        val correctYaw = atan2(midTel.nextGateX - player.x, midTel.nextGateZ - player.z)
        player.yaw = correctYaw
        player.boatBody?.yaw = correctYaw

        repeat(50) {
            simTime += dt
            director.stepPreBuoyancy(dt, 1.0f, 0f, false)
            buoyancy.step(dt, simTime, params, surface, BoatControlInput(throttle = 1f, steer = 0f))
            director.stepPostBuoyancy(dt, simTime, params, surface, buoyancy)
        }
        assertFalse("Wrong-way warning should clear promptly once facing the gate", director.buildTelemetry().isWrongWay)
    }

    @Test
    fun firstClearMedalBonus_awardsIncrementalCumulativeCreditsOnly() {
        assertEquals(60, RacingRepository.computeFirstClearMedalBonus(0, MedalTier.BRONZE.rank))
        assertEquals(120, RacingRepository.computeFirstClearMedalBonus(0, MedalTier.SILVER.rank))
        assertEquals(200, RacingRepository.computeFirstClearMedalBonus(0, MedalTier.GOLD.rank))
        assertEquals(60, RacingRepository.computeFirstClearMedalBonus(MedalTier.BRONZE.rank, MedalTier.SILVER.rank))
        assertEquals(140, RacingRepository.computeFirstClearMedalBonus(MedalTier.BRONZE.rank, MedalTier.GOLD.rank))
        assertEquals(80, RacingRepository.computeFirstClearMedalBonus(MedalTier.SILVER.rank, MedalTier.GOLD.rank))
        assertEquals(0, RacingRepository.computeFirstClearMedalBonus(MedalTier.GOLD.rank, MedalTier.GOLD.rank))
        assertEquals(0, RacingRepository.computeFirstClearMedalBonus(MedalTier.GOLD.rank, MedalTier.BRONZE.rank))
        assertEquals(0, RacingRepository.computeFirstClearMedalBonus(MedalTier.SILVER.rank, MedalTier.SILVER.rank))
    }

    @Test
    fun coachTip_showsDuringCountdownOnlyAndDismissesCleanly() {
        val surface = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        surface.ensureCoastalBaked()
        surface.stepFftSpectrum(0f, params)
        val buoyancy = BuoyancySolver()
        val director = RaceDirector()

        // Free Cruise starts without floating tutorial boxes obscuring the ocean
        director.startFreeCruise(
            initialDomain = ActiveDomain.BOAT,
            buoyancy = buoyancy,
            surface = surface,
            params = params,
            simTime = 0f
        )
        assertEquals(null, director.buildTelemetry().coachTip)

        // Training race shows tip during countdown, supports early tap-to-dismiss
        director.startRace(
            event = RaceEventCatalog.byId("boat_training"),
            mode = RacePlayMode.TIME_TRIAL,
            buoyancy = buoyancy,
            surface = surface,
            params = params,
            simTime = 1f
        )
        assertEquals(RacePhase.COUNTDOWN, director.phase)
        assertTrue(
            "Training race should show coach tip during countdown",
            !director.buildTelemetry().coachTip.isNullOrBlank()
        )
        director.dismissCoachTip()
        assertEquals(null, director.buildTelemetry().coachTip)

        // Restarting without dismissing clears tip automatically the moment countdown finishes
        director.startRace(
            event = RaceEventCatalog.byId("boat_training"),
            mode = RacePlayMode.TIME_TRIAL,
            buoyancy = buoyancy,
            surface = surface,
            params = params,
            simTime = 2f
        )
        assertTrue(!director.buildTelemetry().coachTip.isNullOrBlank())
        var simTime = 2f
        val dt = 0.02f
        repeat(170) { // > 3.2s countdown
            simTime += dt
            director.stepPreBuoyancy(dt, 0f, 0f, false)
            buoyancy.step(dt, simTime, params, surface, BoatControlInput())
            director.stepPostBuoyancy(dt, simTime, params, surface, buoyancy)
        }
        assertEquals(RacePhase.RACING, director.phase)
        assertEquals(null, director.buildTelemetry().coachTip)
    }
}
