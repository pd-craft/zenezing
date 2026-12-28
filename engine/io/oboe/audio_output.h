// The Oboe output stream over one engine: open, start, stop, close, and the one reopen after a disconnect. Android only.
#pragma once

#include <oboe/Oboe.h>
#include <sys/types.h>

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

#include "core/engine.h"

namespace zenezing {

// Held in a shared_ptr: the open stream holds it as its data and error callback, so the error thread that may outlive a
// stop still finds it. Not real-time except onAudioReady.
class AudioOutput final : public oboe::AudioStreamDataCallback,
                          public oboe::AudioStreamErrorCallback,
                          public std::enable_shared_from_this<AudioOutput> {
public:
    // Longest extras text, the terminating zero included (the C API's ZENEZING_OUTPUT_EXTRAS_CAPACITY).
    static constexpr int32_t kExtrasCapacity = 128;

    // `engine` outlives this output; `extras` (shorter than kExtrasCapacity) is copied.
    AudioOutput(Engine& engine, int32_t buffer_bursts, bool performance_hint, bool avoid_cpu0,
                const char* extras) noexcept;

    // Main thread only. Opens and starts the stream unless it runs, after ending every voice that still rang; false when it did
    // not (logged).
    bool start();
    // Main thread only. For a stream believed to run: opens it as start does when its reopen failed; false when it did not
    // open (logged). Never waits: true, and nothing done, while the stream runs or a reopen is under way.
    bool resume();
    // Main thread only. Stops and closes the stream; no reopen follows.
    void stop();
    // Main thread only. Asks again for the running audio thread's cores, which the system wipes when the app changes
    // cpusets; does nothing when no stream runs, a reopen is under way or no cores were chosen.
    void renew_cores();

    // Audio thread only: the stream's data callback.
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* stream, void* audio_data,
                                          int32_t num_frames) noexcept [[clang::nonblocking]] override;
    // Oboe's error thread, after Oboe closed the stream (a disconnect): one reopen unless a stop was requested.
    void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override;

private:
    bool start_locked();
    bool open_locked(const char* event);
    void close_locked();

    Engine& engine_;
    const int32_t buffer_bursts_;
    const bool performance_hint_;
    const bool avoid_cpu0_;
    std::array<char, kExtrasCapacity> extras_{};

    // Open, start, stop, close, the reopen, resume and renew_cores (these two never wait) hold this; the data callback never
    // does.
    std::mutex lifecycle_;
    std::shared_ptr<oboe::AudioStream> stream_;  // guarded by lifecycle_
    bool running_ = false;                       // the stream runs or awaits its one reopen; guarded by lifecycle_
    std::vector<float> warm_up_block_;           // guarded by lifecycle_

    // The cores the audio thread asks for (bit N = core N), 0 = it asks for none. Written under lifecycle_ before the stream
    // starts; then only read.
    uint64_t audio_cores_ = 0;
    // The running stream's audio thread, 0 = not known. Set by its first callback (relaxed: the id alone is shared), cleared
    // under lifecycle_ once the stream is closed.
    std::atomic<pid_t> audio_thread_id_{0};
    static_assert(std::atomic<pid_t>::is_always_lock_free);

    // Written under lifecycle_ before the stream starts; then audio thread only.
    int32_t channels_ = 0;
    bool thread_named_ = false;
};

}  // namespace zenezing
