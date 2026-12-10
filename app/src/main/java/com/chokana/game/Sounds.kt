package com.chokana.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Small synthesised sound effects, so the app needs no audio files. */
object Sounds {
    private const val SR = 22050

    /** Sine tone gliding from [f0] to [f1] Hz with a quick attack and exponential decay. */
    private fun tone(f0: Double, f1: Double, ms: Int, vol: Double = .6, harmonic: Double = 0.0): ShortArray {
        val n = SR * ms / 1000
        var phase = 0.0
        return ShortArray(n) { i ->
            val t = i.toDouble() / n
            phase += 2 * PI * (f0 + (f1 - f0) * t) / SR
            val env = minOf(1.0, i / 120.0) * exp(-3.5 * t)
            val v = sin(phase) + harmonic * sin(2 * phase)
            (v * env * vol * Short.MAX_VALUE / (1 + harmonic)).toInt().toShort()
        }
    }

    /** Short noise burst: one "tick" of a rolling die. */
    private fun click(ms: Int, vol: Double): ShortArray {
        val n = SR * ms / 1000
        var lp = 0.0
        return ShortArray(n) { i ->
            lp += (Random.nextDouble(-1.0, 1.0) - lp) * .55
            (lp * exp(-6.0 * i / n) * vol * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun silence(ms: Int) = ShortArray(SR * ms / 1000)
    private fun join(vararg parts: ShortArray): ShortArray {
        val out = ShortArray(parts.sumOf { it.size }); var p = 0
        for (a in parts) { a.copyInto(out, p); p += a.size }
        return out
    }

    private val hopBuf by lazy { tone(760.0, 430.0, 70, .5) }
    private val captureBuf by lazy { tone(720.0, 120.0, 320, .7, harmonic = .5) }
    private val centreBuf by lazy {
        join(tone(523.0, 523.0, 120), tone(659.0, 659.0, 120), tone(784.0, 784.0, 120), tone(1047.0, 1047.0, 320, .6))
    }
    private val rollBuf by lazy {
        val parts = mutableListOf<ShortArray>()
        repeat(8) { parts += click(28, .55 + Random.nextDouble(.0, .3)); parts += silence(35 + it * 8) }
        join(*parts.toTypedArray())
    }

    /** "Ready, ready, GO!" - two short beeps and a long, bright one. */
    private val startBuf by lazy {
        join(
            tone(440.0, 440.0, 150, .6), silence(90),
            tone(440.0, 440.0, 150, .6), silence(90),
            tone(660.0, 1320.0, 520, .7, harmonic = .35)
        )
    }

    private fun play(data: ShortArray) {
        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                .setAudioFormat(
                    AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SR).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                )
                .setBufferSizeInBytes(data.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(data, 0, data.size)
            track.setNotificationMarkerPosition(data.size - 1)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack) { t.release() }
                override fun onPeriodicNotification(t: AudioTrack) {}
            })
            track.play()
        } catch (_: Exception) { /* sound is optional */ }
    }

    /** Builds every sound up front (called while the splash screen is showing). */
    fun preload() { hopBuf; captureBuf; centreBuf; rollBuf; startBuf }

    fun hop() = play(hopBuf)
    fun capture() = play(captureBuf)
    fun centre() = play(centreBuf)
    fun roll() = play(rollBuf)
    fun start() = play(startBuf)
}
