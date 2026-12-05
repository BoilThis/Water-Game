package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.EventRecordEntity
import com.example.engine.model.CraftId
import com.example.engine.model.DifficultyTier
import com.example.engine.model.MedalTier
import com.example.engine.model.RaceDiscipline
import com.example.engine.model.RaceEventDef
import com.example.engine.model.RacePlayMode
import com.example.engine.racing.RaceEventCatalog
import com.example.ui.theme.AbyssalSlate
import com.example.ui.theme.BuoySafetyAmber
import com.example.ui.theme.GlassHairlineBorder
import com.example.ui.theme.GlassPanelElevated
import com.example.ui.theme.GlassPanelSurface
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MedalBronzeColor
import com.example.ui.theme.MedalGoldColor
import com.example.ui.theme.MedalSilverColor
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OceanicCyan
import com.example.ui.theme.SeaMist
import com.example.ui.theme.disciplineColor
import com.example.ui.theme.medalColor

@Composable
fun RaceModeSelectScreen(
    state: RacingUiState,
    onBack: () -> Unit,
    onSelectDiscipline: (RaceDiscipline) -> Unit,
    onSelectTier: (DifficultyTier) -> Unit,
    onSelectPlayMode: (RacePlayMode) -> Unit,
    onOpenGarage: (CraftId) -> Unit,
    onOpenDebugConfig: () -> Unit,
    onStartRace: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val activeAccent = disciplineColor(state.selectedDiscipline)
    val eventsForDiscipline = RaceEventCatalog.forDiscipline(state.selectedDiscipline)
    val selectedEvent = RaceEventCatalog.find(state.selectedDiscipline, state.selectedTier)
    val equippedCraft = when (state.selectedDiscipline) {
        RaceDiscipline.BOAT -> state.profile.boatCraftId()
        RaceDiscipline.LAND -> state.profile.landCraftId()
        RaceDiscipline.AIR -> state.profile.airCraftId()
        RaceDiscipline.MIXED -> state.profile.boatCraftId()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        AbyssalSlate.copy(alpha = 0.88f),
                        AbyssalSlate.copy(alpha = 0.78f),
                        AbyssalSlate.copy(alpha = 0.94f)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 620.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top App Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("race_select_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Title",
                            tint = IceWhite
                        )
                    }
                    Column {
                        Text(
                            text = "RACE MODES",
                            style = MaterialTheme.typography.titleLarge,
                            color = IceWhite,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${state.selectedDiscipline.displayName} • ${state.selectedDiscipline.subtitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = activeAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = GlassPanelSurface,
                        border = BorderStroke(1.dp, GlassHairlineBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stars,
                                contentDescription = "Credits",
                                tint = BuoySafetyAmber,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${state.profile.credits}",
                                style = MaterialTheme.typography.labelMedium,
                                color = IceWhite,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenDebugConfig,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("race_select_debug_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Settings & Tuning",
                            tint = SeaMist
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 4-Discipline Selector Row (Boat, Land, Air, Mixed)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RaceDiscipline.entries.forEach { disc ->
                    val selected = disc == state.selectedDiscipline
                    val accent = disciplineColor(disc)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) accent.copy(alpha = 0.22f) else GlassPanelSurface,
                        border = BorderStroke(
                            width = if (selected) 1.6.dp else 1.dp,
                            color = if (selected) accent else GlassHairlineBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clickable { onSelectDiscipline(disc) }
                            .testTag("discipline_tab_${disc.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = disciplineIcon(disc),
                                contentDescription = disc.displayName,
                                tint = if (selected) accent else SeaMist,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = disc.badgeShort,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) IceWhite else SeaMist,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Play Mode Toggle: Championship vs Time Trial
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlayModeChip(
                    label = "Championship (vs 3 AI)",
                    icon = Icons.Filled.EmojiEvents,
                    selected = state.selectedPlayMode == RacePlayMode.CHAMPIONSHIP,
                    accent = activeAccent,
                    onClick = { onSelectPlayMode(RacePlayMode.CHAMPIONSHIP) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("playmode_championship_button")
                )
                PlayModeChip(
                    label = "Time Trial (Solo)",
                    icon = Icons.Filled.Timer,
                    selected = state.selectedPlayMode == RacePlayMode.TIME_TRIAL,
                    accent = activeAccent,
                    onClick = { onSelectPlayMode(RacePlayMode.TIME_TRIAL) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("playmode_time_trial_button")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 4-Tier Event Progression Ladder
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(eventsForDiscipline, key = { it.id }) { event ->
                    val unlocked = state.isTierUnlocked(event.discipline, event.tier)
                    val selected = event.tier == state.selectedTier
                    val record = state.eventRecords[event.id]
                    EventTierCard(
                        event = event,
                        unlocked = unlocked,
                        selected = selected,
                        accent = activeAccent,
                        record = record,
                        onClick = { if (unlocked) onSelectTier(event.tier) }
                    )
                }

                // Selected Event Briefing + Loadout Preview
                item(key = "briefing_card") {
                    Spacer(modifier = Modifier.height(2.dp))
                    EventBriefingCard(
                        event = selectedEvent,
                        equippedCraft = equippedCraft,
                        accent = activeAccent,
                        onOpenGarage = { onOpenGarage(equippedCraft) }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Prominent START RACE CTA
            Button(
                onClick = onStartRace,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("start_race_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = activeAccent,
                    contentColor = AbyssalSlate
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "START ${selectedEvent.tier.displayName.uppercase()} RACE",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}

@Composable
private fun PlayModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else GlassPanelSurface,
        border = BorderStroke(1.dp, if (selected) accent else GlassHairlineBorder),
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else SeaMist,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) IceWhite else SeaMist,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EventTierCard(
    event: RaceEventDef,
    unlocked: Boolean,
    selected: Boolean,
    accent: Color,
    record: EventRecordEntity?,
    onClick: () -> Unit
) {
    val medal = record?.medalTier() ?: MedalTier.NONE
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = when {
            !unlocked -> GlassPanelSurface.copy(alpha = 0.52f)
            selected -> GlassPanelElevated
            else -> GlassPanelSurface
        },
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = when {
                !unlocked -> GlassHairlineBorder.copy(alpha = 0.35f)
                selected -> accent
                else -> GlassHairlineBorder
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = unlocked, onClick = onClick)
            .testTag("event_tier_card_${event.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (unlocked) accent.copy(alpha = 0.22f) else MutedSteel.copy(alpha = 0.25f)
                    ) {
                        Text(
                            text = event.tier.displayName.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (unlocked) accent else MutedSteel,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = event.islandSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = SeaMist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (unlocked) IceWhite else MutedSteel,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (unlocked) event.subtitle else "Earn Bronze in the previous tier to unlock",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unlocked) SeaMist else MutedSteel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (unlocked) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "G ${formatRaceTimeShort(event.goldTimeSec)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MedalGoldColor
                        )
                        Text(
                            text = "S ${formatRaceTimeShort(event.silverTimeSec)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MedalSilverColor
                        )
                        Text(
                            text = "B ${formatRaceTimeShort(event.bronzeTimeSec)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MedalBronzeColor
                        )
                        Text(
                            text = "+${event.firstPlaceCredits} cr",
                            style = MaterialTheme.typography.labelSmall,
                            color = BuoySafetyAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                if (!unlocked) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Locked tier",
                        tint = MutedSteel,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = "${medal.label} medal",
                        tint = medalColor(medal),
                        modifier = Modifier.size(24.dp)
                    )
                    if (record != null && record.bestTimeSec > 0f) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = formatRaceTime(record.bestTimeSec),
                            style = MaterialTheme.typography.labelSmall,
                            color = IceWhite,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = "${event.laps} ${if (event.laps == 1) "Lap" else "Laps"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeaMist
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EventBriefingCard(
    event: RaceEventDef,
    equippedCraft: CraftId,
    accent: Color,
    onOpenGarage: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GlassPanelElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EQUIPPED CRAFT",
                        style = MaterialTheme.typography.labelSmall,
                        color = SeaMist
                    )
                    Text(
                        text = equippedCraft.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = IceWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${equippedCraft.perkName}: ${equippedCraft.perkDescription}",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onOpenGarage,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, BuoySafetyAmber.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("briefing_garage_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = null,
                        tint = BuoySafetyAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Garage",
                        style = MaterialTheme.typography.labelMedium,
                        color = IceWhite
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "TIP: ${event.trainingTip}",
                style = MaterialTheme.typography.bodySmall,
                color = SeaMist
            )
        }
    }
}

fun disciplineIcon(discipline: RaceDiscipline): ImageVector = when (discipline) {
    RaceDiscipline.BOAT -> Icons.Filled.DirectionsBoat
    RaceDiscipline.LAND -> Icons.Filled.Terrain
    RaceDiscipline.AIR -> Icons.Filled.Flight
    RaceDiscipline.MIXED -> Icons.Filled.Flag
}

fun formatRaceTime(sec: Float): String {
    val safe = sec.coerceAtLeast(0f)
    val mins = (safe / 60f).toInt()
    val rem = safe - mins * 60f
    return "%d:%05.2f".format(mins, rem)
}

fun formatRaceTimeShort(sec: Float): String {
    val safe = sec.coerceAtLeast(0f)
    val mins = (safe / 60f).toInt()
    val rem = (safe - mins * 60f).toInt()
    return "%d:%02d".format(mins, rem)
}
