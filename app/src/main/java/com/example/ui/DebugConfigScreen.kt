package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.model.ActiveDomain
import com.example.engine.model.ArchipelagoDef
import com.example.engine.model.DebugConfigTab
import com.example.engine.model.DifficultyTier
import com.example.engine.model.EngineTelemetry
import com.example.engine.model.QualityTier
import com.example.engine.model.SimulationParams
import com.example.engine.model.SimulationPreset
import kotlinx.coroutines.flow.StateFlow
import com.example.ui.theme.AbyssalSlate
import com.example.ui.theme.BuoySafetyAmber
import com.example.ui.theme.GlassHairlineBorder
import com.example.ui.theme.GlassPanelElevated
import com.example.ui.theme.GlassPanelSurface
import com.example.ui.theme.IceWhite
import com.example.ui.theme.OceanicCyan
import com.example.ui.theme.RacingEmerald
import com.example.ui.theme.SeaMist
import com.example.ui.theme.ShallowReefTeal
import com.example.ui.theme.StormCoral

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebugConfigScreen(
    state: RacingUiState,
    telemetryFlow: StateFlow<EngineTelemetry>,
    onClose: () -> Unit,
    onSelectTab: (DebugConfigTab) -> Unit,
    onUpdateParams: ((SimulationParams) -> SimulationParams) -> Unit,
    onApplyWeatherPreset: (SimulationPreset) -> Unit,
    onSetQualityTier: (QualityTier) -> Unit,
    onSetAutoQuality: (Boolean) -> Unit,
    onResetCamera: () -> Unit,
    onTeleport: (Float, Float, ActiveDomain?) -> Unit,
    onSwapDomain: (ActiveDomain) -> Unit,
    onSetInvertPitch: (Boolean) -> Unit,
    onSetAutoThrottle: (Boolean) -> Unit,
    onSetAudioEnabled: (Boolean) -> Unit,
    onSetAudioVolume: (Float) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetCameraShakeEnabled: (Boolean) -> Unit,
    onSetAiOverride: (DifficultyTier?) -> Unit,
    onUnlockAll: () -> Unit,
    onAddCredits: () -> Unit,
    onResetSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onClose() }
    val telemetry by telemetryFlow.collectAsStateWithLifecycle()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AbyssalSlate.copy(alpha = 0.86f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = GlassPanelElevated,
            border = BorderStroke(1.2.dp, OceanicCyan.copy(alpha = 0.55f)),
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxSize()
                .testTag("debug_config_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "SETTINGS & TUNING",
                            style = MaterialTheme.typography.titleLarge,
                            color = IceWhite,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${telemetry.fps} FPS • ${"%.1f".format(telemetry.frameTimeMs)} ms • ${telemetry.qualityTier.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = OceanicCyan
                        )
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("debug_config_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Settings & Tuning", tint = IceWhite)
                    }
                }

                Spacer(Modifier.height(10.dp))

                // 5 Tabs: Controls, Perf, Ocean, Sky, Tools
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DebugConfigTab.entries.forEach { tab ->
                        val sel = tab == state.debugTab
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) OceanicCyan.copy(alpha = 0.24f) else GlassPanelSurface,
                            border = BorderStroke(1.dp, if (sel) OceanicCyan else GlassHairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clickable { onSelectTab(tab) }
                                .testTag("debug_tab_${tab.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sel) IceWhite else SeaMist,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Tab Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (state.debugTab) {
                        DebugConfigTab.CONTROLS -> {
                            Text("Driving & Flight Controls", style = MaterialTheme.typography.labelLarge, color = IceWhite, fontWeight = FontWeight.Bold)
                            DebugSwitchRow(
                                label = "Auto-Throttle Assist (Steer-Only)",
                                checked = state.autoThrottleEnabled,
                                onCheckedChange = onSetAutoThrottle,
                                testTag = "settings_toggle_auto_throttle"
                            )
                            Text(
                                text = "Automatically holds forward power on Boat, 4x4 ATV, and Foot so you can steer left/right effortlessly. Pull down on the stick to brake or reverse.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SeaMist
                            )
                            DebugSwitchRow(
                                label = "Invert Seaplane Pitch (Flight-Sim Pull-Back)",
                                checked = state.profile.invertPitch,
                                onCheckedChange = onSetInvertPitch,
                                testTag = "settings_toggle_invert_pitch"
                            )

                            Spacer(Modifier.height(4.dp))
                            Text("Audio & Sensory Feedback", style = MaterialTheme.typography.labelLarge, color = IceWhite, fontWeight = FontWeight.Bold)
                            DebugSwitchRow(
                                label = "Engine & Wave Sound Effects",
                                checked = state.audioEnabled,
                                onCheckedChange = onSetAudioEnabled,
                                testTag = "settings_toggle_audio"
                            )
                            if (state.audioEnabled) {
                                DebugSliderRow(
                                    label = "Master Sound Volume",
                                    valueText = "${(state.audioVolume * 100).toInt()}%",
                                    value = state.audioVolume,
                                    range = 0f..1f,
                                    onValueChange = onSetAudioVolume
                                )
                            }
                            DebugSwitchRow(
                                label = "Tactile Vibration Haptics",
                                checked = state.hapticsEnabled,
                                onCheckedChange = onSetHapticsEnabled,
                                testTag = "settings_toggle_haptics"
                            )
                            DebugSwitchRow(
                                label = "Dynamic Camera Shake",
                                checked = state.cameraShakeEnabled,
                                onCheckedChange = onSetCameraShakeEnabled,
                                testTag = "settings_toggle_camera_shake"
                            )
                        }

                        DebugConfigTab.PERFORMANCE -> {
                            // Live 60 FPS Telemetry Breakdown Card
                            val fpsAccent = when {
                                telemetry.fps >= 55 -> RacingEmerald
                                telemetry.fps >= 40 -> BuoySafetyAmber
                                else -> StormCoral
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = GlassPanelSurface,
                                border = BorderStroke(1.dp, fpsAccent.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("debug_perf_telemetry_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("LIVE FPS", style = MaterialTheme.typography.labelSmall, color = SeaMist)
                                        Text(
                                            text = "${telemetry.fps} FPS",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = fpsAccent,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("FRAME TIME", style = MaterialTheme.typography.labelSmall, color = SeaMist)
                                        Text(
                                            text = "${"%.1f".format(telemetry.frameTimeMs)} ms",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = IceWhite,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("CPU SIM", style = MaterialTheme.typography.labelSmall, color = SeaMist)
                                        Text(
                                            text = "${"%.1f".format(telemetry.cpuSimMs)} ms",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = OceanicCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("ACTIVE TIER", style = MaterialTheme.typography.labelSmall, color = SeaMist)
                                        Text(
                                            text = telemetry.qualityTier.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = IceWhite,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Text("Graphics Preset", style = MaterialTheme.typography.labelLarge, color = IceWhite, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                QualityTier.entries.forEach { tier ->
                                    val isSelectedManual = state.params.qualityTier == tier && !state.params.autoQualityEnabled
                                    val isGovernorActive = state.params.autoQualityEnabled && telemetry.qualityTier == tier
                                    val borderColor = when {
                                        isSelectedManual -> OceanicCyan
                                        isGovernorActive -> RacingEmerald.copy(alpha = 0.8f)
                                        else -> GlassHairlineBorder
                                    }
                                    val fillColor = when {
                                        isSelectedManual -> OceanicCyan.copy(alpha = 0.24f)
                                        isGovernorActive -> RacingEmerald.copy(alpha = 0.16f)
                                        else -> GlassPanelSurface
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = fillColor,
                                        border = BorderStroke(1.dp, borderColor),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clickable { onSetQualityTier(tier) }
                                            .testTag("debug_quality_${tier.name.lowercase()}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(tier.label, color = IceWhite, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            DebugSwitchRow(
                                label = "Auto 60 FPS Governor",
                                checked = state.params.autoQualityEnabled,
                                onCheckedChange = onSetAutoQuality,
                                testTag = "debug_toggle_auto_quality"
                            )

                            Text("GPU Effect Toggles (Hero Water Preserved)", style = MaterialTheme.typography.labelLarge, color = IceWhite, fontWeight = FontWeight.Bold)
                            DebugSwitchRow(
                                label = "Planar Water Reflections",
                                checked = state.params.planarReflectionsEnabled,
                                onCheckedChange = { enabled -> onUpdateParams { it.copy(planarReflectionsEnabled = enabled) } },
                                testTag = "debug_toggle_planar_reflections"
                            )
                            DebugSwitchRow(
                                label = "Screen-Space Reflections (SSR)",
                                checked = state.params.ssrEnabled,
                                onCheckedChange = { enabled -> onUpdateParams { it.copy(ssrEnabled = enabled) } },
                                testTag = "debug_toggle_ssr"
                            )
                            DebugSwitchRow(
                                label = "Underwater Caustics & Pebbles",
                                checked = state.params.causticsAndPebblesEnabled,
                                onCheckedChange = { enabled -> onUpdateParams { it.copy(causticsAndPebblesEnabled = enabled) } },
                                testTag = "debug_toggle_caustics_pebbles"
                            )
                            DebugSwitchRow(
                                label = "HDR Bloom & God Rays",
                                checked = state.params.bloomAndGodRaysEnabled,
                                onCheckedChange = { enabled -> onUpdateParams { it.copy(bloomAndGodRaysEnabled = enabled) } },
                                testTag = "debug_toggle_bloom_god_rays"
                            )
                            DebugSwitchRow(
                                label = "Dynamic Sun Shadows",
                                checked = state.params.dynamicShadowsEnabled,
                                onCheckedChange = { enabled -> onUpdateParams { it.copy(dynamicShadowsEnabled = enabled) } },
                                testTag = "debug_toggle_dynamic_shadows"
                            )
                            DebugSwitchRow(
                                label = "Cloud Shadows on Ocean",
                                checked = state.params.cloudShadowsEnabled,
                                onCheckedChange = { enabled -> onUpdateParams { it.copy(cloudShadowsEnabled = enabled) } },
                                testTag = "debug_toggle_cloud_shadows"
                            )

                            OutlinedButton(
                                onClick = onResetCamera,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("debug_reset_camera_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, GlassHairlineBorder)
                            ) {
                                Text("Reset Camera Orbit", color = IceWhite, fontWeight = FontWeight.Bold)
                            }
                        }

                        DebugConfigTab.OCEAN -> {
                            Text("Weather & Sea Presets", style = MaterialTheme.typography.labelLarge, color = IceWhite, fontWeight = FontWeight.Bold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    SimulationPreset.TROPICAL_COVE to "Tropical Cove",
                                    SimulationPreset.GOLDEN_HOUR to "Golden Hour",
                                    SimulationPreset.OPEN_OCEAN to "Open Ocean",
                                    SimulationPreset.ATLANTIC_STORM to "Atlantic Storm"
                                ).forEach { (preset, label) ->
                                    val sel = state.params.activePreset == preset
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (sel) ShallowReefTeal.copy(alpha = 0.24f) else GlassPanelSurface,
                                        border = BorderStroke(1.dp, if (sel) ShallowReefTeal else GlassHairlineBorder),
                                        modifier = Modifier
                                            .height(44.dp)
                                            .clickable { onApplyWeatherPreset(preset) }
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(label, style = MaterialTheme.typography.labelMedium, color = IceWhite, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            DebugSliderRow(
                                label = "Wave Height",
                                valueText = "${"%.2f".format(state.params.waveHeight)} m",
                                value = state.params.waveHeight,
                                range = 0.1f..2.2f,
                                onValueChange = { v -> onUpdateParams { it.copy(waveHeight = v) } }
                            )
                            DebugSliderRow(
                                label = "Wind Speed",
                                valueText = "${"%.1f".format(state.params.windSpeed)} m/s",
                                value = state.params.windSpeed,
                                range = 1f..28f,
                                onValueChange = { v -> onUpdateParams { it.copy(windSpeed = v) } }
                            )
                            DebugSliderRow(
                                label = "Water Clarity",
                                valueText = "${(state.params.waterClarity * 100).toInt()}%",
                                value = state.params.waterClarity,
                                range = 0.2f..1.0f,
                                onValueChange = { v -> onUpdateParams { it.copy(waterClarity = v) } }
                            )
                            DebugSliderRow(
                                label = "Foam Threshold",
                                valueText = "${"%.2f".format(state.params.foamThreshold)}",
                                value = state.params.foamThreshold,
                                range = 0.2f..0.9f,
                                onValueChange = { v -> onUpdateParams { it.copy(foamThreshold = v) } }
                            )
                            DebugSwitchRow(
                                label = "Bow & Crest Sea Spray",
                                checked = state.params.sprayEnabled,
                                onCheckedChange = { enabled -> onUpdateParams { it.copy(sprayEnabled = enabled) } }
                            )
                        }

                        DebugConfigTab.SKY -> {
                            DebugSliderRow(
                                label = "Sun Elevation",
                                valueText = "${state.params.sunElevationDeg.toInt()}°",
                                value = state.params.sunElevationDeg,
                                range = -12f..75f,
                                onValueChange = { v -> onUpdateParams { it.copy(sunElevationDeg = v) } }
                            )
                            DebugSliderRow(
                                label = "Sun Azimuth",
                                valueText = "${state.params.sunAzimuthDeg.toInt()}°",
                                value = state.params.sunAzimuthDeg,
                                range = 0f..360f,
                                onValueChange = { v -> onUpdateParams { it.copy(sunAzimuthDeg = v) } }
                            )
                            DebugSliderRow(
                                label = "Cloud Coverage",
                                valueText = "${(state.params.cloudCoverage * 100).toInt()}%",
                                value = state.params.cloudCoverage,
                                range = 0f..1f,
                                onValueChange = { v -> onUpdateParams { it.copy(cloudCoverage = v) } }
                            )
                            DebugSliderRow(
                                label = "Atmosphere Haze",
                                valueText = "${(state.params.atmosphereHaze * 100).toInt()}%",
                                value = state.params.atmosphereHaze,
                                range = 0f..1f,
                                onValueChange = { v -> onUpdateParams { it.copy(atmosphereHaze = v) } }
                            )
                            DebugSliderRow(
                                label = "Simulation Time Scale",
                                valueText = "${"%.2f".format(state.params.timeScale)}x",
                                value = state.params.timeScale,
                                range = 0.25f..2.0f,
                                onValueChange = { v -> onUpdateParams { it.copy(timeScale = v) } }
                            )
                            DebugSwitchRow(
                                label = "Rain & Ripples",
                                checked = state.params.rainEnabled,
                                onCheckedChange = { enabled -> onUpdateParams { it.copy(rainEnabled = enabled) } }
                            )
                        }

                        DebugConfigTab.RACE_DEBUG -> {
                            Text("Instant Island Teleport", style = MaterialTheme.typography.labelLarge, color = IceWhite, fontWeight = FontWeight.Bold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ArchipelagoDef.islands.forEach { isl ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = GlassPanelSurface,
                                        border = BorderStroke(1.dp, GlassHairlineBorder),
                                        modifier = Modifier
                                            .height(42.dp)
                                            .clickable {
                                                onTeleport(isl.waterSpawnX, isl.waterSpawnZ, ActiveDomain.BOAT)
                                                onClose()
                                            }
                                            .testTag("debug_tp_${isl.id}")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(isl.name, style = MaterialTheme.typography.labelSmall, color = IceWhite, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Text("Instant Domain Swap", style = MaterialTheme.typography.labelLarge, color = IceWhite, fontWeight = FontWeight.Bold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    ActiveDomain.BOAT to "Boat",
                                    ActiveDomain.ISLAND_ATV to "4x4 ATV",
                                    ActiveDomain.ON_FOOT to "Foot Sprint",
                                    ActiveDomain.SEAPLANE_AIR to "Seaplane Air"
                                ).forEach { (dom, label) ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = GlassPanelSurface,
                                        border = BorderStroke(1.dp, ShallowReefTeal.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .height(42.dp)
                                            .clickable {
                                                onSwapDomain(dom)
                                                onClose()
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(label, style = MaterialTheme.typography.labelSmall, color = IceWhite, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            DebugSwitchRow(
                                label = "Invert Seaplane Pitch (Flight-Sim Pull-Back)",
                                checked = state.profile.invertPitch,
                                onCheckedChange = onSetInvertPitch
                            )

                            Text("AI Rival Difficulty Override", style = MaterialTheme.typography.labelLarge, color = IceWhite, fontWeight = FontWeight.Bold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val options: List<Pair<DifficultyTier?, String>> = listOf(null to "Auto") +
                                    DifficultyTier.entries.map { it to it.displayName }
                                options.forEach { (tier, label) ->
                                    val sel = state.aiDifficultyOverride == tier
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (sel) BuoySafetyAmber.copy(alpha = 0.24f) else GlassPanelSurface,
                                        border = BorderStroke(1.dp, if (sel) BuoySafetyAmber else GlassHairlineBorder),
                                        modifier = Modifier
                                            .height(40.dp)
                                            .clickable { onSetAiOverride(tier) }
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(label, style = MaterialTheme.typography.labelSmall, color = IceWhite, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Text("Progression Cheats", style = MaterialTheme.typography.labelLarge, color = IceWhite, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onUnlockAll,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("debug_unlock_all_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RacingEmerald, contentColor = AbyssalSlate)
                                ) {
                                    Text("Unlock All 16", fontWeight = FontWeight.ExtraBold)
                                }
                                Button(
                                    onClick = onAddCredits,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("debug_add_credits_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = BuoySafetyAmber, contentColor = AbyssalSlate)
                                ) {
                                    Text("+2,000 cr", fontWeight = FontWeight.ExtraBold)
                                }
                            }

                            OutlinedButton(
                                onClick = onResetSave,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("debug_reset_save_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, StormCoral.copy(alpha = 0.7f))
                            ) {
                                Text("Reset Save Data", color = StormCoral, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DebugSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = IceWhite)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = OceanicCyan, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = OceanicCyan,
                activeTrackColor = OceanicCyan,
                inactiveTrackColor = GlassPanelSurface
            )
        )
    }
}

@Composable
private fun DebugSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = IceWhite,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AbyssalSlate,
                checkedTrackColor = OceanicCyan
            )
        )
    }
}
