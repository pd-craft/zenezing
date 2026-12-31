// The performance trace (debug and measure builds): the engine's hooks push fixed records into two preallocated rings,
// one from the audio thread and one from the main thread; the writer thread drains them and writes the trace lines
// (format: trace/trace_format.h). The audio thread only stamps CLOCK_MONOTONIC and pushes; a full ring drops the
// record and counts it.
#pragma once

#include <array>
#include <atomic>
#include <condition_variable>
#include <cstdint>
#include <mutex>
#include <thread>

#include "core/spsc_queue.h"
#include "trace/trace_format.h"

namespace zenezing {
class Engine;
class MixerKernel;
}  // namespace zenezing

namespace zenezing::trace {

// Audio ring slots: about 8 s of 96-frame callbacks at 48 kHz plus their notes (a writer stalled that long
// loses none).
constexpr uint32_t kAudioRingCapacity = 4096;
// Main ring slots: a note, a hit and a flash per touch, a few screen changes; the writer drains it every tick.
constexpr uint32_t kMainRingCapacity = 256;
// Traced notes started and still waiting for their first audible frame, at once.
constexpr int32_t kTracedVoiceCapacity = 64;
// Notes the writer joins at once (power of two: indexed by id).
constexpr int32_t kNoteTableCapacity = 256;
// Callbacks whose render times one S2 summarises; more in one second are left out of its median and max.
constexpr int32_t kStatsBlockCapacity = 4096;
// Open screens the C1 snapshot lists, and the longest screen key, the terminating zero included.
constexpr int32_t kScreenCapacity = 8;
constexpr int32_t kScreenKeyCapacity = 32;
constexpr int64_t kWriterTickUs = 20'000;
constexpr int64_t kStatsPeriodUs = 1'000'000;
constexpr int64_t kSetupPeriodUs = 10'000'000;
// A note with only one of its two records after this long is written with what it has.
constexpr int64_t kNoteExpiryUs = 2'000'000;

// Writer thread only: receives each line (no newline) with its logcat tag (kTraceTag, or kAppTag for the trace's own
// notes).
using LineSink = void (*)(void* context, const char* tag, const char* line);

// CLOCK_MONOTONIC in nanoseconds; the one time source of every stamp.
int64_t now_ns() noexcept [[clang::nonblocking]];

class Tracer {
public:
    // Not real-time. `engine` outlives the tracer. With `run_writer` false no thread starts and the owner calls tick
    // (host tests).
    Tracer(const Engine& engine, LineSink sink, void* context, bool run_writer);
    // Stops the writer after one last tick. Only while no render uses the tracer.
    ~Tracer();
    Tracer(const Tracer&) = delete;
    Tracer& operator=(const Tracer&) = delete;
    Tracer(Tracer&&) = delete;
    Tracer& operator=(Tracer&&) = delete;

    // Main thread only (the engine's producer).
    int32_t next_note_id() noexcept [[clang::nonblocking]];
    // Stamps jniReturn: called right after the note's queue push (or its refusal).
    void note_sent(int32_t id, int32_t pad, NoteStatus status, int64_t touch_ns) noexcept [[clang::nonblocking]];
    // The hit that led to the last note sent (-1 = none since the last hit): strength -1 and height below 0 for a sound
    // without a hit; height = the touch's height in its key's strength range,
    // 0 (the loudest end: a pad's top, a piano key's bottom) to 1 (the softest).
    void hit(int32_t pad, int32_t strength, int32_t layer, float gain, float height) noexcept [[clang::nonblocking]];
    void screen(const char* key, bool open) noexcept [[clang::nonblocking]];
    // The pad canvas drew a played hit's flash for the first time (F1); the times in ns, 0 = not known.
    void flash(int32_t pad, int64_t touch_ns, int64_t frame_ns, int64_t present_ns) noexcept [[clang::nonblocking]];

    // Any thread but the audio thread: the I1 set-up fields and the JVM counters.
    void set_app(const char* commit, const char* device, const char* os, const char* extras);
    void set_display(float refresh_hz, int32_t width, int32_t height);
    void set_bank(const char* bank_id);
    void set_stream(int32_t sample_rate, int32_t burst_frames, int32_t buffer_frames, const char* sharing);
    void set_jvm(int64_t alloc_bytes, int64_t gc_count) noexcept;

    // Audio thread only (the callback; the first of a stream calls stream_started before its render).
    void stream_started() noexcept [[clang::nonblocking]];
    // The stream's own xrun count (it restarts at 0 with each stream); below 0 = not available.
    void set_stream_xruns(int32_t count) noexcept [[clang::nonblocking]];
    void block_begin() noexcept [[clang::nonblocking]];
    // Each sub-block, after its commands were applied and before it renders (N1 render).
    void sub_block_begin() noexcept [[clang::nonblocking]];
    // A traced note took voice `slot`; false when too many wait for their onset (recorded untraced, take no onset).
    bool note_started(int32_t id, int32_t slot, int64_t pop_ns) noexcept [[clang::nonblocking]];
    // Also the thread that opens a stream, before the stream starts (Engine::apply_queued_without_notes).
    void note_dropped(int32_t id, NoteStatus status, int64_t pop_ns) noexcept [[clang::nonblocking]];
    // After each sub-block: the onsets of the waiting notes.
    void sub_block_rendered(MixerKernel& kernel) noexcept [[clang::nonblocking]];
    void block_end(const float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]];

    // Writer thread only (or the owner without one): drains both rings and writes what is due at `now_us`.
    void tick(int64_t now_us);

