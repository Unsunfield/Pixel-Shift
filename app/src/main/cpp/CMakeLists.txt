cmake_minimum_required(VERSION 3.22.1)

project("pixelshift")

add_library(
    pixelshift
    SHARED
    native-lib.cpp
)

find_library(
    log-lib
    log
)

target_link_libraries(
    pixelshift
    ${log-lib}
)
