#include "dsp/mixer_kernel.h"

#include <cstddef>
#include <initializer_list>
#include <limits>

#include "dsp/chorus.h"
#include "dsp/debug_check.h"
#include "dsp/denormals.h"
#include "dsp/distortion.h"
#include "dsp/dynamics.h"
#include "dsp/echo.h"
#include "dsp/equalizer.h"
#include "dsp/lofi.h"
#include "dsp/resonator.h"
#include "dsp/reverb.h"

namespace zenezing {

namespace {

constexpr float kSmoothingSeconds = .005f;      // parameter smoothing time constant, applied once per block
constexpr float kOffCutoffHz = 20000.0f;        // a Lowpass at or above this is off
constexpr int32_t kReverbClearSlice = 8192;     // floats of reverb memory zeroed per block while it is off
constexpr float kMinShifterRatio = .25f, kMaxShifterRatio = 4.0f;  // one pitch shifter's ratio
constexpr float kShifterNeutralTolerance = 1e-5f;  // a ratio this close to 1 counts as 1: the step stays bit for bit
constexpr uint32_t kNoiseSeed = 0x9E3779B9u;    // Lo-Fi noise seed (non-zero; plus the effect index)
constexpr float kFilterDefaultHz = 22000.0f, kFilterMinHz = 10.0f, kFilterMaxRateShare = .45f;
constexpr float kButterworthQ = .707f, kMinQ = .1f, kMaxQ = 10.0f;
constexpr float kCompressorRatio = 10.0f, kDuckMinRatio = .2f, kDuckMaxRatio = 10.0f;
constexpr float kMinAttackMs = .01f, kMinReleaseMs = 1.0f;
constexpr float kSecondsToMs = 1000.0f;
constexpr int32_t kVolumeGainHistory = 0;  // Attenuation's history: the volume gain its last block ended with
// The last history slot of an effect whose gains move across the block (start_gains): above 0 while its history holds the
// gains of a last block.
constexpr int32_t kGainsHeldHistory = kEffectHistoryFloats - 1;
constexpr float kSilentBusPeak = 1e-6f;  // −120 dBFS: an unfed pad bus whose block stays below this has rung out

bool is_biquad(EffectKind kind) noexcept [[clang::nonblocking]] {
    return kind == EffectKind::Lowpass || kind == EffectKind::Highpass || kind == EffectKind::HighpassSimple;
}

bool valid_id(int32_t id, int32_t count) noexcept [[clang::nonblocking]] { return id >= 0 && id < count; }
bool valid_role(int32_t id, int32_t count) noexcept [[clang::nonblocking]] { return id == kNoParameter || valid_id(id, count); }

bool valid_effect(const EffectDefinition& effect, int32_t parameters) noexcept [[clang::nonblocking]] {
    int32_t kind = static_cast<int32_t>(effect.kind);
    if (kind < 0 || kind > static_cast<int32_t>(EffectKind::ThreeBandEq) || effect.kind == EffectKind::ParamEq ||
        effect.kind == EffectKind::SfxReverb)
        return false;
    if (effect.parameter_count < 0 || effect.parameter_count > kMaxEffectParameters ||
        (effect.parameter_count > 0 && effect.parameters == nullptr))
        return false;
    for (int32_t p = 0; p < effect.parameter_count; p++)
        if (!valid_id(effect.parameters[p], parameters)) return false;
    return !effect.wet_mix || valid_id(effect.mix_parameter, parameters);
}

bool valid_bus(const BusDefinition& bus, int32_t bus_index, const MixerDefinition& definition) noexcept
    [[clang::nonblocking]] {
    int32_t parameters = definition.parameter_count;
    if (bus.parent < -1 || bus.parent >= definition.bus_count) return false;
    if (!valid_id(bus.volume_parameter, parameters) || !valid_id(bus.pitch_parameter, parameters)) return false;
    if (bus.effect_count < 0 || (bus.effect_count > 0 && bus.effects == nullptr)) return false;
    // A parent cycle would make every parent walk (reachability, pitch, key ratio) endless.
    int32_t walk = bus_index;
    for (int32_t steps = 0; walk >= 0; steps++) {
        if (steps > definition.bus_count) return false;
        walk = definition.buses[walk].parent;
    }
    for (int32_t e = 0; e < bus.effect_count; e++)
        if (!valid_effect(bus.effects[e], parameters)) return false;
    return true;
}

bool valid_definition(const MixerDefinition& definition) noexcept [[clang::nonblocking]] {
    int32_t parameters = definition.parameter_count;
    if (definition.bus_count < 1 || definition.bus_count > kMaxBuses || definition.buses == nullptr) return false;
    if (parameters < 0 || parameters > kMaxParameters || (parameters > 0 && definition.initial_values == nullptr)) return false;
    std::array<int32_t, 9> roles = {definition.shared_lowpass_resonance, definition.swell, definition.wobble,
                                    definition.low_cut, definition.limiter, definition.damping, definition.choke,
                                    definition.pad_buses, definition.damping_curve};
    for (int32_t role : roles)
        if (!valid_role(role, parameters)) return false;
    int32_t effects = 0;
    for (int32_t i = 0; i < definition.bus_count; i++) {
        const BusDefinition& bus = definition.buses[i];
        if (!valid_bus(bus, i, definition)) return false;
        effects += bus.effect_count;
        if (effects > kMaxEffects) return false;
    }
    return true;
}

float read_slot(const MixerKernel::Effect& effect, const float* parameters, int32_t slot, float fallback) noexcept
    [[clang::nonblocking]] {
    return slot < effect.parameter_count ? parameters[effect.parameters[slot]] : fallback;
}

void smooth_block_parameters(float* parameters, const float* targets, int32_t parameter_count, int32_t frames,
                             int32_t sample_rate) noexcept [[clang::nonblocking]] {
    // Smoothing: one exponential step per block. At small blocks the last step can round back to the same float:
    // then the value snaps, so it reaches its target exactly.
    float interpolation = 1.0f - std::exp(static_cast<float>(-frames) / (static_cast<float>(sample_rate) * kSmoothingSeconds));
    for (int32_t i = 0; i < parameter_count; i++) {
        float next = lerp(parameters[i], targets[i], interpolation);
        parameters[i] = next == parameters[i] ? targets[i] : next;
    }
}

float bus_pitch_factor(const MixerKernel::Bus* buses, const float* parameters, int32_t start_bus,
                       float key_ratio, bool bypassed) noexcept [[clang::nonblocking]] {
    if (bypassed) return 1.0f;
    float inherited = key_ratio;
    for (int32_t bus = start_bus; bus >= 0; bus = buses[bus].parent)
        inherited *= clamp_f(parameters[buses[bus].pitch], kMinBusPitch, kMaxBusPitch);
    return inherited;
}

// The change per frame that takes a value linearly from `from`, the last block's end, to `to` at this block's last frame.
float ramp_step(float from, float to, int32_t frames) noexcept [[clang::nonblocking]] {
    return (to - from) / static_cast<float>(frames);
}

// The gain a block starts from: where the last block ended (history `slot`), or `gain` when there is none to go on from
// (after configure, a bypass or a silent pad bus, or a value set at once), so a first note has its full level at once.
float ramp_start(const EffectState& state, int32_t slot, float gain) noexcept [[clang::nonblocking]] {
    return state.history[kGainsHeldHistory] > 0.0f ? state.history[slot] : gain;
}

void hold_gain(EffectState& state, int32_t slot, float gain) noexcept [[clang::nonblocking]] {
    state.history[slot] = gain;
    state.history[kGainsHeldHistory] = 1.0f;
}

// A gain that moves across the block: the history slot of its last value, its value now and its change per frame.
struct MovingGain {
    int32_t slot;
    float* gain;
    float* step;
};

// Every gain of an effect: the block starts where the last one ended (ramp_start), `step` takes it to the value it came
// with, and that value is held for the next block. All in one call: the first held gain would make the others count as held.
void start_gains(EffectState& state, int32_t frames, std::initializer_list<MovingGain> gains) noexcept
    [[clang::nonblocking]] {
    for (const MovingGain& moving : gains) {
        const float start = ramp_start(state, moving.slot, *moving.gain);
        state.history[moving.slot] = *moving.gain;
        *moving.step = ramp_step(start, *moving.gain, frames);
        *moving.gain = start;
    }
    state.history[kGainsHeldHistory] = 1.0f;
}

// The volume at rest, or moving linearly across the block, so a change makes no step at a block edge.
void attenuate(EffectState& state, float* bus, int32_t frames, float volume, float wet) noexcept [[clang::nonblocking]] {
    float gain = volume, step = 0.0f;
    start_gains(state, frames, {{kVolumeGainHistory, &gain, &step}});
    if (gain == volume) {
        for (int32_t i = 0; i < frames * 2; i++) bus[i] = safe(lerp(bus[i], bus[i] * volume, wet));
        return;
    }
    for (int32_t frame = 0; frame < frames; frame++) {
        gain += step;
        const ptrdiff_t left = static_cast<ptrdiff_t>(frame) * 2;
        bus[left] = safe(lerp(bus[left], bus[left] * gain, wet));
        bus[left + 1] = safe(lerp(bus[left + 1], bus[left + 1] * gain, wet));
    }
}

// True when every one of `count` samples is within ±`level`.
bool peak_below(const float* samples, int32_t count, float level) noexcept [[clang::nonblocking]] {
    for (int32_t i = 0; i < count; i++)
        if (std::fabs(samples[i]) >= level) return false;
    return true;
}

void mix_bus_frames(const MixerKernel::Bus& bus, const float* source, float* parent, float* output, int32_t frames,
                    int32_t channels) noexcept [[clang::nonblocking]] {
    for (int32_t frame = 0; frame < frames; frame++) {
        const ptrdiff_t src_offset = static_cast<ptrdiff_t>(frame) * 2;
        float left = bus.muted ? 0.0f : safe(source[src_offset]);
        float right = bus.muted ? 0.0f : safe(source[src_offset + 1]);
        if (parent != nullptr) {
            parent[src_offset] += left;
            parent[src_offset + 1] += right;
        } else if (bus.is_output && channels == 1) {
            output[frame] += (left + right) * .5f;
        } else if (bus.is_output) {
            const ptrdiff_t out_offset = static_cast<ptrdiff_t>(frame) * channels;
            output[out_offset] += left;
            if (channels > 1) output[out_offset + 1] += right;
        }
    }
}

bool try_process_block_effect(const MixerKernel::Effect& effect, const MixerKernel::Bus& bus_info, const float* parameters,
                              const float* targets, EffectState& state, float* bus, int32_t frames, int32_t capacity,
                              int32_t sample_rate, float wet) noexcept [[clang::nonblocking]] {
    if (effect.kind == EffectKind::Resonator) {
        std::array<float, kResonatorCount> tunes{};
        // From note to note a string follows the smoothed tuning: a jump would make its ring grow more. A target
        // without a note counts at once: smoothed, it would sweep the ring down through every lower pitch.
        for (int32_t r = 0; r < kResonatorCount; r++) {
            const int32_t slot = kResonatorTuneSlot + r;
            if (resonator_tuned(read_slot(effect, targets, slot, 0.0f), sample_rate))
                tunes[r] = read_slot(effect, parameters, slot, 0.0f);
        }
        float amount = saturate(read_slot(effect, parameters, kResonatorAmountSlot, 0.0f)), amount_step = 0.0f;
        start_gains(state, frames, {{kResonatorAmountHistory, &amount, &amount_step}});
        resonate(state, bus, frames, capacity, amount, read_slot(effect, parameters, kResonatorDecaySlot, 4.0f), tunes.data(),
                 sample_rate, amount_step);
        state.cleared = 0;
        return true;
    }
    if (effect.kind == EffectKind::ThreeBandEq) {
        std::array<float, kEqBands> db{};
        for (int32_t band = 0; band < kEqBands; band++) db[band] = read_slot(effect, parameters, band, 0.0f);
        equalize(state, bus, frames, db.data(), sample_rate);
        return true;
    }
    if (effect.kind == EffectKind::Attenuation) {
        attenuate(state, bus, frames, db_to_gain(parameters[bus_info.volume]), wet);
        return true;
    }
    return false;
}

bool run_dynamics_setup(const MixerKernel::Effect& effect, const float* parameters, EffectState& state, float* bus,
                        int32_t frames, int32_t sample_rate, DynamicsSetup& out) noexcept [[clang::nonblocking]] {
    bool duck = effect.kind == EffectKind::DuckVolume;
    float unit = duck ? kSecondsToMs : 1.0f;  // the ducker's times are in seconds
    float ratio = effect.kind == EffectKind::Compressor
                      ? kCompressorRatio
                      : clamp_f(read_slot(effect, parameters, 1, 1.0f), kDuckMinRatio, kDuckMaxRatio);
    float attack = max_f(kMinAttackMs, read_slot(effect, parameters, duck ? 2 : 1, 10.0f) * unit);
    float release = max_f(kMinReleaseMs, read_slot(effect, parameters, duck ? 3 : 2, 100.0f) * unit);
    // An external sidechain is silent; its Mix still weights the input's own detection.
    float detection = duck ? 1.0f - saturate(read_slot(effect, parameters, 6, 1.0f)) : 1.0f;
    float knee = duck ? max_f(0.0f, read_slot(effect, parameters, 5, 10.0f)) : 0.0f;
    float makeup = read_slot(effect, parameters, effect.kind == EffectKind::Compressor ? 3 : 4, 0.0f);
    out = dynamics_setup(read_slot(effect, parameters, 0, 0.0f), ratio, attack, release, detection, knee, makeup, sample_rate);
    // Skip rule: at rest (make-up 0, and ratio 1 or the level under the knee all block) only the envelope runs.
    return dynamics_rest_block(state, out, bus, frames);
}

EchoSetup prepare_echo(const MixerKernel::Effect& effect, const float* parameters, const float* targets, EffectState& state,
                       int32_t frames, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    bool tape = effect.parameter_count > kEchoModeSlot;
    float ping_pong = tape ? saturate(read_slot(effect, parameters, kEchoModeSlot, 0.0f)) : 0.0f;
    // The Time target, not the smoothed Time: the Echo makes its own one way to it, and measures that way whole.
    EchoSetup echo = echo_coefficients(
        read_slot(effect, targets, kEchoDelaySlot, 500.0f), read_slot(effect, parameters, kEchoFeedbackSlot, .5f),
        read_slot(effect, parameters, kEchoDrySlot, 1.0f), read_slot(effect, parameters, kEchoWetSlot, 1.0f),
        read_slot(effect, parameters, kEchoToneSlot, 1.0f), ping_pong, tape,
        state.delay > 0.0 ? state.history[kEchoWowHistory] : -1.0f, state.memory_floats / 2, state.phase, frames, sample_rate);
    state.history[kEchoWowHistory] = echo.wow_depth;
    if (state.delay <= 0.0) state.delay = echo.target;
    // The last block before the skip: feedback and blend go to 0, so the line goes over to the plain input the skip writes,
    // and a return starts from there.
    if (echo.wet == 0.0f) echo.feedback = echo.ping_pong = 0.0f;
    start_gains(state, frames, {{kEchoDryHistory, &echo.dry, &echo.dry_step},
                                {kEchoWetHistory, &echo.wet, &echo.wet_step},
                                {kEchoFeedbackHistory, &echo.feedback, &echo.feedback_step},
                                {kEchoPingPongHistory, &echo.ping_pong, &echo.ping_pong_step}});
    return echo;
}

FdnSetup prepare_reverb(const MixerKernel::Effect& effect, const float* parameters, EffectState& state,
                        int32_t frames, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    FdnSetup fdn = fdn_coefficients(
        read_slot(effect, parameters, kReverbSizeSlot, .5f), read_slot(effect, parameters, kReverbDecaySlot, 2.0f),
        read_slot(effect, parameters, kReverbPreDelaySlot, 20.0f), read_slot(effect, parameters, kReverbToneSlot, 1.0f),
        read_slot(effect, parameters, kReverbMixSlot, 0.0f), read_slot(effect, parameters, kReverbFreezeSlot, 0.0f),
        sample_rate, state.phase, frames, read_slot(effect, parameters, kReverbShimmerSlot, 0.0f));
    start_gains(state, frames, {{kReverbWetHistory, &fdn.wet, &fdn.wet_step},
                                {kShimmerAmountHistory, &fdn.shimmer, &fdn.shimmer_amount_step}});
    return fdn;
}

DistortionSetup prepare_distortion(const MixerKernel::Effect& effect, const float* parameters, EffectState& state,
                                   int32_t frames, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    // The trim only on a Drive change: the smoothed Drive settles within a few blocks, then the cached value serves.
    float drive = saturate(read_slot(effect, parameters, kDistortionDriveSlot, 0.0f));
    if (drive != state.history[kDistortionDriveHistory]) {
        state.history[kDistortionTrimHistory] = distortion_trim(drive);
        state.history[kDistortionDriveHistory] = drive;
    }
    DistortionSetup distortion = distortion_coefficients(
        drive, read_slot(effect, parameters, kDistortionToneSlot, 1.0f),
        read_slot(effect, parameters, kDistortionMixSlot, 1.0f), state.history[kDistortionTrimHistory], sample_rate);
    // The effective Mix moves like the other gains; after a skip from dry, so the return never clicks.
    if (state.cleared > 0) hold_gain(state, kDistortionMixHistory, 0.0f);
    start_gains(state, frames, {{kDistortionMixHistory, &distortion.mix, &distortion.mix_step}});
    return distortion;
}

ChorusSetup prepare_chorus(const MixerKernel::Effect& effect, const float* parameters, EffectState& state, int32_t frames,
                           int32_t sample_rate) noexcept [[clang::nonblocking]] {
    // The LFO advances in cycles, not time, so a Rate change never jumps its position.
    float rate = read_slot(effect, parameters, kChorusRateSlot, .8f), phase = state.history[kChorusPhaseHistory];
    ChorusSetup chorus = chorus_coefficients(read_slot(effect, parameters, kChorusMixSlot, 0.0f), rate,
                                             read_slot(effect, parameters, kChorusDepthSlot, 0.0f), phase, frames,
                                             sample_rate, state.history[kChorusSweepHistory]);
    state.history[kChorusSweepHistory] = chorus.sweep;
    state.history[kChorusPhaseHistory] =
        frac_f(phase + clamp_f(rate, 0.0f, kChorusMaxRateHz) * static_cast<float>(frames) / static_cast<float>(sample_rate));
    start_gains(state, frames, {{kChorusBlendHistory, &chorus.blend, &chorus.blend_step}});
    return chorus;
}

// A silent pad bus is at rest: the filter histories prime_cleared_effect would prime are silence instead, and
// kSettledAtRest marks the effect skipped without priming, so the next note starts as on a bus that never stopped.
void settle_filters(EffectKind kind, EffectState& state) noexcept [[clang::nonblocking]] {
    state.history[kGainsHeldHistory] = 0.0f;  // the next note starts at its gains
    int32_t count = 0;
    if (kind == EffectKind::Lowpass || kind == EffectKind::LoFi) count = 4;  // two values per channel
    if (kind == EffectKind::Distortion) count = 2;                          // the Tone low-pass per channel
    if (count == 0) return;
    for (int32_t i = 0; i < count; i++) state.history[static_cast<size_t>(i)] = 0.0f;
    state.cleared = kSettledAtRest;
}

void prime_cleared_effect(EffectKind kind, EffectState& state, const float* bus, const Biquad& filter,
                          const DistortionSetup& distortion) noexcept [[clang::nonblocking]] {
    if (kind == EffectKind::Reverb) {
        // Back before the off-time slices reached the end: the rest of the tank is cleared now, no stale tail.
        for (int32_t i = state.cleared; i < state.memory_floats; i++) state.memory[i] = 0.0f;
        // The input low cut at the current input: the empty tank is fed from 0, not with a step that its lines repeat.
        for (int32_t channel = 0; channel < 2; channel++) state.history[kReverbLowCutHistory + channel] = bus[channel];
    } else if (kind == EffectKind::Lowpass) {
        // The steady state of the current input (DC gain 1), not silence, which clicks.
        for (int32_t channel = 0; channel < 2; channel++) {
            float x = bus[channel];
            const size_t hist = static_cast<size_t>(channel) * 2;
            state.history[hist] = (1.0f - filter.b0) * x;
            state.history[hist + 1] = (filter.b2 - filter.a2) * x;
        }
    } else if (kind == EffectKind::Distortion) {
        // The Tone low-pass at the current shaped input, not silence.
        for (int32_t channel = 0; channel < 2; channel++) state.history[channel] = std::tanh(bus[channel] * distortion.gain);
    } else if (kind == EffectKind::LoFi) {
        // Low-pass at the current input, low cut from 0: the output starts at the input.
        for (int32_t channel = 0; channel < 2; channel++) {
            state.history[channel] = bus[channel];
            state.history[2 + channel] = 0.0f;
        }
    }
}

// `kGainsMove`: the gains of the Echo, the Chorus or the Reverb move across this block; at rest the loop has no work for them.
template <bool kGainsMove>
void process_effect_frames(EffectKind kind, EffectState& state, float* bus, int32_t frames, int32_t sample_rate, float wet,
                           const Biquad& filter, const DynamicsSetup& dynamics_values, EchoSetup& echo, FdnSetup& fdn,
                           DistortionSetup& distortion, ChorusSetup& chorus, const LoFiSetup& lofi) noexcept
    [[clang::nonblocking]] {
    int32_t write_wrap = kind == EffectKind::Reverb ? fdn.pre_frames
                         : state.memory_floats / 2 > 1 ? state.memory_floats / 2
                                                       : 1;
    double frame_seconds = 1.0 / sample_rate;
    for (int32_t frame = 0; frame < frames; frame++) {
        const ptrdiff_t frame_offset = static_cast<ptrdiff_t>(frame) * 2;
        float left = bus[frame_offset], right = bus[frame_offset + 1];
        float processed_left = left, processed_right = right;
        switch (kind) {
            case EffectKind::Compressor:
            case EffectKind::DuckVolume:
                dynamics_frame(state, dynamics_values, left, right, processed_left, processed_right);
                break;
            case EffectKind::Echo:
                if constexpr (kGainsMove) {
                    echo.dry += echo.dry_step;
                    echo.wet += echo.wet_step;
                    echo.ping_pong += echo.ping_pong_step;
                    // Both ends lie within the limit; the sum's rounding must not pass it.
                    echo.feedback = min_f(echo.feedback + echo.feedback_step, kEchoMaxFeedback);
                }
                echo_frame(state, echo, left, right, processed_left, processed_right);
                break;
            case EffectKind::Reverb:
                if constexpr (kGainsMove) {
                    fdn.wet += fdn.wet_step;
                    fdn.shimmer += fdn.shimmer_amount_step;
                }
                fdn_frame(state, fdn, left, right, processed_left, processed_right);
                break;
            case EffectKind::Distortion:
                distortion.mix += distortion.mix_step;
                processed_left = distort(state, distortion, left, 0);
                processed_right = distort(state, distortion, right, 1);
                break;
            case EffectKind::Chorus:
                if constexpr (kGainsMove) chorus.blend += chorus.blend_step;
                chorus_frame(state, chorus, left, right, processed_left, processed_right);
                break;
            case EffectKind::LoFi:
                lofi_frame(state, lofi, left, right, processed_left, processed_right);
                break;
            case EffectKind::Lowpass:
            case EffectKind::Highpass:
            case EffectKind::HighpassSimple:
                processed_left = filter.run(left, state.history[0], state.history[1]);
                processed_right = filter.run(right, state.history[2], state.history[3]);
                break;
            default:
                break;
        }
        bus[frame_offset] = safe(lerp(left, processed_left, wet));
        bus[frame_offset + 1] = safe(lerp(right, processed_right, wet));
        state.write = (state.write + 1) % write_wrap;
        state.phase += frame_seconds;
    }
}

int32_t memory_floats(EffectKind kind, int32_t sample_rate, int32_t capacity) noexcept {
    if (kind == EffectKind::Reverb) return fdn_memory_floats(sample_rate);
    if (kind == EffectKind::Resonator) return 2 * capacity;
    float seconds = kind == EffectKind::Echo ? kEchoLineSeconds : kind == EffectKind::Chorus ? kChorusLineSeconds : 0.0f;
    int32_t floats = static_cast<int32_t>(seconds * static_cast<float>(sample_rate)) * 2;
    return floats > 2 ? floats : 2;
}

}  // namespace

bool MixerKernel::create(const MixerDefinition& definition) noexcept {
    bool valid = valid_definition(definition);
    ZENEZING_DEBUG_CHECK(valid);
    if (!valid) return false;
    bus_count_ = definition.bus_count;
    parameter_count_ = definition.parameter_count;
    for (int32_t i = 0; i < parameter_count_; i++) parameters_[i] = targets_[i] = definition.initial_values[i];
    shared_lowpass_resonance_ = definition.shared_lowpass_resonance;
    swell_ = definition.swell;
    wobble_ = definition.wobble;
    low_cut_ = definition.low_cut;
    limiter_ = definition.limiter;
    damping_ = definition.damping;
    choke_ = definition.choke;
    pad_buses_ = definition.pad_buses;
    damping_curve_ = definition.damping_curve;
    pad_bus_count_ = 0;
    int32_t offset = 0;
    for (int32_t i = 0; i < bus_count_; i++) {
        const BusDefinition& source = definition.buses[i];
        Bus& bus = buses_[i];
        bus.parent = source.parent;
        bus.volume = source.volume_parameter;
        bus.pitch = source.pitch_parameter;
        bus.first_effect = offset;
        bus.effect_count = source.effect_count;
        bus.muted = source.muted;
        bus.is_output = source.is_output;
        bus.pad = false;
        for (int32_t e = 0; e < source.effect_count; e++) {
            const EffectDefinition& from = source.effects[e];
            Effect& effect = effects_[offset++];
            effect.kind = from.kind;
            effect.parameter_count = from.parameter_count;
            for (int32_t p = 0; p < from.parameter_count; p++) effect.parameters[p] = from.parameters[p];
            effect.mix = from.mix_parameter;
            effect.wet_mix = from.wet_mix;
            effect.bypass = from.bypass;
            if (from.kind == EffectKind::Lowpass) bus.pad = true;
        }
    }
    effect_count_ = offset;
    for (int32_t i = 0; i < bus_count_; i++)
        if (buses_[i].pad) pad_bus_count_++;
    for (int32_t i = 0; i < bus_count_; i++) {
        int32_t bus = i;
        while (bus >= 0 && !buses_[bus].is_output) bus = buses_[bus].parent;
        buses_[i].reachable = bus >= 0;
    }
    return true;
}

void MixerKernel::configure(int32_t sample_rate, int32_t max_block_frames) {
    ZENEZING_DEBUG_CHECK(sample_rate > 0);
    if (sample_rate <= 0) return;
    sample_rate_ = sample_rate;
    capacity_ = max_block_frames > 1 ? max_block_frames : 1;
    low_cut_stage_.configure(sample_rate);
    riding_limiter_stage_.configure(sample_rate);
    safety_limiter_stage_.configure(sample_rate);
    bus_buffer_.assign(static_cast<size_t>(bus_count_) * static_cast<size_t>(capacity_) * 2, 0.0f);
    size_t total = 0;
    for (int32_t i = 0; i < effect_count_; i++)
        total += static_cast<size_t>(memory_floats(effects_[i].kind, sample_rate, capacity_));
    effect_memory_.assign(total, 0.0f);
    size_t offset = 0;
    for (int32_t i = 0; i < effect_count_; i++) {
        EffectState& state = states_[i];
        state = EffectState{};
        state.memory_floats = memory_floats(effects_[i].kind, sample_rate, capacity_);
        state.memory = effect_memory_.data() + offset;
        state.noise = kNoiseSeed + static_cast<uint32_t>(i);
        offset += static_cast<size_t>(state.memory_floats);
    }
    pad_bus_silent_.fill(true);
}

void MixerKernel::end_voices() noexcept {
    for (int32_t slot = 0; slot < kVoiceCapacity; slot++) {
        Voice& voice = voices_[slot];
        if (!voice.active) continue;
        voice.active = false;
        completed_[slot] = voice.token;
    }
    active_voices_ = 0;
}

void MixerKernel::set_all_effects_bypassed(bool bypassed) noexcept [[clang::nonblocking]] {
    if (all_effects_bypassed_ == bypassed) return;
    all_effects_bypassed_ = bypassed;
    if (bypassed || effect_memory_.empty()) return;
    for (int32_t i = 0; i < effect_count_; i++) {
        EffectState& state = states_[i];
        for (int32_t j = 0; j < state.memory_floats; j++) state.memory[j] = 0.0f;
        state.history.fill(0.0f);
        state.write = 0;
        state.phase = 0.0;
        state.envelope = 0.0f;
        state.delay = 0.0;
        state.fade = 0.0f;
    }
}

void MixerKernel::set_target(int32_t parameter, float value) noexcept [[clang::nonblocking]] {
    ZENEZING_DEBUG_CHECK(valid_id(parameter, parameter_count_));
    if (!valid_id(parameter, parameter_count_) || !std::isfinite(value)) return;
    targets_[parameter] = value;
}

void MixerKernel::set_parameter_now(int32_t parameter, float value) noexcept [[clang::nonblocking]] {
    ZENEZING_DEBUG_CHECK(valid_id(parameter, parameter_count_));
    if (!valid_id(parameter, parameter_count_) || !std::isfinite(value)) return;
    parameters_[parameter] = targets_[parameter] = value;
    // At once for a gain too: every effect forgets its last block's gains, so none ramps from them.
    for (int32_t i = 0; i < effect_count_; i++) states_[i].history[kGainsHeldHistory] = 0.0f;
}

void MixerKernel::start(int32_t slot, const Voice& voice) noexcept [[clang::nonblocking]] {
    bool valid = valid_id(slot, kVoiceCapacity) && valid_id(voice.bus, bus_count_) && voice.clip.samples != nullptr &&
                 voice.channels >= 1 && voice.frequency > 0 && voice.clip.sample_count >= voice.channels &&
                 sample_rate_ > 0;
    ZENEZING_DEBUG_CHECK(valid);
    if (!valid) return;
    Voice& started = voices_[slot];
    if (!started.active) active_voices_++;
    started = voice;
    started.position = std::fmax(0.0, voice.position);
    started.elapsed = 0;
    started.released = 0;
    started.releasing = false;
    started.active = true;
    started.key_ratio = key_ratio(voice.bus);
    bool pad = buses_[voice.bus].pad;
    // Read from the targets (the newest value, as the key ratio); the all-effects bypass keeps the plain attack.
    started.attack =
        attack_frames(pad && swell_ >= 0 && !all_effects_bypassed_ && swell_on(targets_[swell_]), sample_rate_);
    // Damping and Choke act on pad voices only; the all-effects bypass skips them, as it skips Swell.
    bool pad_effects = pad && !all_effects_bypassed_;
    latch_damping(started, pad_effects && damping_ >= 0 ? targets_[damping_] : 0.0f,
                  damping_curve_ >= 0 ? targets_[damping_curve_] : 0.0f, sample_rate_);
    float choke_length = pad_effects && choke_ >= 0 ? choke_frames(targets_[choke_], sample_rate_) : 0.0f;
    if (choke_length > 0.0f) choke(choke_length);
    completed_[slot] = -voice.token;
}

void MixerKernel::release(int32_t slot, int32_t token) noexcept [[clang::nonblocking]] {
    ZENEZING_DEBUG_CHECK(valid_id(slot, kVoiceCapacity));
    if (!valid_id(slot, kVoiceCapacity)) return;
    Voice& voice = voices_[slot];
    if (!voice.active || voice.token != token || voice.releasing) return;
    begin_release(voice, max_f(kMinFadeFrames, static_cast<float>(sample_rate_) * kVoiceReleaseSeconds));
}

// Choke scope: a new note on a pad bus fades every sounding pad voice out over `frames` (any pad, every layer); other
// buses keep theirs. A voice with no frame rendered yet does not sound: it is the note being started or one of the same
// block, and the notes of a chord must not silence each other.
void MixerKernel::choke(float frames) noexcept [[clang::nonblocking]] {
    for (int32_t i = 0; i < kVoiceCapacity; i++) {
        Voice& other = voices_[i];
        if (other.active && other.elapsed > 0 && !other.releasing && buses_[other.bus].pad) begin_release(other, frames);
    }
}

DiagnosticOnset MixerKernel::take_onset(int32_t slot) noexcept [[clang::nonblocking]] {
    DiagnosticOnset onset = onsets_[slot];
    onsets_[slot] = DiagnosticOnset{};
    return onset;
}

// Every pitch shifter acts as resampling: the product of the ratios on the voice's bus chain, read from the targets
// (the newest key, not the smoothed one) and latched per voice, so a key change applies to new notes only. A wet mix
// only switches a shifter on or off (0 = off): a partly wet one applies its full ratio.
float MixerKernel::key_ratio(int32_t group) const noexcept [[clang::nonblocking]] {
    float ratio = 1.0f;
    for (int32_t bus = group; bus >= 0; bus = buses_[bus].parent) {
        const Bus& b = buses_[bus];
        for (int32_t i = b.first_effect; i < b.first_effect + b.effect_count; i++) {
            const Effect& effect = effects_[i];
            if (effect.kind != EffectKind::PitchShifter || effect.bypass || effect.parameter_count == 0 ||
                (effect.wet_mix && db_to_gain(targets_[effect.mix]) == 0.0f))
                continue;
            float value = clamp_f(targets_[effect.parameters[0]], kMinShifterRatio, kMaxShifterRatio);
            if (std::fabs(value - 1.0f) > kShifterNeutralTolerance) ratio *= value;
        }
    }
    return ratio;
}

float MixerKernel::slot_value(const Effect& effect, int32_t slot, float fallback) const noexcept [[clang::nonblocking]] {
    return slot < effect.parameter_count ? parameters_[effect.parameters[slot]] : fallback;
}

void MixerKernel::render(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]] {
    flush_denormals();
    bool valid = output != nullptr && frames >= 0 && channels >= 1;
    ZENEZING_DEBUG_CHECK(valid);
    if (!valid) return;
    for (int32_t i = 0; i < frames * channels; i++) output[i] = 0.0f;
    ZENEZING_DEBUG_CHECK(sample_rate_ > 0);
    if (sample_rate_ <= 0) return;
    // Hosts may ask for more frames than the configured block.
    for (int32_t start = 0; start < frames; start += capacity_)
        render_block(output + static_cast<ptrdiff_t>(start) * channels, start,
                     frames - start < capacity_ ? frames - start : capacity_, channels);
}

