# On-device speech recognition for auto subtitles (whisper.cpp, MIT).
# Kept in its own directory: ggml does not compile with the -ffast-math used by the DSP code.
include(FetchContent)

set(BUILD_SHARED_LIBS OFF)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -O3")
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -O3")
set(WHISPER_BUILD_TESTS OFF)
set(WHISPER_BUILD_EXAMPLES OFF)
set(WHISPER_BUILD_SERVER OFF)
set(GGML_NATIVE OFF)
set(GGML_OPENMP OFF)
set(GGML_LLAMAFILE OFF)

FetchContent_Declare(
    whispercpp
    GIT_REPOSITORY https://github.com/ggml-org/whisper.cpp
    GIT_TAG 96ec4d9823e9d0211944172da35f9f29134af990 # v1.9.6
)
FetchContent_MakeAvailable(whispercpp)

add_library(beatraxus_whisper SHARED whisper_jni.cpp)
target_link_libraries(beatraxus_whisper whisper log)
