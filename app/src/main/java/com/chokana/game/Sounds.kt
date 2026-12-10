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

    /** Soft bell-like note: fundamental plus gentle overtones, smooth attack, long natural decay. */
    private fun bell(f: Double, ms: Int, vol: Double = .5): ShortArray {
        val n = SR * ms / 1000
        return ShortArray(n) { i ->
            val t = i.toDouble() / n
            val x = 2 * PI * f * i / SR
            val env = minOf(1.0, i / 330.0) * exp(-4.2 * t)
            val v = sin(x) + .28 * sin(2 * x) * exp(-6.0 * t) + .10 * sin(3 * x) * exp(-9.0 * t)
            (v * env * vol * Short.MAX_VALUE / 1.4).toInt().toShort()
        }
    }

    /** Mixes notes, each starting at its own offset in ms. */
    private fun mix(vararg notes: Pair<Int, ShortArray>): ShortArray {
        val len = notes.maxOf { SR * it.first / 1000 + it.second.size }
        val acc = IntArray(len)
        for ((at, a) in notes) { val o = SR * at / 1000; for (i in a.indices) acc[o + i] += a[i].toInt() }
        return ShortArray(len) { acc[it].coerceIn(-32767, 32767).toShort() }
    }

    /** Pleasant start jingle: a rising C major arpeggio of soft bells ending on a bright, ringing high C. */
    private val startBuf by lazy {
        mix(
            0 to bell(523.25, 700, .45),      // C5
            130 to bell(659.25, 700, .45),    // E5
            260 to bell(783.99, 800, .45),    // G5
            390 to bell(1046.5, 1300, .55),   // C6
            390 to bell(523.25, 1300, .30)    // C5 underneath for warmth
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
