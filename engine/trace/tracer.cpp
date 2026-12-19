#include "trace/tracer.h"

#include <pthread.h>

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <ctime>

#include "core/counter.h"
#include "core/engine.h"
#include "dsp/mixer_kernel.h"
#include "dsp/output_stage.h"
#include "trace/build_id.h"

namespace zenezing::trace {

namespace {

// What thread listings show for the writer (15 characters at most).
constexpr const char* kWriterThreadName = "zenezing-trace";
// A sample counts as at full scale from here: the safety limiter holds peaks at its ceiling, and its gain product can
// land one float step below it.
constexpr float kFullScaleLevel = kSafetyCeiling * .9999f;

int64_t microseconds(int64_t ns) noexcept [[clang::nonblocking]] { return ns / 1000; }

void copy_key(std::array<char, kScreenKeyCapacity>& key, const char* text) noexcept [[clang::nonblocking]] {
    size_t i = 0;
    for (; text != nullptr && text[i] != '\0' && i + 1 < key.size(); i++) key[i] = text[i];
    key[i] = '\0';
}

}  // namespace

// The callback's one time source: a vDSO read of CLOCK_MONOTONIC (no system call, no lock); the effect analysis
// cannot see into libc.
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wfunction-effects"
int64_t now_ns() noexcept [[clang::nonblocking]] {
    timespec time{};
    clock_gettime(CLOCK_MONOTONIC, &time);
    return static_cast<int64_t>(time.tv_sec) * 1'000'000'000 + time.tv_nsec;
}
#pragma clang diagnostic pop

Tracer::Tracer(const Engine& engine, LineSink sink, void* context, bool run_writer)
    : engine_(engine), sink_(sink), context_(context) {
    setup_.build_id = own_build_id();
    if (run_writer) writer_ = std::thread(&Tracer::run_writer, this);
}

Tracer::~Tracer() {
    if (!writer_.joinable()) return;
    {
        std::scoped_lock lock(stop_mutex_);
        stopping_ = true;
    }
    stop_signal_.notify_one();
    writer_.join();
}

int32_t Tracer::next_note_id() noexcept [[clang::nonblocking]] { return ++last_note_id_; }

void Tracer::note_sent(int32_t id, int32_t pad, NoteStatus status, int64_t touch_ns) noexcept [[clang::nonblocking]] {
    MainRecord record{};
    record.kind = MainKind::Sent;
    record.sent = SentRecord{touch_ns, now_ns(), id, pad, status};
    push_main(record);
    unclaimed_note_ = id;
}

void Tracer::hit(int32_t pad, int32_t strength, int32_t layer, float gain, float height) noexcept
    [[clang::nonblocking]] {
    MainRecord record{};
    record.kind = MainKind::Hit;
    record.hit = HitRecord{now_ns(), unclaimed_note_, pad, strength, layer, gain, height};
    unclaimed_note_ = -1;
    push_main(record);
}

void Tracer::screen(const char* key, bool open) noexcept [[clang::nonblocking]] {
    MainRecord record{};
    record.kind = MainKind::Screen;
    record.screen.now_ns = now_ns();
    record.screen.open = open;
    copy_key(record.screen.key, key);
    push_main(record);
}

void Tracer::flash(int32_t pad, int64_t touch_ns, int64_t frame_ns, int64_t present_ns) noexcept [[clang::nonblocking]] {
    MainRecord record{};
    record.kind = MainKind::Flash;
    record.flash = FlashRecord{now_ns(), touch_ns, frame_ns, present_ns, pad};
    push_main(record);
}

void Tracer::set_app(const char* commit, const char* device, const char* os, const char* extras) {
    std::scoped_lock lock(setup_mutex_);
    Setup next = setup_;
    next.commit = commit;
    next.device = device;
    next.os = os;
    next.extras = extras;
    change_setup_locked(next);
}

void Tracer::set_display(float refresh_hz, int32_t width, int32_t height) {
    std::scoped_lock lock(setup_mutex_);
    Setup next = setup_;
    next.refresh_centi_hz = std::isfinite(refresh_hz) ? static_cast<int32_t>(std::lround(refresh_hz * 100.0f)) : 0;
    next.width = width;
    next.height = height;
    change_setup_locked(next);
}

void Tracer::set_bank(const char* bank_id) {
    std::scoped_lock lock(setup_mutex_);
    Setup next = setup_;
    next.bank_id = bank_id;
    change_setup_locked(next);
}

void Tracer::set_stream(int32_t sample_rate, int32_t burst_frames, int32_t buffer_frames, const char* sharing) {
    std::scoped_lock lock(setup_mutex_);
    Setup next = setup_;
    next.sample_rate = sample_rate;
    next.burst_frames = burst_frames;
    next.buffer_frames = buffer_frames;
    next.sharing = sharing;
    change_setup_locked(next);
}

// Only a changed value makes the writer write I1 before its 10 s period (a reopen or a re-created Activity often
// repeats them).
void Tracer::change_setup_locked(const Setup& next) {
    if (next == setup_) return;
    setup_ = next;
    setup_version_++;
}

void Tracer::set_jvm(int64_t alloc_bytes, int64_t gc_count) noexcept {
    jvm_alloc_bytes_.store(alloc_bytes, std::memory_order_relaxed);
    gc_count_.store(gc_count, std::memory_order_relaxed);
}

void Tracer::stream_started() noexcept [[clang::nonblocking]] {
    first_of_stream_ = true;
    stream_xruns_ = 0;
}

void Tracer::set_stream_xruns(int32_t count) noexcept [[clang::nonblocking]] {
    if (count < 0) return;
    int64_t total = xruns_.load(std::memory_order_relaxed);
    xruns_.store((total < 0 ? 0 : total) + (count >= stream_xruns_ ? count - stream_xruns_ : count),
                 std::memory_order_relaxed);
    stream_xruns_ = count;
}

void Tracer::block_begin() noexcept [[clang::nonblocking]] { block_start_ns_ = now_ns(); }

void Tracer::sub_block_begin() noexcept [[clang::nonblocking]] { sub_block_start_ns_ = now_ns(); }

bool Tracer::note_started(int32_t id, int32_t slot, int64_t pop_ns) noexcept [[clang::nonblocking]] {
    // A note still waiting in this slot ended unseen (in a block rendered without the trace): one entry per slot.
    for (int32_t i = waiting_count_ - 1; i >= 0; i--) {
        if (waiting_[i].slot != slot) continue;
        note_dropped(waiting_[i].id, NoteStatus::Silent, waiting_[i].pop_ns);
        waiting_[i] = waiting_[--waiting_count_];
    }
    if (waiting_count_ < kTracedVoiceCapacity) {
        waiting_[waiting_count_++] = WaitingVoice{slot, id, pop_ns};
        return true;
    }
    note_dropped(id, NoteStatus::Untraced, pop_ns);
    return false;
}

void Tracer::note_dropped(int32_t id, NoteStatus status, int64_t pop_ns) noexcept [[clang::nonblocking]] {
    AudioRecord record{};
    record.kind = AudioKind::Played;
    record.played = PlayedRecord{pop_ns, 0, id, 0, status};
    push_audio(record);
}

void Tracer::sub_block_rendered(MixerKernel& kernel) noexcept [[clang::nonblocking]] {
    for (int32_t i = waiting_count_ - 1; i >= 0; i--) {
        const WaitingVoice& waiting = waiting_[i];
        DiagnosticOnset onset = kernel.take_onset(waiting.slot);
        AudioRecord record{};
        record.kind = AudioKind::Played;
        if (onset.id == waiting.id) {
            record.played =
                PlayedRecord{waiting.pop_ns, sub_block_start_ns_, waiting.id, onset.frame_offset, NoteStatus::Ok};
        } else if (!kernel.voice(waiting.slot).active) {
            record.played = PlayedRecord{waiting.pop_ns, 0, waiting.id, 0, NoteStatus::Silent};
        } else {
            continue;
        }
        push_audio(record);
        waiting_[i] = waiting_[--waiting_count_];
    }
}

void Tracer::block_end(const float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]] {
    int64_t end_ns = now_ns();
    int64_t full_scale = 0;
    for (int32_t i = 0; i < frames * channels; i++)
        if (std::fabs(output[i]) >= kFullScaleLevel) full_scale++;
    if (full_scale > 0) add(full_scale_, full_scale);
    add(audio_frames_, frames);
    AudioRecord record{};
    record.kind = AudioKind::Block;
    record.block = BlockRecord{block_start_ns_, end_ns, frames, first_of_stream_};
    first_of_stream_ = false;
    push_audio(record);
}

