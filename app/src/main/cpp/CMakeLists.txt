cmake_minimum_required(VERSION 3.22.1)
project(pluginos_wamr LANGUAGES C CXX)

# WAMR 源码由 tools/wasm-precompile/fetch_wamr.sh 拉取到本目录 wamr/
set(WAMR_ROOT_DIR ${CMAKE_CURRENT_SOURCE_DIR}/wamr/wasm-micro-runtime)
if(NOT EXISTS ${WAMR_ROOT_DIR}/core/iwasm/include/wasm_export.h)
    message(FATAL_ERROR "WAMR 源码缺失：请先执行 tools/wasm-precompile/fetch_wamr.sh")
endif()

set(WAMR_BUILD_AOT 1)
set(WAMR_BUILD_INTERP 1)
set(WAMR_BUILD_FAST_INTERP 1)
set(WAMR_BUILD_LIBC_BUILTIN 1)
set(WAMR_BUILD_LIBC_WASI 0)          # 禁止 WASI：插件不得直接系统调用
set(WAMR_BUILD_SHARED_MEMORY 0)
set(WAMR_BUILD_MULTI_MODULE 0)
set(WAMR_DISABLE_HW_BOUND_CHECK 1)

include(${WAMR_ROOT_DIR}/build-scripts/runtime_lib.cmake)
add_library(vmlib STATIC ${WAMR_RUNTIME_LIB_SOURCE})
target_include_directories(vmlib PUBLIC
    ${WAMR_ROOT_DIR}/core/iwasm/include
    ${WAMR_ROOT_DIR}/core/shared/utils)

add_library(pluginos_wamr SHARED wasm_jni.cpp)
target_link_libraries(pluginos_wamr vmlib log)
