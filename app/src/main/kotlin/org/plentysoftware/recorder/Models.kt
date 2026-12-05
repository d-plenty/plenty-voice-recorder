package org.plentysoftware.recorder

import android.content.Context
import android.net.Uri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Transcription models: FUTO's English models (OpenAI's Whisper, fine-tuned by FUTO to read short pieces quickly),
 * downloaded from FUTO's site in one tap, or any whisper.cpp model file you import. None comes with the app. They're
 * kept in the app's own storage; one is in use at a time.
 */
object Models {
    class Known(val id: String, val name: String, val url: String, val bytes: Long, val sha256: String, val about: Int)

    /** FUTO's English models, as published at keyboard.futo.org (sizes and SHA-256 checked by the Native CI check). */
    val KNOWN = listOf(
        Known("english-39", "English-39", "https://keyboard.futo.org/voice-input-english-39.bin", 43_550_795,
            "4b5480aa1b14a7efc5b578ef176510970a898049671c3cd237285b3e3f6bfbfc", R.string.rec_model_39_about),
        Known("english-74", "English-74", "https://keyboard.futo.org/voice-input-english-74.bin", 81_781_811,
            "e9b4b7b81b8a28769e8aa9962aa39bb9f21b622cf6a63982e93f065ed5caf1c8", R.string.rec_model_74_about),
        Known("english-244", "English-244", "https://keyboard.futo.org/voice-input-english-244.bin", 264_477_561,
            "58fbe949992dafed917590d58bc12ca577b08b9957f0b3e0d7ee71b64bed3aa8", R.string.rec_model_244_about),
    )
    const val RECOMMENDED = "english-74"
    const val FUTO_PAGE = "https://keyboard.futo.tech/voice-input-models"

    /** A whisper.cpp model file starts with "lmgg" (ggml, little-endian). */
    private val MAGIC = byteArrayOf(0x6c, 0x6d, 0x67, 0x67)
    private const val MAX_IMPORT = 3L * 1024 * 1024 * 1024
    private val IMPORTED = Regex("^imported-[0-9]{13}\\.bin$")

    fun dir(context: Context) = File(context.filesDir, "models").apply { mkdirs() }

    /** A model on this phone: a known one, or one you imported (named as its file was). */
    class Model(val id: String, val name: String, val file: File, val known: Known?) {
        /** FUTO's models read only as much sound as there is (much quicker); others read 30 seconds at a time. */
        val quick get() = known != null
    }

    fun installed(context: Context): List<Model> {
        val d = dir(context)
        val names = names(context)
        val out = ArrayList<Model>()
        KNOWN.forEach { k -> File(d, "${k.id}.bin").takeIf { it.isFile && it.length() == k.bytes }?.let { out.add(Model(k.id, k.name, it, k)) } }
        d.listFiles()?.filter { IMPORTED.matches(it.name) }?.sortedBy { it.name }?.forEach { f ->
            val id = f.name.removeSuffix(".bin")
            out.add(Model(id, names.getString(id, null) ?: "Imported model", f, null))
        }
        return out
    }

    private fun names(context: Context) = context.getSharedPreferences("plenty_recorder_models", Context.MODE_PRIVATE)

    /** The model in use: the one picked, or the best one on the phone, or null if there's none. */
    fun current(context: Context): Model? {
        val all = installed(context)
        val picked = RecPrefs(context).model
        return all.firstOrNull { it.id == picked } ?: all.firstOrNull { it.id == RECOMMENDED } ?: all.firstOrNull()
    }

    fun use(context: Context, id: String) {
        RecPrefs(context).model = id
        Transcriber.modelChanged()
    }

    fun delete(context: Context, m: Model) {
        Transcriber.modelChanged()
        m.file.delete()
        names(context).edit().remove(m.id).apply()
        if (RecPrefs(context).model == m.id) RecPrefs(context).model = ""
    }

    fun isInstalled(context: Context, k: Known) = File(dir(context), "${k.id}.bin").let { it.isFile && it.length() == k.bytes }

    // ---------------------------------------------------------------- downloading

    @Volatile var downloading: String? = null
        private set
    @Volatile var progress = 0f
        private set
    @Volatile private var stop = false
    private val listeners = ArrayList<() -> Unit>()
    fun onChange(l: () -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: () -> Unit) = synchronized(listeners) { listeners.remove(l) }
    private fun changed() = synchronized(listeners) { listeners.toList() }.forEach { it() }

    fun cancelDownload() {
        stop = true
    }

