package com.example.engine.physics

import com.example.engine.model.QualityTier

/**
 * Balanced 60 FPS Adaptive Frame Governor with hysteresis.
 * Tracks a rolling frame-time window and smoothly scales GPU workload
 * (offscreen FBO resolution, volumetric cloud steps, bilateral blur radius, and water LOD)
 * without oscillating or interrupting user interaction.
 */
class AdaptiveFrameGovernor(
    initialTier: QualityTier = QualityTier.MEDIUM
) {
    var effectiveTier: QualityTier = initialTier
        private set

    private var windowFrames = 0
    private var windowSeconds = 0f
    private var cooldownSeconds = 1.2f
    private var lastAutoEnabled = true

    val fboScale: Float get() = effectiveTier.fboScale
    val cloudSteps: Int get() = effectiveTier.cloudSteps

    /**
     * Records a frame delta and returns true if the effective quality tier changed.
     * Actively protects 60 FPS: drops a tier below 53 FPS and promotes only above 58.5 FPS.
     */
    fun recordFrame(rawDtSeconds: Float, autoEnabled: Boolean, manualTier: QualityTier): Boolean {
        val dt = rawDtSeconds.coerceIn(0.002f, 0.25f)

        if (!autoEnabled) {
            lastAutoEnabled = false
            windowFrames = 0
            windowSeconds = 0f
            if (effectiveTier != manualTier) {
                effectiveTier = manualTier
                return true
            }
            return false
        }

        if (!lastAutoEnabled) {
            lastAutoEnabled = true
            windowFrames = 0
            windowSeconds = 0f
            cooldownSeconds = 1.2f
        }

        if (cooldownSeconds > 0f) {
            cooldownSeconds -= dt
            return false
        }

        windowFrames++
        windowSeconds += dt
        if (windowSeconds < 1.2f) return false

        val avgFps = windowFrames / windowSeconds
        windowFrames = 0
        windowSeconds = 0f

        val nextTier = when {
            avgFps < 53f && effectiveTier == QualityTier.HIGH -> QualityTier.MEDIUM
            avgFps < 53f && effectiveTier == QualityTier.MEDIUM -> QualityTier.LOW
            avgFps > 58.5f && effectiveTier == QualityTier.LOW -> QualityTier.MEDIUM
            avgFps > 58.5f && effectiveTier == QualityTier.MEDIUM -> QualityTier.HIGH
            else -> effectiveTier
        }

        return if (nextTier != effectiveTier) {
            val upgraded = nextTier.ordinal > effectiveTier.ordinal
            effectiveTier = nextTier
            // Longer cooldown after upgrading to avoid ping-pong oscillation
            cooldownSeconds = if (upgraded) 2.5f else 1.5f
            true
        } else {
            false
        }
    }

    fun reset(tier: QualityTier) {
        effectiveTier = tier
        windowFrames = 0
        windowSeconds = 0f
        cooldownSeconds = 1.2f
    }
}
