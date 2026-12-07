cmake_minimum_required(VERSION 3.22.1)
project(zayon_burik_gles LANGUAGES CXX)

add_library(GLES_zayon_burik SHARED burik_gles_layer.cpp)
target_compile_features(GLES_zayon_burik PRIVATE cxx_std_17)
target_compile_options(GLES_zayon_burik PRIVATE -Wall -Wextra -Werror=return-type)
target_link_libraries(GLES_zayon_burik PRIVATE EGL GLESv2 log)
set_target_properties(GLES_zayon_burik PROPERTIES
    OUTPUT_NAME "GLES_zayon_burik"
    CXX_VISIBILITY_PRESET hidden
    VISIBILITY_INLINES_HIDDEN YES
)
