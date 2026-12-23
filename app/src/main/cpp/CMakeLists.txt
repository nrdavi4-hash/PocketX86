cmake_minimum_required(VERSION 3.22.1)
project(pocketx86 CXX)
set(CMAKE_CXX_STANDARD 17)
add_library(pocketx86 SHARED native.cpp)
