package com.example.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight procedural AudioTrack synthesizer for offline motorsport SFX + engine audio.
 * Zero bundled audio files required.
 */
class SoundEngine(context: Context) {
    private val sampleRate = 22050
    private val running = AtomicBoolean(false)
    private val enabled = AtomicBoolean(true)
    private val engineActive = AtomicBoolean(false)

    @Volatile private var targetSpeedRatio = 0f
    @Volatile private var boosting = false
    @Volatile private var braking = false

    private val pendingSfx = AtomicReference<SfxRequest?>(null)
    private var audioThread: Thread? = null

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    private enum class SfxKind {
        COIN, NEAR_MISS, CHECKPOINT, HIT, BOOST_START, COUNTDOWN, GO
    }

    private data class SfxRequest(val kind: SfxKind, val combo: Int = 1)

    fun setEnabled(value: Boolean) {
        enabled.set(value)
    }

    fun setEngineState(active: Boolean, speedRatio: Float, isBoosting: Boolean, isBraking: Boolean) {
        engineActive.set(active)
        targetSpeedRatio = speedRatio.coerceIn(0f, 1.4f)
        boosting = isBoosting
        braking = isBraking
    }

    fun playCoin() {
        if (enabled.get()) pendingSfx.set(SfxRequest(SfxKind.COIN))
        vibrate(14L, 90)
    }

    fun playNearMiss(combo: Int) {
        if (enabled.get()) pendingSfx.set(SfxRequest(SfxKind.NEAR_MISS, combo))
        vibrate(24L, 140)
    }

    fun playCheckpoint() {
        if (enabled.get()) pendingSfx.set(SfxRequest(SfxKind.CHECKPOINT))
        vibrate(38L, 180)
    }

    fun playHit() {
        if (enabled.get()) pendingSfx.set(SfxRequest(SfxKind.HIT))
        vibrate(95L, 255)
    }

    fun playBoostStart() {
        if (enabled.get()) pendingSfx.set(SfxRequest(SfxKind.BOOST_START))
        vibrate(32L, 160)
    }

    fun playCountdown(isGo: Boolean) {
        if (enabled.get()) {
            pendingSfx.set(SfxRequest(if (isGo) SfxKind.GO else SfxKind.COUNTDOWN))
        }
    }

