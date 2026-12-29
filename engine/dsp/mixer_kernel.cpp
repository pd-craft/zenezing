#include "dsp/mixer_kernel.h"

#include <cstddef>
#include <type_traits>

#include "dsp/chorus.h"
#include "dsp/debug_check.h"
#include "dsp/distortion.h"
#include "dsp/dynamics.h"
#include "dsp/echo.h"
#include "dsp/equalizer.h"
#include "dsp/lofi.h"
#include "dsp/lowpass.h"
#include "dsp/moving_gain.h"
#include "dsp/pitch_shifter.h"
#include "dsp/resonator.h"
#include "dsp/reverb.h"
#include "dsp/volume.h"

namespace zenezing {

namespace {

constexpr float kSmoothingSeconds = .005f;      // parameter smoothing time constant, applied once per block
constexpr uint32_t kNoiseSeed = 0x9E3779B9u;    // Lo-Fi noise seed (non-zero; plus the effect index)
constexpr int32_t kMinEffectMemory = 2;  // floats, for an effect that asks for no memory
constexpr float kSilentBusPeak = 1e-6f;  // −120 dBFS: an unfed pad bus whose block stays below this has rung out

bool valid_id(int32_t id, int32_t count) noexcept [[clang::nonblocking]] { return id >= 0 && id < count; }
bool valid_role(int32_t id, int32_t count) noexcept [[clang::nonblocking]] { return id == kNoParameter || valid_id(id, count); }

// The one place that names every effect: calls `use` with the struct of `kind`. Each case compiles `use` for its effect, so
// nothing is looked up or called through a pointer; without a default the compiler names a kind that has no case.
// Not marked nonblocking, as configure uses it too: the compiler checks each `use` that is.
template <typename Use>
void with_effect(EffectKind kind, const Use& use) noexcept {
    switch (kind) {
        case EffectKind::Attenuation:
            use(Attenuation{});
            break;
        case EffectKind::Lowpass:
            use(Lowpass{});
            break;
        case EffectKind::Distortion:
            use(Distortion{});
            break;
        case EffectKind::Echo:
            use(Echo{});
            break;
        case EffectKind::Chorus:
            use(Chorus{});
            break;
        case EffectKind::PitchShifter:
            use(PitchShifter{});
            break;
        case EffectKind::DuckVolume:
            use(DuckVolume{});
            break;
        case EffectKind::Reverb:
            use(Reverb{});
            break;
        case EffectKind::Resonator:
            use(Resonator{});
            break;
        case EffectKind::LoFi:
            use(LoFi{});
            break;
        case EffectKind::ThreeBandEq:
            use(ThreeBandEq{});
            break;
    }
}

// An effect leaves out the functions it has no work for: true when its struct has the one named.
template <typename Type, typename = void>
constexpr bool kHasMemory = false;
template <typename Type>
constexpr bool kHasMemory<Type, std::void_t<decltype(&Type::memory_floats)>> = true;
template <typename Type, typename = void>
constexpr bool kHasSkip = false;
template <typename Type>
constexpr bool kHasSkip<Type, std::void_t<decltype(&Type::skip)>> = true;
template <typename Type, typename = void>
constexpr bool kHasSettle = false;
template <typename Type>
constexpr bool kHasSettle<Type, std::void_t<decltype(&Type::settle)>> = true;

bool valid_effect(const EffectDefinition& effect, int32_t parameters) noexcept [[clang::nonblocking]] {
    int32_t kind = static_cast<int32_t>(effect.kind);
    if (kind < 0 || kind > static_cast<int32_t>(EffectKind::ThreeBandEq)) return false;
    int32_t slots_read = 0;
    with_effect(effect.kind, [&](auto type) noexcept [[clang::nonblocking]] { slots_read = decltype(type)::kSlotCount; });
    if (effect.parameter_count < slots_read || effect.parameter_count > kMaxEffectParameters ||
        (effect.parameter_count > 0 && effect.parameters == nullptr))
        return false;
    for (int32_t p = 0; p < effect.parameter_count; p++)
        if (!valid_id(effect.parameters[p], parameters)) return false;
    return true;
}

bool valid_bus(const BusDefinition& bus, int32_t bus_index, const MixerDefinition& definition) noexcept
    [[clang::nonblocking]] {
    int32_t parameters = definition.parameter_count;
    // A parent mixed before its child would lose the child's sound; the order also rules out a parent cycle.
    if (bus.parent != -1 && (bus.parent <= bus_index || bus.parent >= definition.bus_count)) return false;
    if (bus.pad && bus_index > 0 && !definition.buses[bus_index - 1].pad) return false;
    if (!valid_id(bus.volume_parameter, parameters) || !valid_id(bus.pitch_parameter, parameters)) return false;
    if (bus.effect_count < 0 || (bus.effect_count > 0 && bus.effects == nullptr)) return false;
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
        float left = safe(source[src_offset]);
        float right = safe(source[src_offset + 1]);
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

int32_t memory_floats(EffectKind kind, int32_t sample_rate, int32_t capacity) noexcept {
    int32_t floats = kMinEffectMemory;
    with_effect(kind, [&](auto type) noexcept {
        using Type = decltype(type);
        if constexpr (kHasMemory<Type>) floats = Type::memory_floats(sample_rate, capacity);
    });
    return floats;
}

// The state side of an effect that is off, so it resumes without stale sound: filters are primed on return (their run).
template <typename Type>
void skip_off(EffectState& state, const float* bus, int32_t frames, int32_t sample_rate) noexcept [[clang::nonblocking]] {
    if constexpr (std::is_invocable_v<decltype(Type::skip), EffectState&, const float*, int32_t, int32_t>)
        Type::skip(state, bus, frames, sample_rate);
    else
        Type::skip(state, bus, frames);
}

// A block of a silent pad bus: the effect skips as when off, but at rest. Its filter histories are silence, and
// kSettledAtRest keeps the next note from counting as a return from a switch, where a Distortion fades in from dry: the
// note starts as on a bus that never stopped.
void rest_effect(EffectKind kind, EffectState& state, const float* bus, int32_t frames, int32_t sample_rate) noexcept
    [[clang::nonblocking]] {
    with_effect(kind, [&](auto type) noexcept [[clang::nonblocking]] {
        using Type = decltype(type);
        if constexpr (kHasSkip<Type>) skip_off<Type>(state, bus, frames, sample_rate);
        state.history[kGainsHeldHistory] = 0.0f;  // the next note starts at its gains
        if constexpr (kHasSettle<Type>) Type::settle(state);
    });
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
        bus.is_output = source.is_output;
        bus.pad = source.pad;
        if (bus.pad) pad_bus_count_++;
        for (int32_t e = 0; e < source.effect_count; e++) {
            const EffectDefinition& from = source.effects[e];
            Effect& effect = effects_[offset++];
            effect.kind = from.kind;
            for (int32_t p = 0; p < from.parameter_count; p++) effect.parameters[p] = from.parameters[p];
            // The volume belongs to the bus, not to the effect's own list.
            if (from.kind == EffectKind::Attenuation) effect.parameters[kVolumeSlot] = source.volume_parameter;
        }
    }
    effect_count_ = offset;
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
    for (Voice& voice : voices_) voice.active = false;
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

void MixerKernel::start(int32_t slot, const VoiceStart& order) noexcept [[clang::nonblocking]] {
    bool valid = valid_id(slot, kVoiceCapacity) && valid_id(order.bus, bus_count_) && order.clip.samples != nullptr &&
                 order.channels >= 1 && order.frequency > 0 && order.clip.sample_count >= order.channels && sample_rate_ > 0;
    ZENEZING_DEBUG_CHECK(valid);
    if (!valid) return;
    Voice& started = voices_[slot];
    if (!started.active) active_voices_++;
    started = Voice{};
    started.clip = order.clip;
    started.channels = order.channels;
    started.frequency = order.frequency;
    started.frames = order.end_frames;
    started.bus = order.bus;
    started.gain = order.gain;
    started.pitch = order.pitch;
    started.diagnostic_id = order.diagnostic_id;
    started.active = true;
    started.key_ratio = key_ratio(order.bus);
    bool pad = buses_[order.bus].pad;
    // Read from the targets (the newest value, as the key ratio); the all-effects bypass keeps the plain attack.
    started.attack =
        attack_frames(pad && swell_ >= 0 && !all_effects_bypassed_ && swell_on(targets_[swell_]), sample_rate_);
    // Damping and Choke act on pad voices only; the all-effects bypass skips them, as it skips Swell.
    bool pad_effects = pad && !all_effects_bypassed_;
    latch_damping(started, pad_effects && damping_ >= 0 ? targets_[damping_] : 0.0f,
                  damping_curve_ >= 0 ? targets_[damping_curve_] : 0.0f, sample_rate_);
    float choke_length = pad_effects && choke_ >= 0 ? choke_frames(targets_[choke_], sample_rate_) : 0.0f;
    if (choke_length > 0.0f) choke(choke_length);
}

void MixerKernel::release(int32_t slot) noexcept [[clang::nonblocking]] {
    ZENEZING_DEBUG_CHECK(valid_id(slot, kVoiceCapacity));
    if (!valid_id(slot, kVoiceCapacity)) return;
    Voice& voice = voices_[slot];
    if (!voice.active || voice.releasing) return;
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
// (the newest key, not the smoothed one) and latched per voice, so a key change applies to new notes only.
float MixerKernel::key_ratio(int32_t group) const noexcept [[clang::nonblocking]] {
    float ratio = 1.0f;
    for (int32_t bus = group; bus >= 0; bus = buses_[bus].parent) {
        const Bus& b = buses_[bus];
        for (int32_t i = b.first_effect; i < b.first_effect + b.effect_count; i++) {
            const Effect& effect = effects_[i];
            if (effect.kind == EffectKind::PitchShifter) ratio *= PitchShifter::ratio(slot_reader(effect));
        }
    }
    return ratio;
}

SlotReader MixerKernel::slot_reader(const Effect& effect) const noexcept [[clang::nonblocking]] {
    return SlotReader{effect.parameters.data(), parameters_.data(), targets_.data()};
}

void MixerKernel::render(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]] {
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
        if (voice.active) active++;
    }
    active_voices_ = active;
    for (int32_t group = 0; group < bus_count_; group++) render_bus(group, fed, output, frames, channels);
    low_cut_stage_.process(output, frames, channels, low_cut_ >= 0 ? saturate(parameters_[low_cut_]) : 0.0f);
    riding_limiter_stage_.process(output, frames, channels, limiter_ >= 0 ? parameters_[limiter_] : 0.0f);
    cut_at_full_scale(output, frames, channels);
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
        for (int32_t i = bus.first_effect; i < bus.first_effect + bus.effect_count; i++)
            rest_effect(effects_[i].kind, states_[i], bus_buffer(group), frames, sample_rate_);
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
    // Attenuation (volume and routing) stays under the all-effects bypass.
    if (all_effects_bypassed_ && effect.kind != EffectKind::Attenuation) return;
    EffectState& state = states_[index];
    float* bus = bus_buffer(group);
    const SlotReader slots = slot_reader(effect);
    with_effect(effect.kind, [&](auto type) noexcept [[clang::nonblocking]] {
        using Type = decltype(type);
        // The skip rule: an effect is off when its amount control sits at its off value; it then passes its input
        // unchanged, whatever its other controls, and its per-sample work is skipped. One without the rule always runs.
        if constexpr (kHasSkip<Type>) {
            if (Type::off(slots, state)) {
                skip_off<Type>(state, bus, frames, sample_rate_);
                return;
            }
        }
        // Parameters change only between blocks (smoothed once per block), so every value that depends on parameters
        // alone is computed once per block, not per sample.
        if constexpr (std::is_same_v<Type, Lowpass>)
            Type::run(slots, state, bus, frames, capacity_, sample_rate_,
                      shared_lowpass_resonance_ >= 0 ? parameters_[shared_lowpass_resonance_] : 0.0f);
        else if constexpr (std::is_same_v<Type, LoFi>)
            Type::run(slots, state, bus, frames, capacity_, sample_rate_, parameters_[buses_[group].volume]);
        else if constexpr (!std::is_same_v<Type, PitchShifter>)  // that one acts on the voices (key_ratio)
            Type::run(slots, state, bus, frames, capacity_, sample_rate_);
    });
}

}  // namespace zenezing
