#include <gtest/gtest.h>

#include <algorithm>
#include <cmath>
#include <iterator>
#include <memory>
#include <vector>

#include "dsp/dsp_math.h"
#include "dsp/mixer_kernel.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kBlock = 256;
// Parameter ids: 0 bus volume, 1 bus pitch, 2 the Lowpass mix (unread), 3 Damping (s), 4 Choke (ms), 5 Damping curve.
constexpr int32_t kDamping = 3, kChoke = 4, kDampingCurve = 5;
// Buses (children first, the kernel's processing order): 0 and 1 pad buses (a Lowpass each), 2 a bus without one,
// 3 the output.
constexpr int32_t kPadA = 0, kPadB = 1, kPlain = 2, kOutput = 3;

// The kernel with this file's four buses; `with_roles` false: no Damping, Choke and Damping curve parameters.
std::unique_ptr<MixerKernel> make_kernel(bool with_roles) {
    static const float initial[] = {0.0f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f};
    static const EffectDefinition lowpass{EffectKind::Lowpass, nullptr, 0, 2, false, false};
    BusDefinition buses[4];
    for (int32_t i = 0; i < 4; i++) {
        buses[i].parent = i == kOutput ? -1 : kOutput;
        buses[i].is_output = i == kOutput;
        buses[i].volume_parameter = 0;
        buses[i].pitch_parameter = 1;
        bool pad = i == kPadA || i == kPadB;
        buses[i].effects = pad ? &lowpass : nullptr;
        buses[i].effect_count = pad ? 1 : 0;
    }
    MixerDefinition definition;
    definition.buses = buses;
    definition.bus_count = 4;
    definition.initial_values = initial;
    definition.parameter_count = 6;
    if (with_roles) {
        definition.damping = kDamping;
        definition.choke = kChoke;
        definition.damping_curve = kDampingCurve;
    }
    auto kernel = std::make_unique<MixerKernel>();
    EXPECT_TRUE(kernel->create(definition));
    kernel->configure(kRate, kBlock);
    return kernel;
}

int32_t frames_of(float seconds) { return static_cast<int32_t>(seconds * kRate) / kBlock * kBlock; }

// The level of a voice of 0.25 at `frame` under a Damping of `frames` frames that holds `hold` frames: full in the
// hold, then a fade reaching kDampingFloor at `frames`.
float damped_level(int32_t frame, int32_t hold, int32_t frames) {
    if (frame < hold) return .25f;
    return .25f * std::pow(kDampingFloor, static_cast<float>(frame - hold) / static_cast<float>(frames - hold));
}

constexpr int32_t kOneBlock[] = {96, 128};  // frames rendered between two note starts: a phone burst, an engine sub-block
constexpr float kChokeMs = 80.0f;

// Level in dB of the tone `hz` in the left channel of an interleaved stereo render.
double tone_db(const std::vector<float>& output, double hz) {
    double re = 0.0, im = 0.0;
    size_t frames = output.size() / 2;
    for (size_t n = 0; n < frames; n++) {
        double phase = 2.0 * test::kTestPi * hz * static_cast<double>(n) / kRate;
        re += output[n * 2] * std::cos(phase);
        im += output[n * 2] * std::sin(phase);
    }
    return 20.0 * std::log10(2.0 * std::hypot(re, im) / static_cast<double>(frames) + 1e-12);
}

class VoiceDamping : public ::testing::Test {
protected:
    // A constant mono clip of 2 s (0.25 full scale), the samples every rendered voice plays.
    std::vector<float> clip_ = std::vector<float>(2 * kRate, .25f);
    std::unique_ptr<MixerKernel> kernel_ = make_kernel(true);

    void set(int32_t id, float value) { kernel_->set_parameter_now(id, value); }

