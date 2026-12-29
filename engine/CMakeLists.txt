cmake_minimum_required(VERSION 3.22)
project(zenezing_engine LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

option(ZENEZING_BUILD_TESTS "Build the host tests" OFF)

# Platform-free engine code; linked into the Android library and into the host tests.
add_library(zenezing_engine_core OBJECT
    core/zenezing_engine.cpp
    chain/chain_definition.cpp
    core/engine.cpp
    dsp/biquad.cpp
    dsp/chorus.cpp
    dsp/debug_check.cpp
    dsp/denormals.cpp
    dsp/distortion.cpp
    dsp/dsp_math.cpp
    dsp/dynamics.cpp
    dsp/echo.cpp
    dsp/equalizer.cpp
    dsp/lofi.cpp
    dsp/lowpass.cpp
    dsp/mixer_kernel.cpp
    dsp/output_stage.cpp
    dsp/resonator.cpp
    dsp/reverb.cpp
    dsp/voice.cpp
    dsp/volume.cpp
    io/audio_cores.cpp
    trace/build_id.cpp
    trace/trace_format.cpp
    trace/tracer.cpp
    voice/clip.cpp
    voice/wav_reader.cpp
)
# Warnings are errors; symbols are hidden unless the version script exports them; no exceptions or RTTI.
set(ZENEZING_ENGINE_FLAGS
    -Wall -Wextra -Wpedantic -Werror -Wdouble-promotion -Wfunction-effects -Wperf-constraint-implies-noexcept
    -fno-exceptions -fno-rtti -fvisibility=hidden -fvisibility-inlines-hidden)

target_include_directories(zenezing_engine_core PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})
target_compile_options(zenezing_engine_core PRIVATE ${ZENEZING_ENGINE_FLAGS})

if(ANDROID)
    find_package(oboe REQUIRED CONFIG)
    # The Android-only sources: the C API's output part, the Oboe stream and the JNI bindings.
    add_library(zenezing SHARED $<TARGET_OBJECTS:zenezing_engine_core> jni/jni_bindings.cpp io/oboe/zenezing_output.cpp io/oboe/audio_output.cpp)
    target_include_directories(zenezing PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
    target_link_libraries(zenezing PRIVATE oboe::oboe log)
    target_compile_options(zenezing PRIVATE ${ZENEZING_ENGINE_FLAGS})
    target_link_options(zenezing PRIVATE "-Wl,--version-script=${CMAKE_CURRENT_SOURCE_DIR}/zenezing.map")
endif()

if(ZENEZING_BUILD_TESTS)
    enable_testing()
    add_subdirectory(tests)
endif()
