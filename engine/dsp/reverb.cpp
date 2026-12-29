#include "dsp/reverb.h"

#include <cstddef>

#include "dsp/moving_gain.h"
#include "dsp/ring_read.h"

namespace zenezing {

namespace {

constexpr float kHadamardScale = .35355339f;  // 1/√8: the 8×8 Hadamard mix keeps the energy
constexpr int32_t kFdnReadMarginFrames = 4;
constexpr int32_t kReverbClearSlice = 8192;  // floats of the tank zeroed per block while it is off

Float4 hadamard4(Float4 v) noexcept [[clang::nonblocking]] {
    Float4 u{v.x + v.y, v.x - v.y, v.z + v.w, v.z - v.w};
    return Float4{u.x + u.z, u.y + u.w, u.x - u.z, u.y - u.w};
}

float cmax4(Float4 v) noexcept [[clang::nonblocking]] { return max_f(max_f(v.x, v.y), max_f(v.z, v.w)); }

Float4 clamp4(Float4 v, float low, float high) noexcept [[clang::nonblocking]] {
    return Float4{clamp_f(v.x, low, high), clamp_f(v.y, low, high), clamp_f(v.z, low, high), clamp_f(v.w, low, high)};
}

// Round half to even, the rounding the line lengths were tuned with.
Float4 round4(Float4 v) noexcept [[clang::nonblocking]] {
    return Float4{std::nearbyint(v.x), std::nearbyint(v.y), std::nearbyint(v.z), std::nearbyint(v.w)};
}

Float4 line_gain4(Float4 delay_frames, float rate, float decay) noexcept [[clang::nonblocking]] {
    return Float4{reverb_line_gain(delay_frames.x / rate, decay), reverb_line_gain(delay_frames.y / rate, decay),
                  reverb_line_gain(delay_frames.z / rate, decay), reverb_line_gain(delay_frames.w / rate, decay)};
}

float modulation(float depth, float rate_hz, double time) noexcept [[clang::nonblocking]] {
    return depth * std::sin(2.0f * kPi * static_cast<float>(frac_d(static_cast<double>(rate_hz) * time)));
}

// depth × sin(2π frac(rate × time)) per lane; the product in double keeps long running times exact.
Float4 modulation4(float depth, double time) noexcept [[clang::nonblocking]] {
    return Float4{modulation(depth, kReverbModRatesHz.x, time), modulation(depth, kReverbModRatesHz.y, time),
                  modulation(depth, kReverbModRatesHz.z, time), modulation(depth, kReverbModRatesHz.w, time)};
}

Float4 lerp4(Float4 a, Float4 b, float t) noexcept [[clang::nonblocking]] {
    return Float4{lerp(a.x, b.x, t), lerp(a.y, b.y, t), lerp(a.z, b.z, t), lerp(a.w, b.w, t)};
}

Float4 history4(const EffectState& state, int32_t first) noexcept [[clang::nonblocking]] {
    return Float4{state.history[first], state.history[first + 1], state.history[first + 2], state.history[first + 3]};
}

void store4(EffectState& state, int32_t first, Float4 v) noexcept [[clang::nonblocking]] {
    state.history[first] = v.x;
    state.history[first + 1] = v.y;
    state.history[first + 2] = v.z;
    state.history[first + 3] = v.w;
}

// Size and Pre-delay glide, once per block (the block's first frame): each line delay and the pre-delay move from their
// values at the block's start (history 12–20; line 0 at 0 = not started, after a clear: snap to the targets) toward
// the targets by at most kReverbGlideMaxSlope frames per frame, linearly within the block, so a Size or Pre-delay
// change never jumps a read position; held while Freeze is on. The block's end values are stored exactly (no
// per-frame drift); a settled delay steps by 0 and stays a whole frame.
void fdn_glide_start(EffectState& state, FdnSetup& setup) noexcept [[clang::nonblocking]] {
    constexpr int32_t h = kReverbGlideHistory;
    Float4 start_a = history4(state, h), start_b = history4(state, h + 4);
    float start_pre = state.history[h + 8];
    if (start_a.x == 0.0f) {
        start_a = setup.delay_a;
        start_b = setup.delay_b;
        start_pre = setup.pre_delay;
    }
    float reach = setup.freeze_target > 0.0f ? 0.0f : kReverbGlideMaxSlope * static_cast<float>(setup.frames);
    Float4 end_a = start_a + clamp4(setup.delay_a - start_a, -reach, reach);
    Float4 end_b = start_b + clamp4(setup.delay_b - start_b, -reach, reach);
    float end_pre = start_pre + clamp_f(setup.pre_delay - start_pre, -reach, reach);
    store4(state, h, end_a);
    store4(state, h + 4, end_b);
    state.history[h + 8] = end_pre;
    float per_frame = 1.0f / static_cast<float>(setup.frames > 1 ? setup.frames : 1);
    setup.glide_a = start_a;
    setup.glide_b = start_b;
    setup.glide_pre = start_pre;
    setup.glide_step_a = (end_a - start_a) * per_frame;
    setup.glide_step_b = (end_b - start_b) * per_frame;
    setup.glide_pre_step = (end_pre - start_pre) * per_frame;
    setup.glide_ready = true;
}

FdnSetup prepare(const SlotReader& slots, EffectState& state, int32_t frames, int32_t sample_rate) noexcept
    [[clang::nonblocking]] {
    FdnSetup fdn = fdn_coefficients(slots.value(kReverbSizeSlot), slots.value(kReverbDecaySlot),
                                    slots.value(kReverbPreDelaySlot), slots.value(kReverbToneSlot), slots.value(kReverbMixSlot),
                                    slots.value(kReverbFreezeSlot), sample_rate, state.phase, frames,
                                    slots.value(kReverbShimmerSlot));
    start_gains(state, frames, {{kReverbWetHistory, &fdn.wet, &fdn.wet_step},
                                {kShimmerAmountHistory, &fdn.shimmer, &fdn.shimmer_amount_step}});
    return fdn;
}

// `kGainsMove`: a gain moves across this block; at rest the loop has no work for them.
template <bool kGainsMove>
void run_frames(EffectState& state, FdnSetup& fdn, float* bus, int32_t frames, int32_t sample_rate) noexcept
    [[clang::nonblocking]] {
    const double frame_seconds = 1.0 / sample_rate;
    for (int32_t frame = 0; frame < frames; frame++) {
        const ptrdiff_t offset = static_cast<ptrdiff_t>(frame) * 2;
        float left = bus[offset], right = bus[offset + 1];
        if constexpr (kGainsMove) {
            fdn.wet += fdn.wet_step;
            fdn.shimmer += fdn.shimmer_amount_step;
        }
        fdn_frame(state, fdn, left, right, left, right);
        bus[offset] = safe(left);
        bus[offset + 1] = safe(right);
        state.write = (state.write + 1) % fdn.pre_frames;
        state.phase += frame_seconds;
    }
}

}  // namespace

void hadamard8(Float4& a, Float4& b) noexcept [[clang::nonblocking]] {
    Float4 sum = a + b, difference = a - b;
    a = hadamard4(sum) * kHadamardScale;
    b = hadamard4(difference) * kHadamardScale;
}

float reverb_size_scale(float size) noexcept [[clang::nonblocking]] {
    return kReverbSizeMinScale + (1.0f - kReverbSizeMinScale) * saturate(size);
}

float reverb_line_gain(float line_seconds, float decay_seconds) noexcept [[clang::nonblocking]] {
    return min_f(std::pow(.001f, line_seconds / max_f(kMinDecaySeconds, decay_seconds)), kReverbFreezeGain);
}

float reverb_tone_coefficient(float tone, float sample_rate) noexcept [[clang::nonblocking]] {
    return one_pole(kReverbToneDarkHz * std::pow(kReverbToneOpenHz / kReverbToneDarkHz, saturate(tone)), sample_rate);
}

float reverb_freeze_ramp(float freeze, float target, float step) noexcept [[clang::nonblocking]] {
    return freeze + clamp_f(target - freeze, -step, step);
}

float shimmer_delay(float phase, float window) noexcept [[clang::nonblocking]] {
    return static_cast<float>(kHermiteMinDelayFrames) + (1.0f - phase) * window;
}

float shimmer_weight(float phase) noexcept [[clang::nonblocking]] { return smooth(1.0f - std::fabs(2.0f * phase - 1.0f)); }

int32_t fdn_line_frames(int32_t sample_rate) noexcept [[clang::nonblocking]] {
    float rate = static_cast<float>(sample_rate);
    return static_cast<int32_t>(std::ceil(max_f(cmax4(kReverbLineMsA), cmax4(kReverbLineMsB)) * .001f * rate)) +
           static_cast<int32_t>(std::ceil(kReverbModDepthMs * .001f * rate)) + kFdnReadMarginFrames;
}

int32_t fdn_pre_frames(int32_t sample_rate) noexcept [[clang::nonblocking]] {
    int32_t line = fdn_line_frames(sample_rate);
    return line * static_cast<int32_t>(std::ceil((kReverbPreDelayMaxMs * .001f * static_cast<float>(sample_rate) + 2.0f) /
                                                 static_cast<float>(line)));
}

int32_t fdn_memory_floats(int32_t sample_rate) noexcept [[clang::nonblocking]] {
    return (fdn_pre_frames(sample_rate) + 4 * fdn_line_frames(sample_rate)) * 2;
}

FdnSetup fdn_coefficients(float size, float decay, float pre_delay_ms, float tone, float mix, float freeze,
                          int32_t sample_rate, double phase, int32_t frames, float shimmer) noexcept [[clang::nonblocking]] {
    float rate = static_cast<float>(sample_rate);
    int32_t line_frames = fdn_line_frames(sample_rate), pre_frames = fdn_pre_frames(sample_rate);
    float depth = kReverbModDepthMs * .001f * rate;
    // The Shimmer taps read back at most window + the Hermite margin + 2 frames: inside the line ring at every rate.
    float window = min_f(kShimmerWindowMs * .001f * rate, static_cast<float>(line_frames - 2 * kHermiteMinDelayFrames));
    // Whole-frame delays: the unmodulated reads lose nothing (Freeze holds); the modulation never reaches the frame
    // being written.
    float frames_per_ms = reverb_size_scale(size) * .001f * rate, shortest = std::ceil(depth) + 2.0f,
          longest = static_cast<float>(line_frames) - shortest;
    Float4 delay_a = clamp4(round4(kReverbLineMsA * frames_per_ms), shortest, longest);
    Float4 delay_b = clamp4(round4(kReverbLineMsB * frames_per_ms), shortest, longest);
    Float4 start = modulation4(depth, phase);
    Float4 end = modulation4(depth, phase + frames / static_cast<double>(sample_rate));
    FdnSetup setup{};
    setup.delay_a = delay_a;
    setup.delay_b = delay_b;
    setup.gain_a = line_gain4(delay_a, rate, decay);
    setup.gain_b = line_gain4(delay_b, rate, decay);
    setup.mod_a = start;
    setup.mod_step_a = (end - start) / static_cast<float>(frames > 1 ? frames : 1);
    setup.tone = reverb_tone_coefficient(tone, rate);
    setup.low_cut = one_pole(kReverbLowCutHz, rate);
    setup.pre_delay = clamp_f(pre_delay_ms * .001f * rate, 0.0f, static_cast<float>(pre_frames - 2));
    setup.wet = saturate(mix) * kWetHeadroom;
    setup.freeze_target = freeze >= .5f ? 1.0f : 0.0f;
    setup.freeze_step = 1.0f / (kReverbFreezeSeconds * rate);
    setup.shimmer = saturate(shimmer);
    setup.shimmer_window = window;
    setup.shimmer_step = (std::exp2(kShimmerSemitones / 12.0f) - 1.0f) / window;
    setup.shimmer_gain = reverb_line_gain((static_cast<float>(kHermiteMinDelayFrames) + window * .5f) / rate, decay);
    setup.line_frames = line_frames;
    setup.pre_frames = pre_frames;
    setup.frames = frames;
    setup.glide_ready = false;
    return setup;
}

void fdn_frame(EffectState& state, FdnSetup& setup, float left, float right, float& out_left, float& out_right) noexcept
    [[clang::nonblocking]] {
    float* memory = state.memory;
    if (!setup.glide_ready) fdn_glide_start(state, setup);
    float low_left = state.history[kReverbLowCutHistory] + setup.low_cut * (left - state.history[kReverbLowCutHistory]);
    float low_right = state.history[kReverbLowCutHistory + 1] + setup.low_cut * (right - state.history[kReverbLowCutHistory + 1]);
    state.history[kReverbLowCutHistory] = low_left;
    state.history[kReverbLowCutHistory + 1] = low_right;
    int32_t write = state.write;
    const ptrdiff_t write_offset = static_cast<ptrdiff_t>(write) * 2;
    memory[write_offset] = safe(left - low_left);
    memory[write_offset + 1] = safe(right - low_right);
    float pre_read = static_cast<float>(write) - setup.glide_pre;
    float in_left = read_wrapped(memory, pre_read, 0, 0, setup.pre_frames);
    float in_right = read_wrapped(memory, pre_read, 1, 0, setup.pre_frames);
    setup.glide_pre += setup.glide_pre_step;

    float freeze = reverb_freeze_ramp(state.history[kReverbFreezeHistory], setup.freeze_target, setup.freeze_step);
    state.history[kReverbFreezeHistory] = freeze;
    float live = 1.0f - freeze;
    int32_t lines = setup.pre_frames, length = setup.line_frames, position = write % length;
    float at = static_cast<float>(position);
    Float4 read_a = Float4{at, at, at, at} - (setup.glide_a + setup.mod_a * live);
    Float4 read_b = Float4{at, at, at, at} - setup.glide_b;
    setup.mod_a = setup.mod_a + setup.mod_step_a;
    setup.glide_a = setup.glide_a + setup.glide_step_a;
    setup.glide_b = setup.glide_b + setup.glide_step_b;
    Float4 a{read_wrapped(memory, read_a.x, 0, lines, length), read_wrapped(memory, read_a.y, 1, lines, length),
             read_wrapped(memory, read_a.z, 0, lines + length, length),
             read_wrapped(memory, read_a.w, 1, lines + length, length)};
    Float4 b{read_wrapped(memory, read_b.x, 0, lines + 2 * length, length),
             read_wrapped(memory, read_b.y, 1, lines + 2 * length, length),
             read_wrapped(memory, read_b.z, 0, lines + 3 * length, length),
             read_wrapped(memory, read_b.w, 1, lines + 3 * length, length)};

    // Shimmer: lines 4 and 5 (one per output side) read partly through the +12 st shifter (two taps of their own ring,
    // crossfaded), with the loop gain of the taps' mean delay, so each trip round the loop lifts part of the tail an
    // octave. Amount 0, or full Freeze, skips it: the plain Reverb arithmetic, bit for bit.
    Float4 gain_b = setup.gain_b;
    float shimmer = setup.shimmer * live;
    if (shimmer > 0.0f) {
        float phase = state.history[kShimmerPhaseHistory] + setup.shimmer_step;
        if (phase >= 1.0f) phase -= 1.0f;
        state.history[kShimmerPhaseHistory] = phase;
        float other = phase >= .5f ? phase - .5f : phase + .5f, weight = shimmer_weight(phase);
        float first = at - shimmer_delay(phase, setup.shimmer_window);
        float second = at - shimmer_delay(other, setup.shimmer_window);
        int32_t pair = lines + 2 * length;
        float shifted_left = lerp(read_hermite_wrapped(memory, second, 0, pair, length),
                                  read_hermite_wrapped(memory, first, 0, pair, length), weight);
        float shifted_right = lerp(read_hermite_wrapped(memory, second, 1, pair, length),
                                   read_hermite_wrapped(memory, first, 1, pair, length), weight);
        b.x = lerp(b.x, shifted_left, shimmer);
        b.y = lerp(b.y, shifted_right, shimmer);
        gain_b.x = lerp(gain_b.x, setup.shimmer_gain, shimmer);
        gain_b.y = lerp(gain_b.y, setup.shimmer_gain, shimmer);
    }

    float tone = lerp(setup.tone, 1.0f, freeze);
    Float4 damp_a = history4(state, 0), damp_b = history4(state, 4);
    damp_a = damp_a + tone * (a - damp_a);
    damp_b = damp_b + tone * (b - damp_b);
    store4(state, 0, damp_a);
    store4(state, 4, damp_b);
    Float4 frozen{kReverbFreezeGain, kReverbFreezeGain, kReverbFreezeGain, kReverbFreezeGain};
    Float4 loop_a = damp_a * lerp4(setup.gain_a, frozen, freeze), loop_b = damp_b * lerp4(gain_b, frozen, freeze);
    hadamard8(loop_a, loop_b);
    float inject_left = in_left * kReverbInputGain * live, inject_right = in_right * kReverbInputGain * live;
    Float4 inject{inject_left, inject_right, inject_left, inject_right};
    loop_a = loop_a + inject;
    loop_b = loop_b + inject;
    const ptrdiff_t line_step = static_cast<ptrdiff_t>(length) * 2;
    const ptrdiff_t base = (static_cast<ptrdiff_t>(lines) + position) * 2;
    memory[base] = safe(loop_a.x);
    memory[base + 1] = safe(loop_a.y);
    memory[base + line_step] = safe(loop_a.z);
    memory[base + line_step + 1] = safe(loop_a.w);
    memory[base + 2 * line_step] = safe(loop_b.x);
    memory[base + 2 * line_step + 1] = safe(loop_b.y);
    memory[base + 3 * line_step] = safe(loop_b.z);
    memory[base + 3 * line_step + 1] = safe(loop_b.w);

    float gain = setup.wet * kReverbOutputGain;
    out_left = left + gain * (a.x + a.z + b.x + b.z);
    out_right = right + gain * (a.y + a.w + b.y + b.w);
}

int32_t Reverb::memory_floats(int32_t sample_rate, int32_t /*capacity*/) noexcept { return fdn_memory_floats(sample_rate); }

bool Reverb::off(const SlotReader& slots, const EffectState& state) noexcept [[clang::nonblocking]] {
    return slots.value(kReverbMixSlot) <= 0.0f && ramp_start(state, kReverbWetHistory, 0.0f) == 0.0f;
}

void Reverb::skip(EffectState& state, const float* /*bus*/, int32_t /*frames*/) noexcept [[clang::nonblocking]] {
    if (state.cleared == 0) state.history.fill(0.0f);
    int32_t end = state.cleared + kReverbClearSlice < state.memory_floats ? state.cleared + kReverbClearSlice : state.memory_floats;
    for (int32_t i = state.cleared; i < end; i++) state.memory[i] = 0.0f;
    state.cleared = end;
}

void Reverb::prime(EffectState& state, const float* bus) noexcept [[clang::nonblocking]] {
    // Back before the off-time slices reached the end: the rest of the tank is cleared now, no stale tail.
    for (int32_t i = state.cleared; i < state.memory_floats; i++) state.memory[i] = 0.0f;
    // The input low cut at the current input: the empty tank is fed from 0, not with a step that its lines repeat.
    for (int32_t channel = 0; channel < 2; channel++) state.history[kReverbLowCutHistory + channel] = bus[channel];
}

void Reverb::run(const SlotReader& slots, EffectState& state, float* bus, int32_t frames, int32_t /*capacity*/,
                 int32_t sample_rate) noexcept [[clang::nonblocking]] {
    FdnSetup fdn = prepare(slots, state, frames, sample_rate);
    if (state.cleared > 0) prime(state, bus);
    state.cleared = 0;
    if (fdn.wet_step != 0.0f || fdn.shimmer_amount_step != 0.0f)
        run_frames<true>(state, fdn, bus, frames, sample_rate);
    else
        run_frames<false>(state, fdn, bus, frames, sample_rate);
}

}  // namespace zenezing