void MixerKernel::render_block(float* output, int32_t output_start, int32_t frames, int32_t channels) noexcept
    [[clang::nonblocking]] {
    for (int32_t i = 0; i < bus_count_ * capacity_ * 2; i++) bus_buffer_[i] = 0.0f;
    smooth_block_parameters(parameters_.data(), targets_.data(), parameter_count_, frames, sample_rate_);
    // Lo-Fi Wobble: one pitch factor per block for every voice, apart from the latched key ratio; exactly 1 at Wobble 0.
    float wobble = all_effects_bypassed_ || wobble_ < 0 ? 1.0f : lofi_wobble_ratio(parameters_[wobble_], wobble_seconds_);
    wobble_seconds_ += frames / static_cast<double>(sample_rate_);
    int32_t active = 0;
    std::array<bool, kMaxBuses> fed{};
    for (int32_t slot = 0; slot < kVoiceCapacity; slot++) {
        Voice& voice = voices_[slot];
        if (!voice.active) continue;
        fed[voice.bus] = true;
        float inherited_pitch =
            bus_pitch_factor(buses_.data(), parameters_.data(), voice.bus, voice.key_ratio, all_effects_bypassed_);
        double step = voice.frequency / static_cast<double>(sample_rate_) *
                      static_cast<double>(clamp_f(voice.pitch * inherited_pitch, kMinVoiceRatio, kMaxVoiceRatio)) *
                      static_cast<double>(wobble);
        render_voice(voice, step, frames, sample_rate_, bus_buffer(voice.bus), output_start, onsets_[slot]);
        if (voice.active)
            active++;
        else
            completed_[slot] = voice.token;
    }
    active_voices_ = active;
    for (int32_t group = 0; group < bus_count_; group++) render_bus(group, fed, output, frames, channels);
    low_cut_stage_.process(output, frames, channels, low_cut_ >= 0 ? saturate(parameters_[low_cut_]) : 0.0f);
    riding_limiter_stage_.process(output, frames, channels, limiter_ >= 0 ? parameters_[limiter_] : 0.0f);
    soft_clip_stage(output, frames, channels);
    safety_limiter_stage_.process(output, frames, channels);
}

