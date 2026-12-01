# Burraco — implemented rules

**Identifier:** `burraco-fibur/1` (saved in every game; changing the rules requires a new version).

## Sources

- F.I.Bur., *Codice di gara* (competition code), 2026 edition, <https://fibur.it/codice_di_gara.php> (primary source; consulted 2026-11-30). The articles cited below are its own.
- John McLeod, *Burraco*, <https://www.pagat.com/rummy/burraco.html> (for what the code takes as known).

## Players, deck and deal

- **2 players** (one against one) or **4 players** in pairs, partners facing each other (art. 2).
- Two French decks with 4 jokers: **108 cards** (art. 1).
- 11 cards each, **two pozzetti** of 11, then one face-up card starts the discard pile (art. 4).

## The turn (arts. 7–9)

1. **Draw** from the stock **or** pick up the **whole** discard pile.
2. Open melds and lay cards off on your own (or your partner's). The opponents' melds are not touched.
3. **Discard** one card.

If the pile holds a single card, **that card** cannot be discarded again at once; the identical other copy can (art. 9).

## Melds (arts. 10–12)

- **Sets:** at least 3 cards of the same rank (not 2s), at most 8 naturals plus one wild.
- **Runs:** at least 3 cards of the same suit in order, at most 13 naturals plus one wild. The ace goes below the 2 or above the king.
- Several cards may be added together: a wild laid with a card beyond a gap fills it (e.g. joker and 7 onto 3‑4‑5).
- **Wilds:** jokers and 2s (pinelle). **Only one** per meld. The pinella of the same suit, in the place of the 2, counts as natural and leaves room for another wild.
- In a run the wild fills the gap; with no gap it goes at the bottom, or at the top if the ace is at the bottom.
- A placed wild stays there: it moves only when the card it replaces arrives (and then goes to the bottom, or top). A natural pinella may become wild if needed to lay off a card beyond a gap (e.g. 2‑3‑4‑5‑6 plus 8).
- Two sets of the same rank are allowed only if the existing one cannot take the new cards (art. 7). Runs of the same suit: as many as you like.

## Burraco (art. 13)

A meld of **at least 7 cards**:

| Type | Condition | Points |
|---|---|---:|
| Clean | no wild (a natural pinella does not count) | 200 |
| Semi-clean | one wild, but 7 natural cards in a row (in a set: 7 naturals plus the wild) | 150 |
| Dirty | with a wild, in the other cases | 100 |

## Pozzetto

The first of a pair to run out of cards takes its pozzetto (with two players, each takes their own):

- **on the fly:** by laying down every card without discarding, and the turn goes on;
- **with the discard:** by discarding the last card, and it is played from the next turn.

## Going out and end of the hand (arts. 14, 16, 17)

- A player **goes out** if the pair has taken the pozzetto, has **at least one burraco** and the player plays every card **discarding the last one**, which **cannot be a wild**. Worth 100 points.
- The app refuses in advance the moves that would leave no valid discard.
- **Stock:** the last two cards are not played; whoever draws the third from last takes the last turn.
- **Stalemate:** after 4 turns in a row in which the only card of the pile is taken and one is discarded without laying down, the hand ends. The code leaves this to the referee with four players; with two the same threshold of 4 turns applies (project choice).

## Scoring (art. 18)

Per pair:

- **plus** the value of the cards in melds, the burraco bonuses and the 100 for going out;
- **minus** the value of the cards in hand (including a pozzetto taken and not played);
- **minus 100** for not taking the pozzetto, **only if** the other pair took it.

| Card | Joker | 2 | Ace | K Q J 10 9 8 | 7 6 5 4 3 |
|---|---:|---:|---:|---:|---:|
| Points | 30 | 20 | 15 | 10 | 5 |

The game goes to **2005** points, as in the code's free games; the highest score wins, and on a tie another hand is played. The app also offers a short game to **1005** (project choice).

## Not implemented

Victory Points and tournament timing, irregularities and referee penalties (the app does not allow irregular moves), six-player Burraco, the Brazilian variant.

## Rejection codes

`burraco.wrong-phase`, `burraco.invalid-deck`, `burraco.not-your-turn`, `burraco.card-not-in-hand`, `burraco.nothing-to-draw`, `burraco.invalid-meld`, `burraco.cannot-attach`, `burraco.duplicate-set`, `burraco.must-keep-card`, `burraco.discard-taken-card`, `burraco.no-burraco`, `burraco.close-with-wild`.

## Tests

`games/burraco/engine`: building melds and the wild's place, lay-offs with a natural pinella, types of burraco, pozzetto on the fly and with the discard, going out and its prohibitions, stock, stalemate, scoring, random games with conservation of the 108 cards and replay, observation without secrets.
