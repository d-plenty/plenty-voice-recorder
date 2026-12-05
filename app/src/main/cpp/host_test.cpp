// A check of the app's native code on a computer (run by the Native workflow):
//   rec_host_test transcribe <model.bin> <16 kHz mono 16-bit .wav> [audio_ctx]
//   rec_host_test mp3 <in.wav> <out.mp3> <kbps>
// The first prints what was said, a line a piece, as the app gets it; the second makes an MP3 the way the app does.
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <iostream>
#include <thread>
#include <vector>

#include "rec_core.h"

struct Wav {
    int rate = 0, channels = 0;
    std::vector<int16_t> pcm;
};

static bool read_wav(const char * path, Wav & w) {
    std::ifstream f(path, std::ios::binary);
    if (!f) return false;
    std::vector<char> b((std::istreambuf_iterator<char>(f)), std::istreambuf_iterator<char>());
    if (b.size() < 44 || std::memcmp(b.data(), "RIFF", 4) != 0) return false;
    size_t p = 12;
    while (p + 8 <= b.size()) {
        uint32_t len;
        std::memcpy(&len, &b[p + 4], 4);
        if (std::memcmp(&b[p], "fmt ", 4) == 0) {
            uint16_t ch;
            uint32_t rate;
            std::memcpy(&ch, &b[p + 10], 2);
            std::memcpy(&rate, &b[p + 12], 4);
            w.channels = ch;
            w.rate = static_cast<int>(rate);
        } else if (std::memcmp(&b[p], "data", 4) == 0) {
            const size_t n = std::min<size_t>(len, b.size() - p - 8) / 2;
            w.pcm.resize(n);
            std::memcpy(w.pcm.data(), &b[p + 8], n * 2);
            return w.rate > 0;
        }
        p += 8 + len + (len & 1);
    }
    return false;
}

int main(int argc, char ** argv) {
    if (argc >= 4 && std::strcmp(argv[1], "transcribe") == 0) {
        Wav w;
        if (!read_wav(argv[3], w) || w.rate != 16000 || w.channels != 1) {
            std::fprintf(stderr, "needs a 16 kHz mono 16-bit wav\n");
            return 2;
        }
        std::vector<float> s(w.pcm.size());
        for (size_t i = 0; i < s.size(); i++) s[i] = w.pcm[i] / 32768.0f;
        auto t0 = std::chrono::steady_clock::now();
        rec::Whisper * m = rec::whisper_load(argv[2]);
        if (!m) {
            std::fprintf(stderr, "the model didn't load\n");
            return 3;
        }
        const int audio_ctx = argc >= 5 ? std::atoi(argv[4]) : 0;
        std::string out = rec::whisper_transcribe(m, s.data(), static_cast<int>(s.size()), 4, audio_ctx, "");
        auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
        std::printf("%s", out.c_str());
        std::fprintf(stderr, "multilingual=%d took=%lldms\n", m->multilingual ? 1 : 0, static_cast<long long>(ms));
        rec::whisper_free(m);
        return out.empty() ? 4 : 0;
    }
    if (argc >= 5 && std::strcmp(argv[1], "mp3") == 0) {
        Wav w;
        if (!read_wav(argv[2], w)) return 2;
        void * h = rec::mp3_open(w.rate, w.channels, std::atoi(argv[4]));
        if (!h) {
            std::fprintf(stderr, "LAME wouldn't start for %d Hz x%d\n", w.rate, w.channels);
            return 3;
        }
        std::ofstream out(argv[3], std::ios::binary);
        std::vector<uint8_t> buf(1 << 16);
        const int frames_per = 1152;
        for (size_t i = 0; i < w.pcm.size(); i += static_cast<size_t>(frames_per * w.channels)) {
            const int frames = static_cast<int>(std::min<size_t>(frames_per * w.channels, w.pcm.size() - i) / w.channels);
            const int n = rec::mp3_encode(h, &w.pcm[i], frames, w.channels, buf.data(), static_cast<int>(buf.size()));
            if (n < 0) return 4;
            out.write(reinterpret_cast<char *>(buf.data()), n);
        }
        const int n = rec::mp3_flush(h, buf.data(), static_cast<int>(buf.size()));
        out.write(reinterpret_cast<char *>(buf.data()), std::max(0, n));
        rec::mp3_close(h);
        return 0;
    }
    std::fprintf(stderr, "usage: rec_host_test transcribe <model> <wav> [audio_ctx] | mp3 <in.wav> <out.mp3> <kbps>\n");
    return 1;
}
