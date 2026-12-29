#include <gtest/gtest.h>

#include <atomic>
#include <cmath>
#include <cstring>
#include <limits>
#include <memory>
#include <thread>
#include <utility>
#include <vector>

#include "core/engine.h"
#include "dsp/denormals.h"
#include "test_signals.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kSubBlock = 128;
constexpr float kNaN = std::numeric_limits<float>::quiet_NaN();
constexpr float kInfinity = std::numeric_limits<float>::infinity();
using chain::EngineParameter;

int32_t id(EngineParameter parameter) { return static_cast<int32_t>(parameter); }

std::unique_ptr<Engine> make_engine(int32_t rate = kRate) {
    std::unique_ptr<Engine> engine = Engine::create(chain::kTableFingerprint, rate, kSubBlock);
    EXPECT_NE(engine, nullptr);
    return engine;
}

// A mono clip from `samples`, its voice end computed as the loader does.
Clip clip_of(const std::vector<float>& samples, int32_t rate) {
    Clip clip;
    clip.samples = std::make_unique<float[]>(samples.size());
    std::memcpy(clip.samples.get(), samples.data(), samples.size() * sizeof(float));
    clip.frames = static_cast<int32_t>(samples.size());
    clip.channels = 1;
    clip.sample_rate = rate;
    clip.end_frames = voice_end_frames(audible_frames(clip.samples.get(), clip.frames, 1), rate);
    return clip;
}
Clip constant_clip(int32_t frames, float level, int32_t rate = kRate) {
    return clip_of(std::vector<float>(static_cast<size_t>(frames), level), rate);
}
Clip sine_clip(int32_t frames, float amplitude, double hz) {
    std::vector<float> samples(static_cast<size_t>(frames));
    for (int32_t n = 0; n < frames; n++)
        samples[n] = amplitude * static_cast<float>(std::sin(2.0 * test::kTestPi * hz * n / kRate));
    return clip_of(samples, kRate);
}

BankLayout every_layer(int32_t clip, int32_t shift = 0) {
    BankLayout layout;
    for (auto& pad : layout)
        for (LayerClip& layer : pad) layer = LayerClip{clip, 1.0f, shift};
    return layout;
}

std::vector<float> render(Engine& engine, int32_t frames) {
    std::vector<float> output(static_cast<size_t>(frames) * 2);
    engine.render(output.data(), frames, 2);
    return output;
}

// Renders `frames` frames one sub-block per call, as a stream callback of that size would.
void run(Engine& engine, int32_t frames) {
    std::vector<float> output(kSubBlock * 2);
    for (int32_t done = 0; done < frames; done += kSubBlock)
        engine.render(output.data(), frames - done < kSubBlock ? frames - done : kSubBlock, 2);
}

// Frames rendered (one per call) until no voice sounds.
int32_t frames_until_silent(Engine& engine, int32_t limit) {
    float frame[2];
    for (int32_t frames = 1; frames <= limit; frames++) {
        engine.render(frame, 1, 2);
        if (engine.voices_in_use() == 0) return frames;
    }
    return -1;
}

float peak(const std::vector<float>& output, size_t from) {
    float worst = 0.0f;
    for (size_t i = from; i < output.size(); i++) worst = std::fmax(worst, std::fabs(output[i]));
    return worst;
}

// What a start or resume after a closed stream does to the engine before the first callback: the order of
// AudioOutput::start_locked and open_locked (io/oboe/audio_output.cpp), which need a device.
void start_stream(Engine& engine) {
    std::vector<float> dropped(kSubBlock * 2);
    engine.end_voices();
    engine.configure(kRate, kSubBlock);
    engine.warm_up(dropped.data(), kSubBlock, 2);
    engine.apply_queued_without_notes();
}

// Debug builds stop at a mismatch; the host presets (NDEBUG) get no engine.
TEST(Engine, RefusesAnotherTableFingerprint) {
    EXPECT_NE(Engine::create(chain::kTableFingerprint, kRate, kSubBlock), nullptr);
#ifdef NDEBUG
    EXPECT_EQ(Engine::create(chain::kTableFingerprint ^ 1, kRate, kSubBlock), nullptr);
#else
    EXPECT_DEATH(Engine::create(chain::kTableFingerprint ^ 1, kRate, kSubBlock), "ZENEZING check failed");
#endif
}

// Register → play → retire: a retiring clip plays no new note, is let go of only after its last voice ends, and is
// then freed by main; nothing reads it afterwards (AddressSanitizer in host-asan).
TEST(Engine, RegisterPlayRetireLeavesNoLiveReference) {
    std::unique_ptr<Engine> engine = make_engine();
    constexpr int32_t kClipFrames = kRate / 5;
    int32_t handle = engine->register_clip(constant_clip(kClipFrames, .1f));
    ASSERT_NE(handle, kNoClip);
    EXPECT_EQ(engine->clip_memory_bytes(), clip_bytes(kClipFrames, 1));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    ASSERT_TRUE(engine->note_on(4, 0, 1.0f, 0));
    run(*engine, kRate / 100);
    EXPECT_EQ(engine->voices_in_use(), 1);

    ASSERT_TRUE(engine->retire_clip(handle));
    EXPECT_FALSE(engine->retire_clip(handle));
    EXPECT_TRUE(engine->note_on(4, 0, 1.0f, 0));  // queued, then dropped: the clip is retiring
    run(*engine, kRate / 100);
    EXPECT_EQ(engine->dropped_notes(), 1);
    EXPECT_EQ(engine->voices_in_use(), 1);
    EXPECT_EQ(engine->collect_retired(), 0);  // its voice still sounds
    EXPECT_EQ(engine->clip_memory_bytes(), clip_bytes(kClipFrames, 1));

    run(*engine, kClipFrames);
    EXPECT_EQ(engine->voices_in_use(), 0);
    EXPECT_EQ(engine->collect_retired(), 1);
    EXPECT_EQ(engine->clip_memory_bytes(), 0);
    EXPECT_FALSE(engine->set_bank(every_layer(handle)));
    EXPECT_FALSE(engine->retire_clip(handle));
    EXPECT_TRUE(engine->note_on(4, 0, 1.0f, 0));
    run(*engine, kRate / 10);
    EXPECT_EQ(engine->dropped_notes(), 2);
    EXPECT_EQ(engine->register_clip(constant_clip(16, .1f)), handle);  // the handle is free again
}

