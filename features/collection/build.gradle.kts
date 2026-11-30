plugins {
    id("circolo.android.compose")
}

android {
    namespace = "io.github.lwb89dev.circolo.feature.collection"
}

dependencies {
    implementation(project(":core:design"))
}
