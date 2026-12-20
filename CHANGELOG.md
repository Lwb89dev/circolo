# Changelog

## 0.6.0 — Italian Checkers, Chess and Backgammon with 3D pieces and 7 realistic boards (2026-12-20)

### Added

- **Italian Checkers (Dama Italiana)**: complete FID rules on an 8×8 board (dark bottom-right square, men cannot capture kings, full four-tier mandatory capture priority, crowning, 40-move rule, and threefold repetition), 3D turned checkers and gold-crowned double-tier kings, advice, saved games, and nearby Bluetooth multiplayer.
- **Chess (Scacchi)**: complete FIDE rules (castling, en passant with horizontal pin detection, interactive 3D pawn promotion, check, checkmate, stalemate, 50-move rule, threefold repetition, and insufficient material), 3D turned Staunton pieces, captured-piece material advantage counter, advice, saved games, and nearby Bluetooth multiplayer.
- **Backgammon**: complete standard rules (24 points, 15 checkers per side, bar re-entry, hitting blots, mandatory maximum-dice and higher-die rules, doubles with four moves, bearing off, Gammon and Backgammon scoring, single game or 3/5-point matches), 3D concave checkers, 3D rounded-cube dice, live pip counters, advice, saved games, and nearby Bluetooth multiplayer.
- **Seven realistic board styles** shared across Checkers, Chess, and Backgammon (selectable in setup and switchable live at the table):
  - **American Walnut & Hard Maple Endgrain** (end-grain butcher-block growth rings, medullary rays, porous walnut texture, and brass corner splines)
  - **Carrara & Nero Marquina Marble**
  - **Verde Alpi & Roman Travertine**
  - **Tournament Mahogany & Boxwood**
  - **Ligurian Slate & Alabaster**
  - **Macassar Ebony & Mediterranean Olivewood**
  - **Florentine Cognac Leather & Brass** (stitched pebbled full-grain leather with gold tooling)
- **Seven difficulty levels (Beginner through Extreme)** for all three board games:
  - Italian Checkers Level 7 (Extreme): up to 18-ply iterative deepening with 64K Zobrist transposition table, PVS, LMR, capture quiescence, and endgame cornering.
  - Chess Level 7 (Extreme): zero-allocation search with PeSTO tapered midgame/endgame evaluation, pawn structure, king safety, endgame mop-up, classical opening book, aspiration windows, PVS, null-move pruning, LMR, futility pruning, check extensions, and MVV-LVA quiescence search.
  - Backgammon Level 7 (Extreme): multi-phase contact/race evaluator with 36-roll blot shot geometry, primes, anchors, and full 2-ply expectiminimax over all 21 weighted dice outcomes plus selective 3-ply rollout refinement.
- Pure JavaScript procedural generator (`tools/board-generator`) that raymarches every 3D piece and synthesizes all 14 board textures without image generation models.

### Changed

- Android version code is now 9.

## 0.5.2 — In-app Bluetooth discovery, simplified pairing and framed Texas Hold'em deck (2026-12-20)

### Fixed

- Bluetooth local multiplayer now discovers nearby phones directly inside the app instead of listing only previously paired devices.
- Added the missing `BLUETOOTH_SCAN` (`neverForLocation` on Android 12+) and `BLUETOOTH_ADVERTISE` permissions (plus legacy discovery permissions for Android 8–11), live broadcast updates for radio state, discovery, name resolution, and bonding, and automatic host discoverability prompts when opening a Bluetooth table.
- Fixed host-side reconnection lockouts when a bonded guest reconnects before an older half-open RFCOMM socket times out.

### Changed

- Simplified the Bluetooth pairing UX with dedicated Join and Create Table tabs, automatic nearby scan on entry, one-tap in-app pairing and connection, clearer pairing/waiting status, phone-first device filtering (hiding audio/wearable accessories behind an optional toggle), and a live host visibility status card in the lobby.
- Redesigned the French / Texas Hold'em deck in the classic Dal Negro Jumbo Index style, with large serif corner indices, pips and court artwork framed inside an inner rectangular border, an ornate Ace of Spades, and a crimson geometric lattice card back.
- Android version code is now 8.

## 0.5.1 — Briscola chiamata hand sorting and adaptive text (2026-12-07)

### Added

- Hand sorting option in Briscola chiamata (five players): choose whether cards in hand are arranged by suit (with trumps grouped first once called), by point value (from Ace and Three down to court cards and non-scoring cards), or in dealt order. The choice can be changed in setup or live at the table, is persisted across games, and is available in all 25 languages.

### Changed

- Typography scales adaptively across compact phones, standard phones, and tablets.
- Table and dialog buttons use adaptive single-line text sizing, tighter horizontal padding on phones, and wrapping action rows so labels such as "Advice" / "Consiglio" stay cleanly on one line without mid-word wrapping on narrow screens.
- Android version code is now 7.

## 0.5.0 — Offline Bluetooth multiplayer (2026-12-07)

### Added

- Bluetooth tables for all eleven games, with up to eight seats depending on the game. Pair phones in Android settings, then create or join a table in the app. The host approves guests and can fill empty seats with computer players.
- Bluetooth games work without internet or an account. Game messages are encrypted and signed between the host and each guest. A guest can reconnect while the table is still open.
- Mahjong and Mercante in Fiera can be played with friends on the same Bluetooth table.
- The Bluetooth screens are available in Italian and English, with English as the fallback for other languages.

