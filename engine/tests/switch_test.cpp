#include <gtest/gtest.h>

#include <cmath>
#include <string>
#include <vector>

#include "dsp/echo.h"
#include "dsp/output_stage.h"
#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 128;

using test::append_render;
using test::held_voice;
using test::max_step;
using test::sine_clip;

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
    kernel->start(0, held_voice(clip, 0));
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

// Volume moved by a set_target under a ringing 220 Hz sine, at 96 and 128 frame blocks: from each block's last frame
// before it to its own end no step above what the block needs: the sine's own largest step at the louder of its two
// gains, plus the gain's even way across the block. One gain per block steps at the worst phase (host-asan, 2026-12-28, 128
// frames) by .027 from 2 to 1 dB, .068 to -1, .219 to -10 and .097 back to 2, where the sine's own largest step at 2 dB is
// .0145. With the ways into and out of the 0 dB skip.
TEST(Switch, VolumeMovesWithoutAStepAtABlockEdge) {
    constexpr float amplitude = .4f;
    constexpr float rounding = 1e-5f;
    constexpr int32_t rounds = 24, moving_blocks = 40;
    const double omega = 2.0 * test::kTestPi * 220.0 / kRate;
    const std::vector<float> clip = sine_clip(220.0, amplitude);
    const int32_t volume = test::kernel_id(chain::EngineParameter::MasterVolume);
    struct Change {
        float from_db, to_db;
    };
    for (int32_t block : {96, 128}) {
        for (Change change : {Change{2.0f, 1.0f}, Change{2.0f, -1.0f}, Change{2.0f, -10.0f}, Change{-10.0f, 2.0f},
                              Change{0.0f, -10.0f}, Change{-10.0f, 0.0f}}) {
            std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, block);
            kernel->start(0, held_voice(clip, 0));
            float worst_step = 0.0f, worst_excess = -1.0f;
            for (int32_t round = 0; round < rounds; round++) {
                kernel->set_parameter_now(volume, change.from_db);
                std::vector<float> output;
                // Uneven lengths, so the change meets the sine at different phases.
                append_render(*kernel, 1000 + round * 37, output);
                kernel->set_target(volume, change.to_db);
                for (int32_t i = 0; i < moving_blocks; i++) {
                    const double before = db_to_gain(kernel->parameter(volume));
                    const int32_t start = static_cast<int32_t>(output.size() / 2);
                    append_render(*kernel, block, output);
                    const double after = db_to_gain(kernel->parameter(volume));
                    const double needed = amplitude * (omega * std::fmax(before, after) + std::fabs(after - before) / block);
                    const float step = max_step(output, start - 1);
                    worst_step = std::fmax(worst_step, step);
                    worst_excess = std::fmax(worst_excess, step - static_cast<float>(needed));
                }
                EXPECT_NEAR(change.to_db, kernel->parameter(volume), 1e-3f) << "the change is over";
            }
            EXPECT_GT(worst_step, 0.0f) << "the sine sounds";
            EXPECT_LE(worst_excess, rounding) << change.from_db << " to " << change.to_db << " dB, block " << block
                                              << ": largest step " << worst_step;
        }
    }
}

