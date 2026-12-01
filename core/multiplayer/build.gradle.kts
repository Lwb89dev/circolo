// Tables played over Nostr: protocol, host and guest. See docs/protocol/card-game-protocol.md.
plugins {
    id("circolo.kotlin.library")
}

dependencies {
    api(project(":core:engine"))
    api(project(":core:nostr"))
    api(libs.kotlinx.serialization.json)

    testImplementation(testFixtures(project(":core:nostr")))
    // The protocol knows no game; these are what it is tried on.
    testImplementation(project(":games:briscola:engine"))
    testImplementation(project(":games:burraco:engine"))
    testImplementation(project(":games:poker:engine"))
    testImplementation(project(":games:scala40:engine"))
    testImplementation(project(":games:scopa:engine"))
    testImplementation(project(":games:setteemezzo:engine"))
    testImplementation(project(":games:tressette:engine"))
}
