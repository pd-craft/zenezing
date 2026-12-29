// The mixer kernel: voices into buses, each bus's effect chain, buses into their parents and the output, then the
// output stage. Pure DSP (no OS, Oboe or JNI); the audio thread owns it once rendering starts.
#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <vector>

#include "dsp/effect_state.h"
#include "dsp/mixer_definition.h"
#include "dsp/output_stage.h"
#include "dsp/slot_reader.h"
#include "dsp/voice.h"

namespace zenezing {

constexpr int32_t kVoiceCapacity = 512;  // the voice pool; a note with no free voice is dropped, never stolen
// Fixed capacities of a chain, above what the instrument chain uses (chain/chain_definition.cpp).
constexpr int32_t kMaxBuses = 64;
constexpr int32_t kMaxEffects = 192;
constexpr int32_t kMaxParameters = 1024;
constexpr int32_t kMaxEffectParameters = 16;

// Large (fixed arrays for every capacity): allocate it on the heap.
class MixerKernel {
public:
    struct Bus {
        int32_t parent, volume, pitch, first_effect, effect_count;
        bool is_output;
        // False when no parent chain leads to an output bus: never heard, so rendering skips its effects and mixing.
        bool reachable;
        bool pad;
    };

    struct Effect {
        EffectKind kind;
        std::array<int32_t, kMaxEffectParameters> parameters;  // by slot; create filled every slot the effect reads
    };

    // Copies the chain and the initial parameter values. False, and the kernel unchanged, when the definition is
    // invalid (an id out of range, a parent that does not come after its child, a pad bus after another bus, an effect
    // with fewer slots than it reads, a capacity exceeded, an unknown effect kind). Not real-time.
    bool create(const MixerDefinition& definition) noexcept;
    // Allocates the effect memory and the bus buffers for `sample_rate` and blocks of up to `max_block_frames`, and
    // resets the effect and output-stage state. Not real-time (allocates).
    void configure(int32_t sample_rate, int32_t max_block_frames);
    // Not real-time; only while no render runs: ends every voice at once, with no fade.
    void end_voices() noexcept;

    // Everything below: audio thread only once rendering starts.

    // Overwrites `output` (interleaved, `channels` per frame) with `frames` rendered frames; any frame count, cut into
    // blocks of at most the configured size. The caller sets the thread's float mode first (flush_denormals); without it
    // a decaying tail slows down and its last bits differ.
    void render(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]];
    // The value a parameter smooths toward (5 ms time constant per block); a non-finite value is skipped.
    void set_target(int32_t parameter, float value) noexcept [[clang::nonblocking]];
    // Starts a voice in `slot` (the caller owns slot allocation); a pad voice with Choke on fades every pad voice
    // that has rendered a frame.
    void start(int32_t slot, const VoiceStart& order) noexcept [[clang::nonblocking]];
    // Releases the voice sounding in `slot`; nothing when the slot is free or its voice is already releasing.
    void release(int32_t slot) noexcept [[clang::nonblocking]];
    // The diagnostic all-effects bypass: only attenuation, routing and the output stage stay. Returning to wet
    // starts every effect from empty history, so nothing from before the bypass comes back.
    void set_all_effects_bypassed(bool bypassed) noexcept [[clang::nonblocking]];
    // Returns and clears the slot's onset (id 0 = none in this render).
    DiagnosticOnset take_onset(int32_t slot) noexcept [[clang::nonblocking]];

    const Voice& voice(int32_t slot) const noexcept [[clang::nonblocking]] { return voices_[slot]; }
    // Voices sounding now: started and not yet ended.
    int32_t active_voices() const noexcept [[clang::nonblocking]] { return active_voices_; }
    // The pad buses a new voice goes to: the pad_buses role's target (a whole count) kept within 1 and the chain's pad
    // buses (buses 0 onwards); every pad bus without the role. Voices already sounding keep their bus.
    int32_t active_pad_buses() const noexcept [[clang::nonblocking]];

    // Public for the tests only (rendering itself uses process_effect and bus_buffer).

    // Sets a parameter's value and target at once, with no smoothing.
    void set_parameter_now(int32_t parameter, float value) noexcept [[clang::nonblocking]];
    float parameter(int32_t id) const noexcept [[clang::nonblocking]] { return parameters_[id]; }
    float target(int32_t id) const noexcept [[clang::nonblocking]] { return targets_[id]; }
    const EffectState& effect_state(int32_t effect) const noexcept [[clang::nonblocking]] { return states_[effect]; }
    // One effect of one bus over `frames` frames of that bus's buffer (rendering's per-effect step).
    void process_effect(int32_t group, int32_t index, int32_t frames) noexcept [[clang::nonblocking]];
    // Interleaved stereo, as many frames as the configured block.
    float* bus_buffer(int32_t bus) noexcept [[clang::nonblocking]] {
        return bus_buffer_.data() + static_cast<ptrdiff_t>(bus) * capacity_ * 2;
    }

private:
    void render_block(float* output, int32_t output_start, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]];
    void choke(float frames) noexcept [[clang::nonblocking]];
    float key_ratio(int32_t group) const noexcept [[clang::nonblocking]];
    SlotReader slot_reader(const Effect& effect) const noexcept [[clang::nonblocking]];
    void render_bus(int32_t group, std::array<bool, kMaxBuses>& fed, float* output, int32_t frames,
                    int32_t channels) noexcept [[clang::nonblocking]];

    // Chain (set by create; read only afterwards).
    std::array<Bus, kMaxBuses> buses_{};
    std::array<Effect, kMaxEffects> effects_{};
    int32_t bus_count_ = 0, effect_count_ = 0, parameter_count_ = 0;
    int32_t shared_lowpass_resonance_ = kNoParameter, swell_ = kNoParameter, wobble_ = kNoParameter,
            low_cut_ = kNoParameter, limiter_ = kNoParameter, damping_ = kNoParameter, choke_ = kNoParameter,
            pad_buses_ = kNoParameter, damping_curve_ = kNoParameter;
    int32_t pad_bus_count_ = 0;

    // Audio state: audio thread only once rendering starts.
    std::array<float, kMaxParameters> parameters_{};  // smoothed values
    std::array<float, kMaxParameters> targets_{};
    std::array<Voice, kVoiceCapacity> voices_{};
    std::array<DiagnosticOnset, kVoiceCapacity> onsets_{};
    int32_t active_voices_ = 0;
    // Per pad bus: no voice fed its last rendered block and that block's output stayed below the silence level, so
    // its effects have rung out; it is skipped until a voice feeds it again.
    std::array<bool, kMaxBuses> pad_bus_silent_{};
    std::array<EffectState, kMaxEffects> states_{};
    std::vector<float> effect_memory_;  // every effect's ring, sized by configure, never resized while rendering
    std::vector<float> bus_buffer_;     // bus_count × capacity × 2, sized by configure
    int32_t sample_rate_ = 0, capacity_ = 0;
    bool all_effects_bypassed_ = false;
    double wobble_seconds_ = 0.0;  // running time of the Lo-Fi Wobble's random drift (s)
    LowCutStage low_cut_stage_;
    RidingLimiterStage riding_limiter_stage_;
};

}  // namespace zenezing
