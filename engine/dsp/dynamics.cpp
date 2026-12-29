#include "dsp/dynamics.h"

#include <cstddef>

namespace zenezing {

namespace {

constexpr float kLevelFloor = 1e-8f;  // -160 dB: keeps the dB conversion finite on silence
constexpr float kDuckMinRatio = .2f, kDuckMaxRatio = 10.0f;
constexpr float kMinAttackMs = .01f, kMinReleaseMs = 1.0f;
constexpr float kSecondsToMs = 1000.0f;

void follow(EffectState& state, const DynamicsSetup& setup, float level) noexcept [[clang::nonblocking]] {
    float coefficient = level > state.envelope ? setup.attack_coefficient : setup.release_coefficient;
    state.envelope = coefficient * state.envelope + (1.0f - coefficient) * level;
}

float frame_level(const float* bus, int32_t frame, float detection) noexcept [[clang::nonblocking]] {
    const ptrdiff_t offset = static_cast<ptrdiff_t>(frame) * 2;
    return max_f(std::fabs(bus[offset]), std::fabs(bus[offset + 1])) * detection;
}

DynamicsSetup prepare(const SlotReader& slots, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    float ratio = clamp_f(slots.value(kDynamicsRatioSlot), kDuckMinRatio, kDuckMaxRatio);
    float attack = max_f(kMinAttackMs, slots.value(kDynamicsAttackSlot) * kSecondsToMs);
    float release = max_f(kMinReleaseMs, slots.value(kDynamicsReleaseSlot) * kSecondsToMs);
    // An external sidechain is silent; its Mix still weights the input's own detection.
    float detection = 1.0f - saturate(slots.value(kDynamicsSidechainSlot));
    float knee = max_f(0.0f, slots.value(kDynamicsKneeSlot));
    return dynamics_setup(slots.value(kDynamicsThresholdSlot), ratio, attack, release, detection, knee,
                          slots.value(kDynamicsMakeupSlot), sample_rate);
}

}  // namespace

DynamicsSetup dynamics_setup(float threshold_db, float ratio, float attack_ms, float release_ms, float detection,
                             float knee_db, float makeup_db, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    float rate = static_cast<float>(sample_rate);
    DynamicsSetup setup{};
    setup.threshold = threshold_db;
    setup.ratio = ratio;
    setup.attack_coefficient = std::exp(-1.0f / (rate * .001f * attack_ms));
    setup.release_coefficient = std::exp(-1.0f / (rate * .001f * release_ms));
    setup.detection = detection;
    setup.knee = knee_db;
    setup.makeup = makeup_db;
    return setup;
}

bool dynamics_rest_block(EffectState& state, const DynamicsSetup& setup, const float* bus, int32_t frames) noexcept
    [[clang::nonblocking]] {
    if (setup.makeup != 0.0f) return false;
    bool rest = setup.ratio == 1.0f;
    if (!rest) {
        float peak = state.envelope;
        for (int32_t frame = 0; frame < frames; frame++) peak = max_f(peak, frame_level(bus, frame, setup.detection));
        rest = 20.0f * std::log10(max_f(kLevelFloor, peak)) - setup.threshold <= -setup.knee * .5f;
    }
    if (!rest) return false;
    for (int32_t frame = 0; frame < frames; frame++) follow(state, setup, frame_level(bus, frame, setup.detection));
    return true;
}

void dynamics_frame(EffectState& state, const DynamicsSetup& setup, float left, float right, float& out_left,
                    float& out_right) noexcept [[clang::nonblocking]] {
    follow(state, setup, max_f(std::fabs(left), std::fabs(right)) * setup.detection);
    out_left = left;
    out_right = right;
    // Silent input stays silent whatever the gain: only the envelope needs the sample.
    if (left == 0.0f && right == 0.0f) return;
    float over = 20.0f * std::log10(max_f(kLevelFloor, state.envelope)) - setup.threshold;
    float half_knee = setup.knee * .5f;
    float excess = setup.knee > 0.0f && std::fabs(over) < half_knee ? (over + half_knee) * (over + half_knee) / (2.0f * setup.knee)
                                                                     : max_f(0.0f, over);
    float gain = db_to_gain(setup.makeup - excess * (1.0f - 1.0f / setup.ratio));
    out_left *= gain;
    out_right *= gain;
}

void DuckVolume::run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t /*capacity*/,
                     int32_t sample_rate) noexcept [[clang::nonblocking]] {
    const DynamicsSetup dynamics = prepare(slots, sample_rate);
    // Skip rule: at rest (make-up 0, and ratio 1 or the level under the knee all block) only the envelope runs.
    if (dynamics_rest_block(state, dynamics, bus, frames)) return;
    for (int32_t frame = 0; frame < frames; frame++) {
        const ptrdiff_t offset = static_cast<ptrdiff_t>(frame) * 2;
        float left = bus[offset], right = bus[offset + 1];
        dynamics_frame(state, dynamics, left, right, left, right);
        bus[offset] = safe(left);
        bus[offset + 1] = safe(right);
    }
}

}  // namespace zenezing
