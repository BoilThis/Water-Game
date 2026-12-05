package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.model.ActiveDomain
import com.example.engine.model.CameraViewMode
import com.example.engine.model.EngineTelemetry
import com.example.engine.model.GateKind
import com.example.engine.model.RacePhase
import com.example.engine.model.RacePlayMode
import com.example.engine.model.RaceTelemetry
import kotlinx.coroutines.flow.StateFlow
import com.example.ui.theme.AbyssalSlate
import com.example.ui.theme.BoostActiveColor
import com.example.ui.theme.BuoySafetyAmber
import com.example.ui.theme.GlassHairlineBorder
import com.example.ui.theme.GlassPanelElevated
import com.example.ui.theme.GlassPanelSurface
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MedalBronzeColor
import com.example.ui.theme.MedalGoldColor
import com.example.ui.theme.MedalSilverColor
import com.example.ui.theme.OceanicCyan
import com.example.ui.theme.RacingEmerald
import com.example.ui.theme.SeaMist
import com.example.ui.theme.ShallowReefTeal
import com.example.ui.theme.SkyViolet
import com.example.ui.theme.StormCoral
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun RacingHud(
    state: RacingUiState,
    telemetryFlow: StateFlow<EngineTelemetry>,
    onThumbstickChanged: (throttle: Float, steer: Float) -> Unit,
    onBoostChanged: (Boolean) -> Unit,
    onSeaplaneThrottleChanged: (Float) -> Unit,
    onCycleCamera: () -> Unit,
    onRecover: () -> Unit,
    onDismissCoachTip: () -> Unit,
    onOpenFullMap: () -> Unit,
    onSwapDomain: (ActiveDomain) -> Unit,
    onSetPaused: (Boolean) -> Unit,
    onSetAutoThrottle: (Boolean) -> Unit,
    onRestart: () -> Unit,
    onOpenDebugConfig: () -> Unit,
    onExitToMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = !state.showPauseModal && !state.showFullMap && !state.showDebugConfig) {
        onSetPaused(true)
    }

    val telemetry by telemetryFlow.collectAsStateWithLifecycle()
    val race = telemetry.race
    val isFreeCruise = race.playMode == RacePlayMode.FREE_CRUISE || state.selectedPlayMode == RacePlayMode.FREE_CRUISE
    var dismissedTipText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(race.coachTip) {
        if (race.coachTip == null || race.coachTip != dismissedTipText) {
            dismissedTipText = null
        }
    }
    val visibleCoachTip = race.coachTip?.takeIf { it.isNotBlank() && it != dismissedTipText }

    Box(modifier = modifier.fillMaxSize()) {
        // Full-viewport camera-projected active waypoint reticle & screen-edge directional pill
        if (!state.showPauseModal) {
            ScreenEdgeWaypointOverlay(
                race = race,
                modifier = Modifier.fillMaxSize()
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val isCompactWidth = maxWidth < 420.dp
            val canTuckTopSky = maxWidth >= 480.dp
            val minimapSize = if (isCompactWidth) 88.dp else 110.dp
            val availableBottomWakeGap = maxWidth - 372.dp
            val fitsBetweenBottomControls = availableBottomWakeGap >= 220.dp

            // =====================================================================
            // TOP SKY ROW: Telemetry (left), Sky Compass+Pace (center), Minimap (right)
            // Kept strictly in the upper sky strip above the ocean/terrain horizon.
            // =====================================================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Left: Pause + Position/Lap/Timer/FPS
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = GlassPanelSurface,
                        border = BorderStroke(1.dp, GlassHairlineBorder)
                    ) {
                        IconButton(
                            onClick = { onSetPaused(true) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("hud_pause_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = "Pause race",
                                tint = IceWhite
                            )
                        }
                    }

                    if (!isFreeCruise) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = GlassPanelSurface,
                            border = BorderStroke(1.dp, GlassHairlineBorder),
                            modifier = Modifier.testTag("hud_position_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (race.playMode == RacePlayMode.CHAMPIONSHIP) {
                                    Text(
                                        text = ordinalPosition(race.position),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (race.position == 1) BuoySafetyAmber else IceWhite,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Column {
                                    Text(
                                        text = formatRaceTime(race.raceTimeSec),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = IceWhite,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "LAP ${race.currentLap}/${race.totalLaps} • G ${race.currentGateIndex + 1}/${race.totalGates.coerceAtLeast(1)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SeaMist
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = GlassPanelSurface,
                            border = BorderStroke(1.dp, ShallowReefTeal.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "FREE CRUISE",
                                style = MaterialTheme.typography.labelLarge,
                                color = ShallowReefTeal,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // Streak + Wake/Wave-Skim + FPS badge row
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = GlassPanelSurface.copy(alpha = 0.75f)
                    ) {
                        Text(
                            text = "${telemetry.fps} FPS • ${telemetry.qualityTier.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeaMist,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (race.streakCount >= 2) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = BuoySafetyAmber.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, BuoySafetyAmber)
                        ) {
                            Text(
                                text = "STREAK x${race.streakCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BuoySafetyAmber,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (race.wakeSurfing) {
                        StatusTagChip("WAKE DRAFT", OceanicCyan)
                    }
                    if (race.waveSkimming) {
                        StatusTagChip("WAVE SKIM", SkyViolet)
                    }
                }
            }

            // Center Sky Gap (Wide screens): Tuck Next-Gate Compass + Medal Pace right into top sky row
            if (canTuckTopSky && !isFreeCruise && race.totalGates > 0 && race.phase != RacePhase.FINISHED && !state.showPauseModal) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    NextGateCompassPill(race = race)

                    if (race.goldTimeSec > 0f && race.phase == RacePhase.RACING) {
                        LiveMedalPaceBar(
                            raceTimeSec = race.raceTimeSec,
                            goldSec = race.goldTimeSec,
                            silverSec = race.silverTimeSec,
                            bronzeSec = race.bronzeTimeSec
                        )
                    }

                    if (race.activeDomain == ActiveDomain.SEAPLANE_AIR || race.nextGateKind == GateKind.SKY_PYLON_RING) {
                        SeaplaneAltitudeBracket(
                            currentAlt = race.altitudeMeters,
                            targetAlt = race.nextGateTargetAlt
                        )
                    }
                }
            }

            // Right: Corner Dynamic Minimap (tap to expand 1.6 km map)
            CornerMinimap(
                race = race,
                onExpandMap = onOpenFullMap,
                sizeDp = minimapSize
            )
        }

        // Narrow Phone Fallback (< 480dp): Compact single-line compass + pace pill directly under top bar
        if (!canTuckTopSky && !isFreeCruise && race.totalGates > 0 && race.phase != RacePhase.FINISHED && !state.showPauseModal) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 86.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NextGateCompassPill(race = race)
                    if (race.goldTimeSec > 0f && race.phase == RacePhase.RACING) {
                        LiveMedalPaceBar(
                            raceTimeSec = race.raceTimeSec,
                            goldSec = race.goldTimeSec,
                            silverSec = race.silverTimeSec,
                            bronzeSec = race.bronzeTimeSec
                        )
                    }
                }
                if (race.activeDomain == ActiveDomain.SEAPLANE_AIR || race.nextGateKind == GateKind.SKY_PYLON_RING) {
                    SeaplaneAltitudeBracket(
                        currentAlt = race.altitudeMeters,
                        targetAlt = race.nextGateTargetAlt
                    )
                }
            }
        }

        // =====================================================================
        // BOTTOM-CENTER WAKE BAND: Capsize Recovery, Wrong-Way, Callouts & Countdown Tip
        // Positioned over the trailing wake behind the boat so horizon ahead stays 100% clear.
        // =====================================================================
        if (race.phase != RacePhase.FINISHED && !state.showPauseModal) {
            val showCountdownTip = visibleCoachTip != null && race.phase == RacePhase.COUNTDOWN
            val needFullWidthWakeRow = race.isCapsized || race.stabilityRisk >= 0.62f || !fitsBetweenBottomControls
            val wakeModifier = if (needFullWidthWakeRow) {
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (maxWidth >= 680.dp && fitsBetweenBottomControls) 10.dp else 120.dp)
            } else {
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 144.dp, end = 220.dp, bottom = 10.dp)
            }

            Column(
                modifier = wakeModifier,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (race.isCapsized || race.stabilityRisk >= 0.62f) {
                    StabilityAndCapsizeOverlay(
                        race = race,
                        onRecover = onRecover
                    )
                }

                if (!isFreeCruise && race.isWrongWay) {
                    WrongWayBanner()
                }

                val callout = race.calloutText
                AnimatedVisibility(
                    visible = !callout.isNullOrBlank(),
                    enter = scaleIn(initialScale = 0.85f) + fadeIn(),
                    exit = fadeOut()
                ) {
                    if (!callout.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = AbyssalSlate.copy(alpha = 0.84f),
                            border = BorderStroke(1.4.dp, RacingEmerald),
                            modifier = Modifier.testTag("hud_callout_pill")
                        ) {
                            Text(
                                text = callout,
                                style = MaterialTheme.typography.titleSmall,
                                color = RacingEmerald,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showCountdownTip,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    val tipText = visibleCoachTip
                    if (tipText != null && race.phase == RacePhase.COUNTDOWN) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = GlassPanelElevated.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, OceanicCyan.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .widthIn(max = 320.dp)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    dismissedTipText = tipText
                                    onDismissCoachTip()
                                }
                                .testTag("hud_coach_tip_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = tipText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceWhite,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Tap to dismiss tip",
                                    tint = SeaMist,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        val isSeaplaneDomain = race.activeDomain == ActiveDomain.SEAPLANE_WATER || race.activeDomain == ActiveDomain.SEAPLANE_AIR

        // 1st-Person Seaplane Cockpit Artificial Horizon HUD
        if (isSeaplaneDomain && state.params.cameraViewMode == CameraViewMode.CAPTAIN_FPV && !state.showPauseModal) {
            SeaplaneCockpitHorizonHud(
                pitchDeg = race.playerPitchDeg,
                rollDeg = race.playerRollDeg,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // =====================================================================
        // CENTER: 3-2-1 Race Start Countdown Only
        // =====================================================================
        AnimatedVisibility(
            visible = race.phase == RacePhase.COUNTDOWN && race.countdownValue > 0 && !state.showPauseModal,
            enter = scaleIn(initialScale = 1.35f) + fadeIn(),
            exit = scaleOut(targetScale = 0.75f) + fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 44.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = AbyssalSlate.copy(alpha = 0.78f),
                border = BorderStroke(2.5.dp, BuoySafetyAmber),
                modifier = Modifier.testTag("hud_countdown_badge")
            ) {
                Text(
                    text = race.countdownValue.toString(),
                    style = MaterialTheme.typography.displayLarge,
                    color = BuoySafetyAmber,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 34.dp, vertical = 14.dp)
                )
            }
        }

        // =====================================================================
        // BOTTOM-LEFT: Responsive Single Thumbstick
        // =====================================================================
        RacingThumbstick(
            activeDomain = race.activeDomain,
            isSwimming = race.isSwimming,
            isCapsized = race.isCapsized,
            autoThrottleEnabled = state.autoThrottleEnabled,
            isRacingPhase = (race.phase == RacePhase.RACING || race.playMode == RacePlayMode.FREE_CRUISE) && !state.showPauseModal,
            onStickChanged = onThumbstickChanged,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = 8.dp, start = 4.dp)
        )

        // =====================================================================
        // BOTTOM-RIGHT: Seaplane Throttle Slider + Free Cruise Domain Swap + Camera + Boost
        // =====================================================================
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 8.dp, end = 4.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isSeaplaneDomain) {
                SeaplaneThrottleSlider(
                    throttle = state.seaplaneThrottle,
                    onThrottleChanged = onSeaplaneThrottleChanged
                )
            }

            if (isFreeCruise) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DomainSwapChip(Icons.Filled.DirectionsBoat, "Boat", race.activeDomain == ActiveDomain.BOAT) {
                        onSwapDomain(ActiveDomain.BOAT)
                    }
                    DomainSwapChip(Icons.Filled.Terrain, "ATV", race.activeDomain == ActiveDomain.ISLAND_ATV) {
                        onSwapDomain(ActiveDomain.ISLAND_ATV)
                    }
                    DomainSwapChip(Icons.Filled.DirectionsRun, "Foot", race.activeDomain == ActiveDomain.ON_FOOT || race.activeDomain == ActiveDomain.WING_CHUTE) {
                        onSwapDomain(ActiveDomain.ON_FOOT)
                    }
                    DomainSwapChip(Icons.Filled.Flight, "Plane", isSeaplaneDomain) {
                        onSwapDomain(ActiveDomain.SEAPLANE_WATER)
                    }
                }
            }

            // Instant Camera Mode Pill (CHASE / 1ST / ORBIT) + Recover + Speedometer + Radial Turbo Boost
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CameraModeTogglePill(
                            cameraMode = state.params.cameraViewMode,
                            onCycleCamera = onCycleCamera
                        )
                        SmallHudActionButton(
                            icon = Icons.Filled.Refresh,
                            contentDescription = "Recover craft to track",
                            testTag = "hud_recover_button",
                            onClick = onRecover
                        )
                    }

                    // Digital Speedometer + Domain Pill
                    val domainDisplay = when {
                        race.isSwimming && race.activeDomain == ActiveDomain.ON_FOOT -> "SWIMMING"
                        race.activeDomain == ActiveDomain.SEAPLANE_AIR || race.activeDomain == ActiveDomain.WING_CHUTE ->
                            "${race.activeDomain.label.uppercase()} • ${race.altitudeMeters.roundToInt()}m"
                        else -> race.activeDomain.label.uppercase()
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GlassPanelSurface,
                        border = BorderStroke(1.dp, GlassHairlineBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${race.speedDisplay.roundToInt()}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = if (race.boostActive) BoostActiveColor else IceWhite,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = race.speedUnit,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SeaMist,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                            }
                            Text(
                                text = domainDisplay,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (race.isSwimming) ShallowReefTeal else OceanicCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Radial Turbo Boost Hold Button
                RadialBoostButton(
                    charge = race.boostCharge,
                    active = race.boostActive,
                    onBoostChanged = onBoostChanged
                )
            }
        }

            // =====================================================================
            // PAUSE MODAL OVERLAY
            // =====================================================================
            if (state.showPauseModal) {
                PauseOverlayModal(
                    isFreeCruise = isFreeCruise,
                    autoThrottleEnabled = state.autoThrottleEnabled,
                    onSetAutoThrottle = onSetAutoThrottle,
                    onResume = { onSetPaused(false) },
                    onRestart = onRestart,
                    onOpenDebugConfig = onOpenDebugConfig,
                    onExitToMenu = onExitToMenu
                )
            }
        }
    }
}

