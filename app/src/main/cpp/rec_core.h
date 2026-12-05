// Plenty Voice Recorder's native code: transcription (whisper.cpp) and MP3 (LAME).
// Plain C++ so it can be tested on a computer too (see host_test.cpp); rec_jni.cpp connects it to the app.
#pragma once

#include <atomic>
#include <cstdint>
#include <string>

struct whisper_context;

namespace rec {

struct Whisper {
    whisper_context * ctx = nullptr;
    std::atomic<bool> cancel{false};
    bool multilingual = false;
};

// Loads whisper.cpp's CPU code that suits this phone (arm64 builds have several), once. [dir] is where the app's
// native libraries are.
void load_backends(const char * dir);

// Loads a model file (whisper.cpp's ggml .bin). Null if it isn't one, or can't be read.
Whisper * whisper_load(const char * path);
void whisper_free(Whisper * w);

// Transcribes 16 kHz mono sound ([-1, 1]). [audio_ctx] 0 is the model's normal 30-second window; FUTO's models
// are made to read just the length of the sound, which is much quicker (see Models.kt). Returns a line a piece of
// speech: "start_ms\tend_ms\ttext\n". Empty if nothing was said, or it was cancelled.
std::string whisper_transcribe(Whisper * w, const float * samples, int n, int threads, int audio_ctx, const char * prompt);

// MP3: an encoder for [rate] Hz, [channels] 1 or 2, at [kbps].
void * mp3_open(int rate, int channels, int kbps);
// Encodes [frames] frames of 16-bit sound (channels interleaved) into [out]; returns the bytes written, or < 0.
int mp3_encode(void * h, const int16_t * pcm, int frames, int channels, uint8_t * out, int out_size);
// The last bytes, at the end.
int mp3_flush(void * h, uint8_t * out, int out_size);
void mp3_close(void * h);

}  // namespace rec
