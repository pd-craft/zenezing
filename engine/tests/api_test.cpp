#include <gtest/gtest.h>

#include <array>
#include <cstdint>
#include <vector>

#include "api/zenezing_engine.h"
#include "chain/chain_definition.h"
#include "core/engine.h"
#include "voice/wav_reader.h"

namespace {

constexpr int32_t kSubBlock = 128;
constexpr int32_t kRate = 44100;
constexpr int32_t kFrames = 64;

void put_le(std::vector<uint8_t>& out, uint32_t value, int bytes) {
    for (int i = 0; i < bytes; i++) out.push_back(static_cast<uint8_t>(value >> (8 * i)));
}

// A mono 16-bit PCM WAV of `frames` frames at a constant level.
std::vector<uint8_t> mono_wav(int32_t frames, int16_t level) {
    std::vector<uint8_t> out;
    uint32_t data_bytes = static_cast<uint32_t>(frames) * 2;
    out.insert(out.end(), {'R', 'I', 'F', 'F'});
    put_le(out, 36 + data_bytes, 4);
    out.insert(out.end(), {'W', 'A', 'V', 'E', 'f', 'm', 't', ' '});
    put_le(out, 16, 4);
    put_le(out, 1, 2);  // PCM
    put_le(out, 1, 2);  // channels
    put_le(out, kRate, 4);
    put_le(out, kRate * 2, 4);
    put_le(out, 2, 2);
    put_le(out, 16, 2);
    out.insert(out.end(), {'d', 'a', 't', 'a'});
    put_le(out, data_bytes, 4);
    for (int32_t i = 0; i < frames; i++) put_le(out, static_cast<uint16_t>(level), 2);
    return out;
}

struct Layout {
    std::array<int32_t, ZENEZING_BANK_ENTRIES> clips;
    std::array<float, ZENEZING_BANK_ENTRIES> gains;
    std::array<int32_t, ZENEZING_BANK_ENTRIES> shifts;
};

Layout every_entry(int32_t clip) {
    Layout layout;
    layout.clips.fill(clip);
    layout.gains.fill(1.0f);
    layout.shifts.fill(0);
    return layout;
}

}  // namespace

TEST(Api, ReportsItsVersion) {
    EXPECT_EQ(zenezing_engine_api_version(), 4);
}

TEST(Api, RefusesAnotherTableFingerprint) {
#ifdef NDEBUG
    EXPECT_EQ(zenezing_engine_create(zenezing::chain::kTableFingerprint ^ 1, kSubBlock, false), nullptr);
#else
    EXPECT_DEATH(zenezing_engine_create(zenezing::chain::kTableFingerprint ^ 1, kSubBlock, false), "ZENEZING check failed");
#endif
}

// Decode → register → bank → note → retire through the C API, as the JNI bindings call it.
TEST(Api, DecodesRegistersAndQueues) {
    zenezing_engine* engine = zenezing_engine_create(zenezing::chain::kTableFingerprint, kSubBlock, false);
    ASSERT_NE(engine, nullptr);
    std::vector<uint8_t> wav = mono_wav(kFrames, 8192);
    zenezing_clip_facts facts{};
    zenezing_clip* clip = zenezing_clip_decode_wav(wav.data(), wav.size(), 0, 0, &facts);
    ASSERT_NE(clip, nullptr);
    EXPECT_EQ(facts.status, 0);
    EXPECT_EQ(facts.frames, kFrames);
    EXPECT_EQ(facts.channels, 1);
    EXPECT_EQ(facts.sample_rate, kRate);
    EXPECT_EQ(facts.bits, 16);

    int32_t handle = zenezing_engine_register_clip(engine, clip);
    EXPECT_EQ(handle, 0);
    Layout layout = every_entry(handle);
    EXPECT_FALSE(zenezing_engine_set_bank(engine, layout.clips.data(), layout.gains.data(), layout.shifts.data(),
                                     ZENEZING_BANK_ENTRIES - 1));
    EXPECT_TRUE(zenezing_engine_set_bank(engine, layout.clips.data(), layout.gains.data(), layout.shifts.data(),
                                    ZENEZING_BANK_ENTRIES));
    EXPECT_TRUE(zenezing_engine_note_on(engine, 4, 0, 1.0f, 0));
    EXPECT_TRUE(zenezing_engine_note_on(engine, ZENEZING_MAX_PADS - 1, 0, 1.0f, 0));
    EXPECT_FALSE(zenezing_engine_note_on(engine, ZENEZING_MAX_PADS, 0, 1.0f, 0));
    EXPECT_TRUE(zenezing_engine_set_param(engine, 0, 0, 500.0f));
    EXPECT_FALSE(zenezing_engine_set_param(engine, -1, 0, 0.0f));
    EXPECT_TRUE(zenezing_engine_all_notes_off(engine));
    EXPECT_TRUE(zenezing_engine_retire_clip(engine, handle));
    EXPECT_FALSE(zenezing_engine_retire_clip(engine, handle));
    // Nothing renders here, so the audio side has let go of nothing yet.
    EXPECT_EQ(zenezing_engine_collect_retired(engine), 0);
    zenezing_engine_destroy(engine);
}

