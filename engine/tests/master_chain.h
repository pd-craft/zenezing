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
    // Lo-Fi, EQs, both compressor stages, Low Cut and Limiter.
    static MasterChain active();

    // A configured kernel holding this chain at these values. Not real-time.
    std::unique_ptr<MixerKernel> build(int32_t sample_rate, int32_t block_frames) const;
};

// The kernel's index of the output bus's effect at `position` (0 = Attenuation … 11 = DuckVolume).
int32_t master_effect(int32_t position);

}  // namespace zenezing::test
