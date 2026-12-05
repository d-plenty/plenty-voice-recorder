package org.plentysoftware.recorder

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.util.UUID

/**
 * Recording, in a service so it carries on with the screen off or in another app. The sound comes from the
 * microphone you picked, at the rate and channels you picked, and goes straight into a file of the format you picked
 * (M4A, WAV, FLAC, MP3 or 3GP); a copy goes to transcription while that's on. While it records, a notification
 * shows the time with Pause (or Carry on), Mark and Save.
 *
 * It looks after itself: a phone call pauses it (Android gives the call the microphone, so it would only record
 * silence) and it carries on when the call ends; if another app takes the microphone it pauses and says so; it
 * won't start without room for it, and when the phone is nearly full, or the file reaches what its format can hold,
 * it stops and saves what it has. If the app is closed in the middle, a WAV, FLAC or MP3 keeps what was recorded
 * ([RecStore.tidyFiles]).
 */
object Recorder {
    enum class State { IDLE, RECORDING, PAUSED }

    /** Why it paused by itself (null: it was you, or it isn't paused). */
    enum class Why { CALL, MIC_TAKEN }

    /** Why it couldn't start, or why it stopped and saved by itself. */
    enum class Problem { NO_ROOM, MIC_BUSY, FULL, FAILED, NO_MP3 }

    @Volatile var state = State.IDLE
        private set
    @Volatile var file: File? = null
        private set
    @Volatile var pausedFor: Why? = null
        private set
    /** The recording's id (the same once it's saved), while recording. */
    @Volatile var id: String? = null
        private set
    /** What it's being recorded as (after any limits: a Bluetooth headset's 16 kHz, 3GP's mono). */
    @Volatile var spec = RecSpec()
        private set
    /** The microphone in use, in words ("Bluetooth headset"), or null for the phone's own. */
    @Volatile var micName: String? = null
        private set

    /** The name typed on the recording screen (kept here, so turning the phone or leaving the screen keeps it). */
    @Volatile var name: String? = null

    /** What went wrong last (for the recording screen), cleared when it's read. */
    @Volatile var problem: Problem? = null

    /** Moments you marked, in ms. */
    val markers = ArrayList<Long>()

    /** Whether what's being said is being transcribed right now (it can be turned on and off while recording). */
    @Volatile var transcribing = false
        private set

    /** Where it's being recorded ("lat,lon"), if location is on and the phone knows. */
    @Volatile private var place = ""

    /** What's wanted for the next recording (set by the recording screen before it starts). */
    @Volatile private var wanted = RecSpec()
    @Volatile private var wantTranscribe = false
    @Volatile private var wantMic = Mics.AUTO

    private var record: AudioRecord? = null
    private var writer: SoundWriter? = null
    private var thread: Thread? = null
    private val lock = Object()
    @Volatile private var running = false
    @Volatile private var framesWritten = 0L
    private var lastRoomCheck = 0L
    private var app: Context? = null
    private var effects = ArrayList<android.media.audiofx.AudioEffect>()
    private var usingCommDevice = false
    private var usingSco = false

    /** You carried on during a "call" (some apps leave the phone in call mode): don't pause again until it ends. */
    private var callIgnored = false
    private var recordingCallback: Any? = null

    /** Loudness of the last half minute or so, 0..1, newest last, for the waveform. */
    val levels = ArrayList<Float>()
    /** The whole recording's waveform, [AudioFiles.PEAKS_PER_SECOND] bars a second, kept with it when it's saved. */
    private var peaks = ByteArray(0)
    private var peakCount = 0
    private val listeners = ArrayList<() -> Unit>()
    private val handler = Handler(Looper.getMainLooper())

    /** Room left that a recording won't start without, and that stops one. */
    const val ROOM_TO_START = 10L * 1024 * 1024
    const val ROOM_TO_KEEP = 3L * 1024 * 1024
    /** The biggest file it makes (WAV and M4A can't go past 4 GB). */
    private const val MAX_FILE = 3_900_000_000L

