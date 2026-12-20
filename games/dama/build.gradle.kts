plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.dama"
    resourcePrefix = "dama_"
}

dependencies {
    api(project(":games:board"))
}