// A retire queued after a note and a set_bank applies after them: the note still plays its old clip.
TEST(Engine, RetireAppliesInQueueOrder) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t old_clip = engine->register_clip(constant_clip(kRate / 10, .1f));
    int32_t new_clip = engine->register_clip(constant_clip(kRate / 10, .1f));
    ASSERT_TRUE(engine->set_bank(every_layer(old_clip)));
    run(*engine, kSubBlock);
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    ASSERT_TRUE(engine->set_bank(every_layer(new_clip)));
    ASSERT_TRUE(engine->retire_clip(old_clip));
    ASSERT_TRUE(engine->note_on(1, 0, 1.0f, 0));
    run(*engine, kSubBlock);
    EXPECT_EQ(engine->dropped_notes(), 0);
    EXPECT_EQ(engine->voices_in_use(), 2);
    run(*engine, kRate / 5);
    EXPECT_EQ(engine->collect_retired(), 1);
}

// A clip registered and named by a set_bank in the same sub-block plays a note queued after them.
TEST(Engine, SetBankFindsTheClipsRegisteredBeforeIt) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(constant_clip(kRate, .1f));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, kSubBlock);
    EXPECT_EQ(engine->dropped_notes(), 0);
    EXPECT_EQ(engine->voices_in_use(), 1);
}

// The pool holds 512 voices; the 513th note is dropped and counted, no voice is stolen. Nothing allocates: note_on
// and render are nonblocking, so the host-rtsan run stops on any allocation in them.
TEST(Engine, The513thNoteIsDroppedAndCounted) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(constant_clip(kRate, .001f));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    run(*engine, 1);
    for (int32_t n = 0; n < kVoiceCapacity; n++) {
        ASSERT_TRUE(engine->note_on(n % chain::kPadCount, n % kLayerCount, 1.0f, n));
        if (n % 200 == 199) run(*engine, 1);
    }
    run(*engine, 1);
    EXPECT_EQ(engine->voices_in_use(), 512);
    EXPECT_EQ(engine->voices_high_water(), 512);
    EXPECT_EQ(engine->dropped_notes(), 0);
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, 1);
    EXPECT_EQ(engine->dropped_notes(), 1);
    EXPECT_EQ(engine->voices_in_use(), 512);
    EXPECT_EQ(engine->dropped_commands(), 0);
}

// No engine timeout ends a damped voice before its Damping time: at 4 s it still sounds at 3.9 s.
TEST(Engine, ADampedVoiceOf4SecondsIsAliveAt3Point9Seconds) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(constant_clip(5 * kRate, .25f));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    ASSERT_TRUE(engine->set_param(id(EngineParameter::Damping), 0, 4.0f));
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, kRate * 39 / 10 - kSubBlock);
    EXPECT_EQ(engine->voices_in_use(), 1);
    std::vector<float> last = render(*engine, kSubBlock);
    EXPECT_GT(peak(last, 0), 0.0f);
    EXPECT_EQ(engine->voices_in_use(), 1);
    run(*engine, kRate / 5);
    EXPECT_EQ(engine->voices_in_use(), 0);
}

// A set_param queued before a note_on applies first, so the note plays the new value (Damping is latched at the
// note's start); queued after it, the note keeps the old one.
TEST(Engine, SetParamThenNoteOnInOneBlockPlaysTheNewValue) {
    constexpr float kShortDampingSeconds = .05f;
    std::unique_ptr<Engine> first = make_engine();
    int32_t handle = first->register_clip(constant_clip(kRate, .25f));
    ASSERT_TRUE(first->set_bank(every_layer(handle)));
    ASSERT_TRUE(first->set_param(id(EngineParameter::Damping), 0, kShortDampingSeconds));
    ASSERT_TRUE(first->note_on(0, 0, 1.0f, 0));
    run(*first, kRate / 10);
    EXPECT_EQ(first->voices_in_use(), 0);

    std::unique_ptr<Engine> second = make_engine();
    handle = second->register_clip(constant_clip(kRate, .25f));
    ASSERT_TRUE(second->set_bank(every_layer(handle)));
    ASSERT_TRUE(second->note_on(0, 0, 1.0f, 0));
    ASSERT_TRUE(second->set_param(id(EngineParameter::Damping), 0, kShortDampingSeconds));
    run(*second, kRate / 10);
    EXPECT_EQ(second->voices_in_use(), 1);
}