    fun onChange(l: () -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: () -> Unit) = synchronized(listeners) { listeners.remove(l) }
    private fun changed() = synchronized(listeners) { listeners.toList() }.forEach { it() }
    private fun changedOnMain() = handler.post { changed() }

    fun elapsed(): Long = framesWritten * 1000 / maxOf(1, spec.rate)

    /** Room needed to start: at least three minutes of this format (WAV takes a lot). */
    private fun roomToStart(s: RecSpec) = maxOf(ROOM_TO_START, s.bytesPerMinute() * 3)
    private fun roomToKeep(s: RecSpec) = maxOf(ROOM_TO_KEEP, s.bytesPerMinute() / 2)

    /** Starts recording with [s] from [mic] (a [Mics] choice), transcribing it if [transcribe] (and there's a model). */
    fun start(context: Context, s: RecSpec, transcribe: Boolean, mic: String = RecPrefs(context).mic) {
        if (state != State.IDLE) return
        problem = null
        if (s.format.native && !Native.available(context)) {
            problem = Problem.NO_MP3
            changed()
            return
        }
        if (RecStore.get(context).dir.usableSpace < roomToStart(s)) {
            problem = Problem.NO_ROOM
            changed()
            return
        }
        wanted = s
        wantTranscribe = transcribe
        wantMic = mic
        ContextCompat.startForegroundService(context, Intent(context, RecordService::class.java).setAction(RecordService.START))
    }

    fun pause(context: Context) = context.startService(Intent(context, RecordService::class.java).setAction(RecordService.PAUSE))
    fun resume(context: Context) = context.startService(Intent(context, RecordService::class.java).setAction(RecordService.RESUME))

    /** Marks this moment (shown on the waveform when it's played, and in its details). */
    fun mark(): Long? {
        if (state == State.IDLE) return null
        val at = elapsed()
        synchronized(markers) { if (markers.none { Math.abs(it - at) < 500 }) markers.add(at) }
        changed()
        app?.let { RecordService.refresh(it) }
        return at
    }

    /** Turns transcription on or off while recording. */
    fun setTranscribing(context: Context, on: Boolean) {
        if (on && !Transcriber.ready(context)) return
        synchronized(lock) {
            if (on == transcribing) return
            // what's been said so far is transcribed; the time it's off is counted but not transcribed
            if (!on) chunker?.flush()?.let { p -> id?.let { Transcriber.add(context, it, p) } }
            transcribing = on
        }
        changed()
    }

    /** Stops and returns the file (null if nothing was recorded). The caller saves or discards it. */
    fun stop(context: Context): File? {
        val f = file
        val ok = stopRecorder()
        file = null
        name = null
        context.stopService(Intent(context, RecordService::class.java))
        return if (ok && f != null && f.length() > 0) f else { f?.delete(); null }
    }

    /** Throws the recording away (and its transcript). */
    fun discard(context: Context) {
        val rid = id
        stop(context)?.delete()
        rid?.let { Transcriber.drop(context, it) }
        id = null
        synchronized(markers) { markers.clear() }
    }

