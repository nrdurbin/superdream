cmake_minimum_required(VERSION 3.22)
project(lantern C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

if(NOT DEFINED MGBA_ROOT OR NOT DEFINED MGBA_BUILD)
    message(FATAL_ERROR "MGBA_ROOT and MGBA_BUILD must point at the prepared mGBA tree")
endif()

add_library(lantern SHARED
    jni_bridge.c
    game_host.c
    markers.c
    crash_handler.c
    dialogue.c
)

target_include_directories(lantern PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../ios/Platform/Core
    ${MGBA_ROOT}/include
    ${MGBA_ROOT}/src
    ${MGBA_BUILD}/include
)

find_library(log-lib log)
find_library(android-lib android)

add_library(mgba STATIC IMPORTED)
set_target_properties(mgba PROPERTIES IMPORTED_LOCATION ${MGBA_BUILD}/libmgba.a)

get_filename_component(BLIP_DIR "${BLIP_LIB}" DIRECTORY)

# Link by soname so the APK records libblip_buf.so, not a build-machine path.
target_link_libraries(lantern
    mgba
    ${log-lib}
    ${android-lib}
    m
)
target_link_options(lantern PRIVATE
    "-L${BLIP_DIR}"
    "-lblip_buf"
    "-Wl,-z,max-page-size=16384"
    "-Wl,-z,common-page-size=16384"
)
