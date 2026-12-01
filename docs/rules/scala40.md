# Scala Quaranta — implemented rules

**Identifier:** `scala40-fisca/1` (saved in every game; changing the rules requires a new version).

## Sources

- FISCA, *Regolamento Scala Quaranta*, <https://www.fisca.it/regolamento_scala.html> (primary source; consulted 2026-11-30).
- John McLeod, *Scala 40*, <https://www.pagat.com/rummy/scala40.html> (for what FISCA does not specify).

## Players and deck

- 2 to 4 players.
- Two 52-card French decks with 4 jokers: **108 cards**.

## Deal and turn

- 13 cards each, one at a time; then one face-up card starts the discard pile.
- Every turn: **draw** (from the stock, or from the discard pile if already open), **lay down** if you wish, **discard** one card.

## Melds

- **Sets of three or four:** same rank, all different suits, at most 4 cards.
- **Runs:** at least 3 cards of the same suit in order; the ace goes below the 2 or above the king, **without wrapping** (K-A-2 is not valid); up to 14 cards (a whole suit plus a joker).
- At most **one joker** per meld. In a set with a joker the suit it stands for is declared.

## Opening

New melds laid together worth **at least 40 points**. Values: ace 11 in sets and above the king, 1 below the 2; court cards 10; others their number; the joker the value of the card it stands for.

## After opening

- Cards may be **laid off** on any meld, others' included.
- A **joker may be swapped** for the card it represents; the recovered joker must be put on the table **in the same turn**.
- The top card of the discard pile may be taken, but it must be **used at once** (it cannot go back to the discards). If you hold the identical other copy, that one may be discarded.
- The app lets you take a card, or swap a joker, only if there really is a sequence of moves that puts it on the table.

## Forbidden discards

- A card that could be laid off on a meld: **with three or four players** never; **with two** only before opening. Exception: the discard that goes out.
- A joker before opening.
- If no card in hand could be discarded, any one may be (project choice, so that the turn cannot get stuck).

## Going out and end of the hand

- You go out by **discarding your last card**: you may not lay down everything and be left without a discard.
- **Nobody goes out in the first round.**
- When the stock is finished, after the turn the discards (except the last) are reshuffled. **At the fourth exhaustion the hand is void** with no points (project rule: without this limit some situations would never end, for instance a player with a single card and nowhere to lay it off).

## Scoring

- Whoever goes out scores 0; the others the points of the cards in hand (joker 25, ace 11, court cards 10, others their number), even if they never opened.
- Whoever reaches the limit (**101** or **201**) is out. The last one standing wins; if all go out together, the lowest score.
- In the app the game also ends when the human player is out.

## Not implemented

Double scoring for going out from the hand, a fixed 100-point penalty, re-entry of eliminated players, opening with the discard pile card.

## Rejection codes

`scala.opening-below-40`, `scala.invalid-meld`, `scala.not-opened`, `scala.cannot-attach`, `scala.cannot-swap`, `scala.must-keep-card`, `scala.taken-card-unusable`, `scala.must-use-taken-card`, `scala.discard-fits-table`, `scala.discard-joker-before-opening`, `scala.no-closing-first-round`, `scala.nothing-to-draw`.

## Tests

`games/scala40/engine`: validity and values of melds, search for the best opening, opening at 40, discard pile and compulsory card, swapped joker, forbidden discards, no going out in the first round, scoring and elimination, reshuffle, void hand, 250 random games with conservation of the 108 cards, melds always valid, no deadlock and replay, observation without secrets.
