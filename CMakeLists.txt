cmake_minimum_required(VERSION 3.22.1)
project("tmm_mediainfo")

add_library(tmm_mediainfo SHARED ffprobe_jni.cpp)

find_library(log-lib log)
target_link_libraries(tmm_mediainfo ${log-lib})
