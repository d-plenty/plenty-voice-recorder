package org.plentysoftware.recorder

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * A FLAC file written as the sound comes in: every bit of the sound kept, at about half WAV's size. 16-bit, mono
 * or stereo, any sample rate. Each block is coded with the best of FLAC's fixed predictors and Rice-coded leftovers
 * (stereo also tries mid and side), which is what the reference encoder does at its fastest settings.
 *
 * The file's header is brought up to date every few seconds, so if the phone dies mid-recording what was written
 * still plays to the end. [finish] adds the MD5 of the sound, which players use to check the file.
 */
class FlacWriter(file: File, private val rate: Int, private val channels: Int) : SoundWriter {
    private val out = RandomAccessFile(file, "rw").apply { setLength(0) }
    private val block = BLOCK
    private val pending = Array(channels) { IntArray(block) }
    private var filled = 0
    private var frameNumber = 0L
    private var totalSamples = 0L
    private var minFrame = Int.MAX_VALUE
    private var maxFrame = 0
    private val md5 = MessageDigest.getInstance("MD5")
    private val md5Buf = ByteArray(block * channels * 2)
    private var lastHeader = 0L
    override var bytes = 0L
        private set

    init {
        require(channels in 1..2) { "mono or stereo" }
        out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
        writeStreamInfo(withMd5 = false)
        bytes = out.filePointer
    }

    override fun write(pcm: ShortArray, count: Int) {
        var i = 0
        val frames = count / channels
        while (i < frames) {
            val take = minOf(block - filled, frames - i)
            for (s in 0 until take) for (c in 0 until channels) pending[c][filled + s] = pcm[(i + s) * channels + c].toInt()
            filled += take
            i += take
            if (filled == block) flushBlock()
        }
        val now = System.nanoTime()
        if (now - lastHeader > 5_000_000_000L) {
            lastHeader = now
            writeStreamInfo(withMd5 = false)
        }
    }

    override fun finish() {
        if (filled > 0) flushBlock()
        writeStreamInfo(withMd5 = true)
        out.close()
    }

    override fun abandon() {
        try { out.close() } catch (_: Exception) {}
    }

    private fun flushBlock() {
        val n = filled
        // the MD5 is of the sound as signed little-endian 16-bit samples, channels interleaved
        var k = 0
        for (s in 0 until n) for (c in 0 until channels) {
            val v = pending[c][s]
            md5Buf[k++] = v.toByte()
            md5Buf[k++] = (v shr 8).toByte()
        }
        md5.update(md5Buf, 0, k)
        val frame = encodeFrame(pending, channels, n, rate, frameNumber)
        out.seek(out.length())
        out.write(frame)
        bytes = out.length()
        minFrame = minOf(minFrame, frame.size)
        maxFrame = maxOf(maxFrame, frame.size)
        totalSamples += n
        frameNumber++
        filled = 0
    }

    private fun writeStreamInfo(withMd5: Boolean) {
        val w = BitWriter(64)
        w.bits(1, 1) // last metadata block
        w.bits(0, 7) // STREAMINFO
        w.bits(34, 24)
        w.bits(block.toLong(), 16) // min block size (the last block may be shorter, which is allowed)
        w.bits(block.toLong(), 16)
        w.bits(if (minFrame == Int.MAX_VALUE) 0 else minFrame.toLong(), 24)
        w.bits(maxFrame.toLong(), 24)
        w.bits(rate.toLong(), 20)
        w.bits((channels - 1).toLong(), 3)
        w.bits(15, 5) // 16 bits a sample
        w.bits(totalSamples, 36)
        // only once, at the end (a digest can't be taken and then carried on with)
        val digest = if (withMd5) md5.digest() else ByteArray(16)
        for (b in digest) w.bits((b.toInt() and 0xFF).toLong(), 8)
        val here = out.filePointer
        out.seek(4)
        out.write(w.toByteArray())
        out.seek(maxOf(here, 4 + 38L))
    }

