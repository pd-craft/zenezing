#include "trace/trace_format.h"

#include <array>
#include <cinttypes>
#include <cstdio>

namespace zenezing::trace {

namespace {

// Appends fields to one line; whatever does not fit is cut (the line stays terminated).
class Line {
public:
    explicit Line(char* out) noexcept : out_(out) { out_[0] = '\0'; }

    void tag(const char* tag) noexcept { append(tag); }
    // Integers print the same in every locale.
    void number(int64_t value) noexcept {
        std::array<char, 24> digits{};
        std::snprintf(digits.data(), digits.size(), ",%" PRId64, value);
        append(digits.data());
    }
    // Two decimals from hundredths, so no float formatting (and no locale decimal point) is involved.
    void centi(int32_t hundredths) noexcept {
        std::array<char, 24> digits{};
        int32_t whole = hundredths / 100, part = hundredths % 100;
        std::snprintf(digits.data(), digits.size(), ",%s%d.%02d", hundredths < 0 ? "-" : "", whole < 0 ? -whole : whole,
                      part < 0 ? -part : part);
        append(digits.data());
    }
    // A comma would split the field and a control character the line: ';' and ' ' take their places.
    void text(const char* value) noexcept {
        put(',');
        for (const char* c = value; c != nullptr && *c != '\0'; c++)
            put(*c == ',' ? ';' : static_cast<unsigned char>(*c) < 0x20 || *c == 0x7f ? ' ' : *c);
    }
    void text(const std::string& value) noexcept { text(value.c_str()); }
    int32_t length() const noexcept { return length_; }

private:
    void append(const char* value) noexcept {
        for (const char* c = value; *c != '\0'; c++) put(*c);
    }
    void put(char c) noexcept {
        if (length_ >= kLineCapacity - 1) return;
        out_[length_++] = c;
        out_[length_] = '\0';
    }

    char* out_;
    int32_t length_ = 0;
};

}  // namespace

bool Setup::operator==(const Setup& other) const {
    return build_id == other.build_id && commit == other.commit && device == other.device && os == other.os &&
           sharing == other.sharing && extras == other.extras && bank_id == other.bank_id &&
           preset_id == other.preset_id && sample_rate == other.sample_rate && burst_frames == other.burst_frames &&
           buffer_frames == other.buffer_frames && refresh_centi_hz == other.refresh_centi_hz && width == other.width &&
           height == other.height;
}

const char* note_status_key(NoteStatus status) noexcept {
    switch (status) {
    case NoteStatus::Ok:
        return "ok";
    case NoteStatus::QueueFull:
        return "queue-full";
    case NoteStatus::BadInput:
        return "bad-input";
    case NoteStatus::NoClip:
        return "no-clip";
    case NoteStatus::Retiring:
        return "retiring";
    case NoteStatus::NoVoice:
        return "no-voice";
    case NoteStatus::BadGain:
        return "bad-gain";
    case NoteStatus::Silent:
        return "silent";
    case NoteStatus::Untraced:
        return "untraced";
    case NoteStatus::Lost:
        return "lost";
    }
    return "lost";
}

int32_t note_valid(NoteStatus status) noexcept {
    return status == NoteStatus::Ok || status == NoteStatus::Silent || status == NoteStatus::Untraced ? 1 : 0;
}

int32_t format_setup(char* out, int64_t now_us, const Setup& setup) noexcept {
    Line line(out);
    line.tag("I1");
    line.number(now_us);
    line.number(kFormatVersion);
    line.text(setup.build_id);
    line.text(setup.commit);
    line.text(setup.device);
    line.text(setup.os);
    line.number(setup.sample_rate);
    line.number(setup.burst_frames);
    line.number(setup.buffer_frames);
    line.text(setup.sharing);
    line.centi(setup.refresh_centi_hz);
    line.number(setup.width);
    line.number(setup.height);
    line.text(setup.extras);
    line.text(setup.bank_id);
    line.text(setup.preset_id);
    return line.length();
}

int32_t format_note(char* out, const NoteFields& note) noexcept {
    Line line(out);
    line.tag("N1");
    line.number(note.id);
    line.text(note.input);
    line.number(note.pad);
    line.number(note_valid(note.status));
    line.text(note_status_key(note.status));
    line.number(note.touch_us);
    line.number(note.jni_return_us);
    line.number(note.queue_pop_us);
    line.number(note.render_us);
    line.number(note.frame_offset);
    line.number(note.sample_rate);
    line.number(note.voice_frames);
    return line.length();
}

int32_t format_hit(char* out, const HitFields& hit) noexcept {
    Line line(out);
    line.tag("H2");
    line.number(hit.now_us);
    line.number(hit.note);
    line.text(hit.input);
    line.number(hit.pad);
    line.number(hit.strength);
    line.number(hit.layer);
    line.number(hit.gain_milli);
    line.number(hit.height_permille);
    return line.length();
}

int32_t format_stats(char* out, const StatsFields& stats) noexcept {
    Line line(out);
    line.tag("S2");
    line.number(stats.now_us);
    line.number(stats.audio_frames);
    line.number(stats.render_median_us);
    line.number(stats.render_max_us);
    line.number(stats.max_block_gap_us);
    line.number(stats.xruns);
    line.number(stats.buffer_frames);
    line.number(stats.voices);
    line.number(stats.voices_high);
    line.number(stats.dropped_notes);
    line.number(stats.dropped_commands);
    line.number(stats.full_scale);
    line.number(stats.jvm_alloc_bytes);
    line.number(stats.gc_count);
    return line.length();
}

int32_t format_screen(char* out, int64_t now_us, int32_t state, const char* screen) noexcept {
    Line line(out);
    line.tag("C1");
    line.number(now_us);
    line.number(state);
    line.text(screen);
    return line.length();
}

int32_t format_flash(char* out, const FlashFields& flash) noexcept {
    Line line(out);
    line.tag("F1");
    line.number(flash.now_us);
    line.number(flash.pad);
    line.number(flash.touch_us);
    line.number(flash.frame_us);
    line.number(flash.present_us);
    return line.length();
}

}  // namespace zenezing::trace