// The first block of a note has the Volume's full level at once: nothing fades in from a gain no block has played. Fresh
// from configure (a start or a reopen), back from the all-effects bypass, on a pad bus back from its silent skip, and
// after a value set at once, each sample equals the note where the last block had this gain already.
TEST(Switch, NoteAfterAStartHasTheFullVolumeAtOnce) {
    constexpr float level = .4f;
    const std::vector<float> clip = sine_clip(220.0, level), silence(kRate);
    const int32_t volume = test::kernel_id(chain::EngineParameter::MasterVolume);
    const int32_t pad_volume = chain::definition().buses[0].volume_parameter;
    auto quiet_kernel = [&]() {
        std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
        kernel->set_parameter_now(volume, -10.0f);
        kernel->set_parameter_now(pad_volume, -6.0f);
        return kernel;
    };
    auto first_block = [&](MixerKernel& kernel) {
        std::vector<float> output;
        kernel.start(0, held_voice(clip, 0));
        append_render(kernel, kBlock, output);
        return output;
    };
    std::vector<float> played;

    // The reference: a silent voice in another slot keeps the pad bus running, so both stages play this gain already.
    std::unique_ptr<MixerKernel> running = quiet_kernel();
    running->start(1, held_voice(silence, 0));
    append_render(*running, 10 * kBlock, played);
    const std::vector<float> expected = first_block(*running);
    EXPECT_GT(test::peak(expected, expected, 0), level * db_to_gain(-16.0f) * .9f) << "the note sounds";

    std::unique_ptr<MixerKernel> fresh = quiet_kernel();
    EXPECT_EQ(expected, first_block(*fresh)) << "fresh from configure";

    std::unique_ptr<MixerKernel> skipped = quiet_kernel();
    append_render(*skipped, 10 * kBlock, played);
    EXPECT_EQ(expected, first_block(*skipped)) << "after the silent skip";

    std::unique_ptr<MixerKernel> bypassed = quiet_kernel();
    append_render(*bypassed, 10 * kBlock, played);
    bypassed->set_all_effects_bypassed(true);
    append_render(*bypassed, 10 * kBlock, played);
    bypassed->set_all_effects_bypassed(false);
    EXPECT_EQ(expected, first_block(*bypassed)) << "after the bypass";

    std::unique_ptr<MixerKernel> set = quiet_kernel();
    set->set_parameter_now(volume, 2.0f);
    append_render(*set, 10 * kBlock, played);
    set->set_parameter_now(volume, -10.0f);
    EXPECT_EQ(expected, first_block(*set)) << "after a value set at once";
}

// The first block of a note has the Distortion it is set to at once, not a way from dry or from what the pad bus last
// played: fresh from configure, on a bus whose Mix moved while it was silent, and back from the all-effects bypass. Each
// sample equals the note where the last block had this Mix already.
TEST(Switch, NoteOnASilentPadBusHasItsDistortionAtOnce) {
    const std::vector<float> clip = sine_clip(220.0, .4f), silence(kRate);
    const int32_t mix = test::kernel_id(chain::EngineParameter::DistortionMix);
    test::MasterChain chain = test::MasterChain::neutral();
    chain.set(chain::EngineParameter::DistortionDrive, .8f);
    chain.set(chain::EngineParameter::DistortionMix, 1.0f);
    auto first_block = [&](MixerKernel& kernel) {
        std::vector<float> output;
        kernel.start(0, held_voice(clip, 0));
        append_render(kernel, kBlock, output);
        return output;
    };
    std::vector<float> played;

    // The reference: a silent voice in another slot keeps the pad bus running.
    std::unique_ptr<MixerKernel> running = chain.build(kRate, kBlock);
    running->start(1, held_voice(silence, 0));
    append_render(*running, 10 * kBlock, played);
    const std::vector<float> expected = first_block(*running);

    std::unique_ptr<MixerKernel> fresh = chain.build(kRate, kBlock);
    EXPECT_EQ(expected, first_block(*fresh)) << "fresh from configure";

    chain.set(chain::EngineParameter::DistortionMix, .2f);
    std::unique_ptr<MixerKernel> moved = chain.build(kRate, kBlock);
    EXPECT_NE(expected, first_block(*moved)) << "the Mix is heard";
    moved->end_voices();
    moved->set_target(mix, 1.0f);
    append_render(*moved, kRate, played);
    ASSERT_EQ(1.0f, moved->parameter(mix));
    EXPECT_EQ(expected, first_block(*moved)) << "moved while the bus was silent";

    running->end_voices();
    running->set_all_effects_bypassed(true);
    append_render(*running, 10 * kBlock, played);
    running->set_all_effects_bypassed(false);
    EXPECT_EQ(expected, first_block(*running)) << "after the bypass";
}

