package org.plentysoftware.recorder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Recording, in a service so it carries on with the screen off or in another app. AAC in an .m4a file, which any
 * player opens. While it records, a notification shows the time with Pause (or Carry on) and Save.
 *
 * It looks after itself: a phone call pauses it (Android gives the call the microphone, so it would only record
 * silence) and it carries on when the call ends; if another app takes the microphone it pauses and says so; it
 * won't start without room for it, and when the phone is nearly full, or the file reaches what the phone can hold,
 * it stops and saves what it has. If the app is closed in the middle, the next start keeps what still plays
 * ([RecStore.tidyFiles]).
 */
object Recorder {
    enum class State { IDLE, RECORDING, PAUSED }

    /** Why it paused by itself (null: it was you, or it isn't paused). */
    enum class Why { CALL, MIC_TAKEN }

    /** Why it couldn't start, or why it stopped and saved by itself. */
    enum class Problem { NO_ROOM, MIC_BUSY, FULL, FAILED }

    @Volatile var state = State.IDLE
        private set
    @Volatile var file: File? = null
        private set
    @Volatile var pausedFor: Why? = null
        private set

    /** The name typed on the recording screen (kept here, so turning the phone or leaving the screen keeps it). */
    @Volatile var name: String? = null

    /** What went wrong last (for the recording screen), cleared when it's read. */
    @Volatile var problem: Problem? = null

    private var recorder: MediaRecorder? = null
    private var startedAt = 0L
    private var before = 0L
    private var lastRoomCheck = 0L
    private var app: Context? = null

    /** You carried on during a "call" (some apps leave the phone in call mode): don't pause again until it ends. */
    private var callIgnored = false
    private var recordingCallback: Any? = null

    /** Loudness of the last half minute or so, 0..1, newest last, for the waveform. */
    val levels = ArrayList<Float>()
    private val listeners = ArrayList<() -> Unit>()
    private val handler = Handler(Looper.getMainLooper())

    /** Room left that a recording won't start without, and that stops one: about 10 and 3 minutes at high quality. */
    const val ROOM_TO_START = 10L * 1024 * 1024
    const val ROOM_TO_KEEP = 3L * 1024 * 1024

    fun onChange(l: () -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: () -> Unit) = synchronized(listeners) { listeners.remove(l) }
    private fun changed() = synchronized(listeners) { listeners.toList() }.forEach { it() }

    fun elapsed(): Long = before + if (state == State.RECORDING) SystemClock.elapsedRealtime() - startedAt else 0

    fun start(context: Context) {
        if (state != State.IDLE) return
        problem = null
        if (RecStore.get(context).dir.usableSpace < ROOM_TO_START) {
            problem = Problem.NO_ROOM
            changed()
            return
        }
        ContextCompat.startForegroundService(context, Intent(context, RecordService::class.java).setAction(RecordService.START))
    }

    fun pause(context: Context) = context.startService(Intent(context, RecordService::class.java).setAction(RecordService.PAUSE))
    fun resume(context: Context) = context.startService(Intent(context, RecordService::class.java).setAction(RecordService.RESUME))

    /** Stops and returns the file (null if nothing was recorded). The caller saves or discards it. */
    fun stop(context: Context): File? {
        val f = file
        val ok = stopRecorder()
        file = null
        name = null
        context.stopService(Intent(context, RecordService::class.java))
        // Android can say no to stopping after it stopped by itself (the size limit): keep the file if it plays
        return if (ok || (f != null && f.length() > 0 && (RecStore.durationOf(f) ?: 0) > 0)) f else { f?.delete(); null }
    }

    /**
     * Stops and saves the recording under the name typed (or the next "Recording 12"), and sends it to Plenty
     * Connect soon. Returns it, or null if it was too short to save.
     */
    fun save(context: Context): RecStore.Recording? {
        val seconds = (elapsed() / 1000).toInt()
        val typed = name
        val f = stop(context)
        if (f == null || !f.exists() || f.length() == 0L) {
            f?.delete()
            return null
        }
        val store = RecStore.get(context)
        val r = RecStore.Recording(
            name = RecStore.cleanName(typed).ifEmpty { store.nextName(context.getString(R.string.rec_recording_word)) },
            file = f.name, seconds = RecStore.durationOf(f) ?: seconds, made = System.currentTimeMillis() - seconds * 1000L, size = f.length(),
        )
        store.put(r)
        org.plentysoftware.connect.ConnectSync.soon(context)
        return r
    }

