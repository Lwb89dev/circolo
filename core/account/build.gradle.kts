plugins {
    id("circolo.android.library")
}

android {
    namespace = "io.github.lwb89dev.circolo.account"
}

dependencies {
    api(project(":core:nostr"))
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(testFixtures(project(":core:nostr")))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
