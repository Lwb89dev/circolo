plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.scopa.ui"
}

dependencies {
    api(project(":games:scopa:ai"))
    api(project(":core:design"))
    // The shared-table contract, so that Scopa can be played with other people too.
    api(project(":core:table"))
    api(project(":core:persistence"))
    api(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.kotlinx.coroutines.test)
}
