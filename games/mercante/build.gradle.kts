plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.mercante"
    resourcePrefix = "mercante_"
}

dependencies {
    api(project(":core:table"))
}