    companion object {
        const val BLOCK = 4096
        private const val MAX_PARTITION_ORDER = 8

        /** One frame: header, a subframe a channel, and the CRCs. Public for the tests. */
        fun encodeFrame(ch: Array<IntArray>, channels: Int, n: Int, rate: Int, number: Long): ByteArray {
            val w = BitWriter(n * channels * 2 + 64)
            // which way to put two channels: separately, or mid and side (often much smaller for speech)
            var assignment = if (channels == 1) 0 else 1
            var subs: List<Pair<IntArray, Int>> = (0 until channels).map { ch[it] to 16 }
            if (channels == 2) {
                val left = ch[0]
                val right = ch[1]
                val mid = IntArray(n) { (left[it] + right[it]) shr 1 }
                val side = IntArray(n) { left[it] - right[it] }
                val separate = cost(left, n, 16) + cost(right, n, 16)
                val midSide = cost(mid, n, 16) + cost(side, n, 17)
                if (midSide < separate) {
                    assignment = 10
                    subs = listOf(mid to 16, side to 17)
                }
            }
            // header
            w.bits(0x3FFE, 14) // sync
            w.bits(0, 1)
            w.bits(0, 1) // fixed block size
            val sizeCode = when (n) {
                192 -> 1; 576 -> 2; 1152 -> 3; 2304 -> 4; 4608 -> 5
                256 -> 8; 512 -> 9; 1024 -> 10; 2048 -> 11; 4096 -> 12; 8192 -> 13; 16384 -> 14; 32768 -> 15
                else -> if (n <= 256) 6 else 7
            }
            w.bits(sizeCode.toLong(), 4)
            val rateCode = when (rate) {
                88_200 -> 1; 176_400 -> 2; 192_000 -> 3; 8_000 -> 4; 16_000 -> 5; 22_050 -> 6; 24_000 -> 7
                32_000 -> 8; 44_100 -> 9; 48_000 -> 10; 96_000 -> 11
                else -> 0 // from STREAMINFO
            }
            w.bits(rateCode.toLong(), 4)
            w.bits(assignment.toLong(), 4)
            w.bits(4, 3) // 16 bits a sample
            w.bits(0, 1)
            utf8(w, number)
            if (sizeCode == 6) w.bits((n - 1).toLong(), 8)
            if (sizeCode == 7) w.bits((n - 1).toLong(), 16)
            w.bits(crc8(w.bytes(), w.size()).toLong(), 8)
            for ((data, bps) in subs) subframe(w, data, n, bps)
            w.align()
            val crc = crc16(w.bytes(), w.size())
            w.bits(crc.toLong(), 16)
            return w.toByteArray()
        }

        /** Bits a channel would take as its best subframe (for choosing separate or mid and side). */
        private fun cost(x: IntArray, n: Int, bps: Int): Long {
            if (allSame(x, n)) return bps.toLong()
            var best = Long.MAX_VALUE
            for (order in 0..minOf(4, n - 1)) best = minOf(best, residualBits(residual(x, n, order), n, order) + order.toLong() * bps)
            return minOf(best, n.toLong() * bps)
        }

        private fun allSame(x: IntArray, n: Int): Boolean {
            for (i in 1 until n) if (x[i] != x[0]) return false
            return true
        }

        private fun subframe(w: BitWriter, x: IntArray, n: Int, bps: Int) {
            if (allSame(x, n)) {
                w.bits(0, 1); w.bits(0, 6); w.bits(0, 1) // CONSTANT
                w.signed(x[0].toLong(), bps)
                return
            }
            var bestOrder = 0
            var bestBits = Long.MAX_VALUE
            var bestRes: IntArray? = null
            for (order in 0..minOf(4, n - 1)) {
                val r = residual(x, n, order)
                val bits = residualBits(r, n, order) + order.toLong() * bps
                if (bits < bestBits) { bestBits = bits; bestOrder = order; bestRes = r }
            }
            if (bestBits >= n.toLong() * bps) {
                w.bits(0, 1); w.bits(1, 6); w.bits(0, 1) // VERBATIM
                for (i in 0 until n) w.signed(x[i].toLong(), bps)
                return
            }
            w.bits(0, 1)
            w.bits((8 or bestOrder).toLong(), 6) // FIXED, order
            w.bits(0, 1)
            for (i in 0 until bestOrder) w.signed(x[i].toLong(), bps)
            writeResidual(w, bestRes!!, n, bestOrder)
        }

        /** What's left after FLAC's fixed predictor of [order] (0 to 4): residual[i] for i >= order. */
        fun residual(x: IntArray, n: Int, order: Int): IntArray {
            val r = IntArray(n)
            for (i in order until n) r[i] = when (order) {
                0 -> x[i]
                1 -> x[i] - x[i - 1]
                2 -> x[i] - 2 * x[i - 1] + x[i - 2]
                3 -> x[i] - 3 * x[i - 1] + 3 * x[i - 2] - x[i - 3]
                else -> x[i] - 4 * x[i - 1] + 6 * x[i - 2] - 4 * x[i - 3] + x[i - 4]
            }
            return r
        }

        private fun zig(v: Int): Long = ((v.toLong() shl 1) xor (v.toLong() shr 63)) and 0xFFFFFFFFL

        /** The best partition order and a Rice parameter for each partition, and the bits that takes. */
        private class Plan(val order: Int, val params: IntArray, val bits: Long, val wide: Boolean)

        private fun plan(r: IntArray, n: Int, predOrder: Int): Plan {
            var best: Plan? = null
            for (p in 0..MAX_PARTITION_ORDER) {
                val parts = 1 shl p
                if (n % parts != 0) break
                val len = n / parts
                if (len <= predOrder) break
                val params = IntArray(parts)
                var bits = 0L
                var wide = false
                for (part in 0 until parts) {
                    val from = if (part == 0) predOrder else part * len
                    val to = (part + 1) * len
                    var sum = 0L
                    for (i in from until to) sum += zig(r[i])
                    val count = (to - from).coerceAtLeast(1)
                    // a good start for the parameter, then the neighbours are checked exactly
                    var k = 0
                    while (k < 30 && (count.toLong() shl (k + 1)) < sum) k++
                    var bestK = k
                    var bestBits = Long.MAX_VALUE
                    for (kk in maxOf(0, k - 1)..minOf(30, k + 1)) {
                        val b = riceBits(r, from, to, kk)
                        if (b < bestBits) { bestBits = b; bestK = kk }
                    }
                    params[part] = bestK
                    if (bestK > 14) wide = true
                    bits += bestBits
                }
                bits += parts.toLong() * (if (wide) 5 else 4) + 2 + 4
                if (best == null || bits < best.bits) best = Plan(p, params, bits, wide)
            }
            return best!!
        }

        private fun riceBits(r: IntArray, from: Int, to: Int, k: Int): Long {
            var bits = (to - from).toLong() * (k + 1)
            for (i in from until to) bits += zig(r[i]) ushr k
            return bits
        }

        private fun residualBits(r: IntArray, n: Int, predOrder: Int) = plan(r, n, predOrder).bits

        private fun writeResidual(w: BitWriter, r: IntArray, n: Int, predOrder: Int) {
            val plan = plan(r, n, predOrder)
            w.bits(if (plan.wide) 1 else 0, 2) // RICE (4-bit parameters) or RICE2 (5-bit)
            w.bits(plan.order.toLong(), 4)
            val parts = 1 shl plan.order
            val len = n / parts
            for (part in 0 until parts) {
                val k = plan.params[part]
                w.bits(k.toLong(), if (plan.wide) 5 else 4)
                val from = if (part == 0) predOrder else part * len
                for (i in from until (part + 1) * len) {
                    val u = zig(r[i])
                    w.unary(u ushr k)
                    if (k > 0) w.bits(u and ((1L shl k) - 1), k)
                }
            }
        }

        /** The frame number in FLAC's UTF-8-like coding. */
        private fun utf8(w: BitWriter, v: Long) {
            when {
                v < 0x80 -> w.bits(v, 8)
                v < 0x800 -> { w.bits(0xC0L or (v shr 6), 8); w.bits(0x80L or (v and 0x3F), 8) }
                v < 0x10000 -> { w.bits(0xE0L or (v shr 12), 8); w.bits(0x80L or ((v shr 6) and 0x3F), 8); w.bits(0x80L or (v and 0x3F), 8) }
                v < 0x200000 -> { w.bits(0xF0L or (v shr 18), 8); for (s in intArrayOf(12, 6, 0)) w.bits(0x80L or ((v shr s) and 0x3F), 8) }
                v < 0x4000000 -> { w.bits(0xF8L or (v shr 24), 8); for (s in intArrayOf(18, 12, 6, 0)) w.bits(0x80L or ((v shr s) and 0x3F), 8) }
                v < 0x80000000L -> { w.bits(0xFCL or (v shr 30), 8); for (s in intArrayOf(24, 18, 12, 6, 0)) w.bits(0x80L or ((v shr s) and 0x3F), 8) }
                else -> { w.bits(0xFE, 8); for (s in intArrayOf(30, 24, 18, 12, 6, 0)) w.bits(0x80L or ((v shr s) and 0x3F), 8) }
            }
        }

        fun crc8(b: ByteArray, len: Int): Int {
            var crc = 0
            for (i in 0 until len) {
                crc = crc xor (b[i].toInt() and 0xFF)
                repeat(8) { crc = if (crc and 0x80 != 0) ((crc shl 1) xor 0x07) and 0xFF else (crc shl 1) and 0xFF }
            }
            return crc
        }

        fun crc16(b: ByteArray, len: Int): Int {
            var crc = 0
            for (i in 0 until len) {
                crc = crc xor ((b[i].toInt() and 0xFF) shl 8)
                repeat(8) { crc = if (crc and 0x8000 != 0) ((crc shl 1) xor 0x8005) and 0xFFFF else (crc shl 1) and 0xFFFF }
            }
            return crc
        }
    }
}

