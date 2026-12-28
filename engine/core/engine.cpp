#include "core/engine.h"

#include <cmath>
#include <cstddef>
#include <limits>

#include "core/counter.h"
#include "dsp/debug_check.h"
#include "dsp/denormals.h"
#include "dsp/dsp_math.h"
#include "trace/tracer.h"

namespace zenezing {

namespace {

// The largest hit gain, +3 dB: the max of the input.volume_max row (shared catalogue/ParameterCatalogue.kt; HitStrength.gain
// gives it at full strength with that row at its max); a larger value is clamped.
constexpr float kMaxHitGain = 1.4125375f;
// touch_clips reads one float per this many: 4 KiB, the smallest page size, so no page is skipped.
constexpr int64_t kTouchStrideFloats = static_cast<int64_t>(4096 / sizeof(float));

bool valid_pad_layer(int32_t pad, int32_t layer) noexcept [[clang::nonblocking]] {
    return pad >= 0 && pad < kMaxPadCount && layer >= 0 && layer < kLayerCount;
}
bool valid_handle(int32_t handle) noexcept [[clang::nonblocking]] { return handle >= 0 && handle < kClipCapacity; }

}  // namespace

std::unique_ptr<Engine> Engine::create(uint64_t table_fingerprint, int32_t sample_rate, int32_t sub_block_frames) {
    ZENEZING_DEBUG_CHECK(table_fingerprint == chain::kTableFingerprint);
    if (table_fingerprint != chain::kTableFingerprint) return nullptr;
    std::unique_ptr<Engine> engine = std::make_unique<Engine>(Key{});
    if (!engine->kernel_.create(chain::definition())) return nullptr;
    engine->configure(sample_rate, sub_block_frames);
    return engine;
}

void Engine::configure(int32_t sample_rate, int32_t sub_block_frames) {
    bool valid = sub_block_frames >= 1 && sub_block_frames <= kMaxSubBlockFrames;
    ZENEZING_DEBUG_CHECK(valid);
    sub_block_frames_ = valid ? sub_block_frames : kMaxSubBlockFrames;
    kernel_.configure(sample_rate, sub_block_frames_);
}

void Engine::set_effects_bypassed(bool bypassed) noexcept { kernel_.set_all_effects_bypassed(bypassed); }

void Engine::touch_clips() const noexcept {
    float sum = 0.0f;
    for (const Clip& clip : clips_) {
        if (clip.samples == nullptr) continue;
        int64_t floats = static_cast<int64_t>(clip.frames) * clip.channels;
        for (int64_t i = 0; i < floats; i += kTouchStrideFloats) sum += clip.samples[i];
    }
    // The volatile store keeps the reads: the sum itself is never used.
    volatile float sink = sum;
    static_cast<void>(sink);
}

bool Engine::push(const Command* commands, uint32_t count) noexcept [[clang::nonblocking]] {
    if (commands_.push(commands, count)) return true;
    add(dropped_commands_, count);
    return false;
}

bool Engine::note_on(int32_t pad, int32_t layer, float gain, int64_t event_time_ns) noexcept [[clang::nonblocking]] {
    int32_t note_id = tracer_ != nullptr ? tracer_->next_note_id() : 0;
    if (!valid_pad_layer(pad, layer) || !std::isfinite(gain)) {
        if (tracer_ != nullptr) tracer_->note_sent(note_id, pad, trace::NoteStatus::BadInput, event_time_ns);
        return false;
    }
    Command command{};
    command.kind = CommandKind::NoteOn;
    command.note_on = NoteOn{pad, layer, gain, note_id, event_time_ns};
    bool queued = push(&command, 1);
    if (tracer_ != nullptr)
        tracer_->note_sent(note_id, pad, queued ? trace::NoteStatus::Ok : trace::NoteStatus::QueueFull, event_time_ns);
    return queued;
}

bool Engine::set_param(int32_t id, int32_t lane, float value) noexcept [[clang::nonblocking]] {
    if (chain::kernel_parameter(id, lane) == kNoParameter || !std::isfinite(value)) return false;
    Command command{};
    command.kind = CommandKind::SetParam;
    command.set_param = SetParam{id, lane, value};
    return push(&command, 1);
}

bool Engine::set_bank(const BankLayout& layout) noexcept [[clang::nonblocking]] {
    std::array<Command, static_cast<size_t>(kMaxPadCount) * static_cast<size_t>(kLayerCount)> commands{};
    for (int32_t pad = 0; pad < kMaxPadCount; pad++) {
        for (int32_t layer = 0; layer < kLayerCount; layer++) {
            const LayerClip& entry = layout[pad][layer];
            bool registered = valid_handle(entry.clip) && clips_[entry.clip].samples != nullptr;
            bool usable = entry.clip == kNoClip || (registered && !retire_sent_[entry.clip]);
            if (!usable || !std::isfinite(entry.gain) || entry.gain < 0.0f) return false;
            Command& command =
                commands[static_cast<size_t>(pad) * static_cast<size_t>(kLayerCount) + static_cast<size_t>(layer)];
            command.kind = CommandKind::SetLayer;
            command.set_layer = SetLayer{pad, layer, entry.clip, entry.gain, pitch_ratio(entry.shift_semitones)};
        }
    }
    return push(commands.data(), static_cast<uint32_t>(commands.size()));
}

bool Engine::all_notes_off() noexcept [[clang::nonblocking]] {
    Command command{};
    command.kind = CommandKind::AllNotesOff;
    return push(&command, 1);
}

int32_t Engine::register_clip(Clip clip) noexcept {
    if (clip.samples == nullptr || clip.channels < 1 || clip.frames < 1 || clip.sample_rate < 1 || clip.end_frames < 1 ||
        static_cast<int64_t>(clip.frames) * clip.channels > std::numeric_limits<int32_t>::max())
        return kNoClip;
    for (int32_t handle = 0; handle < kClipCapacity; handle++) {
        if (clips_[handle].samples != nullptr) continue;
        ClipRegistration registration{handle, ClipView{clip.samples.get(), clip.frames * clip.channels}, clip.channels,
                                      clip.sample_rate, clip.end_frames};
        if (!registrations_.push(registration)) return kNoClip;
        clips_[handle] = std::move(clip);
        return handle;
    }
    return kNoClip;
}

bool Engine::retire_clip(int32_t handle) noexcept [[clang::nonblocking]] {
    if (!valid_handle(handle) || clips_[handle].samples == nullptr || retire_sent_[handle]) return false;
    Command command{};
    command.kind = CommandKind::RetireClip;
    command.retire_clip = handle;
    if (!push(&command, 1)) return false;
    retire_sent_[handle] = true;
    return true;
}

int32_t Engine::collect_retired() noexcept {
    int32_t freed = 0;
    for (int32_t handle = 0; retired_.pop(handle);) {
        if (!valid_handle(handle)) continue;
        clips_[handle] = Clip{};
        retire_sent_[handle] = false;
        freed++;
    }
    return freed;
}

int64_t Engine::clip_memory_bytes() const noexcept {
    int64_t bytes = 0;
    for (const Clip& clip : clips_)
        if (clip.samples != nullptr) bytes += clip_bytes(clip.frames, clip.channels);
    return bytes;
}

void Engine::render(float* output, int32_t frames, int32_t channels) noexcept [[clang::nonblocking]] {
    flush_denormals();
    if (output == nullptr || frames < 1 || channels < 1) return;
    if (tracer_ != nullptr) tracer_->block_begin();
    for (int32_t start = 0; start < frames; start += sub_block_frames_) {
        int32_t length = frames - start < sub_block_frames_ ? frames - start : sub_block_frames_;
        apply_queued();
        if (tracer_ != nullptr) tracer_->sub_block_begin();
        kernel_.render(output + static_cast<ptrdiff_t>(start) * static_cast<ptrdiff_t>(channels), length, channels);
        if (tracer_ != nullptr) tracer_->sub_block_rendered(kernel_);
    }
    release_retired_clips();
    voices_in_use_.store(kernel_.active_voices(), std::memory_order_relaxed);
    if (tracer_ != nullptr) tracer_->block_end(output, frames, channels);
}

void Engine::warm_up(float* output, int32_t frames, int32_t channels) noexcept {
    // The kernel sets flush-to-zero on the calling thread; this thread (main or Oboe's error thread) gets its own back.
    uint64_t mode = float_mode();
    kernel_.render(output, frames, channels);
    set_float_mode(mode);
}

void Engine::apply_queued() noexcept [[clang::nonblocking]] {
    // The command count is taken before the registrations are drained: a clip registered before a set_bank that
    // names it is then in the table when that set_bank applies (both pushed by the one main thread, in that order).
    uint32_t count = commands_.available();
    ClipRegistration registration{};
    while (registrations_.pop(registration)) apply(registration);
    Command command{};
    for (uint32_t i = 0; i < count && commands_.pop(command); i++) apply(command);
}

// apply_queued's order in a second loop: a note filter inside apply_queued would cost every sub-block a branch.
void Engine::apply_queued_without_notes() noexcept {
    uint32_t count = commands_.available();
    ClipRegistration registration{};
    while (registrations_.pop(registration)) apply(registration);
    Command command{};
    for (uint32_t i = 0; i < count && commands_.pop(command); i++) {
        if (command.kind != CommandKind::NoteOn) {
            apply(command);
            continue;
        }
        add(dropped_notes_, 1);
        if (tracer_ != nullptr && command.note_on.note_id != 0)
            tracer_->note_dropped(command.note_on.note_id, trace::NoteStatus::Lost, trace::now_ns());
    }
}

void Engine::apply(const ClipRegistration& registration) noexcept [[clang::nonblocking]] {
    if (!valid_handle(registration.handle)) return;
    clip_slots_[registration.handle] =
        ClipSlot{registration.view, registration.channels, registration.sample_rate, registration.end_frames, false};
}

void Engine::apply(const Command& command) noexcept [[clang::nonblocking]] {
    switch (command.kind) {
    case CommandKind::NoteOn:
        start_note(command.note_on);
        break;
    case CommandKind::SetParam: {
        int32_t parameter = chain::kernel_parameter(command.set_param.id, command.set_param.lane);
        if (parameter != kNoParameter) kernel_.set_target(parameter, command.set_param.value);
        break;
    }
    case CommandKind::SetLayer: {
        const SetLayer& entry = command.set_layer;
        if (!valid_pad_layer(entry.pad, entry.layer)) break;
        int32_t clip = valid_handle(entry.clip) ? entry.clip : kNoClip;
        layers_[entry.pad][entry.layer] = Layer{clip, entry.gain, entry.ratio};
        break;
    }
    case CommandKind::AllNotesOff:
        for (int32_t slot = 0; slot < kVoiceCapacity; slot++) {
            const Voice& voice = kernel_.voice(slot);
            if (voice.active) kernel_.release(slot, voice.token);
        }
        break;
    case CommandKind::RetireClip:
        if (valid_handle(command.retire_clip) && clip_slots_[command.retire_clip].view.samples != nullptr)
            clip_slots_[command.retire_clip].retiring = true;
        break;
    }
}

// A note with no clip at its layer (no bank yet, or the clip is retiring) or no free voice is dropped and counted;
// no voice is stolen.
void Engine::start_note(const NoteOn& note) noexcept [[clang::nonblocking]] {
    bool traced = tracer_ != nullptr && note.note_id != 0;
    int64_t pop_ns = traced ? trace::now_ns() : 0;
    const Layer* layer = valid_pad_layer(note.pad, note.layer) ? &layers_[note.pad][note.layer] : nullptr;
    const ClipSlot* clip = layer != nullptr && layer->clip != kNoClip ? &clip_slots_[layer->clip] : nullptr;
    int32_t slot = free_voice_slot();
    if (clip == nullptr || clip->view.samples == nullptr || clip->retiring || slot < 0 || !std::isfinite(note.gain)) {
        add(dropped_notes_, 1);
        if (traced) {
            trace::NoteStatus status = clip == nullptr || clip->view.samples == nullptr ? trace::NoteStatus::NoClip
                                       : clip->retiring                                ? trace::NoteStatus::Retiring
                                       : slot < 0                                      ? trace::NoteStatus::NoVoice
                                                                                       : trace::NoteStatus::BadGain;
            tracer_->note_dropped(note.note_id, status, pop_ns);
        }
        return;
    }
    Voice voice;
    voice.clip = clip->view;
    voice.channels = clip->channels;
    voice.frequency = clip->sample_rate;
    voice.frames = clip->end_frames;
    voice.bus = note.pad % kernel_.active_pad_buses();  // pad k plays on pad bus k modulo the active pad buses
    voice.gain = layer->gain * clamp_f(note.gain, 0.0f, kMaxHitGain);
    voice.pitch = layer->ratio;
    // The onset is taken only for a note the trace waits for; the id changes no sample.
    if (traced && tracer_->note_started(note.note_id, slot, pop_ns)) voice.diagnostic_id = note.note_id;
    kernel_.start(slot, voice);
    int32_t in_use = kernel_.active_voices();
    if (in_use > voices_high_water_.load(std::memory_order_relaxed))
        voices_high_water_.store(in_use, std::memory_order_relaxed);
}

int32_t Engine::free_voice_slot() const noexcept [[clang::nonblocking]] {
    if (kernel_.active_voices() >= kVoiceCapacity) return -1;
    for (int32_t slot = 0; slot < kVoiceCapacity; slot++)
        if (!kernel_.voice(slot).active) return slot;
    return -1;
}

// A retiring clip is let go of once no sounding voice reads it; the scan runs only while a clip is retiring.
void Engine::release_retired_clips() noexcept [[clang::nonblocking]] {
    std::array<int32_t, kClipCapacity> retiring{};
    int32_t retiring_count = 0;
    for (int32_t handle = 0; handle < kClipCapacity; handle++)
        if (clip_slots_[handle].retiring) retiring[retiring_count++] = handle;
    if (retiring_count == 0) return;
    std::array<bool, kClipCapacity> playing{};
    for (int32_t slot = 0; slot < kVoiceCapacity; slot++) {
        const Voice& voice = kernel_.voice(slot);
        if (!voice.active) continue;
        for (int32_t i = 0; i < retiring_count; i++)
            if (clip_slots_[retiring[i]].view.samples == voice.clip.samples) playing[retiring[i]] = true;
    }
    for (int32_t i = 0; i < retiring_count; i++) {
        int32_t handle = retiring[i];
        // A full queue (never, by its capacity) leaves the clip retiring until the next render.
        if (!playing[handle] && retired_.push(handle)) clip_slots_[handle] = ClipSlot{};
    }
}

}  // namespace zenezing
