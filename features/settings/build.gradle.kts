plugins {
    id("circolo.android.compose")
}

android {
    namespace = "io.github.lwb89dev.circolo.feature.settings"
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:persistence"))
    implementation(libs.androidx.activity.compose)
}
