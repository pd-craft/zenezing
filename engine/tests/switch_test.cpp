#include <gtest/gtest.h>

#include <cmath>
#include <string>
#include <vector>

#include "dsp/output_stage.h"
#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 128;

// A looping clip of whole cycles of a `hz` sine at `amplitude` (1 s).
std::vector<float> sine_clip(double hz, float amplitude) {
    std::vector<float> clip(kRate);
    for (int32_t n = 0; n < kRate; n++) clip[n] = amplitude * static_cast<float>(std::sin(2.0 * test::kTestPi * hz * n / kRate));
    return clip;
}

Voice looping_voice(const std::vector<float>& clip, int32_t bus) {
    Voice voice;
    voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = kRate;
    voice.bus = bus;
    voice.token = 1;
    voice.loop = true;
    return voice;
}

// Largest frame-to-frame change of the left channel of interleaved stereo, from frame `from`.
float max_step(const std::vector<float>& output, int32_t from) {
    float worst = 0.0f;
    for (size_t n = static_cast<size_t>(from) + 1; n < output.size() / 2; n++)
        worst = std::fmax(worst, std::fabs(output[n * 2] - output[(n - 1) * 2]));
    return worst;
}

void append_render(MixerKernel& kernel, int32_t frames, std::vector<float>& output) {
    std::vector<float> part(static_cast<size_t>(frames) * 2);
    kernel.render(part.data(), frames, 2);
    output.insert(output.end(), part.begin(), part.end());
}

// Largest frame-to-frame change of the left channel at a switch: from the step into `frame` to half a block after it.
float step_at(const std::vector<float>& output, int32_t frame) {
    float worst = 0.0f;
    for (int32_t n = frame; n < frame + kBlock / 2; n++)
        worst = std::fmax(worst, std::fabs(output[static_cast<size_t>(n) * 2] - output[static_cast<size_t>(n - 1) * 2]));
    return worst;
}

// The Filter leaving its skip on a steady 220 Hz sine, the cutoff stepped at once (22 kHz → 19 kHz or 5 kHz, so the
// first filtered block is also the first after the skip), and entering it again as the smoothed cutoff passes 20 kHz:
// around each switch no step above the sine's own largest step plus a small share. An unprimed filter (zero state)
// starts from b0 × the input and steps by a good part of it.
TEST(Switch, FilterLeavesItsSkipWithoutAStep) {
    constexpr float amplitude = .4f;
    constexpr float off_cutoff_hz = 20000.0f;  // the Lowpass skip: at or above this cutoff
    const float sine_step = amplitude * static_cast<float>(2.0 * test::kTestPi * 220.0 / kRate);
    std::vector<float> clip = sine_clip(220.0, amplitude);
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
    kernel->start(0, looping_voice(clip, 0));
    const int32_t cutoff_id = test::kernel_id(chain::EngineParameter::FilterCutoff, 0);  // pad bus 0's lane
    std::vector<float> output;
    append_render(*kernel, kRate / 10, output);
    std::vector<int32_t> switches;
    for (float cutoff : {19000.0f, 5000.0f, 19000.0f, 5000.0f, 5000.0f}) {
        kernel->set_parameter_now(cutoff_id, cutoff);
        switches.push_back(static_cast<int32_t>(output.size() / 2));
        // Uneven lengths, so the switches meet the sine at different phases.
        append_render(*kernel, 1000 + static_cast<int32_t>(output.size() / 2) % 97, output);
        kernel->set_target(cutoff_id, 22000.0f);
        bool entered = false;
        for (int32_t block = 0; block < 40; block++) {
            int32_t at = static_cast<int32_t>(output.size() / 2);
            append_render(*kernel, kBlock, output);
            if (!entered && kernel->parameter(cutoff_id) >= off_cutoff_hz) {
                switches.push_back(at);
                entered = true;
            }
        }
        EXPECT_TRUE(entered) << "back in the skip from " << cutoff << " Hz";
    }
    EXPECT_GT(test::peak(output, output, 0), amplitude * .9f) << "the sine sounds";
    for (int32_t frame : switches) EXPECT_LE(step_at(output, frame), sine_step * 1.25f) << "switch at frame " << frame;
    // Not asserted: the largest step of the whole run, where the smoothed cutoff moves far from one block to the next
    // (the filter's coefficients change per block).
    RecordProperty("largest_step", std::to_string(max_step(output, kRate / 100)));
}

