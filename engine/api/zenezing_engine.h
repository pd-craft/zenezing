// C API of the ZENEZING audio engine. Called through JNI on Android; kept plain C so other
// bindings (Kotlin/Native cinterop) can use the same header later.
#pragma once

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

enum {  // NOLINT(cppcoreguidelines-use-enum-class): C has no scoped enum
    // Playable pad slots of a bank layout (engine/core/engine.h kMaxPadCount; checked in engine/core/zenezing_engine.cpp); the
    // pad DSP buses are fewer.
    ZENEZING_MAX_PADS = 36,
    // Entries of a bank layout: pads × layers, index pad * layers + layer (engine/core/engine.h BankLayout; checked in
    // engine/core/zenezing_engine.cpp).
    ZENEZING_BANK_ENTRIES = 108,
    // Longest extras text of zenezing_output_create, the terminating zero included.
    ZENEZING_OUTPUT_EXTRAS_CAPACITY = 128,
    // Longest text the trace takes (commit, device, OS, extras, bank id, screen key), the terminating zero included.
    ZENEZING_TRACE_TEXT_CAPACITY = 128,
};

// zenezing_clip_facts.status. The app's ClipDecodeStatus (EngineClips.kt) lists the failures in this order, from 1 without a
// gap; the engine's own WavStatus is checked against these numbers in engine/core/zenezing_engine.cpp.
enum {  // NOLINT(cppcoreguidelines-use-enum-class): C has no scoped enum
    ZENEZING_DECODE_OK = 0,
    ZENEZING_DECODE_NOT_WAVE = 1,
    ZENEZING_DECODE_UNSUPPORTED_FORMAT = 2,
    ZENEZING_DECODE_TRUNCATED = 3,
    ZENEZING_DECODE_EMPTY = 4,
    ZENEZING_DECODE_OUT_OF_MEMORY = 5,
    // A trim is negative, or the two leave no frame.
    ZENEZING_DECODE_BAD_TRIM = 6,
};

