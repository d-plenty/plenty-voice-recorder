package org.plentysoftware.recorder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Transcription, all on the phone: nothing is sent anywhere. Speech is cut into pieces at pauses (see
 * [SpeechChunker]); each piece waits in a queue on disk (so nothing's lost if the app is closed) and one worker reads
 * them in turn with the model in use. Lines for a recording still being made are held here and shown on the
 * recording screen; once it's saved they go into the recording.
 */
object Transcriber {
    private const val RATE = 16_000
    private val lock = Object()
    private var worker: Thread? = null
    @Volatile private var app: Context? = null
    /** Lines for recordings not saved yet. */
    private val live = HashMap<String, MutableList<Line>>()
    /** The model loaded, and which file it is. */
    private var handle = 0L
    private var handleFile: String? = null
    @Volatile var working: String? = null
        private set
    /** Why transcription can't go on (no model, or it can't run on this phone), shown until it can. */
    @Volatile var problem: String? = null
        private set
    private val listeners = ArrayList<() -> Unit>()
    fun onChange(l: () -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: () -> Unit) = synchronized(listeners) { listeners.remove(l) }
    private fun changed() = synchronized(listeners) { listeners.toList() }.forEach { it() }

    private fun dir(context: Context) = File(context.filesDir, "transcribe").apply { mkdirs() }

    /** Whether transcription can run: there's a model and the native code loads. */
    fun ready(context: Context) = Models.current(context) != null && Native.available(context)

    // ---------------------------------------------------------------- the queue

    private fun safeId(id: String) = id.replace(Regex("[^A-Za-z0-9-]"), "_").take(64)

    private class Job(val file: File, val id: String, val startMs: Long)

    private fun jobs(context: Context): List<Job> = dir(context).listFiles()?.filter { it.name.endsWith(".pcm") }?.sortedBy { it.name }?.mapNotNull { f ->
        val p = f.name.removeSuffix(".pcm").split("_")
        if (p.size != 3) null else Job(f, p[1], p[2].toLongOrNull() ?: 0L)
    } ?: emptyList()

    /** Pieces still to transcribe for a recording. */
    fun pending(context: Context, id: String): Int = jobs(context).count { it.id == safeId(id) } + if (working == safeId(id)) 1 else 0

    fun pendingAll(context: Context): Int = jobs(context).size + if (working != null) 1 else 0

    private var seq = 0L

    /** Adds a piece of a recording (16 kHz mono) to the queue. */
    fun add(context: Context, id: String, piece: SpeechChunker.Piece) {
        val n = synchronized(lock) { seq = maxOf(seq + 1, System.currentTimeMillis() * 1000); seq }
        val f = File(dir(context), "%019d_%s_%d.pcm".format(n, safeId(id), piece.startMs))
        val bb = ByteBuffer.allocate(piece.samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in piece.samples) bb.putShort((s * 32767f).toInt().coerceIn(-32768, 32767).toShort())
        val tmp = File(f.path + ".tmp")
        tmp.writeBytes(bb.array())
        tmp.renameTo(f)
        start(context)
    }

    /** Lines so far for a recording being made (not saved yet). */
    fun live(id: String): List<Line> = synchronized(lock) { live[id]?.toList() ?: emptyList() }

    /**
     * The recording was saved: [put] saves it (with the lines so far), and lines still to come go into it. Done
     * together, so none falls between the two.
     */
    fun attach(id: String, put: (List<Line>) -> Unit) {
        synchronized(lock) {
            put(live.remove(id) ?: emptyList())
        }
    }

    /** The recording was thrown away, or you stopped its transcription: its pieces go. */
    fun drop(context: Context, id: String) {
        synchronized(lock) {
            live.remove(id)
            jobs(context).filter { it.id == safeId(id) }.forEach { it.file.delete() }
            if (working == safeId(id)) handle.takeIf { it != 0L }?.let { Native.whisperCancel(it) }
        }
        changed()
    }

    /** The model was changed or deleted: it's loaded again for the next piece. */
    fun modelChanged() {
        synchronized(lock) {
            if (working != null && handle != 0L) Native.whisperCancel(handle)
            handleFile = null
        }
        problem = null
        changed()
    }

    // ---------------------------------------------------------------- an existing recording

    /**
     * Transcribes a whole recording (its transcript so far is replaced). Its sound is read and cut into pieces
     * first, away from the main thread.
     */
    fun transcribeFile(context: Context, r: RecStore.Recording, file: File) {
        val c = context.applicationContext
        drop(c, r.id)
        RecStore.get(c).setTranscript(r.id, emptyList())
        preparing.add(r.id)
        changed()
        ensureRunning(c)
        Thread {
            try {
                var rs: Resampler? = null
                val chunker = SpeechChunker()
                AudioFiles.decode(file) { pcm, count, rate, channels ->
                    val res = rs ?: Resampler(rate, channels).also { rs = it }
                    chunker.push(res.push(pcm, count)).forEach { add(c, r.id, it) }
                    r.id in preparing
                }
                chunker.flush()?.let { add(c, r.id, it) }
            } finally {
                preparing.remove(r.id)
                changed()
                start(c)
            }
        }.apply { priority = Thread.MIN_PRIORITY }.start()
    }

    private val preparing = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Whether a recording is being transcribed (being read, or pieces waiting). */
    fun busy(context: Context, id: String) = id in preparing || pending(context, id) > 0

    /** Stops transcribing a recording: what's done so far stays. */
    fun stop(context: Context, id: String) {
        preparing.remove(id)
        drop(context, id)
    }

    /** Stops everything waiting (Stop in the notification). Lines already done stay. */
    fun stopAll(context: Context) {
        preparing.clear()
        synchronized(lock) {
            jobs(context).forEach { it.file.delete() }
            if (working != null && handle != 0L) Native.whisperCancel(handle)
        }
        changed()
    }

    // ---------------------------------------------------------------- the worker

    /** Starts the worker (if it isn't going) and, when not recording, a notification that keeps it going. */
    fun start(context: Context) {
        app = context.applicationContext
        synchronized(lock) {
            if (worker?.isAlive == true) {
                lock.notifyAll()
                return
            }
            worker = Thread({ loop() }, "transcribe").apply {
                priority = Thread.MIN_PRIORITY + 1
                start()
            }
        }
        if (Recorder.state == Recorder.State.IDLE) ensureRunning(context)
    }

    /** The notification that keeps transcription going with the app closed (not needed while recording). */
    fun ensureRunning(context: Context) {
        try {
            ContextCompat.startForegroundService(context, Intent(context, TranscribeService::class.java))
        } catch (_: Exception) {
            // Android won't start it from the background just now: the worker carries on while the app is open
        }
    }

    private fun loop() {
        val c = app ?: return
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        val prompts = HashMap<String, String>()
        while (true) {
            var next: Job? = null
            synchronized(lock) {
                next = jobs(c).firstOrNull()
                if (next == null) {
                    // nothing to do: wait a little for more (while recording), then stop
                    lock.wait(15_000)
                    next = jobs(c).firstOrNull()
                }
                if (next == null) {
                    worker = null
                    freeModel()
                }
            }
            val job = next ?: run {
                changed()
                TranscribeService.stop(c)
                return
            }
            val model = Models.current(c)
            if (model == null || !Native.available(c)) {
                problem = c.getString(if (model == null) R.string.rec_transcribe_no_model else R.string.rec_native_missing)
                // keep the pieces: they're read once there's a model
                changed()
                synchronized(lock) { worker = null }
                TranscribeService.stop(c)
                return
            }
            problem = null
            val h = synchronized(lock) {
                if (handle == 0L || handleFile != model.file.path) {
                    freeModel()
                    handle = Native.whisperLoad(model.file.path)
                    handleFile = if (handle != 0L) model.file.path else null
                }
                handle
            }
            if (h == 0L) {
                problem = c.getString(R.string.rec_model_wont_load)
                changed()
                synchronized(lock) { worker = null }
                TranscribeService.stop(c)
                return
            }
            working = job.id
            changed()
            val bytes = try { job.file.readBytes() } catch (_: Exception) { ByteArray(0) }
            val sb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val samples = FloatArray(sb.remaining()) { sb.get(it) / 32768f }
            val ctx = if (model.quick) minOf(1500, (samples.size + 319) / 320 + 128) else 0
            val text = try {
                Native.whisperTranscribe(h, samples, Native.threads(), ctx, prompts[job.id])
            } catch (_: Throwable) {
                ""
            }
            val lines = text.lineSequence().mapNotNull { l ->
                val p = l.split("\t", limit = 3)
                if (p.size < 3) null else Line(job.startMs + (p[0].toLongOrNull() ?: 0), job.startMs + (p[1].toLongOrNull() ?: 0), p[2])
            }.toList()
            synchronized(lock) {
                // a piece of something dropped meanwhile isn't used
                if (job.file.exists()) {
                    job.file.delete()
                    if (lines.isNotEmpty()) {
                        val store = RecStore.get(c)
                        val r = store.allRaw().firstOrNull { safeId(it.id) == job.id && !it.deleted }
                        if (r != null) store.addLines(r.id, lines)
                        else Recorder.id?.takeIf { safeId(it) == job.id }?.let { id -> live.getOrPut(id) { ArrayList() }.addAll(Transcript.append(emptyList(), lines)) }
                        prompts[job.id] = Transcript.text(lines).takeLast(200)
                    }
                }
                working = null
            }
            if (jobs(c).none { it.id == job.id }) org.plentysoftware.connect.ConnectSync.soon(c)
            changed()
        }
    }

    private fun freeModel() {
        if (handle != 0L) Native.whisperFree(handle)
        handle = 0L
        handleFile = null
    }
}

/** Keeps transcription going after you leave the app, with a notification saying how far it's got. */
class TranscribeService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    private val changed = { refresh() }

    override fun onCreate() {
        super.onCreate()
        Transcriber.onChange(changed)
    }

    override fun onDestroy() {
        Transcriber.removeListener(changed)
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            Transcriber.stopAll(this)
            stopSelf()
            return START_NOT_STICKY
        }
        val type = when {
            Build.VERSION.SDK_INT >= 35 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            Build.VERSION.SDK_INT >= 29 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else -> 0
        }
        try {
            ServiceCompat.startForeground(this, NOTE, note(), type)
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        Transcriber.start(this)
        return START_NOT_STICKY
    }

    private var last = 0L

    private fun refresh() {
        val now = System.currentTimeMillis()
        if (now - last < 1000) return
        last = now
        try {
            getSystemService(NotificationManager::class.java).notify(NOTE, note())
        } catch (_: Exception) {
        }
    }

    private fun note(): android.app.Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.rec_transcribe_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        val left = Transcriber.pendingAll(this)
        val open = PendingIntent.getActivity(this, 5, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 6, Intent(this, TranscribeService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.rec_transcribing))
            .setContentText(resources.getQuantityString(R.plurals.rec_pieces_left, left, left))
            .setOngoing(true)
            .setSilent(true)
            .setProgress(0, 0, true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.rec_transcribe_stop), stop)
            .build()
    }

    companion object {
        const val CHANNEL = "transcribing"
        const val NOTE = 8003
        const val STOP = "stop"

        fun stop(c: Context) {
            try {
                c.stopService(Intent(c, TranscribeService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
