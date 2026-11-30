plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.scala40.ui"
    resourcePrefix = "scala_"
}

dependencies {
    api(project(":games:scala40:ai"))
    api(project(":core:table"))
    implementation(libs.androidx.activity.compose)

    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.kotlinx.coroutines.test)
}
