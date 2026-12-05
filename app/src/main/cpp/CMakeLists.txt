# Plenty Voice Recorder's native code: transcription (whisper.cpp, MIT) and MP3 (LAME, LGPL).
# Built by Gradle for each Android ABI; built on a computer with -DREC_HOST_TEST=ON for the CI checks.
cmake_minimum_required(VERSION 3.22.1)
project(recnative C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
if (NOT CMAKE_BUILD_TYPE)
    set(CMAKE_BUILD_TYPE Release)
endif ()

# ---------------------------------------------------------------- whisper.cpp (only the library)
set(WHISPER_BUILD_TESTS    OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER   OFF CACHE BOOL "" FORCE)
set(WHISPER_CURL           OFF CACHE BOOL "" FORCE)
set(WHISPER_SDL2           OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_TESTS       OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_EXAMPLES    OFF CACHE BOOL "" FORCE)
set(GGML_CCACHE            OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP            OFF CACHE BOOL "" FORCE)
# built for every phone of the kind, not just the computer doing the building
set(GGML_NATIVE            OFF CACHE BOOL "" FORCE)

set(REC_BACKEND_DL OFF)
if (ANDROID AND ANDROID_ABI STREQUAL "arm64-v8a")
    # Phones' ARM chips differ a lot (half-precision maths, dot products, matrix sums): ggml builds a version for
    # each and picks the fastest one this phone can run when transcription starts.
    set(BUILD_SHARED_LIBS     ON CACHE BOOL "" FORCE)
    set(GGML_BACKEND_DL       ON CACHE BOOL "" FORCE)
    set(GGML_CPU_ALL_VARIANTS ON CACHE BOOL "" FORCE)
    set(REC_BACKEND_DL ON)
else ()
    # one library: 32-bit ARM uses the NDK's own NEON settings, x86_64 (the emulator) the plain baseline
    set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
endif ()

add_subdirectory(whisper.cpp)

# ---------------------------------------------------------------- LAME
file(GLOB LAME_SOURCES ${CMAKE_CURRENT_SOURCE_DIR}/lame/libmp3lame/*.c)
add_library(mp3lame STATIC ${LAME_SOURCES})
target_compile_definitions(mp3lame PRIVATE HAVE_CONFIG_H)
target_include_directories(mp3lame
    PUBLIC  ${CMAKE_CURRENT_SOURCE_DIR}/lame/include
    PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/lame ${CMAKE_CURRENT_SOURCE_DIR}/lame/libmp3lame)
# LAME is old C: its warnings aren't ours to fix
target_compile_options(mp3lame PRIVATE -w -O2)

# ---------------------------------------------------------------- the app's own code
if (REC_HOST_TEST)
    add_executable(rec_host_test host_test.cpp rec_core.cpp)
    target_link_libraries(rec_host_test PRIVATE whisper mp3lame)
else ()
    add_library(recnative SHARED rec_core.cpp rec_jni.cpp)
    target_link_libraries(recnative PRIVATE whisper mp3lame log)
    if (REC_BACKEND_DL)
        target_compile_definitions(recnative PRIVATE REC_BACKEND_DL)
    endif ()
    # 16 KB pages (Android 15 and later phones)
    target_link_options(recnative PRIVATE "-Wl,-z,max-page-size=16384")
endif ()
