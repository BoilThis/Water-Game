package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.model.CameraViewMode
import com.example.ui.theme.AbyssalSlate
import com.example.ui.theme.BuoySafetyAmber
import com.example.ui.theme.GlassHairlineBorder
import com.example.ui.theme.GlassPanelElevated
import com.example.ui.theme.GlassPanelSurface
import com.example.ui.theme.IceWhite
import com.example.ui.theme.OceanicCyan
import com.example.ui.theme.RacingEmerald
import com.example.ui.theme.SeaMist
import com.example.ui.theme.StormCoral
import kotlin.math.roundToInt

/**
 * Instant-tap labeled camera perspective toggle pill (`CHASE` / `1ST` / `ORBIT`)
 * meeting Material 3 48dp touch target & crisp cockpit legibility standards.
 */
@Composable
fun CameraModeTogglePill(
    cameraMode: CameraViewMode,
    onCycleCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (shortLabel, accent) = when (cameraMode) {
        CameraViewMode.CAPTAIN_FPV -> "1ST" to RacingEmerald
        CameraViewMode.ORBIT -> "ORBIT" to BuoySafetyAmber
        else -> "CHASE" to OceanicCyan
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (cameraMode == CameraViewMode.CAPTAIN_FPV) accent.copy(alpha = 0.24f) else GlassPanelSurface,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.78f)),
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onCycleCamera)
            .testTag("hud_camera_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Videocam,
                contentDescription = "Switch camera view, currently $shortLabel",
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = shortLabel,
                style = MaterialTheme.typography.labelMedium,
                color = IceWhite,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp
            )
        }
    }
}

/**
 * Tactile vertical aviation throttle quadrant slider for Seaplane water taxi, step-planing
 * takeoff, cruise, and low-power lagoon splashdown landings.
 */
@Composable
fun SeaplaneThrottleSlider(
    throttle: Float,
    onThrottleChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = throttle.coerceIn(0f, 1f)
    val pct = (clamped * 100f).roundToInt()
    val bandColor = when {
        clamped >= 0.85f -> BuoySafetyAmber
        clamped >= 0.36f -> OceanicCyan
        else -> StormCoral
    }
    val bandLabel = when {
        clamped >= 0.85f -> "MAX"
        clamped >= 0.55f -> "CRUISE"
        clamped >= 0.34f -> "TAXI"
        else -> "LAND"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GlassPanelElevated.copy(alpha = 0.88f),
        border = BorderStroke(1.2.dp, bandColor.copy(alpha = 0.72f)),
        modifier = modifier
            .width(66.dp)
            .height(176.dp)
            .testTag("hud_seaplane_throttle")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "THR $pct%",
                style = MaterialTheme.typography.labelSmall,
                color = IceWhite,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 10.sp
            )

            Box(
                modifier = Modifier
                    .width(50.dp)
                    .height(126.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val pad = 10f
                            fun updateFromY(y: Float) {
                                val norm = 1f - ((y - pad) / (h - pad * 2f)).coerceIn(0f, 1f)
                                onThrottleChanged(norm)
                            }
                            updateFromY(down.position.y)
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                updateFromY(change.position.y)
                                change.consume()
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val trackW = 10.dp.toPx()
                    val padY = 10.dp.toPx()
                    val trackTop = padY
                    val trackH = (size.height - padY * 2f).coerceAtLeast(12f)
                    val cx = size.width * 0.5f

                    // Track groove
                    drawRoundRect(
                        color = AbyssalSlate.copy(alpha = 0.88f),
                        topLeft = Offset(cx - trackW * 0.5f, trackTop),
                        size = Size(trackW, trackH),
                        cornerRadius = CornerRadius(trackW * 0.5f, trackW * 0.5f)
                    )

                    // Landing splashdown threshold notch at 34%
                    val landY = trackTop + trackH * (1f - 0.34f)
                    drawLine(
                        color = StormCoral.copy(alpha = 0.65f),
                        start = Offset(cx - 14.dp.toPx(), landY),
                        end = Offset(cx + 14.dp.toPx(), landY),
                        strokeWidth = 2f
                    )

                    // Takeoff power notch at 75%
                    val liftY = trackTop + trackH * (1f - 0.75f)
                    drawLine(
                        color = BuoySafetyAmber.copy(alpha = 0.55f),
                        start = Offset(cx - 12.dp.toPx(), liftY),
                        end = Offset(cx + 12.dp.toPx(), liftY),
                        strokeWidth = 1.6f
                    )

                    // Active fill bar
                    val fillH = trackH * clamped
                    val handleY = trackTop + (trackH - fillH)
                    drawRoundRect(
                        color = bandColor,
                        topLeft = Offset(cx - trackW * 0.5f, handleY),
                        size = Size(trackW, fillH),
                        cornerRadius = CornerRadius(trackW * 0.5f, trackW * 0.5f)
                    )

                    // Tactile aviation throttle lever T-handle
                    val leverW = 36.dp.toPx()
                    val leverH = 14.dp.toPx()
                    drawRoundRect(
                        color = IceWhite,
                        topLeft = Offset(cx - leverW * 0.5f, handleY - leverH * 0.5f),
                        size = Size(leverW, leverH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawLine(
                        color = AbyssalSlate,
                        start = Offset(cx - 10.dp.toPx(), handleY),
                        end = Offset(cx + 10.dp.toPx(), handleY),
                        strokeWidth = 2.2f,
                        cap = StrokeCap.Round
                    )
                }
            }

            Text(
                text = bandLabel,
                style = MaterialTheme.typography.labelSmall,
                color = bandColor,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 9.sp
            )
        }
    }
}

