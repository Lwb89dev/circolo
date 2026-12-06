# Third-party components

The project's original code is under the MIT licence (see `LICENSE`). The materials listed here have their own licences.

## Included in the app

| Component | Licence |
|---|---|
| Kotlin standard library, kotlinx.coroutines, kotlinx.serialization (JetBrains) | Apache 2.0 |
| AndroidX: Compose, Material 3, Activity, Lifecycle, Navigation, Room, DataStore, Core, SplashScreen (Google) | Apache 2.0 |
| OkHttp and Okio (Square) | Apache 2.0 |
| Bouncy Castle (secp256k1 arithmetic, ChaCha20) | Bouncy Castle Licence, MIT-style (<https://www.bouncycastle.org/about/license/>) |
| Nostr code (BIP-340, NIP-19, NIP-44, NIP-46) adapted from Roadstr, © 2026 Roadstr contributors; the adapted files say so | MIT (`third-party-licenses/MIT-Roadstr.txt`) |
| EB Garamond — © 2017 The EB Garamond Project Authors | SIL OFL 1.1 (`third-party-licenses/OFL-EBGaramond.txt`) |
| Source Sans 3 — © 2010-2020 Adobe | SIL OFL 1.1 (`third-party-licenses/OFL-SourceSans3.txt`) |
| Napoletane card images (Luigi Pignalosa, 19th century), from Wikimedia Commons | Public domain according to Commons; the British Museum claims CC BY-NC-SA 4.0 on its own reproductions. See `docs/CARD_SOURCES.md` |
| Romagnole card images (Guglielmo Murari, 1889), from Wikimedia Commons | As for the Napoletane |
| Trevisane card images (Antonio Moro, Venice, 1847), from the British Museum's website | Public-domain work; the British Museum claims CC BY-NC-SA 4.0 on its own reproductions. See `docs/CARD_SOURCES.md` |
| Piacentine card images (Giovanni Capelli, about 1800; copy of the Bibliothèque nationale de France), from Wikimedia Commons | Public domain according to Commons; Gallica asks a fee for commercial reuse |
| Sicilian card images: scans by **Matsoftware**, from Wikimedia Commons (<https://commons.wikimedia.org/wiki/File:Carte_da_gioco_siciliane_-_denari.jpg> and linked files), cropped and converted to WebP. The maker of the pack scanned is not identified | **CC BY-SA 3.0** (<https://creativecommons.org/licenses/by-sa/3.0/>), on the scans |
| Bresciane card images by **ZZandro**, from Wikimedia Commons (<https://commons.wikimedia.org/wiki/File:02-Denari.svg> and linked files), converted to WebP | **CC BY-SA 4.0** (<https://creativecommons.org/licenses/by-sa/4.0/>) |
| Bergamo card images (Pietro Masenghini, 19th century), from Wikimedia Commons; the 4 of swords from a later printing scanned by Luigi Chiesa | Public domain according to Commons; the British Museum claims CC BY-NC-SA 4.0 on its own reproductions |
| French card images by Dmitry Fomin and Loren Osborn, from Wikimedia Commons | CC0 1.0 |
| Mahjong tile faces by [FluffyStuff](https://github.com/FluffyStuff/riichi-mahjong-tiles/tree/26e127ba2117f45cdce5ea0225748cc0cfad3169/Regular) and bonus tile faces by [Lilia Chen May Wither](https://github.com/DrCMWither/mahjong-tiles/tree/41d189b9577c66f48e089c74f5be95fda717a8e1/tiles-tmp), rasterised from SVG | [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) |
| Mahjong fan and shanten calculator by [Jeff Wang](https://github.com/summerinsects/mahjong-algorithm/tree/44a178af08bf11f82a8993fddbe2fe8876ddd8f3) | [MIT](games/mahjong/src/main/assets/licenses/mahjong-algorithm-MIT.txt), included in the APK |
| Mercante in Fiera illustrations from [Twemoji](https://github.com/jdecked/twemoji/tree/b6b55fef1e8636b540a6d016a4729ca8cdf2e60b), © Twitter, Inc. and other contributors, rasterised from SVG and set in Circolo's card frame | [CC BY 4.0](games/mercante/src/main/assets/licenses/Twemoji-CC-BY-4.0.txt), included in the APK |
| Card and chip sounds: "Casino Audio" by Kenney (<https://opengameart.org/content/54-casino-sound-effects-cards-dice-chips>), cut and re-encoded with `tools/audio/make_sounds.py`; the other sounds are synthesised by the same script | CC0 1.0 |

No Google Play Services, Firebase, advertising or telemetry components.

## Development and testing only (not shipped in the APK)

| Component | Licence |
|---|---|
| Gradle and Gradle Wrapper | Apache 2.0 |
| Android Gradle Plugin, KSP | Apache 2.0 |
| JUnit 4 | EPL 1.0 |
| Kotest property | Apache 2.0 |
| Robolectric | MIT |
| OkHttp MockWebServer and okhttp-tls | Apache 2.0 |
| Test vectors in `core/nostr`: BIP-340 (bitcoin/bips), NIP-44 (paulmillr/nip44), NIP-19, as collected by Roadstr | MIT and the licences of their sources |
| sharp (with precompiled libvips) | Apache 2.0 (libvips: LGPL 2.1+) |
