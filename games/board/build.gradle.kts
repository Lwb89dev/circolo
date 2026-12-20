plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.board"
    resourcePrefix = "board_"
}

dependencies {
    api(project(":core:table"))
}
