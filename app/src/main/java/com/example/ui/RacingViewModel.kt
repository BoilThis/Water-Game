package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CraftTuningEntity
import com.example.data.local.EventRecordEntity
import com.example.data.local.PlayerPreferences
import com.example.data.local.RacerProfileEntity
import com.example.data.local.RacingDatabase
import com.example.data.local.RacingRepository
import com.example.data.local.UpgradeStat
import com.example.engine.audio.RacingAudioEngine
import com.example.engine.audio.RacingHapticsEngine
import com.example.engine.gl.EngineCommand
import com.example.engine.gl.WaterEngineRenderer
import com.example.engine.model.ActiveDomain
import com.example.engine.model.AppScreen
import com.example.engine.model.CameraViewMode
import com.example.engine.model.CraftCategory
import com.example.engine.model.CraftId
import com.example.engine.model.DebugConfigTab
import com.example.engine.model.DifficultyTier
import com.example.engine.model.EngineTelemetry
import com.example.engine.model.QualityTier
import com.example.engine.model.RaceDiscipline
import com.example.engine.model.RacePhase
import com.example.engine.model.RacePlayMode
import com.example.engine.model.RaceResultSummary
import com.example.engine.model.SimulationParams
import com.example.engine.model.SimulationPreset
import com.example.engine.model.TouchMode
import com.example.engine.racing.RaceEventCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RacingUiState(
    val screen: AppScreen = AppScreen.TITLE,
    val selectedDiscipline: RaceDiscipline = RaceDiscipline.BOAT,
    val selectedTier: DifficultyTier = DifficultyTier.TRAINING,
    val selectedPlayMode: RacePlayMode = RacePlayMode.CHAMPIONSHIP,
    val garageCraft: CraftId = CraftId.JET_SKI,
    val showFullMap: Boolean = false,
    val showPauseModal: Boolean = false,
    val showDebugConfig: Boolean = false,
    val debugTab: DebugConfigTab = DebugConfigTab.CONTROLS,
    val aiDifficultyOverride: DifficultyTier? = null,
    val touchMode: TouchMode = TouchMode.ORBIT_CAMERA,
    val params: SimulationParams = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE),
    val profile: RacerProfileEntity = RacerProfileEntity(),
    val craftEntities: Map<CraftId, CraftTuningEntity> = emptyMap(),
    val eventRecords: Map<String, EventRecordEntity> = emptyMap(),
    val lastCompletedResult: RaceResultSummary? = null,
    val seaplaneThrottle: Float = 0.78f,
    val autoThrottleEnabled: Boolean = false,
    val audioEnabled: Boolean = true,
    val audioVolume: Float = 0.80f,
    val hapticsEnabled: Boolean = true,
    val cameraShakeEnabled: Boolean = true
) {
    val totalMedalsEarned: Int
        get() = eventRecords.values.sumOf { it.bestMedalRank.coerceIn(0, 3) }

    val maxPossibleMedals: Int
        get() = RaceEventCatalog.allEvents.size * 3 // 48 medals total (16 events x 3)

    fun isTierUnlocked(discipline: RaceDiscipline, tier: DifficultyTier): Boolean =
        tier.index <= profile.unlockedTierFor(discipline)

    fun isCraftUnlocked(craftId: CraftId): Boolean =
        craftEntities[craftId]?.unlocked ?: (craftId.unlockCost == 0)
}

private data class TransientUiState(
    val screen: AppScreen = AppScreen.TITLE,
    val selectedDiscipline: RaceDiscipline = RaceDiscipline.BOAT,
    val selectedTier: DifficultyTier = DifficultyTier.TRAINING,
    val selectedPlayMode: RacePlayMode = RacePlayMode.CHAMPIONSHIP,
    val garageCraft: CraftId = CraftId.JET_SKI,
    val showFullMap: Boolean = false,
    val showPauseModal: Boolean = false,
    val showDebugConfig: Boolean = false,
    val debugTab: DebugConfigTab = DebugConfigTab.CONTROLS,
    val aiDifficultyOverride: DifficultyTier? = null,
    val touchMode: TouchMode = TouchMode.ORBIT_CAMERA,
    val params: SimulationParams = SimulationParams.forPreset(SimulationPreset.TROPICAL_COVE),
    val lastCompletedResult: RaceResultSummary? = null,
    val seaplaneThrottle: Float = 0.78f,
    val autoThrottleEnabled: Boolean = false,
    val audioEnabled: Boolean = true,
    val audioVolume: Float = 0.80f,
    val hapticsEnabled: Boolean = true,
    val cameraShakeEnabled: Boolean = true
)

class RacingViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = RacingRepository(RacingDatabase.getInstance(application).racingDao())
    private val playerPrefs = PlayerPreferences(application)
    private val initialPrefs = playerPrefs.load()
    private val audioEngine = RacingAudioEngine()
    private val hapticsEngine = RacingHapticsEngine(application)

    private val transient = MutableStateFlow(
        TransientUiState(
            autoThrottleEnabled = initialPrefs.autoThrottleEnabled,
            audioEnabled = initialPrefs.audioEnabled,
            audioVolume = initialPrefs.audioVolume,
            hapticsEnabled = initialPrefs.hapticsEnabled,
            cameraShakeEnabled = initialPrefs.cameraShakeEnabled
        )
    )
    private val _telemetry = MutableStateFlow(EngineTelemetry())
    val telemetry: StateFlow<EngineTelemetry> = _telemetry

    private var recordedFinishKey: String? = null
    private var currentThrottle = 0f
    private var currentSteer = 0f
    private var currentBoost = false

    val renderer: WaterEngineRenderer = WaterEngineRenderer(
        onTelemetry = { telemetry -> handleIncomingTelemetry(telemetry) },
        onFeedbackEvent = { event ->
            audioEngine.onFeedbackEvent(event)
            hapticsEngine.onFeedbackEvent(event)
        }
    )

    val uiState: StateFlow<RacingUiState> = combine(
        transient,
        repository.profileFlow,
        repository.craftListFlow,
        repository.recordsFlow
    ) { tr, profile, crafts, records ->
        val craftMap = crafts.mapNotNull { entity ->
            runCatching { CraftId.valueOf(entity.craftId) to entity }.getOrNull()
        }.toMap()
        val recordMap = records.associateBy { it.eventId }

        RacingUiState(
            screen = tr.screen,
            selectedDiscipline = tr.selectedDiscipline,
            selectedTier = tr.selectedTier,
            selectedPlayMode = tr.selectedPlayMode,
            garageCraft = tr.garageCraft,
            showFullMap = tr.showFullMap,
            showPauseModal = tr.showPauseModal,
            showDebugConfig = tr.showDebugConfig,
            debugTab = tr.debugTab,
            aiDifficultyOverride = tr.aiDifficultyOverride,
            touchMode = tr.touchMode,
            params = tr.params,
            profile = profile,
            craftEntities = craftMap,
            eventRecords = recordMap,
            lastCompletedResult = tr.lastCompletedResult,
            seaplaneThrottle = tr.seaplaneThrottle,
            autoThrottleEnabled = tr.autoThrottleEnabled,
            audioEnabled = tr.audioEnabled,
            audioVolume = tr.audioVolume,
            hapticsEnabled = tr.hapticsEnabled,
            cameraShakeEnabled = tr.cameraShakeEnabled
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RacingUiState(
            autoThrottleEnabled = initialPrefs.autoThrottleEnabled,
            audioEnabled = initialPrefs.audioEnabled,
            audioVolume = initialPrefs.audioVolume,
            hapticsEnabled = initialPrefs.hapticsEnabled,
            cameraShakeEnabled = initialPrefs.cameraShakeEnabled
        )
    )

    init {
        renderer.updateParams(transient.value.params)
        renderer.setCameraShakeEnabled(initialPrefs.cameraShakeEnabled)
        audioEngine.setEnabled(initialPrefs.audioEnabled)
        audioEngine.setVolume(initialPrefs.audioVolume)
        hapticsEngine.setEnabled(initialPrefs.hapticsEnabled)
        audioEngine.start()

        viewModelScope.launch {
            repository.ensureSeeded()
        }
        viewModelScope.launch {
            combine(repository.profileFlow, repository.craftListFlow) { profile, crafts ->
                profile to crafts
            }.collect { (profile, crafts) ->
                val tuningMap = crafts.mapNotNull { entity ->
                    runCatching { CraftId.valueOf(entity.craftId) to entity.toDomain() }.getOrNull()
                }.toMap()
                renderer.enqueue(
                    EngineCommand.UpdateLoadout(
                        boat = profile.boatCraftId(),
                        land = profile.landCraftId(),
                        air = profile.airCraftId(),
                        tunings = tuningMap
                    )
                )
                renderer.enqueue(EngineCommand.SetInvertPitch(profile.invertPitch))
            }
        }
    }

    fun onAppPaused() {
        audioEngine.onAppPause()
    }

    fun onAppResumed() {
        audioEngine.onAppResume()
    }

    override fun onCleared() {
        audioEngine.release()
        super.onCleared()
    }

    private fun handleIncomingTelemetry(telemetry: EngineTelemetry) {
        _telemetry.value = telemetry

        // Feed continuous engine/water/prop audio synthesis from 15 Hz telemetry
        val tr = transient.value
        val race = telemetry.race
        val audible = tr.screen == AppScreen.RACING &&
            !tr.params.paused &&
            (race.phase == RacePhase.RACING || race.playMode == RacePlayMode.FREE_CRUISE || race.phase == RacePhase.COUNTDOWN)
        val maxSpeedRef = when (race.activeDomain) {
            ActiveDomain.SEAPLANE_AIR -> 88f
            ActiveDomain.BOAT, ActiveDomain.SEAPLANE_WATER -> 58f
            ActiveDomain.ISLAND_ATV -> 86f
            else -> 50f
        }
        val speedNorm = (race.speedDisplay / maxSpeedRef).coerceIn(0f, 1.35f)
        val throttleNorm = if (race.activeDomain == ActiveDomain.SEAPLANE_AIR || race.activeDomain == ActiveDomain.SEAPLANE_WATER) {
            tr.seaplaneThrottle
        } else {
            kotlin.math.abs(currentThrottle).coerceIn(0f, 1f)
        }
        audioEngine.updateContinuous(
            domain = race.activeDomain,
            speedNorm = speedNorm,
            throttleNorm = throttleNorm,
            boostActive = race.boostActive,
            engineAudible = audible,
            isCapsized = race.isCapsized
        )

        val finished = race.finishedResult
        if (finished != null && race.phase == RacePhase.FINISHED) {
            val key = "${finished.eventId}_${"%.2f".format(finished.finishTimeSec)}"
            if (key != recordedFinishKey) {
                recordedFinishKey = key
                viewModelScope.launch {
                    val saved = repository.recordRaceResult(finished)
                    transient.update {
                        it.copy(
                            lastCompletedResult = saved,
                            screen = AppScreen.RESULTS,
                            showFullMap = false,
                            showPauseModal = false
                        )
                    }
                    setPlayerControls(0f, 0f, false)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Navigation & Screens
    // -------------------------------------------------------------------------
    fun openTitle() {
        setPlayerControls(0f, 0f, false)
        val params = transient.value.params.copy(paused = false, cameraViewMode = CameraViewMode.ORBIT)
        renderer.updateParams(params)
        renderer.enqueue(EngineCommand.EnterTitleBackdrop)
        transient.update {
            it.copy(
                screen = AppScreen.TITLE,
                showFullMap = false,
                showPauseModal = false,
                params = params
            )
        }
    }

    fun openRaceModeSelect(discipline: RaceDiscipline? = null) {
        transient.update { st ->
            val disc = discipline ?: st.selectedDiscipline
            val maxTier = uiState.value.profile.unlockedTierFor(disc)
            val tier = if (st.selectedTier.index > maxTier) DifficultyTier.fromIndex(maxTier) else st.selectedTier
            st.copy(
                screen = AppScreen.RACE_MODE_SELECT,
                selectedDiscipline = disc,
                selectedTier = tier,
                showFullMap = false,
                showPauseModal = false
            )
        }
    }

    fun selectDiscipline(discipline: RaceDiscipline) {
        val maxUnlocked = uiState.value.profile.unlockedTierFor(discipline)
        transient.update { st ->
            val clampedTier = if (st.selectedTier.index > maxUnlocked) DifficultyTier.fromIndex(maxUnlocked) else st.selectedTier
            st.copy(selectedDiscipline = discipline, selectedTier = clampedTier)
        }
    }

    fun selectTier(tier: DifficultyTier) {
        if (!uiState.value.isTierUnlocked(transient.value.selectedDiscipline, tier)) return
        transient.update { it.copy(selectedTier = tier) }
    }

    fun selectPlayMode(mode: RacePlayMode) {
        transient.update { it.copy(selectedPlayMode = mode) }
    }

    fun openGarage(initialCraft: CraftId? = null) {
        val craft = initialCraft ?: uiState.value.profile.boatCraftId()
        val params = transient.value.params.copy(paused = false, cameraViewMode = CameraViewMode.ORBIT)
        renderer.updateParams(params)
        renderer.enqueue(EngineCommand.EnterGarageShowcase(craft))
        transient.update {
            it.copy(
                screen = AppScreen.GARAGE,
                garageCraft = craft,
                showFullMap = false,
                showPauseModal = false,
                params = params
            )
        }
    }

    fun previewGarageCraft(craftId: CraftId) {
        // Preview the 3D craft on the turntable without silently overriding the player's equipped craft
        renderer.enqueue(EngineCommand.EnterGarageShowcase(craftId))
        transient.update { it.copy(garageCraft = craftId) }
    }

    fun equipOrBuyCraft(craftId: CraftId) {
        viewModelScope.launch {
            if (uiState.value.isCraftUnlocked(craftId)) {
                repository.selectCraft(craftId)
            } else {
                repository.purchaseCraft(craftId)
            }
        }
    }

    fun upgradeGarageCraft(craftId: CraftId, stat: UpgradeStat) {
        viewModelScope.launch {
            repository.upgradeCraft(craftId, stat)
        }
    }

    fun launchSelectedRace() {
        val st = uiState.value
        val event = RaceEventCatalog.find(st.selectedDiscipline, st.selectedTier)
        launchEvent(event.id, st.selectedPlayMode)
    }

    fun launchEvent(eventId: String, playMode: RacePlayMode) {
        recordedFinishKey = null
        val event = RaceEventCatalog.byId(eventId)
        val cur = transient.value.params
        val presetParams = SimulationParams.forPreset(
            preset = event.weatherPreset,
            currentQuality = cur.qualityTier,
            autoQuality = cur.autoQualityEnabled,
            vesselType = uiState.value.profile.boatCraftId().vesselType ?: cur.vesselType
        ).copy(
            paused = false,
            cameraViewMode = CameraViewMode.BOAT_CHASE,
            ssrEnabled = cur.ssrEnabled,
            cloudShadowsEnabled = cur.cloudShadowsEnabled,
            planarReflectionsEnabled = cur.planarReflectionsEnabled,
            bloomAndGodRaysEnabled = cur.bloomAndGodRaysEnabled,
            dynamicShadowsEnabled = cur.dynamicShadowsEnabled,
            causticsAndPebblesEnabled = cur.causticsAndPebblesEnabled
        )
        renderer.updateParams(presetParams)
        renderer.enqueue(EngineCommand.StartRace(event.id, playMode))
        setPlayerControls(0f, 0f, false)
        setSeaplaneThrottle(0.78f)
        transient.update {
            it.copy(
                screen = AppScreen.RACING,
                selectedDiscipline = event.discipline,
                selectedTier = event.tier,
                selectedPlayMode = playMode,
                params = presetParams,
                showFullMap = false,
                showPauseModal = false,
                lastCompletedResult = null
            )
        }
    }

    fun launchFreeCruise(domain: ActiveDomain = ActiveDomain.BOAT) {
        recordedFinishKey = null
        val cur = transient.value.params
        val nextParams = cur.copy(paused = false, cameraViewMode = CameraViewMode.BOAT_CHASE)
        renderer.updateParams(nextParams)
        renderer.enqueue(EngineCommand.StartFreeCruise(domain))
        setPlayerControls(0f, 0f, false)
        setSeaplaneThrottle(0.78f)
        transient.update {
            it.copy(
                screen = AppScreen.RACING,
                selectedPlayMode = RacePlayMode.FREE_CRUISE,
                params = nextParams,
                showFullMap = false,
                showPauseModal = false,
                lastCompletedResult = null
            )
        }
    }

    fun launchRematch() {
        val res = uiState.value.lastCompletedResult ?: return
        launchEvent(res.eventId, res.playMode)
    }

    fun launchNextTierAfterResult() {
        val res = uiState.value.lastCompletedResult ?: return
        val nextTier = DifficultyTier.entries.firstOrNull { it.index == res.tier.index + 1 }
        if (nextTier != null && uiState.value.isTierUnlocked(res.discipline, nextTier)) {
            val ev = RaceEventCatalog.find(res.discipline, nextTier)
            launchEvent(ev.id, res.playMode)
        } else {
            openRaceModeSelect(res.discipline)
        }
    }

    // -------------------------------------------------------------------------
    // Racing Controls, Map, Pause & Camera
    // -------------------------------------------------------------------------
    fun setThumbstick(throttle: Float, steer: Float) {
        currentThrottle = throttle.coerceIn(-1f, 1f)
        currentSteer = steer.coerceIn(-1f, 1f)
        renderer.setPlayerControl(currentThrottle, currentSteer, currentBoost)
    }

    fun setBoostPressed(pressed: Boolean) {
        currentBoost = pressed
        renderer.setPlayerControl(currentThrottle, currentSteer, currentBoost)
    }

    fun setSeaplaneThrottle(throttle: Float) {
        val clamped = throttle.coerceIn(0f, 1f)
        renderer.setSeaplaneThrottle(clamped)
        transient.update { it.copy(seaplaneThrottle = clamped) }
    }

    private fun setPlayerControls(throttle: Float, steer: Float, boost: Boolean) {
        currentThrottle = throttle
        currentSteer = steer
        currentBoost = boost
        renderer.setPlayerControl(throttle, steer, boost)
    }

    fun swapFreeCruiseDomain(domain: ActiveDomain) {
        if (domain == ActiveDomain.SEAPLANE_WATER || domain == ActiveDomain.SEAPLANE_AIR) {
            setSeaplaneThrottle(0.78f)
        }
        renderer.enqueue(EngineCommand.SwapPlayerDomain(domain))
    }

    fun recoverPlayer() {
        renderer.enqueue(EngineCommand.RecoverPlayer)
    }

    fun dismissCoachTip() {
        renderer.enqueue(EngineCommand.DismissCoachTip)
    }

    fun teleportToMapCoords(x: Float, z: Float, forceDomain: ActiveDomain? = null) {
        renderer.enqueue(EngineCommand.TeleportPlayer(x, z, forceDomain))
        transient.update { it.copy(showFullMap = false) }
    }

    fun toggleFullMap(show: Boolean? = null) {
        transient.update { st ->
            val next = show ?: !st.showFullMap
            st.copy(showFullMap = next)
        }
    }

    fun setPaused(paused: Boolean) {
        val nextParams = transient.value.params.copy(paused = paused)
        renderer.updateParams(nextParams)
        if (paused) setPlayerControls(0f, 0f, false)
        transient.update { it.copy(showPauseModal = paused, params = nextParams) }
    }

    fun cycleCameraView() {
        val nextCam = when (transient.value.params.cameraViewMode) {
            CameraViewMode.BOAT_CHASE -> CameraViewMode.CAPTAIN_FPV
            CameraViewMode.CAPTAIN_FPV -> CameraViewMode.ORBIT
            else -> CameraViewMode.BOAT_CHASE
        }
        val nextParams = transient.value.params.copy(cameraViewMode = nextCam)
        renderer.updateParams(nextParams)
        renderer.enqueue(EngineCommand.SetCameraViewMode(nextCam, preserveFromChase = nextCam == CameraViewMode.ORBIT))
        transient.update { it.copy(params = nextParams) }
    }

    fun onOrbit(dxNorm: Float, dyNorm: Float) {
        renderer.enqueue(EngineCommand.Orbit(dxNorm, dyNorm))
    }

    fun onZoom(scale: Float) {
        renderer.enqueue(EngineCommand.Zoom(scale))
    }

    fun onStir(normX: Float, normY: Float, dxNorm: Float, dyNorm: Float) {
        renderer.enqueue(EngineCommand.Stir(normX, normY, dxNorm, dyNorm))
    }

    fun resetCamera() {
        renderer.enqueue(EngineCommand.ResetCamera)
    }

    // -------------------------------------------------------------------------
    // Debug Config Screen (Perf, Ocean, Sky, Race Debug)
    // -------------------------------------------------------------------------
    fun toggleDebugConfig(show: Boolean? = null) {
        transient.update { st ->
            st.copy(showDebugConfig = show ?: !st.showDebugConfig)
        }
    }

    fun selectDebugTab(tab: DebugConfigTab) {
        transient.update { it.copy(debugTab = tab) }
    }

    fun updateParams(transform: (SimulationParams) -> SimulationParams) {
        transient.update { st ->
            val updated = transform(st.params)
            renderer.updateParams(updated)
            st.copy(params = updated)
        }
    }

    fun applyWeatherPreset(preset: SimulationPreset) {
        val cur = transient.value.params
        val updated = SimulationParams.forPreset(
            preset = preset,
            currentQuality = cur.qualityTier,
            autoQuality = cur.autoQualityEnabled,
            vesselType = cur.vesselType
        ).copy(
            paused = cur.paused,
            cameraViewMode = cur.cameraViewMode,
            ssrEnabled = cur.ssrEnabled,
            cloudShadowsEnabled = cur.cloudShadowsEnabled,
            planarReflectionsEnabled = cur.planarReflectionsEnabled,
            bloomAndGodRaysEnabled = cur.bloomAndGodRaysEnabled,
            dynamicShadowsEnabled = cur.dynamicShadowsEnabled,
            causticsAndPebblesEnabled = cur.causticsAndPebblesEnabled
        )
        renderer.updateParams(updated)
        transient.update { it.copy(params = updated) }
    }

    fun setQualityTier(tier: QualityTier) {
        updateParams { it.copy(qualityTier = tier, autoQualityEnabled = false) }
    }

    fun setAutoQuality(enabled: Boolean) {
        updateParams { it.copy(autoQualityEnabled = enabled) }
    }

    fun setInvertPitch(invert: Boolean) {
        viewModelScope.launch { repository.setInvertPitch(invert) }
    }

    fun setAutoThrottle(enabled: Boolean) {
        playerPrefs.setAutoThrottle(enabled)
        transient.update { it.copy(autoThrottleEnabled = enabled) }
    }

    fun setAudioEnabled(enabled: Boolean) {
        playerPrefs.setAudioEnabled(enabled)
        audioEngine.setEnabled(enabled)
        transient.update { it.copy(audioEnabled = enabled) }
    }

    fun setAudioVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        playerPrefs.setAudioVolume(v)
        audioEngine.setVolume(v)
        transient.update { it.copy(audioVolume = v) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        playerPrefs.setHapticsEnabled(enabled)
        hapticsEngine.setEnabled(enabled)
        transient.update { it.copy(hapticsEnabled = enabled) }
    }

    fun setCameraShakeEnabled(enabled: Boolean) {
        playerPrefs.setCameraShakeEnabled(enabled)
        renderer.setCameraShakeEnabled(enabled)
        transient.update { it.copy(cameraShakeEnabled = enabled) }
    }

    fun setAiDifficultyOverride(tier: DifficultyTier?) {
        renderer.enqueue(EngineCommand.SetAiDifficultyOverride(tier))
        transient.update { it.copy(aiDifficultyOverride = tier) }
    }

    fun debugUnlockAll() {
        viewModelScope.launch { repository.debugUnlockAll() }
    }

    fun debugAddCredits() {
        viewModelScope.launch { repository.debugAddCredits(2000) }
    }

    fun debugResetSave() {
        viewModelScope.launch { repository.resetSaveData() }
    }
}
