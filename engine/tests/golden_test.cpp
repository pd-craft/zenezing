#include <gtest/gtest.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <memory>
#include <string>
#include <vector>

#include "core/engine.h"
#include "master_chain.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 128;
// The stated tolerance: samples are hashed after rounding to this step (2^-16, about -96 dBFS), so a change below it
// (another compiler's multiply-add fusing) leaves the hash alone while any audible change moves it.
constexpr double kQuantum = 1.0 / 65536.0;
// The hash of the default chain's output for the fixed clips below; recorded from this test's own output on the host
// build (x86-64 clang, 2026-12-28). Re-record only for an intended change of the sound, and say so in the commit.
constexpr uint64_t kGoldenHash = 1063426979053376307ull;

// FNV-1a: takes the low `bytes` bytes of `value` into `hash`.
constexpr uint64_t kHashStart = 1469598103934665603ull;
void add_to_hash(uint64_t& hash, uint64_t value, int32_t bytes) {
    for (int32_t byte = 0; byte < bytes; byte++) {
        hash ^= (value >> (byte * 8)) & 0xFFu;
        hash *= 1099511628211ull;
    }
}

// The fixed clips: a seeded noise burst and a decaying 330 Hz tone, each 0.5 s.
struct Clips {
    std::vector<float> noise = test::noise(kRate / 2, .5f, 2024);
    std::vector<float> tone = std::vector<float>(kRate / 2);
    Clips() {
        for (int32_t n = 0; n < kRate / 2; n++)
            tone[n] = .7f * static_cast<float>(std::exp(-4.0 * n / kRate) * std::sin(2.0 * test::kTestPi * 330.0 * n / kRate));
    }
};

// FNV-1a over the quantised samples of 1 s of the default chain playing the clips on two pads (one an octave down).
uint64_t render_hash(const Clips& clips) {
    std::unique_ptr<MixerKernel> kernel = test::MasterChain::defaults().build(kRate, kBlock);
    VoiceStart voice;
    voice.channels = 1;
    voice.frequency = kRate;
    voice.clip = ClipView{clips.noise.data(), static_cast<int32_t>(clips.noise.size())};
    voice.bus = 2;
    kernel->start(0, voice);
    voice.clip = ClipView{clips.tone.data(), static_cast<int32_t>(clips.tone.size())};
    voice.bus = 6;
    voice.pitch = .5f;
    kernel->start(1, voice);
    std::vector<float> output(static_cast<size_t>(kRate) * 2);
    kernel->render(output.data(), kRate, 2);
    uint64_t hash = kHashStart;
    for (float sample : output) add_to_hash(hash, static_cast<uint64_t>(std::llround(sample / kQuantum)), 8);
    return hash;
}

TEST(Golden, DefaultChainHashIsStable) {
    Clips clips;
    uint64_t hash = render_hash(clips);
    RecordProperty("hash", std::to_string(hash));
    EXPECT_EQ(kGoldenHash, hash) << "the default chain's output changed; hash now " << hash;
    EXPECT_EQ(hash, render_hash(clips)) << "a repeated run differs";
}

TEST(Golden, OneSampleChangeFailsTheHash) {
    Clips clips;
    uint64_t hash = render_hash(clips);
    clips.noise[1000] += .01f;
    EXPECT_NE(hash, render_hash(clips)) << "one input sample 0.01 larger";
}

// Every effect of the instrument, bit for bit: the engine plays kParts through its own API, so the case holds whatever the
// kernel looks like inside. The output bus's Distortion is not reached: no engine parameter drives it, so it is always off.
// The hash of the samples' raw bits, recorded from this test's own output on the host builds (x86-64 clang and glibc,
// 2026-12-29); another maths library may round sin, exp, pow or tanh differently. Re-record only for an intended change of
// the sound, and say so in the commit.
// RealtimeSanitizer has a hash of its own: without it clang turns the Lo-Fi Tone's pow(8, x) into exp2(3 x), under it the pow
// stays, and the two differ in the last bits at some x (dsp/lofi.cpp lofi_coefficients).
#if __has_feature(realtime_sanitizer)
constexpr uint64_t kEveryEffectHash = 12272405549579807691ull;
#else
constexpr uint64_t kEveryEffectHash = 8940950185384825754ull;
#endif

