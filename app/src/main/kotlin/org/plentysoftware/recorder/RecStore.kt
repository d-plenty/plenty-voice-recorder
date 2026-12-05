package org.plentysoftware.recorder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Your recordings: the audio files (in the app's own storage) and a list of them with their names, stars and
 * notes. Each one carries what Plenty Connect needs: the audio's hash on the server, the record's rev, and
 * whether it changed here since the last sync.
 */
class RecStore private constructor(context: Context) {
    private val app = context.applicationContext
    val dir = File(app.filesDir, "recordings").apply { mkdirs() }
    private val listFile = File(app.filesDir, "recordings.json")
    private val items = LinkedHashMap<String, Recording>()
    private val listeners = ArrayList<() -> Unit>()

    data class Recording(
        val id: String = UUID.randomUUID().toString(),
        val name: String,
        /** The file in [dir], or "" while it's only on the server (fetched when you play it). */
        val file: String,
        val ext: String = "m4a",
        val seconds: Int,
        val made: Long,
        val size: Long,
        val starred: Boolean = false,
        val note: String = "",
        /** The audio's sha256 on the server ("" until it's uploaded). */
        val hash: String = "",
        /** Who it's shared with on Plenty Connect ("private", "household:view", "people:<id>=edit"...). */
        val share: String = "private",
        /** Kept on this phone only: never sent to Plenty Connect. */
        val local: Boolean = false,
        /** "" for yours, or the person's id whose it is (shared with you). */
        val owner: String = "",
        val rev: Long = 0,
        val dirty: Boolean = true,
        val deleted: Boolean = false,
        /** Its details as the server last had them (JSON): what a change on two phones is merged against. */
        val base: String = "",
        /** What was said, line by line (see [Transcript]). */
        val transcript: List<Line> = emptyList(),
        /** Moments flagged while recording (or after), in ms. */
        val markers: List<Long> = emptyList(),
        /** How it was recorded: [RecFormat.id], sample rate, 1 or 2 channels, bits a second (0: not known). */
        val format: String = "",
        val rate: Int = 0,
        val channels: Int = 0,
        val bitrate: Int = 0,
        /** Who recorded it (their Plenty Connect name, or "") and on what phone. */
        val author: String = "",
        val device: String = "",
        /** Where it was recorded, "latitude,longitude" (only if you switched that on), or "". */
        val place: String = "",
    ) {
        /** Its format: as recorded, or from the file's type for older or added recordings. */
        val kind: RecFormat? get() = if (format.isNotEmpty()) RecFormat.of(format) else RecFormat.ofExt(ext)
    }

    init {
        load()
    }

    fun all(): List<Recording> = synchronized(this) { items.values.filterNot { it.deleted } }.sortedByDescending { it.made }
    fun allRaw(): List<Recording> = synchronized(this) { items.values.toList() }
    fun get(id: String) = synchronized(this) { items[id] }?.takeIf { !it.deleted }
    /** The recording's audio on this phone, or null. Only ever a file straight inside [dir]. */
    fun fileOf(r: Recording): File? = r.file.takeIf { safeFileName(it) }?.let { File(dir, it) }?.takeIf { it.exists() }

    fun put(r: Recording) {
        // kept on this phone only: the server's copy of its sound goes after a while, so it's sent again if it's shared later
        synchronized(this) { items[r.id] = r.copy(dirty = true, deleted = false, hash = if (r.local) "" else r.hash) }
        save()
    }

    /** The recycle bin's copies of deleted recordings' audio (kept 30 days with the bin's entry). */
    val binDir = File(app.filesDir, "bin-audio").apply { mkdirs() }

    /** Deleting: the recording goes to the recycle bin for 30 days first (its audio too). */
    fun delete(id: String) {
        synchronized(this) { items[id] }?.takeIf { !it.deleted }?.let { r ->
            try {
                val f = fileOf(r)
                val kept = f?.let { File(binDir, fileName(r.id, r.ext)).also { b -> if (!it.renameTo(b)) it.copyTo(b, overwrite = true) } }
                org.plentysoftware.bin.PlentyBin.put(app, BIN, r.name, duration(r.seconds),
                    data(r).put("id", r.id).put("binFile", kept?.name ?: "").toString())
            } catch (_: Exception) {
            }
        }
        synchronized(this) {
            val r = items[id] ?: return
            fileOf(r)?.delete()
            if (r.rev == 0L) items.remove(id) else items[id] = r.copy(dirty = true, deleted = true, file = "")
        }
        save()
    }

    /** A recording of yours the server won't take under its id (it's someone else's there: an import of their
     *  export, say). It gets a new id of its own and goes up again as a new recording. */
    fun rekey(id: String): String? {
        val newId = UUID.randomUUID().toString()
        synchronized(this) {
            val r = items[id] ?: return null
            if (r.owner.isNotEmpty()) return null
            items.remove(id)
            if (r.deleted) return null
            items[newId] = r.copy(id = newId, rev = 0, dirty = true, share = "private", base = "")
        }
        save()
        return newId
    }

    /** The next free "Recording 12". */
    fun nextName(prefix: String): String {
        val used = all().map { it.name }.toSet()
        var n = all().size + 1
        while ("$prefix $n" in used) n++
        return "$prefix $n"
    }

    // ---------------------------------------------------------------- sync

    /** A change to someone else's recording was turned down (view only): the server's copy comes back. */
    fun refused(id: String) {
        synchronized(this) { items[id]?.let { items[id] = it.copy(dirty = false) } }
        save(notify = false)
    }

    /** Where a recording of yours is kept, and who it's shared with. */
    fun setPlace(id: String, share: String, local: Boolean) {
        val r = get(id) ?: return
        put(r.copy(share = if (local) "private" else share, local = local))
    }

    fun markSent(id: String, rev: Long, hash: String, sent: String = "") {
        synchronized(this) {
            val r = items[id] ?: return
            if (r.deleted) items.remove(id) else items[id] = r.copy(rev = rev, dirty = false, hash = hash, base = sent.ifEmpty { r.base })
        }
        save(notify = false)
    }

    /**
     * Another phone changed it too: [merged] is both changes together (see [RecMerge]), on top of the server's [rev]
     * and details ([base]). Still to send.
     */
    fun merged(id: String, merged: JSONObject, rev: Long, base: String) {
        synchronized(this) {
            val r = items[id] ?: return
            items[id] = withDetails(r, merged).copy(hash = safeHash(merged.optString("file")).ifEmpty { r.hash }, rev = rev, base = base, dirty = true)
        }
        save()
    }

    /** Sent again on top of the server's [rev] (a delete that goes whatever the server has, or a new copy). */
    fun markRev(id: String, rev: Long) {
        synchronized(this) { items[id]?.let { items[id] = it.copy(rev = rev, dirty = true) } }
        save(notify = false)
    }

    fun setHash(id: String, hash: String) {
        synchronized(this) { items[id]?.let { items[id] = it.copy(hash = hash) } }
        save(notify = false)
    }

    /** A recording from your other phones, or a change to one. Its audio comes when you play it. */
    fun fromServer(id: String, rev: Long, deleted: Boolean, data: JSONObject?, owner: String = "", share: String = "private") {
        synchronized(this) {
            val here = items[id]
            if (here != null && here.local) return@synchronized // on this phone only: the server doesn't touch it
            if (deleted) {
                here?.let { fileOf(it)?.delete() }
                items.remove(id)
                return@synchronized
            }
            if (data == null) return@synchronized
            if (here != null && here.dirty) {
                // changed here too, not sent yet: sending it finds the clash and merges the two (the base stays as
                // the server had it before, so the merge can tell which side changed what)
                return@synchronized
            }
            val hash = safeHash(data.optString("file"))
            val keepFile = if (here != null && here.hash == hash) here.file else ""
            if (here != null && keepFile.isEmpty()) fileOf(here)?.delete()
            items[id] = withDetails(Recording(
                id = id, name = "Recording", file = keepFile, ext = safeExt(data.optString("ext", "m4a")),
                seconds = data.optInt("seconds"), made = data.optLong("made", System.currentTimeMillis()), size = data.optLong("size"),
                hash = hash, rev = rev, dirty = false, owner = owner, share = share, base = data.toString(),
            ), data)
        }
        save()
    }

    /** The audio fetched from the server, saved here. */
    fun gotAudio(id: String, bytes: ByteArray) {
        val r = get(id) ?: return
        val name = fileName(id, r.ext)
        val tmp = File(dir, "$name.part")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(File(dir, name))) { tmp.delete(); return }
        synchronized(this) { items[id]?.let { items[id] = it.copy(file = name) } }
        save()
    }

    /** New lines of a recording's transcript (transcription works through it a piece at a time). */
    fun addLines(id: String, lines: List<Line>) {
        val r = get(id) ?: return
        put(r.copy(transcript = Transcript.append(r.transcript, lines)))
    }

    fun setTranscript(id: String, lines: List<Line>) {
        val r = get(id) ?: return
        put(r.copy(transcript = lines))
    }

    /** The audio fetched from the server in parts, already in a file in [dir]: moved into place. */
    fun gotAudioFile(id: String, file: File) {
        val r = get(id) ?: return
        val name = fileName(id, r.ext)
        if (!file.renameTo(File(dir, name))) return
        synchronized(this) { items[id]?.let { items[id] = it.copy(file = name) } }
        save()
    }

    fun forgetServer() {
        synchronized(this) {
            items.entries.removeAll { it.value.deleted || it.value.file.isEmpty() || it.value.owner.isNotEmpty() }
            items.replaceAll { _, v -> v.copy(rev = 0, dirty = true, hash = "", share = "private", base = "") }
        }
        save(notify = false)
    }

    fun onChange(l: () -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: () -> Unit) = synchronized(listeners) { listeners.remove(l) }

    // ---------------------------------------------------------------- the list file

    fun toJson(meta: Boolean = true): JSONArray = JSONArray(synchronized(this) { items.values.filter { meta || !it.deleted }.toList() }.map { r ->
        data(r).put("id", r.id).put("localFile", r.file).also {
            it.put("share", r.share).put("local", r.local)
            if (meta) it.put("rev", r.rev).put("dirty", r.dirty).put("deleted", r.deleted).put("hash", r.hash).put("owner", r.owner).put("base", r.base)
        }
    })

    private fun load() {
        try {
            if (!listFile.exists()) return
            val a = JSONArray(listFile.readText())
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val r = withDetails(Recording(
                    id = o.getString("id"), name = o.optString("name"), file = o.optString("localFile"), ext = safeExt(o.optString("ext", "m4a")),
                    seconds = o.optInt("seconds"), made = o.optLong("made"), size = o.optLong("size"),
                    hash = o.optString("hash"), rev = o.optLong("rev"), dirty = o.optBoolean("dirty", true),
                    deleted = o.optBoolean("deleted"), share = o.optString("share", "private"), local = o.optBoolean("local"),
                    owner = o.optString("owner"), base = o.optString("base"),
                ), o).let { if (it.name.isEmpty()) it.copy(name = o.optString("name")) else it }
                items[r.id] = r
            }
        } catch (_: Exception) {
        }
    }

    private fun save(notify: Boolean = true) {
        try {
            val tmp = File(listFile.parentFile, "recordings.json.tmp")
            tmp.writeText(toJson().toString())
            tmp.renameTo(listFile)
        } catch (_: Exception) {
        }
        if (notify) synchronized(listeners) { listeners.toList() }.forEach { it() }
    }

    /** Puts a recording back from the recycle bin. */
    fun restoreFromBin(data: JSONObject): Boolean {
        val id = data.optString("id").ifEmpty { return false }
        val kept = data.optString("binFile").takeIf { safeFileName(it) }?.let { File(binDir, it) }?.takeIf { it.exists() }
        val ext = safeExt(data.optString("ext", "m4a"))
        val name = fileName(id, ext)
        if (kept != null && !kept.renameTo(File(dir, name))) kept.copyTo(File(dir, name), overwrite = true).also { kept.delete() }
        val hash = safeHash(data.optString("file"))
        if (kept == null && hash.isEmpty()) return false
        put(withDetails(Recording(id = id, name = "Recording", file = if (kept != null) name else "", ext = ext, seconds = data.optInt("seconds"),
            made = data.optLong("made"), size = data.optLong("size"), hash = hash), data))
        return true
    }

    /**
     * Files in the recordings folder that no recording uses: a recording the app was closed in the middle of (the
     * phone ran out of power, or Android stopped the app), or a fetch that didn't finish. One that still plays is
     * kept as "Recovered recording"; anything else is deleted. Not while recording.
     */
    fun tidyFiles(): Int {
        if (Recorder.state != Recorder.State.IDLE) return 0
        val used = synchronized(this) { items.values.map { it.file }.filter { it.isNotEmpty() }.toSet() }
        var recovered = 0
        val recent = System.currentTimeMillis() - 2 * 60 * 1000L // a recording or a fetch that may have just started
        dir.listFiles()?.filter { it.isFile && it.name !in used && it.lastModified() < recent }?.forEach { f ->
            val seconds = if (f.name.startsWith("rec-") && f.length() > 0) durationOf(f) else null
            if (seconds != null && seconds > 0) {
                // a WAV, FLAC or MP3 keeps what was recorded up to a few seconds before (an M4A can't be read back)
                put(Recording(name = nextName(app.getString(R.string.rec_recovered)), file = f.name, ext = safeExt(f.extension), seconds = seconds,
                    made = f.lastModified() - seconds * 1000L, size = f.length(), format = RecFormat.ofExt(f.extension)?.id ?: ""))
                recovered++
            } else {
                f.delete()
            }
        }
        return recovered
    }

    /** Audio whose recycle bin entry has gone (emptied, or after 30 days). */
    fun tidyBin() {
        val wanted = org.plentysoftware.bin.PlentyBin.all(app).filter { it.kind == BIN }.mapNotNull {
            try { JSONObject(it.data).optString("binFile") } catch (_: Exception) { null }
        }.toSet()
        binDir.listFiles()?.filter { it.name !in wanted }?.forEach { it.delete() }
    }

    companion object {
        const val BIN = "recording"
        const val MAX_NAME = 80
        const val MAX_NOTE = 2000
        private val EXTS = setOf("m4a", "mp4", "aac", "mp3", "ogg", "oga", "opus", "wav", "3gp", "amr", "flac", "webm")
        private val HASH = Regex("^[A-Za-z0-9_-]{43}$")
        private val FILE = Regex("^[A-Za-z0-9_.-]{1,120}$")

        /** A sound file's type, only ever one we know ("m4a" otherwise): it becomes part of a file name. */
        fun safeExt(ext: String?): String = ext?.lowercase()?.trim()?.takeIf { it in EXTS } ?: "m4a"

        /** A file's sha256 on the server (43 characters), or "": it becomes part of the server address. */
        fun safeHash(hash: String?): String = hash?.takeIf { HASH.matches(it) } ?: ""

        /** A name of a file straight in the recordings folder: no folders, no "..". */
        fun safeFileName(name: String?): Boolean = name != null && FILE.matches(name) && !name.startsWith(".")

        /** The file name for a recording's audio, from its id (anything odd in the id becomes "_"). */
        fun fileName(id: String, ext: String): String = id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(100).ifEmpty { "recording" } + "." + safeExt(ext)

        /** A name to show: one line, no control characters, at most [MAX_NAME] long. */
        fun cleanName(name: String?): String = (name ?: "").replace(Regex("[\\p{Cntrl}]"), " ").trim().take(MAX_NAME)

        /** How long a sound file is, in seconds, or null if it doesn't play. */
        fun durationOf(f: File): Int? {
            val r = android.media.MediaMetadataRetriever()
            return try {
                r.setDataSource(f.absolutePath)
                r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { ((it + 500) / 1000).toInt() }
            } catch (_: Exception) {
                null
            } finally {
                try { r.release() } catch (_: Exception) {}
            }
        }
        @Volatile private var instance: RecStore? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: RecStore(context).also { instance = it } }

        /**
         * What the server keeps for a recording (the audio itself is a file on the server, named by [Recording.hash]).
         * Details a recording doesn't have aren't written, so older recordings look the same as they did.
         */
        fun data(r: Recording): JSONObject = JSONObject().put("name", r.name).put("file", r.hash).put("ext", r.ext)
            .put("seconds", r.seconds).put("made", r.made).put("size", r.size).put("starred", r.starred).put("note", r.note).also { o ->
                if (r.transcript.isNotEmpty()) o.put("transcript", JSONArray(r.transcript.map { JSONArray().put(it.start).put(it.end).put(it.text) }))
                if (r.markers.isNotEmpty()) o.put("markers", JSONArray(r.markers))
                if (r.format.isNotEmpty()) o.put("format", r.format)
                if (r.rate > 0) o.put("rate", r.rate)
                if (r.channels > 0) o.put("channels", r.channels)
                if (r.bitrate > 0) o.put("bitrate", r.bitrate)
                if (r.author.isNotEmpty()) o.put("author", r.author)
                if (r.device.isNotEmpty()) o.put("device", r.device)
                if (r.place.isNotEmpty()) o.put("place", r.place)
            }

        /** A recording's details (name, star, note, transcript, markers, how and where it was made) from [o]. */
        fun withDetails(r: Recording, o: JSONObject): Recording = r.copy(
            name = cleanName(o.optString("name")).ifEmpty { r.name },
            starred = o.optBoolean("starred"),
            note = o.optString("note").take(MAX_NOTE),
            transcript = lines(o.optJSONArray("transcript")),
            markers = markers(o.optJSONArray("markers")),
            format = o.optString("format").takeIf { f -> RecFormat.entries.any { it.id == f } } ?: "",
            rate = o.optInt("rate").coerceIn(0, 384_000),
            channels = o.optInt("channels").coerceIn(0, 8),
            bitrate = o.optInt("bitrate").coerceIn(0, 10_000_000),
            author = cleanName(o.optString("author")),
            device = cleanName(o.optString("device")),
            place = safePlace(o.optString("place")),
        )

        /** A transcript from JSON: [[start, end, "text"], ...], in time order, within [Transcript.MAX_CHARS]. */
        fun lines(a: JSONArray?): List<Line> {
            if (a == null) return emptyList()
            val out = ArrayList<Line>()
            var total = 0
            for (i in 0 until a.length()) {
                val l = a.optJSONArray(i) ?: continue
                val text = l.optString(2).replace(Regex("[\\p{Cntrl}&&[^\n]]"), " ").take(4000)
                if (total + text.length > Transcript.MAX_CHARS) break
                total += text.length
                out.add(Line(l.optLong(0).coerceAtLeast(0), l.optLong(1).coerceAtLeast(0), text))
            }
            return out.sortedBy { it.start }
        }

        fun markers(a: JSONArray?): List<Long> {
            if (a == null) return emptyList()
            return (0 until minOf(a.length(), 1000)).map { a.optLong(it) }.filter { it >= 0 }.distinct().sorted()
        }

        /** "latitude,longitude" with sensible numbers, or "". */
        fun safePlace(p: String?): String {
            val parts = p?.split(",") ?: return ""
            if (parts.size != 2) return ""
            val lat = parts[0].trim().toDoubleOrNull() ?: return ""
            val lon = parts[1].trim().toDoubleOrNull() ?: return ""
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return ""
            return "%.5f,%.5f".format(java.util.Locale.US, lat, lon)
        }

        /** 3:15, or 1:02:03. */
        fun duration(seconds: Int): String {
            val h = seconds / 3600
            val m = (seconds / 60) % 60
            val s = seconds % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }
    }
}

