// JNI bindings of libzenezing (Android only): the natives of the Kotlin object com.pdcraft.zenezing.services.audio.impl.NativeEngine, each a
// thin call into the C API. Registered from the one table below in JNI_OnLoad, so a name or signature mismatch fails
// when the library loads. Handles cross as jlong; no native thread attaches to the VM.
#include <android/log.h>
#include <jni.h>

#include <array>
#include <cstdint>
#include <memory>
#include <vector>

#include "api/zenezing_engine.h"

namespace {

constexpr const char* kNativeClass = "com/pdcraft/zenezing/services/audio/impl/NativeEngine";
// Order of the facts array of decodeClip (Kotlin NativeAudioEngine reads it by these indices).
constexpr jsize kClipFactCount = 5;

static_assert(sizeof(jint) == sizeof(int32_t) && sizeof(jfloat) == sizeof(float) && sizeof(jlong) == sizeof(int64_t),
              "JNI primitives pass to the C API unconverted");

zenezing_engine* engine_of(jlong handle) { return reinterpret_cast<zenezing_engine*>(static_cast<intptr_t>(handle)); }
zenezing_output* output_of(jlong handle) { return reinterpret_cast<zenezing_output*>(static_cast<intptr_t>(handle)); }
zenezing_clip* clip_of(jlong handle) { return reinterpret_cast<zenezing_clip*>(static_cast<intptr_t>(handle)); }
zenezing_trace* trace_of(jlong handle) { return reinterpret_cast<zenezing_trace*>(static_cast<intptr_t>(handle)); }

using TraceText = std::array<char, ZENEZING_TRACE_TEXT_CAPACITY>;

// A Kotlin string as trace text; empty when it does not fit (trace text is for people and tools, never control).
TraceText trace_text(JNIEnv* env, jstring value) {
    TraceText text{};
    if (value == nullptr || env->GetStringUTFLength(value) >= ZENEZING_TRACE_TEXT_CAPACITY) return text;
    env->GetStringUTFRegion(value, 0, env->GetStringLength(value), text.data());
    if (env->ExceptionCheck() != JNI_FALSE) text[0] = '\0';
    return text;
}

// The trace's lines go to logcat under the tag the writer names.
void write_log_line(void*, const char* tag, const char* line) { __android_log_write(ANDROID_LOG_INFO, tag, line); }
jlong handle_of(const void* pointer) { return static_cast<jlong>(reinterpret_cast<intptr_t>(pointer)); }

jlong create_engine(JNIEnv*, jclass, jlong table_fingerprint, jint sub_block_frames, jboolean effects_bypassed) {
    return handle_of(zenezing_engine_create(static_cast<uint64_t>(table_fingerprint), sub_block_frames,
                                       effects_bypassed == JNI_TRUE));
}

void destroy_engine(JNIEnv*, jclass, jlong engine) { zenezing_engine_destroy(engine_of(engine)); }

// noteOn is on the note path; setParam and allNotesOff share its form: static, primitive arguments, no JNIEnv use, one
// queue push. A full queue's refusal is counted by the engine; out-of-range input is dropped.
void note_on(JNIEnv*, jclass, jlong engine, jint pad, jint layer, jfloat gain, jlong event_time_ns) {
    static_cast<void>(zenezing_engine_note_on(engine_of(engine), pad, layer, gain, event_time_ns));
}

void set_param(JNIEnv*, jclass, jlong engine, jint id, jint lane, jfloat value) {
    static_cast<void>(zenezing_engine_set_param(engine_of(engine), id, lane, value));
}

void all_notes_off(JNIEnv*, jclass, jlong engine) { static_cast<void>(zenezing_engine_all_notes_off(engine_of(engine))); }

jboolean set_bank(JNIEnv* env, jclass, jlong engine, jintArray clips, jfloatArray gains, jintArray shifts) {
    if (env->GetArrayLength(clips) != ZENEZING_BANK_ENTRIES || env->GetArrayLength(gains) != ZENEZING_BANK_ENTRIES ||
        env->GetArrayLength(shifts) != ZENEZING_BANK_ENTRIES)
        return JNI_FALSE;
    std::array<jint, ZENEZING_BANK_ENTRIES> clip_values{};
    std::array<jfloat, ZENEZING_BANK_ENTRIES> gain_values{};
    std::array<jint, ZENEZING_BANK_ENTRIES> shift_values{};
    env->GetIntArrayRegion(clips, 0, ZENEZING_BANK_ENTRIES, clip_values.data());
    if (env->ExceptionCheck() != JNI_FALSE) return JNI_FALSE;
    env->GetFloatArrayRegion(gains, 0, ZENEZING_BANK_ENTRIES, gain_values.data());
    if (env->ExceptionCheck() != JNI_FALSE) return JNI_FALSE;
    env->GetIntArrayRegion(shifts, 0, ZENEZING_BANK_ENTRIES, shift_values.data());
    if (env->ExceptionCheck() != JNI_FALSE) return JNI_FALSE;
    return zenezing_engine_set_bank(engine_of(engine), clip_values.data(), gain_values.data(), shift_values.data(),
                               ZENEZING_BANK_ENTRIES)
               ? JNI_TRUE
               : JNI_FALSE;
}

jint register_clip(JNIEnv*, jclass, jlong engine, jlong clip) {
    return zenezing_engine_register_clip(engine_of(engine), clip_of(clip));
}

jboolean retire_clip(JNIEnv*, jclass, jlong engine, jint handle) {
    return zenezing_engine_retire_clip(engine_of(engine), handle) ? JNI_TRUE : JNI_FALSE;
}

jint collect_retired(JNIEnv*, jclass, jlong engine) { return zenezing_engine_collect_retired(engine_of(engine)); }

void touch_clips(JNIEnv*, jclass, jlong engine) { zenezing_engine_touch_clips(engine_of(engine)); }

jlong clip_memory_bytes(JNIEnv*, jclass, jlong engine) { return zenezing_engine_clip_memory_bytes(engine_of(engine)); }

jlong dropped_commands(JNIEnv*, jclass, jlong engine) { return zenezing_engine_dropped_commands(engine_of(engine)); }

// Loader thread. facts = {status, file frames, channels, sample rate, bits}; 0 unless decoded.
jlong decode_clip(JNIEnv* env, jclass, jbyteArray wav, jint start_trim_frames, jint end_trim_frames, jintArray facts) {
    if (env->GetArrayLength(facts) != kClipFactCount) return 0;
    jsize size = env->GetArrayLength(wav);
    std::vector<jbyte> bytes(static_cast<size_t>(size));
    env->GetByteArrayRegion(wav, 0, size, bytes.data());
    if (env->ExceptionCheck() != JNI_FALSE) return 0;
    zenezing_clip_facts found{};
    zenezing_clip* clip =
        zenezing_clip_decode_wav(reinterpret_cast<const uint8_t*>(bytes.data()), static_cast<size_t>(size),
                            start_trim_frames, end_trim_frames, &found);
    std::array<jint, kClipFactCount> values{found.status, found.frames, found.channels, found.sample_rate, found.bits};
    env->SetIntArrayRegion(facts, 0, kClipFactCount, values.data());
    if (env->ExceptionCheck() != JNI_FALSE) {
        zenezing_clip_free(clip);
        return 0;
    }
    return handle_of(clip);
}

void free_clip(JNIEnv*, jclass, jlong clip) { zenezing_clip_free(clip_of(clip)); }

// 0 when the extras text does not fit or the output refuses its input.
jlong create_output(JNIEnv* env, jclass, jlong engine, jint buffer_bursts, jboolean performance_hint, jboolean avoid_cpu0,
                    jstring extras) {
    std::array<char, ZENEZING_OUTPUT_EXTRAS_CAPACITY> text{};
    if (env->GetStringUTFLength(extras) >= ZENEZING_OUTPUT_EXTRAS_CAPACITY) return 0;
    env->GetStringUTFRegion(extras, 0, env->GetStringLength(extras), text.data());
    if (env->ExceptionCheck() != JNI_FALSE) return 0;
    return handle_of(zenezing_output_create(engine_of(engine), buffer_bursts, performance_hint == JNI_TRUE,
                                            avoid_cpu0 == JNI_TRUE, text.data()));
}

jboolean start_output(JNIEnv*, jclass, jlong output) {
    return zenezing_output_start(output_of(output)) ? JNI_TRUE : JNI_FALSE;
}

jboolean resume_output(JNIEnv*, jclass, jlong output) {
    return zenezing_output_resume(output_of(output)) ? JNI_TRUE : JNI_FALSE;
}

void stop_output(JNIEnv*, jclass, jlong output) { zenezing_output_stop(output_of(output)); }

void renew_output_cores(JNIEnv*, jclass, jlong output) { zenezing_output_renew_cores(output_of(output)); }

void destroy_output(JNIEnv*, jclass, jlong output) { zenezing_output_destroy(output_of(output)); }

// The trace natives, none on the note path (traceHit follows the noteOn, traceFlash comes from the draw), each a thin
// call into the C API.
jlong create_trace(JNIEnv* env, jclass, jlong engine, jstring commit, jstring device, jstring os, jstring extras) {
    zenezing_trace* trace = zenezing_trace_create(engine_of(engine), write_log_line, nullptr);
    if (trace == nullptr) return 0;
    zenezing_trace_app(trace, trace_text(env, commit).data(), trace_text(env, device).data(), trace_text(env, os).data(),
                  trace_text(env, extras).data());
    return handle_of(trace);
}

void destroy_trace(JNIEnv*, jclass, jlong trace) { zenezing_trace_destroy(trace_of(trace)); }

void trace_hit(JNIEnv*, jclass, jlong trace, jint pad, jint strength, jint layer, jfloat gain, jfloat height) {
    zenezing_trace_hit(trace_of(trace), pad, strength, layer, gain, height);
}

void trace_flash(JNIEnv*, jclass, jlong trace, jint pad, jlong touch_ns, jlong frame_ns, jlong present_ns) {
    zenezing_trace_flash(trace_of(trace), pad, touch_ns, frame_ns, present_ns);
}

void trace_screen(JNIEnv* env, jclass, jlong trace, jstring key, jboolean open) {
    zenezing_trace_screen(trace_of(trace), trace_text(env, key).data(), open == JNI_TRUE);
}

void trace_jvm(JNIEnv*, jclass, jlong trace, jlong alloc_bytes, jlong gc_count) {
    zenezing_trace_jvm(trace_of(trace), alloc_bytes, gc_count);
}

void trace_display(JNIEnv*, jclass, jlong trace, jfloat refresh_hz, jint width, jint height) {
    zenezing_trace_display(trace_of(trace), refresh_hz, width, height);
}

void trace_bank(JNIEnv* env, jclass, jlong trace, jstring bank_id) {
    zenezing_trace_bank(trace_of(trace), trace_text(env, bank_id).data());
}

template <typename Function>
JNINativeMethod native(const char* name, const char* signature, Function* function) {
    return JNINativeMethod{name, signature, reinterpret_cast<void*>(function)};
}

}  // namespace

