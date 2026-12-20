plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.scacchi"
    resourcePrefix = "scacchi_"
}

dependencies {
    api(project(":games:board"))
}
