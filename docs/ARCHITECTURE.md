# Architettura

## Moduli

```
app                      navigazione, dipendenze, schermate di raccordo
core/cards      (JVM)    carte logiche, composizioni, manifest, compatibilità
core/engine     (JVM)    regole come macchina a stati, partita, mazziere, invarianti
core/ai         (JVM)    difficoltà, budget, IS-MCTS generico
core/design     (And.)   tema, font, tavoli, carta, immagini dei mazzi (asset)
core/persistence(And.)   Room, DataStore, esportazione
games/scopa/engine (JVM) regole della Scopa
games/scopa/ai     (JVM) cinque avversari
games/scopa/ui     (And.) tavolo, tutorial, impostazioni di partita
features/{home,onboarding,collection,statistics,settings}
tools/ai-benchmark (JVM) simulazioni senza interfaccia
tools/card-generator     Node: asset delle carte (solo in sviluppo)
decks/                   manifest e immagini: unica fonte, copiata negli asset
build-logic/             convention plugin Gradle
```

Dipendenze, in una direzione sola:

```
cards ← engine ← ai
          ↑       ↑
     scopa/engine ← scopa/ai ← scopa/ui ← app
                                  ↑
                       design, persistence
```

I moduli `(JVM)` non dipendono da Android: il motore, le regole e l'IA si possono portare su desktop.

I moduli previsti dal progetto e non ancora esistenti (`core/audio`, `core/nostr`, `core/multiplayer`, `core/testing`, gli altri giochi, `multiplayer-lobby`, `profile`) verranno creati quando avranno un contenuto: nel repository non ci sono moduli vuoti.

## Motore

- **Regole pure:** `apply(stato, azione) → Accettata(nuovo stato, eventi) | Rifiutata(codice)`. Stesso ingresso, stesso risultato.
- **Il caso è un'azione:** la distribuzione è `Deal(ordine delle carte)`. L'ordine arriva da un `DeckAuthority` (locale: seme + SplitMix64 proprio; tutorial e test: smazzate scritte a mano; in futuro: host mazziere).
- **Partita = registro:** `Match` tiene stato iniziale e azioni; il ripristino le riapplica passando dalle stesse regole. Un registro incompatibile viene rifiutato (`ReplayException`), non interpretato a caso.
- **Osservazione:** `observe(stato, posto)` restituisce solo ciò che quel posto può sapere. È l'unico ingresso dell'IA.
- **Invarianti:** ogni carta fisica ha un id; `zones(stato)` permette di verificare che nessuna si duplichi o sparisca.
- Il motore espone codici, mai testi: le traduzioni stanno nella UI.

## Persistenza

| Tabella | Contenuto |
|---|---|
| `matches` | partita in sospeso: regolamento, configurazione, seme, mazzo, difficoltà, tempo |
| `match_actions` | una riga per azione (solo aggiunte) |
| `results` | partite concluse, con i dettagli specifici del gioco in JSON |

- Ogni azione confermata è salvata prima di essere mostrata.
- C'è al massimo una partita in sospeso per gioco.
- Schema esportato in `core/persistence/schemas/`; nessuna migrazione distruttiva.
- Esportazione e importazione in JSON versionato (`circolo-export`, versione 1), senza identità né chiavi.
- Le preferenze stanno in DataStore.

## Interfaccia

- Compose; navigazione con rotte tipizzate; dipendenze costruite a mano in `AppContainer`.
- `ScopaTableViewModel` esegue le mosse in una sola coroutine alla volta; l'IA gira su `Dispatchers.Default`, si annulla con la coroutine e ha un tetto di tempo.
- Disposizione verticale e orizzontale distinte; le carte non sono mai tagliate né deformate.
- Immagini caricate fuori dal thread principale, in una cache LRU limitata (al massimo 80 MB).

## Privacy e rete

Il manifest Android **non dichiara il permesso `INTERNET`**. L'unico permesso presente nell'APK è quello interno di AndroidX per i ricevitori non esportati.

## Aggiungere un gioco

1. `games/<gioco>/engine`: stato, azioni, osservazione, `GameRules`, test (anche property-based) e documento in `docs/rules/`.
2. `games/<gioco>/ai`: agenti che ricevono solo l'osservazione; confronto nel benchmark.
3. `games/<gioco>/ui`: tavolo e tutorial specifici.
4. `app`: rotte e scheda in home. `core/*` non va modificato.

## Scelte di versione

- `compileSdk`/`targetSdk` 37, `minSdk` 26.
- Compose BOM fermo a 2026.09.00: il successivo richiede la piattaforma 37.1.
- Room 2.8 (non 3.0): API stabile e nota; la migrazione è confinata a `core/persistence`.
- `applicationId` `app.circolo40.apk` (scelto dal titolare il 2026-11-30). Il namespace del codice resta `io.github.lwb89dev.circolo`: non è visibile agli utenti.
