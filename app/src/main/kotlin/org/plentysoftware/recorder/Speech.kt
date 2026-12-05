package org.plentysoftware.recorder

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Turns the recording's sound (any rate, mono or stereo, 16-bit) into what transcription reads: 16 kHz mono,
 * as numbers from -1 to 1. Higher rates are filtered first, so nothing above 8 kHz folds back in as noise.
 * It works on the sound as it comes in, a piece at a time.
 */
class Resampler(private val inRate: Int, private val channels: Int, private val outRate: Int = 16_000) {
    private val step = inRate.toDouble() / outRate
    private val taps: FloatArray? = if (inRate > outRate) lowPass(outRate * 0.47 / inRate, 63) else null
    private val half = (taps?.size ?: 1) / 2
    /** The filtered mono sound not yet used, and where the next output sample falls in it. */
    private var hist = FloatArray(0)
    private var raw = FloatArray(0)
    private var pos = 0.0
    private var started = false

    /** Adds [count] samples (channels interleaved) and returns the new 16 kHz samples. */
    fun push(pcm: ShortArray, count: Int): FloatArray {
        val frames = count / channels
        if (frames == 0) return FloatArray(0)
        // mono
        val mono = FloatArray(frames)
        for (i in 0 until frames) {
            var s = 0f
            for (c in 0 until channels) s += pcm[i * channels + c]
            mono[i] = s / (channels * 32768f)
        }
        val filtered = filter(mono)
        // the filtered sound so far, from the last sample still needed
        val all = FloatArray(hist.size + filtered.size)
        hist.copyInto(all)
        filtered.copyInto(all, hist.size)
        val out = ArrayList<Float>(((filtered.size / step) + 2).toInt())
        while (pos + 1 < all.size) {
            val i = floor(pos).toInt()
            val f = (pos - i).toFloat()
            out.add(all[i] * (1 - f) + all[i + 1] * f)
            pos += step
        }
        val keepFrom = floor(pos).toInt().coerceAtMost(all.size)
        hist = all.copyOfRange(keepFrom, all.size)
        pos -= keepFrom
        return out.toFloatArray()
    }

    /** Low-pass filtering as the sound streams through (it lags by half the filter, which doesn't matter here). */
    private fun filter(x: FloatArray): FloatArray {
        val t = taps ?: return x
        if (!started) {
            // the filter's first output lines up with the first input sample
            raw = FloatArray(half)
            started = true
        }
        val all = FloatArray(raw.size + x.size)
        raw.copyInto(all)
        x.copyInto(all, raw.size)
        val n = all.size - t.size + 1
        if (n <= 0) {
            raw = all
            return FloatArray(0)
        }
        val y = FloatArray(n)
        for (i in 0 until n) {
            var s = 0f
            for (k in t.indices) s += t[k] * all[i + k]
            y[i] = s
        }
        raw = all.copyOfRange(n, all.size)
        return y
    }

    companion object {
        /** A windowed-sinc low-pass filter, [cutoff] as a fraction of the sample rate. */
        fun lowPass(cutoff: Double, taps: Int): FloatArray {
            val m = taps - 1
            val h = FloatArray(taps) { i ->
                val x = i - m / 2.0
                val sinc = if (x == 0.0) 2 * cutoff else sin(2 * PI * cutoff * x) / (PI * x)
                val window = 0.42 - 0.5 * cos(2 * PI * i / m) + 0.08 * cos(4 * PI * i / m) // Blackman
                (sinc * window).toFloat()
            }
            val sum = h.sum()
            for (i in h.indices) h[i] /= sum
            return h
        }
    }
}

/**
 * Cuts the 16 kHz sound being transcribed into pieces at natural pauses: each piece is at least [minMs] long
 * (so a sentence isn't cut short) and at most [maxMs] (transcription reads up to 30 seconds at a time). A piece
 * that's only quiet is dropped: transcribing silence makes up words ("Thank you.").
 *
 * [at] counts the recording's time even while transcription is off, so each piece knows where it starts.
 */
class SpeechChunker(
    private val rate: Int = 16_000,
    private val minMs: Int = 8_000,
    private val maxMs: Int = 25_000,
) {
    class Piece(val startMs: Long, val samples: FloatArray)

    private var buf = FloatArray(rate * 30)
    private var len = 0
    private var startSample = 0L
    /** Samples since the recording started. */
    var at = 0L
        private set

    /** Time passing without being transcribed (transcription is off): what's waiting goes first. */
    fun skip(samples: Long): Piece? {
        val p = flush()
        at += samples
        startSample = at
        return p
    }

    /** Adds sound; returns a piece when one's ready. */
    fun push(x: FloatArray): List<Piece> {
        val out = ArrayList<Piece>()
        var i = 0
        while (i < x.size) {
            // a tenth of a second at a time, so a piece is never longer than the maximum
            val take = minOf(x.size - i, buf.size - len, rate / 10)
            x.copyInto(buf, len, i, i + take)
            len += take
            at += take
            i += take
            cut()?.let { out.add(it) }
        }
        return out
    }

    /** What's left, as the last piece (or null if it's too short or only quiet). */
    fun flush(): Piece? {
        val p = if (len >= rate / 2 && hasSpeech(buf, 0, len)) Piece(startSample * 1000 / rate, buf.copyOf(len)) else null
        startSample += len
        len = 0
        return p
    }

    private fun cut(): Piece? {
        val min = rate.toLong() * minMs / 1000
        val max = rate.toLong() * maxMs / 1000
        if (len < min) return null
        // the quietest tenth of a second after the minimum: cut there if it's a pause, or at the maximum
        val win = rate / 10
        var cutAt = -1
        if (len >= min + win) {
            var quietest = Double.MAX_VALUE
            var where = -1
            var w = min.toInt()
            while (w + win <= len) {
                val e = rms(buf, w, w + win)
                if (e < quietest) { quietest = e; where = w + win / 2 }
                w += win / 2
            }
            val level = rms(buf, 0, len)
            if (where > 0 && (quietest < level * 0.25 || quietest < 0.004)) cutAt = where
        }
        if (cutAt < 0 && len < max) return null
        if (cutAt < 0) cutAt = minOf(len, max.toInt())
        val piece = if (hasSpeech(buf, 0, cutAt)) Piece(startSample * 1000 / rate, buf.copyOf(cutAt)) else null
        buf.copyInto(buf, 0, cutAt, len)
        len -= cutAt
        startSample += cutAt
        return piece ?: if (len >= min) cut() else null
    }

    companion object {
        fun rms(x: FloatArray, from: Int, to: Int): Double {
            if (to <= from) return 0.0
            var s = 0.0
            for (i in from until to) s += x[i] * x[i]
            return sqrt(s / (to - from))
        }

        /** Whether there's anything louder than a quiet room in it (a tenth of a second at a time). */
        fun hasSpeech(x: FloatArray, from: Int, to: Int, rate: Int = 16_000): Boolean {
            val win = rate / 10
            var w = from
            var loud = 0
            while (w + win <= to) {
                if (rms(x, w, w + win) > 0.01) loud++
                if (loud >= 3) return true
                w += win
            }
            return false
        }

        /** The loudest point, for a waveform bar: 0 (silent) to 1. */
        fun level(pcm: ShortArray, from: Int, to: Int): Float {
            var m = 0
            for (i in from until to) m = maxOf(m, abs(pcm[i].toInt()))
            return (Math.log10(1.0 + m) / Math.log10(32768.0)).toFloat().coerceIn(0f, 1f)
        }
    }
}
