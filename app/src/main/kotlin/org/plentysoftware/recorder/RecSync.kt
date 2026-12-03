package org.plentysoftware.recorder

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import org.plentysoftware.connect.Connect
import org.plentysoftware.connect.ConnectPull
import org.plentysoftware.share.PlentyDataSource
import org.plentysoftware.share.PlentyExport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.fossify.commons.helpers.ensureBackgroundThread
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Your recordings on Plenty Connect: each one's audio goes up as a file, then its name and details. Recordings from
 * your other phones show here too, and their audio comes down the first time you play one. Each is private to you
 * unless you share it (with the household or some people, each able to edit or only view); ones shared with you
 * show here too. Ones kept on this phone only never go up.
 */
object RecSync {
    const val RECORDINGS = "recordings"
    /** The server takes files up to 50 MB (about 50 minutes at high quality). */
    const val MAX_UPLOAD = 48L * 1024 * 1024
    private const val EVERY = 60 * 1000L
    private val running = AtomicBoolean(false)

    fun maybeSync(context: Context, force: Boolean = false, done: ((String?) -> Unit)? = null) {
        val app = context.applicationContext
        val client = Connect.client(app)
        if (!client.isJoined || (!force && System.currentTimeMillis() - Connect.lastSync(app) < EVERY) || !running.compareAndSet(false, true)) {
            done?.invoke(null)
            return
        }
        ensureBackgroundThread {
            val problem = try {
                if (Connect.sends(app, RECORDINGS)) syncOnce(app)
                Connect.setLastSync(app, System.currentTimeMillis())
                null
            } catch (e: Exception) {
                e.message ?: e.javaClass.simpleName
            } finally {
                running.set(false)
            }
            Connect.setLastProblem(app, problem)
            done?.invoke(problem)
        }
    }

    private fun syncOnce(context: Context) {
        val client = Connect.client(context)
        val store = RecStore.get(context)
        // 1. audio first, so each record can name its file
        store.allRaw().filter { it.dirty && !it.deleted && !it.local && it.hash.isEmpty() }.forEach { r ->
            val f = store.fileOf(r) ?: return@forEach
            if (f.length() > MAX_UPLOAD) return@forEach
            val answer = client.upload("/api/v1/files", f.readBytes(), "audio/mp4").jsonObject
            answer["hash"]?.jsonPrimitive?.contentOrNull?.let { store.setHash(r.id, it) }
        }
        // 2. the records
        // ones kept on this phone only never go up (one that was up before is taken off the server)
        store.allRaw().filter { it.dirty && (it.deleted || it.hash.isNotEmpty() || (it.local && it.rev > 0)) && !(it.local && it.rev == 0L) }.chunked(200).forEach { batch ->
            val body = buildJsonObject {
                put("lastWins", true)
                put("changes", JsonArray(batch.map { r ->
                    buildJsonObject {
                        put("c", RECORDINGS)
                        put("id", r.id)
                        put("base", r.rev)
                        if (r.owner.isEmpty()) put("share", r.share) // only the owner says who it's shared with
                        put("deleted", r.deleted || r.local)
                        if (!r.deleted && !r.local) put("data", Json.parseToJsonElement(RecStore.data(r).toString()))
                    }
                }))
            }
            val results = client.call("POST", "/api/v1/sync", body).jsonObject["results"]?.jsonArray ?: JsonArray(emptyList())
            results.forEachIndexed { i, e ->
                val o = e.jsonObject
                val r = batch.getOrNull(i) ?: return@forEachIndexed
                if (o["ok"]?.jsonPrimitive?.booleanOrNull == true) store.markSent(r.id, o["rev"]?.jsonPrimitive?.longOrNull ?: r.rev, r.hash)
                else if (r.owner.isNotEmpty()) {
                    store.refused(r.id)
                    ConnectPull(context, client, "recorder").reset()
                }
            }
        }
        // 3. from your other phones, and the household's shared with you
        val me = client.personId
        // 0.1 skipped everyone else's: from the start once, so ones already shared with you come too
        val flags = context.getSharedPreferences("plenty_recorder_sync", Context.MODE_PRIVATE)
        if (!flags.getBoolean("pulled_v02", false)) {
            ConnectPull(context, client, "recorder").reset()
            flags.edit().putBoolean("pulled_v02", true).apply()
        }
        ConnectPull(context, client, "recorder").pull(listOf(RECORDINGS)) { changes ->
            changes.forEach { ch ->
                val owner = if (me == null || ch.owner == me) "" else ch.owner
                store.fromServer(ch.id, ch.rev, ch.deleted, ch.data?.let { JSONObject(it.toString()) }, owner, ch.share)
            }
        }
    }

    /** A recording that's only on the server: its audio, fetched now. Call away from the main thread. */
    fun fetchAudio(context: Context, r: RecStore.Recording): Boolean {
        if (r.hash.isEmpty()) return false
        val bytes = Connect.client(context).download("/api/v1/files/${r.hash}")
        RecStore.get(context).gotAudio(r.id, bytes)
        return true
    }

    fun forget(context: Context) {
        RecStore.get(context).forgetServer()
        ConnectPull(context, Connect.client(context), "recorder").reset()
    }
}

/** Playing a recording, one at a time, with speed and skipping. */
object Player {
    private var mp: MediaPlayer? = null
    var currentId: String? = null
        private set
    var loading = false
        private set
    private val listeners = ArrayList<() -> Unit>()
    private val handler = Handler(Looper.getMainLooper())

