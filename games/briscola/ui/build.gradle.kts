plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.briscola.ui"
    resourcePrefix = "briscola_"
}

dependencies {
    api(project(":games:briscola:ai"))
    api(project(":core:table"))
    implementation(libs.androidx.activity.compose)

    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.kotlinx.coroutines.test)
}
