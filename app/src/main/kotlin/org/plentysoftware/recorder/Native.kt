package org.plentysoftware.recorder

import android.content.Context

/**
 * The app's native code (app/src/main/cpp): transcription with whisper.cpp and MP3 with LAME. Loaded the first
 * time it's needed. On a phone it can't load on, [available] is false and MP3 and transcription say so instead of
 * crashing.
 */
object Native {
    @Volatile private var state = 0 // 0 not tried, 1 loaded, -1 can't

    fun available(context: Context): Boolean {
        if (state == 0) synchronized(this) {
            if (state == 0) state = try {
                System.loadLibrary("recnative")
                loadBackends(context.applicationInfo.nativeLibraryDir)
                1
            } catch (_: Throwable) {
                -1
            }
        }
        return state == 1
    }

    /** Threads for transcription: most of the phone's cores, but not all (recording and the screen carry on). */
    fun threads(): Int = (try { cores() } catch (_: Throwable) { 4 }).let { (it - 1).coerceIn(1, 4) }

    @JvmStatic external fun loadBackends(dir: String)
    @JvmStatic external fun whisperLoad(path: String): Long
    @JvmStatic external fun whisperFree(handle: Long)
    @JvmStatic external fun whisperMultilingual(handle: Long): Boolean
    @JvmStatic external fun whisperCancel(handle: Long)
    @JvmStatic external fun whisperTranscribe(handle: Long, samples: FloatArray, threads: Int, audioCtx: Int, prompt: String?): String
    @JvmStatic external fun cores(): Int
    @JvmStatic external fun mp3Open(rate: Int, channels: Int, kbps: Int): Long
    @JvmStatic external fun mp3Encode(handle: Long, pcm: ShortArray, count: Int, channels: Int, out: ByteArray): Int
    @JvmStatic external fun mp3Flush(handle: Long, out: ByteArray): Int
    @JvmStatic external fun mp3Close(handle: Long)
}
