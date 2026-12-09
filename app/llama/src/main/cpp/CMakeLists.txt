# llama.cpp for the phone: the model that picks moments runs on the device, never on a server.
# Its own module, because whisper.cpp brings a different copy of ggml (same target names).
cmake_minimum_required(VERSION 3.22.1)
project(d2g_llama C CXX)
set(CMAKE_CXX_STANDARD 17)

include(FetchContent)
# llama.cpp as vendored in llama-cpp-python 0.3.38 on PyPI: a hash-pinned download.
FetchContent_Declare(
    llama
    URL https://files.pythonhosted.org/packages/6c/50/e3eba8a25c3927659da15d80bdc3f5ce8692f4f7cda16eeabde5185e1164/llama_cpp_python-0.3.38.tar.gz
    URL_HASH SHA256=0570c9736b5e2a239b651da18687238eeba7fc2369dcdfd8cbb009dc1321e23f
    SOURCE_SUBDIR vendor/llama.cpp
    DOWNLOAD_EXTRACT_TIMESTAMP TRUE
)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON ON CACHE BOOL "" FORCE)    # for json_schema_to_grammar
set(LLAMA_OPENSSL OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(llama)

add_library(d2g_llama SHARED d2g_llama.cpp)
target_include_directories(d2g_llama PRIVATE ${llama_SOURCE_DIR}/vendor/llama.cpp/common)
target_link_libraries(d2g_llama PRIVATE llama-common llama log)
# Keep this library's ggml to itself, so it never mixes with whisper's in the same process.
target_link_options(d2g_llama PRIVATE "-Wl,--exclude-libs,ALL")