// One bus's effects, then its mix into its parent or the output; `fed` marks the buses a voice or a child bus fed in
// this block.
void MixerKernel::render_bus(int32_t group, std::array<bool, kMaxBuses>& fed, float* output, int32_t frames,
                             int32_t channels) noexcept [[clang::nonblocking]] {
    const Bus& bus = buses_[group];
    // Skip rule: a bus with no path to an output is never heard.
    if (!bus.reachable) return;
    // Skip rule: a silent pad bus (see pad_bus_silent_) adds nothing; its effects skip as when off, its filters settle
    // at rest, so the next note on it starts from silence (not primed, as after an effect switch).
    if (bus.pad && !fed[group] && pad_bus_silent_[group]) {
        for (int32_t i = bus.first_effect; i < bus.first_effect + bus.effect_count; i++) {
            skip_off(effects_[i], states_[i], group * capacity_ * 2, frames);
            settle_filters(effects_[i].kind, states_[i]);
        }
        return;
    }
    for (int32_t i = bus.first_effect; i < bus.first_effect + bus.effect_count; i++) process_effect(group, i, frames);
    float* parent = bus.parent >= 0 ? bus_buffer(bus.parent) : nullptr;
    mix_bus_frames(bus, bus_buffer(group), parent, output, frames, channels);
    if (parent != nullptr) fed[bus.parent] = true;
    if (bus.pad) pad_bus_silent_[group] = !fed[group] && peak_below(bus_buffer(group), frames * 2, kSilentBusPeak);
}

