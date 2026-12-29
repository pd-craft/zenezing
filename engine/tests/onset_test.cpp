#include <gtest/gtest.h>

#include <cmath>
#include <vector>

#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 128;
constexpr int32_t kCallback = 192;
constexpr int32_t kBurstFrames = kRate * 5 / 1000;  // 5 ms
constexpr int32_t kWindow = kRate / 1000;           // 1 ms detector window

// A 5 ms burst of a 1 kHz sine at 0.5, then 100 ms of silence.
std::vector<float> burst_clip() {
    std::vector<float> clip(static_cast<size_t>(kBurstFrames + kRate / 10), 0.0f);
    for (int32_t n = 0; n < kBurstFrames; n++) clip[n] = .5f * static_cast<float>(std::sin(2.0 * test::kTestPi * 1000.0 * n / kRate));
    return clip;
}

VoiceStart burst_voice(const std::vector<float>& clip, int32_t id, float pitch) {
    VoiceStart voice;
    voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
    voice.channels = 1;
    voice.frequency = kRate;
    voice.bus = 0;
    voice.diagnostic_id = id;
    voice.pitch = pitch;
    return voice;
}

// Onsets heard in the output: a 1 ms window whose RMS rises above half the loudest window's after one below a tenth.
int32_t heard_onsets(const std::vector<float>& output) {
    std::vector<double> rms;
    for (size_t start = 0; start + kWindow <= output.size() / 2; start += kWindow) {
        double sum = 0.0;
        for (size_t n = start; n < start + kWindow; n++) sum += static_cast<double>(output[n * 2]) * output[n * 2];
        rms.push_back(std::sqrt(sum / kWindow));
    }
    double loudest = 0.0;
    for (double value : rms) loudest = std::fmax(loudest, value);
    int32_t count = 0;
    bool quiet = true;
    for (double value : rms) {
        if (quiet && value > .5 * loudest) {
            count++;
            quiet = false;
        } else if (value < .1 * loudest) {
            quiet = true;
        }
    }
    return count;
}

// Renders `frames` in callbacks of kCallback frames and collects every onset the kernel reports for slots 0–1.
void render(MixerKernel& kernel, int32_t frames, std::vector<float>& output, std::vector<DiagnosticOnset>& onsets) {
    std::vector<float> part(static_cast<size_t>(kCallback) * 2);
    for (int32_t done = 0; done < frames; done += kCallback) {
        kernel.render(part.data(), kCallback, 2);
        output.insert(output.end(), part.begin(), part.end());
        for (int32_t slot = 0; slot < 2; slot++) {
            DiagnosticOnset onset = kernel.take_onset(slot);
            if (onset.id != 0) onsets.push_back(onset);
        }
    }
}

TEST(Onset, OneBurstGivesOneOnset) {
    std::vector<float> clip = burst_clip();
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
    kernel->start(0, burst_voice(clip, 1, 1.0f));
    std::vector<float> output;
    std::vector<DiagnosticOnset> onsets;
    render(*kernel, kRate / 5, output, onsets);
    EXPECT_EQ(1u, onsets.size());
    EXPECT_EQ(1, heard_onsets(output));
}

// The onset names the frame, counted from its callback's start, at which the note is first heard: here in the second
// callback, past that callback's first block.
TEST(Onset, NamesTheFrameTheNoteIsFirstHeardAt) {
    constexpr int32_t first = kCallback + kBlock + 20;
    std::vector<float> clip(static_cast<size_t>(kRate / 10), .5f);
    for (int32_t n = 0; n < first; n++) clip[n] = 0.0f;
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
    kernel->start(0, burst_voice(clip, 1, 1.0f));
    std::vector<float> output;
    std::vector<DiagnosticOnset> onsets;
    render(*kernel, 2 * kCallback, output, onsets);
    EXPECT_EQ(0.0f, output[(first - 1) * 2]);
    EXPECT_NE(0.0f, output[first * 2]) << "heard";
    ASSERT_EQ(1u, onsets.size());
    EXPECT_EQ(first - kCallback, onsets[0].frame_offset);
}

// Two hits 20 ms apart: two onsets, nothing merges or swallows the second (no time-based debounce).
TEST(Onset, TwoBurstsTwentyMsApartGiveTwo) {
    std::vector<float> clip = burst_clip();
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
    kernel->start(0, burst_voice(clip, 1, 1.0f));
    std::vector<float> output;
    std::vector<DiagnosticOnset> onsets;
    render(*kernel, kRate / 50, output, onsets);  // 20 ms: 960 frames, 5 callbacks
    kernel->start(1, burst_voice(clip, 2, 1.0f));
    render(*kernel, kRate / 5, output, onsets);
    ASSERT_EQ(2u, onsets.size());
    EXPECT_EQ(1, onsets[0].id);
    EXPECT_EQ(2, onsets[1].id);
    EXPECT_EQ(2, heard_onsets(output));
}

// One note at a resampling ratio above 1 has one read position, so one onset.
TEST(Onset, PitchedNoteGivesOneOnset) {
    std::vector<float> clip = burst_clip();
    for (float pitch : {1.05f, 1.1f}) {
        std::unique_ptr<MixerKernel> kernel = test::MasterChain::neutral().build(kRate, kBlock);
        kernel->start(0, burst_voice(clip, 1, pitch));
        std::vector<float> output;
        std::vector<DiagnosticOnset> onsets;
        render(*kernel, kRate / 5, output, onsets);
        EXPECT_EQ(1u, onsets.size()) << "pitch " << pitch;
        EXPECT_EQ(1, heard_onsets(output)) << "pitch " << pitch;
    }
}

}  // namespace
}  // namespace zenezing