using chain::EngineParameter;

// A parameter's new value; lane k gets value + k * per_lane.
struct Move {
    EngineParameter parameter;
    float value, per_lane = 0.0f;
};

// A stretch of playing: the moves at its start, then a note on each of `pads` in turn.
struct Part {
    const char* name;
    std::vector<Move> moves;
    std::vector<int32_t> pads;
    int32_t frames;
    bool release_first = false;  // all notes off at its start
};

const std::vector<int32_t> kEveryPad = {0, 1, 2, 3, 4, 5, 6, 7, 8};

const std::vector<Part> kParts = {
    {"every effect on",
     {{EngineParameter::PadBuses, 9.0f},
      {EngineParameter::FilterCutoff, 1500.0f, 700.0f},
      {EngineParameter::FilterResonance, 1.0f, .2f},
      {EngineParameter::DistortionDrive, .1f, .05f},
      {EngineParameter::DistortionTone, .7f},
      {EngineParameter::DistortionMix, .8f},
      {EngineParameter::MasterVolume, -9.0f},
      {EngineParameter::MasterPitchShift, 1.25f},
      {EngineParameter::MasterFineTune, 1.01f},
      {EngineParameter::InputEqBass, 3.0f},
      {EngineParameter::InputEqMid, -2.0f},
      {EngineParameter::InputEqTreble, 2.0f},
      {EngineParameter::LoFiWobble, .5f},
      {EngineParameter::LoFiNoise, .4f},
      {EngineParameter::LoFiTone, .6f},
      {EngineParameter::DelayTime, 120.0f},
      {EngineParameter::DelayFeedback, .6f},
      {EngineParameter::DelayMix, .5f},
      {EngineParameter::DelayTone, .6f},
      {EngineParameter::ChorusRate, 1.2f},
      {EngineParameter::ChorusDepth, .6f},
      {EngineParameter::ChorusMix, .5f},
      {EngineParameter::ResonatorAmount, .5f},
      {EngineParameter::ResonatorDecay, 1.5f},
      {EngineParameter::ResonatorTune, 220.0f, 40.0f},
      {EngineParameter::ReverbSize, .4f},
      {EngineParameter::ReverbDecay, 1.5f},
      {EngineParameter::ReverbPreDelay, 15.0f},
      {EngineParameter::ReverbTone, .7f},
      {EngineParameter::ReverbMix, .5f},
      {EngineParameter::ShimmerAmount, .4f},
      {EngineParameter::OutputEqBass, -2.0f},
      {EngineParameter::OutputEqMid, 1.0f},
      {EngineParameter::OutputEqTreble, 3.0f},
      {EngineParameter::CompressorThreshold, -24.0f},
      {EngineParameter::CompressorRatio, 4.0f},
      {EngineParameter::CompressorMakeup, 12.0f},
      {EngineParameter::CompressorSidechain, .2f},
      {EngineParameter::CompressorAttack, .005f},
      {EngineParameter::CompressorRelease, .08f},
      {EngineParameter::LowCut, 1.0f},
      {EngineParameter::Limiter, 6.0f}},
     kEveryPad,
     kRate / 2},
    {"every value elsewhere, Damping without a hold",
     {{EngineParameter::Damping, .25f},
      {EngineParameter::DampingCurve, 0.0f},
      {EngineParameter::FilterCutoff, 6000.0f, -500.0f},
      {EngineParameter::FilterResonance, 3.0f, -.2f},
      {EngineParameter::DistortionDrive, .6f, -.06f},
      {EngineParameter::DistortionTone, .4f},
      {EngineParameter::DistortionMix, .5f},
      {EngineParameter::MasterVolume, -6.0f},
      {EngineParameter::MasterPitchShift, .8f},
      {EngineParameter::MasterFineTune, .99f},
      {EngineParameter::InputEqBass, -3.0f},
      {EngineParameter::InputEqMid, 2.0f},
      {EngineParameter::InputEqTreble, -1.0f},
      {EngineParameter::LoFiWobble, .9f},
      {EngineParameter::LoFiNoise, .2f},
      {EngineParameter::LoFiTone, .8f},
      {EngineParameter::DelayTime, 150.0f},
      {EngineParameter::DelayFeedback, .4f},
      {EngineParameter::DelayMix, .7f},
      {EngineParameter::DelayTone, .9f},
      {EngineParameter::ChorusRate, 3.0f},
      {EngineParameter::ChorusDepth, .2f},
      {EngineParameter::ChorusMix, .8f},
      {EngineParameter::ResonatorAmount, .8f},
      {EngineParameter::ResonatorDecay, .7f},
      {EngineParameter::ResonatorTune, 440.0f, -25.0f},
      {EngineParameter::ReverbSize, .6f},
      {EngineParameter::ReverbDecay, 3.0f},
      {EngineParameter::ReverbPreDelay, 30.0f},
      {EngineParameter::ReverbTone, .3f},
      {EngineParameter::ReverbMix, .7f},
      {EngineParameter::ShimmerAmount, .8f},
      {EngineParameter::OutputEqBass, 2.0f},
      {EngineParameter::OutputEqMid, -3.0f},
      {EngineParameter::OutputEqTreble, -2.0f},
      {EngineParameter::CompressorThreshold, -18.0f},
      {EngineParameter::CompressorRatio, 2.0f},
      {EngineParameter::CompressorMakeup, 15.0f},
      {EngineParameter::CompressorSidechain, 0.0f},
      {EngineParameter::CompressorAttack, .02f},
      {EngineParameter::CompressorRelease, .2f},
      {EngineParameter::Limiter, 5.0f}},
     kEveryPad,
     kRate / 2},
    {"Echo to Ping-Pong with a Time jump, Reverb frozen, Choke",
     {{EngineParameter::DelayMode, 1.0f},
      {EngineParameter::DelayTime, 280.0f},
      {EngineParameter::ReverbFreeze, 1.0f},
      {EngineParameter::Damping, 0.0f},
      {EngineParameter::Choke, 30.0f}},
     kEveryPad,
     kRate / 2},
    // An amount smoothed down to 0 reaches it after about 0.45 s; only then is its effect skipped, for the rest of the part.
    {"every effect off, Swell",
     {{EngineParameter::FilterSwell, 1.0f},
      {EngineParameter::Choke, 0.0f},
      {EngineParameter::FilterCutoff, 22000.0f},
      {EngineParameter::DistortionDrive, 0.0f},
      {EngineParameter::MasterVolume, 0.0f},
      {EngineParameter::MasterPitchShift, 1.0f},
      {EngineParameter::MasterFineTune, 1.0f},
      {EngineParameter::InputEqBass, 0.0f},
      {EngineParameter::InputEqMid, 0.0f},
      {EngineParameter::InputEqTreble, 0.0f},
      {EngineParameter::LoFiWobble, 0.0f},
      {EngineParameter::LoFiNoise, 0.0f},
      {EngineParameter::LoFiTone, 1.0f},
      {EngineParameter::DelayMix, 0.0f},
      {EngineParameter::ChorusMix, 0.0f},
      {EngineParameter::ResonatorAmount, 0.0f},
      {EngineParameter::ReverbMix, 0.0f},
      {EngineParameter::OutputEqBass, 0.0f},
      {EngineParameter::OutputEqMid, 0.0f},
      {EngineParameter::OutputEqTreble, 0.0f},
      {EngineParameter::CompressorRatio, 1.0f},
      {EngineParameter::CompressorMakeup, 0.0f},
      {EngineParameter::LowCut, 0.0f},
      {EngineParameter::Limiter, 0.0f}},
     kEveryPad,
     kRate / 2},
    {"every effect on again under the ringing notes, Damping with its longest hold",
     {{EngineParameter::FilterSwell, 0.0f},
      {EngineParameter::Damping, .3f},
      {EngineParameter::DampingCurve, 2.0f},
      {EngineParameter::ReverbFreeze, 0.0f},
      {EngineParameter::DelayMode, 0.0f},
      {EngineParameter::FilterCutoff, 2500.0f, 300.0f},
      {EngineParameter::DistortionDrive, .3f},
      {EngineParameter::MasterVolume, -9.0f},
      {EngineParameter::InputEqMid, 3.0f},
      {EngineParameter::LoFiTone, .5f},
      {EngineParameter::DelayMix, .5f},
      {EngineParameter::ChorusMix, .5f},
      {EngineParameter::ResonatorAmount, .5f},
      {EngineParameter::ReverbMix, .5f},
      {EngineParameter::OutputEqMid, 2.0f},
      {EngineParameter::CompressorRatio, 4.0f},
      {EngineParameter::CompressorMakeup, 12.0f},
      {EngineParameter::LowCut, 1.0f},
      {EngineParameter::Limiter, 6.0f}},
     kEveryPad,
     kRate / 2},
    {"all notes off, the pad buses fall silent", {}, {}, kRate / 4, true},
    {"notes after the silence", {}, {0, 4, 8}, kRate / 4},
};