int32_t MixerKernel::active_pad_buses() const noexcept [[clang::nonblocking]] {
    if (pad_bus_count_ < 1) return 1;
    if (pad_buses_ < 0) return pad_bus_count_;
    // A whole count (the Pad Buses choices); finite, as set_target skips the rest. A fraction is cut.
    float value = targets_[pad_buses_];
    if (value >= static_cast<float>(pad_bus_count_)) return pad_bus_count_;
    return value < 1.0f ? 1 : static_cast<int32_t>(value);
}

void MixerKernel::process_effect(int32_t group, int32_t index, int32_t frames) noexcept [[clang::nonblocking]] {
    const Effect& effect = effects_[index];
    EffectKind kind = effect.kind;
    if (kind == EffectKind::PitchShifter) return;  // resampling: the voice step (key ratio, latched at start)
    // Attenuation (volume and routing) stays under both bypasses.
    if (all_effects_bypassed_ && kind != EffectKind::Attenuation) return;
    if (effect.bypass && kind != EffectKind::Attenuation) return;
    EffectState& state = states_[index];
    int32_t offset = group * capacity_ * 2;
    float* bus = bus_buffer_.data() + offset;
    float wet = effect.wet_mix ? saturate(db_to_gain(parameters_[effect.mix])) : 1.0f;
    if (is_off(effect, state, group, wet)) {
        skip_off(effect, state, offset, frames);
        return;
    }
    // Parameters change only between blocks (smoothed once per block), so every value that depends on parameters
    // alone is computed once here, not per sample.
    if (try_process_block_effect(effect, buses_[group], parameters_.data(), targets_.data(), state, bus, frames,
                                 capacity_, sample_rate_, wet)) {
        return;
    }
    Biquad filter;
    if (is_biquad(kind)) filter = filter_coefficients(effect);
    DynamicsSetup dynamics_values{};
    if ((kind == EffectKind::Compressor || kind == EffectKind::DuckVolume) &&
        run_dynamics_setup(effect, parameters_.data(), state, bus, frames, sample_rate_, dynamics_values)) {
        return;
    }
    EchoSetup echo{};
    if (kind == EffectKind::Echo) echo = prepare_echo(effect, parameters_.data(), targets_.data(), state, frames, sample_rate_);
    FdnSetup fdn{};
    if (kind == EffectKind::Reverb) fdn = prepare_reverb(effect, parameters_.data(), state, frames, sample_rate_);
    DistortionSetup distortion{};
    if (kind == EffectKind::Distortion)
        distortion = prepare_distortion(effect, parameters_.data(), state, frames, sample_rate_);
    ChorusSetup chorus{};
    if (kind == EffectKind::Chorus) chorus = prepare_chorus(effect, parameters_.data(), state, frames, sample_rate_);
    LoFiSetup lofi{};
    if (kind == EffectKind::LoFi) {
        lofi = lofi_coefficients(read_slot(effect, parameters_.data(), kLoFiNoiseSlot, 0.0f),
                                 read_slot(effect, parameters_.data(), kLoFiToneSlot, 1.0f), sample_rate_);
        // The hiss follows the bus volume, whose stage (Attenuation) comes before it.
        lofi.noise *= db_to_gain(parameters_[buses_[group].volume]);
    }
    // Leaving a skip: the state each effect resumes from (filter priming), so the return never clicks.
    if (state.cleared > 0) prime_cleared_effect(kind, state, bus, filter, distortion);
    state.cleared = 0;
    if (echo.dry_step != 0.0f || echo.wet_step != 0.0f || echo.feedback_step != 0.0f || echo.ping_pong_step != 0.0f ||
        chorus.blend_step != 0.0f || fdn.wet_step != 0.0f || fdn.shimmer_amount_step != 0.0f)
        process_effect_frames<true>(kind, state, bus, frames, sample_rate_, wet, filter, dynamics_values, echo, fdn,
                                    distortion, chorus, lofi);
    else
        process_effect_frames<false>(kind, state, bus, frames, sample_rate_, wet, filter, dynamics_values, echo, fdn,
                                     distortion, chorus, lofi);
}

