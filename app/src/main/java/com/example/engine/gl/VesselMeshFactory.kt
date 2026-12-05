package com.example.engine.gl

/**
 * Complete GPU mesh bundle for all 5 racing water/air vessels, the Dune Raid 4x4 ATV
 * (with articulated handlebars, double-wishbone suspension & 2-part knobby tire + billet rim),
 * the 12-part sculpted articulated Hero Character + Wing-Chute, and 3D race-course sightline props.
 */
class VesselMeshBundle(
    // 1. Apex Ski Pro (Jet-Ski)
    val jetSkiHull: GlMesh,
    val jetSkiTrim: GlMesh,
    val jetSkiHandlebar: GlMesh,
    // 2. F1 Tunnel Cat (Inshore Tunnel)
    val tunnelHull: GlMesh,
    val tunnelCanopyFrame: GlMesh,
    val tunnelGlass: GlMesh,
    val tunnelDisplays: GlMesh,
    val tunnelWheel: GlMesh,
    // 3. Valkyrie Hydro (3-Point Hydroplane)
    val hydroHull: GlMesh,
    val hydroCanopy: GlMesh,
    val hydroCanopyGlass: GlMesh,
    val hydroInterior: GlMesh,
    val hydroDisplays: GlMesh,
    val hydroWheel: GlMesh,
    val hydroThrottle: GlMesh,
    val hydroWings: GlMesh,
    val hydroTurnFin: GlMesh,
    // 4. Tempest V-42 (Offshore Deep-V Hull)
    val vHull: GlMesh,
    val vHullCabin: GlMesh,
    val vHullGlass: GlMesh,
    val vHullInterior: GlMesh,
    val vHullDisplays: GlMesh,
    val vHullWheel: GlMesh,
    val vHullThrottle: GlMesh,
    val vHullHardtop: GlMesh,
    val vHullRigging: GlMesh,
    val vHullRails: GlMesh,
    val vHullOutboard: GlMesh,
    // 5. Corsair Float (Amphibious Twin-Float Seaplane)
    val seaplaneAirframe: GlMesh,
    val seaplanePontoons: GlMesh,
    val seaplaneInterior: GlMesh,
    val seaplaneDisplays: GlMesh,
    val seaplaneYoke: GlMesh,
    val seaplaneGlass: GlMesh,
    val seaplanePropeller: GlMesh,
    val seaplanePropBlur: GlMesh,
    // 6. Dune Raid 4x4 ATV
    val atvChassis: GlMesh,
    val atvCage: GlMesh,
    val atvHandlebar: GlMesh,
    val atvWishbone: GlMesh,
    val atvTire: GlMesh,
    val atvRim: GlMesh,
    // 7. 12-Part Sculpted Articulated Hero Athlete + Wing-Chute
    val heroTorso: GlMesh,
    val heroLifeVest: GlMesh,
    val heroHelmetShell: GlMesh,
    val heroHelmetVisor: GlMesh,
    val heroUpperArm: GlMesh,
    val heroForearmHand: GlMesh,
    val heroThigh: GlMesh,
    val heroShinBoot: GlMesh,
    val wingChuteCanopy: GlMesh,
    // 8. 3D Race-Course Sightlines & Props
    val beaconSpire: GlMesh,
    val turnChevron: GlMesh,
    val transitionArch: GlMesh,
    val skyPylonRing: GlMesh,
    val summitFlag: GlMesh,
    val roofWaypointArrow: GlMesh,
    val trailStake: GlMesh
) {
    fun destroy() {
        jetSkiHull.destroy(); jetSkiTrim.destroy(); jetSkiHandlebar.destroy()
        tunnelHull.destroy(); tunnelCanopyFrame.destroy(); tunnelGlass.destroy()
        tunnelDisplays.destroy(); tunnelWheel.destroy()
        hydroHull.destroy(); hydroCanopy.destroy(); hydroCanopyGlass.destroy()
        hydroInterior.destroy(); hydroDisplays.destroy(); hydroWheel.destroy()
        hydroThrottle.destroy(); hydroWings.destroy(); hydroTurnFin.destroy()
        vHull.destroy(); vHullCabin.destroy(); vHullGlass.destroy()
        vHullInterior.destroy(); vHullDisplays.destroy(); vHullWheel.destroy()
        vHullThrottle.destroy(); vHullHardtop.destroy(); vHullRigging.destroy()
        vHullRails.destroy(); vHullOutboard.destroy()
        seaplaneAirframe.destroy(); seaplanePontoons.destroy()
        seaplaneInterior.destroy(); seaplaneDisplays.destroy(); seaplaneYoke.destroy()
        seaplaneGlass.destroy(); seaplanePropeller.destroy(); seaplanePropBlur.destroy()
        atvChassis.destroy(); atvCage.destroy(); atvHandlebar.destroy()
        atvWishbone.destroy(); atvTire.destroy(); atvRim.destroy()
        heroTorso.destroy(); heroLifeVest.destroy(); heroHelmetShell.destroy(); heroHelmetVisor.destroy()
        heroUpperArm.destroy(); heroForearmHand.destroy(); heroThigh.destroy(); heroShinBoot.destroy()
        wingChuteCanopy.destroy()
        beaconSpire.destroy(); turnChevron.destroy(); transitionArch.destroy()
        skyPylonRing.destroy(); summitFlag.destroy()
        roofWaypointArrow.destroy(); trailStake.destroy()
    }
}

/**
 * Facade for procedural racing fleet & track prop mesh generation.
 */
