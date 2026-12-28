// The engine core: the mixer kernel with its voice pool, the clip table, the pad layers, and the queues between the
// main thread (the one producer) and the audio thread. No Oboe, JNI or log here; with a tracer set, the hooks hand
// stamps and records to it (trace/tracer.h).
#pragma once

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>

#include "chain/chain_definition.h"
#include "core/spsc_queue.h"
#include "dsp/mixer_kernel.h"
#include "voice/clip.h"

namespace zenezing {

namespace trace {
class Tracer;
}

// Sample layers per pad, in the hit strength's layer numbers (shared touch/HitStrength.kt: 0 loud, 1 medium, 2 soft).
constexpr int32_t kLayerCount = 3;
// Playable pad slots: a pad's layers and its notes. Pad k plays on pad bus k modulo the active pad buses (at most
// chain::kPadCount; EngineParameter::PadBuses), so slots beyond them share them.
constexpr int32_t kMaxPadCount = 36;
// Clips held at once: a bank's distinct files (at most 36 pads × 3 layers; pads share recordings, so far fewer) and the
// old bank's while it rings out.
constexpr int32_t kClipCapacity = 128;
constexpr int32_t kNoClip = -1;
// Longest sub-block; the stream's callback asks for any frame count and is cut into sub-blocks of the configured size.
constexpr int32_t kMaxSubBlockFrames = 128;
// Command queue slots (power of two): a bank change takes 108 at once and a preset every parameter lane, both possibly
// queued while the stream is stopped; the rest are a few per touch or UI frame.
constexpr uint32_t kCommandCapacity = 512;

// What a pad's layer plays: a registered clip (kNoClip = silent), its calibrated gain and its shift in semitones.
// A bank with fewer layers repeats a clip across layers; that rule is the bank model's, not the engine's.
struct LayerClip {
    int32_t clip = kNoClip;
    float gain = 0.0f;
    int32_t shift_semitones = 0;
};
using BankLayout = std::array<std::array<LayerClip, kLayerCount>, kMaxPadCount>;

// Heap only (the kernel's fixed arrays are large): made by create. Destroyed on a non-audio thread after the stream
// has stopped; it frees every clip it still holds.
class Engine {
    struct Key {
        explicit Key() = default;
    };

public:
    explicit Engine(Key) noexcept {}

    // Not real-time. nullptr when `table_fingerprint` is not the chain's (a debug build stops there: the Kotlin and C++
    // engine parameter tables differ) or the chain is invalid.
    static std::unique_ptr<Engine> create(uint64_t table_fingerprint, int32_t sample_rate, int32_t sub_block_frames);
    // Not real-time; only while no render runs (stream stopped): the opened stream's rate and the sub-block size.
    // Resets the effect memory; sounding voices go on at the new rate.
    void configure(int32_t sample_rate, int32_t sub_block_frames);
    int32_t sub_block_frames() const noexcept { return sub_block_frames_; }
    // Not real-time; only while no render runs (the last stream closed), before configure and warm_up, which would else carry
    // the voices into the effect memory: every voice ends at once, so nothing that rang goes on in the next stream.
    void end_voices() noexcept { kernel_.end_voices(); }
    // Not real-time; only while no render runs: the diagnostic all-effects bypass (a start extra).
    void set_effects_bypassed(bool bypassed) noexcept;
    // Not real-time; only while no render runs: the latency trace (nullptr = off: no stamp, record or note id).
    void set_trace(trace::Tracer* tracer) noexcept { tracer_ = tracer; }
    // Any thread; it changes only while no render runs.
    trace::Tracer* tracer() const noexcept { return tracer_; }
    // Main thread only: reads one sample per memory page of every registered clip, so a stream start after the app
    // was in the background finds them paged in before the first note.
    void touch_clips() const noexcept;

    // Main thread only (the producer). false = nothing queued: bad input (not counted), or a full queue (counted in
    // dropped_commands). Each command applies at the start of the next sub-block, in push order.
    bool note_on(int32_t pad, int32_t layer, float gain, int64_t event_time_ns) noexcept [[clang::nonblocking]];
    bool set_param(int32_t id, int32_t lane, float value) noexcept [[clang::nonblocking]];
    // The pad × layer table for the next notes, applied as one; sounding voices keep their clips.
    bool set_bank(const BankLayout& layout) noexcept [[clang::nonblocking]];
    // Every sounding voice fades out over the voice release; none is cut.
    bool all_notes_off() noexcept [[clang::nonblocking]];

    // Main thread only. Takes the clip's memory and returns its handle for set_bank; kNoClip when the table is full
    // (the clip is freed).
    int32_t register_clip(Clip clip) noexcept;
    // Main thread only; queued like a command, so it applies after everything pushed before it (a set_bank that stops
    // naming the clip). Later notes on the clip are dropped; the audio thread lets go of it after its last voice ends,
    // and collect_retired frees it. false for a handle that is not registered or already retiring, or a full queue.
    bool retire_clip(int32_t handle) noexcept [[clang::nonblocking]];
    // Main thread only: frees the clips the audio thread has let go of; returns how many.
    int32_t collect_retired() noexcept;
    // Main thread only: clip memory held, registered or waiting to be freed (frames × channels × 4 bytes each).
    int64_t clip_memory_bytes() const noexcept;