    void start(MixerKernel& target, int32_t slot, int32_t bus) { start(target, slot, bus, clip_); }
    static void start(MixerKernel& target, int32_t slot, int32_t bus, const std::vector<float>& clip) {
        Voice voice;
        voice.clip = ClipView{clip.data(), static_cast<int32_t>(clip.size())};
        voice.channels = 1;
        voice.frequency = kRate;
        voice.bus = bus;
        voice.token = slot + 1;
        target.start(slot, voice);
    }
    void start(int32_t slot, int32_t bus) { start(*kernel_, slot, bus); }

    // Renders `frames` stereo frames and returns them interleaved.
    static std::vector<float> render(MixerKernel& target, int32_t frames) {
        std::vector<float> output(static_cast<size_t>(frames) * 2);
        target.render(output.data(), frames, 2);
        return output;
    }
};

TEST_F(VoiceDamping, Mapping) {
    for (float seconds : {.3f, 1.0f, 4.0f})
        EXPECT_NEAR(kDampingFloor, std::pow(damping_step(seconds, kRate), seconds * kRate), 1e-4f) << "-60 dB at " << seconds << " s";
    EXPECT_EQ(1.0f, damping_step(0.0f, kRate));
    EXPECT_NEAR(kRate * .08f, choke_frames(80.0f, kRate), 1e-2f);
    EXPECT_EQ(0.0f, choke_frames(0.0f, kRate));
    EXPECT_EQ(kMinFadeFrames, choke_frames(.001f, kRate));  // the 2-frame floor
}

TEST_F(VoiceDamping, CurveMapping) {
    Voice voice;
    for (size_t choice = 0; choice < kDampingHoldShares.size(); choice++) {
        latch_damping(voice, 3.0f, static_cast<float>(choice), kRate);
        float hold_seconds = 3.0f * kDampingHoldShares[choice];
        EXPECT_NEAR(hold_seconds * kRate, voice.damp_hold_frames, 1.0f) << "choice " << choice;
        EXPECT_NEAR(kDampingFloor, std::pow(voice.damp_step, (3.0f - hold_seconds) * kRate), 1e-4f)
            << "-60 dB at the Damping time, choice " << choice;
        EXPECT_EQ(1.0f, voice.damp);
    }
    latch_damping(voice, 3.0f, 7.0f, kRate);
    EXPECT_NEAR(2.0f * kRate, voice.damp_hold_frames, 1.0f) << "above the choices: the last";
    latch_damping(voice, 3.0f, -1.0f, kRate);
    EXPECT_EQ(0, voice.damp_hold_frames) << "below the choices: the first";
    latch_damping(voice, 0.0f, 2.0f, kRate);
    EXPECT_EQ(0, voice.damp_hold_frames) << "Damping off";
    EXPECT_EQ(1.0f, voice.damp_step) << "Damping off";
}

TEST_F(VoiceDamping, ChokeFadesEveryPad) {
    set(kChoke, 80.0f);
    start(0, kPadA);
    render(*kernel_, kBlock);
    start(1, kPadB);
    EXPECT_TRUE(kernel_->voice(0).releasing) << "earlier note of another pad";
    start(2, kPlain);
    render(*kernel_, kBlock);
    start(3, kPadA);
    EXPECT_TRUE(kernel_->voice(1).releasing) << "earlier note of any pad";
    EXPECT_EQ(choke_frames(80.0f, kRate), kernel_->voice(1).release_frames);
    EXPECT_FALSE(kernel_->voice(3).releasing) << "the new note";
    start(4, kPlain);
    EXPECT_FALSE(kernel_->voice(2).releasing) << "a bus without a Lowpass is no pad";
}

