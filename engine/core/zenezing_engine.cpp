#include "api/zenezing_engine.h"

#include <memory>
#include <utility>

#include "core/engine.h"
#include "core/engine_handle.h"
#include "trace/tracer.h"
#include "voice/wav_reader.h"

using zenezing::engine_of;

// A decoded Clip behind its opaque name.
struct zenezing_clip {
    zenezing::Clip clip;
};
// The tracer and the engine it is attached to (detached at destroy).
struct zenezing_trace {
    zenezing::Engine* engine;
    std::unique_ptr<zenezing::trace::Tracer> tracer;
};

namespace {

// The engine is sized for this rate at create; the output reconfigures it to the stream's own rate at every open, before
// any render, so nothing derived from this value is ever heard.
constexpr int32_t kProvisionalSampleRate = 48000;

static_assert(ZENEZING_MAX_PADS == zenezing::kMaxPadCount, "pad slots of the C API");
static_assert(ZENEZING_BANK_ENTRIES == zenezing::kMaxPadCount * zenezing::kLayerCount, "bank layout size of the C API");

constexpr bool is_status(zenezing::WavStatus status, int32_t api_status) { return static_cast<int32_t>(status) == api_status; }
static_assert(is_status(zenezing::WavStatus::Ok, ZENEZING_DECODE_OK) &&
                  is_status(zenezing::WavStatus::NotWave, ZENEZING_DECODE_NOT_WAVE) &&
                  is_status(zenezing::WavStatus::UnsupportedFormat, ZENEZING_DECODE_UNSUPPORTED_FORMAT) &&
                  is_status(zenezing::WavStatus::Truncated, ZENEZING_DECODE_TRUNCATED) &&
                  is_status(zenezing::WavStatus::Empty, ZENEZING_DECODE_EMPTY) &&
                  is_status(zenezing::WavStatus::OutOfMemory, ZENEZING_DECODE_OUT_OF_MEMORY) &&
                  is_status(zenezing::WavStatus::BadTrim, ZENEZING_DECODE_BAD_TRIM),
              "decode statuses of the C API");

}  // namespace

extern "C" zenezing_engine* zenezing_engine_create(uint64_t table_fingerprint, int32_t sub_block_frames, bool effects_bypassed) {
    std::unique_ptr<zenezing::Engine> engine =
        zenezing::Engine::create(table_fingerprint, kProvisionalSampleRate, sub_block_frames);
    if (engine == nullptr) return nullptr;
    engine->set_effects_bypassed(effects_bypassed);
    return reinterpret_cast<zenezing_engine*>(engine.release());
}

extern "C" void zenezing_engine_destroy(zenezing_engine* engine) { std::unique_ptr<zenezing::Engine> owned(engine_of(engine)); }

extern "C" bool zenezing_engine_note_on(zenezing_engine* engine, int32_t pad, int32_t layer, float gain, int64_t event_time_ns) {
    return engine_of(engine)->note_on(pad, layer, gain, event_time_ns);
}

extern "C" bool zenezing_engine_set_param(zenezing_engine* engine, int32_t id, int32_t lane, float value) {
    return engine_of(engine)->set_param(id, lane, value);
}

extern "C" bool zenezing_engine_all_notes_off(zenezing_engine* engine) { return engine_of(engine)->all_notes_off(); }

extern "C" bool zenezing_engine_set_bank(zenezing_engine* engine, const int32_t* clips, const float* gains,
                                         const int32_t* shifts, int32_t count) {
    if (clips == nullptr || gains == nullptr || shifts == nullptr || count != ZENEZING_BANK_ENTRIES) return false;
    zenezing::BankLayout layout;
    for (int32_t pad = 0; pad < zenezing::kMaxPadCount; pad++) {
        for (int32_t layer = 0; layer < zenezing::kLayerCount; layer++) {
            int32_t i = pad * zenezing::kLayerCount + layer;
            layout[pad][layer] = zenezing::LayerClip{clips[i], gains[i], shifts[i]};
        }
    }
    return engine_of(engine)->set_bank(layout);
}

