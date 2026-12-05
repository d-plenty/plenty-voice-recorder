package org.plentysoftware.recorder

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player as M3
import androidx.media3.exoplayer.ExoPlayer
import org.fossify.commons.helpers.ensureBackgroundThread
import java.io.File

/**
 * Playing a recording, one at a time: speed, skipping back and forward, jumping to a moment, and skipping the
 * quiet bits (Media3, which plays every format the app records). Used from the main thread.
 */
object Player {
    private var exo: ExoPlayer? = null
    var currentId: String? = null
        private set
    var loading = false
        private set
    private val listeners = ArrayList<() -> Unit>()
    private val handler = Handler(Looper.getMainLooper())

    fun onChange(l: () -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: () -> Unit) = synchronized(listeners) { listeners.remove(l) }
    private fun changed() = handler.post { synchronized(listeners) { listeners.toList() }.forEach { it() } }

    val playing get() = exo?.isPlaying == true || (exo?.playWhenReady == true && exo?.playbackState == M3.STATE_BUFFERING)
    val position: Int get() = (exo?.currentPosition ?: 0L).toInt().coerceAtLeast(0)
    val length: Int get() = exo?.duration?.takeIf { it != C.TIME_UNSET }?.toInt() ?: 0

    private fun player(context: Context): ExoPlayer = exo ?: ExoPlayer.Builder(context.applicationContext).build().also { p ->
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
        p.setHandleAudioBecomingNoisy(true)
        p.addListener(object : M3.Listener {
            override fun onEvents(player: M3, events: M3.Events) {
                changed()
            }
        })
        exo = p
    }

    /** Plays or pauses [r], fetching it from your server first if it's only there. */
    fun toggle(context: Context, r: RecStore.Recording, problem: (String) -> Unit) {
        val p = exo
        if (currentId == r.id && p != null && !loading) {
            if (p.playbackState == M3.STATE_ENDED) p.seekTo(0)
            p.playWhenReady = !p.playWhenReady
            changed()
            return
        }
        open(context, r, 0, true, problem)
    }

    /** Opens [r] at [at] ms (playing if [play]). */
    fun open(context: Context, r: RecStore.Recording, at: Long, play: Boolean, problem: (String) -> Unit) {
        if (currentId == r.id && exo != null && !loading) {
            seekTo(at.toInt())
            if (play) exo?.playWhenReady = true
            return
        }
        stop()
        currentId = r.id
        val store = RecStore.get(context)
        val file = store.fileOf(r)
        if (file != null) {
            start(context, file, at, play)
            return
        }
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
                if (ok && f != null && currentId == r.id) start(context, f, at, play) else { currentId = null; changed() }
            }
        }
    }

    private fun start(context: Context, f: File, at: Long, play: Boolean) {
        val p = player(context)
        val prefs = RecPrefs(context)
        p.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(f)), at)
        p.playbackParameters = PlaybackParameters(prefs.speed)
        p.skipSilenceEnabled = prefs.skipSilence
        p.prepare()
        p.playWhenReady = play
        changed()
        tick()
    }

    private fun tick() {
        handler.removeCallbacksAndMessages(TICK)
        handler.postAtTime(object : Runnable {
            override fun run() {
                if (exo == null || currentId == null) return
                changed()
                handler.postAtTime(this, TICK, android.os.SystemClock.uptimeMillis() + 200)
            }
        }, TICK, android.os.SystemClock.uptimeMillis() + 200)
    }

    private val TICK = Any()

    fun seekBy(ms: Int) {
        val p = exo ?: return
        p.seekTo((p.currentPosition + ms).coerceIn(0, maxOf(0, p.duration)))
        changed()
    }

    fun seekTo(ms: Int) {
        exo?.seekTo(ms.toLong().coerceAtLeast(0))
        changed()
    }

    fun setSpeed(context: Context, speed: Float) {
        RecPrefs(context).speed = speed
        exo?.playbackParameters = PlaybackParameters(speed)
        changed()
    }

    fun setSkipSilence(context: Context, on: Boolean) {
        RecPrefs(context).skipSilence = on
        exo?.skipSilenceEnabled = on
        changed()
    }

    fun pause() {
        exo?.playWhenReady = false
        changed()
    }

    fun stop() {
        handler.removeCallbacksAndMessages(TICK)
        exo?.release()
        exo = null
        currentId = null
        loading = false
        changed()
    }
}
