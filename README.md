# Circolo 40

Traditional Italian card games for Android: native, playable offline without any account, no ads and no money at stake (poker is played with play chips only). Working title.

Scopa, Briscola, Briscola chiamata (five players), Tressette, Sette e Mezzo, Scala Quaranta, Burraco, Italian poker and Texas Hold'em, against the computer. The other eight games can also be played with people you know over Nostr, an open network with no game server ([protocol](docs/protocol/card-game-protocol.md)). Site: <https://lwb89dev.github.io/circolo/>.

<p>
  <img src="docs/screenshots/home.jpg" width="200" alt="Home screen">
  <img src="docs/screenshots/table.jpg" width="200" alt="Two-player game of Scopa">
  <img src="docs/screenshots/pairs.jpg" width="200" alt="Scopa in pairs">
  <img src="docs/screenshots/tutorial.jpg" width="200" alt="Guided game">
</p>

## Status

Latest release: [**0.3.0**](https://github.com/Lwb89dev/circolo/releases/tag/v0.3.0) (the first one was [0.1.0](https://github.com/Lwb89dev/circolo/releases/tag/v0.1.0)). The full picture, including known limits, is in [`docs/PROJECT_STATUS.md`](docs/PROJECT_STATUS.md).

| | |
|---|---|
| Playable | Scopa, Briscola, Briscola chiamata, Tressette, Sette e Mezzo, Scala Quaranta, Burraco, Italian poker, Texas Hold'em |
| Opponents | 3 to 7 levels depending on the game; they cannot see your cards. In Briscola chiamata Master and Champion are not yet distinguishable from Expert ([benchmarks](docs/AI_BENCHMARKS.md)) |
| Decks with artwork | Trevisane and Siciliane, approved; Napoletane, Piacentine, Romagnole, Bergamasche, Bresciane and French, awaiting approval |
| Playing with others | over Nostr in eight games, with the computer in empty seats; Scopa is local-only; not yet tried between two phones on mobile networks |
| Guided games | one for each of the nine games |
| Distribution | signed APK on GitHub releases and on Zapstore (`app.circolo40.apk`, version code 3) |

## What is there

- A deterministic engine, independent of Android, with replay and saving after every move.
- Rules written down with their sources ([`docs/rules/`](docs/rules/)) and checked by tests, also over hundreds or thousands of random games.
- Opponent levels measured with simulated games ([`docs/AI_BENCHMARKS.md`](docs/AI_BENCHMARKS.md)).
- Open-card practice games, advice, local statistics, data export; a guided game for every game, with the cards face up and exercises to try.
- In Scopa, Briscola and Briscola chiamata a card is played by swiping it upwards, by tapping it twice, or with the button.
- At the table, whose turn it is and each seat's part (dealer, blinds, bank, partner) are lit and tagged; the screen stays awake during play, and folded Poker hands can be sped up.
- Regional and Poker card backs, plus animated deals, captures, melds and poker chips; optional sound and vibration.
- A collection of the 16 regional decks plus the French one, with records based on sources.
- Twenty-five languages: Italian and English, plus the other languages of the European Union (all but Maltese and Irish), Chinese, Japanese and Russian. **The 23 added translations are machine-made and no native speaker has read them yet**; every new text has to be added in all of them.
- Optional Nostr account: through a signer app such as Amber (NIP-55), a remote signer (bunker, NIP-46) or, if there is no other way, a private key kept encrypted by the Android Keystore. Signing in publishes nothing.
- Tables with others: one phone opens the table and sends an invite link, the others join; the computer takes the empty seats, stands in for whoever drops out, and a closed app can take its table up again. **The phone that opens the table deals and could see every card**: it is a game among people who trust each other.
- Internet access is used only for a Nostr account signed in through a remote signer and for tables with others. Whoever opens a table also needs it to stay reachable while using other apps: a foreground service with a visible notification (which Android asks permission to show) and a wake lock while the table moves. No other permission, no telemetry, no money, purchases or prizes. Poker chips are play chips and cannot be bought.
- A donation button in the settings opens a Lightning wallet on the author's address. It unlocks nothing.

## Building

You need JDK 17 or newer (21 is used) and the Android SDK with platform 37.0, pointed to by `ANDROID_HOME` or by `sdk.dir` in `local.properties`.

```bash
./gradlew :app:assembleDebug      # APK in app/build/outputs/apk/debug/
./gradlew :app:assembleRelease    # signed APK when local release signing is configured
./gradlew :app:bundleRelease      # signed Android App Bundle with the same local key
```

See [`docs/RELEASING.md`](docs/RELEASING.md) to configure the private release keystore.

## Checking

```bash
./gradlew test testDebugUnitTest        # all tests (UI too, with Robolectric)
./gradlew engineTest                    # pure Kotlin modules: engine, rules, AI, Nostr, tables
./gradlew :app:lintDebug
./gradlew :tools:ai-benchmark:run --args="--game=briscola --games=1000 --pairs=2:1,3:2,4:3,5:4"
./gradlew :tools:relay-probe:run --args="game"   # needs the network: publishes throwaway events on public relays
```

## Card assets

Regenerated only during development, with Node 22+; the app contains no JavaScript.

```bash
cd tools/card-generator
npm install
npm run generate -- --deck=napoletane   # --card=coins_7 for a single card
npm run validate
npm run sheets -- --deck=napoletane     # contact sheets in docs/art/
```

## Documentation

[Architecture](docs/ARCHITECTURE.md) · [Status](docs/PROJECT_STATUS.md) · [Roadmap](docs/ROADMAP.md) · [Card sources](docs/CARD_SOURCES.md) · [Compatibility](docs/CARD_COMPATIBILITY.md) · [Art direction](docs/ART_DIRECTION.md) · [AI](docs/AI_DESIGN.md) · [AI benchmarks](docs/AI_BENCHMARKS.md) · [Tests](docs/TEST_REPORT.md) · [Threat model](docs/THREAT_MODEL.md) · [Protocol](docs/PROTOCOL.md)

## Licences

Code: MIT. Fonts, card images and libraries have their own terms: [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). There is an open point about the rights to the historical images, explained in [`docs/CARD_SOURCES.md`](docs/CARD_SOURCES.md).
