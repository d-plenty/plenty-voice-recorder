package org.plentysoftware.recorder

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Makes the right [SoundWriter] for a recording's format. */
object SoundWriters {
    fun open(context: Context, file: File, spec: RecSpec): SoundWriter = when (spec.format) {
        RecFormat.WAV -> WavWriter(file, spec.rate, spec.channels)
        RecFormat.FLAC -> FlacWriter(file, spec.rate, spec.channels)
        RecFormat.MP3 -> {
            if (!Native.available(context)) throw IllegalStateException(context.getString(R.string.rec_native_missing))
            Mp3Writer(file, spec.rate, spec.channels, spec.bitrate() / 1000)
        }
        RecFormat.M4A -> CodecWriter(file, spec.rate, spec.channels, MediaFormat.MIMETYPE_AUDIO_AAC, spec.bitrate(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        // AMR-WB: 16 kHz mono, whatever is being recorded
        RecFormat.THREE_GP -> CodecWriter(file, 16_000, 1, MediaFormat.MIMETYPE_AUDIO_AMR_WB, 23_850, MediaMuxer.OutputFormat.MUXER_OUTPUT_3GPP, fromRate = spec.rate, fromChannels = spec.channels)
    }
}

/** MP3, with LAME (constant bit rate, so every player shows the right length). */
class Mp3Writer(file: File, rate: Int, private val channels: Int, kbps: Int) : SoundWriter {
    private val out = FileOutputStream(file)
    private val handle = Native.mp3Open(rate, channels, kbps).also { if (it == 0L) throw IllegalStateException("MP3 can't be made at ${RecSpec.khz(rate)}.") }
    private var buf = ByteArray(16 * 1024)
    override var bytes = 0L
        private set

    override fun write(pcm: ShortArray, count: Int) {
        val need = (count / channels) * 5 / 4 + 7200
        if (buf.size < need) buf = ByteArray(need)
        val n = Native.mp3Encode(handle, pcm, count, channels, buf)
        if (n < 0) throw IllegalStateException("MP3 encoding failed ($n)")
        out.write(buf, 0, n)
        bytes += n
    }

    override fun finish() {
        try {
            val n = Native.mp3Flush(handle, buf)
            if (n > 0) { out.write(buf, 0, n); bytes += n }
        } finally {
            Native.mp3Close(handle)
            out.close()
        }
    }

    override fun abandon() {
        try { Native.mp3Close(handle) } catch (_: Throwable) {}
        try { out.close() } catch (_: Exception) {}
    }
}

/**
 * AAC in an .m4a, or AMR-WB in a .3gp, with Android's own encoders. A sound at another rate or with two channels
 * is turned into what the encoder takes first (AMR-WB only takes 16 kHz mono).
 */
class CodecWriter(
    file: File,
    private val rate: Int,
    private val channels: Int,
    mime: String,
    bitrate: Int,
    muxerFormat: Int,
    fromRate: Int = rate,
    private val fromChannels: Int = channels,
) : SoundWriter {
    private val codec: MediaCodec
    private val muxer = MediaMuxer(file.absolutePath, muxerFormat)
    private var track = -1
    private var started = false
    private var fed = 0L
    private val info = MediaCodec.BufferInfo()
    private val convert: Resampler? = if (fromRate != rate || fromChannels != channels) Resampler(fromRate, fromChannels, rate) else null
    private var scratch = ShortArray(0)
    override var bytes = 0L
        private set

    init {
        val f = MediaFormat.createAudioFormat(mime, rate, channels)
        f.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
        if (mime == MediaFormat.MIMETYPE_AUDIO_AAC) f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        codec = MediaCodec.createEncoderByType(mime)
        try {
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
        } catch (e: Exception) {
            codec.release()
            muxer.release()
            throw e
        }
    }

    override fun write(pcm: ShortArray, count: Int) {
        val c = convert
        if (c == null) {
            feed(pcm, count, false)
            return
        }
        val f = c.push(pcm, count)
        if (scratch.size < f.size) scratch = ShortArray(f.size)
        for (i in f.indices) scratch[i] = (f[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        feed(scratch, f.size, false)
    }

    private fun feed(pcm: ShortArray, count: Int, end: Boolean) {
        var i = 0
        while (i < count || end) {
            val idx = codec.dequeueInputBuffer(10_000)
            if (idx < 0) {
                drain(false)
                continue
            }
            val buf = codec.getInputBuffer(idx)!!
            buf.clear()
            val room = buf.remaining() / 2 / channels * channels
            val take = minOf(room, count - i)
            buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm, i, take)
            val us = fed * 1_000_000L / rate
            i += take
            fed += take / channels
            val last = end && i >= count
            codec.queueInputBuffer(idx, 0, take * 2, us, if (last) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
            drain(false)
            if (last) break
        }
    }

    private fun drain(toEnd: Boolean) {
        while (true) {
            val idx = codec.dequeueOutputBuffer(info, if (toEnd) 10_000 else 0)
            when {
                idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!toEnd) return
                idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    started = true
                }
                idx >= 0 -> {
                    val out = codec.getOutputBuffer(idx)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && started) {
                        out.position(info.offset)
                        out.limit(info.offset + info.size)
                        muxer.writeSampleData(track, out, info)
                        bytes += info.size
                    }
                    codec.releaseOutputBuffer(idx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    override fun finish() {
        try {
            feed(ShortArray(0), 0, true)
            drain(true)
        } finally {
            try { codec.stop() } catch (_: Exception) {}
            codec.release()
            try { if (started) muxer.stop() } catch (_: Exception) {}
            muxer.release()
        }
    }

    override fun abandon() {
        try { codec.stop() } catch (_: Exception) {}
        try { codec.release() } catch (_: Exception) {}
        try { if (started) muxer.stop() } catch (_: Exception) {}
        try { muxer.release() } catch (_: Exception) {}
    }
}

/** Reading recordings back: their sound, what they're made of, and their waveform. */
object AudioFiles {
    class Info(val format: RecFormat?, val rate: Int, val channels: Int, val bitrate: Int, val ms: Long)

    /** What a sound file is made of (from the file itself). Null if it isn't one Android can read. */
    fun info(file: File, ext: String): Info? {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(file.absolutePath)
            val i = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            val f = ex.getTrackFormat(i)
            val rate = if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) f.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 0
            val ch = if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 0
            val us = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) else 0L
            val br = if (f.containsKey(MediaFormat.KEY_BIT_RATE)) f.getInteger(MediaFormat.KEY_BIT_RATE)
            else if (us > 0) (file.length() * 8 * 1_000_000L / us).toInt() else 0
            Info(RecFormat.ofExt(ext), rate, ch, br, us / 1000)
        } catch (_: Exception) {
            null
        } finally {
            ex.release()
        }
    }

    /**
     * The sound of a file as 16-bit samples, a piece at a time: [each] gets the samples (channels interleaved), how
     * many there are, the sample rate and the channels, and returns false to stop. Returns false if it can't be read.
     */
    fun decode(file: File, each: (pcm: ShortArray, count: Int, rate: Int, channels: Int) -> Boolean): Boolean {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(file.absolutePath)
            val t = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return false
            ex.selectTrack(t)
            val format = ex.getTrackFormat(t)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val c = MediaCodec.createDecoderByType(mime)
            codec = c
            c.configure(format, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var pcm = ShortArray(0)
            var float = false
            while (true) {
                if (!inputDone) {
                    val idx = c.dequeueInputBuffer(10_000)
                    if (idx >= 0) {
                        val buf = c.getInputBuffer(idx)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) {
                            c.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(idx, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = c.outputFormat
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                } else if (o >= 0) {
                    val out = c.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                    out.position(info.offset)
                    out.limit(info.offset + info.size)
                    val n = if (float) info.size / 4 else info.size / 2
                    if (pcm.size < n) pcm = ShortArray(n)
                    if (float) {
                        val fb = out.asFloatBuffer()
                        for (k in 0 until n) pcm[k] = (fb.get(k) * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    } else {
                        out.asShortBuffer().get(pcm, 0, n)
                    }
                    c.releaseOutputBuffer(o, false)
                    if (n > 0 && !each(pcm, n - n % channels, rate, channels)) return true
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                }
            }
        } catch (_: Exception) {
            return false
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            ex.release()
        }
    }

    // ---------------------------------------------------------------- the waveform

    /** Bars a second in a recording's waveform. */
    const val PEAKS_PER_SECOND = 20

    private fun peaksFile(context: Context, id: String) =
        File(File(context.filesDir, "peaks").apply { mkdirs() }, id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80) + ".peaks")

    /** Saves a waveform made while recording (one byte a bar). */
    fun savePeaks(context: Context, id: String, peaks: ByteArray, count: Int) {
        try { peaksFile(context, id).writeBytes(peaks.copyOf(count)) } catch (_: Exception) {}
    }

    fun dropPeaks(context: Context, id: String) {
        peaksFile(context, id).delete()
    }

    /**
     * A recording's waveform, [PEAKS_PER_SECOND] bars a second (0 to 1): kept from when it was recorded, or worked
     * out from the file once (call away from the main thread).
     */
    fun peaks(context: Context, r: RecStore.Recording, file: File): FloatArray? {
        val pf = peaksFile(context, r.id)
        if (pf.exists() && pf.length() > 0 && pf.lastModified() >= file.lastModified() - 5000) return pf.readBytes().let { b -> FloatArray(b.size) { (b[it].toInt() and 0xFF) / 255f } }
        val out = java.io.ByteArrayOutputStream()
        var per = 0
        var inBar = 0
        var peak = 0
        val ok = decode(file) { pcm, count, rate, channels ->
            if (per == 0) per = maxOf(1, rate / PEAKS_PER_SECOND)
            var i = 0
            while (i < count) {
                var m = 0
                for (c in 0 until channels) m = maxOf(m, Math.abs(pcm[i + c].toInt()))
                peak = maxOf(peak, m)
                if (++inBar >= per) {
                    out.write(level(peak))
                    inBar = 0
                    peak = 0
                }
                i += channels
            }
            true
        }
        if (!ok) return null
        val b = out.toByteArray()
        try { pf.writeBytes(b) } catch (_: Exception) {}
        return FloatArray(b.size) { (b[it].toInt() and 0xFF) / 255f }
    }

    /** 0 (silent) to 255 (as loud as it goes), on a log scale so speech shows up well. */
    fun level(peak: Int): Int = ((Math.log10(1.0 + peak) / Math.log10(32768.0)).coerceIn(0.0, 1.0) * 255).toInt()

    // ---------------------------------------------------------------- trimming and cutting

    /**
     * A copy of [src] with [from]..[to] (ms) cut out, or only that part kept ([keep]), in [spec]'s format. Call away
     * from the main thread. Returns false if it couldn't be done (the file is deleted).
     */
    fun edit(context: Context, src: File, dest: File, spec: RecSpec, from: Long, to: Long, keep: Boolean, progress: (Float) -> Unit): Boolean {
        var writer: SoundWriter? = null
        var frame = 0L
        val total = info(src, src.extension)?.ms ?: 0L
        val ok = try {
            decode(src) { pcm, count, rate, channels ->
                // at the file's own rate and channels (3GP turns them into 16 kHz mono itself)
                val w = writer ?: SoundWriters.open(context, dest, spec.copy(rate = rate, channels = channels)).also { writer = it }
                val a = from * rate / 1000
                val b = to * rate / 1000
                val frames = count / channels
                // the frames of this piece that stay
                var i = 0
                while (i < frames) {
                    val f = frame + i
                    val inside = f in a until b
                    val stays = if (keep) inside else !inside
                    // a run of frames that all stay, or all go
                    var j = i
                    while (j < frames && ((frame + j) in a until b) == inside) j++
                    if (stays) {
                        val part = pcm.copyOfRange(i * channels, j * channels)
                        w.write(part, part.size)
                    }
                    i = j
                }
                frame += frames
                if (total > 0) progress((frame * 1000 / rate).toFloat() / total)
                true
            }
        } catch (_: Exception) {
            false
        }
        return try {
            if (!ok || writer == null) {
                writer?.abandon()
                dest.delete()
                false
            } else {
                writer!!.finish()
                true
            }
        } catch (_: Exception) {
            dest.delete()
            false
        }
    }
}