    /**
     * Stops and saves the recording under the name typed (or the next "Recording 12"), with its markers, details and
     * transcript so far (more comes as transcription catches up), and sends it to Plenty Connect soon. Returns it,
     * or null if it was too short to save.
     */
    fun save(context: Context): RecStore.Recording? {
        val seconds = (elapsed() / 1000).toInt()
        val typed = name
        val rid = id ?: UUID.randomUUID().toString()
        val made = spec
        val marks = synchronized(markers) { markers.sorted() }
        val where = place
        val mic = micName
        // what's waiting goes to transcription before the recording's closed
        synchronized(lock) {
            if (transcribing) chunker?.flush()?.let { Transcriber.add(context, rid, it) }
            transcribing = false
        }
        val bars = peaks.copyOf(peakCount)
        val f = stop(context)
        id = null
        synchronized(markers) { markers.clear() }
        if (f == null || !f.exists() || f.length() == 0L || seconds < 1 && (RecStore.durationOf(f) ?: 0) < 1) {
            f?.delete()
            Transcriber.drop(context, rid)
            return null
        }
        val store = RecStore.get(context)
        AudioFiles.savePeaks(context, rid, bars, bars.size)
        var saved: RecStore.Recording? = null
        Transcriber.attach(rid) { lines ->
            val r = RecStore.Recording(
                id = rid,
                name = RecStore.cleanName(typed).ifEmpty { store.nextName(context.getString(R.string.rec_recording_word)) },
                file = f.name, ext = made.format.ext, seconds = RecStore.durationOf(f) ?: seconds,
                made = System.currentTimeMillis() - seconds * 1000L, size = f.length(),
                transcript = lines, markers = marks, format = made.format.id, rate = made.rate, channels = made.channels,
                bitrate = if (made.format == RecFormat.WAV || made.format == RecFormat.FLAC) 0 else made.bitrate(),
                author = org.plentysoftware.connect.Connect.client(context).let { c -> c.personId?.let { me -> c.people.toMap()[me] } ?: "" },
                device = listOfNotNull(Build.MODEL.takeIf { it.isNotBlank() }, mic).joinToString(" · "),
                place = where,
            )
            store.put(r)
            saved = r
        }
        // anything still waiting is transcribed with the app closed
        if (Transcriber.pending(context, rid) > 0) Transcriber.start(context)
        org.plentysoftware.connect.ConnectSync.soon(context)
        return saved
    }

    private var chunker: SpeechChunker? = null
    private var resampler: Resampler? = null

    @SuppressLint("MissingPermission")
    internal fun begin(context: Context): Boolean {
        if (state != State.IDLE) return true // a second start (the screen turned while asking for the microphone)
        app = context.applicationContext
        val prefs = RecPrefs(context)
        val dir = RecStore.get(context).dir
        val am = context.getSystemService(AudioManager::class.java)

        // the microphone
        val device = Mics.find(context, wantMic)
        usingSco = false
        usingCommDevice = false
        micName = device?.let { Mics.label(context, it) }
        var max = 48_000
        var maxCh = 2
        if (device != null && Mics.isBluetooth(device)) {
            // a Bluetooth headset's microphone works like a call: 16 kHz mono at most
            max = 16_000
            maxCh = 1
            if (Build.VERSION.SDK_INT >= 31) {
                try { usingCommDevice = am.setCommunicationDevice(device) } catch (_: Exception) {}
            } else {
                try {
                    @Suppress("DEPRECATION") am.startBluetoothSco()
                    @Suppress("DEPRECATION") am.isBluetoothScoOn = true
                    usingSco = true
                } catch (_: Exception) {}
            }
        }
        val s0 = wanted.effective(max, maxCh)
        if (dir.usableSpace < roomToStart(s0)) {
            problem = Problem.NO_ROOM
            releaseMic(am)
            changed()
            return false
        }
        // the AudioRecord: what was asked for, or the nearest the phone does
        val source = if (device != null && Mics.isBluetooth(device)) MediaRecorder.AudioSource.VOICE_COMMUNICATION else MediaRecorder.AudioSource.MIC
        var s = s0
        var r: AudioRecord? = null
        val tries = listOf(s0, s0.copy(channels = 1), s0.copy(rate = 48_000).effective(max, maxCh), s0.copy(rate = 44_100, channels = 1), s0.copy(rate = 16_000, channels = 1))
            .map { if (s0.format == RecFormat.THREE_GP) it.copy(format = RecFormat.THREE_GP) else it }.distinct()
        for (t in tries) {
            r = makeRecord(source, t)
            if (r != null) { s = t; break }
        }
        if (r == null) {
            problem = Problem.MIC_BUSY
            releaseMic(am)
            changed()
            return false
        }
        device?.let { try { r.setPreferredDevice(it) } catch (_: Exception) {} }
        // noise reduction and steady volume, if the phone has them and they're on
        effects.clear()
        if (prefs.noiseReduction && NoiseSuppressor.isAvailable()) NoiseSuppressor.create(r.audioSessionId)?.let { it.setEnabled(true); effects.add(it) }
        if (prefs.autoVolume && AutomaticGainControl.isAvailable()) AutomaticGainControl.create(r.audioSessionId)?.let { it.setEnabled(true); effects.add(it) }

        val rid = UUID.randomUUID().toString()
        val f = File(dir, "rec-${System.currentTimeMillis()}.${s.format.ext}")
        val w = try {
            SoundWriters.open(context, f, s)
        } catch (_: Exception) {
            r.release()
            releaseEffects()
            releaseMic(am)
            f.delete()
            problem = if (s.format.native) Problem.NO_MP3 else Problem.FAILED
            changed()
            return false
        }
        try {
            r.startRecording()
            if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw IllegalStateException("busy")
        } catch (_: Exception) {
            r.release()
            w.abandon()
            f.delete()
            releaseEffects()
            releaseMic(am)
            problem = Problem.MIC_BUSY
            changed()
            return false
        }
        record = r
        writer = w
        file = f
        spec = s
        id = rid
        framesWritten = 0
        pausedFor = null
        callIgnored = false
        place = ""
        synchronized(markers) { markers.clear() }
        synchronized(levels) { levels.clear() }
        peaks = ByteArray(AudioFiles.PEAKS_PER_SECOND * 600)
        peakCount = 0
        resampler = Resampler(s.rate, s.channels)
        chunker = SpeechChunker()
        transcribing = wantTranscribe && Transcriber.ready(context)
        state = State.RECORDING
        running = true
        thread = Thread({ pump(context.applicationContext, r, w, s) }, "recording").apply { priority = Thread.MAX_PRIORITY; start() }
        if (prefs.location) Places.find(context) { p -> place = p }
        watchMicrophone(context, r)
        sample()
        changed()
        RecordTile.refresh(context)
        return true
    }

