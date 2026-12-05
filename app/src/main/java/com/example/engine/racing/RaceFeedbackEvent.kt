package com.example.engine.racing

import com.example.engine.model.ActiveDomain
import com.example.engine.model.MedalTier

/**
 * Discrete one-shot gameplay events emitted by [RaceDirector] and consumed by
 * procedural audio, tactile haptics, and dynamic camera FX without coupling physics to Android APIs.
 */
sealed interface RaceFeedbackEvent {
    data class CountdownTick(val number: Int) : RaceFeedbackEvent
    data object RaceGo : RaceFeedbackEvent
    data class GateCleared(val streak: Int, val centerBonus: Boolean) : RaceFeedbackEvent
    data class HotSwapBlast(val targetDomain: ActiveDomain) : RaceFeedbackEvent
    data class LandingImpact(val intensity: Float, val isWater: Boolean) : RaceFeedbackEvent
    data class CollisionBump(val intensity: Float) : RaceFeedbackEvent
    data object BoostIgnite : RaceFeedbackEvent
    data object CapsizeTriggered : RaceFeedbackEvent
    data object UprightRecovered : RaceFeedbackEvent
    data object LapCompleted : RaceFeedbackEvent
    data class RaceFinished(val medal: MedalTier, val position: Int) : RaceFeedbackEvent
}
