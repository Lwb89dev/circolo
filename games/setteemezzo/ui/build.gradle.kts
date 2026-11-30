plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.setteemezzo.ui"
    resourcePrefix = "sette_"
}

dependencies {
    api(project(":games:setteemezzo:ai"))
    api(project(":core:table"))
    implementation(libs.androidx.activity.compose)

    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.kotlinx.coroutines.test)
}