    private fun makeRecord(source: Int, s: RecSpec): AudioRecord? {
        val ch = if (s.channels == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val min = AudioRecord.getMinBufferSize(s.rate, ch, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return null
        return try {
            @SuppressLint("MissingPermission")
            val r = AudioRecord(source, s.rate, ch, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 4, s.rate * s.channels * 2 / 2))
            if (r.state == AudioRecord.STATE_INITIALIZED) r else { r.release(); null }
        } catch (_: Exception) {
            null
        }
    }

    /** Reads the microphone and writes the file, until stopped. Paused: waits (the microphone is let go). */
    private fun pump(context: Context, r: AudioRecord, w: SoundWriter, s: RecSpec) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        // a twentieth of a second at a time: the waveform's bars
        val per = s.rate / AudioFiles.PEAKS_PER_SECOND * s.channels
        val buf = ShortArray(per)
        var levelTick = 0
        while (running) {
            if (state == State.PAUSED) {
                synchronized(lock) { if (running && state == State.PAUSED) lock.wait(500) }
                continue
            }
            val n = try { r.read(buf, 0, buf.size) } catch (_: Exception) { -1 }
            if (n <= 0) {
                if (state == State.RECORDING && running && n < 0 && n != AudioRecord.ERROR_INVALID_OPERATION) {
                    handler.post { stopBySelf(Problem.FAILED) }
                    return
                }
                try { Thread.sleep(10) } catch (_: InterruptedException) {}
                continue
            }
            if (state != State.RECORDING) continue
            try {
                w.write(buf, n)
            } catch (_: Exception) {
                handler.post { stopBySelf(Problem.FULL) }
                return
            }
            framesWritten += n / s.channels
            var m = 0
            for (i in 0 until n) m = maxOf(m, Math.abs(buf[i].toInt()))
            val lv = AudioFiles.level(m)
            if (peakCount == peaks.size) peaks = peaks.copyOf(peaks.size * 2)
            peaks[peakCount++] = lv.toByte()
            if (++levelTick % 2 == 0) synchronized(levels) {
                levels.add(lv / 255f)
                if (levels.size > 400) levels.removeAt(0)
            }
            // 16 kHz for transcription (always worked out, so the times stay right when it's turned on part way)
            val out16 = resampler?.push(buf, n) ?: FloatArray(0)
            val pieces = synchronized(lock) {
                val c = chunker
                when {
                    c == null -> null
                    transcribing -> c.push(out16)
                    else -> listOfNotNull(c.skip(out16.size.toLong()))
                }
            }
            val rid = id
            if (rid != null) pieces?.forEach { Transcriber.add(context, rid, it) }
            if (w.bytes > MAX_FILE) {
                handler.post { stopBySelf(Problem.FULL) }
                return
            }
        }
    }