// A full command queue refuses the push and counts it; it never blocks, and takes commands again once drained.
TEST(Engine, FullQueueIsACountedDrop) {
    std::unique_ptr<Engine> engine = make_engine();
    for (uint32_t n = 0; n < kCommandCapacity; n++)
        ASSERT_TRUE(engine->set_param(id(EngineParameter::MasterVolume), 0, -1.0f));
    EXPECT_FALSE(engine->set_param(id(EngineParameter::MasterVolume), 0, -2.0f));
    EXPECT_FALSE(engine->note_on(0, 0, 1.0f, 0));
    EXPECT_EQ(engine->dropped_commands(), 2);
    EXPECT_FALSE(engine->set_bank(every_layer(kNoClip)));
    EXPECT_EQ(engine->dropped_commands(), 2 + kMaxPadCount * kLayerCount);
    run(*engine, 1);
    EXPECT_TRUE(engine->set_param(id(EngineParameter::MasterVolume), 0, -2.0f));
}

// Any frame count is cut into sub-blocks: odd counts give the same samples as one call of their sum.
TEST(Engine, OddFrameCountsRenderTheSameSamples) {
    const int32_t counts[] = {1, 7, 45, 128, 129, 301, 96, 3};
    int32_t total = 0;
    for (int32_t count : counts) total += count;
    std::unique_ptr<Engine> pieces = make_engine();
    std::unique_ptr<Engine> whole = make_engine();
    for (Engine* engine : {pieces.get(), whole.get()}) {
        int32_t handle = engine->register_clip(sine_clip(kRate, .25f, 440.0));
        ASSERT_TRUE(engine->set_bank(every_layer(handle)));
        ASSERT_TRUE(engine->note_on(3, 0, 1.0f, 0));
    }
    std::vector<float> joined;
    for (int32_t count : counts) {
        std::vector<float> part = render(*pieces, count);
        joined.insert(joined.end(), part.begin(), part.end());
    }
    std::vector<float> reference = render(*whole, total);
    ASSERT_EQ(joined.size(), reference.size());
    EXPECT_GT(peak(reference, 0), .05f);
    for (size_t i = 0; i < reference.size(); i++) ASSERT_EQ(joined[i], reference[i]) << "sample " << i;
}

// The warm-up renders the kernel only: a clip, bank and note queued before it stay for the first real render, which
// then plays the note from its first sample, as an engine without a warm-up does.
TEST(Engine, WarmUpLeavesQueuedCommandsForTheFirstRender) {
    std::unique_ptr<Engine> warmed = make_engine();
    std::unique_ptr<Engine> cold = make_engine();
    for (Engine* engine : {warmed.get(), cold.get()}) {
        int32_t handle = engine->register_clip(sine_clip(kRate, .25f, 440.0));
        ASSERT_TRUE(engine->set_bank(every_layer(handle)));
        ASSERT_TRUE(engine->note_on(3, 0, 1.0f, 0));
    }
    std::vector<float> dropped(kSubBlock * 2);
    warmed->warm_up(dropped.data(), kSubBlock, 2);
    EXPECT_EQ(warmed->voices_in_use(), 0);
    std::vector<float> first = render(*warmed, kSubBlock);
    std::vector<float> reference = render(*cold, kSubBlock);
    EXPECT_EQ(warmed->voices_in_use(), 1);
    EXPECT_GT(peak(reference, 0), .05f);
    for (size_t i = 0; i < reference.size(); i++) ASSERT_EQ(first[i], reference[i]) << "sample " << i;
}

// Hits made while no stream ran, more than the queue holds, are dropped and counted when the next stream opens; the queue
// takes hits again and the first one after the open plays.
TEST(Engine, HitsQueuedWhileNoStreamRanAreDroppedAtTheNextOpen) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(constant_clip(kRate, .1f));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    run(*engine, kSubBlock);
    for (uint32_t n = 0; n < kCommandCapacity; n++) ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    EXPECT_FALSE(engine->note_on(0, 0, 1.0f, 0));

    engine->apply_queued_without_notes();
    EXPECT_EQ(engine->dropped_notes(), static_cast<int64_t>(kCommandCapacity));
    EXPECT_EQ(peak(render(*engine, kSubBlock), 0), 0.0f);
    EXPECT_EQ(engine->voices_in_use(), 0);

    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    EXPECT_GT(peak(render(*engine, kSubBlock), 0), .01f);
    EXPECT_EQ(engine->voices_in_use(), 1);
    EXPECT_EQ(engine->dropped_notes(), static_cast<int64_t>(kCommandCapacity));
}

// Whatever rang at a stop, and in whatever sound, is gone at the next start: held or choked, the all-notes-off still queued
// at the close or taken by a last callback, not one sample is left of the voice or of what it fed the effects.
TEST(Engine, NothingOfANoteThatRangAtAStopIsLeftAtTheNextStart) {
    struct Sound {
        const char* name;
        EngineParameter first;
        float first_value;
        EngineParameter second;
        float second_value;
    };
    const Sound sounds[] = {
        {"default", EngineParameter::DelayMix, 0.0f, EngineParameter::ReverbMix, 0.0f},
        {"filter", EngineParameter::FilterCutoff, 500.0f, EngineParameter::FilterResonance, 4.0f},
        {"delay", EngineParameter::DelayMix, .5f, EngineParameter::DelayTime, 300.0f},
        {"reverb", EngineParameter::ReverbMix, .5f, EngineParameter::ReverbDecay, 2.0f},
    };
    for (const Sound& sound : sounds) {
        for (bool choked : {false, true}) {
            for (int32_t last_callback : {0, 96}) {  // frames rendered between the all-notes-off and the close
                SCOPED_TRACE(testing::Message() << sound.name << (choked ? ", choked" : ", held") << ", last callback of "
                                                << last_callback << " frames");
                std::unique_ptr<Engine> engine = make_engine();
                int32_t handle = engine->register_clip(sine_clip(kRate * 5, .25f, 440.0));
                BankLayout layout = every_layer(handle);
                layout[1][0].gain = 0.0f;  // the choking note is silent: every level is the choked note's
                ASSERT_TRUE(engine->set_bank(layout));
                ASSERT_TRUE(engine->set_param(id(sound.first), 0, sound.first_value));
                ASSERT_TRUE(engine->set_param(id(sound.second), 0, sound.second_value));
                ASSERT_TRUE(engine->set_param(id(EngineParameter::Choke), 0, choked ? 1000.0f : 0.0f));
                run(*engine, kRate / 4);  // the parameters settle
                ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
                run(*engine, kRate / 10);
                if (choked) ASSERT_TRUE(engine->note_on(1, 0, 1.0f, 0));
                ASSERT_GT(peak(render(*engine, kRate / 5), 0), .1f);

                ASSERT_TRUE(engine->all_notes_off());
                if (last_callback > 0) render(*engine, last_callback);
                start_stream(*engine);
                EXPECT_EQ(peak(render(*engine, kSubBlock), 0), 0.0f) << "first block";
                EXPECT_EQ(engine->voices_in_use(), 0);
                EXPECT_EQ(peak(render(*engine, 2 * kRate), 0), 0.0f) << "the next 2 s";
            }
        }
    }
}

