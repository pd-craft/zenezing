// A playing sample voice: resampled clip read, attack / swell, damping, release and clip-end fades.
#pragma once

#include <array>
#include <cstdint>

namespace zenezing {

constexpr float kVoiceAttackSeconds = .001f;    // declick at a voice's start
constexpr float kSwellAttackSeconds = .3f;      // the Swell attack of a pad voice (swell time starting value; tuned by listening)
constexpr float kDampingFloor = .001f;          // -60 dB: a damped voice ends here, at its Damping time
// The Damping curve choices (DampingCurve 0, 1, 2): the share of the Damping time a damped voice holds its level
// before it fades; the fade still reaches kDampingFloor at the Damping time.
constexpr std::array<float, 3> kDampingHoldShares = {0.0f, 1.0f / 3.0f, 2.0f / 3.0f};
constexpr float kVoiceReleaseSeconds = .01f;    // a released voice's declick; a choked voice fades over its Choke time instead
constexpr float kClipEndFadeSeconds = .01f;     // fade into the clip's last audible frame
constexpr float kMinFadeFrames = 2.0f;          // every fade lasts at least this many frames, at any rate
constexpr float kOnsetThreshold = 1e-5f;        // a voice's first frame above this is its onset
constexpr float kMinVoiceRatio = .01f, kMaxVoiceRatio = 16.0f;  // the voice's total resampling ratio
constexpr float kMinBusPitch = .01f, kMaxBusPitch = 8.0f;       // one bus's pitch control

// The clip memory a voice reads: interleaved float frames owned by the loader; the kernel only reads it.
struct ClipView {
    const float* samples = nullptr;
    int32_t sample_count = 0;  // floats, = frames × channels
};

// What a caller gives to start a voice.
struct VoiceStart {
    ClipView clip;
    // end_frames: frames up to the clip's last audible frame; 0 = the whole clip.
    int32_t channels = 0, frequency = 0, end_frames = 0, bus = 0;
    float gain = 1.0f, pitch = 1.0f;
    int32_t diagnostic_id = 0;  // names the voice in its onset; 0 = no onset taken
};

// A voice's running state.
struct Voice {
    ClipView clip;
    int32_t channels = 0, frequency = 0, bus = 0, diagnostic_id = 0;
    // Frames up to the clip's last audible frame; 0 = the whole clip.
    int32_t frames = 0;
    double position = 0.0;
    int64_t elapsed = 0, released = 0;
    float pitch = 1.0f, gain = 1.0f, release_gain = 0.0f;
    // The product of the pitch-shifter ratios on the bus chain, latched at start.
    float key_ratio = 1.0f;
    // Attack length in frames, latched at start, so a Swell switch never changes a sounding note.
    float attack = 0.0f;
    // Damping's per-frame gain factor (1 = none) and its running gain, latched at start; the release length in frames.
    float damp_step = 1.0f, damp = 1.0f, release_frames = 0.0f;
    // Frames the voice holds its level before Damping's fade starts, latched at start, so a sounding note keeps its
    // Damping curve.
    int32_t damp_hold_frames = 0;
    bool active = false, releasing = false;
};

// The block frame at which a voice first rose above kOnsetThreshold (a voice released before its first frame: that
// frame); id 0 = none.
struct DiagnosticOnset {
    int32_t id = 0, frame_offset = 0;
};

// Per-frame gain factor of a damped pad voice: kDampingFloor (-60 dB) after `seconds`; 1 (no damping) at 0 or below.
float damping_step(float seconds, int32_t sample_rate) noexcept [[clang::nonblocking]];
// Latches a voice's Damping: a hold of the `curve` choice's share of `seconds` (kDampingHoldShares; the value rounded
// and clamped to a choice), then a fade reaching kDampingFloor at `seconds`; no damping at 0 or below.
void latch_damping(Voice& voice, float seconds, float curve, int32_t sample_rate) noexcept [[clang::nonblocking]];
// Release length in frames of a voice choked over `ms`, at least kMinFadeFrames; 0 = no choke (ms at 0 or below).
float choke_frames(float ms, int32_t sample_rate) noexcept [[clang::nonblocking]];
// The Swell switch value: 0 Manual, 1 Swell; the midpoint splits them.
bool swell_on(float value) noexcept [[clang::nonblocking]];
// Voice attack in frames: kSwellAttackSeconds with Swell, else the declick; at least kMinFadeFrames.
float attack_frames(bool swell, int32_t sample_rate) noexcept [[clang::nonblocking]];
// Starts the voice's release over `frames` from the gain its attack has reached.
void begin_release(Voice& voice, float frames) noexcept [[clang::nonblocking]];
// Frames of the voice's clip it plays: the clip's frames, cut at `voice.frames` when set.
int32_t clip_frames(const Voice& voice) noexcept [[clang::nonblocking]];

// Renders `frames` of an active voice into `destination` (interleaved stereo, added) at `step` clip frames per output
// frame; clears voice.active when it ends. `output_start`: the block's first frame within the callback, for the onset.
// The level is not limited. The loader makes finite samples only; a NaN or infinite one would pass here and stop at safe():
// in the pad effects' states and in the mix of the bus into the next.
void render_voice(Voice& voice, double step, int32_t frames, int32_t sample_rate, float* destination, int32_t output_start,
                  DiagnosticOnset& onset) noexcept [[clang::nonblocking]];

}  // namespace zenezing
