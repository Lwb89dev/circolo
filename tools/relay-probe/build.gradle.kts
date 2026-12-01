// Tries public relays with the app's own code, to choose the defaults. It needs the network and publishes
// (ephemeral, encrypted, throwaway-key) events: it is never part of the build or of the tests.
plugins {
    id("circolo.kotlin.library")
    application
}

dependencies {
    implementation(project(":core:multiplayer"))
    implementation(project(":games:briscola:engine"))
    implementation(project(":games:poker:engine"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
}

application {
    mainClass.set("io.github.lwb89dev.circolo.relayprobe.ProbeKt")
}