    internal fun pauseNow(why: Why? = null) {
        if (state != State.RECORDING) return
        try {
            // the microphone is let go while paused (the dot in the corner goes)
            record?.stop()
        } catch (_: Exception) {
        }
        state = State.PAUSED
        pausedFor = why
        if (why == Why.CALL) waitForCallToEnd()
        changed()
        app?.let { RecordService.refresh(it) }
    }

    internal fun resumeNow() {
        if (state != State.PAUSED) return
        if (inCall()) callIgnored = true // you chose to carry on in a call
        try {
            record?.startRecording()
            state = State.RECORDING
            pausedFor = null
            synchronized(lock) { lock.notifyAll() }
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
        val r = record ?: return false
        handler.removeCallbacksAndMessages(null)
        unwatchMicrophone()
        running = false
        synchronized(lock) { lock.notifyAll() }
        try { r.stop() } catch (_: Exception) {}
        if (Thread.currentThread() != thread) try { thread?.join(3000) } catch (_: InterruptedException) {}
        thread = null
        r.release()
        record = null
        releaseEffects()
        app?.getSystemService(AudioManager::class.java)?.let { releaseMic(it) }
        val ok = try {
            writer?.finish()
            framesWritten > 0
        } catch (_: Exception) {
            false
        }
        writer = null
        state = State.IDLE
        pausedFor = null
        transcribing = false
        changed()
        app?.let { RecordTile.refresh(it) }
        return ok
    }

    private fun releaseEffects() {
        effects.forEach { try { it.release() } catch (_: Exception) {} }
        effects.clear()
    }

    private fun releaseMic(am: AudioManager) {
        if (usingCommDevice && Build.VERSION.SDK_INT >= 31) try { am.clearCommunicationDevice() } catch (_: Exception) {}
        if (usingSco) try {
            @Suppress("DEPRECATION") am.isBluetoothScoOn = false
            @Suppress("DEPRECATION") am.stopBluetoothSco()
        } catch (_: Exception) {}
        usingCommDevice = false
        usingSco = false
    }

    private fun inCall(): Boolean {
        val mode = app?.getSystemService(AudioManager::class.java)?.mode ?: return false
        // a Bluetooth headset puts the phone in "communication" mode for this recording itself: only a real call counts
        if (usingCommDevice || usingSco) return mode == AudioManager.MODE_IN_CALL
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
    }

    /** Ten times a second: the screen's time and waveform. Every couple of seconds: a call, and the room left. */
    private fun sample() {
        handler.removeCallbacksAndMessages(null)
        handler.post(object : Runnable {
            override fun run() {
                if (state != State.RECORDING) return
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - lastRoomCheck > 2000) {
                    lastRoomCheck = now
                    val call = inCall()
                    if (!call) callIgnored = false
                    if (call && !callIgnored) {
                        pauseNow(Why.CALL)
                        return
                    }
                    val left = file?.parentFile?.usableSpace ?: Long.MAX_VALUE
                    if (left < roomToKeep(spec)) {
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
    private fun watchMicrophone(context: Context, r: AudioRecord) {
        if (Build.VERSION.SDK_INT < 29) return
        val am = context.getSystemService(AudioManager::class.java) ?: return
        val cb = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                if (state != State.RECORDING) return
                // this recording's own: silenced means Android gave the microphone to something else
                val mine = try { r.activeRecordingConfiguration } catch (_: Exception) { null }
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

/** The microphones you can record from: the phone's own, a wired or USB one, or a Bluetooth headset's. */
object Mics {
    const val AUTO = "auto"

    /** The kinds offered: "auto" (the phone picks), and each kind plugged in or connected now. */
    fun choices(context: Context): List<Pair<String, String>> {
        val out = arrayListOf(AUTO to context.getString(R.string.rec_mic_auto))
        inputs(context).map { kind(it) }.distinct().filter { it != null }.forEach { k ->
            out.add(k!! to labelFor(context, k))
        }
        return out
    }

    private fun inputs(context: Context): List<AudioDeviceInfo> = try {
        context.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_INPUTS).toList()
    } catch (_: Exception) {
        emptyList()
    }

    fun kind(d: AudioDeviceInfo): String? = when (d.type) {
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> "builtin"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "wired"
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "usb"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "bluetooth"
        else -> if (Build.VERSION.SDK_INT >= 31 && d.type == AudioDeviceInfo.TYPE_BLE_HEADSET) "bluetooth" else null
    }

    fun isBluetooth(d: AudioDeviceInfo) = kind(d) == "bluetooth"

    /** The device for a choice, or null (the phone picks: "auto", or it isn't connected any more). */
    fun find(context: Context, choice: String): AudioDeviceInfo? {
        if (choice == AUTO) return null
        return inputs(context).firstOrNull { kind(it) == choice }
    }

    fun label(context: Context, d: AudioDeviceInfo): String = labelFor(context, kind(d) ?: AUTO)

    fun labelFor(context: Context, kind: String): String = context.getString(when (kind) {
        "builtin" -> R.string.rec_mic_builtin
        "wired" -> R.string.rec_mic_wired
        "usb" -> R.string.rec_mic_usb
        "bluetooth" -> R.string.rec_mic_bluetooth
        else -> R.string.rec_mic_auto
    })
}

/** Where the phone is, once, for a recording (only with location switched on, and allowed). Nothing is sent anywhere. */
object Places {
    @SuppressLint("MissingPermission")
    fun find(context: Context, got: (String) -> Unit) {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return
        val lm = context.getSystemService(android.location.LocationManager::class.java) ?: return
        fun use(l: android.location.Location?) {
            if (l != null) got(RecStore.safePlace("${l.latitude},${l.longitude}"))
        }
        try {
            val providers = lm.getProviders(true)
            // what the phone knows already (instant), then a fresh fix if it comes
            providers.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }?.takeIf { System.currentTimeMillis() - it.time < 10 * 60_000 }?.let { use(it) }
            val provider = when {
                Build.VERSION.SDK_INT >= 31 && android.location.LocationManager.FUSED_PROVIDER in providers -> android.location.LocationManager.FUSED_PROVIDER
                android.location.LocationManager.NETWORK_PROVIDER in providers -> android.location.LocationManager.NETWORK_PROVIDER
                fine && android.location.LocationManager.GPS_PROVIDER in providers -> android.location.LocationManager.GPS_PROVIDER
                else -> return
            }
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(context)) { use(it) }
            } else {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, { l -> use(l) }, Looper.getMainLooper())
            }
        } catch (_: Exception) {
        }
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
            MARK -> Recorder.mark()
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
        const val MARK = "mark"
        const val SAVE = "save"
        const val CHANNEL = "recording"
        const val NOTE = 8001
        const val SAVED_NOTE = 8002

        private fun channel(c: Context) {
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, c.getString(R.string.rec_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
            )
        }

        /** The recording's notification, shown again after a change (paused, carrying on, a mark). */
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
            val marks = synchronized(Recorder.markers) { Recorder.markers.size }
            val text = listOfNotNull(
                Recorder.spec.describe(c.getString(R.string.rec_mono), c.getString(R.string.rec_stereo)),
                if (marks > 0) c.resources.getQuantityString(R.plurals.rec_marks, marks, marks) else null,
                if (Recorder.transcribing) c.getString(R.string.rec_transcribing_short) else null,
            ).joinToString(" · ")
            return NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(c.getString(title))
                .setContentText(text)
                .setUsesChronometer(!paused)
                .setWhen(System.currentTimeMillis() - Recorder.elapsed())
                .setShowWhen(!paused)
                .setOngoing(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(open)
                .addAction(0, c.getString(if (paused) R.string.rec_carry_on else R.string.rec_pause), action(if (paused) RESUME else PAUSE, 1))
                .addAction(0, c.getString(R.string.rec_mark), action(MARK, 4))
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
