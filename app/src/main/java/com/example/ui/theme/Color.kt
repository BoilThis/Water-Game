package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.engine.model.MedalTier
import com.example.engine.model.RaceDiscipline

// Maritime Instrument Glass Palette
val AbyssalSlate = Color(0xFF06111A)
val DeepHullNavy = Color(0xFF0B1A27)
val GlassPanelSurface = Color(0xD80D1F2E)
val GlassPanelElevated = Color(0xEB132A3E)
val GlassHairlineBorder = Color(0x7332678D)

val OceanicCyan = Color(0xFF38BDF8)
val OceanicCyanDark = Color(0xFF0284C7)
val ShallowReefTeal = Color(0xFF2DD4BF)
val BuoySafetyAmber = Color(0xFFF59E0B)
val StormCoral = Color(0xFFFB7185)
val RacingEmerald = Color(0xFF34D399)
val SkyViolet = Color(0xFFA78BFA)

// Discipline Semantic Accents
val DisciplineBoatColor = OceanicCyan
val DisciplineLandColor = BuoySafetyAmber
val DisciplineAirColor = SkyViolet
val DisciplineMixedColor = RacingEmerald

// Medal & Boost Accents
val MedalGoldColor = Color(0xFFFACC15)
val MedalSilverColor = Color(0xFFCBD5E1)
val MedalBronzeColor = Color(0xFFEA8C42)
val BoostActiveColor = Color(0xFFFF6B35)

// Rival Livery Dot Accents
val RivalDotColors = listOf(
    OceanicCyan,
    StormCoral,
    BuoySafetyAmber,
    RacingEmerald
)

val IceWhite = Color(0xFFF0F9FF)
val SeaMist = Color(0xFF94B8D0)
val MutedSteel = Color(0xFF56768E)

fun disciplineColor(discipline: RaceDiscipline): Color = when (discipline) {
    RaceDiscipline.BOAT -> DisciplineBoatColor
    RaceDiscipline.LAND -> DisciplineLandColor
    RaceDiscipline.AIR -> DisciplineAirColor
    RaceDiscipline.MIXED -> DisciplineMixedColor
}

fun medalColor(medal: MedalTier): Color = when (medal) {
    MedalTier.GOLD -> MedalGoldColor
    MedalTier.SILVER -> MedalSilverColor
    MedalTier.BRONZE -> MedalBronzeColor
    MedalTier.NONE -> MutedSteel
}
