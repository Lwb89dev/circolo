plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.chiamata.ui"
    resourcePrefix = "chiamata_"
}

dependencies {
    api(project(":games:chiamata:ai"))
    api(project(":core:table"))
    implementation(libs.androidx.activity.compose)

    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.kotlinx.coroutines.test)
}
