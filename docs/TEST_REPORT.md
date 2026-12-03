# Test report

Run of 2026-12-03 (clean `test`, `testDebugUnitTest`, `lintDebug`; debug and release assembly for the 0.3.0 release).

**385 automated tests, 0 failed, 0 skipped** (added in 0.3.0: every guided game checked for solvable exercises on Italian and French packs; swiping a card at the Briscola and Scopa tables and in a guided game, at phone and 10" tablet sizes; second tap and swipe in the view models; a saved game kept when a guided game ends. Added since the first release: Briscola chiamata, with its rules, computer players, table on phone and tablets and a whole game over relays; the Expert Scala Quaranta going out; dragging a card onto a meld in Burraco. Added before that, since the poker was finished: level 7 at larger tables, whole shared tables for every game, lossy relays with restarts on both sides, every table drawn from a guest's seat, the way into online play, the service that keeps a hosted table reachable, the tags at the poker table, the names of computer players, the translations of the deck texts). Lint: 0 errors, 37 warnings (25 on plurals; three false alarms of the spelling check on the new translations; two haptic constants that exist only from API 30; six Compose and Kotlin conventions; an outdated Compose BOM).

| Game or module | Engine | AI | UI | What they cover |
|---|---:|---:|---:|---|
| Scopa | 23 | 5 | 14 | captures, scopa, deal, scoring, property test, tutorial, ViewModel (second tap, thrown card), layout |
| Briscola | 11 | 3 | 7 | tricks, scoring, 2 and 4 players, levels, ViewModel (thrown card) |
| Briscola chiamata | 18 | 6 | 7 | auction and its refusals, the call, the secret partner, scoring (multipliers, alone, clean sweep), random games with replay, French-suited deck, no leak of hidden cards, levels, ViewModel |
| Tressette | 9 | 3 | 2 | following suit, declarations, scoring, ViewModel |
| Sette e Mezzo | 7 | 3 | 3 | matta, bust, royal, banker, ViewModel |
| Scala Quaranta | 14 | 3 | 4 | melds, opening, discard pile, joker, forbidden discards, void hand, Expert going out within five moves, ViewModel |
| Burraco | 22 | 3 | 4 | melds and wilds (examples from the F.I.Bur. code), burraco, pozzetto, going out, stock, stalemate, ViewModel |
| Poker (Texas and Italian) | 20 | 9 | 4 | evaluators, side pots, opening and draw, levels, coverage of the trained strategy, the networks that ship playing every size of table, ViewModel |
| core (cards, engine, design, persistence) | 20 | | | manifests, shuffling, contrasts, saves |
| core/audio | | | 3 | sound effects |
| features/statistics | | | 3 | aggregations |
| core/table | | | 5 | drop point when dragging |
| core/nostr | 23 | | | BIP-340, NIP-19 and NIP-44 vectors, events, bunker login and signing, relay transport over TLS |
| core/account | | | 5 | the three sign-ins, what ends up on disk, sign-out (stand-ins for Amber, the bunker and the Keystore) |
| core/multiplayer | 49 | | | protocol vectors, seats and refusals, hostile messages and actions, every game through a table, every game on lossy relays with both sides restarting, taking over a table |
| app | | | 73 | every game opens and a move is played; guided games and swiping a card; Briscola chiamata at phone, small phone and 10" tablet sizes in both orientations (auction panel, call, a whole hand, five-column summary); path welcome → collection → game; dragging on the table; level of a game in progress; settings: deck, account screen, donation; every game played by a host, a guest and computers over relays in memory; every table seen from a guest's seat; invites |

Property tests play random games checking at every move that no card is duplicated or disappears, that nothing gets stuck and that the serialised log replays identically. The benchmarks (tens of thousands of games) never produced illegal moves.

The card generator has its own check (`npm run validate`): 538 files checked.

APK: release about 28.4 MB signed; about 4 MB are the poker strategies and networks, and the Trevisane and Siciliane added about 2 MB.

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

## Playing online on public relays (2026-12-01)

`tools/relay-probe` played through the app's own host and guest (protocol draft 2) on the four default relays, from one computer: briscola with 2 and 4 seats and Texas with 7, 140 moves in all. Nothing refused, no move repeated; everybody had seen a move within 129–158 ms at the median, 239 ms at worst ([output](benchmarks/relays-draft2-2026-12-01.txt)). This is the protocol and the network code, **not** the app's screens on a phone.

## Online play on an emulator (2026-12-01)

One Android 14 emulator running the optimised (R8) build, against `tools/relay-probe` (the app's own host and guest, on the computer), over the four default relays. Not two devices: two emulators did not fit in the memory of the machine.

- **The app hosting** Briscola: sign-in with a throwaway key, table opened, invite read, the computer-side player seated, game started.
- **In the background**, with the screen off, the battery "unplugged" and deep Doze forced: the host answered the other player's move in **176 ms**; the wake lock was held.
- Closing the table: service stopped, notification gone, the guest told. No crash.
- **The app as guest**: the invite link opened the app on the join page; seated, several moves played both ways.
- Found: the notification of the open table was posted before the permission was given, so Android dropped it until the app came back to the front. Fixed by posting it again when the permission is granted, and checked again: it appears right after the answer.

## Tables on a tablet and on a phone (2026-12-01)

Same emulator, set to 1600 × 2560 at 320 dpi (about 10 inches) in both orientations, and at its phone size: Texas and Italian poker with seven seats, Briscola with two and four, Scopa, Burraco, the online pages. Found and fixed: names at the side seats cut short; the lit seat of an opponent stretched across the whole tablet; poker controls stuck at the top in landscape.

## Briscola chiamata on a phone and on tablets (2026-12-02)

Robolectric tests with real layout, at 411 × 891, 360 × 640, 800 × 1280 and 1280 × 800 dp: the auction panel, the five seats, the trick area and the summary of five columns all stay on screen, and a whole hand is played through. Screenshots of the auction and of the play were looked at on a phone and on both tablet sizes (card faces are drawn as text in those tests). **The call window was not looked at**: its test checks that it opens, can be scrolled and works, but the screenshot did not capture it.

## Guided games, swiping a card and the 0.3.0 release (2026-12-03)

Android emulator, x86_64, drawing in software; phone size 1080 × 2400, and 1600 × 2560 / 2560 × 1600 at 320 dpi for a tablet.

- **Debug** build: the guided games walked through on the phone size, with some also on the tablet in both orientations; a swipe, a nudge and two taps at the Briscola table; at the Scopa table a swipe with one and with two possible captures.
- **Release** build (R8, release key), installed **over the published 0.2.0**: a Scopa and a Briscola left halfway were resumed with the same cards; the Scopa settings offered to resume although Briscola had been played after it; the eight other guided games were walked to the end and into a real match; with a game waiting, the end of a guided game led to its settings. Nothing in the crash log.

## Defects found with these checks and fixed

- Briscola chiamata: with four players out of the auction and nobody having bid, the engine closed the auction without a caller instead of asking the last player to bid (found by the engine tests).
- Briscola chiamata: the bid slider drew 59 tick marks and the system's purple (found in the screenshots).
- Scala Quaranta, Expert: the computer discarded a card that could have been added to a meld when going out was possible, because it held a joker back at seven cards; it now searches a few lay-downs ahead.
- Burraco: a card dragged out of the hand could be lost when the gesture was interrupted, and could not be dropped on a meld.

- Guided games on tablets: an empty table above steps made only of words, long hands wrapping unevenly, the hand cut off in landscape.
- Scopa: its settings only offered to resume the saved game if it was the most recent of all games, and starting a new one replaced it.
- The end of a guided game started a new match over a game left halfway.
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
- Found reviewing online play: the error of a table that failed to open showed on a page already closed; an invite opened from a link filled itself in again on return; a hostile host could crash a guest; the table's settings sent to guests left out the defaults, so a French deck could be picked for an Italian one; a seated guest joining again was refused after 15 minutes; the waiting room was sent to every seat at every request; two taps on back could leave a blank screen; creating or joining while at a table abandoned it without a word; a guest who vanished in the waiting room blocked the start for ever; an invite pasted together with its message was not understood; a finished table opened again showed no count and no rematch; computers moved faster than the animations; an invite that led nowhere erased the table kept before it.

## Not verified

- Sounds and vibration not heard on a phone; animation smoothness not measured on a device (the test emulator draws in software).
- Briscola chiamata, Tressette, Sette e Mezzo, Scala Quaranta and Burraco played by hand on an emulator or device: their tables were only opened (guided games walked through); Briscola only a few moves.
- Swiping a card with a finger on a real phone.
- The guided games read by someone who does not know the games; their translations read by native speakers.
- Poker: no whole game played by hand; only a few hands seen at the table, with two and four (five and six seats not looked at); chip sounds not heard.
- Timing and memory of the trained strategy on a real phone, especially a cheap one.
- How much the poker level 7 can be exploited by an opponent who studies it, heads-up or at larger tables; it has not played against people.
- No physical device.
- **Amber and a real bunker**: both sign-ins have only met stand-ins in tests.
- **Playing online between two devices**: never between two phones or two emulators, never on mobile networks. Hosting in the background has only met the emulator's Doze, not a real maker's battery restrictions. The share sheet is untried.
- Opening a real Lightning wallet from the donation button.
- TalkBack not tried with speech synthesis: only the presence of descriptions and actions is checked.
- Very large system fonts, tablets, foldables.
- Automated screenshot tests.
- Import and export through the file picker on the device.
- A whole game finished by hand (covered by the ViewModel tests).
