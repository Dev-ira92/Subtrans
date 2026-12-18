# language: CMake, file: app/src/main/cpp/CMakeLists.txt, target: Android arm64-v8a
cmake_minimum_required(VERSION 3.22)
project(subtrans_native CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

include(FetchContent)

# تنظیمات SentencePiece: فقط کتابخانه‌ی استاتیک، بدون تست و بدون tcmalloc
set(SPM_ENABLE_SHARED OFF CACHE BOOL "" FORCE)
set(SPM_ENABLE_TCMALLOC OFF CACHE BOOL "" FORCE)
set(SPM_BUILD_TEST OFF CACHE BOOL "" FORCE)
set(SPM_USE_BUILTIN_PROTOTYPE ON CACHE BOOL "" FORCE)

FetchContent_Declare(
    sentencepiece
    GIT_REPOSITORY https://github.com/google/sentencepiece.git
    GIT_TAG v0.2.0
    GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(sentencepiece)

# protobuf-lite داخل SentencePiece از __android_log_write استفاده می‌کند.
# این وابستگی باید به خود کتابخانه‌ی استاتیک اضافه شود تا ابزارهای spm_* هم لینک شوند.
target_link_libraries(sentencepiece-static PUBLIC log)

add_library(subtrans_spm SHARED spm_jni.cpp)

target_include_directories(subtrans_spm PRIVATE
    ${sentencepiece_SOURCE_DIR}/src
)

target_link_libraries(subtrans_spm PRIVATE
    sentencepiece-static
    log
)