// Interleaved stereo, 0.5 s at 44.1 kHz, so every voice resamples: a decaying `hz` tone left, seeded noise right.
Clip golden_clip(double hz, uint32_t seed) {
    constexpr int32_t rate = 44100, frames = rate / 2;
    const std::vector<float> right = test::noise(frames, .3f, seed);
    Clip clip;
    clip.samples = std::make_unique<float[]>(static_cast<size_t>(frames) * 2);
    for (int32_t n = 0; n < frames; n++) {
        const double seconds = static_cast<double>(n) / rate;
        clip.samples[n * 2] = .5f * static_cast<float>(std::exp(-4.0 * seconds) * std::sin(2.0 * test::kTestPi * hz * seconds));
        clip.samples[n * 2 + 1] = right[n] * static_cast<float>(std::exp(-8.0 * seconds));
    }
    clip.frames = clip.end_frames = frames;
    clip.channels = 2;
    clip.sample_rate = rate;
    return clip;
}

// kParts played one after the other; interleaved stereo.
std::vector<float> render_every_effect() {
    // Two sub-blocks of unlike length per callback; a part's notes come one every fourth callback.
    constexpr int32_t callback_frames = 200, note_callbacks = 4;
    std::unique_ptr<Engine> engine = Engine::create(chain::kTableFingerprint, kRate, kBlock);
    BankLayout layout;
    const int32_t clips[] = {engine->register_clip(golden_clip(220.0, 2024)), engine->register_clip(golden_clip(330.0, 2025))};
    for (int32_t pad = 0; pad < kMaxPadCount; pad++) layout[pad].fill(LayerClip{clips[pad % 2], .4f, pad % 5 - 2});
    EXPECT_TRUE(engine->set_bank(layout));
    std::vector<float> output;
    for (const Part& part : kParts) {
        if (part.release_first) EXPECT_TRUE(engine->all_notes_off());
        for (const Move& move : part.moves) {
            const int32_t id = static_cast<int32_t>(move.parameter);
            for (int32_t lane = 0; lane < chain::lane_count(id); lane++)
                EXPECT_TRUE(engine->set_param(id, lane, move.value + static_cast<float>(lane) * move.per_lane));
        }
        const size_t start = output.size();
        output.resize(start + static_cast<size_t>(part.frames) * 2);
        for (int32_t done = 0; done < part.frames; done += callback_frames) {
            const size_t note = static_cast<size_t>(done / (callback_frames * note_callbacks));
            if (done % (callback_frames * note_callbacks) == 0 && note < part.pads.size())
                EXPECT_TRUE(engine->note_on(part.pads[note], 0, 1.0f, 0));
            engine->render(&output[start + static_cast<size_t>(done) * 2], std::min(callback_frames, part.frames - done), 2);
        }
        float peak = 0.0f;
        for (size_t i = start; i < output.size(); i++) peak = std::fmax(peak, std::fabs(output[i]));
        EXPECT_GT(peak, .01f) << part.name << ": silent";
        EXPECT_LT(peak, 1.0f) << part.name << ": cut at full scale, which hides a change";
    }
    EXPECT_EQ(0, engine->dropped_notes());
    return output;
}

TEST(Golden, EveryEffectIsBitIdentical) {
    uint64_t hash = kHashStart;
    for (float sample : render_every_effect()) {
        uint32_t bits = 0;
        std::memcpy(&bits, &sample, sizeof bits);
        add_to_hash(hash, bits, 4);
    }
    RecordProperty("hash", std::to_string(hash));
    EXPECT_EQ(kEveryEffectHash, hash) << "a sample of the every-effect case changed; hash now " << hash;
}

}  // namespace
}  // namespace zenezing
