# Architecture

## Modules

```
app                      navigation, dependencies, glue screens
core/cards      (JVM)    logical cards, compositions, manifests, compatibility
core/engine     (JVM)    rules as a state machine, match, dealer, invariants
core/ai         (JVM)    difficulty, budget, generic IS-MCTS and determinised Monte Carlo
core/design     (Andr.)  theme, fonts, tables, card, deck images (assets), animations
core/audio      (Andr.)  sounds and vibration (SoundPool, view haptics)
core/persistence(Andr.)  Room, DataStore, export
core/nostr      (JVM)    events, BIP-340, NIP-19/44/46, relay connections
core/account    (Andr.)  Nostr sign-in: signer app (NIP-55), bunker, key in the Keystore
core/multiplayer (JVM)   tables over Nostr: protocol, host, guest (no screens use it yet)
core/table      (Andr.)  shared table: game ViewModel, frame, hand, setup
games/<game>/engine (JVM) rules: scopa, briscola, chiamata, tressette, setteemezzo, scala40, burraco, poker
games/<game>/ai     (JVM) opponents
games/<game>/ui     (Andr.) table, game setup, rules (Scopa also the tutorial)
features/{home,onboarding,collection,statistics,settings}
tools/ai-benchmark (JVM) simulations without an interface
tools/poker-trainer (JVM) trains the level 7 poker strategies (development only)
tools/card-generator     Node: card assets (development only)
decks/                   manifests and images: single source, copied into the assets
build-logic/             Gradle convention plugins
```

Dependencies, one way only:

```
cards ← engine ← ai
          ↑       ↑
   <game>/engine ← <game>/ai ← <game>/ui ← app
                                    ↑
                 core/table ← design, persistence
```

The `(JVM)` modules do not depend on Android: engine, rules and AI can be ported to desktop.

Modules planned by the project that do not exist yet (`core/testing`, `multiplayer-lobby`, `profile`) will be created when they have content: there are no empty modules in the repository.

## Engine

- **Pure rules:** `apply(state, action) → Accepted(new state, events) | Rejected(code)`. Same input, same result.
- **Chance is an action:** the deal is `Deal(order of the cards)`. The order comes from a `DeckAuthority` (local: seed + own SplitMix64; tutorial and tests: hand-written deals; in the future: dealer host).
- **Match = log:** `Match` keeps the initial state and the actions; restoring applies them again through the same rules. An incompatible log is rejected (`ReplayException`), not guessed at.
- **Observation:** `observe(state, seat)` returns only what that seat may know. It is the AI's only input.
- **Invariants:** every physical card has an id; `zones(state)` lets us check that none is duplicated or disappears.
- The engine exposes codes, never text: translations live in the UI.
- Translations: every module keeps its texts in `values-<code>/strings.xml` for each of the 25 languages (lint fails when one is missing); the deck texts, which are data and not Android resources, are in `core/cards/src/main/resources/i18n/<code>.json`, keyed by the English text, and a test checks that every text exists in every language. The 23 languages added after English and Italian are machine translations that no native speaker has read yet. Wording rules used: no gendered past tenses for the person playing or for a seat (names can belong to anyone), card names written as "rank (suit)" where grammar would otherwise bend them, and the Italian names of the games kept in Latin scripts and written phonetically in Cyrillic, Greek, Japanese and Chinese.

## Persistence

| Table | Content |
|---|---|
| `matches` | game in progress: rule set, configuration, seed, deck, difficulty, time |
| `match_actions` | one row per action (append only) |
| `results` | finished games, with game-specific details in JSON |

- Every confirmed action is saved before being shown.
- There is at most one game in progress per title.
- Schema exported to `core/persistence/schemas/`; no destructive migration.
- Export and import in versioned JSON (`circolo-export`, version 1), with no identities or keys: the Nostr account is stored apart.
- Preferences live in DataStore.

## Interface

- Compose; navigation with typed routes; dependencies wired by hand in `AppContainer`.
- `core/table` runs the games of every title except Scopa (which still has its own ViewModel: to be migrated; both can follow a shared table). A game provides a `TableGame` (rules, saving, opponents, result) and its own screen; `app/GameCatalog.kt` lists them with one `GameEntry` each.
- `TableViewModel` (and `ScopaTableViewModel`) performs moves in a single coroutine at a time; the AI runs on `Dispatchers.Default`, is cancelled with the coroutine and has a time cap.
- Separate portrait and landscape layouts; cards are never cut or distorted.
- On screens with a smallest width over 600 dp everything, text included, is enlarged in proportion (up to a third), so tables fill the screen (`core/design/ScreenScale.kt`). Wide screens lay the home and the collection in two columns.
- Images loaded off the main thread, in a bounded LRU cache (80 MB at most).

