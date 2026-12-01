plugins {
    id("circolo.kotlin.library")
    // An in-memory relay and a stand-in remote signer, for the tests of every module that talks Nostr.
    `java-test-fixtures`
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.bouncycastle)
    implementation(libs.okhttp)

    testFixturesImplementation(libs.kotlinx.serialization.json)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
}
