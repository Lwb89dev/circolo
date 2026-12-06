plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.mahjong"
    resourcePrefix = "mahjong_"
    ndkVersion = "28.2.13676358"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
}

dependencies {
    api(project(":core:table"))
}
