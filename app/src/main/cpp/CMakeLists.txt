cmake_minimum_required(VERSION 3.22.1)
project(nexora_touch_engine LANGUAGES CXX)

add_library(
    nexora_touch_engine
    SHARED
    nexora_touch_motor.cpp
)

target_compile_features(nexora_touch_engine PRIVATE cxx_std_17)

target_compile_options(
    nexora_touch_engine
    PRIVATE
    -O3
    -Wall
    -Wextra
    -Wno-unused-parameter
)

find_library(log-lib log)

target_link_libraries(
    nexora_touch_engine
    ${log-lib}
)
