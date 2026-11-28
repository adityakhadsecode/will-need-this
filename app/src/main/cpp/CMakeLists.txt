cmake_minimum_required(VERSION 3.22.1)
project(wnt_whisper C CXX)

# Speech-to-text must be fast even in debug APKs, so whisper.cpp/ggml always
# compile with release optimisations regardless of the Gradle variant.
set(CMAKE_BUILD_TYPE Release CACHE STRING "" FORCE)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(WHISPER_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/whisper.cpp)
if (NOT EXISTS ${WHISPER_DIR}/CMakeLists.txt)
    message(FATAL_ERROR
        "whisper.cpp sources not found at ${WHISPER_DIR}. "
        "Run: git submodule update --init --recursive")
endif()

# Static libraries linked into a single JNI .so; no OpenMP, tools, tests or GPU backends.
set(BUILD_SHARED_LIBS       OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE             OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP             OFF CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL         OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_TESTS        OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_EXAMPLES     OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS     OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES  OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER    OFF CACHE BOOL "" FORCE)
set(WHISPER_ALL_WARNINGS    OFF CACHE BOOL "" FORCE)
set(WHISPER_CURL            OFF CACHE BOOL "" FORCE)
set(WHISPER_SDL2            OFF CACHE BOOL "" FORCE)

add_subdirectory(${WHISPER_DIR} wb EXCLUDE_FROM_ALL)

add_library(wnt_whisper SHARED whisper_jni.cpp)
target_link_libraries(wnt_whisper PRIVATE whisper log android)
target_compile_options(wnt_whisper PRIVATE -O3 -fvisibility=hidden -ffunction-sections -fdata-sections)
target_link_options(wnt_whisper PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL)
