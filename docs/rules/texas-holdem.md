# Texas Hold'em no-limit — implemented rules

**Identifier:** `texas-nolimit/1`.

## Sources

- John McLeod, *Texas Hold'em*, <https://www.pagat.com/poker/variants/texasholdem.html>.
- John McLeod, *Poker Betting*, <https://www.pagat.com/poker/rules/betting.html> (consulted 2026-11-30).

It is played **with play chips only**, with no value, purchases or prizes.

## Players, deck, blinds

- 2 to 6 players; 52-card French deck without jokers.
- Left of the dealer the **small blind**, then the **big blind** (twice as much). **Heads-up**, the dealer posts the small blind.
- In the app: everyone starts with 100 big blinds in chips; in the "tournament" game the blinds go up at intervals.

## The hand

Two face-down cards each; then flop (3 community cards), turn (1), river (1), with a betting round before and after each. Before the flop the player left of the big blind acts first (heads-up, the dealer); afterwards, the first player still in, left of the dealer. The big blind may raise even if everyone has only called.

## Betting (no-limit)

- Minimum bet: the big blind.
- Minimum raise: at least the last bet or raise.
- You may bet all you have (**all-in**).
- An all-in that does not reach the minimum raise **does not reopen** the betting for those who have already acted: they may only call or fold.
- A player who cannot cover a blind goes all-in with what they have; calling still costs the full big blind.
- All-ins of different amounts create **side pots**, each contested only by those who contributed to it.

## Hands, from the highest

Straight flush (royal), four of a kind, full house, flush, straight, three of a kind, two pair, pair, high card. The best five-card combination among your 2 cards and the 5 community ones. The ace also counts as 1 in the A‑2‑3‑4‑5 straight. Suits do not count.

## Showdown

The best hand wins; on a tie the pot is split, and odd chips go to the winners closest to the left of the dealer. A player left alone takes the pot without showing.

## End of the game (project choice)

A player without chips is out. The game ends when the human player is out, when only one player is left, or after the chosen number of hands.
