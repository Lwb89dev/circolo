# Circolo 40

Traditional tabletop games for Android. Play offline without an account or ads. Poker and Mercante in Fiera use play chips.

Play Scopa, Briscola, Briscola chiamata (five players), Tressette, Sette e Mezzo, Scala Quaranta, Burraco, Italian poker, Texas Hold'em, Mahjong, Mercante in Fiera, Italian Checkers (Dama), Chess and Backgammon against the computer or with nearby friends over Bluetooth. The regional card games and poker also offer online tables over Nostr, an open network with no game server. [Table protocol](docs/protocol/card-game-protocol.md) · [Project site](https://lwb89dev.github.io/circolo/).

<p>
  <img src="docs/screenshots/home.jpg" width="200" alt="Home screen">
  <img src="docs/screenshots/table.jpg" width="200" alt="Two-player game of Scopa">
  <img src="docs/screenshots/pairs.jpg" width="200" alt="Scopa in pairs">
  <img src="docs/screenshots/tutorial.jpg" width="200" alt="Guided game">
</p>

## Status

The latest release is [**0.6.0**](https://github.com/Lwb89dev/circolo/releases/tag/v0.6.0). See [project status](docs/PROJECT_STATUS.md) for details.

| | |
|---|---|
| Playable | Scopa, Briscola, Briscola chiamata, Tressette, Sette e Mezzo, Scala Quaranta, Burraco, Italian poker, Texas Hold'em, Chinese and Romagnolo Mahjong, Mercante in Fiera, Italian Checkers (Dama), Chess, Backgammon |
| Opponents | 3 to 7 levels depending on the game (7 levels including Extreme for Poker, Checkers, Chess and Backgammon); card opponents cannot see your cards. In Briscola chiamata Master and Champion are not yet distinguishable from Expert ([benchmarks](docs/AI_BENCHMARKS.md)) |
| Decks & boards | Trevisane and Siciliane, approved; Napoletane, Piacentine, Romagnole, Bergamasche, Bresciane and French, awaiting approval; 7 procedurally rendered realistic boards (including American Walnut & Maple Endgrain) and 3D pieces for Checkers, Chess and Backgammon |
| Playing with others | Bluetooth in all fourteen games, verified with three phones on the eleven card/tile titles. Online tables for nine games over Nostr. Computers can fill empty seats |
| Guided games | nine interactive lessons, plus rule pages for Mahjong, Mercante in Fiera, Checkers, Chess and Backgammon |
| Distribution | signed APK for `app.circolo40.apk` on [GitHub](https://github.com/Lwb89dev/circolo/releases) and [Zapstore](https://zapstore.dev/apps/app.circolo40.apk) |

## What is there

- A deterministic engine, independent of Android, with replay and saving after every move.
- Rules written down with their sources ([`docs/rules/`](docs/rules/)) and checked by tests, also over hundreds or thousands of random games.
- Opponent levels measured with simulated games ([`docs/AI_BENCHMARKS.md`](docs/AI_BENCHMARKS.md)).
- Open-card practice games, advice, local statistics, data export and guided card games with face-up cards and exercises to try.
- Mahjong seats four players. Choose 16 hands under the Chinese competition rules or two dealer rotations under Ravenna's 200/400 rules. [Mahjong Competition Rules](https://www.mindmahjong.com/adobe/MCR2021.pdf) · [Ravennate 200/400](https://www.aimj.altervista.org/extraregolamenti/regolamentoravennate.pdf)
- In Mercante in Fiera, a digital auctioneer runs a table of three to eight players. The two decks share 40 illustrations. The auctioneer draws the prize cards from the figures held by players after the auction. [Dal Negro's rules](https://shop.dalnegro.com/blog/mercante-in-fiera-gioco-di-societa/)
- In Scopa, Briscola and Briscola chiamata a card is played by swiping it upwards, by tapping it twice, or with the button.
- At the table, whose turn it is and each seat's part (dealer, blinds, bank, partner) are lit and tagged; the screen stays awake during play, and folded Poker hands can be sped up.
- Regional and Poker card backs, plus animated deals, captures, melds and poker chips; optional sound and vibration.
- A collection of the 16 regional decks plus the French one, with records based on sources.
- Twenty-five languages: Italian and English, plus the other languages of the European Union (all but Maltese and Irish), Chinese, Japanese and Russian. **The 23 added translations are machine-made and no native speaker has read them yet**. New texts need translations in every supported language. Mahjong and Mercante in Fiera currently have Italian and English text, with English as the fallback for the other languages.
- Optional Nostr account: through a signer app such as Amber (NIP-55), a remote signer (bunker, NIP-46) or, if there is no other way, a private key kept encrypted by the Android Keystore. Signing in publishes nothing.
- For Bluetooth tables, pair each guest's phone with the host in Android settings. Guests select the host in the app and the host approves each request. Messages are encrypted and signed between the host and each guest. Guests can reconnect while the table is open. Mercante in Fiera's automatic trades with computer opponents are available in solo play.
- For online tables, the host shares an invitation link. An online table can be resumed after closing the app. **The host's phone deals and could see every card** in either mode.
- Internet access is used for remote Nostr signers and online tables. Android asks for nearby-device access when using Bluetooth and notification access for hosted tables. The host uses a foreground service and a wake lock while the table moves. The app has no telemetry, purchases or real-money play.
- A donation button in the settings opens a Lightning wallet on the author's address. It unlocks nothing.

## Building

You need JDK 17 or newer (21 is used) and the Android SDK with platform 37.0, pointed to by `ANDROID_HOME` or by `sdk.dir` in `local.properties`. The Mahjong calculator also uses Android NDK 28.2.13676358 and CMake 3.22.1 from the SDK Manager.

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
