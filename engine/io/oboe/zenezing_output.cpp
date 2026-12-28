// The output part of the C API (Android only): the Oboe stream over one engine.
#include <cstring>
#include <memory>

#include "api/zenezing_engine.h"
#include "dsp/debug_check.h"
#include "io/oboe/audio_output.h"

struct zenezing_output {
    std::shared_ptr<zenezing::AudioOutput> output;
};

static_assert(ZENEZING_OUTPUT_EXTRAS_CAPACITY == zenezing::AudioOutput::kExtrasCapacity, "extras capacity of the C API");

extern "C" zenezing_output* zenezing_output_create(zenezing_engine* engine, int32_t buffer_bursts, bool performance_hint,
                                                   bool avoid_cpu0, const char* extras) {
    bool valid = engine != nullptr && buffer_bursts >= 1 && extras != nullptr &&
                 std::strlen(extras) < static_cast<size_t>(ZENEZING_OUTPUT_EXTRAS_CAPACITY);
    ZENEZING_DEBUG_CHECK(valid);
    if (!valid) return nullptr;
    // zenezing_engine is the Engine itself behind an opaque name (core/zenezing_engine.cpp).
    zenezing::Engine& target = *reinterpret_cast<zenezing::Engine*>(engine);
    return std::make_unique<zenezing_output>(zenezing_output{std::make_shared<zenezing::AudioOutput>(
                                                 target, buffer_bursts, performance_hint, avoid_cpu0, extras)})
        .release();
}

extern "C" bool zenezing_output_start(zenezing_output* output) { return output->output->start(); }

extern "C" bool zenezing_output_resume(zenezing_output* output) { return output->output->resume(); }

extern "C" void zenezing_output_stop(zenezing_output* output) { output->output->stop(); }

extern "C" void zenezing_output_renew_cores(zenezing_output* output) { output->output->renew_cores(); }

extern "C" void zenezing_output_destroy(zenezing_output* output) {
    std::unique_ptr<zenezing_output> owned(output);
    if (owned != nullptr) owned->output->stop();
}
