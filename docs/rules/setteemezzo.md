# Sette e mezzo — implemented rules

**Identifier:** `setteemezzo/1` (saved in every game; changing the rules requires a new version).

## Source

John McLeod, *Sette e Mezzo*, <https://www.pagat.com/banking/sette_e_mezzo.html> (consulted 2026-11-30; page updated 2026-05-13).

## No stakes

The traditional game is played for money. **Here there are no stakes, chips or anything that has or imitates a value:** each hand awards game points, which only tell who played better.

## Players and deck

- 2 to 6, banker included.
- 40 cards. A freshly shuffled deck every hand.

## Values

| Card | Value |
|---|---|
| ace | 1 |
| 2 – 7 | their number |
| jack, knight (or queen), king | ½ |
| **matta** (king of coins, if enabled) | ½ or 1 to 7, as its holder chooses |

Values are counted in **whole half points** (seven and a half = 15). For the matta the app always chooses the value that gets closest to 7½ without going bust.

## The hand

1. One face-down card each, starting with the player after the banker; the banker last.
2. In turn each player asks for a **card** (face up) as many times as they like, or says **stand**.
3. Going over 7½ is **bust**: show the face-down card and lose at once.
4. Whoever makes exactly 7½ shows the card and is done.
5. Last, the banker reveals the card and draws in the same way. If everyone is bust, the banker does not draw.

## Who wins and how many points

- **Ties go to the banker.**
- If the banker goes bust, everyone still in wins.
- Winners get **+1**, losers **−1**; the banker gets the opposite of the sum.
- **Royal sette e mezzo** (7½ with two cards: a seven and a court card, or the matta and a court card): it beats other sette e mezzo and, if it wins, is worth **±2**. A banker's royal wins ties but does not count double.

The points at the table always add up to zero.

## The banker

Chosen at the start of the game between:

- **traditional:** passes to the first player who, in playing order, makes a royal sette e mezzo beating the banker;
- **rotating:** passes to the next player every hand, so that everyone is banker.

The first banker is drawn at random, or you may choose to start as banker.

## End of the game

A fixed number of hands is played (10, 20 or 30). The highest score wins; if first place is shared the game is a draw.

## Not implemented

The "triplé" with two sevens, the Spanish and Brazilian variants (splitting court cards, face-down cards, raising the stake) and selling the bank.

## Tests

`games/setteemezzo/engine`: values and matta, immediate bust, ties to the banker, double royal and passing the bank, banker's card face down until their turn, 2,000 random games with 2 to 6 players with card conservation, zero sum and log replay.
