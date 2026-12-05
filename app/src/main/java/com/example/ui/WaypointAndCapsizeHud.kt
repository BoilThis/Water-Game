package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.model.ActiveDomain
import com.example.engine.model.GateKind
import com.example.engine.model.RacePhase
import com.example.engine.model.RacePlayMode
import com.example.engine.model.RaceTelemetry
import com.example.ui.theme.AbyssalSlate
import com.example.ui.theme.BuoySafetyAmber
import com.example.ui.theme.GlassHairlineBorder
import com.example.ui.theme.GlassPanelElevated
import com.example.ui.theme.IceWhite
import com.example.ui.theme.OceanicCyan
import com.example.ui.theme.RacingEmerald
import com.example.ui.theme.SeaMist
import com.example.ui.theme.SkyViolet
import com.example.ui.theme.StormCoral
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Full-viewport projected Waypoint Marker:
 * - When the single active next waypoint is inside the camera view, draws a pulsing floating
 *   target diamond reticle with live distance and altitude delta over the beacon.
 * - When the waypoint is off-screen or behind the player, clamps a bold directional edge pill
 *   with a rotating arrow to the safe screen perimeter pointing directly toward the waypoint.
 */
@Composable
fun ScreenEdgeWaypointOverlay(
    race: RaceTelemetry,
    modifier: Modifier = Modifier
) {
    val showMarker = race.playMode != RacePlayMode.FREE_CRUISE &&
        race.totalGates > 0 &&
        race.phase != RacePhase.FINISHED
    if (!showMarker) return

    val accent = waypointAccentColor(race.nextGateKind)
    val pulseTransition = rememberInfiniteTransition(label = "waypoint_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "waypoint_pulse_val"
    )

    val distMeters = race.nextGateDistMeters.roundToInt().coerceAtLeast(0)
    val showAltDelta = (race.activeDomain == ActiveDomain.SEAPLANE_AIR ||
        race.nextGateKind == GateKind.SKY_PYLON_RING) && abs(race.nextGateAltDeltaMeters) >= 3f
    val altLabel = if (race.nextGateAltDeltaMeters >= 0f) {
        "+${race.nextGateAltDeltaMeters.roundToInt()}m"
    } else {
        "${race.nextGateAltDeltaMeters.roundToInt()}m"
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val safeMinX = 0.085f
        val safeMaxX = 0.915f
        val safeMinY = 0.16f
        val safeMaxY = 0.76f

        if (race.nextGateOnScreen && race.nextGateInFront) {
            val sx = race.nextGateScreenX.coerceIn(safeMinX, safeMaxX)
            val sy = race.nextGateScreenY.coerceIn(safeMinY, safeMaxY)
            val badgeHalfW = with(density) { 46.dp.toPx() }
            val badgeHalfH = with(density) { 32.dp.toPx() }
            val offsetX = (sx * widthPx - badgeHalfW).roundToInt()
            val offsetY = (sy * heightPx - badgeHalfH).roundToInt()

            Column(
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .width(92.dp)
                    .semantics {
                        contentDescription = "Active next waypoint $distMeters meters ahead"
                    }
                    .testTag("hud_waypoint_edge_marker"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Pulsing diamond target reticle
                Canvas(modifier = Modifier.size(30.dp)) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val outerR = size.minDimension * (0.34f + 0.11f * pulse)
                    val innerR = size.minDimension * 0.22f

                    fun diamond(r: Float): Path = Path().apply {
                        moveTo(cx, cy - r)
                        lineTo(cx + r, cy)
                        lineTo(cx, cy + r)
                        lineTo(cx - r, cy)
                        close()
                    }
                    drawPath(
                        path = diamond(outerR),
                        color = accent.copy(alpha = 0.50f + 0.35f * (1f - pulse)),
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = diamond(innerR),
                        color = IceWhite.copy(alpha = 0.92f),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawCircle(
                        color = accent,
                        radius = 2.8.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }

                // Compact high-contrast distance + altitude chip
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AbyssalSlate.copy(alpha = 0.80f),
                    border = BorderStroke(1.1.dp, accent.copy(alpha = 0.85f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${distMeters}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = IceWhite,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp
                        )
                        if (showAltDelta) {
                            Text(
                                text = altLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        } else {
            // Off-screen or behind: clamp cleanly to the safe screen boundary along the bearing vector
            val dxRaw = race.nextGateScreenX - 0.5f
            val dyRaw = race.nextGateScreenY - 0.5f
            val mag = hypot(dxRaw, dyRaw).coerceAtLeast(1e-4f)
            val dirX = dxRaw / mag
            val dirY = dyRaw / mag

            val halfSpanX = (safeMaxX - safeMinX) * 0.5f
            val halfSpanY = (safeMaxY - safeMinY) * 0.5f
            val centerY = (safeMinY + safeMaxY) * 0.5f

            val tx = if (abs(dirX) > 1e-4f) halfSpanX / abs(dirX) else Float.MAX_VALUE
            val ty = if (abs(dirY) > 1e-4f) halfSpanY / abs(dirY) else Float.MAX_VALUE
            val tEdge = minOf(tx, ty)

            val edgeX = (0.5f + dirX * tEdge).coerceIn(safeMinX, safeMaxX)
            val edgeY = (centerY + dirY * tEdge).coerceIn(safeMinY, safeMaxY)

            // Icons.Filled.Navigation points straight UP (0 deg), so rotate clockwise from -Y axis
            val angleDeg = (atan2(dirX.toDouble(), (-dirY).toDouble()) * (180.0 / PI)).toFloat()

            val pillHalfW = with(density) { 52.dp.toPx() }
            val pillHalfH = with(density) { 24.dp.toPx() }
            val offsetX = (edgeX * widthPx - pillHalfW)
                .roundToInt()
                .coerceIn(8, (widthPx - pillHalfW * 2f - 8f).roundToInt().coerceAtLeast(8))
            val offsetY = (edgeY * heightPx - pillHalfH)
                .roundToInt()
                .coerceIn(8, (heightPx - pillHalfH * 2f - 8f).roundToInt().coerceAtLeast(8))

            val cueLabel = if (!race.nextGateInFront) "TURN" else "NEXT"

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = AbyssalSlate.copy(alpha = 0.88f),
                border = BorderStroke(
                    width = (1.5f + 0.7f * pulse).dp,
                    color = accent.copy(alpha = 0.78f + 0.22f * pulse)
                ),
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .semantics {
                        contentDescription = "Next waypoint off screen, $distMeters meters away"
                    }
                    .testTag("hud_waypoint_edge_marker")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Navigation,
                            contentDescription = "Direction to next waypoint",
                            tint = accent,
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(angleDeg)
                        )
                    }
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "${distMeters}m",
                            style = MaterialTheme.typography.labelMedium,
                            color = IceWhite,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 13.sp
                        )
                        Text(
                            text = if (showAltDelta) "$cueLabel $altLabel" else cueLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 9.sp,
                            lineHeight = 10.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Stability limit warning + Capsized/Flipped Interactive Rock-to-Right & Instant Recovery panel.
 */
@Composable
fun StabilityAndCapsizeOverlay(
    race: RaceTelemetry,
    onRecover: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "capsize_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "capsize_pulse_val"
    )

    if (race.isCapsized) {
        val isLandCraft = race.activeDomain == ActiveDomain.ISLAND_ATV
        val headline = if (isLandCraft) "VEHICLE FLIPPED!" else "CRAFT CAPSIZED!"
        val causeLabel = race.capsizeCause?.takeIf { it.isNotBlank() } ?: "EXTREME ROLL INSTABILITY"
        val progress = race.rockRecoveryProgress.coerceIn(0f, 1f)
        val rockCue = when {
            race.rockTargetDir < 0 -> "◀◀  ROCK STICK LEFT"
            race.rockTargetDir > 0 -> "ROCK STICK RIGHT  ▶▶"
            else -> "◀  ROCK STICK LEFT & RIGHT  ▶"
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = GlassPanelElevated.copy(alpha = 0.93f),
            border = BorderStroke(1.6.dp, StormCoral.copy(alpha = 0.72f + 0.28f * pulse)),
            modifier = modifier
                .widthIn(min = 250.dp, max = 330.dp)
                .testTag("hud_capsize_panel")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Vehicle capsized warning",
                        tint = StormCoral,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleSmall,
                        color = IceWhite,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp
                    )
                }

                // Physics cause tag
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = StormCoral.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, StormCoral.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = causeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = BuoySafetyAmber,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }

                // Interactive Rock-to-Right prompt + live momentum progress gauge
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = rockCue,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (pulse > 0.5f) IceWhite else BuoySafetyAmber,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(AbyssalSlate.copy(alpha = 0.85f))
                    ) {
                        val barColor = if (progress > 0.65f) RacingEmerald else BuoySafetyAmber
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.coerceAtLeast(0.04f))
                                .clip(RoundedCornerShape(999.dp))
                                .background(barColor)
                        )
                    }

                    Text(
                        text = "RIGHTING MOMENTUM ${(progress * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeaMist,
                        fontSize = 10.sp
                    )
                }

                // Instant 48dp+ Recover fallback button
                Button(
                    onClick = onRecover,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("hud_capsize_recover_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BuoySafetyAmber,
                        contentColor = AbyssalSlate
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "FLIP UPRIGHT",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    } else if (race.stabilityRisk >= 0.62f) {
        val risk = race.stabilityRisk.coerceIn(0f, 1f)
        val critical = risk >= 0.82f
        val accent = if (critical) StormCoral else BuoySafetyAmber

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = AbyssalSlate.copy(alpha = 0.82f),
            border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f + 0.35f * pulse)),
            modifier = modifier
                .widthIn(min = 178.dp, max = 230.dp)
                .testTag("hud_stability_warning")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Stability warning",
                        tint = accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (critical) "FLIP WARNING!" else "STABILITY LIMIT",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(GlassHairlineBorder)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(risk)
                            .clip(RoundedCornerShape(999.dp))
                            .background(accent)
                    )
                }
            }
        }
    }
}

private fun waypointAccentColor(kind: GateKind): Color = when (kind) {
    GateKind.WATER_SLALOM -> OceanicCyan
    GateKind.LAND_CHECKPOINT, GateKind.SUMMIT_FLAG -> BuoySafetyAmber
    GateKind.SKY_PYLON_RING -> SkyViolet
    GateKind.HOTSWAP_TO_BOAT,
    GateKind.HOTSWAP_TO_FOOT,
    GateKind.HOTSWAP_TO_ATV,
    GateKind.HOTSWAP_TO_SEAPLANE -> RacingEmerald
}