@Composable
private fun NextGateCompassPill(race: RaceTelemetry) {
    val accent = when (race.nextGateKind) {
        GateKind.WATER_SLALOM -> OceanicCyan
        GateKind.LAND_CHECKPOINT, GateKind.SUMMIT_FLAG -> BuoySafetyAmber
        GateKind.SKY_PYLON_RING -> SkyViolet
        else -> RacingEmerald
    }
    val kindLabel = when (race.nextGateKind) {
        GateKind.WATER_SLALOM -> "BUOY GATE"
        GateKind.LAND_CHECKPOINT -> "TRAIL GATE"
        GateKind.SUMMIT_FLAG -> "SUMMIT FLAG"
        GateKind.SKY_PYLON_RING -> "SKY RING"
        GateKind.HOTSWAP_TO_BOAT -> "SWAP: BOAT"
        GateKind.HOTSWAP_TO_FOOT -> "SWAP: SPRINT"
        GateKind.HOTSWAP_TO_ATV -> "SWAP: 4x4 ATV"
        GateKind.HOTSWAP_TO_SEAPLANE -> "SWAP: SEAPLANE"
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = GlassPanelElevated,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.72f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Navigation,
                contentDescription = "Next gate direction",
                tint = accent,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(race.nextGateBearingDeg)
            )
            Text(
                text = kindLabel,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "${race.nextGateDistMeters.roundToInt()}m",
                style = MaterialTheme.typography.labelMedium,
                color = IceWhite,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LiveMedalPaceBar(
    raceTimeSec: Float,
    goldSec: Float,
    silverSec: Float,
    bronzeSec: Float
) {
    val (tierLabel, targetSec, accent, frac) = when {
        raceTimeSec <= goldSec -> {
            val f = (1f - raceTimeSec / goldSec.coerceAtLeast(1f)).coerceIn(0f, 1f)
            QuadPace("GOLD", goldSec - raceTimeSec, MedalGoldColor, f)
        }
        raceTimeSec <= silverSec -> {
            val span = (silverSec - goldSec).coerceAtLeast(1f)
            val f = (1f - (raceTimeSec - goldSec) / span).coerceIn(0f, 1f)
            QuadPace("SILVER", silverSec - raceTimeSec, MedalSilverColor, f)
        }
        raceTimeSec <= bronzeSec -> {
            val span = (bronzeSec - silverSec).coerceAtLeast(1f)
            val f = (1f - (raceTimeSec - silverSec) / span).coerceIn(0f, 1f)
            QuadPace("BRONZE", bronzeSec - raceTimeSec, MedalBronzeColor, f)
        }
        else -> QuadPace("FINISH", 0f, SeaMist, 0.08f)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = AbyssalSlate.copy(alpha = 0.76f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .widthIn(max = 186.dp)
            .testTag("hud_medal_pace_bar")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$tierLabel PACE",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp
                )
                Text(
                    text = if (targetSec > 0f) "-${formatRaceTimeShort(targetSec)}" else "NO MEDAL",
                    style = MaterialTheme.typography.labelSmall,
                    color = IceWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
            }
            Spacer(Modifier.height(3.dp))
            LinearProgressIndicator(
                progress = { frac },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = accent,
                trackColor = GlassPanelSurface
            )
        }
    }
}

private data class QuadPace(
    val label: String,
    val remSec: Float,
    val color: Color,
    val fraction: Float
)

@Composable
private fun WrongWayBanner() {
    val pulse = rememberInfiniteTransition(label = "wrong_way_pulse")
    val alpha by pulse.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wrong_way_alpha"
    )
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StormCoral.copy(alpha = 0.90f),
        border = BorderStroke(1.5.dp, IceWhite),
        modifier = Modifier
            .alpha(alpha)
            .testTag("hud_wrong_way_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "Wrong way warning",
                tint = IceWhite,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "WRONG WAY — TURN AROUND",
                style = MaterialTheme.typography.labelMedium,
                color = IceWhite,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp
            )
        }
    }
}

