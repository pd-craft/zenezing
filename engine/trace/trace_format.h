// Performance trace lines, format 6. This comment is the format's one definition; the host tools' parser follows it.
// One record per logcat line, tag ZENEZINGPERF, priority I, message "<tag>,<field>,<field>,...". Numbers are integers in the C
// locale (refreshHz with two decimals); a text field carries no comma (written as ';') and no control character.
// Clock: every stamp is microseconds of CLOCK_MONOTONIC (the base of MotionEvent event times and of
// `adb logcat -v monotonic`); 0 = stage not reached. A changed record gets a new tag digit beside the old one and
// kFormatVersion goes up; the parser rejects a line with another field count and an I1 with another format.
//
//   I1,now,format,buildId,commit,device,os,sampleRate,burstFrames,bufferFrames,sharing,refreshHz,width,height,extras,
//      bankId,presetId
//     set-up: at start, after every change and every 10 s. format = kFormatVersion; buildId = GNU build id of the
//     engine library (hex, as `readelf -n` shows it); commit = app git commit; sampleRate, burstFrames, bufferFrames
//     and sharing (exclusive|shared) as the stream read them back (0 and empty before the first open); refreshHz,
//     width and height of the display in pixels; extras = start extras in force, "key=value;..."; bankId = the bank
//     whose clips are in the engine (empty before); presetId always empty: the trace is not told the Sound.
//   N1,id,input,pad,valid,status,touch,jniReturn,queuePop,render,frameOffset,sampleRate,voiceFrames
//     per note, once its first sample is rendered or it is dropped. input = its hit's input key (none = no hit);
//     valid 1 = played, 0 = dropped; status = NoteStatus key (ok, or why); touch = the event time passed to noteOn;
//     jniReturn = noteOn after its queue push; queuePop = the audio thread took the command (at the start of a
//     sub-block); render = start of the sub-block holding the first sample, once its commands are applied (so
//     render >= queuePop); frameOffset = that sample's frame in the sub-block; sampleRate of the stream; voiceFrames 0
//     (the voice end is not traced yet).
//   H2,now,note,input,pad,strength,layer,gainMilli,heightPermille
//     per hit, after its noteOn. note = N1 id (-1 = the hit gave no note); input touch, or none for a sound without a
//     hit; strength 1-127 (-1 = no hit); layer 0 loud, 1 medium, 2 soft; gainMilli = hit gain x 1000; heightPermille =
//     the touch's height in its key's strength range x 1000 as the strength used it (0 = the loudest end: a pad's top
//     edge, a piano key's bottom edge; 1000 = the softest end; -1 = no hit).
//   S2,now,audioFrames,renderMedian,renderMax,maxBlockGap,xruns,bufferFrames,voices,voicesHigh,droppedNotes,
//      droppedCommands,fullScale,jvmAllocBytes,gcCount
//     per second. renderMedian and renderMax (render time of a callback) and maxBlockGap (between the starts of two
//     callbacks of one stream) in us over the callbacks since the last S2, 0 when there were none; bufferFrames and
//     voices (sounding) now. Cumulative per process: audioFrames rendered (the host computes the deficit), xruns from
//     Oboe summed over the streams (-1 = not available), voicesHigh, droppedNotes (dropped on the audio thread),
//     droppedCommands (refused by a full queue), fullScale (samples at 0 dBFS), jvmAllocBytes and gcCount
//     as the app last handed them over (-1 = not yet).
//   C1,now,state,screen
//     screen or sheet: state 1 opened, 0 closed, 2 open at the snapshot written after every I1; screen = a key.
//   F1,now,pad,touch,frame,present
//     per played hit, once, when the pad canvas first draws its flash. now = that draw; pad and touch = the hit's pad and
//     event time (as its N1 has them: they name the note); frame = start (vsync) of the frame being drawn; present = the
//     time that frame is expected on the display (Android's preferred frame timeline; 0 = not available). frame and
//     present 0 = the flash was drawn before its frame times arrived. A hit whose flash a later hit on its pad replaced
//     before a draw has no F1.
// Older formats: format 5 = format 6 with H1 in place of H2 (same fields, the last one distPermille = the strength
// distance u x 1000 of the touch model before the pad-height one); format 4 = format 5 without F1.
#pragma once

