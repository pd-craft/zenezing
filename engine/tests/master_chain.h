// Test scaffolding: the instrument chain of the chain definition (nine pad buses into the output bus), at
// its start values (the catalogue defaults) or with chosen parameters changed. Values are kernel parameter values.
#pragma once

#include <cstdint>
#include <memory>
#include <vector>

#include "chain/chain_definition.h"
#include "dsp/mixer_kernel.h"

namespace zenezing::test {

// The kernel parameter of an engine parameter's lane.
int32_t kernel_id(chain::EngineParameter parameter, int32_t lane = 0);

struct MasterChain {
    std::vector<float> values;  // one per kernel parameter

    // Sets every lane of an engine parameter.
    void set(chain::EngineParameter parameter, float value);

    // The start state: the chain definition's start values.
    static MasterChain defaults();
    // The start state with Output Volume 0 dB, Output EQ Treble 0 dB and the Limiter off: every effect neutral, so
    // the chain passes its input unchanged.
    static MasterChain neutral();
    // Every effect on (for load and timing): filter, drives, echo, chorus, pitch slot, resonator, reverb with Shimmer,
    // Lo-Fi, EQs, the Compressor, Low Cut and Limiter.
    static MasterChain active();

    // A configured kernel holding this chain at these values, and flush-to-zero set on the calling thread, as the engine
    // sets it before it renders the kernel. Not real-time.
    std::unique_ptr<MixerKernel> build(int32_t sample_rate, int32_t block_frames) const;
};

// The kernel's index of the output bus's effect at `position` (0 = Attenuation … 10 = DuckVolume).
int32_t master_effect(int32_t position);

// `clip` played `times` times in a row: a held sound for a voice, which plays its clip once.
std::vector<float> repeated(const std::vector<float>& clip, int32_t times);
// A sine of `hz` (a whole number, so its seconds join) at `amplitude`: 8 s at 48 kHz, longer than any test holds a voice.
std::vector<float> sine_clip(double hz, float amplitude);
// A mono 48 kHz clip on `bus` at its own pitch; append_render fails when the clip is too short to hold.
VoiceStart held_voice(const std::vector<float>& clip, int32_t bus);
// Renders `frames` frames at the end of `output` (interleaved stereo); every sounding voice must be held through them.
void append_render(MixerKernel& kernel, int32_t frames, std::vector<float>& output);
// Largest frame-to-frame change of the left channel of interleaved stereo, from frame `from`.
float max_step(const std::vector<float>& output, int32_t from);
// The jump onto frame `frame` (at least 2 frames before it and one after) of one channel of interleaved stereo: how far its
// step is from the mean of the steps before and after it. About 0 in a smooth signal, the whole of a jump.
float jump_at(const std::vector<float>& output, size_t frame, int32_t channel);

// A sustained sine under a gain (0–1) that adds an effect's wet signal to it, in `chain`.
struct GainMove {
    float wet_peak = 0.0f;      // the wet signal at gain 1, sounding on
    // The largest jump at a block edge, less what the gain's even way across the block needs: over changes at once (on from
    // the skip, up, down and off into it), and over a drag of 5 % per 16 ms up and down (0 when a block is longer).
    float jump_excess = 0.0f, drag_excess = 0.0f;
};
// The gain moved by set_target.
GainMove move_gain(MasterChain chain, chain::EngineParameter gain, double hz, float amplitude, int32_t block);

}  // namespace zenezing::test