### Changed

- The Briscola chiamata layout gives the current trick more space and uses two rows for the player's hand when a phone has enough room.
- Android version code is now 6.

### Verified

- Started a match and exchanged moves from all three phones in each of the eleven games on a Pixel 10, a Mi 10T Lite and a Galaxy S24.

## 0.4.1 — A new Mercante in Fiera deck (2026-12-07)

### Changed

- Mercante in Fiera has 40 new realistic illustrations inspired by Italian vintage lithographs, from Struzzo to Caravella. The numbered cards have names in Italian and English.
- Android version code is now 5.

## 0.4.0 — Mahjong and Mercante in Fiera (2026-12-06)

### Added

- Mahjong against three computer opponents, with Chinese Competition Rules (MCR) and the Romagnolo Ravennate 200/400 rules. Both variants have three difficulty levels, automatic scoring, and saved games.
- Mercante in Fiera for three to eight players, with a digital auctioneer, two matching decks of 40 illustrated cards, player trades, and prize draws using play chips. Computer opponents have three difficulty levels.
- A 2× speed option for faster turns and animations.

### Changed

- Briscola chiamata has a more compact phone layout. Computer opponents are more selective about spending trumps and give points to an ally who can safely win the trick.
- The new games have written rules in Italian and English, with English as the fallback for other languages. Mahjong tile artwork is CC0 and the Mercante in Fiera deck uses Twemoji illustrations under CC BY 4.0.
- Android version code is now 4.

## 0.3.0 — Guided games for every game, and cards thrown with a swipe (2026-12-03)

### New

- **A guided game for every game**: a few situations with the cards face up, some to read and some to try. "Learn" on the home page lists them, and each game's settings link to its own.
- In Scopa, Briscola and Briscola chiamata a card can be **thrown with a swipe upwards**. Tapping it twice plays it too (new in Scopa). When a Scopa card has more than one possible capture, it stays selected until the cards to take are chosen.
- The new texts are available in the 25 languages of the app (the 23 added ones are still machine translations).

### Changed

- Italian: with Italian, Spanish and German packs the eight is called "donna", the nine "cavallo" and the ten "re"; French packs keep "fante", "donna" and "re". Rules and deck records say the same.
- Version code 3.

### Fixed

- Scopa: its settings offer to resume a saved game even after another game has been played. Before, only the most recent game was offered, and starting a new Scopa replaced the one left halfway without a word.
- Finishing a guided game no longer replaces a game left halfway: it opens the settings, where that game can be resumed.

## 0.2.0 — Briscola chiamata (2026-12-02)

### New

- **Briscola chiamata**, the five-player game: an auction, then the winner calls a card; whoever holds it is their secret partner and its suit is trumps. Five computer levels, open-card practice, advice, statistics, tables with others over Nostr, and written rules (`docs/rules/briscola-chiamata.md`). Master and Champion are not yet distinguishable from Expert.
- All new texts are available in the 25 languages of the app (the 23 added ones are still machine translations).

### Fixed

- Scala Quaranta, Expert level: the computer no longer discards when it could still lay down or add cards and go out; it now looks a few moves ahead for a way to finish the hand.
- Burraco: a card dragged out of the hand can be dropped on one of your melds to add it. The card stays in view while dragged, and an interrupted gesture can no longer leave it lost.

### Changed

- Version code 2.

## 0.1.0 — First release (2026-12-01)

Circolo 40 brings traditional Italian card games to Android. Play offline against the computer, practise with open cards,
or invite people you know to a table over Nostr.

### Games

- Scopa, Briscola, Tressette, Sette e Mezzo, Scala Quaranta, Burraco, Italian poker and Texas Hold'em.
- Games for two to seven players, depending on the rules; Scopa, Briscola, Tressette and Burraco also support teams.
- Computer opponents with several skill levels. They act on their own information and cannot see your cards.
- Poker uses play chips only. There are no stakes, purchases or prizes.

### Playing and learning

- Save and resume games, view local statistics, ask for move advice, and export or import game data.
- Open-card practice for every game, plus a guided Scopa tutorial and written rules for all games.
- Animated deals, plays, captures, melds and poker chips, with optional sound and vibration.
- Four table themes, card-deck selection, high contrast, card labels and reduced-motion settings.

### Play with others

- Invite people to tables over Nostr, an open network with no game server.
- Play Briscola, Tressette, Sette e Mezzo, Scala Quaranta, Burraco, Italian poker and Texas Hold'em online, with computers filling empty seats and taking over if someone leaves.
- Resume a hosted table after reopening the app; the host deals and can see every card, so play with people you trust.

### Access and privacy

- Italian and English, plus 23 additional languages.
- Works offline without an account. No ads, telemetry, in-app purchases or real-money play.
- Nostr sign-in is optional and supports signer apps, remote signers and an encrypted private key.
- Network access is used for Nostr sign-in with a remote signer and for online tables.

### Known limits

- Scopa is the only game with a guided tutorial; other games have written rules and open-card practice.
- Scopa is local-only in this release and is not yet available at Nostr tables.
- The 23 additional translations are machine-generated and have not yet been reviewed by native speakers.
- Artwork for several included decks is still awaiting owner approval; see [`docs/PROJECT_STATUS.md`](docs/PROJECT_STATUS.md).
- Online tables have been tried between an emulator and a computer, but not yet between two phones on mobile networks.