/**
 * Translucent glass-cockpit artificial horizon & pitch ladder displayed in 1st-person Seaplane view.
 */
@Composable
fun SeaplaneCockpitHorizonHud(
    pitchDeg: Float,
    rollDeg: Float,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .size(180.dp)
            .testTag("hud_cockpit_horizon")
    ) {
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val pxPerDeg = 2.6.dp.toPx()
        val pitchShift = (pitchDeg.coerceIn(-35f, 35f)) * pxPerDeg
        val hudCol = Color(0xFF3BF5C8).copy(alpha = 0.62f)

        // Rotated horizon line & +/-10 deg pitch bars
        rotate(degrees = rollDeg.coerceIn(-55f, 55f), pivot = center) {
            val hY = center.y + pitchShift
            // Split artificial horizon line leaving center reticle clear
            drawLine(
                color = hudCol,
                start = Offset(center.x - 66.dp.toPx(), hY),
                end = Offset(center.x - 20.dp.toPx(), hY),
                strokeWidth = 2.2f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = hudCol,
                start = Offset(center.x + 20.dp.toPx(), hY),
                end = Offset(center.x + 66.dp.toPx(), hY),
                strokeWidth = 2.2f,
                cap = StrokeCap.Round
            )
            // +10 deg climb bracket & -10 deg dive bracket
            for (deg in intArrayOf(-10, 10)) {
                val barY = hY - deg * pxPerDeg
                val halfW = 24.dp.toPx()
                drawLine(
                    color = hudCol.copy(alpha = 0.45f),
                    start = Offset(center.x - halfW, barY),
                    end = Offset(center.x + halfW, barY),
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Fixed aircraft nose boresight chevron in center
        val w = 14.dp.toPx()
        drawLine(
            color = BuoySafetyAmber.copy(alpha = 0.85f),
            start = Offset(center.x - w, center.y),
            end = Offset(center.x - 5.dp.toPx(), center.y),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = BuoySafetyAmber.copy(alpha = 0.85f),
            start = Offset(center.x + 5.dp.toPx(), center.y),
            end = Offset(center.x + w, center.y),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = BuoySafetyAmber.copy(alpha = 0.90f),
            radius = 2.5.dp.toPx(),
            center = center
        )
    }
}