// C E G started in one block with Choke on: every note sounds as with Choke off, in every order of the notes.
TEST_F(VoiceDamping, ChokeKeepsEveryNoteOfAChordInOneBlock) {
    constexpr double kChord[] = {261.63, 329.63, 392.0};
    std::vector<float> clips[3];
    for (int32_t note = 0; note < 3; note++)
        for (int32_t n = 0; n < kRate; n++)
            clips[note].push_back(.2f * static_cast<float>(std::sin(2.0 * test::kTestPi * kChord[note] * n / kRate)));
    for (int32_t block : kOneBlock) {
        int32_t order[] = {0, 1, 2};
        do {
            SCOPED_TRACE(testing::Message() << "blocks of " << block << ", order " << order[0] << order[1] << order[2]);
            std::vector<float> output[2];
            for (bool choke : {false, true}) {
                std::unique_ptr<MixerKernel> kernel = make_kernel(true);
                kernel->set_parameter_now(kChoke, choke ? kChokeMs : 0.0f);
                for (int32_t slot = 0; slot < 3; slot++) start(*kernel, slot, slot == 1 ? kPadB : kPadA, clips[order[slot]]);
                for (int32_t frames = 0; frames < kRate / 10; frames += block) {
                    std::vector<float> part = render(*kernel, block);
                    output[choke].insert(output[choke].end(), part.begin(), part.end());
                }
            }
            for (double hz : kChord) {
                double alone = tone_db(output[false], hz);
                EXPECT_GT(alone, -20.0) << hz << " Hz with Choke off";
                EXPECT_NEAR(alone, tone_db(output[true], hz), .1) << hz << " Hz";
            }
            EXPECT_TRUE(output[false] == output[true]) << "sample for sample, the first milliseconds included";
        } while (std::next_permutation(std::begin(order), std::end(order)));
    }
}

// Two hits of one pad in one block add up as with Choke off, no louder.
TEST_F(VoiceDamping, ChokeLeavesADoubleHitInOneBlockAsWithChokeOff) {
    std::unique_ptr<MixerKernel> off = make_kernel(true);
    set(kChoke, kChokeMs);
    for (MixerKernel* kernel : {off.get(), kernel_.get()})
        for (int32_t slot : {0, 1}) start(*kernel, slot, kPadA);
    std::vector<float> expected = render(*off, kBlock), output = render(*kernel_, kBlock);
    EXPECT_NEAR(2.0f * .25f, expected[static_cast<size_t>(kBlock - 1) * 2], 1e-3f) << "both sound";
    EXPECT_TRUE(expected == output);
}

// A note that has played, if only for one frame, is choked by the next one: it fades over the Choke time from where its
// attack stood.
TEST_F(VoiceDamping, ChokeFadesANoteOneBlockOld) {
    const std::vector<float> silence(kRate, 0.0f);  // the second note: the output is the first one's fade
    const int32_t fade = static_cast<int32_t>(choke_frames(kChokeMs, kRate));
    for (int32_t block : {1, kOneBlock[0], kOneBlock[1]}) {
        SCOPED_TRACE(testing::Message() << block << " frames later");
        std::unique_ptr<MixerKernel> kernel = make_kernel(true);
        kernel->set_parameter_now(kChoke, kChokeMs);
        start(*kernel, 0, kPadA);
        render(*kernel, block);
        start(*kernel, 1, kPadA, silence);
        std::vector<float> output = render(*kernel, fade + kBlock);
        float reached = smooth(static_cast<float>(block) / attack_frames(false, kRate));
        for (int32_t frame : {fade / 4, fade / 2, fade * 3 / 4}) {
            float left = 1.0f - static_cast<float>(frame) / static_cast<float>(fade);
            EXPECT_NEAR(.25f * reached * smooth(left), output[static_cast<size_t>(frame) * 2], 1e-4f) << "frame " << frame;
        }
        EXPECT_FALSE(kernel->voice(0).active) << "ended after the Choke time";
        EXPECT_FALSE(kernel->voice(1).releasing) << "the new note";
    }
}