// The clip of a note ended at a start is let go of by the first render, and the all-notes-off left in the queue by the stop
// neither ends nor fades a note played after the start.
TEST(Engine, AStartFreesTheOldClipAndTheNextNoteRings) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t held = engine->register_clip(constant_clip(kRate, .1f));
    int32_t next = engine->register_clip(constant_clip(kRate, .1f));
    ASSERT_TRUE(engine->set_bank(every_layer(held)));
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, kRate / 10);
    ASSERT_EQ(engine->voices_in_use(), 1);

    ASSERT_TRUE(engine->all_notes_off());
    ASSERT_TRUE(engine->set_bank(every_layer(next)));
    ASSERT_TRUE(engine->retire_clip(held));
    start_stream(*engine);
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, kSubBlock);
    EXPECT_EQ(engine->voices_in_use(), 1);
    EXPECT_EQ(engine->collect_retired(), 1);
    run(*engine, kRate / 10);  // ten times the voice release
    EXPECT_EQ(engine->voices_in_use(), 1);
    EXPECT_GT(peak(render(*engine, kSubBlock), 0), .05f);
}

// A note played right after a start, over the all-notes-off of the stop, sounds sample for sample as in an engine where
// nothing rang before: held, choked and limited notes of the last stream take nothing from its attack or level.
TEST(Engine, TheFirstNoteAfterAStartSoundsAsIfNothingRangBefore) {
    std::unique_ptr<Engine> returned = make_engine();
    std::unique_ptr<Engine> reference = make_engine();
    for (Engine* engine : {returned.get(), reference.get()}) {
        int32_t clip = engine->register_clip(sine_clip(kRate * 2, .8f, 440.0));
        ASSERT_TRUE(engine->set_bank(every_layer(clip)));
        ASSERT_TRUE(engine->set_param(id(EngineParameter::Choke), 0, 500.0f));
        ASSERT_TRUE(engine->set_param(id(EngineParameter::ReverbMix), 0, .5f));
        ASSERT_TRUE(engine->set_param(id(EngineParameter::DelayMix), 0, .5f));
        run(*engine, kRate / 4);  // the parameters settle
        for (int32_t pad = 0; engine == returned.get() && pad < 4; pad++) {
            ASSERT_TRUE(engine->note_on(pad, 0, 1.0f, 0));
            run(*engine, kRate / 50);
        }
        if (engine == reference.get()) run(*engine, kRate / 50 * 4);
        ASSERT_EQ(engine->voices_in_use(), engine == returned.get() ? 4 : 0);
        ASSERT_TRUE(engine->all_notes_off());
        start_stream(*engine);
        ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    }
    std::vector<float> output = render(*returned, kRate / 4), expected = render(*reference, kRate / 4);
    EXPECT_GT(peak(expected, 0), .1f);
    for (size_t i = 0; i < expected.size(); i++) ASSERT_EQ(output[i], expected[i]) << "sample " << i;
}

