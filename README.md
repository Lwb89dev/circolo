# Circolo 40

Giochi di carte della tradizione italiana per Android: nativi, offline, senza account, senza pubblicità e senza denaro in gioco (nel poker si punta solo con fiches finte). Nome provvisorio.

*A native, offline-first Android app for traditional Italian card games: Scopa, Briscola, Tressette, Sette e Mezzo, Scala Quaranta, Burraco, Italian poker and Texas Hold'em (play chips only), against the computer. Nostr multiplayer is planned. Site: <https://lwb89dev.github.io/circolo/>.*

<p>
  <img src="docs/screenshots/home.jpg" width="200" alt="Schermata iniziale">
  <img src="docs/screenshots/tavolo.jpg" width="200" alt="Partita di Scopa in due">
  <img src="docs/screenshots/a-coppie.jpg" width="200" alt="Scopa a coppie">
  <img src="docs/screenshots/tutorial.jpg" width="200" alt="Partita guidata">
</p>

## Stato

In sviluppo. **Non è una versione da distribuire.** Il quadro completo, comprese le cose che mancano, è in [`docs/PROJECT_STATUS.md`](docs/PROJECT_STATUS.md).

| | |
|---|---|
| Giocabili | Scopa, Briscola, Tressette, Sette e Mezzo, Scala Quaranta, Burraco, poker all'italiana, Texas Hold'em |
| Avversari | da 3 a 7 livelli secondo il gioco; non vedono le tue carte |
| Mazzi con immagini | Napoletane, Piacentine, Romagnole, Bresciane, Francesi — in attesa di approvazione |
| Multiplayer, tutorial dei giochi diversi dalla Scopa | non ancora |

## Cosa c'è

- Motore deterministico e indipendente da Android, con replay e salvataggio dopo ogni mossa.
- Regole scritte con le fonti ([`docs/rules/`](docs/rules/)) e provate con test, anche su centinaia o migliaia di partite casuali.
- Livelli degli avversari misurati con partite simulate ([`docs/AI_BENCHMARKS.md`](docs/AI_BENCHMARKS.md)).
- Partita a carte scoperte, consigli, statistiche locali, esportazione dei dati; partita guidata per la Scopa.
- Collezione dei 16 mazzi regionali più il francese, con schede basate su fonti.
- Italiano e inglese.
- Nessun permesso Internet; nessun denaro, acquisto o premio. Le fiches del poker sono finte e non si comprano.

## Compilare

Servono JDK 17 o più recente (usato: 21) e l'Android SDK con la piattaforma 37.0, indicato da `ANDROID_HOME` o da `sdk.dir` in `local.properties`.

```bash
./gradlew :app:assembleDebug      # APK in app/build/outputs/apk/debug/
./gradlew :app:assembleRelease    # APK non firmato, ottimizzato con R8
```

## Verificare

```bash
./gradlew test testDebugUnitTest        # tutti i test (anche UI, con Robolectric)
./gradlew engineTest                    # solo motore, regole e IA
./gradlew :app:lintDebug
./gradlew :tools:ai-benchmark:run --args="--game=briscola --games=1000 --pairs=2:1,3:2,4:3,5:4"
```

## Asset delle carte

Si rigenerano solo in sviluppo, con Node 22+; l'app non contiene JavaScript.

```bash
cd tools/card-generator
npm install
npm run generate -- --deck=napoletane   # --card=coins_7 per una sola carta
npm run validate
npm run sheets -- --deck=napoletane     # tavole in docs/art/
```

## Documentazione

[Architettura](docs/ARCHITECTURE.md) · [Stato](docs/PROJECT_STATUS.md) · [Roadmap](docs/ROADMAP.md) · [Fonti delle carte](docs/CARD_SOURCES.md) · [Compatibilità](docs/CARD_COMPATIBILITY.md) · [Direzione artistica](docs/ART_DIRECTION.md) · [IA](docs/AI_DESIGN.md) · [Benchmark IA](docs/AI_BENCHMARKS.md) · [Test](docs/TEST_REPORT.md) · [Minacce](docs/THREAT_MODEL.md) · [Protocollo](docs/PROTOCOL.md)

## Licenze

Codice: MIT. Font, immagini delle carte e librerie hanno le proprie condizioni: [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). Sui diritti delle immagini storiche c'è un punto aperto, spiegato in [`docs/CARD_SOURCES.md`](docs/CARD_SOURCES.md).
