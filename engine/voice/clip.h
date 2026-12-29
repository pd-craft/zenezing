// A decoded sample clip and the load-time facts about it: where its sound ends, how long a voice may play it, its
// memory size and the pitch ratio of a shift. Each function names its thread; nothing here runs on the audio thread.
#pragma once

#include <cstdint>
#include <memory>

namespace zenezing {

// −96 dBFS: a voice ends at its clip's last frame holding a sample at or above this level (trailing silence is not
// played; leading silence is kept).
constexpr float kTrailingSilenceThreshold = 1.5848932e-5f;
// Longest note, in seconds of the clip at its own rate; above every release, Damping's longest time included.
constexpr int32_t kMaxNoteSeconds = 30;

// Interleaved float frames in [-1, 1], owned here until the engine takes them.
struct Clip {
    // Variable-length decoded PCM buffer owned by the loader until registered.
    std::unique_ptr<float[]> samples;  // NOLINT(cppcoreguidelines-avoid-c-arrays,modernize-avoid-c-arrays)
    int32_t frames = 0, channels = 0, sample_rate = 0;
    // The voice end: the audible end, capped at kMaxNoteSeconds; at least 1 for a clip with frames.
    int32_t end_frames = 0;
};

// Loader thread. Frames up to and including the last frame with a sample at or above kTrailingSilenceThreshold; at least 1.
int32_t audible_frames(const float* samples, int32_t frames, int32_t channels) noexcept;
// Loader thread. The frame a voice of this clip ends at: its audible end, or kMaxNoteSeconds at the clip's rate if sooner.
int32_t voice_end_frames(int32_t audible, int32_t sample_rate) noexcept;
// Main thread (Engine::clip_memory_bytes). Memory of a clip held as float: frames × channels × 4 bytes.
int64_t clip_bytes(int32_t frames, int32_t channels) noexcept;
// Main thread (Engine::set_bank). Resampling ratio of a shift in whole semitones (equal temperament). The shift itself
// (sounding minus recorded MIDI note) is the bank loader's; the device rate is folded in by the kernel (clip rate /
// stream rate).
float pitch_ratio(int32_t semitones) noexcept [[clang::nonblocking]];

}  // namespace zenezing
