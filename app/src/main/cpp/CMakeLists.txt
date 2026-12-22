cmake_minimum_required(VERSION 3.22.1)
project(mousegrab C)
# Executável com nome de biblioteca, para o Android instalá-lo junto com o app
add_executable(mousegrab mousegrab.c)
set_target_properties(mousegrab PROPERTIES PREFIX "lib" SUFFIX ".so"
    RUNTIME_OUTPUT_DIRECTORY "${CMAKE_LIBRARY_OUTPUT_DIRECTORY}")