TEST(Api, ReportsAFailedDecodeAndFreesAStaleClip) {
    const std::array<uint8_t, 12> not_wave{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'A', 'V', 'I', ' '};
    zenezing_clip_facts facts{};
    EXPECT_EQ(zenezing_clip_decode_wav(not_wave.data(), not_wave.size(), 0, 0, &facts), nullptr);
    EXPECT_EQ(facts.status, static_cast<int32_t>(zenezing::WavStatus::NotWave));

    std::vector<uint8_t> wav = mono_wav(kFrames, 100);
    zenezing_clip* stale = zenezing_clip_decode_wav(wav.data(), wav.size(), 0, 0, &facts);
    ASSERT_NE(stale, nullptr);
    zenezing_clip_free(stale);  // AddressSanitizer reports a leak or a double free here

    EXPECT_EQ(zenezing_clip_decode_wav(wav.data(), wav.size(), kFrames, 0, &facts), nullptr);
    EXPECT_EQ(facts.status, static_cast<int32_t>(zenezing::WavStatus::BadTrim));
}

// The facts give the file's frames, the clip holds the frames between the trims.
TEST(Api, DecodesTheTrimmedRangeAndReportsTheFileFrames) {
    zenezing_engine* engine = zenezing_engine_create(zenezing::chain::kTableFingerprint, kSubBlock, false);
    ASSERT_NE(engine, nullptr);
    std::vector<uint8_t> wav = mono_wav(kFrames, 100);
    zenezing_clip_facts facts{};
    constexpr int32_t kStartTrim = 3, kEndTrim = 5;
    int32_t handle =
        zenezing_engine_register_clip(engine, zenezing_clip_decode_wav(wav.data(), wav.size(), kStartTrim, kEndTrim, &facts));
    EXPECT_EQ(handle, 0);
    EXPECT_EQ(facts.frames, kFrames);
    EXPECT_EQ(zenezing_engine_clip_memory_bytes(engine),
              (kFrames - kStartTrim - kEndTrim) * static_cast<int64_t>(sizeof(float)));
    zenezing_engine_destroy(engine);
}

// The bank loader's warm-up and its memory count: one registered clip of kFrames mono frames held as float.
TEST(Api, TouchesAndCountsRegisteredClips) {
    zenezing_engine* engine = zenezing_engine_create(zenezing::chain::kTableFingerprint, kSubBlock, false);
    ASSERT_NE(engine, nullptr);
    EXPECT_EQ(zenezing_engine_clip_memory_bytes(engine), 0);
    std::vector<uint8_t> wav = mono_wav(kFrames, 100);
    zenezing_clip_facts facts{};
    int32_t handle = zenezing_engine_register_clip(engine, zenezing_clip_decode_wav(wav.data(), wav.size(), 0, 0, &facts));
    EXPECT_EQ(handle, 0);
    zenezing_engine_touch_clips(engine);
    EXPECT_EQ(zenezing_engine_clip_memory_bytes(engine), kFrames * static_cast<int64_t>(sizeof(float)));
    zenezing_engine_destroy(engine);
}

// The count the app reads after an output came back: refused commands only, a refused bank layout as its entries.
TEST(Api, CountsTheCommandsAFullQueueRefused) {
    zenezing_engine* engine = zenezing_engine_create(zenezing::chain::kTableFingerprint, kSubBlock, false);
    ASSERT_NE(engine, nullptr);
    for (uint32_t n = 0; n < zenezing::kCommandCapacity; n++) ASSERT_TRUE(zenezing_engine_set_param(engine, 0, 0, 500.0f));
    EXPECT_FALSE(zenezing_engine_set_param(engine, -1, 0, 0.0f));
    EXPECT_EQ(zenezing_engine_dropped_commands(engine), 0);
    EXPECT_FALSE(zenezing_engine_set_param(engine, 0, 0, 500.0f));
    EXPECT_EQ(zenezing_engine_dropped_commands(engine), 1);
    Layout layout = every_entry(-1);
    EXPECT_FALSE(zenezing_engine_set_bank(engine, layout.clips.data(), layout.gains.data(), layout.shifts.data(),
                                          ZENEZING_BANK_ENTRIES));
    EXPECT_EQ(zenezing_engine_dropped_commands(engine), 1 + ZENEZING_BANK_ENTRIES);
    zenezing_engine_destroy(engine);
}
