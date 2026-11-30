plugins {
    id("circolo.android.compose")
}

android {
    namespace = "io.github.lwb89dev.circolo.audio"
    resourcePrefix = "audio_"
}

dependencies {
    api(project(":core:design"))
    testImplementation(libs.androidx.test.ext.junit)
}
