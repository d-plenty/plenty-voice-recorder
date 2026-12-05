#include "rec_core.h"

#include <algorithm>
#include <cmath>
#include <cstring>
#include <mutex>
#include <vector>

#include "ggml-backend.h"
#include "whisper.h"
#include "lame.h"

namespace rec {

static std::once_flag backends_once;

void load_backends(const char * dir) {
#ifdef REC_BACKEND_DL
    std::call_once(backends_once, [dir]() { ggml_backend_load_all_from_path(dir); });
#else
    (void) dir;
#endif
}

// whisper.cpp writes a lot to the log while it works: none of it is needed in the app.
static void quiet(enum ggml_log_level, const char *, void *) {}

Whisper * whisper_load(const char * path) {
    whisper_log_set(quiet, nullptr);
    whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    cp.flash_attn = false;
    whisper_context * ctx = whisper_init_from_file_with_params(path, cp);
    if (!ctx) return nullptr;
    auto * w = new Whisper();
    w->ctx = ctx;
    w->multilingual = whisper_is_multilingual(ctx) != 0;
    return w;
}

void whisper_free(Whisper * w) {
    if (!w) return;
    if (w->ctx) ::whisper_free(w->ctx);
    delete w;
}

static bool should_stop(void * data) {
    return static_cast<std::atomic<bool> *>(data)->load();
}

static std::string one_line(const char * text) {
    std::string s(text ? text : "");
    for (char & c : s) if (c == '\t' || c == '\n' || c == '\r') c = ' ';
    return s;
}

std::string whisper_transcribe(Whisper * w, const float * samples, int n, int threads, int audio_ctx, const char * prompt) {
    if (!w || !w->ctx || n <= 0) return "";
    w->cancel = false;
    whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads = std::max(1, threads);
    p.print_progress = false;
    p.print_realtime = false;
    p.print_special = false;
    p.print_timestamps = false;
    p.translate = false;
    // English models only know English; one that knows more works out the language itself
    p.language = w->multilingual ? "auto" : "en";
    p.detect_language = false;
    // each piece is read on its own, with the end of the last one as a hint (names, spelling)
    p.no_context = true;
    p.initial_prompt = (prompt && *prompt) ? prompt : nullptr;
    p.single_segment = false;
    p.suppress_blank = true;
    p.suppress_nst = true;
    p.audio_ctx = std::max(0, audio_ctx);
    p.abort_callback = should_stop;
    p.abort_callback_user_data = &w->cancel;
    if (whisper_full(w->ctx, p, samples, n) != 0) return "";
    std::string out;
    const int count = whisper_full_n_segments(w->ctx);
    for (int i = 0; i < count; i++) {
        // the model is fairly sure nothing was said here: a made-up line is worse than none
        if (whisper_full_get_segment_no_speech_prob(w->ctx, i) > 0.85f) continue;
        const int64_t t0 = whisper_full_get_segment_t0(w->ctx, i) * 10;
        const int64_t t1 = whisper_full_get_segment_t1(w->ctx, i) * 10;
        out += std::to_string(t0) + "\t" + std::to_string(t1) + "\t" + one_line(whisper_full_get_segment_text(w->ctx, i)) + "\n";
    }
    return out;
}

void * mp3_open(int rate, int channels, int kbps) {
    lame_global_flags * g = lame_init();
    if (!g) return nullptr;
    lame_set_in_samplerate(g, rate);
    lame_set_out_samplerate(g, rate);
    lame_set_num_channels(g, channels);
    lame_set_mode(g, channels == 1 ? MONO : JOINT_STEREO);
    lame_set_VBR(g, vbr_off);
    lame_set_brate(g, kbps);
    lame_set_quality(g, 3);  // good, and quick enough to keep up on any phone
    lame_set_bWriteVbrTag(g, 0);
    if (lame_init_params(g) < 0) {
        lame_close(g);
        return nullptr;
    }
    return g;
}

int mp3_encode(void * h, const int16_t * pcm, int frames, int channels, uint8_t * out, int out_size) {
    auto * g = static_cast<lame_global_flags *>(h);
    if (!g) return -1;
    if (channels == 2) return lame_encode_buffer_interleaved(g, const_cast<short *>(pcm), frames, out, out_size);
    return lame_encode_buffer(g, pcm, nullptr, frames, out, out_size);
}

int mp3_flush(void * h, uint8_t * out, int out_size) {
    auto * g = static_cast<lame_global_flags *>(h);
    return g ? lame_encode_flush(g, out, out_size) : -1;
}

void mp3_close(void * h) {
    if (h) lame_close(static_cast<lame_global_flags *>(h));
}

}  // namespace rec
