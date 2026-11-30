plugins {
    id("circolo.android.compose")
}

android {
    namespace = "io.github.lwb89dev.circolo.feature.home"
}

dependencies {
    implementation(project(":core:design"))
    implementation(libs.androidx.core.ktx)
}