    fun onChange(l: () -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: () -> Unit) = synchronized(listeners) { listeners.remove(l) }
    private fun changed() = handler.post { synchronized(listeners) { listeners.toList() }.forEach { it() } }

    val playing get() = try { mp?.isPlaying == true } catch (_: Exception) { false }
    val position get() = try { mp?.currentPosition ?: 0 } catch (_: Exception) { 0 }
    val length get() = try { mp?.duration ?: 0 } catch (_: Exception) { 0 }

    fun toggle(context: Context, r: RecStore.Recording, problem: (String) -> Unit) {
        if (currentId == r.id && mp != null) {
            if (playing) mp?.pause() else mp?.start()
            changed()
            return
        }
        stop()
        currentId = r.id
        val store = RecStore.get(context)
        val file = store.fileOf(r)
        if (file != null) {
            start(context, file)
            return
        }
        // only on the server: fetch it first
        loading = true
        changed()
        ensureBackgroundThread {
            val ok = try {
                RecSync.fetchAudio(context, r)
            } catch (e: Exception) {
                handler.post { problem(e.message ?: context.getString(R.string.rec_cant_fetch)) }
                false
            }
            handler.post {
                loading = false
                val f = store.get(r.id)?.let { store.fileOf(it) }
                if (ok && f != null && currentId == r.id) start(context, f) else { currentId = null; changed() }
            }
        }
    }

    private fun start(context: Context, f: File) {
        try {
            mp = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                setDataSource(f.absolutePath)
                prepare()
                try { playbackParams = playbackParams.setSpeed(RecPrefs(context).speed) } catch (_: Exception) {}
                setOnCompletionListener { changed() }
                start()
            }
        } catch (_: Exception) {
            mp = null
            currentId = null
        }
        changed()
        tick()
    }

    private fun tick() {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (mp == null) return
                changed()
                handler.postDelayed(this, 250)
            }
        }, 250)
    }

    fun seekBy(ms: Int) {
        val p = mp ?: return
        p.seekTo((p.currentPosition + ms).coerceIn(0, p.duration))
        changed()
    }

    fun seekTo(ms: Int) {
        mp?.seekTo(ms)
        changed()
    }

    fun setSpeed(context: Context, speed: Float) {
        RecPrefs(context).speed = speed
        val p = mp ?: return
        val was = playing
        try {
            p.playbackParams = p.playbackParams.setSpeed(speed)
            if (!was) p.pause()
        } catch (_: Exception) {
        }
        changed()
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        try { mp?.stop() } catch (_: Exception) {}
        mp?.release()
        mp = null
        currentId = null
        loading = false
        changed()
    }
}

/** Move your data: every recording, with its name and details, in one .zip. */
object RecData : PlentyDataSource {
    override val appName = "Plenty Voice Recorder"
    override val kind = "recordings"

    override fun export(context: Context): PlentyExport {
        val store = RecStore.get(context)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            val list = JSONArray()
            store.all().forEach { r ->
                val f = store.fileOf(r) ?: return@forEach
                val name = "${r.id}.${r.ext}"
                z.putNextEntry(ZipEntry("recordings/$name"))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
                list.put(RecStore.data(r).put("id", r.id).put("audio", "recordings/$name"))
            }
            z.putNextEntry(ZipEntry("recordings.json"))
            z.write(JSONObject().put("app", "recorder").put("recordings", list).toString(2).toByteArray())
            z.closeEntry()
        }
        return PlentyExport("plenty-voice-recorder-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date()) + ".zip", "application/zip", out.toByteArray())
    }

    override fun import(context: Context, bytes: ByteArray, name: String?): String {
        val store = RecStore.get(context)
        val files = HashMap<String, ByteArray>()
        var listJson: String? = null
        ZipInputStream(bytes.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val data = z.readBytes()
                if (e.name == "recordings.json") listJson = String(data) else files[e.name] = data
            }
        }
        val list = listJson?.let { JSONObject(it).optJSONArray("recordings") } ?: throw IllegalArgumentException(context.getString(R.string.rec_not_backup))
        var added = 0
        val have = store.all().map { it.id }.toSet()
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            val id = o.optString("id")
            if (id.isEmpty() || id in have) continue
            val audio = files[o.optString("audio")] ?: continue
            val ext = o.optString("ext", "m4a")
            val fname = "$id.$ext"
            File(store.dir, fname).writeBytes(audio)
            store.put(RecStore.Recording(id = id, name = o.optString("name"), file = fname, ext = ext, seconds = o.optInt("seconds"),
                made = o.optLong("made"), size = audio.size.toLong(), starred = o.optBoolean("starred"), note = o.optString("note")))
            added++
        }
        RecSync.maybeSync(context, force = true)
        return context.getString(R.string.rec_imported, added)
    }
}

class RecApp : org.fossify.commons.FossifyApp() {
    override fun onCreate() {
        super.onCreate()
        org.plentysoftware.share.PlentyData.app = RecData
        // the recycle bin puts deleted recordings back, with their audio
        org.plentysoftware.bin.PlentyBin.restorers[RecStore.BIN] = { c, e -> RecStore.get(c).restoreFromBin(org.json.JSONObject(e.data)) }
        org.fossify.commons.helpers.ensureBackgroundThread { RecStore.get(this).tidyBin() }
        org.plentysoftware.connect.ConnectSync.register(this) { c, force, done -> RecSync.maybeSync(c, force, done) }
        org.plentysoftware.connect.Connect.onLeft = { c -> RecSync.forget(c) }
        org.plentysoftware.welcome.PlentyWelcome.connectKinds = listOf(RecSync.RECORDINGS to getString(R.string.rec_sync_kind))
    }
}