extern "C" int32_t zenezing_engine_register_clip(zenezing_engine* engine, zenezing_clip* clip) {
    std::unique_ptr<zenezing_clip> owned(clip);
    if (owned == nullptr) return zenezing::kNoClip;
    return engine_of(engine)->register_clip(std::move(owned->clip));
}

extern "C" bool zenezing_engine_retire_clip(zenezing_engine* engine, int32_t handle) {
    return engine_of(engine)->retire_clip(handle);
}

extern "C" int32_t zenezing_engine_collect_retired(zenezing_engine* engine) { return engine_of(engine)->collect_retired(); }

extern "C" void zenezing_engine_touch_clips(zenezing_engine* engine) { engine_of(engine)->touch_clips(); }

extern "C" int64_t zenezing_engine_clip_memory_bytes(zenezing_engine* engine) { return engine_of(engine)->clip_memory_bytes(); }

extern "C" int64_t zenezing_engine_dropped_commands(const zenezing_engine* engine) {
    return engine_of(engine)->dropped_commands();
}

extern "C" zenezing_clip* zenezing_clip_decode_wav(const uint8_t* bytes, size_t size, int32_t start_trim_frames,
                                        int32_t end_trim_frames, zenezing_clip_facts* facts) {
    zenezing::WavResult result = zenezing::read_wav(bytes, size, start_trim_frames, end_trim_frames);
    if (facts != nullptr) {
        *facts = zenezing_clip_facts{static_cast<int32_t>(result.status), result.file_frames, result.clip.channels,
                                result.clip.sample_rate, result.bits};
    }
    if (result.status != zenezing::WavStatus::Ok) return nullptr;
    return std::make_unique<zenezing_clip>(zenezing_clip{std::move(result.clip)}).release();
}

extern "C" void zenezing_clip_free(zenezing_clip* clip) { std::unique_ptr<zenezing_clip> owned(clip); }

extern "C" zenezing_trace* zenezing_trace_create(zenezing_engine* engine, zenezing_trace_sink sink, void* context) {
    if (engine == nullptr || sink == nullptr) return nullptr;
    zenezing::Engine* target = engine_of(engine);
    auto trace = std::make_unique<zenezing_trace>(
        zenezing_trace{target, std::make_unique<zenezing::trace::Tracer>(*target, sink, context, /*run_writer=*/true)});
    target->set_trace(trace->tracer.get());
    return trace.release();
}

extern "C" void zenezing_trace_destroy(zenezing_trace* trace) {
    std::unique_ptr<zenezing_trace> owned(trace);
    if (owned != nullptr) owned->engine->set_trace(nullptr);
}

extern "C" void zenezing_trace_hit(zenezing_trace* trace, int32_t pad, int32_t strength, int32_t layer, float gain,
                              float height) {
    trace->tracer->hit(pad, strength, layer, gain, height);
}

extern "C" void zenezing_trace_screen(zenezing_trace* trace, const char* key, bool open) { trace->tracer->screen(key, open); }

extern "C" void zenezing_trace_flash(zenezing_trace* trace, int32_t pad, int64_t touch_ns, int64_t frame_ns, int64_t present_ns) {
    trace->tracer->flash(pad, touch_ns, frame_ns, present_ns);
}

extern "C" void zenezing_trace_jvm(zenezing_trace* trace, int64_t alloc_bytes, int64_t gc_count) {
    trace->tracer->set_jvm(alloc_bytes, gc_count);
}

extern "C" void zenezing_trace_app(zenezing_trace* trace, const char* commit, const char* device, const char* os,
                              const char* extras) {
    trace->tracer->set_app(commit, device, os, extras);
}

extern "C" void zenezing_trace_display(zenezing_trace* trace, float refresh_hz, int32_t width, int32_t height) {
    trace->tracer->set_display(refresh_hz, width, height);
}

extern "C" void zenezing_trace_bank(zenezing_trace* trace, const char* bank_id) { trace->tracer->set_bank(bank_id); }
