# Briscola — implemented rules

**Identifier:** `briscola-classica/1` (saved in every game; changing the rules requires a new version).

## Source

John McLeod, *Briscola*, <https://www.pagat.com/aceten/briscola.html> (consulted 2026-11-30).

## Players and deck

- 2 players, or 4 in two fixed pairs (opposite seats: 0+2 against 1+3).
- 40 cards: ace, 2–7, jack, knight, king in each suit. With French-suited decks the queen takes the knight's place.
- The variants for 3, 5 (with calling) and 6 players are not implemented.

## Points and ranking

| Card | Points |
|---|---:|
| Ace | 11 |
| Three | 10 |
| King | 4 |
| Knight (or queen) | 3 |
| Jack | 2 |
| 7, 6, 5, 4, 2 | 0 |

Total per hand: **120**. Ranking within a suit: A > 3 > K > Kn > J > 7 > 6 > 5 > 4 > 2.

## Deal

1. The first dealer is chosen at random.
2. Three cards each, one at a time, starting with the player after the dealer.
3. The next card is turned up: its suit is **trumps** (briscola). It goes under the deck, face up.
4. The player after the dealer leads.

## The turn: legal actions

Any card of the hand may be played. There is **no obligation** to follow suit or to trump.

## The trick

- If at least one trump was played, the strongest trump wins.
- Otherwise the strongest card of the suit led wins.
- The winner collects the cards and leads to the next trick.

## Drawing

After each trick, while the deck lasts, everyone draws a card: the winner first, then the others in turn order. The face-up trump is the last card drawn, and everyone sees who takes it. When the deck is finished play goes on without drawing.

## Scoring, winning and drawing

- When hands are empty the points in each side's tricks are added up.
- **61 or more** wins the hand; at **60 all** the hand is tied.
- Single-hand game: a tie ends the game in a draw.
- Best of three (or five) hands: whoever first wins 2 (or 3) hands wins. Ties do not count and dealing goes on; the deal passes every hand.

## Edge cases

- With four players, when three cards plus the trump remain, the last to draw takes the face-up trump (the source describes this ambiguously; drawing order applies).
- An ace or a three turned up as trump stays where it is (the variant that reshuffles it is not adopted).

## With four players: communication

The source describes facial signals and, in some areas, phrases allowed between partners. **This version has no signals or words**: each player uses only what they see. Nor is the variant implemented in which, once the deck is finished, partners get a look at each other's cards.

## Examples

- Coins are trumps. The ace of cups is led; the two of coins answers: the two wins, 11 points.
- The king of swords is led; the ace of clubs, not a trump, answers: the king wins, 15 points.
- The ace of cups is led, then the three of cups: the ace wins, 21 points.

## Tests

`games/briscola/engine`: ranking and trick winner, drawing order and face-up trump, 120 points per hand, tie, best of three, rejected moves, 1,500 random games with card conservation and log replay, observation without secrets.
