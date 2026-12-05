package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.RacingRepository
import com.example.engine.model.AppScreen
import com.example.engine.model.CraftCategory
import com.example.engine.model.CraftId
import com.example.engine.model.DifficultyTier
import com.example.engine.model.RaceDiscipline
import com.example.ui.DebugConfigScreen
import com.example.ui.FullArchipelagoMapModal
import com.example.ui.GarageScreenOverlay
import com.example.ui.PodiumResultsOverlay
import com.example.ui.RaceModeSelectScreen
import com.example.ui.RacingHud
import com.example.ui.RacingViewModel
import com.example.ui.TitleScreenOverlay
import com.example.ui.WaterViewport
import com.example.ui.theme.TideForgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            TideForgeTheme {
                TideForgeRacingApp()
            }
        }
    }
}

@Composable
fun TideForgeRacingApp(
    viewModel: RacingViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppPaused()
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Persistent Live 3D OpenGL ES 3.0 Archipelago Backdrop & Racing Viewport
        WaterViewport(
            renderer = viewModel.renderer,
            touchMode = state.touchMode,
            cameraViewMode = state.params.cameraViewMode,
            isRacingActive = state.screen == AppScreen.RACING && !state.showPauseModal && !state.showFullMap,
            onOrbit = viewModel::onOrbit,
            onZoom = viewModel::onZoom,
            onStir = viewModel::onStir,
            onResetCamera = viewModel::resetCamera
        )

        // Primary Screen Overlay
        when (state.screen) {
            AppScreen.TITLE -> {
                TitleScreenOverlay(
                    state = state,
                    onOpenRaceModes = { viewModel.openRaceModeSelect() },
                    onOpenFreeCruise = { viewModel.launchFreeCruise() },
                    onOpenGarage = { viewModel.openGarage() },
                    onOpenDebugConfig = { viewModel.toggleDebugConfig(true) }
                )
            }

            AppScreen.RACE_MODE_SELECT -> {
                RaceModeSelectScreen(
                    state = state,
                    onBack = viewModel::openTitle,
                    onSelectDiscipline = viewModel::selectDiscipline,
                    onSelectTier = viewModel::selectTier,
                    onSelectPlayMode = viewModel::selectPlayMode,
                    onOpenGarage = { craft -> viewModel.openGarage(craft) },
                    onOpenDebugConfig = { viewModel.toggleDebugConfig(true) },
                    onStartRace = viewModel::launchSelectedRace
                )
            }

            AppScreen.GARAGE -> {
                GarageScreenOverlay(
                    state = state,
                    onBack = viewModel::openTitle,
                    onPreviewCraft = viewModel::previewGarageCraft,
                    onEquipOrBuy = viewModel::equipOrBuyCraft,
                    onUpgradeStat = viewModel::upgradeGarageCraft
                )
            }

            AppScreen.RACING -> {
                RacingHud(
                    state = state,
                    telemetryFlow = viewModel.telemetry,
                    onThumbstickChanged = viewModel::setThumbstick,
                    onBoostChanged = viewModel::setBoostPressed,
                    onSeaplaneThrottleChanged = viewModel::setSeaplaneThrottle,
                    onCycleCamera = viewModel::cycleCameraView,
                    onRecover = viewModel::recoverPlayer,
                    onDismissCoachTip = viewModel::dismissCoachTip,
                    onOpenFullMap = { viewModel.toggleFullMap(true) },
                    onSwapDomain = viewModel::swapFreeCruiseDomain,
                    onSetPaused = viewModel::setPaused,
                    onSetAutoThrottle = viewModel::setAutoThrottle,
                    onRestart = viewModel::launchSelectedRace,
                    onOpenDebugConfig = { viewModel.toggleDebugConfig(true) },
                    onExitToMenu = viewModel::openTitle
                )
            }

            AppScreen.RESULTS -> {
                val result = state.lastCompletedResult
                if (result != null) {
                    val nextTier = DifficultyTier.entries.firstOrNull { it.index == result.tier.index + 1 }
                    val canAdvance = nextTier != null && state.isTierUnlocked(result.discipline, nextTier)
                    val targetCraft = when (result.discipline) {
                        RaceDiscipline.BOAT, RaceDiscipline.MIXED -> state.profile.boatCraftId()
                        RaceDiscipline.LAND -> state.profile.landCraftId()
                        RaceDiscipline.AIR -> state.profile.airCraftId()
                    }
                    val targetEntity = state.craftEntities[targetCraft]
                    val minUpgradeCost = if (targetEntity != null) {
                        listOf(
                            RacingRepository.upgradeCostForLevel(targetEntity.engineLevel),
                            RacingRepository.upgradeCostForLevel(targetEntity.handlingLevel),
                            RacingRepository.upgradeCostForLevel(targetEntity.boostLevel)
                        ).filter { it > 0 }.minOrNull() ?: Int.MAX_VALUE
                    } else Int.MAX_VALUE
                    val canAffordAnyCraft = CraftId.entries.any { craft ->
                        !state.isCraftUnlocked(craft) && state.profile.credits >= craft.unlockCost
                    }
                    val canAffordUpgrade = state.profile.credits >= minUpgradeCost || canAffordAnyCraft

                    PodiumResultsOverlay(
                        result = result,
                        canLaunchNextTier = canAdvance,
                        canAffordGarageUpgrade = canAffordUpgrade,
                        onRematch = viewModel::launchRematch,
                        onNextTier = viewModel::launchNextTierAfterResult,
                        onOpenGarage = { viewModel.openGarage(targetCraft) },
                        onRaceModes = { viewModel.openRaceModeSelect(result.discipline) },
                        onTitle = viewModel::openTitle
                    )
                } else {
                    TitleScreenOverlay(
                        state = state,
                        onOpenRaceModes = { viewModel.openRaceModeSelect() },
                        onOpenFreeCruise = { viewModel.launchFreeCruise() },
                        onOpenGarage = { viewModel.openGarage() },
                        onOpenDebugConfig = { viewModel.toggleDebugConfig(true) }
                    )
                }
            }
        }

        // Full 1.6 km Archipelago Map Modal
        if (state.showFullMap) {
            FullArchipelagoMapModal(
                state = state,
                telemetryFlow = viewModel.telemetry,
                onClose = { viewModel.toggleFullMap(false) },
                onWarpTo = { x, z, domain -> viewModel.teleportToMapCoords(x, z, domain) }
            )
        }

        // Tabbed Settings & Tuning Modal
        if (state.showDebugConfig) {
            DebugConfigScreen(
                state = state,
                telemetryFlow = viewModel.telemetry,
                onClose = { viewModel.toggleDebugConfig(false) },
                onSelectTab = viewModel::selectDebugTab,
                onUpdateParams = viewModel::updateParams,
                onApplyWeatherPreset = viewModel::applyWeatherPreset,
                onSetQualityTier = viewModel::setQualityTier,
                onSetAutoQuality = viewModel::setAutoQuality,
                onResetCamera = viewModel::resetCamera,
                onTeleport = { x, z, domain -> viewModel.teleportToMapCoords(x, z, domain) },
                onSwapDomain = viewModel::swapFreeCruiseDomain,
                onSetInvertPitch = viewModel::setInvertPitch,
                onSetAutoThrottle = viewModel::setAutoThrottle,
                onSetAudioEnabled = viewModel::setAudioEnabled,
                onSetAudioVolume = viewModel::setAudioVolume,
                onSetHapticsEnabled = viewModel::setHapticsEnabled,
                onSetCameraShakeEnabled = viewModel::setCameraShakeEnabled,
                onSetAiOverride = viewModel::setAiDifficultyOverride,
                onUnlockAll = viewModel::debugUnlockAll,
                onAddCredits = viewModel::debugAddCredits,
                onResetSave = viewModel::debugResetSave
            )
        }
    }
}