/** Plenty Voice Recorder's own settings. */
class RecPrefs(context: Context) {
    private val p = context.getSharedPreferences("plenty_recorder", Context.MODE_PRIVATE)

    /** "high" (128 kbps, 44.1 kHz) or "standard" (64 kbps, 22 kHz: half the size). */
    var quality: String
        get() = p.getString("quality", "high") ?: "high"
        set(v) = p.edit().putString("quality", v).apply()

    var keepScreenOn: Boolean
        get() = p.getBoolean("screen_on", false)
        set(v) = p.edit().putBoolean("screen_on", v).apply()

    var speed: Float
        get() = p.getFloat("speed", 1f)
        set(v) = p.edit().putFloat("speed", v).apply()

    var filter: String
        get() = p.getString("filter", "all") ?: "all"
        set(v) = p.edit().putString("filter", v).apply()

    // ---------------------------------------------------------------- recording

    /** The format new recordings are made in ([RecFormat.id]): M4A unless changed. */
    var format: RecFormat
        get() = RecFormat.of(p.getString("format", null))
        set(v) = p.edit().putString("format", v.id).apply()

    var rate: Int
        get() = p.getInt("rate", RecFormat.DEFAULT_RATE).takeIf { it in RecFormat.RATES } ?: RecFormat.DEFAULT_RATE
        set(v) = p.edit().putInt("rate", v).apply()

