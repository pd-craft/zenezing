// Stream log lines: logcat tag ZENEZING, priority I, one line each, numbers in the C locale. This comment is the format's one
// definition; fields keep this order, one space apart, and a reader skips keys it does not know.
//   ZENEZING audio: event=<open|reopen> sharing=<exclusive|shared> performance=<lowLatency|none|powerSaving|other>
//              sampleRate=<Hz> format=<float|i16|i24|i32|other> channels=<n> burstFrames=<n> bufferFrames=<n>
//              capacityFrames=<n> mmap=<0|1> api=<aaudio|opensles|other> hint=<0|1> avoidCpu0=<0|1>
//              extras=<key=value;...>
//     (one line) after every open and reopen, read back from the started stream; hint = Oboe's performance hint as
//     requested on the stream (Oboe does not say whether the device's hint session opened; it logs
//     "WARNING ADPF not supported" under tag OboeAudio when it did not); avoidCpu0 = 1 when the audio thread asks
//     for every core but cpu0 (whether the kernel took it is not logged); extras = the start extras in force.
//   ZENEZING audio: event=stop                       a requested stop closed the stream.
//   ZENEZING audio: event=error result=<text>        Oboe closed the stream (a disconnect); one reopen follows.
//   ZENEZING audio: event=failed step=<open|format|buffer|start> result=<text>
//     the stream did not open or start (buffer: the size was not set and the stream goes on with its own).
//   ZENEZING audio: event=closed                     the app's engine holder freed the engine (its last Activity finished).
//   ZENEZING audio: start extras refused, defaults kept: <key;...>   the holder refused these start extras (debug, measure).
#include "io/oboe/audio_output.h"

#include <android/log.h>
#include <pthread.h>
#include <sched.h>
#include <unistd.h>

#include <array>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <memory>

#include "io/audio_cores.h"
#include "trace/tracer.h"

namespace zenezing {

namespace {

constexpr const char* kLogTag = "ZENEZING";
// What thread listings show for the audio thread (15 characters at most).
constexpr const char* kAudioThreadName = "zenezing-audio";

const char* sharing_key(oboe::SharingMode mode) {
    return mode == oboe::SharingMode::Exclusive ? "exclusive" : "shared";
}

const char* performance_key(oboe::PerformanceMode mode) {
    switch (mode) {
    case oboe::PerformanceMode::LowLatency:
        return "lowLatency";
    case oboe::PerformanceMode::None:
        return "none";
    case oboe::PerformanceMode::PowerSaving:
        return "powerSaving";
    default:
        return "other";
    }
}

const char* format_key(oboe::AudioFormat format) {
    switch (format) {
    case oboe::AudioFormat::Float:
        return "float";
    case oboe::AudioFormat::I16:
        return "i16";
    case oboe::AudioFormat::I24:
        return "i24";
    case oboe::AudioFormat::I32:
        return "i32";
    default:
        return "other";
    }
}

const char* api_key(oboe::AudioApi api) {
    switch (api) {
    case oboe::AudioApi::AAudio:
        return "aaudio";
    case oboe::AudioApi::OpenSLES:
        return "opensles";
    default:
        return "other";
    }
}

void log_failed(const char* step, oboe::Result result) {
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "ZENEZING audio: event=failed step=%s result=%s", step,
                        oboe::convertToText(result));
}

// Core `core`'s relative speed as the kernel gives it, 0 when it cannot be read.
int32_t read_core_capacity(int32_t core) {
    std::array<char, 64> path{};
    std::snprintf(path.data(), path.size(), "/sys/devices/system/cpu/cpu%d/cpu_capacity", core);
    std::unique_ptr<std::FILE, int (*)(std::FILE*)> file(std::fopen(path.data(), "re"), std::fclose);
    std::array<char, 16> text{};
    // Under lifecycle_, but a sysfs value comes from kernel memory without waiting, and the callback never takes that lock.
    // NOLINTNEXTLINE(clang-analyzer-unix.BlockInCriticalSection)
    if (file == nullptr || std::fgets(text.data(), text.size(), file.get()) == nullptr) return 0;
    return static_cast<int32_t>(std::strtol(text.data(), nullptr, 10));
}

// The cores the audio thread is to ask for, 0 for none. Not real-time (reads files).
uint64_t choose_audio_cores() {
    // The main thread's cores (its id is the process's), not the caller's: a reopen runs on Oboe's error thread, which
    // may have inherited the audio thread's own set. The kernel refuses a set narrower than its core count, so a device
    // with more than kMaxCores is left alone.
    cpu_set_t set{};
    uint64_t allowed = 0;
    if (sched_getaffinity(getpid(), sizeof(allowed), &set) != 0) return 0;
    std::memcpy(&allowed, &set, sizeof(allowed));
    std::array<int32_t, kMaxCores> capacities{};
    for (int32_t core = 0; core < kMaxCores; core++)
        if (has_core(allowed, core)) capacities[core] = read_core_capacity(core);
    return cores_without_cpu0(capacities, allowed);
}

// One of the three system calls on the audio thread (the others: ask_for_cores and Oboe's performance hint), once per
// stream at its first callback: a thread names only itself here (no other thread knows it), so the monitor can find it.
// The effect analysis cannot see into it.
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wfunction-effects"
void name_audio_thread() noexcept [[clang::nonblocking]] {
    static_cast<void>(pthread_setname_np(pthread_self(), kAudioThreadName));
}

// Thread `thread_id` (0 = the caller) asks for `cores`. On the audio thread once per stream, at its first callback. A
// refused call changes nothing. The system wipes the set when the app moves between cpusets while the stream runs (Pixel 7:
// the notification shade opened and closed); renew_cores and the next open set it again. The effect analysis cannot see
// into it.
void ask_for_cores(pid_t thread_id, uint64_t cores) noexcept [[clang::nonblocking]] {
    cpu_set_t set{};
    std::memcpy(&set, &cores, sizeof(cores));
    static_cast<void>(sched_setaffinity(thread_id, sizeof(cores), &set));
}

// The caller's thread id. No system call: bionic keeps it in the thread's own record (libc/bionic/gettid.cpp). The effect
// analysis cannot see into it.
pid_t own_thread_id() noexcept [[clang::nonblocking]] { return gettid(); }

// The stream's xrun count, -1 when the stream cannot tell. A get*() call on the callback (AAudio reads a counter);
// Oboe's virtual call is opaque to the effect analysis.
int32_t xrun_count(oboe::AudioStream* stream) noexcept [[clang::nonblocking]] {
    if (!stream->isXRunCountSupported()) return -1;
    oboe::ResultWithValue<int32_t> count = stream->getXRunCount();
    return count ? count.value() : -1;
}
#pragma clang diagnostic pop

}  // namespace