// The skip rules: an effect is off when its wet mix is 0 or its amount control sits at its off value; it then passes
// its input unchanged, whatever its other controls, and its per-sample work is skipped. Kinds without a rule always
// run (the dynamics have their exact rest rule in process_effect; the pitch shifter is never processed).
bool MixerKernel::is_off(const Effect& effect, const EffectState& state, int32_t group, float wet) const noexcept
    [[clang::nonblocking]] {
    constexpr float kMissing = std::numeric_limits<float>::quiet_NaN();  // a missing amount slot is never "off"
    switch (effect.kind) {
        case EffectKind::LoFi:  // two amounts (Wobble acts on the voices): off while Noise is 0 and Tone fully open
            return slot_value(effect, kLoFiNoiseSlot, 0.0f) <= 0.0f && slot_value(effect, kLoFiToneSlot, 1.0f) >= 1.0f;
        case EffectKind::Attenuation:  // volume 0 dB, and no ramp from another gain left to play
            return wet == 0.0f ||
                   (parameters_[buses_[group].volume] == 0.0f && ramp_start(state, kVolumeGainHistory, 1.0f) == 1.0f);
        case EffectKind::Lowpass:  // cutoff at or above 20 kHz
            return wet == 0.0f || slot_value(effect, 0, kMissing) >= kOffCutoffHz;
        case EffectKind::Distortion:  // Mix 0 (an entry without a Mix slot is never off by Mix), or Drive 0
            return slot_value(effect, kDistortionMixSlot, 1.0f) <= 0.0f || wet == 0.0f ||
                   slot_value(effect, kDistortionDriveSlot, kMissing) <= 0.0f;
        case EffectKind::Echo:  // wet 0, and no ramp down to it left to play
            return wet == 0.0f || (slot_value(effect, kEchoWetSlot, kMissing) == 0.0f &&
                                   ramp_start(state, kEchoWetHistory, 0.0f) == 0.0f);
        case EffectKind::Chorus:  // Mix 0, and no ramp down to it left to play
            return wet == 0.0f || (slot_value(effect, kChorusMixSlot, kMissing) <= 0.0f &&
                                   ramp_start(state, kChorusBlendHistory, 0.0f) == 0.0f);
        case EffectKind::Resonator:  // Amount 0, and no ramp down to it left to play
            return wet == 0.0f || (slot_value(effect, kResonatorAmountSlot, kMissing) <= 0.0f &&
                                   ramp_start(state, kResonatorAmountHistory, 0.0f) == 0.0f);
        case EffectKind::Reverb:  // Mix 0, and no ramp down to it left to play
            return wet == 0.0f || (slot_value(effect, kReverbMixSlot, kMissing) <= 0.0f &&
                                   ramp_start(state, kReverbWetHistory, 0.0f) == 0.0f);
        default:
            return false;
    }
}