    /** 1 (mono) or 2 (stereo). */
    var channels: Int
        get() = p.getInt("channels", 1).coerceIn(1, 2)
        set(v) = p.edit().putInt("channels", v).apply()

    /** What new recordings are made with, as set in Settings. */
    val spec get() = RecSpec(format, rate, channels, quality)

    /** Which microphone: [Mics.AUTO] or a kind ("builtin", "wired", "usb", "bluetooth"). */
    var mic: String
        get() = p.getString("mic", Mics.AUTO) ?: Mics.AUTO
        set(v) = p.edit().putString("mic", v).apply()

    var noiseReduction: Boolean
        get() = p.getBoolean("noise", false)
        set(v) = p.edit().putBoolean("noise", v).apply()

    var autoVolume: Boolean
        get() = p.getBoolean("agc", false)
        set(v) = p.edit().putBoolean("agc", v).apply()

    /** Save where each recording was made (off unless switched on). */
    var location: Boolean
        get() = p.getBoolean("location", false)
        set(v) = p.edit().putBoolean("location", v).apply()

    /** Start recording as soon as the recording screen opens, without its Record button. */
    var startStraightAway: Boolean
        get() = p.getBoolean("start_now", false)
        set(v) = p.edit().putBoolean("start_now", v).apply()

    // ---------------------------------------------------------------- transcription

    /** Transcription is on (it's offered the first time you record). */
    var transcription: Boolean
        get() = p.getBoolean("transcription", false)
        set(v) = p.edit().putBoolean("transcription", v).apply()

    /** Whether you've been asked about transcription yet. */
    var askedTranscription: Boolean
        get() = p.getBoolean("asked_transcription", false)
        set(v) = p.edit().putBoolean("asked_transcription", v).apply()

    /** Start transcribing as each recording starts (otherwise, with the Transcribe button while recording). */
    var transcribeOnStart: Boolean
        get() = p.getBoolean("transcribe_on_start", true)
        set(v) = p.edit().putBoolean("transcribe_on_start", v).apply()

    /** The model picked ([Models.Model.id]), or "" for the best one there. */
    var model: String
        get() = p.getString("model", "") ?: ""
        set(v) = p.edit().putString("model", v).apply()

    // ---------------------------------------------------------------- playing

    var skipSilence: Boolean
        get() = p.getBoolean("skip_silence", false)
        set(v) = p.edit().putBoolean("skip_silence", v).apply()
}
