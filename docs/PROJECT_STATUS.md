# Project status

Updated 2026-12-20. Version 0.6.0 (version code 9).

Legend: ✅ done and verified · ◐ partial · ✗ not started.

## Games

| Game | Engine | AI | Table | Guided tutorial |
|---|---|---|---|---|
| Scopa (2, or 4 in pairs) | ✅ | ✅ 5 levels | ✅ | ✅ |
| Briscola (2, or 4 in pairs) | ✅ | ✅ 5 levels | ✅ | ✅ |
| Briscola chiamata (5, each for themselves until the call) | ✅ | ◐ 5 levels; Master and Champion are not distinguishable from Expert | ✅ | ✅ |
| Tressette (2, or 4 in pairs) | ✅ | ✅ 5 levels | ✅ | ✅ |
| Sette e Mezzo (2–6, no stakes) | ✅ | ◐ 5 levels; Champion is not distinguishable from Master | ✅ | ✅ |
| Scala Quaranta (2–4) | ✅ | ◐ 3 levels | ✅ | ✅ |
| Burraco (2, or 4 in pairs) | ✅ | ◐ 4 levels | ✅ | ✅ |
| Italian poker (2–7, play chips) | ✅ | ✅ 7 levels; level 7 trained for every size of table | ✅ | ✅ |
| Texas Hold'em no-limit (2–7, play chips) | ✅ | ✅ 7 levels; level 7 trained for every size of table | ✅ | ✅ |
| Mahjong (Chinese MCR and Ravennate 200/400) | ✅ | ✅ 3 levels | ✅ offline | Written rules |
| Mercante in Fiera (3–8, play chips) | ✅ | ✅ 3 levels | ✅ offline | Written rules |
| Italian Checkers / Dama Italiana (2) | ✅ | ✅ 7 levels (up to Extreme) | ✅ 3D pieces · 7 realistic boards | Written rules |
| Chess / Scacchi (2) | ✅ | ✅ 7 levels (up to Extreme) | ✅ 3D Staunton pieces · 7 realistic boards | Written rules |
| Backgammon (2) | ✅ | ✅ 7 levels (up to Extreme) | ✅ 3D checkers & dice · 7 realistic boards | Written rules |

Level measurements are in [AI_BENCHMARKS.md](AI_BENCHMARKS.md). Some steps are small (around 52–55%): it says so there.

## Features

| Feature | Status | Notes |
|---|---|---|
| Universal engine, replay, invariants | ✅ | tested across eleven games |
| Save and restore | ✅ | one game in progress per title |
| Statistics | ✅ | per game, against the computer only: games with others are not counted |
| JSON export/import | ✅ | tried in tests, not by hand on a device |
| Onboarding | ✅ | |
| Tutorial | ✅ | a guided game for each of the nine games: situations with the cards face up and exercises judged by the rules engine; the plain explanations are the written rules. All walked through on an emulated phone, some also on an emulated 10" tablet. **Not tried by someone who does not know the games** |
| Throwing a card | ✅ in Scopa, Briscola, Briscola chiamata | swipe up or tap twice; the button stays. Tried on an emulator (Briscola, Scopa) and by tests, **not with a finger on a real phone** |
| Advice | ✅ | |
| Deck collection | ◐ | 17 records, artwork for 8; no tuck boxes |
| Settings | ✅ | preferred deck and donation over Lightning included |
| Table settings | ✅ 4 | the Caffè one should be improved |
| Languages | ◐ | Italian and English, plus 23 more (EU languages except Maltese and Irish, Chinese, Japanese, Russian), deck texts included. The 23 are **machine translations, not read by native speakers**; not yet looked at on a device in every script. A few Italian plurals to fix |
| Accessibility | ◐ | TalkBack descriptions, high contrast, labels, reduced animations; **not tried with TalkBack** or with very large fonts |
| Landscape and tablets | ✅ | every table, the home, the collection and the settings checked on an emulated 10" tablet in both orientations (Briscola chiamata, the newest, by Robolectric tests and screenshots at phone, small phone and 10" sizes, not on an emulator); poker also on a small phone; the online pages and the turn and role tags checked on the same tablet. **Not tried on a real tablet or a foldable** |
| Whose turn it is, and who is what | ✅ | the seat and one's own turn lit up; tags for dealer, small and big blind, bank, opener and partner. Seen on an emulator for Briscola, Scopa, Burraco and both pokers |
| Computer players | ✅ | they pause like a person (never the same twice, longer for the first move of a turn) and are called by one of 3000 common names (100 each for the 27 EU countries, China, Japan and Russia), drawn for every game. Names are not checked by native speakers |
| End-of-hand count | ✅ | points counted one by one, a tap shows everything |
| Home | ✅ | games and fans open on entry, parallax header |
| Animations | ✅ | deal, spinning throw, draw, trick going to the winner, discards and melds; celebrations for scopa, burraco, sette e mezzo, napoletana, going out and strong poker hands; chips flying to the pot; screen transitions. They respect "reduce animations". Smoothness **not measured on a phone** |
| Hand: sorting, reordering, drag and drop | ✅ in Scala Quaranta and Burraco | by suit or rank, drag or arrows |
| Sounds and vibration | ✅ | cards leaving and landing, tricks, deck, chips, celebration, rejected move; vibration only for your own actions; can be turned off. **Not heard on a phone** |
| Nostr account | ◐ | signer app (NIP-55), bunker (NIP-46) and private key. The private key sign-in was tried on an emulator; the other two **only with stand-ins in tests**, not with Amber or a real bunker |
| Playing with others over Bluetooth | ✅ | all eleven games. Tested seating, starting and exchanging moves with three Android phones in each game. The Briscola chiamata test also ran with Wi-Fi and mobile data off on two phones |
| Playing with others over Nostr | ◐ | nine games. Includes invites, waiting room, computers in empty seats, rematches and saved online tables. Tested with relays in memory and between an emulator and a computer over public relays (see PROTOCOL.md) |
| Distribution (signing, reproducibility, SBOM, Zapstore) | ◐ | Signed releases on GitHub and Zapstore. Reproducible builds and SBOM remain. |

## Cards

| Deck | Status |
|---|---|
| Trevisane, Siciliane | ✅ complete, in the app, artwork approved by the owner |
| Napoletane, Piacentine, Romagnole, Bergamasche, Bresciane, French | ◐ complete and in the app, **awaiting human approval** |
| The other 9 regional decks | ✗ record only: no usable source found (see CARD_SOURCES) |

Resolutions are those of the sources (164 px wide for the Trevisane, up to 520), below the 1024 px set as a target. Rights: see [CARD_SOURCES.md](CARD_SOURCES.md).

## Known limits

- Games other than Scopa **have not been played by hand** from start to finish on a device or emulator: they are covered by tests and some screens generated in tests.
- Compose BOM held at 2026.09.00 (the next one needs Android platform 37.1).
- The name is provisional; `applicationId` is `app.circolo40.apk`.
- Bluetooth tables are kept for the lifetime of the session. A guest can reconnect while the host's table is open.
- Performance is measured in an emulator on a PC and only for Scopa.
- No automated screenshot tests.
- Rotation keeps the game; an open card zoom closes.
- Poker level 7 is measured against the other levels and predictable styles, not against people; how far a player who studies it could exploit it is not known.

## Decisions for the owner

1. Approval of the artwork of the other six decks.
2. Rights: the British Museum (Napoletane, Romagnole, Bergamasche, Trevisane) and Gallica (Piacentine) make claims on reproductions; current choice: use them, free app on Zapstore.
3. Final name.
4. Reproducible builds and SBOM.
