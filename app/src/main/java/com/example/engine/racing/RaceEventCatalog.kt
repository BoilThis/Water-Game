package com.example.engine.racing

import com.example.engine.model.ActiveDomain
import com.example.engine.model.DifficultyTier
import com.example.engine.model.GateKind
import com.example.engine.model.RaceDiscipline
import com.example.engine.model.RaceEventDef
import com.example.engine.model.RaceGateDef
import com.example.engine.model.SimulationPreset

/**
 * All 16 Championship & Time Trial events across 4 Disciplines (Boat, Land, Air, Mixed)
 * and 4 progression tiers (Training -> Amateur -> Pro -> Expert), laid out across the
 * 1.6 km x 1.6 km 6-Island Archipelago.
 */
object RaceEventCatalog {

    val allEvents: List<RaceEventDef> = listOf(
        // =====================================================================
        // DISCIPLINE 1: BOAT RACING (Offshore & Cove Circuit)
        // =====================================================================
        RaceEventDef(
            id = "boat_training",
            discipline = RaceDiscipline.BOAT,
            tier = DifficultyTier.TRAINING,
            title = "Haven Cove Slalom",
            subtitle = "Golden bay buoys & shallow sandbar line",
            islandSummary = "Haven Highlands",
            laps = 2,
            startDomain = ActiveDomain.BOAT,
            weatherPreset = SimulationPreset.TROPICAL_COVE,
            goldTimeSec = 58f,
            silverTimeSec = 70f,
            bronzeTimeSec = 86f,
            firstPlaceCredits = 260,
            trainingTip = "Follow the tall sky beacon and roof arrow! Hit wave crests at speed for Wave-Jump Boost.",
            gates = listOf(
                RaceGateDef(0f, 52f, radius = 16f, kind = GateKind.WATER_SLALOM, coachTip = "Steer cleanly through the glowing active gate to build a Streak!"),
                RaceGateDef(68f, 38f, radius = 16f, kind = GateKind.WATER_SLALOM, coachTip = "Hold Turbo Boost on straights, or surf behind rivals for Wake Slipstream!"),
                RaceGateDef(126f, -12f, radius = 16f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(142f, -95f, radius = 16f, kind = GateKind.WATER_SLALOM, coachTip = "Watch the 3D roof arrow and edge marker to line up the next turn early."),
                RaceGateDef(62f, -166f, radius = 16f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-62f, -166f, radius = 16f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-138f, -86f, radius = 16f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-86f, 22f, radius = 16f, kind = GateKind.WATER_SLALOM)
            )
        ),
        RaceEventDef(
            id = "boat_amateur",
            discipline = RaceDiscipline.BOAT,
            tier = DifficultyTier.AMATEUR,
            title = "Emerald Lagoon Circuit",
            subtitle = "Thread the turquoise coral atoll & reef flats",
            islandSummary = "Haven -> Emerald Atoll",
            laps = 1,
            startDomain = ActiveDomain.BOAT,
            weatherPreset = SimulationPreset.TROPICAL_COVE,
            goldTimeSec = 68f,
            silverTimeSec = 82f,
            bronzeTimeSec = 98f,
            firstPlaceCredits = 420,
            trainingTip = "Dive right into Emerald Atoll's SE coral channel for the fastest inner buoy line.",
            gates = listOf(
                RaceGateDef(-75f, 44f, radius = 16f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-168f, -25f, radius = 17f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-245f, -135f, radius = 16f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-298f, -206f, radius = 15f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-356f, -258f, radius = 16f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-292f, -214f, radius = 15f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-210f, -285f, radius = 17f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-138f, -210f, radius = 17f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-135f, -35f, radius = 17f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-20f, 52f, radius = 18f, kind = GateKind.WATER_SLALOM)
            )
        ),
        RaceEventDef(
            id = "boat_pro",
            discipline = RaceDiscipline.BOAT,
            tier = DifficultyTier.PRO,
            title = "Driftwood Gorge Gauntlet",
            subtitle = "High-speed sea canyon sprint through split cliffs",
            islandSummary = "Haven -> Driftwood Canyon -> Sunstone",
            laps = 1,
            startDomain = ActiveDomain.BOAT,
            weatherPreset = SimulationPreset.GOLDEN_HOUR,
            goldTimeSec = 82f,
            silverTimeSec = 98f,
            bronzeTimeSec = 116f,
            firstPlaceCredits = 680,
            trainingTip = "Aim straight into Driftwood Canyon's SW mouth — high speed through the gorge keeps your streak alive.",
            gates = listOf(
                RaceGateDef(45f, 65f, radius = 17f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(165f, 130f, radius = 17f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(275f, 222f, radius = 16f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(360f, 280f, radius = 15f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(448f, 342f, radius = 16f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(310f, 420f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(110f, 410f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-120f, 360f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-210f, 195f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-60f, 95f, radius = 18f, kind = GateKind.WATER_SLALOM)
            )
        ),
        RaceEventDef(
            id = "boat_expert",
            discipline = RaceDiscipline.BOAT,
            tier = DifficultyTier.EXPERT,
            title = "Stormwatch Offshore Classic",
            subtitle = "Full-throttle gale swells around the northern fortress",
            islandSummary = "Haven -> Caldera -> Stormwatch -> Emerald",
            laps = 1,
            startDomain = ActiveDomain.BOAT,
            weatherPreset = SimulationPreset.ATLANTIC_STORM,
            goldTimeSec = 98f,
            silverTimeSec = 116f,
            bronzeTimeSec = 136f,
            firstPlaceCredits = 1050,
            trainingTip = "Huge storm rollers launch your hull airborne — land cleanly for massive Wave-Jump Boost!",
            gates = listOf(
                RaceGateDef(95f, 25f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(220f, -95f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(285f, -385f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(175f, -545f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(5f, -665f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-175f, -555f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-215f, -380f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-190f, -150f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-110f, 40f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(0f, 68f, radius = 19f, kind = GateKind.WATER_SLALOM)
            )
        ),

        // =====================================================================
        // DISCIPLINE 2: LAND RACING (Island Trail & Summit Rally)
        // =====================================================================
        RaceEventDef(
            id = "land_training",
            discipline = RaceDiscipline.LAND,
            tier = DifficultyTier.TRAINING,
            title = "Haven Dune Dash",
            subtitle = "Golden beach sprint, ridge climb & Wing-Chute plunge",
            islandSummary = "Haven Highlands",
            laps = 1,
            startDomain = ActiveDomain.ON_FOOT,
            weatherPreset = SimulationPreset.TROPICAL_COVE,
            goldTimeSec = 36f,
            silverTimeSec = 45f,
            bronzeTimeSec = 58f,
            firstPlaceCredits = 260,
            trainingTip = "Sprint up Haven Ridge to the golden Summit Flag, then plunge back down on your Wing-Chute!",
            gates = listOf(
                RaceGateDef(0f, -32f, radius = 12f, kind = GateKind.LAND_CHECKPOINT, coachTip = "Push the stick up to sprint across the sand! Tap Boost for Sprint Surge."),
                RaceGateDef(-24f, -56f, radius = 12f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-16f, -86f, radius = 12f, kind = GateKind.LAND_CHECKPOINT, coachTip = "Climb the ridge to the Summit Flag — your Wing-Chute deploys automatically!"),
                RaceGateDef(0f, -110f, radius = 13f, kind = GateKind.SUMMIT_FLAG, coachTip = "WING-CHUTE DEPLOYED! Glide smoothly down toward the sunlit cove arch!"),
                RaceGateDef(22f, -68f, targetAltitude = 8f, radius = 14f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(8f, -24f, radius = 14f, kind = GateKind.LAND_CHECKPOINT)
            )
        ),
        RaceEventDef(
            id = "land_amateur",
            discipline = RaceDiscipline.LAND,
            tier = DifficultyTier.AMATEUR,
            title = "Sunstone Rally Trail",
            subtitle = "Sweeping 4x4 ATV sand-dune circuit & headland switchbacks",
            islandSummary = "Sunstone Peninsula",
            laps = 2,
            startDomain = ActiveDomain.ISLAND_ATV,
            weatherPreset = SimulationPreset.GOLDEN_HOUR,
            goldTimeSec = 52f,
            silverTimeSec = 64f,
            bronzeTimeSec = 78f,
            firstPlaceCredits = 430,
            trainingTip = "Carve wide around Sunstone's sandy ridge and fire Dirt Turbo on the downhill straight.",
            gates = listOf(
                RaceGateDef(-302f, 252f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-348f, 266f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-402f, 276f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-384f, 316f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-330f, 326f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-286f, 294f, radius = 13f, kind = GateKind.LAND_CHECKPOINT)
            )
        ),
        RaceEventDef(
            id = "land_pro",
            discipline = RaceDiscipline.LAND,
            tier = DifficultyTier.PRO,
            title = "Caldera Ridge Ascent",
            subtitle = "Volcanic 4x4 switchbacks up to the twin-spire saddle",
            islandSummary = "Caldera Spires",
            laps = 1,
            startDomain = ActiveDomain.ISLAND_ATV,
            weatherPreset = SimulationPreset.GOLDEN_HOUR,
            goldTimeSec = 48f,
            silverTimeSec = 60f,
            bronzeTimeSec = 74f,
            firstPlaceCredits = 700,
            trainingTip = "Use Dirt Turbo on the steep volcanic ramp to launch over Caldera's central saddle.",
            gates = listOf(
                RaceGateDef(324f, -184f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(352f, -212f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(396f, -224f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(412f, -264f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(380f, -276f, radius = 14f, kind = GateKind.SUMMIT_FLAG),
                RaceGateDef(344f, -254f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(322f, -214f, radius = 14f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(308f, -176f, radius = 14f, kind = GateKind.LAND_CHECKPOINT)
            )
        ),
        RaceEventDef(
            id = "land_expert",
            discipline = RaceDiscipline.LAND,
            tier = DifficultyTier.EXPERT,
            title = "Stormwatch Cliff Raid",
            subtitle = "ATV ascent to the Fortress Beacon & Wing-Chute descent",
            islandSummary = "Stormwatch Fortress",
            laps = 1,
            startDomain = ActiveDomain.ISLAND_ATV,
            weatherPreset = SimulationPreset.ATLANTIC_STORM,
            goldTimeSec = 54f,
            silverTimeSec = 66f,
            bronzeTimeSec = 82f,
            firstPlaceCredits = 1080,
            trainingTip = "Power the ATV up the storm cliff, hot-swap on foot at the ridge, and Wing-Chute to the beach!",
            gates = listOf(
                RaceGateDef(-44f, -472f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-26f, -506f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(22f, -522f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(42f, -552f, radius = 13f, kind = GateKind.HOTSWAP_TO_FOOT),
                RaceGateDef(6f, -562f, radius = 14f, kind = GateKind.SUMMIT_FLAG),
                RaceGateDef(-24f, -514f, targetAltitude = 12f, radius = 15f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-50f, -464f, radius = 15f, kind = GateKind.LAND_CHECKPOINT)
            )
        ),

        // =====================================================================
        // DISCIPLINE 3: AIR RACING (Seaplane Sky Pylon Cup)
        // =====================================================================
        RaceEventDef(
            id = "air_training",
            discipline = RaceDiscipline.AIR,
            tier = DifficultyTier.TRAINING,
            title = "Haven Lagoon Sky Rings",
            subtitle = "Water takeoff, banking Sky Pylons & Wave-Skim finish",
            islandSummary = "Haven Highlands",
            laps = 1,
            startDomain = ActiveDomain.SEAPLANE_WATER,
            weatherPreset = SimulationPreset.TROPICAL_COVE,
            goldTimeSec = 52f,
            silverTimeSec = 64f,
            bronzeTimeSec = 80f,
            firstPlaceCredits = 280,
            trainingTip = "Throttle up across Haven Bay to lift off, then fly through the glowing Sky Pylon Rings!",
            gates = listOf(
                RaceGateDef(0f, 88f, targetAltitude = 8f, radius = 20f, kind = GateKind.SKY_PYLON_RING, coachTip = "Build speed on the water — your Corsair lifts smoothly into the sky!"),
                RaceGateDef(115f, 45f, targetAltitude = 24f, radius = 20f, kind = GateKind.SKY_PYLON_RING, coachTip = "Match the green Target Altitude Bracket at top-center to nail every Sky Ring!"),
                RaceGateDef(175f, -75f, targetAltitude = 30f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(70f, -195f, targetAltitude = 26f, radius = 20f, kind = GateKind.SKY_PYLON_RING, coachTip = "Dip down to 3-5m above open swells for Wave-Skim Boost!"),
                RaceGateDef(-95f, -180f, targetAltitude = 22f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-155f, -35f, targetAltitude = 16f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-75f, 85f, targetAltitude = 6f, radius = 22f, kind = GateKind.SKY_PYLON_RING)
            )
        ),
        RaceEventDef(
            id = "air_amateur",
            discipline = RaceDiscipline.AIR,
            tier = DifficultyTier.AMATEUR,
            title = "Emerald Atoll Wave-Skim",
            subtitle = "Low-altitude wave-skim sprint & coral lagoon fly-through",
            islandSummary = "Haven -> Emerald Atoll -> Sunstone",
            laps = 1,
            startDomain = ActiveDomain.SEAPLANE_AIR,
            weatherPreset = SimulationPreset.TROPICAL_COVE,
            goldTimeSec = 62f,
            silverTimeSec = 76f,
            bronzeTimeSec = 94f,
            firstPlaceCredits = 460,
            trainingTip = "Skim 2-6m over the swells between islands to charge full afterburner boost.",
            gates = listOf(
                RaceGateDef(-120f, -55f, targetAltitude = 18f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-260f, -165f, targetAltitude = 8f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-360f, -260f, targetAltitude = 14f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-440f, -120f, targetAltitude = 26f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-390f, 110f, targetAltitude = 6f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-330f, 275f, targetAltitude = 28f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-155f, 175f, targetAltitude = 10f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-10f, 55f, targetAltitude = 14f, radius = 22f, kind = GateKind.SKY_PYLON_RING)
            )
        ),
        RaceEventDef(
            id = "air_pro",
            discipline = RaceDiscipline.AIR,
            tier = DifficultyTier.PRO,
            title = "Caldera Twin-Spire Slalom",
            subtitle = "Thread the volcanic saddle & dive through Driftwood Gorge",
            islandSummary = "Haven -> Caldera Spires -> Driftwood Canyon",
            laps = 1,
            startDomain = ActiveDomain.SEAPLANE_AIR,
            weatherPreset = SimulationPreset.GOLDEN_HOUR,
            goldTimeSec = 68f,
            silverTimeSec = 82f,
            bronzeTimeSec = 100f,
            firstPlaceCredits = 740,
            trainingTip = "Climb to 36m to thread right between Caldera's twin volcanic spires, then dive into Driftwood Canyon!",
            gates = listOf(
                RaceGateDef(140f, -75f, targetAltitude = 22f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(290f, -185f, targetAltitude = 32f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(380f, -270f, targetAltitude = 38f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(455f, -95f, targetAltitude = 16f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(425f, 145f, targetAltitude = 12f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(360f, 280f, targetAltitude = 18f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(210f, 195f, targetAltitude = 8f, radius = 20f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(40f, 75f, targetAltitude = 16f, radius = 22f, kind = GateKind.SKY_PYLON_RING)
            )
        ),
        RaceEventDef(
            id = "air_expert",
            discipline = RaceDiscipline.AIR,
            tier = DifficultyTier.EXPERT,
            title = "Archipelago Grand Air Cup",
            subtitle = "All-6-Island supersonic storm-sky championship loop",
            islandSummary = "All 6 Archipelago Islands",
            laps = 1,
            startDomain = ActiveDomain.SEAPLANE_AIR,
            weatherPreset = SimulationPreset.ATLANTIC_STORM,
            goldTimeSec = 94f,
            silverTimeSec = 112f,
            bronzeTimeSec = 132f,
            firstPlaceCredits = 1180,
            trainingTip = "Chain low Wave-Skim boosts across the open straits and pull high over Stormwatch Fortress.",
            gates = listOf(
                RaceGateDef(220f, -110f, targetAltitude = 16f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(380f, -270f, targetAltitude = 42f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(205f, -430f, targetAltitude = 12f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(6f, -560f, targetAltitude = 42f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-210f, -415f, targetAltitude = 10f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-360f, -260f, targetAltitude = 20f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-355f, 35f, targetAltitude = 6f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(-345f, 290f, targetAltitude = 28f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(15f, 285f, targetAltitude = 8f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(360f, 280f, targetAltitude = 22f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(140f, 125f, targetAltitude = 14f, radius = 22f, kind = GateKind.SKY_PYLON_RING)
            )
        ),

        // =====================================================================
        // DISCIPLINE 4: MIXED TRI-DOMAIN (Archipelago Rally-Raid)
        // =====================================================================
        RaceEventDef(
            id = "mixed_training",
            discipline = RaceDiscipline.MIXED,
            tier = DifficultyTier.TRAINING,
            title = "Haven Beach-to-Summit Relay",
            subtitle = "Boat approach -> Beach Hot-Swap -> Summit Wing-Chute -> Boat finish",
            islandSummary = "Haven Highlands",
            laps = 1,
            startDomain = ActiveDomain.BOAT,
            weatherPreset = SimulationPreset.TROPICAL_COVE,
            goldTimeSec = 68f,
            silverTimeSec = 82f,
            bronzeTimeSec = 98f,
            firstPlaceCredits = 320,
            trainingTip = "Hit the glowing center of each Hot-Swap Transition Arch to carry speed + earn a Hot-Swap Boost!",
            gates = listOf(
                RaceGateDef(0f, 52f, radius = 16f, kind = GateKind.WATER_SLALOM, coachTip = "Charge straight toward the glowing amber Beach Arch!"),
                RaceGateDef(0f, -14f, radius = 15f, kind = GateKind.HOTSWAP_TO_FOOT, coachTip = "HOT-SWAP TO SPRINT! Dash up Haven Ridge to the Summit Flag!"),
                RaceGateDef(-14f, -64f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(0f, -110f, radius = 14f, kind = GateKind.SUMMIT_FLAG, coachTip = "WING-CHUTE OPEN! Glide right back into the glowing blue Sea Arch!"),
                RaceGateDef(8f, -16f, radius = 16f, kind = GateKind.HOTSWAP_TO_BOAT, coachTip = "BACK ON THE WATER! Carve the bay buoys to the finish!"),
                RaceGateDef(76f, 34f, radius = 16f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(12f, 88f, radius = 18f, kind = GateKind.WATER_SLALOM)
            )
        ),
        RaceEventDef(
            id = "mixed_amateur",
            discipline = RaceDiscipline.MIXED,
            tier = DifficultyTier.AMATEUR,
            title = "Sunstone Sea-to-Dunes Raid",
            subtitle = "Offshore boat sprint -> 4x4 ATV dune loop -> Bay dash",
            islandSummary = "Haven -> Sunstone Peninsula",
            laps = 1,
            startDomain = ActiveDomain.BOAT,
            weatherPreset = SimulationPreset.GOLDEN_HOUR,
            goldTimeSec = 80f,
            silverTimeSec = 96f,
            bronzeTimeSec = 114f,
            firstPlaceCredits = 520,
            trainingTip = "Blast across the strait to Sunstone Beach, rally the 4x4 over the dunes, and relaunch!",
            gates = listOf(
                RaceGateDef(-75f, 85f, radius = 17f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-195f, 165f, radius = 17f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-286f, 232f, radius = 16f, kind = GateKind.HOTSWAP_TO_ATV),
                RaceGateDef(-342f, 266f, radius = 13f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-384f, 304f, radius = 14f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-326f, 316f, radius = 14f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(-280f, 240f, radius = 16f, kind = GateKind.HOTSWAP_TO_BOAT),
                RaceGateDef(-155f, 160f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-20f, 65f, radius = 18f, kind = GateKind.WATER_SLALOM)
            )
        ),
        RaceEventDef(
            id = "mixed_pro",
            discipline = RaceDiscipline.MIXED,
            tier = DifficultyTier.PRO,
            title = "Caldera Sky-Sea Triathlon",
            subtitle = "Boat charge -> Volcanic Summit Foot & Wing-Chute -> Seaplane Sky Finish",
            islandSummary = "Haven -> Caldera Spires -> Haven",
            laps = 1,
            startDomain = ActiveDomain.BOAT,
            weatherPreset = SimulationPreset.GOLDEN_HOUR,
            goldTimeSec = 90f,
            silverTimeSec = 108f,
            bronzeTimeSec = 128f,
            firstPlaceCredits = 840,
            trainingTip = "All 3 domains in one run: Boat to Caldera -> Sprint & Wing-Chute -> Launch the Seaplane home!",
            gates = listOf(
                RaceGateDef(95f, -5f, radius = 17f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(215f, -95f, radius = 17f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(306f, -166f, radius = 16f, kind = GateKind.HOTSWAP_TO_FOOT),
                RaceGateDef(344f, -220f, radius = 14f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(380f, -268f, radius = 15f, kind = GateKind.SUMMIT_FLAG),
                RaceGateDef(296f, -160f, radius = 17f, kind = GateKind.HOTSWAP_TO_SEAPLANE),
                RaceGateDef(220f, -90f, targetAltitude = 20f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(115f, -10f, targetAltitude = 24f, radius = 21f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(0f, 62f, targetAltitude = 14f, radius = 22f, kind = GateKind.SKY_PYLON_RING)
            )
        ),
        RaceEventDef(
            id = "mixed_expert",
            discipline = RaceDiscipline.MIXED,
            tier = DifficultyTier.EXPERT,
            title = "TideForge Grand Championship",
            subtitle = "Boat -> Stormwatch ATV -> Seaplane Air-Raid across the entire Archipelago",
            islandSummary = "Haven -> Emerald -> Stormwatch -> Caldera -> Driftwood",
            laps = 1,
            startDomain = ActiveDomain.BOAT,
            weatherPreset = SimulationPreset.ATLANTIC_STORM,
            goldTimeSec = 118f,
            silverTimeSec = 140f,
            bronzeTimeSec = 165f,
            firstPlaceCredits = 1500,
            trainingTip = "The ultimate tri-domain crown: master Boat, 4x4 ATV, and Seaplane in raging storm swells!",
            gates = listOf(
                RaceGateDef(-125f, -35f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-230f, -210f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-145f, -380f, radius = 18f, kind = GateKind.WATER_SLALOM),
                RaceGateDef(-56f, -456f, radius = 16f, kind = GateKind.HOTSWAP_TO_ATV),
                RaceGateDef(-18f, -516f, radius = 14f, kind = GateKind.LAND_CHECKPOINT),
                RaceGateDef(6f, -562f, radius = 15f, kind = GateKind.SUMMIT_FLAG),
                RaceGateDef(-50f, -452f, radius = 17f, kind = GateKind.HOTSWAP_TO_SEAPLANE),
                RaceGateDef(165f, -395f, targetAltitude = 24f, radius = 22f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(380f, -270f, targetAltitude = 42f, radius = 22f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(360f, 280f, targetAltitude = 22f, radius = 22f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(120f, 130f, targetAltitude = 14f, radius = 22f, kind = GateKind.SKY_PYLON_RING),
                RaceGateDef(0f, 55f, targetAltitude = 12f, radius = 24f, kind = GateKind.SKY_PYLON_RING)
            )
        )
    )

    fun byId(id: String): RaceEventDef = allEvents.firstOrNull { it.id == id } ?: allEvents.first()

    fun forDiscipline(discipline: RaceDiscipline): List<RaceEventDef> =
        allEvents.filter { it.discipline == discipline }.sortedBy { it.tier.index }

    fun find(discipline: RaceDiscipline, tier: DifficultyTier): RaceEventDef =
        allEvents.firstOrNull { it.discipline == discipline && it.tier == tier } ?: allEvents.first()
}