// Back from the all-effects bypass every effect starts empty: the next note is, sample for sample, the one of a kernel just
// configured. Before the bypass a loud note fed every line, tank and level follower and a new Delay Time was crossfading.
TEST(Switch, NothingFromBeforeTheBypassComesBack) {
    const std::vector<float> loud = sine_clip(220.0, .8f), clip = sine_clip(330.0, .2f);
    const int32_t time = test::kernel_id(chain::EngineParameter::DelayTime);
    constexpr float kTimeMs = 10.0f;  // shorter than the crossfade, so one left over is heard
    static_assert(kTimeMs < kEchoJumpFadeMs);
    test::MasterChain chain = test::MasterChain::active();
    // They keep running through the bypass: the hiss and the Wobble's drift, and the output stage.
    for (chain::EngineParameter parameter : {chain::EngineParameter::LoFiNoise, chain::EngineParameter::LoFiWobble,
                                             chain::EngineParameter::LowCut, chain::EngineParameter::Limiter})
        chain.set(parameter, 0.0f);
    chain.set(chain::EngineParameter::DelayTime, kTimeMs);
    auto note = [&](MixerKernel& kernel) {
        std::vector<float> output;
        kernel.start(0, held_voice(clip, 0));
        append_render(kernel, kRate / 2, output);
        return output;
    };
    std::unique_ptr<MixerKernel> fresh = chain.build(kRate, kBlock);
    const std::vector<float> expected = note(*fresh);
    EXPECT_GT(test::peak(expected, expected, 0), .05f) << "the note sounds";

    std::unique_ptr<MixerKernel> returned = chain.build(kRate, kBlock);
    std::vector<float> played;
    returned->set_parameter_now(time, 200.0f);
    returned->start(0, held_voice(loud, 0));
    append_render(*returned, kRate / 2, played);
    returned->set_target(time, 400.0f);
    append_render(*returned, kBlock, played);
    returned->end_voices();
    returned->set_all_effects_bypassed(true);
    returned->set_parameter_now(time, kTimeMs);
    append_render(*returned, kBlock, played);
    returned->set_all_effects_bypassed(false);
    EXPECT_EQ(expected, note(*returned));
}

// Low Cut switched on and off between renders of uneven lengths (so the switch lands mid-callback, at a sub-block
// start that is not a multiple of the block): the output is continuous across every block edge. A 100 Hz sine, which
// the 150 Hz Low Cut changes a lot, so a per-block step would show.
TEST(Switch, LowCutToggledMidBlockIsContinuous) {
    constexpr float amplitude = .4f;
    const float sine_step = amplitude * static_cast<float>(2.0 * test::kTestPi * 100.0 / kRate);
    std::vector<float> clip = sine_clip(100.0, amplitude);
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
    kernel->start(0, held_voice(clip, 0));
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
        stage.process(block.data(), kBlock, 2, 6.0f);
        last = block[block.size() - 1];
    }
    EXPECT_NEAR(db_to_gain(-6.0f), last, 1e-5f) << "held at the -6 dB ceiling";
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
    // The release moves the gain by at most (1 − g)·(1 − r) per frame: under 2e-4 here; a snap moves 0.4.
    EXPECT_LT(worst, 1e-3f) << "largest step after Off";
    EXPECT_TRUE(rising);
    EXPECT_EQ(level, last) << "back to unity gain after 1 s";

    // The same through the kernel, with the depth set at once (no smoothing) while two voices drive the limiter.
    std::vector<float> clip(kRate, level);
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
    const int32_t limiter_id = test::kernel_id(chain::EngineParameter::Limiter);
    kernel->set_parameter_now(limiter_id, 6.0f);
    VoiceStart voice = held_voice(clip, 0);
    kernel->start(0, voice);
    voice.bus = 1;
    kernel->start(1, voice);
    std::vector<float> output;
    append_render(*kernel, kRate / 4, output);
    kernel->set_parameter_now(limiter_id, 0.0f);
    append_render(*kernel, kRate / 2, output);
    EXPECT_LE(max_step(output, kRate / 100), 1e-3f);
}

