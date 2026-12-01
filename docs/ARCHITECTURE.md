# Architettura

## Moduli

```
app                      navigazione, dipendenze, schermate di raccordo
core/cards      (JVM)    carte logiche, composizioni, manifest, compatibilità
core/engine     (JVM)    regole come macchina a stati, partita, mazziere, invarianti
core/ai         (JVM)    difficoltà, budget, IS-MCTS e Monte Carlo determinizzato generici
core/design     (And.)   tema, font, tavoli, carta, immagini dei mazzi (asset), animazioni
core/audio      (And.)   suoni e vibrazione (SoundPool, riscontro tattile della vista)
core/persistence(And.)   Room, DataStore, esportazione
core/table      (And.)   tavolo comune: ViewModel di partita, cornice, mano, impostazioni
games/<gioco>/engine (JVM) regole: scopa, briscola, tressette, setteemezzo, scala40, burraco, poker
games/<gioco>/ai     (JVM) avversari
games/<gioco>/ui     (And.) tavolo, impostazioni di partita, regole (la Scopa anche il tutorial)
features/{home,onboarding,collection,statistics,settings}
tools/ai-benchmark (JVM) simulazioni senza interfaccia
tools/poker-trainer (JVM) addestra le strategie del livello 7 del poker (solo in sviluppo)
tools/card-generator     Node: asset delle carte (solo in sviluppo)
decks/                   manifest e immagini: unica fonte, copiata negli asset
build-logic/             convention plugin Gradle
```

Dipendenze, in una direzione sola:

```
cards ← engine ← ai
          ↑       ↑
   <gioco>/engine ← <gioco>/ai ← <gioco>/ui ← app
                                    ↑
                 core/table ← design, persistence
```

I moduli `(JVM)` non dipendono da Android: il motore, le regole e l'IA si possono portare su desktop.

I moduli previsti dal progetto e non ancora esistenti (`core/nostr`, `core/multiplayer`, `core/testing`, `multiplayer-lobby`, `profile`) verranno creati quando avranno un contenuto: nel repository non ci sono moduli vuoti.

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
- `core/table` conduce le partite di tutti i giochi tranne la Scopa (che ha ancora il proprio ViewModel: da migrare). Un gioco fornisce un `TableGame` (regole, salvataggio, avversari, esito) e la propria schermata; `app/GameCatalog.kt` li elenca con un `GameEntry` ciascuno.
- `TableViewModel` (e `ScopaTableViewModel`) esegue le mosse in una sola coroutine alla volta; l'IA gira su `Dispatchers.Default`, si annulla con la coroutine e ha un tetto di tempo.
- Disposizione verticale e orizzontale distinte; le carte non sono mai tagliate né deformate.
- Immagini caricate fuori dal thread principale, in una cache LRU limitata (al massimo 80 MB).

## Animazioni

`core/design/CardMotion.kt`: ogni carta al tavolo dichiara il proprio posto (`cardSlot(chiave, …, from, exit)`), i punti di partenza e arrivo sono ancore (`motionAnchor`). Quando una carta ricompare altrove, o sparisce con una destinazione, ne vola una copia in un livello sopra il tavolo (`CardMotionLayer`), e nel frattempo il posto vero resta vuoto. I giochi non pilotano le animazioni: dichiarano solo da dove arriva e dove va ogni carta. Con «riduci animazioni» il livello non c'è.

## Suoni

`core/design` definisce i segnali (`Cue`) e l'interfaccia `TableFeedback`; non sa nulla di audio. `core/audio` li trasforma in suoni (`res/raw`, generati da `tools/audio/make_sounds.py`) e vibrazione. Le animazioni emettono i segnali quando le carte partono e si posano.

## Privacy e rete

Il manifest Android **non dichiara il permesso `INTERNET`**. L'unico permesso presente nell'APK è quello interno di AndroidX per i ricevitori non esportati.

## Aggiungere un gioco

1. `games/<gioco>/engine`: stato, azioni, osservazione, `GameRules`, test (anche property-based) e documento in `docs/rules/`.
2. `games/<gioco>/ai`: agenti che ricevono solo l'osservazione; confronto nel benchmark.
3. `games/<gioco>/ui`: `TableGame`, sottoclasse di `TableViewModel`, schermate e testi (ogni modulo ha il suo `resourcePrefix`).
4. `app`: un `GameEntry` nel catalogo. `core/*` di norma non va modificato.

## Scelte di versione

- `compileSdk`/`targetSdk` 37, `minSdk` 26.
- Compose BOM fermo a 2026.09.00: il successivo richiede la piattaforma 37.1.
- Room 2.8 (non 3.0): API stabile e nota; la migrazione è confinata a `core/persistence`.
- `applicationId` `app.circolo40.apk` (scelto dal titolare il 2026-11-30). Il namespace del codice resta `io.github.lwb89dev.circolo`: non è visibile agli utenti.