void Tracer::push_audio(const AudioRecord& record) noexcept [[clang::nonblocking]] {
    if (!audio_ring_.push(record)) add(dropped_audio_, 1);
}

void Tracer::push_main(const MainRecord& record) noexcept [[clang::nonblocking]] {
    if (!main_ring_.push(record)) add(dropped_main_, 1);
}

void Tracer::run_writer() {
    pthread_setname_np(pthread_self(), kWriterThreadName);
    std::unique_lock<std::mutex> lock(stop_mutex_);
    while (true) {
        bool stopping =
            stop_signal_.wait_for(lock, std::chrono::microseconds(kWriterTickUs), [this] { return stopping_; });
        lock.unlock();
        tick(microseconds(now_ns()));
        lock.lock();
        if (stopping) return;
    }
}

void Tracer::write(const char* tag, const char* line) { sink_(context_, tag, line); }

Tracer::PendingNote& Tracer::pending(int32_t id, int64_t now_us) {
    PendingNote& note = notes_[static_cast<uint32_t>(id) & static_cast<uint32_t>(kNoteTableCapacity - 1)];
    if (note.id != id) {
        // Another note still holds the entry: 256 notes in flight, so the older one is written with what it has.
        if (note.id != 0) write_note(note);
        note = PendingNote{};
        note.id = id;
        note.first_seen_us = now_us;
    }
    return note;
}

