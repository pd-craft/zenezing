#include "dsp/resonator.h"

#include <array>
#include <cstddef>

namespace zenezing {

namespace {

// One resonator over `frames` frames of `input`, added to `sum`; `ring` holds its y[n−1], y[n−2], x1 and x2 are the
// input's x[n−1], x[n−2]. With `fading` its output falls to 0 over the `fade_left` frames left of its fade.
template <bool fading>
void ring_string(const float* input, float* sum, int32_t frames, Float3 c, float x1, float x2, float* ring,
                 float fade_left) noexcept [[clang::nonblocking]] {
    float y1 = ring[0], y2 = ring[1];
    for (int32_t frame = 0; frame < frames; frame++) {
        float x = input[frame], y = c.z * (x - x2) + c.x * y1 - c.y * y2;
        x2 = x1;
        x1 = x;
        y2 = y1;
        y1 = y;
        if constexpr (fading)
            sum[frame] += y * smooth((fade_left - static_cast<float>(frame + 1)) / static_cast<float>(kResonatorFadeFrames));
        else
            sum[frame] += y;
    }
    ring[0] = safe(y1);
    ring[1] = safe(y2);
}

// Adds the strings' `sum` to both sides of `bus` at the gain `wet`; with `moving` it changes by `wet_step` per frame.
template <bool moving>
void add_halo(const float* sum, float* bus, int32_t frames, float wet, float wet_step) noexcept [[clang::nonblocking]] {
    for (int32_t frame = 0; frame < frames; frame++) {
        if constexpr (moving) wet += wet_step;
        float halo = wet * sum[frame];
        const ptrdiff_t offset = static_cast<ptrdiff_t>(frame) * 2;
        bus[offset] = safe(bus[offset] + halo);
        bus[offset + 1] = safe(bus[offset + 1] + halo);
    }
}

}  // namespace

Float3 resonator_coefficients(float hz, float decay_seconds, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    if (!resonator_tuned(hz, sample_rate)) return Float3{0.0f, 0.0f, 0.0f};
    float rate = static_cast<float>(sample_rate);
    float radius = std::pow(.001f, 1.0f / (max_f(kMinDecaySeconds, decay_seconds) * rate));
    return Float3{2.0f * radius * std::cos(2.0f * kPi * hz / rate), radius * radius, (1.0f - radius * radius) * .5f};
}

void resonate(EffectState& state, float* bus, int32_t frames, int32_t capacity, float amount, float decay_seconds,
              const float* tunes, int32_t sample_rate, float amount_step) noexcept [[clang::nonblocking]] {
    float* memory = state.memory;
    auto& history = state.history;
    for (int32_t frame = 0; frame < frames; frame++) {
        const ptrdiff_t offset = static_cast<ptrdiff_t>(frame) * 2;
        memory[frame] = .5f * (bus[offset] + bus[offset + 1]);
        memory[capacity + frame] = 0.0f;
    }
    float x1 = history[kResonatorInputHistory], x2 = history[kResonatorInputHistory + 1];
    bool ringing = false;
    for (int32_t r = 0; r < kResonatorCount; r++) {
        float* ring = &history[static_cast<size_t>(r) * 2];
        float& tuning = history[kResonatorTuningHistory + r];
        float& fade_left = history[kResonatorFadeHistory + r];
        if (fade_left == 0.0f) {  // a fade runs to its end, whatever the tuning does meanwhile
            if (resonator_tuned(tunes[r], sample_rate))
                tuning = tunes[r];
            else if (tuning != 0.0f)
                fade_left = static_cast<float>(kResonatorFadeFrames);
        }
        if (tuning == 0.0f) continue;
        ringing = true;
        Float3 c = resonator_coefficients(tuning, decay_seconds, sample_rate);
        if (fade_left == 0.0f) {
            ring_string<false>(memory, memory + capacity, frames, c, x1, x2, ring, 0.0f);
            continue;
        }
        int32_t faded = static_cast<int32_t>(min_f(static_cast<float>(frames), fade_left));
        ring_string<true>(memory, memory + capacity, faded, c, x1, x2, ring, fade_left);
        fade_left -= static_cast<float>(faded);
        if (fade_left == 0.0f) ring[0] = ring[1] = tuning = 0.0f;
    }
    history[kResonatorInputHistory + 1] = frames > 1 ? memory[frames - 2] : x1;
    history[kResonatorInputHistory] = memory[frames - 1];
    if (!ringing) return;
    constexpr float full_wet = kWetHeadroom * kResonatorOutputGain;
    if (amount_step != 0.0f)
        add_halo<true>(memory + capacity, bus, frames, amount * full_wet, amount_step * full_wet);
    else
        add_halo<false>(memory + capacity, bus, frames, amount * full_wet, 0.0f);
}

int32_t Resonator::memory_floats(int32_t /*sample_rate*/, int32_t capacity) noexcept { return 2 * capacity; }

bool Resonator::off(const SlotReader& slots, const EffectState& state) noexcept [[clang::nonblocking]] {
    return slots.value(kResonatorAmountSlot) <= 0.0f && ramp_start(state, kResonatorAmountHistory, 0.0f) == 0.0f;
}

void Resonator::skip(EffectState& state, const float* /*bus*/, int32_t /*frames*/) noexcept [[clang::nonblocking]] {
    if (state.cleared == 0) state.history.fill(0.0f);
    state.cleared = 1;
}

void Resonator::run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                    int32_t sample_rate) noexcept [[clang::nonblocking]] {
    std::array<float, kResonatorCount> tunes{};
    // From note to note a string follows the smoothed tuning: a jump would make its ring grow more. A target
    // without a note counts at once: smoothed, it would sweep the ring down through every lower pitch.
    for (int32_t r = 0; r < kResonatorCount; r++) {
        const int32_t slot = kResonatorTuneSlot + r;
        if (resonator_tuned(slots.target(slot), sample_rate)) tunes[r] = slots.value(slot);
    }
    float amount = saturate(slots.value(kResonatorAmountSlot)), amount_step = 0.0f;
    start_gains(state, frames, {{kResonatorAmountHistory, &amount, &amount_step}});
    resonate(state, bus, frames, capacity, amount, slots.value(kResonatorDecaySlot), tunes.data(), sample_rate, amount_step);
    state.cleared = 0;
}

}  // namespace zenezing
