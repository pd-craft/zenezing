#include <gtest/gtest.h>

#include <algorithm>
#include <array>
#include <cmath>
#include <functional>
#include <limits>
#include <memory>
#include <vector>

#include "dsp/resonator.h"
#include "kernel_bus.h"
#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = test::KernelBus::kRate;

// The kernel's Resonator at Amount 1 with one resonator tuned to `hz`: `input` on both sides (mono sum = input);
// `output` gets each frame's ring, (output − input) / (wet headroom × kResonatorOutputGain).
void run(float hz, float decay, int32_t frames, const std::function<float(int32_t)>& input,
         const std::function<void(int32_t, float)>& output) {
    std::vector<float> slots(kResonatorTuneSlot + kResonatorCount, 0.0f);
    slots[kResonatorAmountSlot] = 1.0f;
    slots[kResonatorDecaySlot] = decay;
    slots[kResonatorTuneSlot] = hz;
    test::KernelBus bus(EffectKind::Resonator, slots);
    std::vector<float> x(static_cast<size_t>(frames));
    for (int32_t n = 0; n < frames; n++) x[n] = input(n);
    std::vector<float> left = x, right = x;
    bus.process(left.data(), right.data(), 0, frames);
    const float wet = kWetHeadroom * kResonatorOutputGain;
    int32_t uneven = 0;
    for (int32_t n = 0; n < frames; n++) {
        if (left[n] != right[n]) uneven++;
        output(n, (left[n] - x[n]) / wet);
    }
    EXPECT_EQ(0, uneven) << "frames where the ring differs between the sides";
}

TEST(Resonator, CoefficientsRingAtPitchAndDecay) {
    for (float hz : {146.832f, 440.0f, 1760.0f}) {
        // A sine at the resonator's pitch: after the build-up the ring sits at about the input's level (constant peak gain).
        double at_pitch = 0.0;
        run(hz, .5f, 2 * kRate, [hz](int32_t n) { return static_cast<float>(std::sin(2.0 * test::kTestPi * hz * n / kRate)); },
            [&](int32_t n, float y) {
                if (n >= kRate) at_pitch = std::fmax(at_pitch, std::fabs(y));
            });
        EXPECT_NEAR(1.0, at_pitch, .05) << "hz=" << hz;
        // An octave away it stays below -26 dB even at the shortest Decay.
        double off = 0.0;
        run(hz, .5f, 2 * kRate,
            [hz](int32_t n) { return static_cast<float>(std::sin(2.0 * test::kTestPi * hz * 2 * n / kRate)); },
            [&](int32_t n, float y) {
                if (n >= kRate) off = std::fmax(off, std::fabs(y));
            });
        EXPECT_LT(off, .05) << "hz=" << hz;
    }

    // An impulse rings down by 60 dB over the Decay time: a window starting at Decay holds ~60 dB less energy than the first.
    for (float decay : {.5f, 4.0f, 15.0f}) {
        int32_t window = kRate / 50, end = static_cast<int32_t>(decay * kRate);
        double first = 0.0, last = 0.0;
        run(440.0f, decay, end + window, [](int32_t n) { return n == 0 ? 1.0f : 0.0f; }, [&](int32_t n, float y) {
            if (n < window)
                first += static_cast<double>(y) * y;
            else if (n >= end)
                last += static_cast<double>(y) * y;
        });
        double db = 10.0 * std::log10(last / first);
        EXPECT_NEAR(-60.0, db, 1.5) << "decay=" << decay;
    }

    // No note (0 Hz), below 20 Hz, NaN or above 0.45 × the rate: off.
    for (float hz : {0.0f, 19.0f, std::numeric_limits<float>::quiet_NaN(), kRate * .46f}) {
        Float3 c = resonator_coefficients(hz, 4.0f, kRate);
        EXPECT_TRUE(c.x == 0.0f && c.y == 0.0f && c.z == 0.0f) << "hz=" << hz;
    }
}

constexpr float kDecay = 4.0f;
constexpr int32_t kPhases = 32;

// Largest sample and largest sample-to-sample step of a span.
struct Extent {
    float peak = 0.0f, step = 0.0f;
};