extern "C" JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    const std::array<JNINativeMethod, 28> methods{
        native("createEngine", "(JIZ)J", create_engine),
        native("destroyEngine", "(J)V", destroy_engine),
        native("noteOn", "(JIIFJ)V", note_on),
        native("setParam", "(JIIF)V", set_param),
        native("allNotesOff", "(J)V", all_notes_off),
        native("setBank", "(J[I[F[I)Z", set_bank),
        native("registerClip", "(JJ)I", register_clip),
        native("retireClip", "(JI)Z", retire_clip),
        native("collectRetired", "(J)I", collect_retired),
        native("touchClips", "(J)V", touch_clips),
        native("clipMemoryBytes", "(J)J", clip_memory_bytes),
        native("droppedCommands", "(J)J", dropped_commands),
        native("decodeClip", "([BII[I)J", decode_clip),
        native("freeClip", "(J)V", free_clip),
        native("createOutput", "(JIZZLjava/lang/String;)J", create_output),
        native("startOutput", "(J)Z", start_output),
        native("resumeOutput", "(J)Z", resume_output),
        native("stopOutput", "(J)V", stop_output),
        native("renewOutputCores", "(J)V", renew_output_cores),
        native("destroyOutput", "(J)V", destroy_output),
        native("createTrace", "(JLjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)J",
               create_trace),
        native("destroyTrace", "(J)V", destroy_trace),
        native("traceHit", "(JIIIFF)V", trace_hit),
        native("traceFlash", "(JIJJJ)V", trace_flash),
        native("traceScreen", "(JLjava/lang/String;Z)V", trace_screen),
        native("traceJvm", "(JJJ)V", trace_jvm),
        native("traceDisplay", "(JFII)V", trace_display),
        native("traceBank", "(JLjava/lang/String;)V", trace_bank),
    };
    jclass native_class = env->FindClass(kNativeClass);
    if (native_class == nullptr) return JNI_ERR;
    jint registered = env->RegisterNatives(native_class, methods.data(), static_cast<jint>(methods.size()));
    env->DeleteLocalRef(native_class);
    return registered == JNI_OK ? JNI_VERSION_1_6 : JNI_ERR;
}