// Opening a stream at another rate with an all-notes-off, parameters, a new bank and a retire queued: every sample is the
// same as when the first render applies them, with or without hits queued around them.
TEST(Engine, AnOpenAppliesAllButTheNotesAsTheFirstRenderWould) {
    constexpr int32_t kNewRate = 44100;
    std::unique_ptr<Engine> opened = make_engine();
    std::unique_ptr<Engine> reference = make_engine();
    for (Engine* engine : {opened.get(), reference.get()}) {
        bool with_hits = engine == opened.get();
        auto hit = [&] {
            if (with_hits) ASSERT_TRUE(engine->note_on(2, 0, 1.0f, 0));
        };
        int32_t old_clip = engine->register_clip(sine_clip(kRate, .25f, 440.0));
        ASSERT_TRUE(engine->set_bank(every_layer(old_clip)));
        ASSERT_TRUE(engine->note_on(3, 0, 1.0f, 0));
        run(*engine, kRate / 10);
        ASSERT_EQ(engine->voices_in_use(), 1);

        hit();
        ASSERT_TRUE(engine->all_notes_off());
        hit();
        ASSERT_TRUE(engine->set_param(id(EngineParameter::MasterVolume), 0, -12.0f));
        ASSERT_TRUE(engine->set_param(id(EngineParameter::MasterVolume), 0, -6.0f));
        hit();
        int32_t new_clip = engine->register_clip(sine_clip(kRate, .25f, 1000.0));
        ASSERT_TRUE(engine->set_bank(every_layer(new_clip)));
        hit();
        ASSERT_TRUE(engine->retire_clip(old_clip));
        hit();

        std::vector<float> dropped(kSubBlock * 2);
        engine->configure(kNewRate, kSubBlock);
        engine->warm_up(dropped.data(), kSubBlock, 2);
        if (with_hits) engine->apply_queued_without_notes();
    }
    EXPECT_EQ(opened->dropped_notes(), 5);
    for (int32_t block = 0; block < 100; block++) {
        if (block == 50) {
            ASSERT_EQ(opened->voices_in_use(), 0);  // the ringing voice faded out
            EXPECT_EQ(opened->collect_retired(), 1);
            ASSERT_TRUE(opened->note_on(3, 0, 1.0f, 0));
            ASSERT_TRUE(reference->note_on(3, 0, 1.0f, 0));
        }
        std::vector<float> output = render(*opened, kSubBlock);
        std::vector<float> expected = render(*reference, kSubBlock);
        if (block == 0 || block == 60) EXPECT_GT(peak(expected, 0), .01f) << "block " << block;
        for (size_t i = 0; i < expected.size(); i++)
            ASSERT_EQ(output[i], expected[i]) << "block " << block << " sample " << i;
    }
}

#if defined(__x86_64__) || defined(__i386__)
constexpr uint64_t kFlushBits = 0x8040;  // MXCSR flush-to-zero and denormals-are-zero
#elif defined(__aarch64__)
constexpr uint64_t kFlushBits = uint64_t{1} << 24;  // FPCR.FZ
#endif

// The callback's thread flushes subnormal numbers to zero: the kernel leaves the float mode to the engine.
TEST(Engine, RenderFlushesSubnormalsToZero) {
    std::unique_ptr<Engine> engine = make_engine();
    uint64_t saved = float_mode();
    set_float_mode(saved & ~kFlushBits);
    render(*engine, kSubBlock);
    uint64_t after = float_mode();
    set_float_mode(saved);
    EXPECT_EQ(after & kFlushBits, kFlushBits);
}

// The warm-up flushes them too: a voice that goes on over a reopen, its samples subnormal, gives exact zeros.
TEST(Engine, WarmUpFlushesSubnormalsToZero) {
    std::unique_ptr<Engine> engine = make_engine();
    std::vector<float> samples(kRate, 1e-39f);
    samples.back() = .5f;  // audible, so the loader's rule keeps the whole clip
    ASSERT_TRUE(engine->set_bank(every_layer(engine->register_clip(clip_of(samples, kRate)))));
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, kSubBlock * 4);
    uint64_t saved = float_mode();
    set_float_mode(saved & ~kFlushBits);
    std::vector<float> output(kSubBlock * 2);
    engine->warm_up(output.data(), kSubBlock, 2);
    int32_t subnormal = 0;
    for (float sample : output)
        if (std::fpclassify(sample) != FP_ZERO) subnormal++;
    set_float_mode(saved);
    EXPECT_EQ(engine->voices_in_use(), 1);
    EXPECT_EQ(subnormal, 0);
}

// The warm-up runs on the main thread or Oboe's error thread: it leaves that thread's float mode as it found it (no
// flush-to-zero left behind).
TEST(Engine, WarmUpRestoresTheThreadsFloatMode) {
    std::unique_ptr<Engine> engine = make_engine();
    uint64_t saved = float_mode();
    uint64_t plain = saved & ~kFlushBits;
    set_float_mode(plain);
    std::vector<float> dropped(kSubBlock * 2);
    engine->warm_up(dropped.data(), kSubBlock, 2);
    uint64_t after = float_mode();
    set_float_mode(saved);
    EXPECT_EQ(after, plain);
}

// allNotesOff fades every voice over the voice release; none is cut. Called at a sine peak, where a cut would step
// by about the amplitude.
TEST(Engine, AllNotesOffRampsEveryVoice) {
    constexpr double kHz = 200.0;
    constexpr int32_t kPeakFrame = kRate / 200 * 10 + kRate / 200 / 4;  // a quarter period after whole periods
    constexpr float kMaxStep = .05f;  // the sine itself steps by at most 2π · 200 / 48000 · .25 ≈ .0065
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(sine_clip(kRate, .25f, kHz));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    ASSERT_TRUE(engine->note_on(5, 0, 1.0f, 0));
    std::vector<float> output = render(*engine, kPeakFrame);
    EXPECT_GT(peak(output, output.size() - kRate / 200 * 2), .1f);
    ASSERT_TRUE(engine->all_notes_off());
    std::vector<float> after = render(*engine, kSubBlock);
    EXPECT_EQ(engine->voices_in_use(), 2);  // still fading: the release is longer than one sub-block
    std::vector<float> rest = render(*engine, kRate / 50);
    EXPECT_EQ(engine->voices_in_use(), 0);
    output.insert(output.end(), after.begin(), after.end());
    output.insert(output.end(), rest.begin(), rest.end());
    float worst = 0.0f;
    for (size_t n = static_cast<size_t>(kPeakFrame) - 8; n + 1 < output.size() / 2; n++)
        worst = std::fmax(worst, std::fabs(output[(n + 1) * 2] - output[n * 2]));
    EXPECT_LT(worst, kMaxStep);
}

