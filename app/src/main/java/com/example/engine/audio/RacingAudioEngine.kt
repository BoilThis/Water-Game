package com.example.engine.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.engine.model.ActiveDomain
import com.example.engine.racing.RaceFeedbackEvent
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Zero-asset procedural PCM audio synthesizer for TideForge Racing.
 * Streams 22,050 Hz mono 16-bit PCM on a single low-overhead daemon thread:
 *  - Continuous domain-adaptive soundbed: outboard/jet-ski engine harmonics + bow water rush,
 *    4x4 ATV rumble, seaplane radial prop drone + airflow hiss, or wind/footstep ambient bed.
 *  - Fixed-size lock-free one-shot SFX voice pool for countdown ticks, GO horn, gate-clear
 *    harmonic chimes (pitch climbs with streak), hot-swap swoosh, landing splashes, hull bumps,
 *    nitro boost ignition, capsize warning, upright recovery chime, lap chime, and finish fanfare.
 */
class RacingAudioEngine {

    private companion object {
        const val SAMPLE_RATE = 22050
        const val BUFFER_SAMPLES = 512 // ~23 ms latency per chunk
        const val MAX_VOICES = 10
        const val TWO_PI = (2.0 * PI).toFloat()
    }

    private class SfxVoice {
        var active = false
        var time = 0f
        var duration = 0.2f
        var startFreq = 440f
        var endFreq = 440f
        var secondFreq = 0f
        var gain = 0.25f
        var noiseMix = 0f
        var waveform = 0 // 0=sine, 1=triangle, 2=square-soft, 3=arpeggio-fanfare
        var phase1 = 0f
        var phase2 = 0f
    }

    @Volatile private var enabled = true
    @Volatile private var masterVolume = 0.80f
    @Volatile private var appPaused = false
    @Volatile private var released = false

    // Continuous telemetry inputs updated lock-free from ViewModel/telemetry
    @Volatile private var activeDomainOrdinal = ActiveDomain.BOAT.ordinal
    @Volatile private var targetSpeedNorm = 0f
    @Volatile private var targetThrottle = 0f
    @Volatile private var targetBoost = false
    @Volatile private var targetEngineActive = false
    @Volatile private var targetCapsized = false

    private val pendingEvents = ConcurrentLinkedQueue<RaceFeedbackEvent>()
    private var audioThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    // Synthesis state owned exclusively by the audio thread (zero allocations during streaming)
    private val voices = Array(MAX_VOICES) { SfxVoice() }
    private val pcmBuffer = ShortArray(BUFFER_SAMPLES)
    private var smoothedSpeed = 0f
    private var smoothedThrottle = 0f
    private var smoothedEngineGain = 0f
    private var smoothedBoostGain = 0f
    private var enginePhase = 0f
    private var subPhase = 0f
    private var propPhase = 0f
    private var lpNoiseWater = 0f
    private var lpNoiseWind = 0f
    private var rngState = 0x13579BDF

