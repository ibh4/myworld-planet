cmake_minimum_required(VERSION 3.22.1)
project(myworld_llama)

add_library(myworld_llama SHARED native_llama.cpp)

target_include_directories(myworld_llama PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

set(JNI_LIB_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI})

add_library(llama SHARED IMPORTED)
set_target_properties(llama PROPERTIES IMPORTED_LOCATION ${JNI_LIB_DIR}/libllama.so)

add_library(mtmd SHARED IMPORTED)
set_target_properties(mtmd PROPERTIES IMPORTED_LOCATION ${JNI_LIB_DIR}/libmtmd.so)

add_library(ggml SHARED IMPORTED)
set_target_properties(ggml PROPERTIES IMPORTED_LOCATION ${JNI_LIB_DIR}/libggml.so)

add_library(ggml_base SHARED IMPORTED)
set_target_properties(ggml_base PROPERTIES IMPORTED_LOCATION ${JNI_LIB_DIR}/libggml-base.so)

add_library(ggml_cpu SHARED IMPORTED)
set_target_properties(ggml_cpu PROPERTIES IMPORTED_LOCATION ${JNI_LIB_DIR}/libggml-cpu.so)

target_link_options(myworld_llama PRIVATE "-Wl,-z,max-page-size=16384")
target_link_libraries(myworld_llama
    llama
    mtmd
    ggml
    ggml_base
    ggml_cpu
    android
    log
)
