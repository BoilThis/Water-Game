package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.model.ActiveDomain
import com.example.engine.model.ArchipelagoDef
import com.example.engine.model.EngineTelemetry
import com.example.engine.model.GateKind
import com.example.engine.model.RacePlayMode
import com.example.engine.model.RaceTelemetry
import com.example.engine.racing.RaceEventCatalog
import kotlinx.coroutines.flow.StateFlow
import com.example.ui.theme.AbyssalSlate
import com.example.ui.theme.BuoySafetyAmber
import com.example.ui.theme.DeepHullNavy
import com.example.ui.theme.GlassHairlineBorder
import com.example.ui.theme.GlassPanelElevated
import com.example.ui.theme.GlassPanelSurface
import com.example.ui.theme.IceWhite
import com.example.ui.theme.OceanicCyan
import com.example.ui.theme.RacingEmerald
import com.example.ui.theme.RivalDotColors
import com.example.ui.theme.SeaMist
import com.example.ui.theme.ShallowReefTeal
import com.example.ui.theme.SkyViolet
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compact corner radar minimap (centered around the player over a 520m radius).
 * Tapping opens the interactive Full 1.6 km Archipelago Map.
 */
@Composable
fun CornerMinimap(
    race: RaceTelemetry,
    onExpandMap: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 110.dp
) {
    val activeEvent = race.eventId?.let { RaceEventCatalog.byId(it) }
    val radarRadiusM = 380f

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = DeepHullNavy.copy(alpha = 0.84f),
        border = BorderStroke(1.2.dp, OceanicCyan.copy(alpha = 0.55f)),
        modifier = modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onExpandMap)
            .testTag("hud_corner_minimap")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val scale = (size.minDimension * 0.46f) / radarRadiusM

                // Subtle compass rings
                drawCircle(
                    color = OceanicCyan.copy(alpha = 0.14f),
                    radius = size.minDimension * 0.24f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1f)
                )
                drawCircle(
                    color = OceanicCyan.copy(alpha = 0.14f),
                    radius = size.minDimension * 0.44f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1f)
                )

                fun toMini(wx: Float, wz: Float): Offset = Offset(
                    cx + (wx - race.playerX) * scale,
                    cy + (wz - race.playerZ) * scale
                )

                // Draw nearby islands
                for (isl in ArchipelagoDef.islands) {
                    val p = toMini(isl.centerX, isl.centerZ)
                    val rx = isl.landRadiusX * scale
                    val rz = isl.landRadiusZ * scale
                    if (p.x + rx < -10f || p.x - rx > size.width + 10f || p.y + rz < -10f || p.y - rz > size.height + 10f) {
                        continue
                    }
                    val islColor = Color(isl.mapColorHex)
                    drawOval(
                        color = islColor.copy(alpha = 0.34f),
                        topLeft = Offset(p.x - rx, p.y - rz),
                        size = Size(rx * 2f, rz * 2f)
                    )
                    drawOval(
                        color = islColor.copy(alpha = 0.72f),
                        topLeft = Offset(p.x - rx, p.y - rz),
                        size = Size(rx * 2f, rz * 2f),
                        style = Stroke(width = 1.5f)
                    )
                }

                // Single active next waypoint + direct bearing guide line (other waypoints hidden)
                if (activeEvent != null && activeEvent.gates.isNotEmpty() && race.playMode != RacePlayMode.FREE_CRUISE) {
                    val gates = activeEvent.gates
                    val nextIdx = race.currentGateIndex.coerceIn(0, gates.lastIndex)
                    val nextGate = gates[nextIdx]
                    val nextPos = toMini(nextGate.x, nextGate.z)
                    val accent = gateColor(nextGate.kind)
                    drawLine(
                        color = accent.copy(alpha = 0.78f),
                        start = Offset(cx, cy),
                        end = nextPos,
                        strokeWidth = 2.2f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = accent.copy(alpha = 0.28f),
                        radius = 10.5f,
                        center = nextPos
                    )
                    drawCircle(
                        color = IceWhite.copy(alpha = 0.92f),
                        radius = 7.0f,
                        center = nextPos,
                        style = Stroke(width = 1.6f)
                    )
                    drawCircle(
                        color = BuoySafetyAmber,
                        radius = 4.6f,
                        center = nextPos
                    )
                }

                // Rivals
                for (dot in race.racers) {
                    if (dot.isPlayer) continue
                    val dp = toMini(dot.x, dot.z)
                    val c = RivalDotColors.getOrElse(dot.liveryIndex) { BuoySafetyAmber }
                    drawCircle(color = c, radius = 3.5f, center = dp)
                }

                // Player directional arrow at center
                val headingX = sin(race.playerYawRad)
                val headingZ = cos(race.playerYawRad)
                val tip = Offset(cx + headingX * 8f, cy + headingZ * 8f)
                val left = Offset(cx - headingX * 5f - headingZ * 4.5f, cy - headingZ * 5f + headingX * 4.5f)
                val right = Offset(cx - headingX * 5f + headingZ * 4.5f, cy - headingZ * 5f - headingX * 4.5f)
                val arrow = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(left.x, left.y)
                    lineTo(right.x, right.y)
                    close()
                }
                drawPath(arrow, color = IceWhite)
            }

            // Tiny expand badge in bottom-right corner
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .background(AbyssalSlate.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Map,
                    contentDescription = "Expand archipelago map",
                    tint = OceanicCyan,
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}

