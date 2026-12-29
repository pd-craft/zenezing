// The bank's WAV reader: RIFF/WAVE, integer PCM (format tag 1), 16 or 24 bit, 1 or 2 channels, any rate. Anything
// else is rejected before memory is taken. Loader thread (allocates).
#pragma once

#include <cstddef>
#include <cstdint>

#include "voice/clip.h"

namespace zenezing {

// Leaves the engine as the C API's ZENEZING_DECODE_ statuses (engine/api/zenezing_engine.h): a new or moved case changes them,
// their check in engine/core/zenezing_engine.cpp and the app's ClipDecodeStatus (EngineClips.kt) too.
enum class WavStatus : int32_t { Ok, NotWave, UnsupportedFormat, Truncated, Empty, OutOfMemory, BadTrim };

struct WavResult {
    WavStatus status = WavStatus::NotWave;
    // Set when status is Ok: the kept frames as float, the source rate, the voice end within the kept frames.
    Clip clip;
    // The source bit depth and the file's frame count before the trims, for the loader's check against the manifest.
    int32_t bits = 0, file_frames = 0;
};

// Decodes a WAV file held in memory without its first `start_trim_frames` and last `end_trim_frames` frames (the bank's
// per-clip trims; 0, 0 = the whole file); BadTrim when a trim is negative or the two leave no frame. Chunks other than
// `fmt ` and `data` are skipped wherever they sit.
WavResult read_wav(const uint8_t* bytes, size_t size, int32_t start_trim_frames, int32_t end_trim_frames) noexcept;

}  // namespace zenezing
