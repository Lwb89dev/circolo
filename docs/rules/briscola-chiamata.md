# Briscola chiamata — implemented rules

**Identifier:** `briscola-chiamata/1` (saved in every game; changing the rules requires a new version).

## Source

John McLeod, *Briscola*, section on the five-player calling game, <https://www.pagat.com/aceten/briscola.html>, and the Italian Wikipedia entry *Briscola*, section *Briscola chiamata* (both consulted 2026-12-02). Where practice differs from place to place, the choices below are the project's.

## Players and deck

- **Five players**, each for themselves until the call. There are no fixed pairs: who is with whom is decided hand by hand.
- 40 cards: ace, 2–7, jack, knight, king in each suit. With French-suited decks the queen takes the knight's place.
- All forty cards are dealt, **eight each**.

## Points and ranking

Same as [Briscola](briscola.md): ace 11, three 10, king 4, knight (or queen) 3, jack 2, the rest 0; **120** points a hand. Ranking within a suit: A > 3 > K > Kn > J > 7 > 6 > 5 > 4 > 2.

## Deal and first turn

1. The first dealer is chosen at random; the deal passes to the next seat after every hand.
2. All forty cards are dealt four at a time, starting with the player after the dealer.
3. The player after the dealer speaks first in the auction and, later, leads the first trick.

## The auction

- In turn, starting with the player after the dealer, each player **bids** (a number of points, from **61** to **120**) or **passes**.
- A bid must be **higher than the last one**. Whoever passes is out of the auction for good.
- The auction ends when only one player is left, or at once when somebody bids **120**. That player is the **caller** and the bid is the points the caller's side promises to take.
- If nobody has bid, the last player left **cannot pass** and has to bid 61. There is no redeal.

## The call

- The caller names **one card of the deck**. Its **suit is trumps** for the hand.
- Whoever holds the called card is the caller's **partner**. Nobody knows who that is, not even the partner's neighbours, **until the card is played**; then everyone sees it.
- The caller may call **a card of their own**. Then they play **alone** against the other four.
- The partner learns they are the partner when the card is called, and keeps it to themselves; the app tags nobody before the card is played, except the partner's own seat for their own eyes.

## The turn

Any card of the hand may be played. There is **no obligation** to follow suit or to trump. The highest trump wins the trick; with no trump, the highest card of the suit led. The winner collects the trick and leads the next.

## Scoring a hand

- The caller's side (caller and partner, or the caller alone) adds up the points in its tricks. **At least the bid** and the caller has made the contract.
- Units are counted in **multiples**: **1** up to a bid of 70, then one more for every ten (71–80: 2, 81–90: 3, 91–100: 4, 101–120: 5).
- Contract **made**: the caller wins **2** units and the partner **1**; each of the other three loses **1**. Contract **failed**: the opposite.
- **Alone**: the caller wins (or loses) **4** units and each of the other four loses (or wins) **1**.
- A **clean sweep** (one side takes every trick, or none) **doubles** everything.
- The scores of a hand always **add up to zero**.

## Winning the game

The game lasts a chosen number of hands (1, 3 or 5; with five every seat deals once). The highest total wins. If two or more tie at the top, the game is a **draw** for them.

## What the computer knows

The computer players receive only what their seat sees: their own hand, the auction, the call, the cards played and, once the called card is out, who the partner is. They do not see the other hands, nor who holds the called card.

## Not implemented

- Signals, words or gestures between partners: each player uses only what they see.
- Other scoring tables (some groups pay by the points beyond the bid, or fixed stakes by the bid); the one above is the only one.
- The calling game for three, four or six players.
- A redeal when everybody passes.

## Examples

- With seat 1 dealing, seat 2 speaks first: it bids 61, seats 3 and 4 pass, seat 0 bids 70, seat 1 passes, seat 2 passes: seat 0 is the caller at 70. They call the ace of coins, held by seat 4: coins are trumps and seat 4 is the secret partner until the ace is played.
- The caller and partner take 82 points against a bid of 75: the caller wins 2 units, the partner 1, each of the others loses 1 (bid 75: the unit is 2, so +4, +2, −2, −2, −2).
- The caller calls their own king of cups and bids 90 (unit 3): if the contract is made the caller wins 12 and each opponent loses 3; if it fails the caller loses 12 and each opponent wins 3.
