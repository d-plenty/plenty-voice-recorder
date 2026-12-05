package org.plentysoftware.recorder

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/** The sound files the app writes itself (FLAC and WAV), and turning sound into what transcription reads. */
class AudioTest {
    private fun speech(frames: Int, ch: Int, rate: Int, seed: Long = 7): ShortArray {
        val r = java.util.Random(seed)
        return ShortArray(frames * ch) { i ->
            val t = (i / ch).toDouble() / rate
            ((sin(2 * PI * 220 * t + i % ch) * 8000 + sin(2 * PI * 1330 * t) * 3000) * (0.5 + 0.5 * sin(2 * PI * 2 * t)) + r.nextGaussian() * 200)
                .toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun flacRoundTrip(src: ShortArray, ch: Int, rate: Int) {
        val f = File.createTempFile("rec-test", ".flac")
        try {
            val w = FlacWriter(f, rate, ch)
            var i = 0
            while (i < src.size) {
                val n = minOf(src.size - i, 1000 * ch)
                w.write(src.copyOfRange(i, i + n), n)
                i += n
            }
            w.finish()
            val d = FlacReader(f.readBytes())
            assertEquals(rate, d.rate)
            assertEquals(ch, d.channels)
            assertEquals((src.size / ch).toLong(), d.total)
            assertArrayEquals(src, d.samples)
            // the MD5 in the header is of the sound
            val bytes = ByteArray(src.size * 2) { if (it % 2 == 0) src[it / 2].toByte() else (src[it / 2].toInt() shr 8).toByte() }
            assertArrayEquals(MessageDigest.getInstance("MD5").digest(bytes), d.md5)
        } finally {
            f.delete()
        }
    }

    @Test fun flacKeepsEverySampleMono() = flacRoundTrip(speech(30_000, 1, 44_100), 1, 44_100)
    @Test fun flacKeepsEverySampleStereo() = flacRoundTrip(speech(20_011, 2, 48_000), 2, 48_000)
    @Test fun flacKeepsNoise() = flacRoundTrip(ShortArray(9000) { (java.util.Random(it.toLong()).nextInt(65536) - 32768).toShort() }, 2, 22_050)
    @Test fun flacKeepsSilenceAndOddRates() = flacRoundTrip(ShortArray(5000), 1, 11_025)
    @Test fun flacKeepsLoudSquareWaves() = flacRoundTrip(ShortArray(40_000) { if ((it / 40) % 2 == 0) 32767 else -32768 }, 2, 16_000)
    @Test fun flacKeepsAFewSamples() = flacRoundTrip(shortArrayOf(1, -2, 3), 1, 8_000)

    @Test fun flacIsSmallerThanWavForSpeech() {
        val f = File.createTempFile("rec-test", ".flac")
        val src = speech(44_100 * 2, 1, 44_100)
        FlacWriter(f, 44_100, 1).apply { write(src, src.size); finish() }
        assertTrue("${f.length()}", f.length() < src.size * 2 * 0.8)
        f.delete()
    }

    @Test fun crcsMatchFlacs() {
        // the check values of FLAC's CRC-8 (poly 0x07) and CRC-16 (poly 0x8005) for "123456789"
        val b = "123456789".toByteArray()
        assertEquals(0xF4, FlacWriter.crc8(b, b.size))
        assertEquals(0xFEE8, FlacWriter.crc16(b, b.size))
    }

    @Test fun wavHeaderSaysWhatsInIt() {
        val f = File.createTempFile("rec-test", ".wav")
        val src = speech(1000, 2, 48_000)
        WavWriter(f, 48_000, 2).apply { write(src, src.size); finish() }
        val b = java.nio.ByteBuffer.wrap(f.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertEquals(44 + src.size * 2L, f.length())
        assertEquals(36 + src.size * 2, b.getInt(4))
        assertEquals(2, b.getShort(22).toInt())
        assertEquals(48_000, b.getInt(24))
        assertEquals(src.size * 2, b.getInt(40))
        assertEquals(src[5], b.getShort(44 + 10))
        f.delete()
    }

    private fun resampled(freq: Int, rate: Int, ch: Int): FloatArray {
        val n = rate * 2
        val s = ShortArray(n * ch) { i -> (sin(2 * PI * freq * (i / ch).toDouble() / rate) * 16000).toInt().toShort() }
        val rs = Resampler(rate, ch)
        val out = ArrayList<Float>()
        var k = 0
        while (k < s.size) {
            val m = minOf(960 * ch, s.size - k)
            out.addAll(rs.push(s.copyOfRange(k, k + m), m).toList())
            k += m
        }
        return out.toFloatArray()
    }

    @Test fun resamplingKeepsSpeechAndDropsWhatsTooHigh() {
        val full = 16000 / 32768.0 / sqrt(2.0)
        for ((rate, ch) in listOf(48_000 to 1, 44_100 to 2, 22_050 to 1, 16_000 to 1, 8_000 to 1)) {
            val out = resampled(1000, rate, ch)
            assertEquals("length at $rate", 32_000.0, out.size.toDouble(), 100.0)
            val tail = out.copyOfRange(4000, out.size)
            assertEquals("level at $rate", full, SpeechChunker.rms(tail, 0, tail.size), full * 0.06)
        }
        val high = resampled(10_000, 48_000, 1)
        assertTrue(SpeechChunker.rms(high, 4000, high.size) < 0.01)
    }

    @Test fun speechIsCutAtPauses() {
        val ck = SpeechChunker()
        val total = 16000 * 45
        // talking 0-12 s, a pause 12-13 s, talking 13-40 s without a pause, then quiet
        val sig = FloatArray(total) { i -> val t = i / 16000.0; if (t in 12.0..13.0 || t > 40) 0.0005f * sin(i.toFloat()) else (0.3 * sin(2 * PI * 200 * t)).toFloat() }
        val pieces = ArrayList<SpeechChunker.Piece>()
        var q = 0
        while (q < total) {
            val m = minOf(1600, total - q)
            pieces.addAll(ck.push(sig.copyOfRange(q, q + m)))
            q += m
        }
        ck.flush()?.let { pieces.add(it) }
        assertEquals(3, pieces.size)
        assertEquals(0L, pieces[0].startMs)
        assertEquals(12_050.0, pieces[0].samples.size / 16.0, 200.0) // at the pause
        assertEquals(25_000, pieces[1].samples.size / 16) // the longest a piece can be
        assertEquals(pieces[0].samples.size / 16L, pieces[1].startMs)
        pieces.forEach { assertTrue(it.samples.size <= 16000 * 25) }
    }

    @Test fun quietIsntTranscribed() {
        val ck = SpeechChunker()
        ck.push(FloatArray(16000 * 30) { 0.001f * sin(it.toFloat()) })
        assertEquals(null, ck.flush())
    }

    @Test fun timeOffIsCountedButNotTranscribed() {
        val ck = SpeechChunker()
        ck.push(FloatArray(16000 * 3) { 0.3f * sin(it / 5f) })
        val first = ck.skip(16000L * 10)
        assertEquals(0L, first?.startMs)
        assertEquals(3000, first!!.samples.size / 16)
        ck.push(FloatArray(16000 * 4) { 0.3f * sin(it / 5f) })
        assertEquals(13_000L, ck.flush()?.startMs)
    }

    @Test fun formatsAndRates() {
        assertEquals(RecSpec(RecFormat.THREE_GP, 16_000, 1), RecSpec(RecFormat.THREE_GP, 48_000, 2).effective())
        assertEquals(RecSpec(RecFormat.M4A, 16_000, 1), RecSpec(RecFormat.M4A, 48_000, 2).effective(maxRate = 16_000, maxChannels = 1))
        assertEquals(64_000, RecSpec(RecFormat.MP3, 8_000, 2).bitrate())
        assertEquals(48_000, RecSpec(RecFormat.M4A, 8_000, 1).bitrate())
        assertEquals(192_000, RecSpec(RecFormat.M4A, 44_100, 2).bitrate())
        assertEquals("44.1 kHz", RecSpec.khz(44_100))
        assertEquals("22.05 kHz", RecSpec.khz(22_050))
        assertEquals("8 kHz", RecSpec.khz(8_000))
        assertEquals(RecFormat.M4A, RecFormat.of("nope"))
        assertEquals(RecFormat.FLAC, RecFormat.ofExt("FLAC"))
        assertEquals("M4A · 44.1 kHz · Mono", RecSpec().describe("Mono", "Stereo"))
    }
}

/** Just enough of a FLAC decoder to check the app's own files: fixed predictors, Rice codes, mid and side. */
class FlacReader(private val b: ByteArray) {
    var rate = 0
    var channels = 0
    var total = 0L
    var md5 = ByteArray(16)
    var samples = ShortArray(0)
    private var pos = 0L // in bits

    private fun bits(n: Int): Long {
        var v = 0L
        repeat(n) {
            val byte = b[(pos ushr 3).toInt()].toInt() and 0xFF
            v = (v shl 1) or ((byte ushr (7 - (pos and 7).toInt())) and 1).toLong()
            pos++
        }
        return v
    }

    private fun signed(n: Int): Long {
        val v = bits(n)
        return if (v and (1L shl (n - 1)) != 0L) v - (1L shl n) else v
    }

    private fun unary(): Long {
        var q = 0L
        while (bits(1) == 0L) q++
        return q
    }

    init {
        require(String(b, 0, 4) == "fLaC")
        pos = 32
        var last = false
        while (!last) {
            last = bits(1) == 1L
            val type = bits(7).toInt()
            val len = bits(24).toInt()
            val start = pos
            if (type == 0) {
                bits(16); bits(16); bits(24); bits(24)
                rate = bits(20).toInt()
                channels = bits(3).toInt() + 1
                require(bits(5) == 15L)
                total = bits(36)
                for (i in 0 until 16) md5[i] = bits(8).toByte()
            }
            pos = start + len * 8L
        }
        val out = ArrayList<Short>()
        while (pos / 8 < b.size) {
            val frameStart = (pos / 8).toInt()
            require(bits(14) == 0x3FFEL) { "sync at $frameStart" }
            bits(1); bits(1)
            val sizeCode = bits(4).toInt()
            val rateCode = bits(4).toInt()
            val assign = bits(4).toInt()
            require(bits(3) == 4L)
            bits(1)
            // frame number (UTF-8 coded)
            val first = bits(8).toInt()
            var extra = 0
            var m = 0x80
            while (first and m != 0) { extra++; m = m shr 1 }
            repeat(maxOf(0, extra - 1)) { bits(8) }
            val n = when (sizeCode) {
                6 -> bits(8).toInt() + 1
                7 -> bits(16).toInt() + 1
                1 -> 192
                in 2..5 -> 576 shl (sizeCode - 2)
                else -> 256 shl (sizeCode - 8)
            }
            require(rateCode in 0..11)
            val headerEnd = (pos / 8).toInt()
            require(bits(8).toInt() == FlacWriter.crc8(b.copyOfRange(frameStart, headerEnd), headerEnd - frameStart)) { "header CRC" }
            val chs = if (assign <= 7) assign + 1 else 2
            val data = Array(chs) { c -> sub(n, 16 + if ((assign == 8 && c == 1) || (assign == 9 && c == 0) || (assign == 10 && c == 1)) 1 else 0) }
            if (pos % 8 != 0L) pos += 8 - pos % 8
            val end = (pos / 8).toInt()
            require(bits(16).toInt() == FlacWriter.crc16(b.copyOfRange(frameStart, end), end - frameStart)) { "frame CRC" }
            for (i in 0 until n) {
                val (l, r) = when (assign) {
                    8 -> data[0][i] to data[0][i] - data[1][i]
                    9 -> data[0][i] + data[1][i] to data[1][i]
                    10 -> {
                        val side = data[1][i]
                        val mid = (data[0][i] shl 1) or (side and 1)
                        ((mid + side) shr 1) to ((mid - side) shr 1)
                    }
                    else -> data[0][i] to (if (chs > 1) data[1][i] else 0)
                }
                out.add(l.toShort())
                if (chs > 1) out.add(r.toShort())
            }
        }
        samples = out.toShortArray()
    }

    private fun sub(n: Int, bps: Int): IntArray {
        require(bits(1) == 0L)
        val type = bits(6).toInt()
        require(bits(1) == 0L)
        val x = IntArray(n)
        when {
            type == 0 -> { val v = signed(bps).toInt(); x.fill(v) }
            type == 1 -> for (i in 0 until n) x[i] = signed(bps).toInt()
            type in 8..12 -> {
                val order = type - 8
                for (i in 0 until order) x[i] = signed(bps).toInt()
                val method = bits(2).toInt()
                val porder = bits(4).toInt()
                val parts = 1 shl porder
                var i = order
                for (p in 0 until parts) {
                    val k = bits(if (method == 1) 5 else 4).toInt()
                    val count = n / parts - if (p == 0) order else 0
                    repeat(count) {
                        val u = (unary() shl k) or bits(k)
                        val res = ((u ushr 1) xor -(u and 1)).toInt()
                        x[i] = res + when (order) {
                            0 -> 0
                            1 -> x[i - 1]
                            2 -> 2 * x[i - 1] - x[i - 2]
                            3 -> 3 * x[i - 1] - 3 * x[i - 2] + x[i - 3]
                            else -> 4 * x[i - 1] - 6 * x[i - 2] + 4 * x[i - 3] - x[i - 4]
                        }
                        i++
                    }
                }
            }
            else -> error("subframe type $type")
        }
        return x
    }
}
