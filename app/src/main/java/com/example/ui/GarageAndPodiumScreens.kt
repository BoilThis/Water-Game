package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CraftTuningEntity
import com.example.data.local.RacingRepository
import com.example.data.local.UpgradeStat
import com.example.engine.model.CraftCategory
import com.example.engine.model.CraftId
import com.example.engine.model.DifficultyTier
import com.example.engine.model.RacePlayMode
import com.example.engine.model.RaceResultSummary
import com.example.engine.racing.RaceEventCatalog
import com.example.ui.theme.AbyssalSlate
import com.example.ui.theme.BuoySafetyAmber
import com.example.ui.theme.DisciplineAirColor
import com.example.ui.theme.DisciplineBoatColor
import com.example.ui.theme.DisciplineLandColor
import com.example.ui.theme.GlassHairlineBorder
import com.example.ui.theme.GlassPanelElevated
import com.example.ui.theme.GlassPanelSurface
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OceanicCyan
import com.example.ui.theme.RacingEmerald
import com.example.ui.theme.SeaMist
import com.example.ui.theme.disciplineColor
import com.example.ui.theme.medalColor

/**
 * Live 3D Garage Overlay: leaves the upper ~52% of the viewport completely open so the
 * turntable showcase of the selected Boat, 4x4 ATV, or Twin-Float Seaplane shines!
 */