/**
 * Full-screen interactive 1.6 km x 1.6 km Six-Island Archipelago chart.
 * Shows all 6 islands, active race gate route, 4 live racers, and tap-to-warp in Free Cruise.
 */
@Composable
fun FullArchipelagoMapModal(
    state: RacingUiState,
    telemetryFlow: StateFlow<EngineTelemetry>,
    onClose: () -> Unit,
    onWarpTo: (Float, Float, ActiveDomain?) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onClose() }

    val telemetry by telemetryFlow.collectAsStateWithLifecycle()
    val race = telemetry.race
    val isFreeCruise = race.playMode == RacePlayMode.FREE_CRUISE || state.selectedPlayMode == RacePlayMode.FREE_CRUISE
    val activeEvent = race.eventId?.let { RaceEventCatalog.byId(it) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AbyssalSlate.copy(alpha = 0.94f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ARCHIPELAGO CHART (1.6 km)",
                        style = MaterialTheme.typography.titleLarge,
                        color = IceWhite,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (isFreeCruise) {
                            "Tap anywhere on the chart or pick an island below to warp"
                        } else {
                            activeEvent?.let { "${it.title} • ${it.islandSummary}" } ?: "Six-Island Racing Arena"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFreeCruise) ShallowReefTeal else SeaMist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("full_map_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close map",
                        tint = IceWhite
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main square 1.6 km Canvas Chart
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = DeepHullNavy,
                border = BorderStroke(1.5.dp, OceanicCyan.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .aspectRatio(1f, matchHeightConstraintsFirst = false)
                    .align(Alignment.CenterHorizontally)
                    .testTag("full_map_canvas")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(isFreeCruise) {
                                if (!isFreeCruise) return@pointerInput
                                detectTapGestures { offset ->
                                    val w = size.width.coerceAtLeast(1).toFloat()
                                    val h = size.height.coerceAtLeast(1).toFloat()
                                    val wx = ((offset.x / w) * 2f - 1f) * ArchipelagoDef.WORLD_HALF_EXTENT
                                    val wz = ((offset.y / h) * 2f - 1f) * ArchipelagoDef.WORLD_HALF_EXTENT
                                    val domain = if (ArchipelagoDef.isOnLand(wx, wz)) ActiveDomain.ISLAND_ATV else ActiveDomain.BOAT
                                    onWarpTo(wx, wz, domain)
                                }
                            }
                    ) {
                        val half = ArchipelagoDef.WORLD_HALF_EXTENT
                        fun toPx(wx: Float, wz: Float): Offset = Offset(
                            ((wx + half) / (2f * half)) * size.width,
                            ((wz + half) / (2f * half)) * size.height
                        )
                        val sx = size.width / (2f * half)
                        val sy = size.height / (2f * half)

                        // Nautical lat/lon grid lines every 200m
                        for (m in -600..600 step 200) {
                            val p = toPx(m.toFloat(), m.toFloat())
                            drawLine(
                                color = OceanicCyan.copy(alpha = 0.10f),
                                start = Offset(p.x, 0f),
                                end = Offset(p.x, size.height),
                                strokeWidth = 1f
                            )
                            drawLine(
                                color = OceanicCyan.copy(alpha = 0.10f),
                                start = Offset(0f, p.y),
                                end = Offset(size.width, p.y),
                                strokeWidth = 1f
                            )
                        }

                        // Six islands with shallow reef halos & summit dots
                        for (isl in ArchipelagoDef.islands) {
                            val c = toPx(isl.centerX, isl.centerZ)
                            val cColor = Color(isl.mapColorHex)
                            val reefRx = isl.boundRadius * 0.78f * sx
                            val reefRz = isl.boundRadius * 0.72f * sy
                            drawOval(
                                color = ShallowReefTeal.copy(alpha = 0.14f),
                                topLeft = Offset(c.x - reefRx, c.y - reefRz),
                                size = Size(reefRx * 2f, reefRz * 2f)
                            )
                            val landRx = isl.landRadiusX * sx
                            val landRz = isl.landRadiusZ * sy
                            drawOval(
                                color = cColor.copy(alpha = 0.36f),
                                topLeft = Offset(c.x - landRx, c.y - landRz),
                                size = Size(landRx * 2f, landRz * 2f)
                            )
                            drawOval(
                                color = cColor.copy(alpha = 0.85f),
                                topLeft = Offset(c.x - landRx, c.y - landRz),
                                size = Size(landRx * 2f, landRz * 2f),
                                style = Stroke(width = 2.2f)
                            )
                            // Summit dot
                            val sumP = toPx(isl.summitX, isl.summitZ)
                            drawCircle(color = IceWhite.copy(alpha = 0.75f), radius = 3.2f, center = sumP)
                        }

                        // Single active next waypoint spotlight on full chart (non-active gates hidden)
                        if (activeEvent != null && activeEvent.gates.isNotEmpty() && !isFreeCruise) {
                            val gates = activeEvent.gates
                            val nextIdx = race.currentGateIndex.coerceIn(0, gates.lastIndex)
                            val nextGate = gates[nextIdx]
                            val gp = toPx(nextGate.x, nextGate.z)
                            val playerPt = toPx(race.playerX, race.playerZ)
                            val accent = gateColor(nextGate.kind)
                            drawLine(
                                color = accent.copy(alpha = 0.65f),
                                start = playerPt,
                                end = gp,
                                strokeWidth = 2.8f,
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = accent.copy(alpha = 0.25f),
                                radius = 17f,
                                center = gp
                            )
                            drawCircle(
                                color = BuoySafetyAmber,
                                radius = 8.5f,
                                center = gp
                            )
                            drawCircle(
                                color = IceWhite,
                                radius = 12.5f,
                                center = gp,
                                style = Stroke(width = 2.2f)
                            )
                        }

                        // Live racers
                        for (dot in race.racers) {
                            val p = toPx(dot.x, dot.z)
                            val color = if (dot.isPlayer) IceWhite else RivalDotColors.getOrElse(dot.liveryIndex) { BuoySafetyAmber }
                            val r = if (dot.isPlayer) 7f else 5f
                            drawCircle(color = color, radius = r, center = p)
                            val hx = sin(dot.yawRad)
                            val hz = cos(dot.yawRad)
                            drawLine(
                                color = color,
                                start = p,
                                end = Offset(p.x + hx * 14f, p.y + hz * 14f),
                                strokeWidth = 2.8f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Crisp corner compass indicator
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = AbyssalSlate.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "N ↑  1600m × 1600m",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeaMist,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 6-Island Legend / Quick Warp Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ArchipelagoDef.islands.forEach { isl ->
                    val islColor = Color(isl.mapColorHex)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GlassPanelElevated,
                        border = BorderStroke(1.dp, islColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable(enabled = isFreeCruise) {
                                onWarpTo(isl.waterSpawnX, isl.waterSpawnZ, ActiveDomain.BOAT)
                            }
                            .testTag("map_island_chip_${isl.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = islColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = isl.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = IceWhite,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun gateColor(kind: GateKind): Color = when (kind) {
    GateKind.WATER_SLALOM -> OceanicCyan
    GateKind.LAND_CHECKPOINT, GateKind.SUMMIT_FLAG -> BuoySafetyAmber
    GateKind.SKY_PYLON_RING -> SkyViolet
    GateKind.HOTSWAP_TO_BOAT,
    GateKind.HOTSWAP_TO_FOOT,
    GateKind.HOTSWAP_TO_ATV,
    GateKind.HOTSWAP_TO_SEAPLANE -> RacingEmerald
}
