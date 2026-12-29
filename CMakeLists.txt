cmake_minimum_required(VERSION 3.25)
cmake_policy(SET CMP0141 NEW)
set(CMAKE_MSVC_DEBUG_INFORMATION_FORMAT Embedded)
project(jnicheck LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

find_package(JNI REQUIRED)

add_library(jnicheck SHARED
    src/main/cpp/jnicheck.cpp
)

target_include_directories(jnicheck PRIVATE
    ${JNI_INCLUDE_DIRS}
    ${CMAKE_CURRENT_SOURCE_DIR}/src/main/cpp
)

if (MSVC)
    # Keep default IEEE-754 precise FP so Java and C++ produce bit-identical results
    target_compile_options(jnicheck PRIVATE /O2 /W4 /DNDEBUG)
else()
    target_compile_options(jnicheck PRIVATE -O3 -Wall -Wextra -DNDEBUG)
endif()

set(JNICHECK_OUT_DIR "${CMAKE_SOURCE_DIR}/build/native")
set_target_properties(jnicheck PROPERTIES
    RUNTIME_OUTPUT_DIRECTORY "${JNICHECK_OUT_DIR}"
    LIBRARY_OUTPUT_DIRECTORY "${JNICHECK_OUT_DIR}"
    ARCHIVE_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/archive"
    RUNTIME_OUTPUT_DIRECTORY_RELEASE "${JNICHECK_OUT_DIR}"
    LIBRARY_OUTPUT_DIRECTORY_RELEASE "${JNICHECK_OUT_DIR}"
    ARCHIVE_OUTPUT_DIRECTORY_RELEASE "${CMAKE_BINARY_DIR}/archive"
    RUNTIME_OUTPUT_DIRECTORY_DEBUG "${JNICHECK_OUT_DIR}"
    LIBRARY_OUTPUT_DIRECTORY_DEBUG "${JNICHECK_OUT_DIR}"
    ARCHIVE_OUTPUT_DIRECTORY_DEBUG "${CMAKE_BINARY_DIR}/archive"
)
