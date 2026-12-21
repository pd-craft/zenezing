#include "dsp/voice.h"

#include <cmath>
#include <cstddef>

#include "dsp/dsp_math.h"

namespace zenezing {

namespace {

// The longest Damping hold in frames: far above every voice's length, and a float exactly within int32_t, so an
// out-of-range Damping time is clamped, never an overflowing cast.
constexpr float kMaxDampHoldFrames = 1073741824.0f;  // 2^30

bool voice_envelope(Voice& voice, int32_t clip_end, double step, float end_fade_frames, float& out_envelope) noexcept
    [[clang::nonblocking]] {
    float envelope = smooth(static_cast<float>(voice.elapsed) / voice.attack);
    if (!voice.loop)
        envelope = min_f(envelope, smooth(static_cast<float>((clip_end - 1 - voice.position) / step) / end_fade_frames));
    if (voice.releasing) {
        envelope = min_f(envelope, voice.release_gain * smooth(1.0f - static_cast<float>(voice.released) / voice.release_frames));
        if (static_cast<float>(voice.released++) >= voice.release_frames) return false;
    }
    envelope *= voice.damp;
    if (voice.elapsed >= voice.damp_hold_frames) voice.damp *= voice.damp_step;
    if (voice.damp < kDampingFloor) return false;
    out_envelope = envelope;
    return true;
}

}  // namespace

float damping_step(float seconds, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    return seconds > 0.0f ? std::exp(std::log(kDampingFloor) / (seconds * static_cast<float>(sample_rate))) : 1.0f;
}

void latch_damping(Voice& voice, float seconds, float curve, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    float last = static_cast<float>(kDampingHoldShares.size() - 1);
    float share = kDampingHoldShares[static_cast<size_t>(std::lround(clamp_f(curve, 0.0f, last)))];
    float hold_seconds = seconds > 0.0f ? seconds * share : 0.0f;
    voice.damp = 1.0f;
    voice.damp_step = damping_step(seconds - hold_seconds, sample_rate);
    voice.damp_hold_frames = static_cast<int32_t>(min_f(hold_seconds * static_cast<float>(sample_rate), kMaxDampHoldFrames));
}

float choke_frames(float ms, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    return ms > 0.0f ? max_f(kMinFadeFrames, static_cast<float>(sample_rate) * ms * .001f) : 0.0f;
}

bool swell_on(float value) noexcept [[clang::nonblocking]] { return value >= .5f; }

float attack_frames(bool swell, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    return max_f(kMinFadeFrames, static_cast<float>(sample_rate) * (swell ? kSwellAttackSeconds : kVoiceAttackSeconds));
}

void begin_release(Voice& voice, float frames) noexcept [[clang::nonblocking]] {
    voice.releasing = true;
    voice.released = 0;
    voice.release_frames = frames;
    voice.release_gain = smooth(static_cast<float>(voice.elapsed) / voice.attack);
}

int32_t clip_frames(const Voice& voice) noexcept [[clang::nonblocking]] {
    int32_t frames = voice.clip.sample_count / voice.channels;
    return voice.frames > 0 && voice.frames < frames ? voice.frames : frames;
}

void render_voice(Voice& voice, double step, int32_t frames, int32_t sample_rate, float* destination, int32_t output_start,
                  DiagnosticOnset& onset) noexcept [[clang::nonblocking]] {
    int32_t clip_end = clip_frames(voice);
    const float* samples = voice.clip.samples;
    int32_t channels = voice.channels;
    float end_fade_frames = max_f(kMinFadeFrames, static_cast<float>(sample_rate) * kClipEndFadeSeconds);
    float pan_left = voice.pan > 0.0f ? 1.0f - voice.pan : 1.0f;
    float pan_right = voice.pan < 0.0f ? 1.0f + voice.pan : 1.0f;
    for (int32_t frame = 0; frame < frames; frame++) {
        if (voice.position >= clip_end) {
            if (voice.loop) {
                voice.position = std::fmod(voice.position, static_cast<double>(clip_end));
            } else {
                voice.active = false;
                break;
            }
        }
        float envelope = 0.0f;
        if (!voice_envelope(voice, clip_end, step, end_fade_frames, envelope)) {
            voice.active = false;
            break;
        }
        int32_t a = static_cast<int32_t>(voice.position), b = a + 1 < clip_end - 1 ? a + 1 : clip_end - 1;
        float fraction = static_cast<float>(voice.position - a);
        const ptrdiff_t offset_a = static_cast<ptrdiff_t>(a) * channels;
        const ptrdiff_t offset_b = static_cast<ptrdiff_t>(b) * channels;
        float left = lerp(samples[offset_a], samples[offset_b], fraction);
        float right = channels == 1 ? left : lerp(samples[offset_a + 1], samples[offset_b + 1], fraction);
        float gain = voice.volume * voice.gain * envelope;
        left = clamp_f(left * gain, -kVoiceClamp, kVoiceClamp);
        right = clamp_f(right * gain, -kVoiceClamp, kVoiceClamp);
        // A voice released before its first frame (release gain 0: choked by a note started in the same block)
        // stays silent to its end: its onset is that first frame, so every note keeps its onset record.
        if (voice.diagnostic_id != 0 && ((voice.releasing && voice.release_gain == 0.0f) ||
                                         max_f(std::fabs(left), std::fabs(right)) > kOnsetThreshold)) {
            onset.id = voice.diagnostic_id;
            onset.frame_offset = output_start + frame;
            onset.pitch_frames = 0;
            voice.diagnostic_id = 0;
        }
        const ptrdiff_t dst = static_cast<ptrdiff_t>(frame) * 2;
        destination[dst] += left * pan_left;
        destination[dst + 1] += right * pan_right;
        voice.position += step;
        voice.elapsed++;
    }
}

}  // namespace zenezing