    internal fun begin(context: Context): Boolean {
        if (state != State.IDLE) return true // a second start (the screen turned while asking for the microphone)
        app = context.applicationContext
        val prefs = RecPrefs(context)
        val dir = RecStore.get(context).dir
        if (dir.usableSpace < ROOM_TO_START) {
            problem = Problem.NO_ROOM
            changed()
            return false
        }
        val f = File(dir, "rec-${System.currentTimeMillis()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            if (prefs.quality == "high") {
                r.setAudioEncodingBitRate(128_000)
                r.setAudioSamplingRate(44_100)
            } else {
                r.setAudioEncodingBitRate(64_000)
                r.setAudioSamplingRate(22_050)
            }
            r.setAudioChannels(1)
            r.setOutputFile(f.absolutePath)
            // never past what the phone can hold (or the 4 GB an .m4a can): it stops and saves first
            r.setMaxFileSize((dir.usableSpace - ROOM_TO_KEEP).coerceIn(ROOM_TO_KEEP, 3_900_000_000L))
            r.setOnInfoListener { _, what, _ ->
                // stop and save just before the limit (after it, Android has already stopped writing)
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_APPROACHING || what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) {
                    handler.post { stopBySelf(Problem.FULL) }
                }
            }
            r.setOnErrorListener { _, _, _ -> handler.post { stopBySelf(Problem.FAILED) } }
            r.prepare()
            r.start()
            recorder = r
            file = f
            before = 0
            startedAt = SystemClock.elapsedRealtime()
            pausedFor = null
            callIgnored = false
            levels.clear()
            state = State.RECORDING
            watchMicrophone(context)
            sample()
            changed()
            true
        } catch (_: Exception) {
            try { r.release() } catch (_: Exception) {}
            f.delete()
            problem = Problem.MIC_BUSY
            changed()
            false
        }
    }

    internal fun pauseNow(why: Why? = null) {
        if (state != State.RECORDING) return
        try {
            recorder?.pause()
            before += SystemClock.elapsedRealtime() - startedAt
            state = State.PAUSED
            pausedFor = why
        } catch (_: Exception) {
        }
        if (why == Why.CALL) waitForCallToEnd()
        changed()
        app?.let { RecordService.refresh(it) }
    }

    internal fun resumeNow() {
        if (state != State.PAUSED) return
        if (inCall()) callIgnored = true // you chose to carry on in a call
        try {
            recorder?.resume()
            startedAt = SystemClock.elapsedRealtime()
            state = State.RECORDING
            pausedFor = null
            sample()
        } catch (_: Exception) {
        }
        changed()
        app?.let { RecordService.refresh(it) }
    }

    /** It stopped by itself (the phone's full, or the recorder failed): what it has is saved, and you're told. */
    private fun stopBySelf(why: Problem) {
        val c = app ?: return
        if (state == State.IDLE) return
        val saved = save(c)
        problem = why
        RecordService.tellSaved(c, saved, why)
        changed()
    }

    private fun stopRecorder(): Boolean {
        val r = recorder ?: return false
        handler.removeCallbacksAndMessages(null)
        unwatchMicrophone()
        val ok = try {
            r.stop()
            true
        } catch (_: Exception) {
            false // stopped too soon: nothing usable was written
        }
        try { r.release() } catch (_: Exception) {}
        recorder = null
        state = State.IDLE
        pausedFor = null
        changed()
        return ok
    }

    private fun inCall(): Boolean {
        val mode = app?.getSystemService(AudioManager::class.java)?.mode ?: return false
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
    }

    /** Ten times a second: how loud it is, for the waveform. Every couple of seconds: a call, and the room left. */
    private fun sample() {
        handler.removeCallbacksAndMessages(null)
        handler.post(object : Runnable {
            override fun run() {
                if (state != State.RECORDING) return
                val amp = try { recorder?.maxAmplitude ?: 0 } catch (_: Exception) { 0 }
                val level = (Math.log10(1.0 + amp) / Math.log10(32768.0)).toFloat().coerceIn(0f, 1f)
                synchronized(levels) {
                    levels.add(level)
                    if (levels.size > 400) levels.removeAt(0)
                }
                val now = SystemClock.elapsedRealtime()
                if (now - lastRoomCheck > 2000) {
                    lastRoomCheck = now
                    val call = inCall()
                    if (!call) callIgnored = false
                    if (call && !callIgnored) {
                        pauseNow(Why.CALL)
                        return
                    }
                    val left = file?.parentFile?.usableSpace ?: Long.MAX_VALUE
                    if (left < ROOM_TO_KEEP) {
                        stopBySelf(Problem.FULL)
                        return
                    }
                }
                changed()
                handler.postDelayed(this, 100)
            }
        })
    }

    /** Paused for a call: carries on by itself once the call's over (you can carry on or save before then). */
    private fun waitForCallToEnd() {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (state != State.PAUSED || pausedFor != Why.CALL) return
                if (inCall()) handler.postDelayed(this, 1000) else resumeNow()
            }
        }, 1000)
    }

    /** Android 10 and later say when another app (a call, an assistant) takes the microphone from this one. */
    private fun watchMicrophone(context: Context) {
        if (Build.VERSION.SDK_INT < 29) return
        val am = context.getSystemService(AudioManager::class.java) ?: return
        val cb = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                if (state != State.RECORDING) return
                // this recording's own: silenced means Android gave the microphone to something else
                val mine = try { recorder?.activeRecordingConfiguration } catch (_: Exception) { null }
                if (mine?.isClientSilenced == true) handler.post { pauseNow(if (inCall()) Why.CALL else Why.MIC_TAKEN) }
            }
        }
        try {
            am.registerAudioRecordingCallback(cb, handler)
            recordingCallback = cb
        } catch (_: Exception) {
        }
    }

    private fun unwatchMicrophone() {
        if (Build.VERSION.SDK_INT < 29) return
        val cb = recordingCallback as? AudioManager.AudioRecordingCallback ?: return
        try {
            app?.getSystemService(AudioManager::class.java)?.unregisterAudioRecordingCallback(cb)
        } catch (_: Exception) {
        }
        recordingCallback = null
    }
}