Extent extent(const std::vector<float>& ring, size_t from, size_t to) {
    Extent result;
    for (size_t n = from; n < to; n++) {
        result.peak = std::fmax(result.peak, std::fabs(ring[n]));
        if (n > 0) result.step = std::fmax(result.step, std::fabs(ring[n] - ring[n - 1]));
    }
    return result;
}

// String 0 ringing freely (no input) from level 1 at `hz` and a phase, through resonate() itself.
class FreeRing {
public:
    FreeRing(float hz, double phase) {
        state_.memory = memory_.data();
        state_.memory_floats = static_cast<int32_t>(memory_.size());
        state_.history[0] = static_cast<float>(std::sin(phase));
        state_.history[1] = static_cast<float>(std::sin(phase - 2.0 * test::kTestPi * hz / kRate));
    }

    // Appends `frames` frames of the ring in one block with the string tuned to `hz` (0 = no note).
    void render(float hz, int32_t frames) {
        std::array<float, kResonatorCount> tunes{};
        tunes[0] = hz;
        std::vector<float> bus(static_cast<size_t>(frames) * 2);
        resonate(state_, bus.data(), frames, kCapacity, 1.0f, kDecay, tunes.data(), kRate);
        for (int32_t n = 0; n < frames; n++) ring.push_back(bus[static_cast<size_t>(n) * 2] / (kWetHeadroom * kResonatorOutputGain));
    }

    std::vector<float> ring;

private:
    static constexpr int32_t kCapacity = 1024;
    std::vector<float> memory_ = std::vector<float>(static_cast<size_t>(kCapacity) * 2);
    EffectState state_;
};

// The string's note goes away on a free ring: from there no sample and no step above the free ring's own, and silence
// after one block. A cut steps by up to the whole level (35 times the ring's own step at 220 Hz).
TEST(Resonator, StringThatLosesItsNoteFadesOut) {
    for (int32_t block : {96, 128}) {
        for (float hz : {220.0f, 440.0f, 880.0f}) {
            for (int32_t p = 0; p < kPhases; p++) {
                FreeRing string(hz, 2.0 * test::kTestPi * p / kPhases);
                string.render(hz, 960);
                for (int32_t i = 0; i < 4; i++) string.render(0.0f, block);
                Extent before = extent(string.ring, 0, 960), after = extent(string.ring, 960, string.ring.size());
                EXPECT_GT(before.peak, .95f) << "the string rings";
                EXPECT_LE(after.peak, before.peak) << "hz=" << hz << " phase=" << p << " block=" << block;
                EXPECT_LE(after.step, before.step) << "hz=" << hz << " phase=" << p << " block=" << block;
                EXPECT_EQ(0.0f, extent(string.ring, 960 + static_cast<size_t>(block) + 1, string.ring.size()).peak);
            }
        }
    }
}

// The fade is the same however the callback cuts it into blocks, a new note given during it waits for its end, and
// the string then starts clean: nothing sounds without an input.
TEST(Resonator, FadeDoesNotDependOnTheBlocks) {
    constexpr size_t start = 960;
    auto faded = [](const std::vector<int32_t>& blocks, float next_hz) {
        FreeRing string(440.0f, 1.0);
        string.render(440.0f, static_cast<int32_t>(start));
        for (size_t i = 0; i < blocks.size(); i++) string.render(i == 0 ? 0.0f : next_hz, blocks[i]);
        return string.ring;
    };
    const std::vector<float> whole = faded({384}, 0.0f);
    EXPECT_GT(extent(whole, start, start + 48).peak, .5f) << "the fade sounds";
    const std::vector<std::vector<int32_t>> cuts = {{96, 96, 192}, {128, 128, 128}, {64, 128, 192}, {1, 7, 40, 80, 256}};
    for (const std::vector<int32_t>& blocks : cuts) {
        for (float next_hz : {0.0f, 330.0f}) {
            const std::vector<float> cut = faded(blocks, next_hz);
            ASSERT_EQ(whole.size(), cut.size());
            for (size_t n = start; n < whole.size(); n++)
                ASSERT_NEAR(whole[n], cut[n], 1e-6f) << "frame " << n - start << ", first block " << blocks[0] << ", next " << next_hz;
        }
    }
}

