package org.plentysoftware.recorder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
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
 * player opens. While it records, a notification shows the time with Pause and Stop.
 */
object Recorder {
    enum class State { IDLE, RECORDING, PAUSED }

    @Volatile var state = State.IDLE
        private set
    @Volatile var file: File? = null
        private set
    private var recorder: MediaRecorder? = null
    private var startedAt = 0L
    private var before = 0L

    /** Loudness of the last half minute or so, 0..1, newest last, for the waveform. */
    val levels = ArrayList<Float>()
    private val listeners = ArrayList<() -> Unit>()
    private val handler = Handler(Looper.getMainLooper())

    fun onChange(l: () -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: () -> Unit) = synchronized(listeners) { listeners.remove(l) }
    private fun changed() = synchronized(listeners) { listeners.toList() }.forEach { it() }

    fun elapsed(): Long = before + if (state == State.RECORDING) SystemClock.elapsedRealtime() - startedAt else 0

    fun start(context: Context) {
        if (state != State.IDLE) return
        ContextCompat.startForegroundService(context, Intent(context, RecordService::class.java).setAction(RecordService.START))
    }

    fun pause(context: Context) = context.startService(Intent(context, RecordService::class.java).setAction(RecordService.PAUSE))
    fun resume(context: Context) = context.startService(Intent(context, RecordService::class.java).setAction(RecordService.RESUME))

    /** Stops and returns the file (null if nothing was recorded). The caller saves or discards it. */
    fun stop(context: Context): File? {
        val f = file
        val ok = stopRecorder()
        context.stopService(Intent(context, RecordService::class.java))
        return if (ok) f else { f?.delete(); null }
    }

    internal fun begin(context: Context): Boolean {
        val prefs = RecPrefs(context)
        val dir = RecStore.get(context).dir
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
            r.prepare()
            r.start()
            recorder = r
            file = f
            before = 0
            startedAt = SystemClock.elapsedRealtime()
            levels.clear()
            state = State.RECORDING
            sample()
            changed()
            true
        } catch (_: Exception) {
            try { r.release() } catch (_: Exception) {}
            f.delete()
            false
        }
    }

    internal fun pauseNow() {
        if (state != State.RECORDING) return
        try {
            recorder?.pause()
            before += SystemClock.elapsedRealtime() - startedAt
            state = State.PAUSED
        } catch (_: Exception) {
        }
        changed()
    }

    internal fun resumeNow() {
        if (state != State.PAUSED) return
        try {
            recorder?.resume()
            startedAt = SystemClock.elapsedRealtime()
            state = State.RECORDING
            sample()
        } catch (_: Exception) {
        }
        changed()
    }

    private fun stopRecorder(): Boolean {
        val r = recorder ?: return false
        handler.removeCallbacksAndMessages(null)
        val ok = try {
            r.stop()
            true
        } catch (_: Exception) {
            false // stopped too soon: nothing usable was written
        }
        try { r.release() } catch (_: Exception) {}
        recorder = null
        state = State.IDLE
        changed()
        return ok
    }

    /** Ten times a second: how loud it is, for the waveform. */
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
                changed()
                handler.postDelayed(this, 100)
            }
        })
    }
}

class RecordService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> {
                ServiceCompat.startForeground(this, NOTE, note(), if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
                if (!Recorder.begin(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            PAUSE -> Recorder.pauseNow()
            RESUME -> Recorder.resumeNow()
        }
        if (Recorder.state != Recorder.State.IDLE) getSystemService(NotificationManager::class.java).notify(NOTE, note())
        return START_NOT_STICKY
    }

    private fun note(): android.app.Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.rec_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        val open = PendingIntent.getActivity(this, 0, Intent(this, RecordActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun action(a: String, req: Int) = PendingIntent.getService(this, req, Intent(this, RecordService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val paused = Recorder.state == Recorder.State.PAUSED
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(if (paused) R.string.rec_paused else R.string.rec_recording))
            .setUsesChronometer(!paused)
            .setWhen(System.currentTimeMillis() - Recorder.elapsed())
            .setShowWhen(!paused)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .addAction(0, getString(if (paused) R.string.rec_carry_on else R.string.rec_pause), action(if (paused) RESUME else PAUSE, 1))
            .build()
    }

    companion object {
        const val START = "start"
        const val PAUSE = "pause"
        const val RESUME = "resume"
        const val CHANNEL = "recording"
        const val NOTE = 8001
    }
}