AudioOutput::AudioOutput(Engine& engine, int32_t buffer_bursts, bool performance_hint, bool avoid_cpu0,
                         const char* extras) noexcept
    : engine_(engine), buffer_bursts_(buffer_bursts), performance_hint_(performance_hint), avoid_cpu0_(avoid_cpu0) {
    std::snprintf(extras_.data(), extras_.size(), "%s", extras != nullptr ? extras : "");
}

bool AudioOutput::start() {
    std::scoped_lock lock(lifecycle_);
    return running_ || start_locked();
}

bool AudioOutput::resume() {
    // Never waits, as renew_cores: the main thread goes on taking touches while a reopen is under way.
    std::unique_lock lock(lifecycle_, std::try_to_lock);
    if (!lock.owns_lock() || running_) return true;
    return start_locked();
}

void AudioOutput::stop() {
    std::scoped_lock lock(lifecycle_);
    running_ = false;
    if (stream_ == nullptr) return;
    close_locked();
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "ZENEZING audio: event=stop");
}

void AudioOutput::renew_cores() {
    // Never waits: only a reopen on Oboe's error thread can hold the lock here, and the new stream's first callback asks for
    // the cores itself; the main thread goes on taking touches meanwhile.
    std::unique_lock lock(lifecycle_, std::try_to_lock);
    if (!lock.owns_lock()) return;
    pid_t thread_id = audio_thread_id_.load(std::memory_order_relaxed);
    if (audio_cores_ != 0 && thread_id != 0) ask_for_cores(thread_id, audio_cores_);
}

oboe::DataCallbackResult AudioOutput::onAudioReady(oboe::AudioStream* stream, void* audio_data,
                                                   int32_t num_frames) noexcept [[clang::nonblocking]] {
    trace::Tracer* tracer = engine_.tracer();
    if (!thread_named_) {
        name_audio_thread();
        if (audio_cores_ != 0) ask_for_cores(0, audio_cores_);
        audio_thread_id_.store(own_thread_id(), std::memory_order_relaxed);
        thread_named_ = true;
        if (tracer != nullptr) tracer->stream_started();
    }
    if (tracer != nullptr) tracer->set_stream_xruns(xrun_count(stream));
    engine_.render(static_cast<float*>(audio_data), num_frames, channels_);
    return oboe::DataCallbackResult::Continue;
}

