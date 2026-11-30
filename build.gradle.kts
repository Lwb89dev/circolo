// La configurazione condivisa vive in build-logic/ (convention plugin "circolo.*").
tasks.register("engineTest") {
    group = "verification"
    description = "Esegue i test dei moduli Kotlin puri (motore, regole, IA), senza Android."
    dependsOn(
        ":core:cards:test",
        ":core:engine:test",
        ":core:ai:test",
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
        ":games:poker:engine:test",
        ":games:poker:ai:test",
    )
}