// A chord hit into a ringing chord chokes every old note and none of the new.
TEST_F(VoiceDamping, ChokeOfAChordFadesTheOldChordOnly) {
    for (int32_t block : kOneBlock) {
        SCOPED_TRACE(testing::Message() << "blocks of " << block);
        std::unique_ptr<MixerKernel> kernel = make_kernel(true);
        for (int32_t slot : {0, 1, 2}) start(*kernel, slot, slot == 1 ? kPadB : kPadA);  // Choke off: all three ring
        render(*kernel, block);
        kernel->set_parameter_now(kChoke, kChokeMs);
        for (int32_t slot : {3, 4, 5}) start(*kernel, slot, slot == 4 ? kPadB : kPadA);
        for (int32_t slot : {0, 1, 2}) EXPECT_TRUE(kernel->voice(slot).releasing) << "old note " << slot;
        for (int32_t frames = 0; frames <= choke_frames(kChokeMs, kRate); frames += block) render(*kernel, block);
        for (int32_t slot : {0, 1, 2}) EXPECT_FALSE(kernel->voice(slot).active) << "old note " << slot << " ended";
        EXPECT_NEAR(soft_clip(3.0f * .25f), render(*kernel, block)[0], 1e-3f) << "the three new notes at full level";
    }
}

// A block is rendered before each check's note: a voice with no frame yet would be kept in any case.
TEST_F(VoiceDamping, ChokeOffAndBypassKeepNotes) {
    start(0, kPadA);
    render(*kernel_, kBlock);
    start(1, kPadA);
    EXPECT_FALSE(kernel_->voice(0).releasing) << "Choke off";
    set(kChoke, 80.0f);
    kernel_->set_all_effects_bypassed(true);
    render(*kernel_, kBlock);
    start(2, kPadA);
    EXPECT_FALSE(kernel_->voice(0).releasing || kernel_->voice(1).releasing) << "bypass";
}

TEST_F(VoiceDamping, DampingLatchedForPadVoices) {
    set(kDamping, 1.0f);
    start(0, kPadA);
    start(1, kPlain);
    EXPECT_EQ(damping_step(1.0f, kRate), kernel_->voice(0).damp_step);
    EXPECT_EQ(1.0f, kernel_->voice(0).damp);
    EXPECT_EQ(1.0f, kernel_->voice(1).damp_step) << "no pad";
    set(kDamping, 0.0f);
    EXPECT_EQ(damping_step(1.0f, kRate), kernel_->voice(0).damp_step) << "latched at note start";
    start(2, kPadA);
    EXPECT_EQ(1.0f, kernel_->voice(2).damp_step) << "Damping off";
    set(kDamping, 1.0f);
    kernel_->set_all_effects_bypassed(true);
    start(3, kPadA);
    EXPECT_EQ(1.0f, kernel_->voice(3).damp_step) << "bypass";
}

TEST_F(VoiceDamping, CurveLatchedAtNoteStart) {
    set(kDamping, .9f);
    set(kDampingCurve, 2.0f);
    start(0, kPadA);
    start(1, kPlain);
    int32_t hold = kernel_->voice(0).damp_hold_frames;
    EXPECT_NEAR(.6f * kRate, hold, 1.0f);
    EXPECT_EQ(0, kernel_->voice(1).damp_hold_frames) << "no pad";
    set(kDampingCurve, 0.0f);
    EXPECT_EQ(hold, kernel_->voice(0).damp_hold_frames) << "a sounding note keeps its curve";
    start(2, kPadA);
    EXPECT_EQ(0, kernel_->voice(2).damp_hold_frames) << "the next note takes the new curve";
}

TEST_F(VoiceDamping, ReleaseKeepsTheDeclick) {
    start(0, kPadA);
    kernel_->release(0, 1);
    EXPECT_TRUE(kernel_->voice(0).releasing);
    EXPECT_NEAR(kRate * kVoiceReleaseSeconds, kernel_->voice(0).release_frames, 1e-2f);
}

