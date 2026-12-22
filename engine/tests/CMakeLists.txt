include(FetchContent)
FetchContent_Declare(googletest
    URL https://github.com/google/googletest/archive/refs/tags/v1.18.0.tar.gz
    URL_HASH SHA256=6e3191c1455468b3fc35a417fb565c1c5071aee1b7e7f85e30cf48a98d37d8b5
    DOWNLOAD_EXTRACT_TIMESTAMP TRUE
)
set(INSTALL_GTEST OFF CACHE BOOL "" FORCE)
set(BUILD_GMOCK OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(googletest)

# Test scaffolding shared by the test binaries.
add_library(zenezing_engine_test_support STATIC kernel_bus.cpp master_chain.cpp)
target_link_libraries(zenezing_engine_test_support PUBLIC zenezing_engine_core GTest::gtest)

add_executable(zenezing_engine_tests
    api_test.cpp
    audio_cores_test.cpp
    bad_input_test.cpp
    chain_definition_test.cpp
    chorus_test.cpp
    clip_test.cpp
    distortion_test.cpp
    dsp_smoke_test.cpp
    echo_test.cpp
    effect_skip_test.cpp
    engine_test.cpp
    filter_test.cpp
    golden_test.cpp
    lofi_test.cpp
    neutral_test.cpp
    onset_test.cpp
    output_ceiling_test.cpp
    output_stage_test.cpp
    resonator_test.cpp
    reverb_test.cpp
    shimmer_test.cpp
    smoothing_test.cpp
    soft_clip_test.cpp
    spsc_queue_test.cpp
    switch_test.cpp
    tail_test.cpp
    trace_test.cpp
    voice_damping_test.cpp
    voice_end_test.cpp
    wav_reader_test.cpp
)
target_link_libraries(zenezing_engine_tests PRIVATE zenezing_engine_test_support GTest::gtest_main)

# Real-time ratios: their own binary and label; they skip under a sanitizer and run in the host-timing preset.
add_executable(zenezing_engine_timing_tests timing_test.cpp)
target_link_libraries(zenezing_engine_timing_tests PRIVATE zenezing_engine_test_support GTest::gtest_main)

include(GoogleTest)
gtest_discover_tests(zenezing_engine_tests)
gtest_discover_tests(zenezing_engine_timing_tests PROPERTIES LABELS timing)