class RecordService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> {
                ServiceCompat.startForeground(this, NOTE, note(this), if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
                if (!Recorder.begin(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            PAUSE -> Recorder.pauseNow()
            RESUME -> Recorder.resumeNow()
            SAVE -> {
                val r = Recorder.save(this)
                tellSaved(this, r, null)
                return START_NOT_STICKY
            }
            else -> if (Recorder.state == Recorder.State.IDLE) {
                // started again by Android after the app was closed: there's nothing to carry on with
                stopSelf()
                return START_NOT_STICKY
            }
        }
        refresh(this)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        // stopped by Android while recording (not by Save or Discard): keep what there is
        if (Recorder.state != Recorder.State.IDLE) {
            val r = Recorder.save(this)
            tellSaved(this, r, Recorder.Problem.FAILED)
        }
        super.onDestroy()
    }

    companion object {
        const val START = "start"
        const val PAUSE = "pause"
        const val RESUME = "resume"
        const val SAVE = "save"
        const val CHANNEL = "recording"
        const val NOTE = 8001
        const val SAVED_NOTE = 8002

        private fun channel(c: Context) {
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, c.getString(R.string.rec_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
            )
        }

        /** The recording's notification, shown again after a change (paused, carrying on). */
        fun refresh(c: Context) {
            if (Recorder.state == Recorder.State.IDLE) return
            try {
                c.getSystemService(NotificationManager::class.java).notify(NOTE, note(c))
            } catch (_: Exception) {
            }
        }

        internal fun note(c: Context): android.app.Notification {
            channel(c)
            val open = PendingIntent.getActivity(c, 0, Intent(c, RecordActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            fun action(a: String, req: Int) = PendingIntent.getService(c, req, Intent(c, RecordService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val paused = Recorder.state == Recorder.State.PAUSED
            val title = when {
                !paused -> R.string.rec_recording
                Recorder.pausedFor == Recorder.Why.CALL -> R.string.rec_paused_call
                Recorder.pausedFor == Recorder.Why.MIC_TAKEN -> R.string.rec_paused_mic
                else -> R.string.rec_paused
            }
            return NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(c.getString(title))
                .setUsesChronometer(!paused)
                .setWhen(System.currentTimeMillis() - Recorder.elapsed())
                .setShowWhen(!paused)
                .setOngoing(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(open)
                .addAction(0, c.getString(if (paused) R.string.rec_carry_on else R.string.rec_pause), action(if (paused) RESUME else PAUSE, 1))
                .addAction(0, c.getString(R.string.rec_save), action(SAVE, 2))
                .build()
        }

        /** After saving from the notification, or by itself: what was saved, and why if it stopped by itself. */
        fun tellSaved(c: Context, r: RecStore.Recording?, why: Recorder.Problem?) {
            channel(c)
            val text = when {
                r == null -> c.getString(R.string.rec_too_short)
                why == Recorder.Problem.FULL -> c.getString(R.string.rec_saved_full, r.name)
                why == Recorder.Problem.FAILED -> c.getString(R.string.rec_saved_stopped, r.name)
                else -> c.getString(R.string.rec_saved_named, r.name)
            }
            val open = PendingIntent.getActivity(c, 3, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            try {
                c.getSystemService(NotificationManager::class.java).notify(SAVED_NOTE, NotificationCompat.Builder(c, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setContentIntent(open)
                    .build())
            } catch (_: Exception) {
            }
        }
    }
}