@Composable
fun GarageScreenOverlay(
    state: RacingUiState,
    onBack: () -> Unit,
    onPreviewCraft: (CraftId) -> Unit,
    onEquipOrBuy: (CraftId) -> Unit,
    onUpgradeStat: (CraftId, UpgradeStat) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var selectedCategory by remember(state.garageCraft) {
        mutableStateOf(state.garageCraft.category)
    }
    val craftList = when (selectedCategory) {
        CraftCategory.BOAT -> CraftId.boats()
        CraftCategory.LAND -> CraftId.landCraft()
        CraftCategory.AIR -> CraftId.airCraft()
    }
    val activeCraft = state.garageCraft
    val entity = state.craftEntities[activeCraft] ?: CraftTuningEntity(
        craftId = activeCraft.name,
        unlocked = activeCraft.unlockCost == 0
    )
    val isEquipped = when (activeCraft.category) {
        CraftCategory.BOAT -> state.profile.boatCraftId() == activeCraft
        CraftCategory.LAND -> state.profile.landCraftId() == activeCraft
        CraftCategory.AIR -> state.profile.airCraftId() == activeCraft
    }
    val catAccent = when (selectedCategory) {
        CraftCategory.BOAT -> DisciplineBoatColor
        CraftCategory.LAND -> DisciplineLandColor
        CraftCategory.AIR -> DisciplineAirColor
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Top header bar over live 3D showcase
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GlassPanelSurface,
                    border = BorderStroke(1.dp, GlassHairlineBorder)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("garage_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = IceWhite
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "GARAGE & TUNING",
                        style = MaterialTheme.typography.titleLarge,
                        color = IceWhite,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Drag to inspect live 3D hull",
                        style = MaterialTheme.typography.bodySmall,
                        color = SeaMist
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = GlassPanelSurface,
                border = BorderStroke(1.dp, BuoySafetyAmber.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stars,
                        contentDescription = "Credits",
                        tint = BuoySafetyAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${state.profile.credits} cr",
                        style = MaterialTheme.typography.labelLarge,
                        color = IceWhite,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Bottom Tuning Sheet
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = GlassPanelElevated,
            border = BorderStroke(1.2.dp, catAccent.copy(alpha = 0.55f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 580.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Category Tabs: Boats, Land 4x4, Seaplanes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        CraftCategory.BOAT to "Boats",
                        CraftCategory.LAND to "Land 4x4",
                        CraftCategory.AIR to "Seaplanes"
                    ).forEach { (cat, label) ->
                        val sel = cat == selectedCategory
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) catAccent.copy(alpha = 0.24f) else GlassPanelSurface,
                            border = BorderStroke(1.dp, if (sel) catAccent else GlassHairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clickable {
                                    selectedCategory = cat
                                    val first = when (cat) {
                                        CraftCategory.BOAT -> CraftId.boats().first()
                                        CraftCategory.LAND -> CraftId.landCraft().first()
                                        CraftCategory.AIR -> CraftId.airCraft().first()
                                    }
                                    onPreviewCraft(first)
                                }
                                .testTag("garage_cat_${cat.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sel) IceWhite else SeaMist,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Craft selector strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    craftList.forEach { craft ->
                        val sel = craft == activeCraft
                        val unlocked = state.isCraftUnlocked(craft)
                        val equippedInStrip = when (craft.category) {
                            CraftCategory.BOAT -> state.profile.boatCraftId() == craft
                            CraftCategory.LAND -> state.profile.landCraftId() == craft
                            CraftCategory.AIR -> state.profile.airCraftId() == craft
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (sel) catAccent.copy(alpha = 0.22f) else GlassPanelSurface,
                            border = BorderStroke(if (sel) 1.6.dp else 1.dp, if (sel) catAccent else if (equippedInStrip) RacingEmerald.copy(alpha = 0.55f) else GlassHairlineBorder),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { onPreviewCraft(craft) }
                                .testTag("garage_craft_${craft.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!unlocked) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = "Locked",
                                        tint = MutedSteel,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else if (equippedInStrip) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Equipped",
                                        tint = RacingEmerald,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = craft.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sel) IceWhite else SeaMist,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Craft Title + Signature Perk + Equip/Buy button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeCraft.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${activeCraft.perkName} — ${activeCraft.perkDescription}",
                            style = MaterialTheme.typography.bodySmall,
                            color = catAccent,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    val canBuy = state.profile.credits >= activeCraft.unlockCost
                    Button(
                        onClick = { onEquipOrBuy(activeCraft) },
                        enabled = entity.unlocked || canBuy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                isEquipped -> RacingEmerald
                                entity.unlocked -> catAccent
                                else -> BuoySafetyAmber
                            },
                            contentColor = AbyssalSlate
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("garage_equip_buy_button")
                    ) {
                        if (isEquipped) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("EQUIPPED", fontWeight = FontWeight.ExtraBold)
                        } else if (entity.unlocked) {
                            Text("EQUIP", fontWeight = FontWeight.ExtraBold)
                        } else {
                            Text("BUY ${activeCraft.unlockCost} cr", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                // Lv 1-4 Upgrade Rows: Engine, Handling, Boost
                UpgradeStatRow(
                    label = "Engine",
                    baseStat = activeCraft.baseSpeedStat,
                    level = entity.engineLevel,
                    unlocked = entity.unlocked,
                    credits = state.profile.credits,
                    accent = catAccent,
                    testTag = "garage_upgrade_engine",
                    onUpgrade = { onUpgradeStat(activeCraft, UpgradeStat.ENGINE) }
                )
                UpgradeStatRow(
                    label = "Handling",
                    baseStat = activeCraft.baseHandlingStat,
                    level = entity.handlingLevel,
                    unlocked = entity.unlocked,
                    credits = state.profile.credits,
                    accent = catAccent,
                    testTag = "garage_upgrade_handling",
                    onUpgrade = { onUpgradeStat(activeCraft, UpgradeStat.HANDLING) }
                )
                UpgradeStatRow(
                    label = "Turbo Boost",
                    baseStat = activeCraft.baseBoostStat,
                    level = entity.boostLevel,
                    unlocked = entity.unlocked,
                    credits = state.profile.credits,
                    accent = catAccent,
                    testTag = "garage_upgrade_boost",
                    onUpgrade = { onUpgradeStat(activeCraft, UpgradeStat.BOOST) }
                )
            }
        }
    }
}

@Composable
private fun UpgradeStatRow(
    label: String,
    baseStat: Int,
    level: Int,
    unlocked: Boolean,
    credits: Int,
    accent: Color,
    testTag: String,
    onUpgrade: () -> Unit
) {
    val cost = RacingRepository.upgradeCostForLevel(level)
    val isMax = level >= 4
    val statPct = ((baseStat + (level - 1) * 5).coerceAtMost(100)) / 100f

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$label  •  Lv $level/4",
                    style = MaterialTheme.typography.labelMedium,
                    color = IceWhite,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${(statPct * 100).toInt()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { statPct },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = accent,
                trackColor = GlassPanelSurface
            )
        }

        OutlinedButton(
            onClick = onUpgrade,
            enabled = unlocked && !isMax && credits >= cost,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(
                1.dp,
                if (unlocked && !isMax && credits >= cost) BuoySafetyAmber else GlassHairlineBorder
            ),
            modifier = Modifier
                .width(106.dp)
                .height(48.dp)
                .testTag(testTag)
        ) {
            if (isMax) {
                Text("MAX", style = MaterialTheme.typography.labelMedium, color = RacingEmerald, fontWeight = FontWeight.ExtraBold)
            } else {
                Icon(
                    imageVector = Icons.Filled.Upgrade,
                    contentDescription = "Upgrade $label",
                    tint = if (unlocked && credits >= cost) BuoySafetyAmber else MutedSteel,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "${cost}cr",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unlocked && credits >= cost) IceWhite else MutedSteel,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Celebratory Podium Results screen shown upon race completion.
 */
@Composable
fun PodiumResultsOverlay(
    result: RaceResultSummary,
    canLaunchNextTier: Boolean,
    canAffordGarageUpgrade: Boolean = false,
    onRematch: () -> Unit,
    onNextTier: () -> Unit,
    onOpenGarage: () -> Unit = {},
    onRaceModes: () -> Unit,
    onTitle: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onRaceModes() }

    val event = RaceEventCatalog.byId(result.eventId)
    val accent = disciplineColor(result.discipline)
    val medColor = medalColor(result.medal)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        AbyssalSlate.copy(alpha = 0.72f),
                        AbyssalSlate.copy(alpha = 0.92f)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = GlassPanelElevated,
            border = BorderStroke(1.5.dp, medColor.copy(alpha = 0.72f)),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag("podium_results_card")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = "${result.medal.label} Trophy",
                    tint = medColor,
                    modifier = Modifier.size(54.dp)
                )

                Text(
                    text = if (result.playMode == RacePlayMode.CHAMPIONSHIP) {
                        when (result.position) {
                            1 -> "1ST PLACE VICTORY!"
                            2 -> "2ND PLACE PODIUM!"
                            3 -> "3RD PLACE FINISH!"
                            else -> "RACE COMPLETE"
                        }
                    } else {
                        "${result.medal.label.uppercase()} TIME TRIAL"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = IceWhite,
                    fontWeight = FontWeight.ExtraBold
                )

                Text(
                    text = "${event.title} • ${result.tier.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )

                // Stats summary & itemized credit breakdown card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassPanelSurface,
                    border = BorderStroke(1.dp, GlassHairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        ResultStatLine(
                            label = "Finish Time",
                            value = formatRaceTime(result.finishTimeSec) + if (result.isNewBestTime) "  NEW BEST!" else "",
                            valueColor = if (result.isNewBestTime) RacingEmerald else IceWhite
                        )
                        ResultStatLine(
                            label = "Medal Earned",
                            value = result.medal.label.uppercase(),
                            valueColor = medColor
                        )
                        ResultStatLine(
                            label = "Best Gate Streak",
                            value = "x${result.bestStreak}",
                            valueColor = OceanicCyan
                        )
                        ResultStatLine(
                            label = "Race Finish Payout",
                            value = "+${result.baseFinishCredits} cr",
                            valueColor = SeaMist
                        )
                        if (result.medalBonusCredits > 0) {
                            ResultStatLine(
                                label = "${result.medal.label} Medal Bonus",
                                value = "+${result.medalBonusCredits} cr",
                                valueColor = medColor
                            )
                        }
                        if (result.firstClearBonusCredits > 0) {
                            ResultStatLine(
                                label = "First-Clear Tier Bonus",
                                value = "+${result.firstClearBonusCredits} cr",
                                valueColor = RacingEmerald
                            )
                        }
                        if (result.streakBonusCredits > 0) {
                            ResultStatLine(
                                label = "Gate Streak Bonus",
                                value = "+${result.streakBonusCredits} cr",
                                valueColor = OceanicCyan
                            )
                        }
                        ResultStatLine(
                            label = "Total Credits Earned",
                            value = "+${result.creditsEarned} cr",
                            valueColor = BuoySafetyAmber
                        )
                    }
                }

                if (result.unlockedNextTier != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RacingEmerald.copy(alpha = 0.20f),
                        border = BorderStroke(1.dp, RacingEmerald)
                    ) {
                        Text(
                            text = "UNLOCKED ${result.unlockedNextTier.displayName.uppercase()} TIER!",
                            style = MaterialTheme.typography.labelLarge,
                            color = RacingEmerald,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))

                if (canLaunchNextTier) {
                    Button(
                        onClick = onNextTier,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("results_next_tier_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = AbyssalSlate
                        )
                    ) {
                        Text("NEXT TIER", fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRematch,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("results_rematch_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OceanicCyan.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = OceanicCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("REMATCH", color = IceWhite, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onRaceModes,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("results_modes_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GlassHairlineBorder)
                    ) {
                        Icon(Icons.Filled.Flag, contentDescription = null, tint = SeaMist, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("MODES", color = IceWhite, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onOpenGarage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("results_garage_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.2.dp,
                        if (canAffordGarageUpgrade) BuoySafetyAmber else GlassHairlineBorder
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Upgrade,
                        contentDescription = null,
                        tint = if (canAffordGarageUpgrade) BuoySafetyAmber else SeaMist,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (canAffordGarageUpgrade) "GARAGE UPGRADES READY!" else "GARAGE & TUNING",
                        color = if (canAffordGarageUpgrade) BuoySafetyAmber else IceWhite,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onTitle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("results_title_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GlassHairlineBorder)
                ) {
                    Icon(Icons.Filled.Home, contentDescription = null, tint = SeaMist, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("MAIN MENU", color = SeaMist, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ResultStatLine(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = SeaMist
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = valueColor,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
