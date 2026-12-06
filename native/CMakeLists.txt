cmake_minimum_required(VERSION 3.22.1)
project(swe C)

# Swiss Ephemeris (AGPL-3.0, (c) Astrodienst AG) + our JNI bridge -> libswe.so
add_library(swe SHARED
    swe_jni.c
    swisseph/swedate.c
    swisseph/swehouse.c
    swisseph/swejpl.c
    swisseph/swemmoon.c
    swisseph/swemplan.c
    swisseph/sweph.c
    swisseph/swephlib.c
    swisseph/swecl.c
    swisseph/swehel.c
)

target_include_directories(swe PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
target_compile_options(swe PRIVATE -O2 -w -fvisibility=hidden)
# -fvisibility=hidden: only JNIEXPORT entry points are exported, keeping the .so small.

find_library(m-lib m)
if(ANDROID)
    target_link_libraries(swe m)
    target_link_options(swe PRIVATE "-Wl,--gc-sections" "-Wl,-z,max-page-size=16384")
else()
    find_package(JNI REQUIRED)
    target_include_directories(swe PRIVATE ${JNI_INCLUDE_DIRS})
    target_link_libraries(swe m)
endif()
