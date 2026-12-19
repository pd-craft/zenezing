#include "voice/wav_reader.h"

#include <cstring>
#include <limits>
#include <new>

namespace zenezing {

namespace {

constexpr uint16_t kFormatPcm = 1;
constexpr uint64_t kRiffHeaderBytes = 12, kChunkHeaderBytes = 8, kFmtBytes = 16;
constexpr float k16BitScale = 1.0f / 32768.0f;
constexpr float k24BitScale = 1.0f / 8388608.0f;
constexpr uint32_t k24BitSign = 0x800000U;
constexpr int32_t k24BitRange = 0x1000000;

uint16_t u16(const uint8_t* p) noexcept {
    return static_cast<uint16_t>(static_cast<uint32_t>(p[0]) | (static_cast<uint32_t>(p[1]) << 8U));
}
uint32_t u32(const uint8_t* p) noexcept {
    return static_cast<uint32_t>(p[0]) | (static_cast<uint32_t>(p[1]) << 8U) | (static_cast<uint32_t>(p[2]) << 16U) |
           (static_cast<uint32_t>(p[3]) << 24U);
}
bool is_tag(const uint8_t* p, const char* tag) noexcept { return std::memcmp(p, tag, 4) == 0; }

float sample_16(const uint8_t* p) noexcept { return static_cast<float>(static_cast<int16_t>(u16(p))) * k16BitScale; }
float sample_24(const uint8_t* p) noexcept {
    uint32_t raw =
        static_cast<uint32_t>(p[0]) | (static_cast<uint32_t>(p[1]) << 8U) | (static_cast<uint32_t>(p[2]) << 16U);
    int32_t value = static_cast<int32_t>(raw);
    if ((raw & k24BitSign) != 0U) value -= k24BitRange;
    return static_cast<float>(value) * k24BitScale;
}

WavResult failed(WavStatus status) noexcept {
    WavResult result;
    result.status = status;
    return result;
}

struct WavChunks {
    const uint8_t* fmt = nullptr;
    const uint8_t* data = nullptr;
    uint64_t data_bytes = 0;
    WavStatus error = WavStatus::Ok;
};

WavChunks find_chunks(const uint8_t* bytes, size_t size) noexcept {
    WavChunks chunks;
    for (uint64_t at = kRiffHeaderBytes; at + kChunkHeaderBytes <= size;) {
        const uint8_t* chunk = bytes + at;
        uint64_t length = u32(chunk + 4);
        uint64_t left = size - at - kChunkHeaderBytes;
        if (is_tag(chunk, "fmt ")) {
            if (length < kFmtBytes || length > left) {
                chunks.error = WavStatus::Truncated;
                return chunks;
            }
            chunks.fmt = chunk + kChunkHeaderBytes;
        } else if (is_tag(chunk, "data")) {
            if (length > left) {
                chunks.error = WavStatus::Truncated;
                return chunks;
            }
            chunks.data = chunk + kChunkHeaderBytes;
            chunks.data_bytes = length;
        }
        at += kChunkHeaderBytes + length + (length & 1ULL);  // chunks are padded to an even length
    }
    if (chunks.fmt == nullptr || chunks.data == nullptr) chunks.error = WavStatus::NotWave;
    return chunks;
}

}  // namespace

WavResult read_wav(const uint8_t* bytes, size_t size, int32_t start_trim_frames, int32_t end_trim_frames) noexcept {
    if (bytes == nullptr || size < kRiffHeaderBytes || !is_tag(bytes, "RIFF") || !is_tag(bytes + 8, "WAVE"))
        return failed(WavStatus::NotWave);
    WavChunks chunks = find_chunks(bytes, size);
    if (chunks.error != WavStatus::Ok) return failed(chunks.error);
    const uint8_t* fmt = chunks.fmt;
    const uint8_t* data = chunks.data;
    uint64_t data_bytes = chunks.data_bytes;
    uint16_t format = u16(fmt), channels = u16(fmt + 2), block_align = u16(fmt + 12), bits = u16(fmt + 14);
    uint32_t rate = u32(fmt + 4);
    constexpr uint32_t kMaxRate = static_cast<uint32_t>(std::numeric_limits<int32_t>::max());
    if (format != kFormatPcm || (channels != 1 && channels != 2) || (bits != 16 && bits != 24) ||
        block_align != channels * (bits / 8) || rate == 0 || rate > kMaxRate)
        return failed(WavStatus::UnsupportedFormat);
    uint64_t file_frames = data_bytes / block_align;
    if (file_frames == 0) return failed(WavStatus::Empty);
    // A voice addresses its clip with 32-bit sample counts.
    if (file_frames * channels > static_cast<uint64_t>(std::numeric_limits<int32_t>::max()))
        return failed(WavStatus::UnsupportedFormat);
    if (start_trim_frames < 0 || end_trim_frames < 0 ||
        static_cast<uint64_t>(start_trim_frames) + static_cast<uint64_t>(end_trim_frames) >= file_frames)
        return failed(WavStatus::BadTrim);
    // Only the kept frames are converted: the clip memory never holds the trimmed ones.
    uint64_t frames = file_frames - static_cast<uint64_t>(start_trim_frames) - static_cast<uint64_t>(end_trim_frames);
    size_t count = static_cast<size_t>(frames * channels);
    WavResult result;
    result.clip.samples = decltype(result.clip.samples)(new (std::nothrow) float[count]);
    if (result.clip.samples == nullptr) return failed(WavStatus::OutOfMemory);
    float* out = result.clip.samples.get();
    size_t sample_bytes = bits / 8;
    const uint8_t* first = data + static_cast<size_t>(start_trim_frames) * block_align;
    for (size_t i = 0; i < count; i++)
        out[i] = bits == 16 ? sample_16(first + i * sample_bytes) : sample_24(first + i * sample_bytes);
    result.status = WavStatus::Ok;
    result.bits = bits;
    result.file_frames = static_cast<int32_t>(file_frames);
    result.clip.frames = static_cast<int32_t>(frames);
    result.clip.channels = channels;
    result.clip.sample_rate = static_cast<int32_t>(rate);
    int32_t audible = audible_frames(out, result.clip.frames, channels);
    result.clip.end_frames = voice_end_frames(audible, result.clip.sample_rate);
    return result;
}

}  // namespace zenezing
