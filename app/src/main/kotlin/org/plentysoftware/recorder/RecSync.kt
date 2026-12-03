package org.plentysoftware.recorder

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import org.plentysoftware.connect.Connect
import org.plentysoftware.connect.ConnectPull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.fossify.commons.helpers.ensureBackgroundThread
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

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
        // 0. after a reinstall or on a new phone: your own things back first (see Restore below)
        org.plentysoftware.connect.ConnectRestore.run(context, client, Restore(context))
        // 1. audio first, so each record can name its file. One that won't go (the server's full, say) doesn't hold
        // up the others or the rest of the sync: it's tried again next time, and the first problem is shown.
        var problem: Exception? = null
        store.allRaw().filter { it.dirty && !it.deleted && !it.local && it.owner.isEmpty() && it.hash.isEmpty() }.forEach { r ->
            val f = store.fileOf(r) ?: return@forEach
            if (f.length() > MAX_UPLOAD) return@forEach
            try {
                val answer = client.upload("/api/v1/files", f.readBytes(), "audio/mp4").jsonObject
                RecStore.safeHash(answer["hash"]?.jsonPrimitive?.contentOrNull).takeIf { it.isNotEmpty() }?.let { store.setHash(r.id, it) }
            } catch (e: org.plentysoftware.connect.ConnectClient.ConnectException) {
                if (e.code == "unreachable" || e.code == "not-joined") throw e // nothing else will go either
                if (problem == null) problem = e
            } catch (e: OutOfMemoryError) {
                if (problem == null) problem = IllegalStateException(context.getString(R.string.rec_too_big))
            }
        }
        // 2. the records. Not "last one wins": a clash with another phone's change (or a household member's, on
        // one shared with edit) comes back with the server's copy, the two are merged detail by detail (RecMerge),
        // and the merge goes up straight away.
        // ones kept on this phone only never go up (one that was up before is taken off the server)
        repeat(2) { pass ->
            store.allRaw().filter { it.dirty && (it.deleted || it.hash.isNotEmpty() || (it.local && it.rev > 0)) && !(it.local && it.rev == 0L) }.chunked(200).forEach { batch ->
                val sent = batch.map { r -> RecStore.data(r).toString() }
                val body = buildJsonObject {
                    // the second pass sends what was merged: on top of the server's copy, so it goes
                    put("lastWins", pass == 1)
                    put("changes", JsonArray(batch.mapIndexed { i, r ->
                        buildJsonObject {
                            put("c", RECORDINGS)
                            put("id", r.id)
                            put("base", r.rev)
                            if (r.owner.isEmpty()) put("share", r.share) // only the owner says who it's shared with
                            put("deleted", r.deleted || r.local)
                            if (!r.deleted && !r.local) put("data", Json.parseToJsonElement(sent[i]))
                        }
                    }))
                }
                val results = client.call("POST", "/api/v1/sync", body).jsonObject["results"]?.jsonArray ?: JsonArray(emptyList())
                results.forEachIndexed { i, e ->
                    val o = e.jsonObject
                    val r = batch.getOrNull(i) ?: return@forEachIndexed
                    val error = o["error"]?.jsonPrimitive?.contentOrNull
                    when {
                        o["ok"]?.jsonPrimitive?.booleanOrNull == true -> store.markSent(r.id, o["rev"]?.jsonPrimitive?.longOrNull ?: r.rev, r.hash, sent[i])
                        o["conflict"]?.jsonPrimitive?.booleanOrNull == true -> clash(store, r, o["current"] as? JsonObject, sent[i])
                        r.owner.isNotEmpty() -> {
                            store.refused(r.id)
                            ConnectPull(context, client, "recorder").reset()
                        }
                        // yours, but the server has that id as someone else's (you imported their export, or were
                        // sent it nearby): it goes up again as a new recording of your own
                        error == "taken" || error == "bad" -> store.rekey(r.id)
                    }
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
        problem?.let { throw it }
    }

    /** The server had a newer copy than this phone's change was made on: merge, or let a delete win. */
    private fun clash(store: RecStore, r: RecStore.Recording, current: JsonObject?, sent: String) {
        val rev = current?.get("rev")?.jsonPrimitive?.longOrNull ?: 0
        val goneThere = current == null || current["deleted"]?.jsonPrimitive?.booleanOrNull == true
        when {
            // deleted (or taken off the server) here: that goes, on top of whatever the server has
            r.deleted || r.local -> store.markRev(r.id, rev)
            // deleted on another phone while it was changed here: deleted it stays (the recycle bin there has it)
            goneThere && current != null -> store.fromServer(r.id, rev, true, null)
            // not on the server at all: sent again as new
            goneThere -> store.markRev(r.id, 0)
            else -> {
                val theirs = current!!["data"] as? JsonObject ?: return
                val base = try { r.base.takeIf { it.isNotEmpty() }?.let { Json.parseToJsonElement(it) as? JsonObject } } catch (_: Exception) { null }
                val merged = RecMerge.merge(base, Json.parseToJsonElement(sent) as JsonObject, theirs)
                store.merged(r.id, JSONObject(merged.toString()), rev, theirs.toString())
            }
        }
    }

    /**
     * Taking things back after a reinstall (ConnectRestore). Voice Recorder names each recording with an id of its
     * own (not the phone's device id), the same on every phone and every install, so a reinstall, the new app ID or a
     * new phone already gets every recording of yours back through the normal pull above, and nothing needs moving.
     * This only answers ConnectRestore's questions so it has nothing to do: every recording of this install's own
     * name is treated as here, and none is made again under another name (that would make a second copy).
     */
    private class Restore(private val context: Context) : org.plentysoftware.connect.ConnectRestore.App {
        override val collections = listOf(RECORDINGS)
        override fun isHere(change: ConnectPull.Change, localId: String) = true
        override fun restore(change: ConnectPull.Change): String? = null
    }

    /** A recording that's only on the server: its audio, fetched now. Call away from the main thread. */
    fun fetchAudio(context: Context, r: RecStore.Recording): Boolean {
        if (RecStore.safeHash(r.hash).isEmpty()) return false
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
