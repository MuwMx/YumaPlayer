cmake_minimum_required(VERSION 3.22.1)
project("yuma_analysis")
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(yuma_analysis SHARED
        analyzer/audio_analysis.cpp
        analyzer/tempo_analysis.cpp
        analyzer/resampler.cpp
        analyzer/dj_filter.cpp
        analyzer/varispeed_resampler.cpp
        analyzer/fdn_reverb.cpp
        analyzer/true_peak_limiter.cpp
        jni/analysis_jni.cpp
        jni/varispeed_fx_jni.cpp
)

target_include_directories(yuma_analysis PRIVATE analyzer)
target_compile_options(yuma_analysis PRIVATE -O3 -fvisibility=hidden)
target_link_options(yuma_analysis PRIVATE "-Wl,-z,max-page-size=16384")
find_library(log-lib log)
target_link_libraries(yuma_analysis ${log-lib})

add_library(yumapass SHARED
        pass/usb_pass.cpp
        pass/exclusive_pass.cpp
        pass/store_guard.cpp
)
if(DEFINED STORE_GUARD_DIR)
    target_include_directories(yumapass PRIVATE "${STORE_GUARD_DIR}")
    target_compile_definitions(yumapass PRIVATE HAS_STORE_GUARD_DATA=1)
endif()
target_compile_options(yumapass PRIVATE -O2 -Wall -fvisibility=hidden)
target_link_libraries(yumapass log dl)
target_link_options(yumapass PRIVATE "-Wl,-z,max-page-size=16384")