void Tracer::write_note(PendingNote& note) {
    NoteFields fields;
    fields.id = note.id;
    fields.input = note.input;
    fields.sample_rate = written_setup_.sample_rate;
    if (note.sent) {
        fields.pad = note.sent_record.pad;
        fields.touch_us = microseconds(note.sent_record.touch_ns);
        fields.jni_return_us = microseconds(note.sent_record.jni_return_ns);
    }
    if (note.played) {
        fields.queue_pop_us = microseconds(note.played_record.pop_ns);
        fields.render_us = microseconds(note.played_record.render_ns);
        fields.frame_offset = note.played_record.frame_offset;
    }
    fields.status = note.sent && note.sent_record.status != NoteStatus::Ok ? note.sent_record.status
                    : note.played                                         ? note.played_record.status
                                                                          : NoteStatus::Lost;
    format_note(line_.data(), fields);
    write(kTraceTag, line_.data());
    note = PendingNote{};
}

void Tracer::write_stats(int64_t now_us) {
    StatsFields stats;
    stats.now_us = now_us;
    stats.audio_frames = audio_frames_.load(std::memory_order_relaxed);
    if (render_count_ > 0) {
        int32_t* middle = render_us_.data() + render_count_ / 2;
        std::nth_element(render_us_.data(), middle, render_us_.data() + render_count_);
        stats.render_median_us = *middle;
    }
    stats.render_max_us = render_max_us_;
    stats.max_block_gap_us = max_gap_us_;
    stats.xruns = xruns_.load(std::memory_order_relaxed);
    stats.buffer_frames = written_setup_.buffer_frames;
    stats.voices = engine_.voices_in_use();
    stats.voices_high = engine_.voices_high_water();
    stats.dropped_notes = engine_.dropped_notes();
    stats.dropped_commands = engine_.dropped_commands();
    stats.full_scale = full_scale_.load(std::memory_order_relaxed);
    stats.jvm_alloc_bytes = jvm_alloc_bytes_.load(std::memory_order_relaxed);
    stats.gc_count = gc_count_.load(std::memory_order_relaxed);
    format_stats(line_.data(), stats);
    write(kTraceTag, line_.data());
    render_count_ = render_max_us_ = max_gap_us_ = 0;

    int64_t drops = dropped_audio_records() + dropped_main_records();
    if (drops == reported_drops_) return;
    reported_drops_ = drops;
    std::snprintf(line_.data(), line_.size(), "ZENEZING trace: ring full, records dropped audio=%lld main=%lld",
                  static_cast<long long>(dropped_audio_records()), static_cast<long long>(dropped_main_records()));
    write(kAppTag, line_.data());
}

void Tracer::write_setup(int64_t now_us) {
    format_setup(line_.data(), now_us, written_setup_);
    write(kTraceTag, line_.data());
    for (const auto& screen : screens_) {
        if (screen[0] == '\0') continue;
        format_screen(line_.data(), now_us, 2, screen.data());
        write(kTraceTag, line_.data());
    }
}

