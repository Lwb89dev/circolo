// Shared configuration lives in build-logic/ ("circolo.*" convention plugins).
tasks.register("engineTest") {
    group = "verification"
    description = "Runs the tests of the pure Kotlin modules (engine, rules, AI, Nostr, tables), without Android."
    dependsOn(
        ":core:cards:test",
        ":core:engine:test",
        ":core:ai:test",
        ":core:nostr:test",
        ":core:multiplayer:test",
        ":games:scopa:engine:test",
        ":games:scopa:ai:test",
        ":games:briscola:engine:test",
        ":games:briscola:ai:test",
        ":games:tressette:engine:test",
        ":games:tressette:ai:test",
        ":games:setteemezzo:engine:test",
        ":games:setteemezzo:ai:test",
        ":games:scala40:engine:test",
        ":games:scala40:ai:test",
        ":games:burraco:engine:test",
        ":games:burraco:ai:test",
        ":games:chiamata:engine:test",
        ":games:chiamata:ai:test",
        ":games:poker:engine:test",
        ":games:poker:ai:test",
    )
}
