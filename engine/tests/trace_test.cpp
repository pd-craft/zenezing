#include <gtest/gtest.h>

#include <atomic>
#include <cmath>
#include <cstring>
#include <fstream>
#include <map>
#include <memory>
#include <mutex>
#include <sstream>
#include <string>
#include <thread>
#include <vector>

#include "core/engine.h"
#include "dsp/output_stage.h"
#include "trace/build_id.h"
#include "trace/trace_format.h"
#include "trace/tracer.h"

namespace zenezing {
namespace {

constexpr int32_t kRate = 48000;
constexpr int32_t kSubBlock = 128;
constexpr int32_t kCallbackFrames = 96;
// The file the formatter-output check of the host tools reads (one line per record kind; written in the test's
// working directory, the build's tests dir).
constexpr char kSampleLinesFile[] = "trace_lines.txt";
// Fields after the tag, per record (trace/trace_format.h).
const std::map<std::string, size_t> kFieldCounts{{"I1", 16}, {"N1", 12}, {"H2", 8}, {"S2", 14}, {"C1", 3}, {"F1", 5}};

struct Capture {
    std::mutex mutex;
    std::vector<std::string> trace, app;
    static void sink(void* context, const char* tag, const char* line) {
        Capture& capture = *static_cast<Capture*>(context);
        std::lock_guard<std::mutex> lock(capture.mutex);
        (std::strcmp(tag, trace::kTraceTag) == 0 ? capture.trace : capture.app).emplace_back(line);
    }
    std::vector<std::string> lines(const char* tag) {
        std::lock_guard<std::mutex> lock(mutex);
        std::vector<std::string> found;
        for (const std::string& line : trace)
            if (line.rfind(tag, 0) == 0) found.push_back(line);
        return found;
    }
};

std::vector<std::string> fields(const std::string& line) {
    std::vector<std::string> parts;
    std::stringstream stream(line);
    for (std::string part; std::getline(stream, part, ',');) parts.push_back(part);
    if (!line.empty() && line.back() == ',') parts.emplace_back();
    return parts;
}

std::unique_ptr<Engine> make_engine() {
    std::unique_ptr<Engine> engine = Engine::create(chain::kTableFingerprint, kRate, kSubBlock);
    EXPECT_NE(engine, nullptr);
    return engine;
}

// A one-second decaying tone on every pad and layer.
void load_tone(Engine& engine) {
    Clip clip;
    clip.frames = kRate;
    clip.channels = 1;
    clip.sample_rate = kRate;
    clip.samples = std::make_unique<float[]>(static_cast<size_t>(clip.frames));
    for (int32_t n = 0; n < clip.frames; n++)
        clip.samples[n] = 0.5f * static_cast<float>(1.0 - static_cast<double>(n) / clip.frames) *
                          ((n / 24) % 2 == 0 ? 1.0f : -1.0f);
    clip.end_frames = clip.frames;
    int32_t handle = engine.register_clip(std::move(clip));
    ASSERT_NE(handle, kNoClip);
    BankLayout layout;
    for (auto& pad : layout)
        for (LayerClip& layer : pad) layer = LayerClip{handle, 1.0f, 0};
    ASSERT_TRUE(engine.set_bank(layout));
}

int64_t now_us() { return trace::now_ns() / 1000; }

// Same notes, one engine traced: every sample is the same, and the traced notes arrive as valid N1 lines.
TEST(Trace, OnAndOffRenderBitIdenticalOutput) {
    std::unique_ptr<Engine> plain = make_engine();
    std::unique_ptr<Engine> traced = make_engine();
    load_tone(*plain);
    load_tone(*traced);
    Capture capture;
    trace::Tracer tracer(*traced, Capture::sink, &capture, /*run_writer=*/false);
    traced->set_trace(&tracer);
    std::vector<float> a(kCallbackFrames * 2), b(kCallbackFrames * 2);
    float loudest = 0.0f;
    int32_t notes = 0;
    for (int32_t callback = 0; callback < 400; callback++) {
        if (callback % 25 == 3) {
            int32_t pad = notes % chain::kPadCount, layer = notes % kLayerCount;
            float gain = 0.3f + 0.1f * static_cast<float>(notes % 7);
            ASSERT_TRUE(plain->note_on(pad, layer, gain, 1000));
            ASSERT_TRUE(traced->note_on(pad, layer, gain, trace::now_ns()));
            tracer.hit(pad, 89, layer, gain, 0.5f);
            notes++;
        }
        plain->render(a.data(), kCallbackFrames, 2);
        traced->render(b.data(), kCallbackFrames, 2);
        ASSERT_EQ(std::memcmp(a.data(), b.data(), a.size() * sizeof(float)), 0) << "callback " << callback;
        for (float sample : a) loudest = std::max(loudest, std::fabs(sample));
        if (callback % 10 == 0) tracer.tick(now_us());
    }
    EXPECT_GT(loudest, 0.01f);  // the comparison covers sound, not silence
    tracer.tick(now_us());
    tracer.tick(now_us());
    std::vector<std::string> n1 = capture.lines("N1");
    ASSERT_EQ(n1.size(), static_cast<size_t>(notes));
    for (const std::string& line : n1) {
        std::vector<std::string> f = fields(line);
        ASSERT_EQ(f.size(), 1 + kFieldCounts.at("N1")) << line;
        EXPECT_EQ(f[2], trace::kInputTouch) << line;
        EXPECT_EQ(f[4], "1") << line;
        EXPECT_EQ(f[5], "ok") << line;
        int64_t touch = std::stoll(f[6]), jni = std::stoll(f[7]), pop = std::stoll(f[8]), render = std::stoll(f[9]);
        EXPECT_GT(touch, 0) << line;
        EXPECT_GE(jni, touch) << line;
        EXPECT_GE(pop, jni) << line;
        EXPECT_GE(render, pop) << line;  // the sub-block starts once its commands are applied
        int32_t offset = std::stoi(f[10]);
        EXPECT_GE(offset, 0) << line;
        EXPECT_LT(offset, kCallbackFrames) << line;
    }
    EXPECT_EQ(tracer.dropped_audio_records(), 0);
    traced->set_trace(nullptr);
}

// A full ring refuses the record and counts it; the rendering goes on and the ring takes records again once drained.
TEST(Trace, FullRingIsACountedDrop) {
    std::unique_ptr<Engine> engine = make_engine();
    Capture capture;
    trace::Tracer tracer(*engine, Capture::sink, &capture, /*run_writer=*/false);
    engine->set_trace(&tracer);
    std::vector<float> out(kCallbackFrames * 2);
    constexpr int32_t kExtra = 7;
    for (uint32_t i = 0; i < trace::kAudioRingCapacity + kExtra; i++) engine->render(out.data(), kCallbackFrames, 2);
    EXPECT_EQ(tracer.dropped_audio_records(), kExtra);
    tracer.tick(now_us());
    engine->render(out.data(), kCallbackFrames, 2);
    EXPECT_EQ(tracer.dropped_audio_records(), kExtra);

    for (uint32_t i = 0; i < trace::kMainRingCapacity + kExtra; i++) tracer.hit(0, 60, 0, 0.5f, 0.2f);
    EXPECT_EQ(tracer.dropped_main_records(), kExtra);
    tracer.tick(now_us() + trace::kStatsPeriodUs);
    EXPECT_EQ(capture.lines("H2").size(), trace::kMainRingCapacity);
    ASSERT_EQ(capture.app.size(), 1u);  // the drop note, written with the S2
    EXPECT_NE(capture.app[0].find("audio=7 main=7"), std::string::npos) << capture.app[0];
    engine->set_trace(nullptr);
}

// Every record through the writer, with its field count; the lines go to kSampleLinesFile for the host parser.
TEST(Trace, WriterWritesEveryRecord) {
    std::unique_ptr<Engine> engine = make_engine();
    Capture capture;
    trace::Tracer tracer(*engine, Capture::sink, &capture, /*run_writer=*/false);
    engine->set_trace(&tracer);
    tracer.set_app("0123abcd4567", "Pixel 7", "Android 17", "subBlock=128;bursts=2;trace=1;effectTest=off;bypass=0");
    tracer.set_display(120.0f, 1080, 2400);
    tracer.set_stream(kRate, 96, 192, "exclusive");
    tracer.set_bank("handpan, d");
    tracer.set_jvm(10240, 3);
    std::vector<float> out(kCallbackFrames * 2);
    tracer.stream_started();
    tracer.set_stream_xruns(0);

    // No bank yet: the audio thread drops the note (no-clip); a bad pad is refused at once.
    ASSERT_TRUE(engine->note_on(4, 0, 1.0f, trace::now_ns()));
    tracer.hit(4, 89, 0, 1.0f, 0.0f);
    ASSERT_FALSE(engine->note_on(kMaxPadCount, 0, 1.0f, trace::now_ns()));
    engine->render(out.data(), kCallbackFrames, 2);
    load_tone(*engine);
    ASSERT_TRUE(engine->note_on(2, 1, 0.5f, trace::now_ns()));
    tracer.hit(2, 64, 1, 0.5f, 0.45f);
    tracer.flash(2, 1'000'002'999, 1'008'333'000, 1'025'000'500);
    tracer.flash(7, 1'100'000'000, 0, 0);  // drawn before its frame times arrived
    tracer.screen("settings", true);
    for (int32_t i = 0; i < 4; i++) engine->render(out.data(), kCallbackFrames, 2);
    tracer.set_stream_xruns(2);
    int64_t start = now_us();
    tracer.tick(start);
    tracer.set_display(120.0f, 1080, 2400);  // the same values again: no extra I1
    tracer.tick(start + trace::kWriterTickUs);
    tracer.screen("settings", false);
    tracer.screen("fx", true);
    tracer.set_stream_xruns(1);  // a new stream's count restarts below the old one's
    tracer.tick(start + trace::kStatsPeriodUs);
    tracer.tick(start + trace::kSetupPeriodUs);
    engine->set_trace(nullptr);

    std::ofstream file(kSampleLinesFile);
    for (const std::string& line : capture.trace) {
        file << line << '\n';
        std::vector<std::string> f = fields(line);
        ASSERT_EQ(f.size(), 1 + kFieldCounts.at(f[0])) << line;
    }

    std::vector<std::string> i1 = capture.lines("I1");
    ASSERT_EQ(i1.size(), 2u);
    std::vector<std::string> setup = fields(i1[0]);
    EXPECT_EQ(setup[2], std::to_string(trace::kFormatVersion));
    EXPECT_EQ(setup[3], trace::own_build_id());
    EXPECT_EQ(setup[11], "120.00");
    EXPECT_EQ(setup[15], "handpan; d");  // a comma in a text field becomes ';'

    std::vector<std::string> n1 = capture.lines("N1");
    ASSERT_EQ(n1.size(), 3u);
    std::map<std::string, std::vector<std::string>> by_status;
    for (const std::string& line : n1) by_status[fields(line)[5]] = fields(line);
    ASSERT_EQ(by_status.count("no-clip"), 1u);
    ASSERT_EQ(by_status.count("bad-input"), 1u);
    ASSERT_EQ(by_status.count("ok"), 1u);
    EXPECT_EQ(by_status["no-clip"][4], "0");
    EXPECT_EQ(by_status["bad-input"][4], "0");
    EXPECT_EQ(by_status["bad-input"][2], trace::kInputNone);  // no hit followed it
    EXPECT_EQ(by_status["ok"][3], "2");
    EXPECT_EQ(by_status["ok"][11], std::to_string(kRate));

    std::vector<std::string> h2 = capture.lines("H2");
    ASSERT_EQ(h2.size(), 2u);
    EXPECT_EQ(fields(h2[1])[2], by_status["ok"][1]);  // the hit names its note
    EXPECT_EQ(fields(h2[1])[7], "500");
    EXPECT_EQ(fields(h2[1])[8], "450");

    std::vector<std::string> f1 = capture.lines("F1");
    ASSERT_EQ(f1.size(), 2u);
    std::vector<std::string> flash = fields(f1[0]);
    EXPECT_NE(flash[1], "0");  // now: stamped by the call
    EXPECT_EQ(flash[2], "2");
    EXPECT_EQ(flash[3], "1000002");  // ns to us, cut
    EXPECT_EQ(flash[4], "1008333");
    EXPECT_EQ(flash[5], "1025000");
    EXPECT_EQ(fields(f1[1])[4], "0");
    EXPECT_EQ(fields(f1[1])[5], "0");

    std::vector<std::string> s2 = capture.lines("S2");
    ASSERT_EQ(s2.size(), 2u);
    std::vector<std::string> stats = fields(s2[0]);
    EXPECT_EQ(stats[2], std::to_string(5 * kCallbackFrames));
    EXPECT_EQ(stats[6], "3");  // 2 on the first stream, 1 on the next
    EXPECT_EQ(stats[7], "192");
    EXPECT_EQ(stats[10], "1");  // the no-clip note
    EXPECT_EQ(stats[13], "10240");
    EXPECT_EQ(stats[14], "3");

    std::vector<std::string> c1 = capture.lines("C1");
    // settings opened, settings in the first I1's snapshot, settings closed, fx opened, fx in the second snapshot
    ASSERT_EQ(c1.size(), 5u);
    EXPECT_EQ(fields(c1[1])[2], "2");
    EXPECT_EQ(fields(c1[2])[2], "0");
    EXPECT_EQ(fields(c1[4])[2], "2");
    EXPECT_EQ(fields(c1[4])[3], "fx");
}

// S2 fullScale counts the samples the last cut of the output leaves at 0 dBFS, not those just below it.
TEST(Trace, FullScaleCountsTheSamplesAtTheLastCut) {
    std::unique_ptr<Engine> engine = make_engine();
    Capture capture;
    trace::Tracer tracer(*engine, Capture::sink, &capture, /*run_writer=*/false);
    std::vector<float> block = {1.5f, -4.0f, 1.0f, -1.0f, std::nextafter(1.0f, 0.0f), -.8912509f, 0.0f, .5f};
    cut_at_full_scale(block.data(), 4, 2);
    tracer.block_end(block.data(), 4, 2);
    int64_t start = now_us();
    tracer.tick(start);
    tracer.tick(start + trace::kStatsPeriodUs);
    std::vector<std::string> s2 = capture.lines("S2");
    ASSERT_FALSE(s2.empty());
    EXPECT_EQ(fields(s2.back())[12], "4") << s2.back();
}

// The writer thread, the audio thread and the main producer at once (ThreadSanitizer in host-tsan).
TEST(Trace, WriterAudioAndMainThreads) {
    std::unique_ptr<Engine> engine = make_engine();
    load_tone(*engine);
    Capture capture;
    auto tracer = std::make_unique<trace::Tracer>(*engine, Capture::sink, &capture, /*run_writer=*/true);
    engine->set_trace(tracer.get());
    std::atomic<bool> done{false};
    std::thread audio([&] {
        std::vector<float> out(kCallbackFrames * 2);
        tracer->stream_started();
        while (!done.load(std::memory_order_acquire)) {
            tracer->set_stream_xruns(0);
            engine->render(out.data(), kCallbackFrames, 2);
            // Paced like a stream (about 5 callbacks per ms), so the ring never fills between writer ticks.
            std::this_thread::sleep_for(std::chrono::microseconds(200));
        }
    });
    constexpr int32_t kNotes = 200;
    for (int32_t i = 0; i < kNotes; i++) {
        engine->note_on(i % chain::kPadCount, 0, 0.5f, trace::now_ns());
        tracer->hit(i % chain::kPadCount, 70, 0, 0.5f, 0.3f);
        if (i % 50 == 0) tracer->screen("fx", i % 100 == 0);
        tracer->set_jvm(i, i / 10);
        std::this_thread::sleep_for(std::chrono::microseconds(500));
    }
    std::this_thread::sleep_for(std::chrono::milliseconds(3 * trace::kWriterTickUs / 1000));
    done.store(true, std::memory_order_release);
    audio.join();
    engine->set_trace(nullptr);
    tracer.reset();
    EXPECT_EQ(capture.lines("H2").size(), static_cast<size_t>(kNotes));
    EXPECT_EQ(capture.lines("N1").size(), static_cast<size_t>(kNotes));
    EXPECT_GE(capture.lines("I1").size(), 1u);
}

// A note dropped because no stream ran gets its N1 line as soon as the next stream opens, not after the note expiry.
TEST(Trace, ANoteDroppedAtAnOpenIsWrittenAtOnce) {
    std::unique_ptr<Engine> engine = make_engine();
    load_tone(*engine);
    Capture capture;
    trace::Tracer tracer(*engine, Capture::sink, &capture, /*run_writer=*/false);
    engine->set_trace(&tracer);
    ASSERT_TRUE(engine->note_on(5, 0, 0.5f, trace::now_ns()));
    int64_t now = now_us();
    tracer.tick(now);
    EXPECT_TRUE(capture.lines("N1").empty());
    engine->apply_queued_without_notes();
    // The same time again: nothing expires.
    tracer.tick(now);
    tracer.tick(now);
    std::vector<std::string> n1 = capture.lines("N1");
    ASSERT_EQ(n1.size(), 1u);
    std::vector<std::string> f = fields(n1[0]);
    EXPECT_EQ(f[3], "5");
    EXPECT_EQ(f[4], "0");
    EXPECT_EQ(f[5], "lost");
    engine->set_trace(nullptr);
}

// A stream that closes and is opened again by another thread while the main thread goes on hitting: the queues and the
// trace pass from one audio thread to the opening thread and on to the next audio thread (ThreadSanitizer in host-tsan),
// and every note gets its one N1 line.
TEST(Trace, TheOpeningThreadTakesTheQueuesOver) {
    std::unique_ptr<Engine> engine = make_engine();
    load_tone(*engine);
    Capture capture;
    auto tracer = std::make_unique<trace::Tracer>(*engine, Capture::sink, &capture, /*run_writer=*/true);
    engine->set_trace(tracer.get());
    int32_t notes = 0;
    auto hit = [&](int32_t count) {
        for (int32_t i = 0; i < count; i++) {
            ASSERT_TRUE(engine->note_on(notes % chain::kPadCount, 0, 0.5f, trace::now_ns()));
            notes++;
        }
    };
    auto stream = [&] {
        std::atomic<bool> done{false};
        std::thread audio([&] {
            std::vector<float> out(kCallbackFrames * 2);
            tracer->stream_started();
            while (!done.load(std::memory_order_acquire)) {
                engine->render(out.data(), kCallbackFrames, 2);
                std::this_thread::sleep_for(std::chrono::microseconds(200));
            }
            engine->render(out.data(), kCallbackFrames, 2);
        });
        hit(40);
        done.store(true, std::memory_order_release);
        audio.join();
    };
    stream();
    EXPECT_EQ(engine->dropped_notes(), 0);
    constexpr int32_t kClosedHits = 20;
    hit(kClosedHits);
    std::thread opener([&] { engine->apply_queued_without_notes(); });
    hit(kClosedHits);
    opener.join();
    EXPECT_GE(engine->dropped_notes(), kClosedHits);
    stream();
    std::this_thread::sleep_for(std::chrono::milliseconds(3 * trace::kWriterTickUs / 1000));
    engine->set_trace(nullptr);
    int64_t dropped = engine->dropped_notes();
    tracer.reset();
    int64_t lost = 0;
    for (const std::string& line : capture.lines("N1"))
        if (fields(line)[5] == "lost") lost++;
    EXPECT_EQ(lost, dropped);
    EXPECT_EQ(capture.lines("N1").size(), static_cast<size_t>(notes));
}

}  // namespace
}  // namespace zenezing