// Low Cut switched on and off between renders of uneven lengths (so the switch lands mid-callback, at a sub-block
// start that is not a multiple of the block): the output is continuous across every block edge. A 100 Hz sine, which
// the 150 Hz Low Cut changes a lot, so a per-block step would show.
TEST(Switch, LowCutToggledMidBlockIsContinuous) {
    constexpr float amplitude = .4f;
    const float sine_step = amplitude * static_cast<float>(2.0 * test::kTestPi * 100.0 / kRate);
    std::vector<float> clip = sine_clip(100.0, amplitude);
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
    kernel->start(0, looping_voice(clip, 0));
    std::vector<float> output;
    append_render(*kernel, 4800, output);
    for (int32_t round = 0; round < 6; round++) {
        kernel->set_target(test::kernel_id(chain::EngineParameter::LowCut), round % 2 == 0 ? 1.0f : 0.0f);
        for (int32_t part : {200, 73, 1000, 4000}) append_render(*kernel, part, output);
    }
    // Low Cut on: the 100 Hz level falls (the switch acts).
    std::vector<float> left(output.size() / 2), right(output.size() / 2);
    for (size_t n = 0; n < left.size(); n++) left[n] = right[n] = output[n * 2];
    int32_t last_on = 4800 + 5 * 5273;  // the end of the fifth round (Low Cut on)
    EXPECT_LT(test::level_db(left, right, last_on - 2400, 2400), test::level_db(left, right, 2400, 2400) - 3.0);
    EXPECT_LE(max_step(output, kRate / 100), 2.0f * sine_step);
}

// Limiter set to Off while it holds the gain down: the riding gain returns to 1 as a ramp, not a snap.
TEST(Switch, LimiterOffDuringGainReductionRamps) {
    constexpr float level = .9f;
    RidingLimiterStage stage;
    stage.configure(kRate);
    std::vector<float> block(static_cast<size_t>(kBlock) * 2);
    float last = 0.0f;
    for (int32_t i = 0; i < 20; i++) {
        block.assign(block.size(), level);
        stage.process(block.data(), kBlock, 2, 2.0f);
        last = block[block.size() - 1];
    }
    EXPECT_NEAR(db_to_gain(-2.0f * kLimiterStepDb), last, 1e-5f) << "held at the -6 dB ceiling";
    float worst = 0.0f;
    bool rising = true;
    for (int32_t i = 0; i < kRate / kBlock; i++) {  // 1 s
        block.assign(block.size(), level);
        stage.process(block.data(), kBlock, 2, 0.0f);
        for (int32_t frame = 0; frame < kBlock; frame++) {
            float y = block[frame * 2];
            worst = std::fmax(worst, std::fabs(y - last));
            rising = rising && y >= last;
            last = y;
        }
    }
    // The release (100 ms) moves the gain by at most (1 − g)·(1 − r) per frame: under 1e-4 here; a snap moves 0.4.
    EXPECT_LT(worst, 1e-3f) << "largest step after Off";
    EXPECT_TRUE(rising);
    EXPECT_EQ(level, last) << "back to unity gain after 1 s";

    // The same through the kernel, with the choice set at once (no smoothing) while two voices drive the limiter.
    std::vector<float> clip(kRate, level);
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
    const int32_t limiter_id = test::kernel_id(chain::EngineParameter::Limiter);
    kernel->set_parameter_now(limiter_id, 2.0f);
    Voice voice = looping_voice(clip, 0);
    kernel->start(0, voice);
    voice.bus = 1;
    kernel->start(1, voice);
    std::vector<float> output;
    append_render(*kernel, kRate / 4, output);
    kernel->set_parameter_now(limiter_id, 0.0f);
    append_render(*kernel, kRate / 2, output);
    EXPECT_LE(max_step(output, kRate / 100), 1e-3f);
}

}  // namespace
}  // namespace zenezing
