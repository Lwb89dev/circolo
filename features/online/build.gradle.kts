// Playing with other people over Nostr: the table sessions of the app and their screens.
plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.feature.online"
    resourcePrefix = "online_"
}

dependencies {
    api(project(":core:multiplayer"))
    api(project(":core:table"))
    implementation(project(":core:design"))
    implementation(libs.androidx.activity.compose)

    testImplementation(testFixtures(project(":core:nostr")))
    testImplementation(project(":games:briscola:ai"))
    testImplementation(libs.kotlinx.coroutines.test)
}
