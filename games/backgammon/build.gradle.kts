plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.backgammon"
    resourcePrefix = "backgammon_"
}

dependencies {
    api(project(":games:board"))
}
