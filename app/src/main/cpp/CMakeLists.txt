cmake_minimum_required(VERSION 3.22)
project(hepai_core LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Minimal Android slice of hepai's math core: pose cleaning, features, DTW/mapping.
# Smooth timing (HiGHS) and desktop media infrastructure are intentionally not included yet.
add_library(hepai_core SHARED
  core/types.cpp
  core/pose.cpp
  core/alignment.cpp
  hepai_jni.cpp
)

target_include_directories(hepai_core PRIVATE
  ${CMAKE_CURRENT_SOURCE_DIR}/include
  ${CMAKE_CURRENT_SOURCE_DIR}/third_party
)

target_compile_options(hepai_core PRIVATE
  -ffp-contract=off
  -fvisibility=hidden
)

target_link_options(hepai_core PRIVATE -Wl,--gc-sections)
