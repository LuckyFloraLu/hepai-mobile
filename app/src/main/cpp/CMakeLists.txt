cmake_minimum_required(VERSION 3.22)
project(hepai_core LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Android slice of hepai's math core: pose cleaning, features, DTW/mapping and HiGHS smoothing.
# Desktop media infrastructure and audio/replacement plumbing are intentionally not included.
set(HIGHS_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/third_party/highs)
add_library(highs STATIC IMPORTED)
set_target_properties(highs PROPERTIES
  IMPORTED_LOCATION ${HIGHS_ROOT}/lib/${ANDROID_ABI}/libhighs.a
)

add_library(hepai_core SHARED
  core/types.cpp
  core/pose.cpp
  core/alignment.cpp
  core/mapping.cpp
  core/timing.cpp
  hepai_jni.cpp
)

target_include_directories(hepai_core PRIVATE
  ${CMAKE_CURRENT_SOURCE_DIR}/include
  ${CMAKE_CURRENT_SOURCE_DIR}/third_party
  ${HIGHS_ROOT}/include
  ${HIGHS_ROOT}/generated/${ANDROID_ABI}
)

target_compile_definitions(hepai_core PRIVATE HIGHS_STATIC_DEFINE)

target_compile_options(hepai_core PRIVATE
  -ffp-contract=off
  -fvisibility=hidden
)

target_link_options(hepai_core PRIVATE -Wl,--gc-sections)
target_link_libraries(hepai_core PRIVATE highs)

find_library(ZLIB_LIB z)
if(ZLIB_LIB)
  target_link_libraries(hepai_core PRIVATE ${ZLIB_LIB})
endif()
