# Tressette — implemented rules

**Identifier:** `tressette-classico/1` (saved in every game; changing the rules requires a new version).

## Sources

- John McLeod, *Tressette*, <https://www.pagat.com/tressette/tressette.html> (four players; consulted 2026-11-30).
- John McLeod, *Tressette in due / Spizzichino*, <https://www.pagat.com/tressette/spizzichino.html> (the half-deck variant; consulted 2026-11-30).

## Players and deck

- **4** in two fixed pairs (opposite seats: 0+2 against 1+3), or **2** drawing from the deck.
- 40 cards. No trumps.

## Ranking and points

Ranking within a suit: **3 > 2 > ace > king > knight > jack > 7 > 6 > 5 > 4**.

| Cards | Points |
|---|---|
| ace | 1 |
| 3, 2, king, knight (or queen), jack | ⅓ each |
| 7, 6, 5, 4 | 0 |
| last trick | 1 |

Points are counted in **whole thirds**. A hand holds 35 thirds (11 points and ⅔); at the end of the hand each team drops the fraction, so the tricks are always worth **11** points in all.

## Deal

- Ten cards each, five at a time, starting with the player after the dealer. The deal passes every hand.
- With two players the remaining twenty cards form the deck.

## The turn: legal actions

- The leader plays any card.
- The others **must follow suit** if they can; otherwise they play any card.
- The strongest card of the suit led wins; the winner leads next.

## Drawing (two players)

After each trick the winner draws first, then the other. **The drawn card is shown** before going into the hand. Once the deck is finished play goes on without drawing, for twenty tricks in all.

## Declarations (buon gioco)

| Combination | Points |
|---|---:|
| napoletana (3, 2 and ace of the same suit) | 3 |
| three 3s, 2s or aces | 3 |
| four 3s, 2s or aces | 4 |

- The same card may belong to several combinations.
- With four players declarations are made **at the end of the first trick**, on the starting hand (even though one card has already been played). The app declares automatically.
- With two players you declare the initial hand and then the combinations **completed by the card just drawn** (even if some cards had already been declared: for instance the fourth ace).
- Declarations can be turned off in the game setup.

## Signals (four players only, only when leading)

| Signal | Meaning | When allowed |
|---|---|---|
| **Busso** (I knock) | I hold the highest card of this suit still around: play me your highest and come back here | only if true |
| **Striscio** (I slide) | I have other low cards (king or lower) of this suit | only if true |
| **Volo** (I fly) | I have none of this suit left | only if true |

Signals are public. **Project choice:** the rules advise against bluffing "busso"; here no signal can be false, so that the computer and the opponent can rely on it. So whoever knocks certainly reveals the highest card left.

## Scoring and end of the game

- At the end of a hand: points of the tricks (fractions dropped) plus declarations.
- The team that reaches the target (11, 21, 31 or 41) with the highest total wins; on a tie play goes on.
- **Project choices:** the score is checked at the end of the hand (the source allows claiming mid-hand), and cappotto, stramazzo and the like do not multiply the score.

## Variants not adopted

Two-player Tressette "a pizzichino" with small piles, mediatore, terziglio, ciapanò.

## Rejection codes

`tressette.must-follow-suit`, `tressette.signal-not-allowed`, `tressette.not-your-turn`, `tressette.card-not-in-hand`, `tressette.wrong-phase`, `tressette.invalid-deck`.

## Tests

`games/tressette/engine`: ranking, 35 thirds per deck, following suit, declarations, signals allowed only if true, 600 random games with card conservation, 11 points of tricks in every hand, no declared information that is not true, and log replay.
