plugins {
    id("circolo.android.compose")
}

android {
    namespace = "io.github.lwb89dev.circolo.feature.onboarding"
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":features:home"))
}