    // Any thread: records refused by a full ring since create.
    int64_t dropped_audio_records() const noexcept { return dropped_audio_.load(std::memory_order_relaxed); }
    int64_t dropped_main_records() const noexcept { return dropped_main_.load(std::memory_order_relaxed); }

private:
    enum class AudioKind : int32_t { Block, Played };
    struct BlockRecord {
        int64_t start_ns, end_ns;
        int32_t frames;
        bool first_of_stream;
    };
    struct PlayedRecord {
        int64_t pop_ns, render_ns;  // render_ns 0 = no onset taken
        int32_t id, frame_offset;
        NoteStatus status;
    };
    struct AudioRecord {
        AudioKind kind;
        union {
            BlockRecord block;
            PlayedRecord played;
        };
    };
    enum class MainKind : int32_t { Sent, Hit, Screen, Flash };
    struct SentRecord {
        int64_t touch_ns, jni_return_ns;
        int32_t id, pad;
        NoteStatus status;
    };
    struct HitRecord {
        int64_t now_ns;
        int32_t note, pad, strength, layer;
        float gain, height;
    };
    struct ScreenRecord {
        int64_t now_ns;
        bool open;
        std::array<char, kScreenKeyCapacity> key;
    };
    struct FlashRecord {
        int64_t now_ns, touch_ns, frame_ns, present_ns;
        int32_t pad;
    };
    struct MainRecord {
        MainKind kind;
        union {
            SentRecord sent;
            HitRecord hit;
            ScreenRecord screen;
            FlashRecord flash;
        };
    };
    struct WaitingVoice {
        int32_t slot, id;
        int64_t pop_ns;
    };
    struct PendingNote {
        int32_t id = 0;
        bool sent = false, played = false;
        SentRecord sent_record{};
        PlayedRecord played_record{};
        const char* input = kInputNone;
        int64_t first_seen_us = 0;
        int64_t ready_tick = -1;
    };

    void push_audio(const AudioRecord& record) noexcept [[clang::nonblocking]];
    void push_main(const MainRecord& record) noexcept [[clang::nonblocking]];
    void run_writer();
    void write(const char* tag, const char* line);
    PendingNote& pending(int32_t id, int64_t now_us);
    void write_note(PendingNote& note);
    void write_stats(int64_t now_us);
    void write_setup(int64_t now_us);
    void drain_main(int64_t now_us);
    void drain_audio(int64_t now_us);
    void handle_hit(const HitRecord& hit);
    void handle_screen(const ScreenRecord& screen);
    void flush_notes(int64_t now_us);
    void change_setup_locked(const Setup& next);

    // Fields grouped by alignment (64-byte SPSC rings, 8-byte scalars/handles, 4-byte scalars, 1-byte flags/chars)
    // to keep padding minimal.
    SpscQueue<AudioRecord, kAudioRingCapacity> audio_ring_;
    SpscQueue<MainRecord, kMainRingCapacity> main_ring_;

    const Engine& engine_;
    const LineSink sink_;
    void* const context_;

    // Audio thread only (8-byte).
    int64_t block_start_ns_ = 0, sub_block_start_ns_ = 0;

    // Written by one thread each (audio: frames, full scale, xruns, audio drops; main: main drops; the JVM native
    // call: the JVM counters), relaxed; read by the writer.
    std::atomic<int64_t> audio_frames_{0};
    std::atomic<int64_t> full_scale_{0};
    std::atomic<int64_t> xruns_{-1};
    std::atomic<int64_t> dropped_audio_{0};
    std::atomic<int64_t> dropped_main_{0};
    std::atomic<int64_t> jvm_alloc_bytes_{-1};
    std::atomic<int64_t> gc_count_{-1};
    static_assert(std::atomic<int64_t>::is_always_lock_free, "the counters are shared with the audio thread");

    // The set-up fields, written by main or Oboe's error thread, copied by the writer; never the audio thread.
    int64_t setup_version_ = 1;
    // Writer thread only (8-byte).
    int64_t last_block_start_ns_ = 0;
    int64_t copied_version_ = 0, written_version_ = 0;
    int64_t tick_ = 0, last_stats_us_ = 0, last_setup_us_ = 0, reported_drops_ = 0;

    std::mutex setup_mutex_;
    std::mutex stop_mutex_;
    std::condition_variable stop_signal_;
    std::thread writer_;
    Setup setup_;
    Setup written_setup_;  // the set-up the writer's lines use: a copy taken under setup_mutex_
    // Audio thread only.
    std::array<WaitingVoice, kTracedVoiceCapacity> waiting_{};
    // Writer thread only.
    std::array<PendingNote, kNoteTableCapacity> notes_{};

    // Main thread only (4-byte).
    int32_t last_note_id_ = 0;
    int32_t unclaimed_note_ = -1;
    // Audio thread only (4-byte).
    int32_t stream_xruns_ = 0;
    int32_t waiting_count_ = 0;
    // Writer thread only (4-byte).
    int32_t render_count_ = 0, render_max_us_ = 0, max_gap_us_ = 0;
    std::array<int32_t, kStatsBlockCapacity> render_us_{};

    // Audio thread only (1-byte).
    bool first_of_stream_ = true;
    // Writer stop signal (1-byte, guarded by stop_mutex_).
    bool stopping_ = false;
    // Writer thread only (1-byte).
    std::array<std::array<char, kScreenKeyCapacity>, kScreenCapacity> screens_{};
    std::array<char, kLineCapacity> line_{};
};

}  // namespace zenezing::trace