void Tracer::handle_hit(const HitRecord& hit) {
    bool touched = hit.strength >= 1;
    PendingNote& note = notes_[static_cast<uint32_t>(hit.note) & static_cast<uint32_t>(kNoteTableCapacity - 1)];
    if (hit.note > 0 && note.id == hit.note) note.input = touched ? kInputTouch : kInputNone;
    HitFields fields;
    fields.now_us = microseconds(hit.now_ns);
    fields.note = hit.note;
    fields.input = touched ? kInputTouch : kInputNone;
    fields.pad = hit.pad;
    fields.strength = touched ? hit.strength : -1;
    fields.layer = hit.layer;
    fields.gain_milli = std::isfinite(hit.gain) ? static_cast<int32_t>(std::lround(hit.gain * 1000.0f)) : 0;
    fields.height_permille = touched && std::isfinite(hit.height) && hit.height >= 0.0f
                                 ? static_cast<int32_t>(std::lround(hit.height * 1000.0f))
                                 : -1;
    format_hit(line_.data(), fields);
    write(kTraceTag, line_.data());
}

void Tracer::handle_screen(const ScreenRecord& screen) {
    for (auto& open : screens_)
        if (std::strcmp(open.data(), screen.key.data()) == 0) open[0] = '\0';
    if (screen.open) {
        for (auto& open : screens_) {
            if (open[0] != '\0') continue;
            open = screen.key;
            break;
        }
    }
    format_screen(line_.data(), microseconds(screen.now_ns), screen.open ? 1 : 0, screen.key.data());
    write(kTraceTag, line_.data());
}

void Tracer::drain_main(int64_t now_us) {
    MainRecord main{};
    while (main_ring_.pop(main)) {
        if (main.kind == MainKind::Sent) {
            PendingNote& note = pending(main.sent.id, now_us);
            note.sent = true;
            note.sent_record = main.sent;
        } else if (main.kind == MainKind::Hit) {
            handle_hit(main.hit);
        } else if (main.kind == MainKind::Flash) {
            const FlashRecord& flash = main.flash;
            format_flash(line_.data(), FlashFields{microseconds(flash.now_ns), flash.pad, microseconds(flash.touch_ns),
                                                   microseconds(flash.frame_ns), microseconds(flash.present_ns)});
            write(kTraceTag, line_.data());
        } else {
            handle_screen(main.screen);
        }
    }
}

void Tracer::drain_audio(int64_t now_us) {
    AudioRecord audio{};
    while (audio_ring_.pop(audio)) {
        if (audio.kind == AudioKind::Block) {
            const BlockRecord& block = audio.block;
            int32_t render_us = static_cast<int32_t>(microseconds(block.end_ns - block.start_ns));
            if (render_count_ < kStatsBlockCapacity) render_us_[render_count_++] = render_us;
            render_max_us_ = std::max(render_max_us_, render_us);
            if (!block.first_of_stream && last_block_start_ns_ != 0) {
                int32_t gap_us = static_cast<int32_t>(microseconds(block.start_ns - last_block_start_ns_));
                max_gap_us_ = std::max(max_gap_us_, gap_us);
            }
            last_block_start_ns_ = block.start_ns;
        } else {
            PendingNote& note = pending(audio.played.id, now_us);
            note.played = true;
            note.played_record = audio.played;
        }
    }
}

void Tracer::flush_notes(int64_t now_us) {
    // A note is written one tick after both its records are in, so a hit pushed just after its note names its input.
    for (PendingNote& note : notes_) {
        if (note.id == 0) continue;
        bool complete = (note.sent && note.played) || (note.sent && note.sent_record.status != NoteStatus::Ok);
        if (complete && note.ready_tick < 0) note.ready_tick = tick_;
        if ((complete && tick_ > note.ready_tick) || (!complete && now_us - note.first_seen_us >= kNoteExpiryUs))
            write_note(note);
    }
}

void Tracer::tick(int64_t now_us) {
    tick_++;
    if (tick_ == 1) last_stats_us_ = now_us;

    drain_main(now_us);
    drain_audio(now_us);

    {
        std::scoped_lock lock(setup_mutex_);
        if (setup_version_ != copied_version_) {
            written_setup_ = setup_;
            copied_version_ = setup_version_;
        }
    }

    flush_notes(now_us);

    if (now_us - last_stats_us_ >= kStatsPeriodUs) {
        write_stats(now_us);
        last_stats_us_ = now_us;
    }
    if (written_version_ != copied_version_ || now_us - last_setup_us_ >= kSetupPeriodUs) {
        written_version_ = copied_version_;
        write_setup(now_us);
        last_setup_us_ = now_us;
    }
}

}  // namespace zenezing::trace