#ifdef __cplusplus
extern "C" {
#endif

// The engine: chain, voices, clip table and the queues to the audio thread.
typedef struct zenezing_engine zenezing_engine;
// A decoded clip not yet handed to an engine.
typedef struct zenezing_clip zenezing_clip;
// The audio output stream over one engine (Android only).
typedef struct zenezing_output zenezing_output;
// The latency trace over one engine (debug and measure builds).
typedef struct zenezing_trace zenezing_trace;

// Not real-time. NULL when `table_fingerprint` is not the engine's parameter table or the engine's own chain is
// invalid (a debug build stops there).
zenezing_engine* zenezing_engine_create(uint64_t table_fingerprint, int32_t sub_block_frames, bool effects_bypassed);
// Not real-time; only after the output and then the trace over it are destroyed. Frees every clip it holds.
void zenezing_engine_destroy(zenezing_engine* engine);

// Main thread only (the one producer). false = nothing queued (bad input, or a full queue, which the engine counts).
bool zenezing_engine_note_on(zenezing_engine* engine, int32_t pad, int32_t layer, float gain, int64_t event_time_ns);
bool zenezing_engine_set_param(zenezing_engine* engine, int32_t id, int32_t lane, float value);
// Every sounding voice fades out; zenezing_output_start and _resume end at once what still rings when they open the stream.
bool zenezing_engine_all_notes_off(zenezing_engine* engine);
// The clip (a handle or -1 = silent), gain and shift in semitones of each layout entry; `count` must be
// ZENEZING_BANK_ENTRIES. Applied as one.
bool zenezing_engine_set_bank(zenezing_engine* engine, const int32_t* clips, const float* gains, const int32_t* shifts,
                              int32_t count);
// Takes `clip` in every case; its handle, or -1 when the clip is NULL or invalid, or the clip table or its queue to the audio
// thread is full (the clip is freed).
int32_t zenezing_engine_register_clip(zenezing_engine* engine, zenezing_clip* clip);
// Main thread only. A zenezing_engine_set_bank that stops naming the clip comes first: a layer keeps the handle, and the next
// clip given that number would play on it. Once its last voice has ended, zenezing_engine_collect_retired frees the clip.
// false = not registered, already retiring, or a full queue.
bool zenezing_engine_retire_clip(zenezing_engine* engine, int32_t handle);
// Frees the clips the audio thread has let go of; returns how many.
int32_t zenezing_engine_collect_retired(zenezing_engine* engine);
// Main thread only: reads one sample per memory page of every registered clip (a new bank's warm-up before its first note).
void zenezing_engine_touch_clips(zenezing_engine* engine);
// Main thread only: clip memory held, registered or waiting to be freed, in bytes.
int64_t zenezing_engine_clip_memory_bytes(zenezing_engine* engine);
// Main thread only: commands a full queue refused, cumulative since create (a bank layout counts ZENEZING_BANK_ENTRIES).
int64_t zenezing_engine_dropped_commands(const zenezing_engine* engine);

// What a decode found; `status`: a ZENEZING_DECODE_ value. `frames`: the file's, before the trims.
typedef struct zenezing_clip_facts {
    int32_t status, frames, channels, sample_rate, bits;
} zenezing_clip_facts;
// Any thread but the audio thread (allocates). The clip without the file's first `start_trim_frames` and last
// `end_trim_frames` frames; NULL unless the WAV decoded and the trims leave a frame; `facts` is filled in every case.
zenezing_clip* zenezing_clip_decode_wav(const uint8_t* bytes, size_t size, int32_t start_trim_frames, int32_t end_trim_frames,
                              zenezing_clip_facts* facts);
// A clip never registered (a stale load result).
void zenezing_clip_free(zenezing_clip* clip);

// Android only, not real-time. `buffer_bursts` = buffer size in bursts; `performance_hint` = Oboe's CPU performance
// hint on every stream it opens; `avoid_cpu0` = the audio thread leaves cpu0 where enough equal cores remain
// (engine/io/audio_cores.h); `extras` = the start extras in force, shown in the stream log line (shorter than
// ZENEZING_OUTPUT_EXTRAS_CAPACITY). NULL on bad input.
zenezing_output* zenezing_output_create(zenezing_engine* engine, int32_t buffer_bursts, bool performance_hint, bool avoid_cpu0,
                                        const char* extras);
// Main thread only. Opens and starts the stream (a no-op when it runs); false when it did not open or start (logged). Every
// open, a reopen included, drops the notes queued while no stream ran and applies the rest of the queue. Waits while a reopen
// is under way.
bool zenezing_output_start(zenezing_output* output);
// Main thread only. For a started output: opens the stream as zenezing_output_start does when its reopen failed; false when it
// did not open (logged). Never waits: true, and nothing done, while the stream runs or a reopen is under way.
bool zenezing_output_resume(zenezing_output* output);
// Main thread only. Stops and closes the stream; clips stay in the engine, voices only until the next start.
// Waits while a reopen is under way.
void zenezing_output_stop(zenezing_output* output);
// Main thread only. Asks again for the audio thread's cores (`avoid_cpu0` above), which the system wipes when the app changes
// cpusets; a no-op when no stream runs or no cores were chosen.
void zenezing_output_renew_cores(zenezing_output* output);
// Main thread only; stops first.
void zenezing_output_destroy(zenezing_output* output);

// The trace's writer thread hands each line (no newline) to `sink` with its logcat tag: "ZENEZINGPERF" for the records
// (format: engine/trace/trace_format.h), "ZENEZING" for the trace's own notes.
typedef void (*zenezing_trace_sink)(void* context, const char* tag, const char* line);
// Not real-time; only while no output over `engine` runs (before its first start). Starts the writer thread and
// attaches the trace to the engine's hooks.
zenezing_trace* zenezing_trace_create(zenezing_engine* engine, zenezing_trace_sink sink, void* context);
// Not real-time; only after the output over the engine is destroyed: detaches, then stops the writer after its last
// lines.
void zenezing_trace_destroy(zenezing_trace* trace);
// Main thread only. A hit, after the noteOn it led to; height = the touch's height in its key's strength
// range, 0 (the loudest end: a pad's top, a piano key's bottom) to 1 (the softest) (strength -1 and height below 0: a sound without a hit).
void zenezing_trace_hit(zenezing_trace* trace, int32_t pad, int32_t strength, int32_t layer, float gain, float height);
// Main thread only. A screen or sheet opened or closed; `key` is cut at the trace's screen key length
// (engine/trace/tracer.h kScreenKeyCapacity).
void zenezing_trace_screen(zenezing_trace* trace, const char* key, bool open);
// Main thread only. The pad canvas drew a played hit's flash for the first time: the hit's pad and touch time, the
// drawn frame's start and expected presentation time (ns of CLOCK_MONOTONIC; 0 = not known).
void zenezing_trace_flash(zenezing_trace* trace, int32_t pad, int64_t touch_ns, int64_t frame_ns, int64_t present_ns);
// Any thread but the audio thread: the JVM's cumulative allocated bytes and GC count.
void zenezing_trace_jvm(zenezing_trace* trace, int64_t alloc_bytes, int64_t gc_count);
// Any thread but the audio thread: set-up fields of the I1 record.
void zenezing_trace_app(zenezing_trace* trace, const char* commit, const char* device, const char* os, const char* extras);
void zenezing_trace_display(zenezing_trace* trace, float refresh_hz, int32_t width, int32_t height);
void zenezing_trace_bank(zenezing_trace* trace, const char* bank_id);

#ifdef __cplusplus
}
#endif