    fun start() {
        if (released || audioThread != null) return
        val thread = Thread({ runAudioLoop() }, "TideForge-AudioSynth").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY + 1
        }
        audioThread = thread
        thread.start()
    }

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
    }

    fun setVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
    }

    fun onAppPause() {
        appPaused = true
        runCatching { audioTrack?.pause() }
    }

    fun onAppResume() {
        appPaused = false
        if (!released && enabled) {
            runCatching { audioTrack?.play() }
        }
    }

    fun updateContinuous(
        domain: ActiveDomain,
        speedNorm: Float,
        throttleNorm: Float,
        boostActive: Boolean,
        engineAudible: Boolean,
        isCapsized: Boolean
    ) {
        activeDomainOrdinal = domain.ordinal
        targetSpeedNorm = speedNorm.coerceIn(0f, 1.5f)
        targetThrottle = throttleNorm.coerceIn(0f, 1f)
        targetBoost = boostActive
        targetEngineActive = engineAudible
        targetCapsized = isCapsized
    }

    fun onFeedbackEvent(event: RaceFeedbackEvent) {
        if (!enabled || appPaused || released) return
        if (pendingEvents.size < 16) {
            pendingEvents.add(event)
        }
    }

    fun release() {
        released = true
        val t = audioThread
        audioThread = null
        runCatching { t?.interrupt() }
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null
    }

    private fun createTrack(): AudioTrack? {
        return runCatching {
            val minBufBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(BUFFER_SAMPLES * 4)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()
    }

    private fun runAudioLoop() {
        val track = createTrack() ?: return
        audioTrack = track
        runCatching { track.play() }

        val dt = 1f / SAMPLE_RATE
        while (!released && !Thread.currentThread().isInterrupted) {
            if (appPaused || !enabled || masterVolume <= 0.005f) {
                pendingEvents.clear()
                try {
                    Thread.sleep(35)
                } catch (_: InterruptedException) {
                    break
                }
                continue
            }

            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                runCatching { track.play() }
            }

            // Drain incoming discrete SFX triggers
            while (true) {
                val ev = pendingEvents.poll() ?: break
                spawnVoicesFor(ev)
            }

            val vol = masterVolume
            val domain = ActiveDomain.entries.getOrElse(activeDomainOrdinal) { ActiveDomain.BOAT }
            val desiredGain = if (targetEngineActive) (if (targetCapsized) 0.25f else 1.0f) else 0.0f
            val desiredBoost = if (targetEngineActive && targetBoost && !targetCapsized) 1.0f else 0.0f

            for (i in 0 until BUFFER_SAMPLES) {
                // Smooth control envelopes per-sample to eliminate zipper clicks
                smoothedSpeed += (targetSpeedNorm - smoothedSpeed) * 0.0018f
                smoothedThrottle += (targetThrottle - smoothedThrottle) * 0.0025f
                smoothedEngineGain += (desiredGain - smoothedEngineGain) * 0.0014f
                smoothedBoostGain += (desiredBoost - smoothedBoostGain) * 0.0022f

                var mix = 0f
                if (smoothedEngineGain > 0.002f) {
                    mix += synthesizeContinuousBed(domain, dt) * smoothedEngineGain
                }

                // Mix active one-shot SFX voices
                for (vIdx in 0 until MAX_VOICES) {
                    val v = voices[vIdx]
                    if (v.active) {
                        mix += stepVoice(v, dt)
                    }
                }

                // Soft-clip limiter prevents harsh digital clipping during overlapping splashes/boost/chimes
                val limited = tanh((mix * vol * 1.15f).toDouble()).toFloat()
                pcmBuffer[i] = (limited * 32000f).toInt().coerceIn(-32767, 32767).toShort()
            }

            val written = runCatching { track.write(pcmBuffer, 0, BUFFER_SAMPLES) }.getOrDefault(-1)
            if (written < 0) {
                try {
                    Thread.sleep(25)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }

    private fun nextWhiteNoise(): Float {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = x
        return ((x and 0xFFFF) / 32768f) - 1f
    }

    private fun synthesizeContinuousBed(domain: ActiveDomain, dt: Float): Float {
        val sp = smoothedSpeed.coerceIn(0f, 1.4f)
        val th = smoothedThrottle.coerceIn(0f, 1f)
        val noise = nextWhiteNoise()

        // Smooth filtered noise beds for water rush & wind
        lpNoiseWater += (noise - lpNoiseWater) * (0.045f + sp * 0.14f).coerceIn(0.04f, 0.30f)
        lpNoiseWind += (noise - lpNoiseWind) * (0.025f + sp * 0.09f).coerceIn(0.02f, 0.20f)

        var sample = 0f
        when (domain) {
            ActiveDomain.BOAT, ActiveDomain.SEAPLANE_WATER -> {
                val baseHz = 56f + sp * 95f + th * 44f + smoothedBoostGain * 34f
                enginePhase = (enginePhase + TWO_PI * baseHz * dt) % TWO_PI
                subPhase = (subPhase + TWO_PI * (baseHz * 0.5f) * dt) % TWO_PI
                val harmonic = sin(enginePhase) * 0.55f + sin(enginePhase * 2f) * 0.28f + sin(subPhase) * 0.35f
                val engineLevel = 0.11f + th * 0.08f + sp * 0.05f
                val waterRush = lpNoiseWater * (0.04f + sp * 0.24f)
                sample = harmonic * engineLevel + waterRush
            }
            ActiveDomain.SEAPLANE_AIR -> {
                val propHz = 74f + sp * 52f + th * 38f + smoothedBoostGain * 26f
                propPhase = (propPhase + TWO_PI * propHz * dt) % TWO_PI
                subPhase = (subPhase + TWO_PI * (propHz * 1.5f) * dt) % TWO_PI
                val propBuzz = sin(propPhase) * 0.50f + sin(propPhase * 2f) * 0.30f + sin(subPhase) * 0.22f
                val airWhoosh = lpNoiseWind * (0.10f + sp * 0.26f)
                sample = propBuzz * (0.13f + th * 0.07f) + airWhoosh
            }
            ActiveDomain.ISLAND_ATV -> {
                val atvHz = 48f + sp * 105f + th * 52f + smoothedBoostGain * 30f
                enginePhase = (enginePhase + TWO_PI * atvHz * dt) % TWO_PI
                val sawApprox = sin(enginePhase) * 0.52f + sin(enginePhase * 2f) * 0.34f + sin(enginePhase * 3f) * 0.18f
                val tireDirt = lpNoiseWater * (sp * 0.16f)
                sample = sawApprox * (0.13f + th * 0.09f) + tireDirt
            }
            ActiveDomain.WING_CHUTE -> {
                sample = lpNoiseWind * (0.12f + sp * 0.30f)
            }
            ActiveDomain.ON_FOOT -> {
                sample = lpNoiseWind * (0.04f + sp * 0.10f)
            }
        }

        // Subtle high-energy turbine whine while nitro boost is active
        if (smoothedBoostGain > 0.01f) {
            val turbineHz = 340f + sp * 210f
            subPhase = (subPhase + TWO_PI * turbineHz * dt) % TWO_PI
            sample += (sin(subPhase) * 0.07f + lpNoiseWind * 0.18f) * smoothedBoostGain
        }
        return sample
    }

    private fun acquireVoice(): SfxVoice {
        for (v in voices) {
            if (!v.active) return v
        }
        // Steal oldest voice
        var oldest = voices[0]
        for (i in 1 until MAX_VOICES) {
            if (voices[i].time > oldest.time) oldest = voices[i]
        }
        return oldest
    }

    private fun triggerVoice(
        duration: Float,
        startFreq: Float,
        endFreq: Float = startFreq,
        secondFreq: Float = 0f,
        gain: Float = 0.28f,
        noiseMix: Float = 0f,
        waveform: Int = 0
    ) {
        val v = acquireVoice()
        v.active = true
        v.time = 0f
        v.duration = duration.coerceAtLeast(0.03f)
        v.startFreq = startFreq
        v.endFreq = endFreq
        v.secondFreq = secondFreq
        v.gain = gain
        v.noiseMix = noiseMix
        v.waveform = waveform
        v.phase1 = 0f
        v.phase2 = 0f
    }

    private fun spawnVoicesFor(event: RaceFeedbackEvent) {
        when (event) {
            is RaceFeedbackEvent.CountdownTick -> {
                val freq = when (event.number) {
                    3 -> 440f
                    2 -> 523.25f
                    else -> 659.25f
                }
                triggerVoice(duration = 0.16f, startFreq = freq, endFreq = freq, gain = 0.30f, waveform = 1)
            }
            is RaceFeedbackEvent.RaceGo -> {
                triggerVoice(duration = 0.42f, startFreq = 587.33f, endFreq = 587.33f, secondFreq = 880f, gain = 0.36f, waveform = 2)
            }
            is RaceFeedbackEvent.GateCleared -> {
                val step = (event.streak.coerceIn(1, 10) - 1)
                val baseHz = 523.25f * (1f + step * 0.065f)
                triggerVoice(duration = 0.22f, startFreq = baseHz, endFreq = baseHz * 1.25f, secondFreq = baseHz * 1.5f, gain = 0.28f, waveform = 0)
            }
            is RaceFeedbackEvent.HotSwapBlast -> {
                triggerVoice(duration = 0.36f, startFreq = 220f, endFreq = 920f, secondFreq = 440f, gain = 0.32f, noiseMix = 0.35f, waveform = 1)
            }
            is RaceFeedbackEvent.LandingImpact -> {
                val k = event.intensity.coerceIn(0.2f, 1f)
                val startHz = if (event.isWater) 130f else 105f
                triggerVoice(
                    duration = 0.18f + k * 0.16f,
                    startFreq = startHz,
                    endFreq = 42f,
                    gain = 0.22f + k * 0.22f,
                    noiseMix = if (event.isWater) 0.72f else 0.42f,
                    waveform = 0
                )
            }
            is RaceFeedbackEvent.CollisionBump -> {
                val k = event.intensity.coerceIn(0.2f, 1f)
                triggerVoice(
                    duration = 0.14f + k * 0.10f,
                    startFreq = 160f,
                    endFreq = 58f,
                    gain = 0.20f + k * 0.20f,
                    noiseMix = 0.48f,
                    waveform = 2
                )
            }
            is RaceFeedbackEvent.BoostIgnite -> {
                triggerVoice(duration = 0.28f, startFreq = 180f, endFreq = 640f, gain = 0.26f, noiseMix = 0.55f, waveform = 1)
            }
            is RaceFeedbackEvent.CapsizeTriggered -> {
                triggerVoice(duration = 0.38f, startFreq = 360f, endFreq = 145f, secondFreq = 240f, gain = 0.32f, noiseMix = 0.45f, waveform = 2)
            }
            is RaceFeedbackEvent.UprightRecovered -> {
                triggerVoice(duration = 0.28f, startFreq = 392f, endFreq = 784f, secondFreq = 587.33f, gain = 0.28f, waveform = 0)
            }
            is RaceFeedbackEvent.LapCompleted -> {
                triggerVoice(duration = 0.42f, startFreq = 523.25f, endFreq = 783.99f, secondFreq = 659.25f, gain = 0.32f, waveform = 3)
            }
            is RaceFeedbackEvent.RaceFinished -> {
                val winBoost = if (event.medal.rank >= 1) 1.0f else 0.78f
                triggerVoice(duration = 0.72f, startFreq = 523.25f * winBoost, endFreq = 1046.5f * winBoost, secondFreq = 659.25f * winBoost, gain = 0.36f, waveform = 3)
            }
        }
    }

    private fun stepVoice(v: SfxVoice, dt: Float): Float {
        val t = v.time / v.duration
        if (t >= 1f) {
            v.active = false
            return 0f
        }
        v.time += dt

        // Crisp attack + exponential-like smooth release
        val attack = (t / 0.06f).coerceIn(0f, 1f)
        val release = (1f - t) * (1f - t)
        val env = attack * release

        val freq = if (v.waveform == 3) {
            // 4-step ascending major arpeggio fanfare
            when {
                t < 0.22f -> v.startFreq
                t < 0.44f -> v.startFreq * 1.25f
                t < 0.66f -> v.startFreq * 1.50f
                else -> v.startFreq * 2.00f
            }
        } else {
            v.startFreq + (v.endFreq - v.startFreq) * t
        }

        v.phase1 = (v.phase1 + TWO_PI * freq * dt) % TWO_PI
        var tone = when (v.waveform) {
            1 -> (2f / PI.toFloat()) * kotlin.math.asin(sin(v.phase1).toDouble()).toFloat() // triangle
            2 -> tanh((sin(v.phase1) * 2.4f).toDouble()).toFloat() // warm overdrive
            else -> sin(v.phase1)
        }
        if (v.secondFreq > 1f) {
            v.phase2 = (v.phase2 + TWO_PI * v.secondFreq * dt) % TWO_PI
            tone = tone * 0.65f + sin(v.phase2) * 0.35f
        }
        val noise = if (v.noiseMix > 0.001f) nextWhiteNoise() else 0f
        val blended = tone * (1f - v.noiseMix) + noise * v.noiseMix
        return blended * env * v.gain
    }
}