// A second all-notes-off while the voices fade changes nothing: started anew, the fade would jump back up.
TEST(Engine, AllNotesOffTwiceFadesOnce) {
    auto fade = [](bool twice) {
        std::unique_ptr<Engine> engine = make_engine();
        EXPECT_TRUE(engine->set_bank(every_layer(engine->register_clip(constant_clip(kRate, .1f)))));
        EXPECT_TRUE(engine->note_on(0, 0, 1.0f, 0));
        run(*engine, kRate / 10);
        EXPECT_TRUE(engine->all_notes_off());
        std::vector<float> output = render(*engine, kSubBlock);
        EXPECT_GT(peak(output, output.size() - 2), .01f) << "still fading";
        if (twice) EXPECT_TRUE(engine->all_notes_off());
        std::vector<float> rest = render(*engine, kRate / 50);
        EXPECT_EQ(engine->voices_in_use(), 0);
        output.insert(output.end(), rest.begin(), rest.end());
        return output;
    };
    EXPECT_EQ(fade(true), fade(false));
}

// The read step is clip rate / stream rate × 2^(shift/12): a 44.1 kHz clip of 4410 frames lasts 4800 frames on a
// 48 kHz stream, half that an octave up, 4410 on a 44.1 kHz stream.
TEST(Engine, ThePitchRatioFoldsInTheStreamRateAndTheShift) {
    constexpr int32_t kClipRate = 44100, kClipFrames = 4410;
    struct Case {
        int32_t stream_rate, shift, frames;
    };
    for (Case c : {Case{48000, 0, 4800}, Case{48000, 12, 2400}, Case{48000, -12, 9600}, Case{44100, 0, 4410}}) {
        std::unique_ptr<Engine> engine = make_engine(c.stream_rate);
        int32_t handle = engine->register_clip(constant_clip(kClipFrames, .1f, kClipRate));
        ASSERT_TRUE(engine->set_bank(every_layer(handle, c.shift)));
        ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
        int32_t frames = frames_until_silent(*engine, 20000);
        EXPECT_NEAR(frames, c.frames, 2) << "rate " << c.stream_rate << " shift " << c.shift;
    }
}

// A note ends at its clip's end frame (the loader's last audible one), whatever the clip holds after it.
TEST(Engine, ANoteEndsAtItsClipsEndFrame) {
    constexpr int32_t kEndFrame = kRate / 10;
    std::unique_ptr<Engine> engine = make_engine();
    Clip clip = constant_clip(kRate / 2, .1f);
    clip.end_frames = kEndFrame;
    int32_t handle = engine->register_clip(std::move(clip));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    EXPECT_NEAR(frames_until_silent(*engine, kRate), kEndFrame, 2);
}

// The engine plays what its layer table names: a 2-layer bank's medium layer given the soft clip plays that clip.
TEST(Engine, EachLayerPlaysTheClipItsTableNames) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t loud = engine->register_clip(constant_clip(kRate / 10, .1f));
    int32_t soft = engine->register_clip(constant_clip(kRate / 5, .1f));
    BankLayout layout;
    for (auto& pad : layout) pad = {LayerClip{loud, 1.0f, 0}, LayerClip{soft, 1.0f, 0}, LayerClip{soft, 1.0f, 0}};
    ASSERT_TRUE(engine->set_bank(layout));
    ASSERT_TRUE(engine->note_on(2, 0, 1.0f, 0));
    ASSERT_TRUE(engine->note_on(2, 1, 1.0f, 0));
    run(*engine, kRate * 3 / 20);  // between the two clip ends
    EXPECT_EQ(engine->voices_in_use(), 1);
    run(*engine, kRate / 10);
    EXPECT_EQ(engine->voices_in_use(), 0);
}

// A 2 kHz note on `pad` with `pad_buses` active pad buses, where only lane `filtered`'s filter is closed (200 Hz).
std::vector<float> play_filtered(int32_t pad, float pad_buses, int32_t filtered) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(sine_clip(kRate / 10, .25f, 2000.0));
    EXPECT_TRUE(engine->set_bank(every_layer(handle)));
    EXPECT_TRUE(engine->set_param(id(EngineParameter::PadBuses), 0, pad_buses));
    EXPECT_TRUE(engine->set_param(id(EngineParameter::FilterCutoff), filtered, 200.0f));
    EXPECT_TRUE(engine->note_on(pad, 0, 1.0f, 0));
    return render(*engine, kRate / 20);
}

// A pad slot beyond the pad buses plays on pad bus pad % kPadCount: pad 9 sounds as pad 0, through lane 0's filter.
TEST(Engine, PadSlotsBeyondThePadBusesShareThem) {
    constexpr float kAll = static_cast<float>(chain::kPadCount);
    std::vector<float> bus_zero = play_filtered(0, kAll, 0);
    size_t settled = bus_zero.size() * 3 / 4;
    ASSERT_GT(peak(bus_zero, settled), 0.0f);
    EXPECT_EQ(play_filtered(chain::kPadCount, kAll, 0), bus_zero);
    EXPECT_EQ(play_filtered(kMaxPadCount - 1, kAll, 0), play_filtered((kMaxPadCount - 1) % chain::kPadCount, kAll, 0));
    EXPECT_GT(peak(play_filtered(1, kAll, 0), settled), 2.0f * peak(bus_zero, settled));  // lane 1's filter is open
}