// The state side of an effect that is off, so it resumes without stale sound: filters are primed on return
// (process_effect), Echo and Chorus keep writing the input into their line (no feedback while off: old repeats end),
// the reverb clears its memory in slices. Resonator and Reverb also forget their last gains: they return at their own
// gains, into silent strings and an empty tank.
void MixerKernel::skip_off(const Effect& effect, EffectState& state, int32_t offset, int32_t frames) noexcept
    [[clang::nonblocking]] {
    switch (effect.kind) {
        case EffectKind::Attenuation:  // the input passed unchanged: the next block ramps from unity
            hold_gain(state, kVolumeGainHistory, 1.0f);
            break;
        case EffectKind::Lowpass:
        case EffectKind::Distortion:
        case EffectKind::LoFi:
            state.cleared = 1;
            break;
        case EffectKind::Resonator:  // the rings end: no stale halo when Amount returns
            if (state.cleared == 0) state.history.fill(0.0f);
            state.cleared = 1;
            break;
        case EffectKind::Echo:
        case EffectKind::Chorus: {
            if (effect.kind == EffectKind::Echo) {
                // Echo restarts its Time glide (snap) and its repeat filters on return.
                state.delay = 0.0;
                state.fade = 0.0f;
                for (int32_t i = 0; i < 4; i++) state.history[i] = 0.0f;
                hold_gain(state, kEchoDryHistory, 1.0f);
                hold_gain(state, kEchoWetHistory, 0.0f);
            } else {
                hold_gain(state, kChorusBlendHistory, 0.0f);
                state.history[kChorusSweepHistory] = 0.0f;  // unheard while off: the taps start anew at the Depth of the return
            }
            const float* bus = bus_buffer_.data() + offset;
            // As the running effect writes it: a line that saturates only while the Echo is on would jump at both ends.
            const bool saturated = effect.kind == EffectKind::Echo;
            int32_t wrap = state.memory_floats / 2 > 1 ? state.memory_floats / 2 : 1;
            double frame_seconds = 1.0 / sample_rate_;
            for (int32_t frame = 0; frame < frames; frame++) {
                const ptrdiff_t write_offset = static_cast<ptrdiff_t>(state.write) * 2;
                const ptrdiff_t bus_offset = static_cast<ptrdiff_t>(frame) * 2;
                const float left = bus[bus_offset], right = bus[bus_offset + 1];
                state.memory[write_offset] = saturated ? echo_saturate(left) : left;
                state.memory[write_offset + 1] = saturated ? echo_saturate(right) : right;
                state.write = (state.write + 1) % wrap;
                state.phase += frame_seconds;
            }
            break;
        }
        case EffectKind::Reverb: {
            if (state.cleared == 0) state.history.fill(0.0f);
            int32_t end = state.cleared + kReverbClearSlice < state.memory_floats ? state.cleared + kReverbClearSlice
                                                                                   : state.memory_floats;
            for (int32_t i = state.cleared; i < end; i++) state.memory[i] = 0.0f;
            state.cleared = end;
            break;
        }
        default:
            break;
    }
}

