# Scopa — implemented rules

**Identifier:** `scopa-classica/1` (saved in every game; changing the rules requires a new version).

## Source

John McLeod, *Scopa*, <https://www.pagat.com/fishing/scopa.html> (consulted 2026-11-29, page updated 2026-11-01).

## Players and deck

- 2 players, or 4 in two fixed pairs (opposite seats: 0+2 against 1+3).
- 40 cards: ace, 2–7, jack, knight, king in each suit. With French-suited decks the queen takes the knight's place.

## Capture values

Ace 1 · 2–7 their number · jack 8 · knight or queen 9 · king 10.

## Setup and deal

1. The first dealer is chosen at random (in the app: from the game's seed).
2. One card at a time, three rounds, starting with the player after the dealer; then four cards face up on the table.
3. If the four table cards include **three or four kings**, **the same dealer** reshuffles and deals again.
4. When everyone has played the three cards, three more are dealt to each, without adding any to the table.
5. After every hand the deal passes to the next player.

Play goes anticlockwise: on screen, the player on your right moves after you. Cutting the deck is not modelled: it does not change the probabilities.

## The turn: legal actions

Exactly one card is played.

1. If the table holds one or more cards **of equal value**, you must take **one** of them (your choice).
2. Otherwise, if a combination of two or more cards has an **equal sum**, you must take one such combination (your choice).
3. Otherwise the card stays on the table.

Capturing is **mandatory**: you may not simply put down a card that can capture. You are free, though, to choose which card of your hand to play.

| Rejection code | When |
|---|---|
| `scopa.must-capture` | you try to put down a card that can capture |
| `scopa.must-take-single` | you try to take a sum when the equal card is there |
| `scopa.take-only-one` | you try to take two cards of equal value together |
| `scopa.sum-mismatch` | the chosen cards do not make the value played |
| `scopa.not-your-turn`, `scopa.card-not-in-hand`, `scopa.card-not-on-table`, `scopa.wrong-phase`, `scopa.invalid-deck` | impossible actions |

## Scopa (sweep)

Taking all the cards on the table is worth **1 point**. Exception: the **last play of the hand** never makes a scopa.

## End of the hand and scoring

Cards left on the table go to the team that made the last capture (this is not a scopa).

| Point | To whom | On a tie |
|---|---|---|
| Cards | most cards | nobody |
| Coins | most coins | nobody |
| Settebello | whoever holds the 7 of coins | — |
| Primiera | highest primiera | nobody |
| Scope | 1 per scopa | — |

**Primiera:** the best card of each suit, with these values: 7 = 21, 6 = 18, ace = 16, 5 = 15, 4 = 14, 3 = 13, 2 = 12, court cards = 10. Whoever lacks any of the four suits does not compete.

## Winning

The game is won by reaching the target (11 normally; the app also offers 16 and 21) with the highest total. If several teams reach it, the highest wins; **on a tie another hand is played**.

## Project interpretations

The source does not cover these cases explicitly:

- If only one team has a complete primiera, it takes the point (it follows from "whoever lacks a suit does not compete").
- If none has it, the point is not awarded.
- A hand without any capture is **impossible**: until someone captures, the table cannot hold two played cards of equal value, so at most ten different values; with 40 cards a capture necessarily happens.

## Examples (table A, 3, 4, 5, 7)

| You play | You may take |
|---|---|
| 3 | the 3 |
| 5 | the 5 (not A+4) |
| 6 | A+5 |
| 8 | 5+3, 4+3+A or 7+A |
| 9 | 4+5 or A+3+5 |

## Variants not implemented

Scopone, asso pigliatutto, scopa d'assi, scopa di quindici, re bello, napola, scalette, bazzica, piva, *chiamarsi fuori*, alternative primiera values. They are not mixed into the base rules; each would need rules of its own.

## Reference tests

`games/scopa/engine/src/test/kotlin/…`:

- `ScopaRulesTest` — capture examples and rejection codes, mandatory capture, scopa, last play, remaining cards, deal and three kings, scoring, ties and end of game.
- `ScopaPropertyTest` — 1,500 random games (2 and 4 players, Latin and French) with card conservation checked at every move, replay and serialisation.