@Composable
private fun SeaplaneAltitudeBracket(
    currentAlt: Float,
    targetAlt: Float
) {
    val diff = targetAlt - currentAlt
    val aligned = abs(diff) <= 5.5f
    val color = if (aligned) RacingEmerald else SkyViolet
    val prompt = when {
        aligned -> "ALT LOCKED"
        diff > 0f -> "CLIMB +${diff.roundToInt()}m"
        else -> "DESCEND ${diff.roundToInt()}m"
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = AbyssalSlate.copy(alpha = 0.80f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.75f))
    ) {
        Text(
            text = "ALT ${currentAlt.roundToInt()}m / TGT ${targetAlt.roundToInt()}m • $prompt",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun RacingThumbstick(
    activeDomain: ActiveDomain,
    isSwimming: Boolean,
    isCapsized: Boolean,
    autoThrottleEnabled: Boolean,
    isRacingPhase: Boolean,
    onStickChanged: (throttle: Float, steer: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobNormX by remember { mutableFloatStateOf(0f) }
    var knobNormY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val allowAutoThrottle = autoThrottleEnabled &&
        isRacingPhase &&
        !isCapsized &&
        activeDomain != ActiveDomain.SEAPLANE_AIR &&
        activeDomain != ActiveDomain.SEAPLANE_WATER

    val latestAllowAuto by rememberUpdatedState(allowAutoThrottle)
    val latestOnStick by rememberUpdatedState(onStickChanged)

    fun computeEffectiveThrottle(dy: Float, dx: Float): Float {
        if (latestAllowAuto) {
            // Hold full forward power unless player pulls down on the stick to brake/reverse
            return if (dy > 0.18f) {
                -((dy - 0.18f) / 0.82f).coerceIn(0f, 1f)
            } else {
                1.0f
            }
        }
        // Cornering-friendly radial throttle preservation: steering left/right while leaning forward
        // keeps forward drive responsive instead of throttling down on a circular boundary.
        return if (dy < -0.15f) {
            val mag = hypot(dx, dy).coerceIn(0f, 1f)
            max(-dy, mag * 0.92f).coerceIn(0f, 1f)
        } else {
            (-dy).coerceIn(-1f, 1f)
        }
    }

    LaunchedEffect(allowAutoThrottle, isRacingPhase) {
        if (!isDragging) {
            val baseThrottle = if (allowAutoThrottle) 1.0f else 0f
            latestOnStick(baseThrottle, 0f)
        }
    }

    Box(
        modifier = modifier
            .size(138.dp)
            .clip(CircleShape)
            .testTag("hud_thumbstick")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isDragging = true
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val maxR = size.width * 0.36f

                    fun updateFrom(pos: Offset) {
                        var dx = (pos.x - cx) / maxR
                        var dy = (pos.y - cy) / maxR
                        val mag = hypot(dx, dy)
                        if (mag > 1f) {
                            dx /= mag
                            dy /= mag
                        }
                        knobNormX = dx
                        knobNormY = dy
                        latestOnStick(computeEffectiveThrottle(dy, dx), dx)
                    }

                    updateFrom(down.position)
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        updateFrom(change.position)
                        change.consume()
                    }
                    isDragging = false
                    knobNormX = 0f
                    knobNormY = 0f
                    latestOnStick(if (latestAllowAuto) 1.0f else 0f, 0f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val outerR = size.minDimension * 0.46f
            val maxTravel = size.minDimension * 0.34f

            drawCircle(
                color = GlassPanelSurface,
                radius = outerR,
                center = center
            )
            drawCircle(
                color = if (allowAutoThrottle) RacingEmerald.copy(alpha = 0.65f) else OceanicCyan.copy(alpha = 0.52f),
                radius = outerR,
                center = center,
                style = Stroke(width = 2.5f)
            )
            // Subtle crosshairs
            drawLine(
                color = SeaMist.copy(alpha = 0.22f),
                start = Offset(center.x, center.y - outerR * 0.65f),
                end = Offset(center.x, center.y + outerR * 0.65f),
                strokeWidth = 1.5f
            )
            drawLine(
                color = SeaMist.copy(alpha = 0.22f),
                start = Offset(center.x - outerR * 0.65f, center.y),
                end = Offset(center.x + outerR * 0.65f, center.y),
                strokeWidth = 1.5f
            )

            // Knob
            val restOffsetY = if (allowAutoThrottle && !isDragging) -maxTravel * 0.45f else knobNormY * maxTravel
            val knobPos = Offset(
                center.x + knobNormX * maxTravel,
                center.y + restOffsetY
            )
            drawCircle(
                color = (if (allowAutoThrottle) RacingEmerald else OceanicCyan).copy(alpha = 0.28f),
                radius = 28.dp.toPx(),
                center = knobPos
            )
            drawCircle(
                color = IceWhite,
                radius = 20.dp.toPx(),
                center = knobPos
            )
        }

        val stickLabel = when {
            isCapsized -> "ROCK L / R"
            activeDomain == ActiveDomain.SEAPLANE_AIR -> "PITCH / BANK"
            activeDomain == ActiveDomain.SEAPLANE_WATER -> "RUDDER / LIFT"
            allowAutoThrottle -> "AUTO-GAS • STEER"
            isSwimming && activeDomain == ActiveDomain.ON_FOOT -> "SWIM"
            else -> "STEER"
        }
        Text(
            text = stickLabel,
            style = MaterialTheme.typography.labelSmall,
            color = when {
                isCapsized -> BuoySafetyAmber
                allowAutoThrottle -> RacingEmerald
                else -> SeaMist.copy(alpha = 0.78f)
            },
            fontWeight = if (isCapsized || allowAutoThrottle) FontWeight.ExtraBold else FontWeight.Normal,
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
        )
    }
}

@Composable
private fun RadialBoostButton(
    charge: Float,
    active: Boolean,
    onBoostChanged: (Boolean) -> Unit
) {
    val clamped = charge.coerceIn(0f, 1f)
    val ringColor = if (active) BoostActiveColor else if (clamped >= 0.2f) BuoySafetyAmber else SeaMist

    Box(
        modifier = Modifier
            .size(92.dp)
            .clip(CircleShape)
            .testTag("hud_boost_button")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    onBoostChanged(true)
                    waitForUpOrCancellation()
                    onBoostChanged(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 7.dp.toPx()
            val inset = strokeW * 0.65f
            drawCircle(
                color = if (active) BoostActiveColor.copy(alpha = 0.34f) else GlassPanelElevated,
                radius = size.minDimension * 0.45f
            )
            drawArc(
                color = SeaMist.copy(alpha = 0.20f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2f, size.height - inset * 2f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * clamped,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2f, size.height - inset * 2f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = "Turbo Boost",
                tint = if (active) IceWhite else ringColor,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = "BOOST",
                style = MaterialTheme.typography.labelSmall,
                color = IceWhite,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun SmallHudActionButton(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = GlassPanelSurface,
        border = BorderStroke(1.dp, GlassHairlineBorder)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = IceWhite,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DomainSwapChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ShallowReefTeal.copy(alpha = 0.25f) else GlassPanelSurface,
        border = BorderStroke(1.dp, if (selected) ShallowReefTeal else GlassHairlineBorder),
        modifier = Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag("freecruise_swap_${label.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Switch to $label",
                tint = if (selected) ShallowReefTeal else SeaMist,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) IceWhite else SeaMist,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun StatusTagChip(label: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, accent)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun PauseOverlayModal(
    isFreeCruise: Boolean,
    autoThrottleEnabled: Boolean,
    onSetAutoThrottle: (Boolean) -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onOpenDebugConfig: () -> Unit,
    onExitToMenu: () -> Unit
) {
    BackHandler { onResume() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AbyssalSlate.copy(alpha = 0.78f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = GlassPanelElevated,
            border = BorderStroke(1.2.dp, GlassHairlineBorder),
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(0.90f)
                .testTag("pause_modal")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isFreeCruise) "CRUISE PAUSED" else "RACE PAUSED",
                    style = MaterialTheme.typography.headlineSmall,
                    color = IceWhite,
                    fontWeight = FontWeight.ExtraBold
                )

                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("pause_resume_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OceanicCyan,
                        contentColor = AbyssalSlate
                    )
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("RESUME", fontWeight = FontWeight.ExtraBold)
                }

                // Quick Auto-Throttle Assist toggle right in the pause sheet
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GlassPanelSurface,
                    border = BorderStroke(1.dp, if (autoThrottleEnabled) RacingEmerald.copy(alpha = 0.55f) else GlassHairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Throttle Assist",
                                style = MaterialTheme.typography.labelLarge,
                                color = IceWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Steer-only cruise; pull down to brake",
                                style = MaterialTheme.typography.labelSmall,
                                color = SeaMist
                            )
                        }
                        Switch(
                            checked = autoThrottleEnabled,
                            onCheckedChange = onSetAutoThrottle,
                            modifier = Modifier.testTag("pause_auto_throttle_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AbyssalSlate,
                                checkedTrackColor = RacingEmerald
                            )
                        )
                    }
                }

                if (!isFreeCruise) {
                    OutlinedButton(
                        onClick = onRestart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pause_restart_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, BuoySafetyAmber.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = BuoySafetyAmber)
                        Spacer(Modifier.width(6.dp))
                        Text("RESTART RACE", color = IceWhite, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onOpenDebugConfig,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pause_debug_config_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GlassHairlineBorder)
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = SeaMist)
                    Spacer(Modifier.width(6.dp))
                    Text("SETTINGS & TUNING", color = IceWhite, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onExitToMenu,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pause_exit_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StormCoral.copy(alpha = 0.65f))
                ) {
                    Icon(Icons.Filled.Home, contentDescription = null, tint = StormCoral)
                    Spacer(Modifier.width(6.dp))
                    Text("EXIT TO MENU", color = StormCoral, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun ordinalPosition(pos: Int): String = when (pos) {
    1 -> "1ST"
    2 -> "2ND"
    3 -> "3RD"
    else -> "${pos}TH"
}