// Lowpass, Highpass, HighpassSimple (fixed Butterworth Q): slot 0 frequency (Hz), slot 1 Q.
Biquad MixerKernel::filter_coefficients(const Effect& effect) const noexcept [[clang::nonblocking]] {
    float rate = static_cast<float>(sample_rate_);
    float frequency = clamp_f(slot_value(effect, 0, kFilterDefaultHz), kFilterMinHz, rate * kFilterMaxRateShare);
    float omega = 2.0f * kPi * frequency / rate, cosine = std::cos(omega), sine = std::sin(omega);
    float raw_q = slot_value(effect, 1, kButterworthQ);
    if (effect.kind == EffectKind::Lowpass && shared_lowpass_resonance_ >= 0)
        raw_q = max_f(raw_q, parameters_[shared_lowpass_resonance_]);
    float q = effect.kind == EffectKind::HighpassSimple ? kButterworthQ : clamp_f(raw_q, kMinQ, kMaxQ);
    float alpha = sine / (2.0f * q);
    bool low = effect.kind == EffectKind::Lowpass;
    float b0 = (1.0f + (low ? -cosine : cosine)) * .5f;
    float b1 = low ? 1.0f - cosine : -1.0f - cosine;
    float b2 = b0;
    float a0 = 1.0f + alpha;
    float a1 = -2.0f * cosine;
    float a2 = 1.0f - alpha;
    Biquad filter;
    filter.b0 = b0 / a0;
    filter.b1 = b1 / a0;
    filter.b2 = b2 / a0;
    filter.a1 = a1 / a0;
    filter.a2 = a2 / a0;
    return filter;
}

}  // namespace zenezing
