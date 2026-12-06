cmake_minimum_required(VERSION 3.22.1)
project(circolo_mahjong LANGUAGES CXX)

add_library(circolo_mahjong SHARED
    NativeMahjong.cpp
    mahjong-algorithm/fan_calculator.cpp
    mahjong-algorithm/shanten.cpp
)
target_compile_features(circolo_mahjong PRIVATE cxx_std_17)