/** Writes bits, most significant first. */
class BitWriter(capacity: Int) {
    private var buf = ByteArray(maxOf(16, capacity))
    private var byte = 0 // bytes complete
    private var acc = 0L
    private var accBits = 0

    fun bits(value: Long, n: Int) {
        if (n == 0) return
        var left = n
        while (left > 0) {
            val take = minOf(left, 32)
            val part = (value ushr (left - take)) and ((1L shl take) - 1)
            acc = (acc shl take) or part
            accBits += take
            left -= take
            while (accBits >= 8) {
                accBits -= 8
                put(((acc ushr accBits) and 0xFF).toInt())
            }
            acc = acc and ((1L shl accBits) - 1)
        }
    }

    fun signed(value: Long, n: Int) = bits(value and ((1L shl n) - 1), n)

    /** [q] zeros and a one. */
    fun unary(q: Long) {
        var z = q
        while (z >= 32) { bits(0, 32); z -= 32 }
        bits(1, z.toInt() + 1)
    }

    fun align() {
        if (accBits > 0) bits(0, 8 - accBits)
    }

    private fun put(v: Int) {
        if (byte == buf.size) buf = buf.copyOf(buf.size * 2)
        buf[byte++] = v.toByte()
    }

    /** The whole bytes written so far (call [align] first for everything). */
    fun bytes(): ByteArray = buf
    fun size() = byte
    fun toByteArray(): ByteArray = buf.copyOf(byte)
}

