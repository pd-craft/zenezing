#include <gtest/gtest.h>

#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <filesystem>
#include <fstream>
#include <iterator>
#include <limits>
#include <vector>

#include "voice/wav_reader.h"

namespace zenezing {
namespace {

constexpr uint16_t kPcm = 1, kFloat = 3;

void put_u16(std::vector<uint8_t>& out, uint32_t value) {
    out.push_back(static_cast<uint8_t>(value));
    out.push_back(static_cast<uint8_t>(value >> 8));
}
void put_u32(std::vector<uint8_t>& out, uint32_t value) {
    put_u16(out, value & 0xFFFF);
    put_u16(out, value >> 16);
}
void put_tag(std::vector<uint8_t>& out, const char* tag) { out.insert(out.end(), tag, tag + 4); }
void put_chunk(std::vector<uint8_t>& out, const char* tag, const std::vector<uint8_t>& body) {
    put_tag(out, tag);
    put_u32(out, static_cast<uint32_t>(body.size()));
    out.insert(out.end(), body.begin(), body.end());
    if (body.size() & 1) out.push_back(0);
}

struct WavSpec {
    uint16_t format = kPcm, channels = 1, bits = 16;
    uint32_t rate = 44100;
    std::vector<int32_t> samples;  // interleaved integer sample values
    bool chunk_before_data = false, chunks_after_data = false;
};

// A WAV file in memory, little-endian, written as the RIFF layout says.
std::vector<uint8_t> wav_bytes(const WavSpec& spec) {
    std::vector<uint8_t> fmt;
    put_u16(fmt, spec.format);
    put_u16(fmt, spec.channels);
    put_u32(fmt, spec.rate);
    put_u32(fmt, spec.rate * spec.channels * (spec.bits / 8u));
    put_u16(fmt, spec.channels * (spec.bits / 8u));
    put_u16(fmt, spec.bits);
    std::vector<uint8_t> data;
    for (int32_t sample : spec.samples)
        for (uint32_t byte = 0; byte < spec.bits / 8u; byte++)
            data.push_back(static_cast<uint8_t>(static_cast<uint32_t>(sample) >> (8 * byte)));
    std::vector<uint8_t> body;
    put_tag(body, "WAVE");
    put_chunk(body, "fmt ", fmt);
    if (spec.chunk_before_data) put_chunk(body, "LIST", {'a', 'b', 'c'});  // odd length: padded
    put_chunk(body, "data", data);
    if (spec.chunks_after_data) {
        put_chunk(body, "smpl", std::vector<uint8_t>(36, 0));
        put_chunk(body, "LIST", {'x'});
    }
    std::vector<uint8_t> file;
    put_tag(file, "RIFF");
    put_u32(file, static_cast<uint32_t>(body.size()));
    file.insert(file.end(), body.begin(), body.end());
    return file;
}

WavResult read(const std::vector<uint8_t>& bytes) { return read_wav(bytes.data(), bytes.size(), 0, 0); }

TEST(WavReader, Reads16BitMono) {
    WavSpec spec;
    spec.samples = {0, 16384, -32768, 32767, -1};
    WavResult result = read(wav_bytes(spec));
    ASSERT_EQ(result.status, WavStatus::Ok);
    EXPECT_EQ(result.bits, 16);
    EXPECT_EQ(result.clip.channels, 1);
    EXPECT_EQ(result.clip.sample_rate, 44100);
    ASSERT_EQ(result.clip.frames, 5);
    const float* s = result.clip.samples.get();
    EXPECT_EQ(s[0], 0.0f);
    EXPECT_EQ(s[1], .5f);
    EXPECT_EQ(s[2], -1.0f);
    EXPECT_EQ(s[3], 32767.0f / 32768.0f);
    EXPECT_EQ(s[4], -1.0f / 32768.0f);
}

TEST(WavReader, Reads16BitStereoWithChunksAroundTheData) {
    WavSpec spec;
    spec.channels = 2;
    spec.rate = 48000;
    spec.samples = {8192, -8192, 0, 32767};
    spec.chunk_before_data = true;
    spec.chunks_after_data = true;
    WavResult result = read(wav_bytes(spec));
    ASSERT_EQ(result.status, WavStatus::Ok);
    EXPECT_EQ(result.clip.channels, 2);
    EXPECT_EQ(result.clip.sample_rate, 48000);
    ASSERT_EQ(result.clip.frames, 2);
    EXPECT_EQ(result.clip.samples[0], .25f);
    EXPECT_EQ(result.clip.samples[1], -.25f);
    EXPECT_EQ(result.clip.samples[3], 32767.0f / 32768.0f);
}

TEST(WavReader, Reads24BitMonoAndStereo) {
    WavSpec mono;
    mono.bits = 24;
    mono.samples = {4194304, -8388608, 8388607, -1};
    WavResult result = read(wav_bytes(mono));
    ASSERT_EQ(result.status, WavStatus::Ok);
    EXPECT_EQ(result.bits, 24);
    ASSERT_EQ(result.clip.frames, 4);
    EXPECT_EQ(result.clip.samples[0], .5f);
    EXPECT_EQ(result.clip.samples[1], -1.0f);
    EXPECT_EQ(result.clip.samples[2], 8388607.0f / 8388608.0f);
    EXPECT_EQ(result.clip.samples[3], -1.0f / 8388608.0f);

    WavSpec stereo = mono;
    stereo.channels = 2;
    WavResult pair = read(wav_bytes(stereo));
    ASSERT_EQ(pair.status, WavStatus::Ok);
    EXPECT_EQ(pair.clip.channels, 2);
    EXPECT_EQ(pair.clip.frames, 2);
    EXPECT_EQ(pair.clip.samples[1], -1.0f);
}

TEST(WavReader, RejectsOtherFormats) {
    WavSpec eight_bit;
    eight_bit.bits = 8;
    eight_bit.samples = {1, 2};
    EXPECT_EQ(read(wav_bytes(eight_bit)).status, WavStatus::UnsupportedFormat);
    WavSpec floats;
    floats.format = kFloat;
    floats.bits = 32;
    floats.samples = {0, 0};
    EXPECT_EQ(read(wav_bytes(floats)).status, WavStatus::UnsupportedFormat);
    WavSpec three_channels;
    three_channels.channels = 3;
    three_channels.samples = {1, 2, 3};
    EXPECT_EQ(read(wav_bytes(three_channels)).status, WavStatus::UnsupportedFormat);
    WavSpec thirty_two;
    thirty_two.bits = 32;
    thirty_two.samples = {1};
    EXPECT_EQ(read(wav_bytes(thirty_two)).status, WavStatus::UnsupportedFormat);
}

TEST(WavReader, RejectsBrokenFiles) {
    WavSpec spec;
    spec.samples = {1, 2, 3, 4};
    std::vector<uint8_t> good = wav_bytes(spec);
    std::vector<uint8_t> cut(good.begin(), good.end() - 2);  // the data chunk claims more than the file holds
    EXPECT_EQ(read(cut).status, WavStatus::Truncated);
    std::vector<uint8_t> not_riff = good;
    not_riff[0] = 'X';
    EXPECT_EQ(read(not_riff).status, WavStatus::NotWave);
    EXPECT_EQ(read_wav(nullptr, 0, 0, 0).status, WavStatus::NotWave);
    EXPECT_EQ(read(std::vector<uint8_t>(good.begin(), good.begin() + 20)).status, WavStatus::Truncated);
    WavSpec empty;
    EXPECT_EQ(read(wav_bytes(empty)).status, WavStatus::Empty);
    EXPECT_EQ(read(std::vector<uint8_t>(good.begin(), good.begin() + 12)).status, WavStatus::NotWave);
}

// The voice end is computed at load: the last audible frame, trailing silence cut.
TEST(WavReader, SetsTheVoiceEndAtLoad) {
    WavSpec spec;
    spec.channels = 2;
    spec.samples = {1000, 0, 0, 1000, 0, 0, 0, 0};  // frame 1 is the last with a sample above −96 dBFS
    WavResult result = read(wav_bytes(spec));
    ASSERT_EQ(result.status, WavStatus::Ok);
    EXPECT_EQ(result.clip.frames, 4);
    EXPECT_EQ(result.clip.end_frames, 2);
}

// The bank's trims: only the kept frames are converted; the file's frame count is reported for the manifest check.
TEST(WavReader, KeepsOnlyTheFramesBetweenTheTrims) {
    WavSpec spec;
    spec.channels = 2;
    spec.samples = {1, 2, 8192, -8192, 16384, -16384, 3, 4, 5, 6};  // five frames
    std::vector<uint8_t> bytes = wav_bytes(spec);
    WavResult result = read_wav(bytes.data(), bytes.size(), 1, 2);
    ASSERT_EQ(result.status, WavStatus::Ok);
    EXPECT_EQ(result.file_frames, 5);
    ASSERT_EQ(result.clip.frames, 2);
    EXPECT_EQ(result.clip.samples[0], .25f);
    EXPECT_EQ(result.clip.samples[1], -.25f);
    EXPECT_EQ(result.clip.samples[2], .5f);
    EXPECT_EQ(result.clip.samples[3], -.5f);
    EXPECT_EQ(result.clip.end_frames, 2);
    EXPECT_EQ(read(bytes).clip.frames, 5);
    EXPECT_EQ(read(bytes).file_frames, 5);
}

TEST(WavReader, RefusesTrimsThatLeaveNoFrameOrAreNegative) {
    WavSpec spec;
    spec.samples = {1, 2, 3, 4};
    std::vector<uint8_t> bytes = wav_bytes(spec);
    EXPECT_EQ(read_wav(bytes.data(), bytes.size(), 2, 1).status, WavStatus::Ok);
    EXPECT_EQ(read_wav(bytes.data(), bytes.size(), 2, 2).status, WavStatus::BadTrim);
    EXPECT_EQ(read_wav(bytes.data(), bytes.size(), 4, 0).status, WavStatus::BadTrim);
    EXPECT_EQ(read_wav(bytes.data(), bytes.size(), 0, 4).status, WavStatus::BadTrim);
    EXPECT_EQ(read_wav(bytes.data(), bytes.size(), -1, 0).status, WavStatus::BadTrim);
    EXPECT_EQ(read_wav(bytes.data(), bytes.size(), 0, -1).status, WavStatus::BadTrim);
    EXPECT_EQ(read_wav(bytes.data(), bytes.size(), std::numeric_limits<int32_t>::max(),
                       std::numeric_limits<int32_t>::max())
                  .status,
              WavStatus::BadTrim);
}

// A cut end: the voice end (and with it the clip-end fade) lies within the kept frames.
TEST(WavReader, SetsTheVoiceEndWithinTheKeptFrames) {
    WavSpec spec;
    spec.samples = {1000, 1000, 1000, 1000, 1000, 0};
    std::vector<uint8_t> bytes = wav_bytes(spec);
    WavResult result = read_wav(bytes.data(), bytes.size(), 1, 2);
    ASSERT_EQ(result.status, WavStatus::Ok);
    EXPECT_EQ(result.clip.frames, 3);
    EXPECT_EQ(result.clip.end_frames, 3);
}

// Every WAV of a local bank directory decodes (real files; skipped unless ZENEZING_SAMPLES_DIR names the directory).
TEST(WavReader, ReadsTheLocalBankFiles) {
    const char* dir = std::getenv("ZENEZING_SAMPLES_DIR");
    if (dir == nullptr) GTEST_SKIP() << "ZENEZING_SAMPLES_DIR not set";
    int32_t files = 0;
    int64_t bytes = 0;
    for (const auto& entry : std::filesystem::recursive_directory_iterator(dir)) {
        if (entry.path().extension() != ".wav") continue;
        std::ifstream in(entry.path(), std::ios::binary);
        std::vector<uint8_t> content((std::istreambuf_iterator<char>(in)), std::istreambuf_iterator<char>());
        WavResult result = read(content);
        ASSERT_EQ(result.status, WavStatus::Ok) << entry.path();
        EXPECT_GT(result.clip.end_frames, 0) << entry.path();
        EXPECT_LE(result.clip.end_frames, result.clip.frames) << entry.path();
        bytes += clip_bytes(result.clip.frames, result.clip.channels);
        files++;
    }
    EXPECT_GT(files, 0);
    std::printf("%d files, %lld bytes as float\n", files, static_cast<long long>(bytes));
}

}  // namespace
}  // namespace zenezing
