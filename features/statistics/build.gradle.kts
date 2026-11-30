plugins {
    id("circolo.android.compose")
}

android {
    namespace = "io.github.lwb89dev.circolo.feature.statistics"
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:persistence"))
    implementation(project(":games:scopa:engine"))
    implementation(project(":games:scopa:ui"))
}