// PadBuses n: pad k plays on pad bus k % n (1: every pad through lane 0, 4: pad 5 through lane 1); out of range keeps
// 1 to kPadCount.
TEST(Engine, PadBusesSetsTheBusesNewNotesGoTo) {
    std::vector<float> bus_zero = play_filtered(0, 1.0f, 0);
    std::vector<float> bus_one = play_filtered(1, 4.0f, 1);
    size_t settled = bus_zero.size() * 3 / 4;
    EXPECT_EQ(play_filtered(7, 1.0f, 0), bus_zero);
    EXPECT_EQ(play_filtered(5, 4.0f, 1), bus_one);
    EXPECT_EQ(play_filtered(1, 0.0f, 0), bus_zero);    // below 1: one bus
    EXPECT_EQ(play_filtered(10, 99.0f, 1), bus_one);  // above 9: all nine, 10 % 9 = 1
    EXPECT_GT(peak(play_filtered(5, 9.0f, 1), settled), 2.0f * peak(bus_one, settled));  // 9 buses: pad 5 on open bus 5
}

// A voice keeps the bus it started on when PadBuses changes; the new count applies to the next note.
TEST(Engine, PadBusesChangeKeepsSoundingVoices) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(sine_clip(kRate / 2, .25f, 2000.0));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    ASSERT_TRUE(engine->set_param(id(EngineParameter::PadBuses), 0, 9.0f));
    ASSERT_TRUE(engine->note_on(5, 0, 1.0f, 0));
    run(*engine, kSubBlock);
    ASSERT_TRUE(engine->set_param(id(EngineParameter::PadBuses), 0, 1.0f));
    ASSERT_TRUE(engine->set_param(id(EngineParameter::FilterCutoff), 0, 200.0f));  // closes bus 0 only
    std::vector<float> output = render(*engine, kRate / 10);
    EXPECT_EQ(engine->voices_in_use(), 1);
    EXPECT_GT(peak(output, output.size() / 2), .1f);  // still on open bus 5
}

TEST(Engine, BadInputIsRefusedOrSkipped) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(constant_clip(kRate, .1f));
    EXPECT_FALSE(engine->note_on(-1, 0, 1.0f, 0));
    EXPECT_FALSE(engine->note_on(kMaxPadCount, 0, 1.0f, 0));
    EXPECT_FALSE(engine->note_on(0, kLayerCount, 1.0f, 0));
    EXPECT_FALSE(engine->note_on(0, 0, kNaN, 0));
    EXPECT_FALSE(engine->note_on(0, 0, kInfinity, 0));
    EXPECT_FALSE(engine->set_param(-1, 0, 1.0f));
    EXPECT_FALSE(engine->set_param(chain::kEngineParameterCount, 0, 1.0f));
    EXPECT_FALSE(engine->set_param(id(EngineParameter::FilterCutoff), chain::kPadCount, 1000.0f));
    EXPECT_FALSE(engine->set_param(id(EngineParameter::Damping), 1, 1.0f));
    EXPECT_FALSE(engine->set_param(id(EngineParameter::Damping), 0, kNaN));
    EXPECT_FALSE(engine->set_bank(every_layer(kClipCapacity - 1)));  // not registered
    EXPECT_FALSE(engine->set_bank(every_layer(kClipCapacity)));
    BankLayout bad_gain = every_layer(handle);
    bad_gain[3][1].gain = kNaN;
    EXPECT_FALSE(engine->set_bank(bad_gain));
    bad_gain[3][1].gain = -1.0f;
    EXPECT_FALSE(engine->set_bank(bad_gain));
    EXPECT_FALSE(engine->retire_clip(-1));
    EXPECT_FALSE(engine->retire_clip(kClipCapacity));
    EXPECT_FALSE(engine->retire_clip(handle + 1));
    EXPECT_EQ(engine->register_clip(Clip{}), kNoClip);
    EXPECT_EQ(engine->dropped_commands(), 0);
    engine->render(nullptr, 64, 2);
    std::vector<float> nothing(2, 1.0f);
    engine->render(nothing.data(), 0, 2);
    EXPECT_EQ(nothing[0], 1.0f);
}

// A hit gain above unity plays louder than unity, up to full strength (+3 dB, engine.cpp kMaxHitGain); a larger
// gain plays as full strength.
TEST(Engine, HitGainIsClampedToFullStrength) {
    std::vector<float> outputs[3];
    const float gains[] = {1.4125375f, 1e6f, 1.0f};
    for (int32_t i = 0; i < 3; i++) {
        std::unique_ptr<Engine> engine = make_engine();
        int32_t handle = engine->register_clip(sine_clip(kRate / 10, .1f, 300.0));
        ASSERT_TRUE(engine->set_bank(every_layer(handle)));
        ASSERT_TRUE(engine->note_on(0, 0, gains[i], 0));
        outputs[i] = render(*engine, kRate / 20);
    }
    EXPECT_GT(peak(outputs[0], 0), .05f);
    EXPECT_EQ(outputs[0], outputs[1]);
    EXPECT_NEAR(peak(outputs[0], 0) / peak(outputs[2], 0), 1.4125375f, 1e-3f);
}

TEST(Engine, FullClipTableRefusesTheClip) {
    std::unique_ptr<Engine> engine = make_engine();
    for (int32_t n = 0; n < kClipCapacity; n++) ASSERT_EQ(engine->register_clip(constant_clip(4, .1f)), n);
    EXPECT_EQ(engine->register_clip(constant_clip(4, .1f)), kNoClip);
    EXPECT_EQ(engine->clip_memory_bytes(), kClipCapacity * clip_bytes(4, 1));
}