void AudioOutput::onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) {
    std::scoped_lock lock(lifecycle_);
    // After a requested stop, or for a stream already replaced, nothing reopens.
    if (!running_ || stream != stream_.get()) return;
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "ZENEZING audio: event=error result=%s", oboe::convertToText(error));
    stream_.reset();
    audio_thread_id_.store(0, std::memory_order_relaxed);
    running_ = open_locked("reopen");
}

bool AudioOutput::start_locked() {
    // What rang when the last stream was stopped or failed must not go on after the silence. Not through the queue: a full one
    // refuses an all-notes-off, and the last callback before a close may have taken it and only begun the fade. No callback
    // runs here: running_ is false only once the last stream is closed (Oboe's close waits for its callback).
    engine_.end_voices();
    engine_.touch_clips();
    running_ = open_locked("open");
    return running_;
}

// Opens the stream at the device's own rate (no rate set, so no converter), reads every fact back, configures the
// engine to them, renders one warm-up block, drops the notes queued while no stream ran and starts.
bool AudioOutput::open_locked(const char* event) {
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setDataCallback(shared_from_this())
        ->setErrorCallback(shared_from_this());
    oboe::Result result = builder.openStream(stream_);
    if (result != oboe::Result::OK) {
        log_failed("open", result);
        stream_.reset();
        return false;
    }
    if (stream_->getFormat() != oboe::AudioFormat::Float || stream_->getChannelCount() < 1) {
        log_failed("format", oboe::Result::ErrorInvalidFormat);
        close_locked();
        return false;
    }
    // Set once after open; the app never grows it.
    oboe::ResultWithValue<int32_t> buffer = stream_->setBufferSizeInFrames(buffer_bursts_ * stream_->getFramesPerBurst());
    if (!buffer) log_failed("buffer", buffer.error());
    // Oboe 1.11.2 (AAudio only) reads this flag in its own callback wrapper: the first callback opens a hint session
    // (APerformanceHint), every callback then reports its measured duration to it. No reportWorkload from
    // onAudioReady: that call reaches an Oboe mutex try_lock, a trace section and the hint service's IPC.
    stream_->setPerformanceHintEnabled(performance_hint_);

    channels_ = stream_->getChannelCount();
    int32_t sub_block_frames = engine_.sub_block_frames();
    engine_.configure(stream_->getSampleRate(), sub_block_frames);
    // Warm-up: one block rendered and dropped before the stream starts, so the first callback finds the code and the
    // effect memory paged in.
    warm_up_block_.assign(static_cast<size_t>(sub_block_frames) * static_cast<size_t>(channels_), 0.0f);
    engine_.warm_up(warm_up_block_.data(), sub_block_frames, channels_);
    // No callback runs here: every caller comes with the last stream closed (Oboe's close waits for its callback), and this
    // one calls back only from requestStart on. After the warm-up, so what is queued meets the engine as in the first render.
    engine_.apply_queued_without_notes();
    thread_named_ = false;
    audio_cores_ = avoid_cpu0_ ? choose_audio_cores() : 0;

    result = stream_->requestStart();
    if (result != oboe::Result::OK) {
        log_failed("start", result);
        close_locked();
        return false;
    }
    if (trace::Tracer* tracer = engine_.tracer())
        tracer->set_stream(stream_->getSampleRate(), stream_->getFramesPerBurst(), stream_->getBufferSizeInFrames(),
                           sharing_key(stream_->getSharingMode()));
    __android_log_print(ANDROID_LOG_INFO, kLogTag,
                        "ZENEZING audio: event=%s sharing=%s performance=%s sampleRate=%d format=%s channels=%d "
                        "burstFrames=%d bufferFrames=%d capacityFrames=%d mmap=%d api=%s hint=%d avoidCpu0=%d "
                        "extras=%s",
                        event, sharing_key(stream_->getSharingMode()), performance_key(stream_->getPerformanceMode()),
                        stream_->getSampleRate(), format_key(stream_->getFormat()), stream_->getChannelCount(),
                        stream_->getFramesPerBurst(), stream_->getBufferSizeInFrames(),
                        stream_->getBufferCapacityInFrames(),
                        oboe::OboeExtensions::isMMapUsed(stream_.get()) ? 1 : 0, api_key(stream_->getAudioApi()),
                        stream_->isPerformanceHintEnabled() ? 1 : 0, audio_cores_ != 0 ? 1 : 0, extras_.data());
    return true;
}

void AudioOutput::close_locked() {
    static_cast<void>(stream_->stop());
    static_cast<void>(stream_->close());
    stream_.reset();
    audio_thread_id_.store(0, std::memory_order_relaxed);
}

}  // namespace zenezing
