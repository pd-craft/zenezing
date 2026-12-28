#include "dsp/chorus.h"

#include <cstddef>

#include "dsp/ring_read.h"

namespace zenezing {

namespace {

Float3 chorus_tap_delay(Float3 phase, float sweep, float ms_to_frames) noexcept [[clang::nonblocking]] {
    float base = kChorusDelayMs * ms_to_frames;
    return Float3{base + sweep * (.5f + .5f * std::sin(2.0f * kPi * phase.x)),
                  base + sweep * (.5f + .5f * std::sin(2.0f * kPi * phase.y)),
                  base + sweep * (.5f + .5f * std::sin(2.0f * kPi * phase.z))};
}

Float3 offset_by(Float3 v, float add) noexcept [[clang::nonblocking]] { return Float3{v.x + add, v.y + add, v.z + add}; }

}  // namespace

ChorusSetup chorus_coefficients(float mix, float rate, float depth, float phase, int32_t frames, int32_t sample_rate,
                                float last_sweep) noexcept [[clang::nonblocking]] {
    float ms_to_frames = .001f * static_cast<float>(sample_rate);
    float sweep = lerp(kChorusSweepMinMs, kChorusSweepMaxMs, saturate(depth)) * ms_to_frames;
    float advance = clamp_f(rate, 0.0f, kChorusMaxRateHz) * static_cast<float>(frames) / static_cast<float>(sample_rate);
    Float3 taps = Float3{0.0f + phase, 1.0f / 3.0f + phase, 2.0f / 3.0f + phase};
    float start_sweep = last_sweep > 0.0f ? last_sweep : sweep;
    Float3 start_left = chorus_tap_delay(taps, start_sweep, ms_to_frames);
    Float3 start_right = chorus_tap_delay(offset_by(taps, kChorusRightPhase), start_sweep, ms_to_frames);
    Float3 end_left = chorus_tap_delay(offset_by(taps, advance), sweep, ms_to_frames);
    Float3 end_right = chorus_tap_delay(offset_by(offset_by(taps, kChorusRightPhase), advance), sweep, ms_to_frames);
    float per_frame = 1.0f / static_cast<float>(frames > 1 ? frames : 1);
    ChorusSetup setup{};
    setup.delay_left = start_left;
    setup.delay_right = start_right;
    setup.step_left = Float3{(end_left.x - start_left.x) * per_frame, (end_left.y - start_left.y) * per_frame,
                             (end_left.z - start_left.z) * per_frame};
    setup.step_right = Float3{(end_right.x - start_right.x) * per_frame, (end_right.y - start_right.y) * per_frame,
                              (end_right.z - start_right.z) * per_frame};
    setup.blend = saturate(mix) * kWetHeadroom;
    setup.sweep = sweep;
    return setup;
}

void chorus_frame(EffectState& state, ChorusSetup& setup, float left, float right, float& out_left, float& out_right) noexcept
    [[clang::nonblocking]] {
    float* memory = state.memory;
    int32_t length = state.memory_floats / 2, write = state.write;
    const ptrdiff_t write_offset = static_cast<ptrdiff_t>(write) * 2;
    memory[write_offset] = left;
    memory[write_offset + 1] = right;
    float at = static_cast<float>(write);
    float wet_left = (read_hermite_wrapped(memory, at - setup.delay_left.x, 0, 0, length) +
                      read_hermite_wrapped(memory, at - setup.delay_left.y, 0, 0, length) +
                      read_hermite_wrapped(memory, at - setup.delay_left.z, 0, 0, length)) *
                     (1.0f / 3.0f);
    float wet_right = (read_hermite_wrapped(memory, at - setup.delay_right.x, 1, 0, length) +
                       read_hermite_wrapped(memory, at - setup.delay_right.y, 1, 0, length) +
                       read_hermite_wrapped(memory, at - setup.delay_right.z, 1, 0, length)) *
                      (1.0f / 3.0f);
    setup.delay_left = Float3{setup.delay_left.x + setup.step_left.x, setup.delay_left.y + setup.step_left.y,
                              setup.delay_left.z + setup.step_left.z};
    setup.delay_right = Float3{setup.delay_right.x + setup.step_right.x, setup.delay_right.y + setup.step_right.y,
                               setup.delay_right.z + setup.step_right.z};
    out_left = lerp(left, wet_left, setup.blend);
    out_right = lerp(right, wet_right, setup.blend);
}

}  // namespace zenezing
