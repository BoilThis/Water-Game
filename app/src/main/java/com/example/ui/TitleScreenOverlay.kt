package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Terrain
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AbyssalSlate
import com.example.ui.theme.BuoySafetyAmber
import com.example.ui.theme.DisciplineAirColor
import com.example.ui.theme.DisciplineBoatColor
import com.example.ui.theme.DisciplineLandColor
import com.example.ui.theme.DisciplineMixedColor
import com.example.ui.theme.GlassHairlineBorder
import com.example.ui.theme.GlassPanelElevated
import com.example.ui.theme.GlassPanelSurface
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MedalGoldColor
import com.example.ui.theme.OceanicCyan
import com.example.ui.theme.SeaMist
import com.example.ui.theme.ShallowReefTeal

@Composable
fun TitleScreenOverlay(
    state: RacingUiState,
    onOpenRaceModes: () -> Unit,
    onOpenFreeCruise: () -> Unit,
    onOpenGarage: () -> Unit,
    onOpenDebugConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        AbyssalSlate.copy(alpha = 0.62f),
                        Color.Transparent,
                        AbyssalSlate.copy(alpha = 0.86f)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Top status strip: Grand Champion Medal Tracker + Credits + Debug Config gear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = GlassPanelSurface,
                    border = BorderStroke(1.dp, MedalGoldColor.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("title_medals_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = "Championship medals",
                            tint = MedalGoldColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${state.totalMedalsEarned} / ${state.maxPossibleMedals}",
                            style = MaterialTheme.typography.labelMedium,
                            color = IceWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = GlassPanelSurface,
                    border = BorderStroke(1.dp, GlassHairlineBorder),
                    modifier = Modifier.testTag("title_credits_badge")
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
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "${state.profile.credits} cr",
                            style = MaterialTheme.typography.labelMedium,
                            color = IceWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = GlassPanelSurface,
                border = BorderStroke(1.dp, GlassHairlineBorder)
            ) {
                IconButton(
                    onClick = onOpenDebugConfig,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("title_debug_config_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Open Settings & Tuning",
                        tint = OceanicCyan
                    )
                }
            }
        }

        // Bottom hero title + primary CTA stack (keeps middle ocean/cove crystal clear!)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Discipline badge trio strip
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DomainMiniChip(Icons.Filled.DirectionsBoat, "SEA", DisciplineBoatColor)
                DomainMiniChip(Icons.Filled.Terrain, "LAND", DisciplineLandColor)
                DomainMiniChip(Icons.Filled.Flight, "AIR", DisciplineAirColor)
                DomainMiniChip(Icons.Filled.Flag, "MIXED", DisciplineMixedColor)
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "TIDEFORGE RACING",
                style = MaterialTheme.typography.displaySmall,
                color = IceWhite,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "1.6 km Six-Island Sea, Land & Air Championship",
                style = MaterialTheme.typography.bodyMedium,
                color = SeaMist,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Primary CTA: Race Modes
            Button(
                onClick = onOpenRaceModes,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("title_race_modes_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OceanicCyan,
                    contentColor = AbyssalSlate
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.Flag,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "RACE MODES",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Secondary row: Free Cruise + Garage
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenFreeCruise,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("title_free_cruise_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, ShallowReefTeal.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = GlassPanelElevated,
                        contentColor = IceWhite
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Explore,
                        contentDescription = null,
                        tint = ShallowReefTeal,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "FREE CRUISE",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onOpenGarage,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("title_garage_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, BuoySafetyAmber.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = GlassPanelElevated,
                        contentColor = IceWhite
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = null,
                        tint = BuoySafetyAmber,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "GARAGE",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DomainMiniChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = GlassPanelSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = IceWhite,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
