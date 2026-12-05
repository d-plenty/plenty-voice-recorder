package org.plentysoftware.recorder

/**
 * The kinds of sound file the app records. M4A is the default: small, and every phone and computer plays it.
 * WAV and FLAC keep every bit of the sound (FLAC at about half WAV's size), MP3 plays on anything ever made,
 * and 3GP is the smallest of all, made for voice.
 */
enum class RecFormat(val id: String, val ext: String, val mime: String, val label: String) {
    M4A("m4a", "m4a", "audio/mp4", "M4A"),
    WAV("wav", "wav", "audio/wav", "WAV"),
    FLAC("flac", "flac", "audio/flac", "FLAC"),
    MP3("mp3", "mp3", "audio/mpeg", "MP3"),
    THREE_GP("3gp", "3gp", "audio/3gpp", "3GP");

    /** Whether the quality choice (how many kbps) means anything: WAV and FLAC keep everything, 3GP is fixed. */
    val hasQuality get() = this == M4A || this == MP3

    /** Whether the sample rate and mono or stereo can be chosen (3GP is always 16 kHz mono: AMR-WB). */
    val hasRate get() = this != THREE_GP

    /** Whether it needs the app's own native code (MP3: LAME). */
    val native get() = this == MP3

    companion object {
        fun of(id: String?): RecFormat = entries.firstOrNull { it.id == id } ?: M4A

        /** The format a file is, from its extension (for the details of an imported or older recording). */
        fun ofExt(ext: String?): RecFormat? = when (ext?.lowercase()) {
            "m4a", "mp4", "aac" -> M4A
            "wav" -> WAV
            "flac" -> FLAC
            "mp3" -> MP3
            "3gp", "amr" -> THREE_GP
            else -> null
        }

        /** The sample rates offered, in Hz. */
        val RATES = listOf(8_000, 16_000, 22_050, 32_000, 44_100, 48_000)
        const val DEFAULT_RATE = 44_100
    }
}

/**
 * What one recording is made with: the format, sample rate, mono or stereo, and (for M4A and MP3) the quality.
 * [effective] is what's really used: 3GP is always 16 kHz mono, and a Bluetooth headset gives at most 16 kHz mono.
 */
data class RecSpec(
    val format: RecFormat = RecFormat.M4A,
    val rate: Int = RecFormat.DEFAULT_RATE,
    val channels: Int = 1,
    /** "high" or "standard" (half the size). */
    val quality: String = "high",
) {
    fun effective(maxRate: Int = 48_000, maxChannels: Int = 2): RecSpec = when (format) {
        RecFormat.THREE_GP -> copy(rate = 16_000, channels = 1)
        else -> copy(
            rate = (RecFormat.RATES.lastOrNull { it <= minOf(rate, maxRate) } ?: RecFormat.RATES.first()),
            channels = channels.coerceIn(1, maxChannels),
        )
    }

    /** Bits a second, for the lossy formats. Kept within what each encoder takes at low sample rates. */
    fun bitrate(): Int = when (format) {
        RecFormat.M4A -> {
            val want = if (quality == "high") 128_000 else 64_000
            val stereo = if (channels == 2) want * 3 / 2 else want
            // AAC needs at most about 6 bits a sample a channel
            minOf(stereo, rate * channels * 6).coerceAtLeast(16_000)
        }
        RecFormat.MP3 -> {
            val want = if (channels == 2) (if (quality == "high") 192_000 else 128_000) else (if (quality == "high") 128_000 else 64_000)
            // MPEG-2 and 2.5 (under 32 kHz) top out at 160 kbps, and 8 kHz at 64
            val top = when {
                rate >= 32_000 -> 320_000
                rate >= 16_000 -> 160_000
                else -> 64_000
            }
            minOf(want, top)
        }
        RecFormat.THREE_GP -> 23_850
        RecFormat.WAV -> rate * channels * 16
        RecFormat.FLAC -> rate * channels * 16 * 55 / 100 // about 55% of WAV, for speech
    }

    /** About how many bytes a minute takes. */
    fun bytesPerMinute(): Long = bitrate().toLong() * 60 / 8

    /** "M4A · 44.1 kHz · Mono" */
    fun describe(mono: String, stereo: String): String = listOf(
        format.label,
        khz(rate),
        if (channels == 2) stereo else mono,
    ).joinToString(" · ")

    companion object {
        /** 44100 -> "44.1 kHz", 16000 -> "16 kHz". */
        fun khz(rate: Int): String {
            val k = rate / 1000.0
            return (if (k == Math.floor(k)) k.toInt().toString() else "%.2f".format(java.util.Locale.US, k).trimEnd('0').trimEnd('.')) + " kHz"
        }
    }
}