/** Where a recording's sound goes as it's made: a file in one of the formats. */
interface SoundWriter {
    /** Bytes in the file so far. */
    val bytes: Long
    /** [count] 16-bit samples, channels interleaved. */
    fun write(pcm: ShortArray, count: Int)
    /** Finishes the file so it plays everywhere. */
    fun finish()
    /** Stops writing without finishing (the file is deleted by the caller). */
    fun abandon()
}

/** A WAV file (16-bit PCM). The header is brought up to date every few seconds, so a cut-off recording still plays. */
class WavWriter(file: File, private val rate: Int, private val channels: Int) : SoundWriter {
    private val out = RandomAccessFile(file, "rw").apply { setLength(0) }
    private var data = 0L
    private var buf = ByteArray(0)
    private var lastHeader = 0L
    override val bytes get() = 44 + data

    init {
        header()
        out.seek(44)
    }

    override fun write(pcm: ShortArray, count: Int) {
        if (data + count * 2L > MAX_DATA) throw IllegalStateException("A WAV file can't be over 4 GB.")
        if (buf.size < count * 2) buf = ByteArray(count * 2)
        for (i in 0 until count) {
            val v = pcm[i].toInt()
            buf[i * 2] = v.toByte()
            buf[i * 2 + 1] = (v shr 8).toByte()
        }
        out.write(buf, 0, count * 2)
        data += count * 2L
        val now = System.nanoTime()
        if (now - lastHeader > 5_000_000_000L) {
            lastHeader = now
            header()
        }
    }

    override fun finish() {
        header()
        out.close()
    }

    override fun abandon() {
        try { out.close() } catch (_: Exception) {}
    }

    private fun header() {
        val here = out.filePointer
        out.seek(0)
        out.write(wavHeader(rate, channels, data))
        out.seek(maxOf(here, 44))
    }

    companion object {
        const val MAX_DATA = 0xFFFFFFFFL - 36

        fun wavHeader(rate: Int, channels: Int, dataBytes: Long): ByteArray {
            val b = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            b.put("RIFF".toByteArray()); b.putInt((36 + dataBytes).toInt())
            b.put("WAVE".toByteArray())
            b.put("fmt ".toByteArray()); b.putInt(16); b.putShort(1); b.putShort(channels.toShort())
            b.putInt(rate); b.putInt(rate * channels * 2); b.putShort((channels * 2).toShort()); b.putShort(16)
            b.put("data".toByteArray()); b.putInt(dataBytes.toInt())
            return b.array()
        }
    }
}