// The ceiling lowered under a lasting sum far above it, at 96 and 128 frame blocks: the level follows it down evenly across
// each block. One ceiling per block steps at its first frame (host, 2026-12-28, 128 frames, Off to -6 dB: by .25).
TEST(Switch, LimiterCeilingComesDownWithoutAStepAtABlockEdge) {
    struct Move {
        float from_db, to_db;
    };
    const std::vector<float> clip(kRate, .8f);
    for (int32_t block : {96, 128}) {
        for (const Move move : {Move{0.0f, 1.0f}, Move{0.0f, 6.0f}, Move{1.0f, 3.0f}, Move{1.0f, 6.0f}, Move{3.0f, 6.0f}}) {
            SCOPED_TRACE(testing::Message() << move.from_db << " to " << move.to_db << " dB, block " << block);
            test::MasterChain chain = test::MasterChain::neutral();
            chain.set(chain::EngineParameter::Limiter, move.from_db);
            std::unique_ptr<MixerKernel> kernel = chain.build(kRate, block);
            for (int32_t pad = 0; pad < 4; pad++) kernel->start(pad, held_voice(clip, pad));
            std::vector<float> output;
            append_render(*kernel, block * 100, output);
            EXPECT_NEAR(db_to_gain(-move.from_db), output.back(), 1e-5f) << "held at the first ceiling";
            kernel->set_target(test::kernel_id(chain::EngineParameter::Limiter), move.to_db);
            append_render(*kernel, kRate / 2, output);
            EXPECT_NEAR(db_to_gain(-move.to_db), output.back(), 1e-5f) << "held at the second ceiling";
            const float way = db_to_gain(-move.from_db) - db_to_gain(-move.to_db);
            EXPECT_LE(max_step(output, block * 99), way / static_cast<float>(block) + 1e-5f);
        }
    }
}

// Off, then the -1 dB step while the gain is still on its way back from -6 dB: it goes on rising to what -1 dB needs.
TEST(Switch, LimiterOnAgainWhileTheGainIsStillDownMakesNoStep) {
    constexpr float level = .9f;
    RidingLimiterStage stage;
    stage.configure(kRate);
    std::vector<float> block(static_cast<size_t>(kBlock) * 2);
    float last = 0.0f, worst = 0.0f;
    bool rising = true;
    auto play = [&](float depth_db, int32_t blocks) {
        for (int32_t i = 0; i < blocks; i++) {
            block.assign(block.size(), level);
            stage.process(block.data(), kBlock, 2, depth_db);
            for (int32_t frame = 0; frame < kBlock; frame++) {
                float y = block[frame * 2];
                worst = std::fmax(worst, std::fabs(y - last));
                rising = rising && y >= last;
                last = y;
            }
        }
    };
    play(6.0f, 20);
    ASSERT_NEAR(db_to_gain(-6.0f), last, 1e-5f) << "held at the -6 dB ceiling";
    worst = 0.0f;
    rising = true;
    play(0.0f, 5);
    ASSERT_LT(last, .7f) << "the gain is still down";
    play(1.0f, kRate / kBlock);
    EXPECT_LT(worst, 1e-3f) << "largest step";
    EXPECT_TRUE(rising);
    EXPECT_NEAR(db_to_gain(-1.0f), last, 1e-4f) << "at the -1 dB ceiling after 1 s";

    // The same through the kernel, which smooths the depth, with two voices whose sum is over 0 dBFS.
    std::vector<float> clip(kRate, level);
    test::MasterChain chain = test::MasterChain::neutral();
    chain.set(chain::EngineParameter::Limiter, 6.0f);
    std::unique_ptr<MixerKernel> kernel = chain.build(kRate, kBlock);
    const int32_t limiter_id = test::kernel_id(chain::EngineParameter::Limiter);
    kernel->start(0, held_voice(clip, 0));
    kernel->start(1, held_voice(clip, 1));
    std::vector<float> output;
    append_render(*kernel, kRate / 4, output);
    kernel->set_target(limiter_id, 0.0f);
    append_render(*kernel, 5 * kBlock, output);
    kernel->set_target(limiter_id, 1.0f);
    append_render(*kernel, kRate / 2, output);
    EXPECT_LE(max_step(output, kRate / 100), 1e-3f);
    EXPECT_NEAR(db_to_gain(-1.0f), output.back(), 1e-4f);
}

}  // namespace
}  // namespace zenezing