object VesselMeshFactory {

    fun createAll(): VesselMeshBundle = VesselMeshBundle(
        jetSkiHull = RacingCraftMeshes.createJetSkiHull(),
        jetSkiTrim = RacingCraftMeshes.createJetSkiTrim(),
        jetSkiHandlebar = RacingCraftMeshes.createJetSkiHandlebar(),
        tunnelHull = RacingCraftMeshes.createTunnelCatHull(),
        tunnelCanopyFrame = RacingCraftMeshes.createTunnelCatCanopyFrame(),
        tunnelGlass = RacingCraftMeshes.createTunnelCatGlass(),
        tunnelDisplays = RacingCraftMeshes.createTunnelCatDisplays(),
        tunnelWheel = VesselMeshBuilder.createRaceYokeMesh(halfWidth = 0.11f, halfHeight = 0.068f),
        hydroHull = CruiserAndHydroMeshes.createHydroplaneHull(),
        hydroCanopy = CruiserAndHydroMeshes.createHydroplaneCanopyFrame(),
        hydroCanopyGlass = CruiserAndHydroMeshes.createHydroplaneCanopyGlass(),
        hydroInterior = CruiserAndHydroMeshes.createHydroplaneInterior(),
        hydroDisplays = CruiserAndHydroMeshes.createHydroplaneDisplays(),
        hydroWheel = VesselMeshBuilder.createRaceYokeMesh(halfWidth = 0.095f, halfHeight = 0.062f),
        hydroThrottle = VesselMeshBuilder.createThrottleMesh(leverCount = 1, leverHeight = 0.085f, spacing = 0f, knobWidth = 0.038f),
        hydroWings = CruiserAndHydroMeshes.createHydroplaneWings(),
        hydroTurnFin = CruiserAndHydroMeshes.createHydroplaneTurnFin(),
        vHull = CruiserAndHydroMeshes.createPatrolCruiserHull(),
        vHullCabin = CruiserAndHydroMeshes.createPatrolCruiserCabin(),
        vHullGlass = CruiserAndHydroMeshes.createPatrolCruiserGlass(),
        vHullInterior = CruiserAndHydroMeshes.createPatrolCruiserInterior(),
        vHullDisplays = CruiserAndHydroMeshes.createPatrolCruiserDisplays(),
        vHullWheel = VesselMeshBuilder.createHelmWheelMesh(radius = 0.135f, spokeCount = 3, rimRadius = 0.015f, hubDepth = 0.055f),
        vHullThrottle = VesselMeshBuilder.createThrottleMesh(leverCount = 2, leverHeight = 0.105f, spacing = 0.036f, knobWidth = 0.055f),
        vHullHardtop = CruiserAndHydroMeshes.createPatrolCruiserHardtop(),
        vHullRigging = CruiserAndHydroMeshes.createPatrolCruiserRigging(),
        vHullRails = CruiserAndHydroMeshes.createPatrolCruiserRails(),
        vHullOutboard = CruiserAndHydroMeshes.createSculptedOutboard(),
        seaplaneAirframe = RacingCraftMeshes.createSeaplaneAirframe(),
        seaplanePontoons = RacingCraftMeshes.createSeaplanePontoons(),
        seaplaneInterior = RacingCraftMeshes.createSeaplaneInterior(),
        seaplaneDisplays = RacingCraftMeshes.createSeaplaneDisplays(),
        seaplaneYoke = VesselMeshBuilder.createRaceYokeMesh(halfWidth = 0.13f, halfHeight = 0.082f),
        seaplaneGlass = RacingCraftMeshes.createSeaplaneGlass(),
        seaplanePropeller = RacingCraftMeshes.createSeaplanePropeller(),
        seaplanePropBlur = RacingCraftMeshes.createSeaplanePropBlur(),
        atvChassis = RacingCraftMeshes.createAtvChassis(),
        atvCage = RacingCraftMeshes.createAtvCageAndBars(),
        atvHandlebar = RacingCraftMeshes.createAtvHandlebar(),
        atvWishbone = RacingCraftMeshes.createAtvWishbone(),
        atvTire = RacingCraftMeshes.createAtvTire(),
        atvRim = RacingCraftMeshes.createAtvRim(),
        heroTorso = HeroCharacterMeshes.createHeroTorso(),
        heroLifeVest = HeroCharacterMeshes.createHeroLifeVest(),
        heroHelmetShell = HeroCharacterMeshes.createHeroHelmetShell(),
        heroHelmetVisor = HeroCharacterMeshes.createHeroHelmetVisor(),
        heroUpperArm = HeroCharacterMeshes.createHeroUpperArm(),
        heroForearmHand = HeroCharacterMeshes.createHeroForearmHand(),
        heroThigh = HeroCharacterMeshes.createHeroThigh(),
        heroShinBoot = HeroCharacterMeshes.createHeroShinBoot(),
        wingChuteCanopy = HeroCharacterMeshes.createWingChuteCanopy(),
        beaconSpire = RacePropMeshes.createBeaconSpireMesh(),
        turnChevron = RacePropMeshes.createTurnChevronMesh(),
        transitionArch = RacePropMeshes.createTransitionArchMesh(),
        skyPylonRing = RacePropMeshes.createSkyPylonRingMesh(),
        summitFlag = RacePropMeshes.createSummitFlagMesh(),
        roofWaypointArrow = RacePropMeshes.createRoofWaypointArrowMesh(),
        trailStake = RacePropMeshes.createTrailStakeMesh()
    )
}
