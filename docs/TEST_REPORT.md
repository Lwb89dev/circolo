# Test report

Run of 2026-12-01 (`test lintDebug`, debug and release assembly).

**265 automated tests, 0 failed, 0 skipped** (added: Nostr cryptography and sign-in, the table protocol, hostile actions against every game, the account screen and the donation button). Lint: 0 errors, 30 warnings (23 on plurals; two haptic constants that exist only from API 30, four Compose conventions, an outdated Compose BOM).

| Game or module | Engine | AI | UI | What they cover |
|---|---:|---:|---:|---|
| Scopa | 23 | 5 | 12 | captures, scopa, deal, scoring, property test, tutorial, ViewModel, layout |
| Briscola | 11 | 3 | 6 | tricks, scoring, 2 and 4 players, levels, ViewModel |
| Tressette | 9 | 3 | 2 | following suit, declarations, scoring, ViewModel |
| Sette e Mezzo | 7 | 3 | 3 | matta, bust, royal, banker, ViewModel |
| Scala Quaranta | 14 | 2 | 4 | melds, opening, discard pile, joker, forbidden discards, void hand, ViewModel |
| Burraco | 22 | 3 | 4 | melds and wilds (examples from the F.I.Bur. code), burraco, pozzetto, going out, stock, stalemate, ViewModel |
| Poker (Texas and Italian) | 20 | 5 | 4 | evaluators, side pots, opening and draw, levels, coverage of the trained strategy, ViewModel |
| core (cards, engine, design, persistence) | 18 | | | manifests, shuffling, contrasts, saves |
| core/audio | | | 3 | sound effects |
| features/statistics | | | 3 | aggregations |
| core/table | | | 3 | drop point when dragging |
| core/nostr | 23 | | | BIP-340, NIP-19 and NIP-44 vectors, events, bunker login and signing, relay transport over TLS |
| core/account | | | 5 | the three sign-ins, what ends up on disk, sign-out (stand-ins for Amber, the bunker and the Keystore) |
| core/multiplayer | 30 | | | protocol vectors, seats and refusals, hostile messages and actions, lossy relays, every game through a table |
| app | | | 15 | every game opens and a move is played; path welcome → collection → game; dragging on the table; level of a game in progress; settings: deck, account screen, donation |

Property tests play random games checking at every move that no card is duplicated or disappears, that nothing gets stuck and that the serialised log replays identically. The benchmarks (tens of thousands of games) never produced illegal moves.

The card generator has its own check (`npm run validate`): 538 files checked.

APK: unsigned release 26.3 MB, debug 43.1 MB; about 4 MB are the poker strategies.

## Emulator checks (Scopa, earlier phase)

Android 14, 1080 × 2400, temporary emulator. Checked by hand with screenshots: onboarding, home, game setup, table with two and in pairs, advice, capture, resume after the process was closed, landscape, tutorial, collection and deck record, table settings, card labels. On the **release** build (R8, signed with a test key): deal, advice, capture, forced stop and resume, no crashes.

### Measured performance (release, x86_64 emulator on a Ryzen 9)

| Measure | Value |
|---|---|
| Cold start (7 runs) | 402–438 ms |
| Memory at the table (PSS) | about 44 MB |
| CPU with the table idle, 10 s | 0 ticks |
| Release / debug APK (then, with a single deck) | 8.5 MB / 21.5 MB |

**These are not cheap-phone measurements** and there is no frames-per-second measurement yet.

## Emulator checks of poker (2026-12-01)

Android 14, 1080 × 2340, temporary x86_64 emulator.

- **Debug** build, checked on screen: home, setup, Texas table (betting, flop, showdown), opening and draw in the Italian game, landscape.
- **Release** build (R8, signed with a test key): Texas and Italian poker heads-up, level 7. The trained strategies **do load** (checked with a temporary print, then removed: without it level 7 would fall back to level 6 play without saying so). After a forced stop, Texas resumes with the same cards and the same pot.

| Measure (a single reading each) | Value |
|---|---|
| Loading the strategy, Texas 100 bb | 255 ms |
| Loading the strategy, Italian 100 antes | 216 ms |
| Java heap at the table, before and after the Italian strategy | about 6 → 31 MB |
| Total memory at the table (PSS), before and after | about 99 → 125 MB |

## Emulator checks of the Nostr account and the donation (2026-12-01)

- Sign-in with a throwaway private key, on the debug and on the optimised (R8) build: with the real Android Keystore the file holds only the sealed key; the account survives a restart; sign-out empties the file.
- The donation button on a phone with no Lightning wallet shows the address and offers to copy it.
- The account screen with no signer app installed.

## Defects found with these checks and fixed

- Cards on the table could **disappear** when the table shrank (the flow container dropped the last row).
- In landscape the table had zero height.
- Right after confirming, the interface still said "your turn" while it was saving.
- Reading the list of decks depended on an `AssetManager` detail.
- An unreadable saved game could not be deleted.
- Poker: the "Advice" button was squashed into a thin column that inflated the rows.
- Poker: the dealer button moved to the next player while the cards were still being looked at.
- Poker: with a split pot the amount won was not shown.
- Poker: the home screen called games in progress at levels 6 and 7 "Champion".
- The keyboard covered the field being typed in: pages now make room for it.
- Over a real socket, messages sent just before closing (table closed, sign-out) were thrown away.
- A guest would have refused the host of a table opened more than 15 minutes earlier, and waited for ever.

## Not verified

- Sounds and vibration not heard on a phone; animation smoothness not measured on a device (the test emulator draws in software).
- Briscola, Tressette, Sette e Mezzo, Scala Quaranta and Burraco played by hand on an emulator or device: the screens checked come from Robolectric tests.
- Poker: no whole game played by hand; only a few hands seen at the table, with two and four (five and six seats not looked at); chip sounds not heard.
- Timing and memory of the trained strategy on a real phone, especially a cheap one.
- How much the poker level 7 can be exploited by an opponent who studies it.
- No physical device.
- **Amber and a real bunker**: both sign-ins have only met stand-ins in tests.
- **Playing online**: no screen creates a table. Tables have been played on public relays only by `tools/relay-probe`, from one computer on one day, never between phones on mobile networks ([measurements](benchmarks/relays-2026-12-01.txt)).
- Opening a real Lightning wallet from the donation button.
- TalkBack not tried with speech synthesis: only the presence of descriptions and actions is checked.
- Very large system fonts, tablets, foldables.
- Automated screenshot tests.
- Import and export through the file picker on the device.
- A whole game finished by hand (covered by the ViewModel tests).