    // Audio thread only. Overwrites `output` (interleaved, `channels` per frame) with `frames` frames.
    void render(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]];
    // Not real-time; only while no render runs (stream stopped), on the thread that opens the stream: renders `frames`
    // through the kernel into `output` (dropped), so the first callback finds the code and effect memory paged in. It
    // pops no queue and lets go of no clip and leaves the trace and the calling thread's float mode as they were.
    void warm_up(float* output, int32_t frames, int32_t channels) noexcept;
    // Not real-time; only while no render runs (the last stream closed, the next one not started), on the thread that opens
    // the stream, after warm_up: takes the queues over from the audio thread and applies what is queued as the first render
    // would, but drops each note (counted in dropped_notes), so hits made while no stream ran never sound late.
    void apply_queued_without_notes() noexcept;

    // Any thread; cumulative since create.
    int64_t dropped_notes() const noexcept { return dropped_notes_.load(std::memory_order_relaxed); }
    int64_t dropped_commands() const noexcept { return dropped_commands_.load(std::memory_order_relaxed); }
    // Any thread: voices sounding at the end of the last render, and the most at once since create.
    int32_t voices_in_use() const noexcept { return voices_in_use_.load(std::memory_order_relaxed); }
    int32_t voices_high_water() const noexcept { return voices_high_water_.load(std::memory_order_relaxed); }

private:
    enum class CommandKind : int32_t { NoteOn, SetParam, SetLayer, AllNotesOff, RetireClip };
    struct NoteOn {
        int32_t pad, layer;
        float gain;
        int32_t note_id;        // the trace's note id; 0 = untraced
        int64_t event_time_ns;  // the touch's input time, for the latency trace
    };
    struct SetParam {
        int32_t id, lane;
        float value;
    };
    struct SetLayer {
        int32_t pad, layer, clip;
        float gain, ratio;
    };
    struct Command {
        CommandKind kind;
        union {
            NoteOn note_on;
            SetParam set_param;
            SetLayer set_layer;
            int32_t retire_clip;  // a clip handle
        };
    };
    struct ClipRegistration {
        int32_t handle;
        ClipView view;
        int32_t channels, sample_rate, end_frames;
    };
    // The audio thread's view of a registered clip; view.samples == nullptr = free.
    struct ClipSlot {
        ClipView view;
        int32_t channels = 0, sample_rate = 0, end_frames = 0;
        bool retiring = false;
    };
    struct Layer {
        int32_t clip = kNoClip;
        float gain = 0.0f, ratio = 1.0f;
    };

    bool push(const Command* commands, uint32_t count) noexcept [[clang::nonblocking]];
    void apply_queued() noexcept [[clang::nonblocking]];
    void apply(const ClipRegistration& registration) noexcept [[clang::nonblocking]];
    void apply(const Command& command) noexcept [[clang::nonblocking]];
    void start_note(const NoteOn& note) noexcept [[clang::nonblocking]];
    int32_t free_voice_slot() const noexcept [[clang::nonblocking]];
    void release_retired_clips() noexcept [[clang::nonblocking]];

    // Queues: commands and clip registrations main → audio, let-go clip handles audio → main.
    SpscQueue<Command, kCommandCapacity> commands_;
    // A handle is registered again only after it was let go of, so this queue never fills.
    SpscQueue<ClipRegistration, kClipCapacity> registrations_;
    // Each handle is acknowledged once before main can reuse it, so this queue never fills.
    SpscQueue<int32_t, kClipCapacity> retired_;

    // Main thread only: the clip memory by handle (samples == nullptr = free) and the handles sent to retire.
    std::array<Clip, kClipCapacity> clips_{};
    std::array<bool, kClipCapacity> retire_sent_{};

    // Audio thread only while a stream runs.
    MixerKernel kernel_;
    std::array<ClipSlot, kClipCapacity> clip_slots_{};
    std::array<std::array<Layer, kLayerCount>, kMaxPadCount> layers_{};
    int32_t sub_block_frames_ = 0;

    // Set while no render runs; then read by main and the audio thread.
    trace::Tracer* tracer_ = nullptr;

    // Written by the audio thread only (dropped_notes_ also by apply_queued_without_notes, while none runs), except
    // dropped_commands_ (main thread only); read by any thread.
    std::atomic<int64_t> dropped_notes_{0};
    std::atomic<int64_t> dropped_commands_{0};
    std::atomic<int32_t> voices_in_use_{0};
    std::atomic<int32_t> voices_high_water_{0};
    static_assert(std::atomic<int64_t>::is_always_lock_free && std::atomic<int32_t>::is_always_lock_free,
                  "the counters are shared with the audio thread");
};

}  // namespace zenezing