## Languages

English is the default (`res/values`), Italian is in `res/values-it`. Game names and card terms (Scopa, settebello, pozzetto…) stay Italian. Deck manifests hold both languages (`{"en": …, "it": …}`).

## Animations

`core/design/CardMotion.kt`: every card on the table declares its place (`cardSlot(key, …, from, exit)`), departure and arrival points are anchors (`motionAnchor`). When a card reappears elsewhere, or disappears with a destination, a copy of it flies in a layer above the table (`CardMotionLayer`), while the real place stays empty. Games do not drive animations: they only declare where each card comes from and where it goes. With "reduce animations" there is no layer.

## Sounds

`core/design` defines the signals (`Cue`) and the `TableFeedback` interface; it knows nothing about audio. `core/audio` turns them into sounds (`res/raw`, generated by `tools/audio/make_sounds.py`) and vibration. Animations emit the signals when cards leave and land.

## Nostr account

`core/account` knows who is signed in and hands out a `NostrSigner` (`sign`, `encrypt`, `decrypt`), whatever the key is behind: nothing else in the app needs to know which of the three it is.

| Method | Where the private key is | What the app keeps |
|---|---|---|
| Signer app (NIP-55) | in the signer app | public key, signer package |
| Bunker (NIP-46) | in the remote signer | public key, its own client key (sealed), signer key and relays |
| Private key | on the device | the key, sealed with a Keystore AES-GCM key |

It all lives in one preference file, `nostr_account`, which the backup rules exclude. Signing in publishes no profile or note; a bunker login talks to the relays named in the link.

`core/nostr` is plain Kotlin. Its tests run against `InMemoryRelay` (test fixtures), which speaks the real NIP-01 frames, and one of them against a TLS WebSocket server on the same machine: no test touches a public relay. `tools/relay-probe` is the one thing that does, when run by hand: it is how the default relays were chosen.

## Tables over Nostr

`core/multiplayer` implements [`protocol/card-game-protocol.md`](protocol/card-game-protocol.md). `HostTable` owns the `Match` and applies every action through the same `GameRules` as a local game; `GuestTable` sends actions and receives the observation of its seat, with the events that led there. An `OnlineGame` (rules and three serialisers) is all a game has to provide. `core/nostr`'s `RelayPool` keeps the subscription on several relays.

`features/online` holds the app's side:

- `TableSessions` keeps the one table the app is at. It lives as long as the process, not as long as a screen, so the host can leave the waiting room to send the invite.
- A `TableSession` is a `SharedTable`: the game screens are the same as on one device, fed by it instead of running the match. `TableViewModel` and `ScopaTableViewModel` take it in place of their own `Match`; with it nothing is saved as a local game, no computer plays on the screen and there is no adviser.
- The screens of `core/table` and of the games draw from `view.seat`, not from seat 0; `LocalTableSeats` gives them the other players' names.
- `KeptTables` saves one table, sealed with a Keystore key, to take it up again after the app was closed.

`app/OnlineCatalog.kt` lists how each game is played with others; `app/Online.kt` and the navigation tie the pieces together. A `circolo40://join` link opens the app on the join field.

## Privacy and network

The manifest declares `INTERNET`, with clear-text traffic disabled and relays accepted only as `wss://`, and what a hosted table needs: `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` and `WAKE_LOCK`. Games against the computer are played entirely on the device. Nothing opens a connection until a Nostr account is used through a remote signer or a table is opened or joined.

`app/TableService.kt` runs only while this phone hosts a table. It holds a partial wake lock renewed at every move (lapsing after 15 minutes of silence), ends by itself when the table is closed, and ends if the app is swiped away from the recent apps; the table stays saved.

## Adding a game

1. `games/<game>/engine`: state, actions, observation, `GameRules`, tests (property-based too) and a document in `docs/rules/`.
2. `games/<game>/ai`: agents that receive only the observation; comparison in the benchmark.
3. `games/<game>/ui`: `TableGame`, a subclass of `TableViewModel`, screens and strings (each module has its own `resourcePrefix`).
4. `app`: a `GameEntry` in the catalogue. `core/*` normally does not need changes.

## Version choices

- `compileSdk`/`targetSdk` 37, `minSdk` 26.
- Compose BOM held at 2026.09.00: the next one needs platform 37.1.
- Room 2.8 (not 3.0): stable and known API; migration is confined to `core/persistence`.
- `applicationId` `app.circolo40.apk` (chosen by the owner on 2026-11-30). The code namespace stays `io.github.lwb89dev.circolo`: users do not see it.