    private fun vibrate(ms: Long, amplitude: Int) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(ms, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(ms)
            }
        }
    }

    fun start() {
        if (running.getAndSet(true)) return
        audioThread = Thread({ runAudioLoop() }, "ApexAudioThread").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY
            start()
        }
    }

    fun stop() {
        running.set(false)
        audioThread?.join(180)
        audioThread = null
    }

    private fun runAudioLoop() {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(1024)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(minBuf * 2)
                .build()
        }.getOrNull() ?: return

        val chunk = ShortArray(512)
        var phase1 = 0.0
        var phase2 = 0.0
        var smoothSpeed = 0f

        var activeSfx: SfxKind? = null
        var sfxTime = 0f
        var sfxCombo = 1
        var sfxPhase = 0.0

        runCatching {
            track.play()
            while (running.get()) {
                val req = pendingSfx.getAndSet(null)
                if (req != null) {
                    activeSfx = req.kind
                    sfxCombo = req.combo
                    sfxTime = 0f
                    sfxPhase = 0.0
                }

                val isEnabled = enabled.get()
                val isEng = engineActive.get()

                for (i in chunk.indices) {
                    var sample = 0.0
                    if (isEnabled) {
                        if (isEng) {
                            smoothSpeed += (targetSpeedRatio - smoothSpeed) * 0.002f
                            // Dual-harmonic sporty engine saw-ish wave
                            val gear = (smoothSpeed * 4.5f) % 1.0f
                            val baseFreq = 58.0 + smoothSpeed * 78.0 + gear * 48.0 + if (boosting) 52.0 else 0.0
                            phase1 += (2.0 * PI * baseFreq) / sampleRate
                            phase2 += (2.0 * PI * baseFreq * 2.02) / sampleRate
                            val eng = (sin(phase1) * 0.55 + sin(phase2) * 0.30 + sin(phase1 * 0.5) * 0.25)
                            val gain = if (braking) 0.055 else if (boosting) 0.14 else 0.095
                            sample += eng * gain

                            if (boosting) {
                                // Filtered-feel jet roar
                                sample += (Random.nextDouble() * 2.0 - 1.0) * 0.085
                            }
                        }

                        val sfx = activeSfx
                        if (sfx != null) {
                            val dt = 1f / sampleRate
                            sfxTime += dt
                            when (sfx) {
                                SfxKind.COIN -> {
                                    val freq = if (sfxTime < 0.06f) 987.0 else 1318.0
                                    sfxPhase += (2.0 * PI * freq) / sampleRate
                                    val env = (1f - sfxTime / 0.18f).coerceIn(0f, 1f)
                                    sample += sin(sfxPhase) * 0.26 * env
                                    if (sfxTime >= 0.18f) activeSfx = null
                                }
                                SfxKind.NEAR_MISS -> {
                                    val pitchBoost = (sfxCombo.coerceAtMost(8) * 55.0)
                                    val freq = 340.0 + pitchBoost + (sfxTime * 1100.0)
                                    sfxPhase += (2.0 * PI * freq) / sampleRate
                                    val env = (1f - sfxTime / 0.24f).coerceIn(0f, 1f)
                                    sample += (sin(sfxPhase) * 0.18 + (Random.nextDouble() * 2.0 - 1.0) * 0.12) * env
                                    if (sfxTime >= 0.24f) activeSfx = null
                                }
                                SfxKind.CHECKPOINT -> {
                                    val freq = when {
                                        sfxTime < 0.10f -> 523.25
                                        sfxTime < 0.20f -> 659.25
                                        else -> 783.99
                                    }
                                    sfxPhase += (2.0 * PI * freq) / sampleRate
                                    val env = (1f - sfxTime / 0.42f).coerceIn(0f, 1f)
                                    sample += sin(sfxPhase) * 0.26 * env
                                    if (sfxTime >= 0.42f) activeSfx = null
                                }
                                SfxKind.HIT -> {
                                    val freq = (130.0 - sfxTime * 220.0).coerceAtLeast(38.0)
                                    sfxPhase += (2.0 * PI * freq) / sampleRate
                                    val env = (1f - sfxTime / 0.32f).coerceIn(0f, 1f)
                                    sample += (sin(sfxPhase) * 0.36 + (Random.nextDouble() * 2.0 - 1.0) * 0.30) * env
                                    if (sfxTime >= 0.32f) activeSfx = null
                                }
                                SfxKind.BOOST_START -> {
                                    val freq = 220.0 + sfxTime * 1400.0
                                    sfxPhase += (2.0 * PI * freq) / sampleRate
                                    val env = (1f - sfxTime / 0.22f).coerceIn(0f, 1f)
                                    sample += (sin(sfxPhase) * 0.18 + (Random.nextDouble() * 2.0 - 1.0) * 0.14) * env
                                    if (sfxTime >= 0.22f) activeSfx = null
                                }
                                SfxKind.COUNTDOWN -> {
                                    sfxPhase += (2.0 * PI * 440.0) / sampleRate
                                    val env = (1f - sfxTime / 0.14f).coerceIn(0f, 1f)
                                    sample += sin(sfxPhase) * 0.22 * env
                                    if (sfxTime >= 0.14f) activeSfx = null
                                }
                                SfxKind.GO -> {
                                    sfxPhase += (2.0 * PI * 880.0) / sampleRate
                                    val env = (1f - sfxTime / 0.30f).coerceIn(0f, 1f)
                                    sample += sin(sfxPhase) * 0.26 * env
                                    if (sfxTime >= 0.30f) activeSfx = null
                                }
                            }
                        }
                    }

                    val clamped = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    chunk[i] = clamped.toShort()
                }
                track.write(chunk, 0, chunk.size)
            }
        }

        runCatching {
            track.stop()
            track.release()
        }
    }
}
