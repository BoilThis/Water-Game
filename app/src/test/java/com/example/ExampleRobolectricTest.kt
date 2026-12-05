package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.engine.gl.OrbitCamera
import com.example.engine.model.CameraViewMode
import com.example.engine.model.PropKind
import com.example.engine.model.RaceDiscipline
import com.example.engine.model.SimulationMode
import com.example.engine.model.SimulationParams
import com.example.engine.model.SimulationPreset
import com.example.engine.model.VesselType
import com.example.engine.physics.BoatHullProfile
import com.example.engine.physics.BuoyantBody
import com.example.engine.physics.WaterSurfaceField
import com.example.ui.RaceModeSelectScreen
import com.example.ui.RacingUiState
import com.example.ui.TitleScreenOverlay
import com.example.ui.theme.TideForgeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `orbitCamera captainFpv locks eye to helm for all racing vessel classes`() {
        val camera = OrbitCamera()
        camera.setViewport(1080, 1920)
        val surface = WaterSurfaceField()
        val params = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE)
        surface.stepFftSpectrum(0f, params)

        camera.applyViewMode(CameraViewMode.CAPTAIN_FPV, SimulationMode.COASTAL_SHORE)
        assertEquals(OrbitCamera.FPV_NEAR_PLANE, camera.nearPlane, 1e-5f)

        val expectedEye = FloatArray(3)
        for (vessel in VesselType.entries) {
            val spec = BoatHullProfile.specFor(vessel)
            val boat = BuoyantBody(
                id = 1,
                kind = PropKind.BOAT,
                x = 4f,
                y = 0.2f,
                z = 42f,
                yaw = 0.35f,
                pitch = 0.04f,
                roll = -0.03f,
                radius = spec.radius,
                halfLength = spec.halfLength,
                halfWidth = spec.halfWidth,
                buoyancyOffset = spec.baseBuoyancyOffset,
                mass = spec.baseMass,
                vesselType = vessel
            )
            camera.update(0.016f, 0f, params, surface, boat)
            BoatHullProfile.localToWorld(
                spec.captainHelm.eyeLocalX,
                spec.captainHelm.eyeLocalY,
                spec.captainHelm.eyeLocalZ,
                boat.x, boat.y, boat.z,
                sin(boat.yaw), cos(boat.yaw),
                sin(boat.pitch), cos(boat.pitch),
                sin(boat.roll), cos(boat.roll),
                expectedEye
            )
            assertEquals("${vessel.name} FPV eye X", expectedEye[0], camera.camPos[0], 1e-4f)
            assertEquals("${vessel.name} FPV eye Y", expectedEye[1], camera.camPos[1], 1e-4f)
            assertEquals("${vessel.name} FPV eye Z", expectedEye[2], camera.camPos[2], 1e-4f)
        }
    }

    @Test
    fun `titleScreenOverlay displays primary racing CTAs and triggers callbacks`() {
        var raceModesClicked = false
        var freeCruiseClicked = false
        var garageClicked = false
        var debugClicked = false

        composeTestRule.setContent {
            TideForgeTheme {
                TitleScreenOverlay(
                    state = RacingUiState(),
                    onOpenRaceModes = { raceModesClicked = true },
                    onOpenFreeCruise = { freeCruiseClicked = true },
                    onOpenGarage = { garageClicked = true },
                    onOpenDebugConfig = { debugClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("title_race_modes_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("title_free_cruise_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("title_garage_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("title_debug_config_button").assertIsDisplayed().performClick()

        assertTrue(raceModesClicked)
        assertTrue(freeCruiseClicked)
        assertTrue(garageClicked)
        assertTrue(debugClicked)
    }

    @Test
    fun `raceModeSelectScreen displays all 4 disciplines and launches selected event`() {
        var selectedDisc: RaceDiscipline? = null
        var started = false

        composeTestRule.setContent {
            TideForgeTheme {
                RaceModeSelectScreen(
                    state = RacingUiState(),
                    onBack = {},
                    onSelectDiscipline = { selectedDisc = it },
                    onSelectTier = {},
                    onSelectPlayMode = {},
                    onOpenGarage = {},
                    onOpenDebugConfig = {},
                    onStartRace = { started = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("discipline_tab_boat").assertIsDisplayed()
        composeTestRule.onNodeWithTag("discipline_tab_land").assertIsDisplayed()
        composeTestRule.onNodeWithTag("discipline_tab_air").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("discipline_tab_mixed").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_race_button").assertIsDisplayed().performClick()

        assertEquals(RaceDiscipline.AIR, selectedDisc)
        assertTrue(started)
    }
}