#include <cstdint>
#include <string>

namespace zenezing::trace {

constexpr int32_t kFormatVersion = 6;
// Logcat tags: the records above, and the trace's own notes for people (the app log's tag).
constexpr const char* kTraceTag = "ZENEZINGPERF";
constexpr const char* kAppTag = "ZENEZING";
// Longest line, the terminating zero included; a longer text field is cut.
constexpr int32_t kLineCapacity = 512;
// Input keys of H2 and N1.
constexpr const char* kInputTouch = "touch";
constexpr const char* kInputNone = "none";

// What happened to a note; its N1 status key and valid flag.
enum class NoteStatus : int32_t {
    Ok,         // its first sample was rendered
    QueueFull,  // refused by the full command queue
    BadInput,   // refused: pad, layer or gain out of range
    NoClip,     // dropped on the audio thread: no clip at its layer
    Retiring,   // dropped: its clip is retiring
    NoVoice,    // dropped: every voice sounds
    BadGain,    // dropped: the gain was not finite
    Silent,     // played, but no frame rose above the onset threshold before the voice ended
    Untraced,   // played; too many traced notes waited for their first sample, so its onset was not taken
    Lost,       // its audio-thread record never arrived (a full trace ring, or a block rendered before the stream ran), or
                // it was dropped because no stream ran when it was queued
};
const char* note_status_key(NoteStatus status) noexcept;
// 1 when the note played (its onset may be untraced), 0 when it was refused or dropped or its fate is unknown.
int32_t note_valid(NoteStatus status) noexcept;

// I1 fields except now and format.
struct Setup {
    std::string build_id, commit, device, os, sharing, extras, bank_id, preset_id;
    int32_t sample_rate = 0, burst_frames = 0, buffer_frames = 0;
    int32_t refresh_centi_hz = 0, width = 0, height = 0;
    bool operator==(const Setup& other) const;
};

struct NoteFields {
    int32_t id = 0;
    const char* input = kInputNone;
    int32_t pad = -1;
    NoteStatus status = NoteStatus::Lost;
    int64_t touch_us = 0, jni_return_us = 0, queue_pop_us = 0, render_us = 0;
    int32_t frame_offset = 0, sample_rate = 0;
    int64_t voice_frames = 0;
};

struct HitFields {
    int64_t now_us = 0;
    int32_t note = -1;
    const char* input = kInputNone;
    int32_t pad = 0, strength = -1, layer = 0, gain_milli = 0, height_permille = -1;
};

struct FlashFields {
    int64_t now_us = 0;
    int32_t pad = 0;
    int64_t touch_us = 0, frame_us = 0, present_us = 0;
};

struct StatsFields {
    int64_t now_us = 0, audio_frames = 0;
    int32_t render_median_us = 0, render_max_us = 0, max_block_gap_us = 0;
    int64_t xruns = -1;
    int32_t buffer_frames = 0, voices = 0, voices_high = 0;
    int64_t dropped_notes = 0, dropped_commands = 0, full_scale = 0, jvm_alloc_bytes = -1, gc_count = -1;
};

// Each writes one record's message (no newline) into `out` (kLineCapacity bytes) and returns its length.
int32_t format_setup(char* out, int64_t now_us, const Setup& setup) noexcept;
int32_t format_note(char* out, const NoteFields& note) noexcept;
int32_t format_hit(char* out, const HitFields& hit) noexcept;
int32_t format_stats(char* out, const StatsFields& stats) noexcept;
int32_t format_screen(char* out, int64_t now_us, int32_t state, const char* screen) noexcept;
int32_t format_flash(char* out, const FlashFields& flash) noexcept;

}  // namespace zenezing::trace