// The main thread pushes while the audio thread renders and a third thread reads the counters (ThreadSanitizer in
// host-tsan). Every refused push is counted.
TEST(Engine, ProducerAndAudioThreads) {
    constexpr int32_t kCommands = 20000;
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(constant_clip(kRate / 20, .01f));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    std::atomic<bool> done{false};
    int64_t refused = 0;
    std::thread main_thread([&] {
        for (int32_t n = 0; n < kCommands; n++) {
            bool queued = n % 3 == 0   ? engine->note_on(n % chain::kPadCount, n % kLayerCount, .5f, n)
                          : n % 3 == 1 ? engine->set_param(id(EngineParameter::FilterCutoff), n % chain::kPadCount,
                                                           static_cast<float>(1000 + n % 5000))
                          : n % 300 == 2 ? engine->all_notes_off()
                                         : engine->set_param(id(EngineParameter::Damping), 0, 1.0f);
            if (!queued) refused++;
            if (n % 64 == 0) std::this_thread::yield();
        }
        done.store(true, std::memory_order_release);
    });
    std::thread audio_thread([&] {
        std::vector<float> output(kSubBlock * 2);
        while (!done.load(std::memory_order_acquire)) engine->render(output.data(), kSubBlock, 2);
        engine->render(output.data(), kSubBlock, 2);
    });
    std::thread reader([&] {
        int64_t seen = 0;
        while (!done.load(std::memory_order_acquire))
            seen += engine->dropped_notes() + engine->dropped_commands() + engine->voices_in_use() +
                    engine->voices_high_water();
        EXPECT_GE(seen, 0);
    });
    main_thread.join();
    audio_thread.join();
    reader.join();
    EXPECT_EQ(engine->dropped_commands(), refused);
    EXPECT_GT(engine->voices_high_water(), 0);
}

// Transpose/Octave (MasterPitchShift) is latched per note; Fine tune (MasterFineTune) applies live to ringing voices.
TEST(Engine, PitchShiftLatchesPerNoteWhileFineTuneAppliesLive) {
    constexpr int32_t kClipFrames = 4800;  // 0.1 s at 48 kHz
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(constant_clip(kClipFrames, .1f));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));

    // Ringing note keeps its latched 1.0 ratio even after MasterPitchShift jumps to 2.0.
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, 1200);
    ASSERT_EQ(engine->voices_in_use(), 1);
    ASSERT_TRUE(engine->set_param(id(EngineParameter::MasterPitchShift), 0, 2.0f));
    run(*engine, 2400);  // total 3600 < 4800: still ringing because 2.0 was not applied to this voice
    EXPECT_EQ(engine->voices_in_use(), 1);
    run(*engine, 1300);  // total 4900 > 4800: finished
    EXPECT_EQ(engine->voices_in_use(), 0);

    // New note started with MasterPitchShift = 2.0 finishes in half the frames (2400).
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, 2500);
    EXPECT_EQ(engine->voices_in_use(), 0);

    // Fine tune applies live: a note started at 1.0 speeds up when MasterFineTune moves to 2.0.
    ASSERT_TRUE(engine->set_param(id(EngineParameter::MasterPitchShift), 0, 1.0f));
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, 1200);
    ASSERT_TRUE(engine->set_param(id(EngineParameter::MasterFineTune), 0, 2.0f));
    run(*engine, 2200);  // 1200 + ~2000*2 > 4800: already finished live
    EXPECT_EQ(engine->voices_in_use(), 0);
}

// setParam(MasterPitchShift) followed by noteOn in the same block gives the new note the new pitch.
TEST(Engine, PitchShiftBeforeNoteOnInSameBlockAppliesToNewNote) {
    constexpr int32_t kClipFrames = 4800;
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(constant_clip(kClipFrames, .1f));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    ASSERT_TRUE(engine->set_param(id(EngineParameter::MasterPitchShift), 0, 2.0f));
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, 2500);
    EXPECT_EQ(engine->voices_in_use(), 0);
}

// A full +-50 ct MasterFineTune move on a ringing 440 Hz sine ramps through the 5 ms smoothing with no discontinuity.
TEST(Engine, FineTuneFiftyCentsMoveRampsSmoothlyWithoutStep) {
    std::unique_ptr<Engine> engine = make_engine();
    int32_t handle = engine->register_clip(sine_clip(kRate, .25f, 440.0));
    ASSERT_TRUE(engine->set_bank(every_layer(handle)));
    ASSERT_TRUE(engine->note_on(0, 0, 1.0f, 0));
    run(*engine, 2048);  // past attack

    const float up50 = std::pow(2.0f, 50.0f / 1200.0f);
    const float down50 = std::pow(2.0f, -50.0f / 1200.0f);
    ASSERT_TRUE(engine->set_param(id(EngineParameter::MasterFineTune), 0, up50));
    std::vector<float> a = render(*engine, 2048);
    ASSERT_TRUE(engine->set_param(id(EngineParameter::MasterFineTune), 0, down50));
    std::vector<float> b = render(*engine, 2048);

    std::vector<float> combined;
    combined.reserve(a.size() + b.size());
    combined.insert(combined.end(), a.begin(), a.end());
    combined.insert(combined.end(), b.begin(), b.end());

    float max_step = 0.0f;
    float signal_peak = 0.0f;
    for (size_t i = 2; i < combined.size(); i += 2) {
        signal_peak = std::fmax(signal_peak, std::fabs(combined[i]));
        max_step = std::fmax(max_step, std::fabs(combined[i] - combined[i - 2]));
    }
    EXPECT_GT(signal_peak, .1f);
    // Max slope of a 440 Hz * 1.03 sine at 48 kHz is 2*pi*453/48000 * peak ~= 0.059 * peak; a click step would exceed 0.15 * peak.
    EXPECT_LT(max_step, signal_peak * 0.12f);
}

}  // namespace
}  // namespace zenezing
