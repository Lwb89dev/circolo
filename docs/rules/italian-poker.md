# Italian poker (poker all'italiana) — implemented rules

**Identifier:** `poker-italiano/1`.

## Sources

- John McLeod, *Italian Poker*, <https://pagat.com/poker/variants/italian.html> (based on a description by Massimo Ilardo; consulted 2026-11-30). The source warns that not all players agree on the details.

It is played **with play chips only**, with no value, purchases or prizes.

## Players and deck

- 2 to 6 players.
- **Short** French deck: the lowest card is 11 minus the number of players (6 players: from the 5; 4: from the 7). For 2 (from the 9) and 3 (from the 8) the project extends the rule: the source gives no figures.

## Hands, from the highest

1. **Straight flush** (scala reale) — lowest, middle, highest
2. **Four of a kind**
3. **Flush** (beats the full house: with a short deck it is rarer)
4. **Full house**
5. **Straight**
6. **Three of a kind**
7. **Two pair**
8. **Pair**
9. **High card**

- In straights the ace goes at the top or below the lowest card of the deck (with 4 players: A‑7‑8‑9‑10 is the lowest straight).
- **"The lowest beats the highest, the highest beats the middle one, the middle one beats the lowest"** (straight flushes only). Lowest: the ace with the four lowest cards; highest: 10‑J‑Q‑K‑A. If all three meet, the pot is split in three.
- **Suits:** hearts > diamonds > clubs > spades ("Come Quando Fuori Piove"). They decide only between otherwise equal hands: flushes and straight flushes by suit; straights by the suit of the highest card; equal two pairs and pairs by the best suit in the pair (the higher one); high card by the suit of the highest card.

## The hand

1. Everyone puts in the **ante**.
2. Five cards each.
3. **First round:** each player **passes** (waits) or **opens**. Opening needs at least a **pair of jacks**, or four consecutive cards of the same suit, without the ace, that can become a straight flush at either end. After the opening everyone, including those who passed, folds, calls or raises.
4. If everyone passes, the cards are collected, the pot stays, the ante is put in again and the requirement goes up: **queens**, then **kings**, then jacks again.
5. **Draw:** 0 to 4 cards. If the deck runs out the discards are reshuffled.
6. **Second round:** starts with whoever raised last (or the opener): bet, **check**, or after a bet fold/call/raise.
7. Those still in show their cards; the best takes the pot. A player left alone wins without showing.

## Betting (project choice)

The source leaves limits and amounts to agreement. The app uses the **pot** as the maximum, the ante as the minimum bet, a minimum raise equal to the last raise, and **all-in** when one cannot go beyond the pot. A player who is all-in takes part in the pots for as much as they put in (side pots).

## End of the game (project choice)

A player without chips is out. The game ends when the human player is out, when only one player is left, or after the chosen number of hands (whoever has most chips wins).

## Not implemented

The blind and re-blinds, the "parola" (agreed cancellation of a round), Fantini and Santelia's suit variant.
