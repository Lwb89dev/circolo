plugins {
    id("circolo.android.library")
    id("circolo.serialization")
    id("circolo.room")
}

android {
    namespace = "io.github.lwb89dev.circolo.persistence"
}

dependencies {
    api(libs.kotlinx.coroutines.android)
    api(libs.kotlinx.serialization.json)
    api(libs.androidx.datastore.preferences)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