    /**
     * Downloads one of FUTO's models straight from FUTO (nothing else is sent: no account, no details of you), checks
     * it's exactly the file published, and starts using it. Carries on from where it stopped if it's tried again.
     * Call away from the main thread; returns an error message, or null when it's done.
     */
    fun download(context: Context, k: Known): String? {
        if (downloading != null) return context.getString(R.string.rec_model_busy)
        val d = dir(context)
        if (d.usableSpace < k.bytes + 50L * 1024 * 1024) return context.getString(R.string.rec_model_no_room, size(context, k.bytes))
        downloading = k.id
        progress = 0f
        stop = false
        changed()
        val part = File(d, "${k.id}.bin.part")
        try {
            if (part.length() > k.bytes) part.delete()
            var tries = 0
            while (part.length() < k.bytes) {
                if (stop) return context.getString(R.string.rec_model_stopped)
                try {
                    fetch(k, part)
                    tries = 0
                } catch (e: java.io.IOException) {
                    if (stop) return context.getString(R.string.rec_model_stopped)
                    if (++tries >= 4) return context.getString(R.string.rec_model_failed)
                    Thread.sleep(2000L * tries)
                }
            }
            if (sha256(part) != k.sha256) {
                part.delete()
                return context.getString(R.string.rec_model_damaged)
            }
            val dest = File(d, "${k.id}.bin")
            if (!part.renameTo(dest)) return context.getString(R.string.rec_model_failed)
            use(context, k.id)
            return null
        } finally {
            downloading = null
            changed()
        }
    }

    private fun fetch(k: Known, part: File) {
        val have = part.length()
        val c = URL(k.url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "PlentyVoiceRecorder")
        if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
        try {
            val code = c.responseCode
            val append = code == 206
            if (code != 200 && code != 206) throw java.io.IOException("HTTP $code")
            if (!append && have > 0) part.delete() // the server sent all of it again
            java.io.FileOutputStream(part, append).use { out ->
                c.inputStream.use { input ->
                    val buf = ByteArray(256 * 1024)
                    var got = part.length()
                    var lastTell = 0L
                    while (true) {
                        if (stop) return
                        val n = input.read(buf)
                        if (n < 0) break
                        if (got + n > k.bytes) throw java.io.IOException("too big")
                        out.write(buf, 0, n)
                        got += n
                        val now = System.nanoTime()
                        if (now - lastTell > 250_000_000L) {
                            lastTell = now
                            progress = got.toFloat() / k.bytes
                            changed()
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    // ---------------------------------------------------------------- importing

    /**
     * Imports a whisper.cpp model file (.bin) you got elsewhere. It's checked to be one (and that it loads) before
     * it's kept. Call away from the main thread; returns an error message, or null.
     */
    fun import(context: Context, uri: Uri, displayName: String?): String? {
        val d = dir(context)
        val tmp = File(d, "import-${System.currentTimeMillis()}.part")
        try {
            val size = try {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            } catch (_: Exception) {
                -1L
            }
            if (size > 0 && d.usableSpace < size + 50L * 1024 * 1024) return context.getString(R.string.rec_model_no_room, size(context, size))
            context.contentResolver.openInputStream(uri)?.use { input ->
                val head = ByteArray(4)
                var n = 0
                while (n < 4) {
                    val r = input.read(head, n, 4 - n)
                    if (r < 0) break
                    n += r
                }
                if (n < 4 || !head.contentEquals(MAGIC)) return context.getString(R.string.rec_model_not_model)
                tmp.outputStream().use { out ->
                    out.write(head)
                    RecData.copyAtMost(input, out, minOf(MAX_IMPORT, d.usableSpace - 50L * 1024 * 1024))
                }
            } ?: return context.getString(R.string.rec_model_cant_read)
            // the same as a known model: it's that model
            val sha = sha256(tmp)
            KNOWN.firstOrNull { it.sha256 == sha && it.bytes == tmp.length() }?.let { k ->
                val dest = File(d, "${k.id}.bin")
                dest.delete()
                if (!tmp.renameTo(dest)) return context.getString(R.string.rec_model_failed)
                use(context, k.id)
                return null
            }
            if (!Native.available(context)) return context.getString(R.string.rec_native_missing)
            val h = Native.whisperLoad(tmp.absolutePath)
            if (h == 0L) return context.getString(R.string.rec_model_not_model)
            Native.whisperFree(h)
            val id = "imported-${System.currentTimeMillis()}"
            val dest = File(d, "$id.bin")
            if (!tmp.renameTo(dest)) return context.getString(R.string.rec_model_failed)
            val name = RecStore.cleanName(displayName?.substringBeforeLast('.')).ifEmpty { "Imported model" }.take(40)
            names(context).edit().putString(id, name).apply()
            use(context, id)
            return null
        } catch (e: Exception) {
            return e.message ?: context.getString(R.string.rec_model_failed)
        } finally {
            tmp.delete()
        }
    }

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun size(context: Context, bytes: Long): String = android.text.format.Formatter.formatShortFileSize(context, bytes)
}
