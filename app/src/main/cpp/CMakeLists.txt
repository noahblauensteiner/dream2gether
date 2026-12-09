# whisper.cpp for the phone: transcription runs on the device, never on a server.
cmake_minimum_required(VERSION 3.22.1)
project(d2g_whisper C CXX)

include(FetchContent)
# Pinned release. CI downloads it; the APK only carries the compiled library.
FetchContent_Declare(
    whisper
    GIT_REPOSITORY https://github.com/ggml-org/whisper.cpp.git
    GIT_TAG v1.8.5
    GIT_SHALLOW TRUE
)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)      # cross-compiling: no host CPU tuning
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)      # no extra libomp.so in the APK
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(whisper)

add_library(d2g_whisper SHARED d2g_whisper.c)
target_link_libraries(d2g_whisper PRIVATE whisper log)
# Keep this library's ggml to itself, so it never mixes with llama.cpp's in the same process.
target_link_options(d2g_whisper PRIVATE "-Wl,--exclude-libs,ALL")