// The instrument chain with every other effect neutral and string 0 ringing on after a sine at its pitch; its tuning
// target then moves to `to_hz` as the app sends it. `lead` frames shift the phase at the change. Returns the largest
// sample and step after the change relative to the free ring's before it.
Extent retune_in_chain(float from_hz, float to_hz, int32_t lead, int32_t block) {
    test::MasterChain chain = test::MasterChain::neutral();
    chain.set(chain::EngineParameter::ResonatorAmount, 1.0f);
    chain.set(chain::EngineParameter::ResonatorDecay, kDecay);
    const int32_t tune = test::kernel_id(chain::EngineParameter::ResonatorTune, 0);
    chain.values[static_cast<size_t>(tune)] = from_hz;
    std::unique_ptr<MixerKernel> kernel = chain.build(kRate, block);
    std::vector<float> clip(kRate / 5);
    for (size_t n = 0; n < clip.size(); n++)
        clip[n] = .2f * static_cast<float>(std::sin(2.0 * test::kTestPi * from_hz * static_cast<double>(n) / kRate));
    Voice voice;
    voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = kRate;
    voice.token = 1;
    kernel->start(0, voice);
    std::vector<float> ring;
    auto render = [&](int32_t frames) {
        std::vector<float> output(static_cast<size_t>(frames) * 2);
        kernel->render(output.data(), frames, 2);
        for (int32_t n = 0; n < frames; n++) ring.push_back(output[static_cast<size_t>(n) * 2]);
    };
    render(static_cast<int32_t>(clip.size()) + kRate / 20 + lead);
    const size_t change = ring.size();
    kernel->set_target(tune, to_hz);
    render(kRate / 10);
    Extent before = extent(ring, change - kRate / 100, change), after = extent(ring, change, ring.size());
    EXPECT_GT(before.peak, .01f) << "the string rings";
    return {after.peak / before.peak, after.step / before.step};
}

// The worst of retune_in_chain over phases spread evenly on one period of `from_hz`.
Extent worst_retune_in_chain(float from_hz, float to_hz, int32_t block) {
    constexpr int32_t phases = 8;
    Extent worst;
    for (int32_t p = 0; p < phases; p++) {
        Extent result = retune_in_chain(from_hz, to_hz, static_cast<int32_t>(kRate / from_hz * static_cast<float>(p) / phases), block);
        worst = {std::fmax(worst.peak, result.peak), std::fmax(worst.step, result.step)};
    }
    return worst;
}

// As a kit loads: the tuning target goes to 0 under a ringing string.
TEST(Resonator, KitUnderARingingStringAddsNoThump) {
    for (int32_t block : {96, 128}) {
        for (float hz : {220.0f, 440.0f, 880.0f}) {
            Extent worst = worst_retune_in_chain(hz, 0.0f, block);
            EXPECT_LE(worst.peak, 1.0f) << "hz=" << hz << " block=" << block;
            EXPECT_LE(worst.step, 1.0f) << "hz=" << hz << " block=" << block;
        }
    }
}

// From note to note the string follows the smoothed tuning. An octave down, the worst case, the ring grows by up to
// 1.65 that way; a jump to the new tuning at a block's edge doubles it.
TEST(Resonator, OctaveDownGrowsLessThanAJump) {
    for (float hz : {220.0f, 440.0f, 880.0f}) {
        Extent worst = worst_retune_in_chain(hz, hz * .5f, 128);
        EXPECT_LE(worst.peak, 1.7f) << "hz=" << hz;
        EXPECT_LE(worst.step, 1.05f) << "hz=" << hz;
    }
}

// Amount moved under a sustained sine at a string's pitch, off and on included.
TEST(Resonator, AmountMovesWithoutAStepAtABlockEdge) {
    test::MasterChain chain = test::MasterChain::neutral();
    chain.values[static_cast<size_t>(test::kernel_id(chain::EngineParameter::ResonatorTune, 0))] = 220.0f;
    for (int32_t block : {96, 128, 8192}) {
        const test::GainMove move = test::move_gain(chain, chain::EngineParameter::ResonatorAmount, 220.0, .3f, block);
        EXPECT_GT(move.wet_peak, .03f) << "the string rings";
        EXPECT_LE(move.jump_excess, 1e-5f) << "block " << block;
        EXPECT_LE(move.drag_excess, 1e-5f) << "drag, block " << block;
    }
}

}  // namespace
}  // namespace zenezing
