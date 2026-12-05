// Connects rec_core to the app (org.plentysoftware.recorder.Native).
#include <jni.h>
#include <thread>
#include <vector>

#include "rec_core.h"

#define FN(name) Java_org_plentysoftware_recorder_Native_##name

extern "C" {

JNIEXPORT void JNICALL FN(loadBackends)(JNIEnv * env, jclass, jstring dir) {
    const char * d = env->GetStringUTFChars(dir, nullptr);
    rec::load_backends(d);
    env->ReleaseStringUTFChars(dir, d);
}

JNIEXPORT jlong JNICALL FN(whisperLoad)(JNIEnv * env, jclass, jstring path) {
    const char * p = env->GetStringUTFChars(path, nullptr);
    rec::Whisper * w = rec::whisper_load(p);
    env->ReleaseStringUTFChars(path, p);
    return reinterpret_cast<jlong>(w);
}

JNIEXPORT void JNICALL FN(whisperFree)(JNIEnv *, jclass, jlong h) {
    rec::whisper_free(reinterpret_cast<rec::Whisper *>(h));
}

JNIEXPORT jboolean JNICALL FN(whisperMultilingual)(JNIEnv *, jclass, jlong h) {
    auto * w = reinterpret_cast<rec::Whisper *>(h);
    return w && w->multilingual ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL FN(whisperCancel)(JNIEnv *, jclass, jlong h) {
    auto * w = reinterpret_cast<rec::Whisper *>(h);
    if (w) w->cancel = true;
}

JNIEXPORT jstring JNICALL FN(whisperTranscribe)(JNIEnv * env, jclass, jlong h, jfloatArray samples, jint threads, jint audioCtx, jstring prompt) {
    auto * w = reinterpret_cast<rec::Whisper *>(h);
    const jsize n = env->GetArrayLength(samples);
    std::vector<float> buf(n);
    env->GetFloatArrayRegion(samples, 0, n, buf.data());
    const char * pr = prompt ? env->GetStringUTFChars(prompt, nullptr) : nullptr;
    std::string out = rec::whisper_transcribe(w, buf.data(), n, threads, audioCtx, pr);
    if (pr) env->ReleaseStringUTFChars(prompt, pr);
    // whisper.cpp's text is UTF-8, which NewStringUTF only takes as "modified UTF-8": go through bytes
    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(out.size()));
    env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(out.size()), reinterpret_cast<const jbyte *>(out.data()));
    jclass str = env->FindClass("java/lang/String");
    jmethodID ctor = env->GetMethodID(str, "<init>", "([BLjava/lang/String;)V");
    jstring utf8 = env->NewStringUTF("UTF-8");
    auto result = static_cast<jstring>(env->NewObject(str, ctor, bytes, utf8));
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(utf8);
    return result;
}

JNIEXPORT jint JNICALL FN(cores)(JNIEnv *, jclass) {
    return static_cast<jint>(std::thread::hardware_concurrency());
}

JNIEXPORT jlong JNICALL FN(mp3Open)(JNIEnv *, jclass, jint rate, jint channels, jint kbps) {
    return reinterpret_cast<jlong>(rec::mp3_open(rate, channels, kbps));
}

JNIEXPORT jint JNICALL FN(mp3Encode)(JNIEnv * env, jclass, jlong h, jshortArray pcm, jint count, jint channels, jbyteArray out) {
    jshort * in = env->GetShortArrayElements(pcm, nullptr);
    jbyte * o = env->GetByteArrayElements(out, nullptr);
    const int n = rec::mp3_encode(reinterpret_cast<void *>(h), reinterpret_cast<const int16_t *>(in), count / channels, channels,
                                  reinterpret_cast<uint8_t *>(o), env->GetArrayLength(out));
    env->ReleaseShortArrayElements(pcm, in, JNI_ABORT);
    env->ReleaseByteArrayElements(out, o, 0);
    return n;
}

JNIEXPORT jint JNICALL FN(mp3Flush)(JNIEnv * env, jclass, jlong h, jbyteArray out) {
    jbyte * o = env->GetByteArrayElements(out, nullptr);
    const int n = rec::mp3_flush(reinterpret_cast<void *>(h), reinterpret_cast<uint8_t *>(o), env->GetArrayLength(out));
    env->ReleaseByteArrayElements(out, o, 0);
    return n;
}

JNIEXPORT void JNICALL FN(mp3Close)(JNIEnv *, jclass, jlong h) {
    rec::mp3_close(reinterpret_cast<void *>(h));
}

}  // extern "C"