TEST_F(VoiceDamping, RenderDampedVoiceEndsAtItsTime) {
    set(kDamping, .3f);
    start(0, kPadA);
    render(*kernel_, frames_of(.29f));
    EXPECT_TRUE(kernel_->voice(0).active) << "still sounding before 0.3 s";
    render(*kernel_, frames_of(.02f) + kBlock);
    EXPECT_FALSE(kernel_->voice(0).active) << "ended by 0.3 s";
    EXPECT_EQ(1, kernel_->completed(0)) << "completes as a natural end";
}

// Each curve choice: full level to the hold end (after the attack), the fade through its middle, and the end at the
// Damping time.
TEST_F(VoiceDamping, RenderCurveHoldsThenEndsAtTheDampingTime) {
    constexpr float kSeconds = .3f;
    const int32_t total = static_cast<int32_t>(kSeconds * kRate);
    const int32_t attack = static_cast<int32_t>(attack_frames(false, kRate));
    const int32_t holds[] = {0, total / 3, total * 2 / 3};  // fade from the start, hold a third, hold two thirds
    ASSERT_EQ(std::size(holds), kDampingHoldShares.size());
    for (size_t choice = 0; choice < kDampingHoldShares.size(); choice++) {
        std::unique_ptr<MixerKernel> kernel = make_kernel(true);
        kernel->set_parameter_now(kDamping, kSeconds);
        kernel->set_parameter_now(kDampingCurve, static_cast<float>(choice));
        start(*kernel, 0, kPadA);
        const int32_t hold = kernel->voice(0).damp_hold_frames;
        EXPECT_NEAR(holds[choice], hold, 1) << "choice " << choice;
        const int32_t checks[] = {std::max(hold, attack), hold + (total - hold) / 2, total - 10};
        int32_t rendered = 0;
        for (int32_t frame : checks) {
            std::vector<float> output = render(*kernel, frame + 1 - rendered);
            rendered = frame + 1;
            float expected = damped_level(frame, hold, total);
            EXPECT_NEAR(expected, output[output.size() - 2], expected * .02f) << "choice " << choice << " frame " << frame;
        }
        EXPECT_TRUE(kernel->voice(0).active) << "sounding just before the Damping time, choice " << choice;
        render(*kernel, total - rendered + kBlock);
        EXPECT_FALSE(kernel->voice(0).active) << "ended at the Damping time, choice " << choice;
    }
}

TEST_F(VoiceDamping, RenderChokedVoiceEndsAfterItsTime) {
    set(kChoke, 80.0f);
    start(0, kPadA);
    render(*kernel_, kBlock);
    start(1, kPadA);
    render(*kernel_, frames_of(.07f));
    EXPECT_TRUE(kernel_->voice(0).active) << "fading during the 80 ms";
    render(*kernel_, frames_of(.02f) + kBlock);
    EXPECT_FALSE(kernel_->voice(0).active) << "ended after 80 ms";
    EXPECT_EQ(1, kernel_->completed(0));
    EXPECT_TRUE(kernel_->voice(1).active) << "the new note plays on";
}

TEST_F(VoiceDamping, RenderReleaseEndsAfterTheDeclick) {
    start(0, kPadA);
    render(*kernel_, kBlock);
    kernel_->release(0, 1);
    render(*kernel_, 2 * kBlock);  // 512 frames > 480 (10 ms)
    EXPECT_FALSE(kernel_->voice(0).active);
    EXPECT_EQ(1, kernel_->completed(0));
}

TEST_F(VoiceDamping, RenderOffSoundsAsBefore) {
    std::unique_ptr<MixerKernel> plain = make_kernel(false);
    start(0, kPadA);
    start(*plain, 0, kPadA);
    start(1, kPadA);
    start(*plain, 1, kPadA);
    std::vector<float> before = render(*plain, frames_of(.5f));
    EXPECT_FLOAT_EQ(.5f, before[before.size() - 2]) << "two voices of 0.25 sound";
    EXPECT_EQ(before, render(*kernel_, frames_of(.5f))) << "Damping and Choke at 0 = no change";
}

}  // namespace
}  // namespace zenezing
