# Artificial intelligence

No language model, no remote service: heuristics and simulation, on the device.

## Fairness constraint

`Agent<O, A>.decide(observation, budget, random)`: the agent receives **only** the observation of its own seat. Other hands and the order of the deck do not exist in that type.

Simulations build **hypothetical** worlds by dealing the unseen cards at random. The test `changing the hidden cards does not change the decision` shuffles the hidden cards of the true state and checks, for every level, that with the same seed the choice is identical.

The AI does not change the deal, does not steer the draw and does not get better cards.

## Scopa: the five levels

| # | Name | Method |
|---|---|---|
| 1 | Beginner | if it can capture, it usually does (at random); does not look at what it leaves |
| 2 | Casual | picks the richest capture, keeps coins and sevens, fears sweepable tables by eye; does not count cards |
| 3 | Expert | counts unseen cards, knows which categories are already decided, minds the primiera, estimates the opponent's expected gain on the table it leaves |
| 4 | Master | Monte Carlo: 24 compatible worlds, the same for every move, played to the end of the hand; inference from behaviour |
| 5 | Champion | 384 worlds, more careful simulations, exact endgame (alpha-beta) once the deck is gone |

**Inference (4 and 5):** if in this hand an opponent could have made a scopa or taken the settebello with a certain value and did not, the worlds in which they hold that value are almost always discarded.

**Game score (4 and 5):** utility is the point difference of the hand, with a strong bonus if that hand ends the game.

**Two-player endgame:** with the deck gone the unseen cards are exactly the opponent's hand, so the computation is exact. With four players every hypothetical world is computed exactly.

## Briscola: the five levels

| # | Name | Method |
|---|---|---|
| 1 | Beginner | takes only tricks worth 10 or more with non-trump cards, otherwise picks at random avoiding the big cards |
| 2 | Casual | looks only at the trick on the table: takes it if worthwhile, otherwise gives away the cheapest card |
| 3 | Expert | counts unseen cards, estimates the risk of the trick being overtaken, gives points to the partner, weighs the value of keeping trumps (more with four) |
| 4 | Master | Monte Carlo: 60 compatible worlds played with the Expert's policy |
| 5 | Champion | 800 worlds, exact endgame (alpha-beta) once the deck is gone |

**Inference (4 and 5):** whoever left the opponents a trick worth at least 10 points probably does not hold two trumps; worlds that give them two are almost always discarded. The face-up trump, once drawn in front of everyone, is assigned to whoever took it.

The Monte Carlo search (`core/ai/MonteCarlo`) is generic: each game provides a `WorldModel` and a world builder. First choice tried and rejected: simulations with the Casual policy, which made the Master **weaker** than the Expert (45.6%).

## Briscola chiamata: the five levels

Five players, each for themselves until the call, with a hidden partner: the AI receives only its own seat's observation, which never holds other hands nor who holds the called card.

| # | Name | Method |
|---|---|---|
| 1 | Beginner | almost always passes (bids only when forced to), and plays a sensible card three times in ten, otherwise a random one |
| 2 | Casual | bids by the value of its hand (points plus length in its best suit), calls the best card it lacks in that suit, plays by simple rules: takes a trick worth taking, gives points to a sure ally |
| 3 | Expert | sizes up bid and call by simulation: for each candidate call (the best missing card of every suit) it plays out 30 hands dealt at random among the other seats and bids what it would make 60% of the time, less a margin; it chooses each card by Monte Carlo over 40 compatible worlds |
| 4 | Master | the same with 60 worlds for the bid, 80 for the call and 120 for the play; it may call a card of its own to play alone when that clearly does better |
| 5 | Champion | 300 worlds for the play |

**Worlds:** the unseen cards are dealt at random to the other seats with the number of cards each holds; whoever holds the called card in that world is the partner (the caller, if it falls to nobody else). Once the called card has been played the partner is known and used. Inside a simulation every seat knows its side and plays by the Casual's rules, with a small chance of a random card.

**Measured:** see [AI_BENCHMARKS.md](AI_BENCHMARKS.md). Casual beats Beginner and Expert beats Casual clearly; Master and Champion are not distinguishable from Expert.

## Tressette: the five levels

| # | Name | Method |
|---|---|---|
| 1 | Beginner | a random playable card |
| 2 | Casual | looks at the trick: wins with the least if there are points, otherwise gives away the poorest card; leads from the long suit |
| 3 | Expert | counts cards: gives points to a partner who is sure to win, cashes safe aces, does not waste threes and twos, follows a "busso", with two players leads where the opponent is void; gives signals |
| 4 | Master | Monte Carlo: 30 compatible worlds |
| 5 | Champion | 200 worlds, exact endgame with few cards in hand |

**What constrains the hypothesised worlds:** missing suits (not following or "volo"), cards shown by declarations and draws, the card revealed by "busso", and the fact that with four players whoever declared nothing had no combination to declare.

## Sette e mezzo: the five levels

| # | Name | Method |
|---|---|---|
| 1 | Beginner | stands at a threshold chosen at random between 3 and 6 |
| 2 | Casual | draws below five |
| 3 | Expert | as a player computes the expected value of a draw over the unseen cards; as banker draws below five |
| 4 | Master | expected value looking several draws ahead, as banker too, reading who has stood |
| 5 | Champion | like Master, and imagines the banker adjusting the threshold to its face-up cards |

No simulated worlds are needed: probabilities are computed exactly from the composition of the unseen cards.

## Scala Quaranta: three levels

| # | Name | Method |
|---|---|---|
| 1 | Beginner | draws only from the stock, lays down sometimes, discards almost at random |
| 2 | Casual | takes from the discard pile if it makes a meld, lays down and off everything, keeps pairs |
| 3 | Expert | measures how much the hand improves with the discard card, takes back jokers, holds jokers and melds in progress, does not discard cards close to those the next player took; when a sequence of at most five lay-downs and lay-offs leaves one card, it goes out at once (before, holding a joker could make it miss the win) |

Before opening all levels keep the high cards, needed to reach 40. The hand is evaluated on the observation: other hands and the stock do not exist for the agent.

## Burraco: four levels

| # | Name | Method |
|---|---|---|
| 1 | Beginner | picks up only now and then, lays down at random, half the time discards without thinking |
| 2 | Casual | picks up if the top card helps, lays the longest meld, keeps neighbouring cards |
| 3 | Expert | values every lay-down (points, burraco, cost of the wild card, pozzetto) and does not discard cards that fit the opponents' melds |
| 4 | Master | same criteria with weights found in the benchmark: looks more at the pile, spends wild cards differently |

The weights of Expert and Master depend on the number of players (`Weights.of`). There is no search or simulation: decisions take less than a millisecond.

## Poker: seven levels

The same seven names apply to Texas Hold'em and to Italian poker (the two extra ones are Grandmaster and Extreme). The agent receives only the observation: its own cards, community cards, chips, bets and draws seen by everyone.

| # | Name | Texas Hold'em | Italian poker |
|---|---|---|---|
| 1 | Beginner | almost random | almost random |
| 2 | Casual | looks only at its own cards | looks only at its own hand category |
| 3 | Expert | starting strength, position, pot odds | draw and betting by the percentile of the hand |
| 4 | Master | win probability simulated against random hands | simulates opposing hands |
| 5 | Champion | weighs each opponent's 1,326 possible hands by how they bet; bluffs and semi-bluffs | takes into account how many cards they changed and the betting |
| 6 | Grandmaster | like 5, and studies the opponent's habits (how often they enter, raise, fold) | also rebuilds what is compatible with the opening and the first round |
| 7 | Extreme | heads-up a computed strategy, at larger tables a trained network (below) | the same |

In Italian poker level 6 does **not** use the studied habits: in the benchmark they made it play worse.

### Level 7, heads-up

A strategy computed in advance with **external-sampling Monte Carlo CFR** and linear discounting, which plays the game against itself and reduces regrets step by step. The technique is known from the literature (Zinkevich et al. 2007; Lanctot et al. 2009; Brown and Sandholm 2019); the implementation is the project's own (`tools/poker-trainer`).

The real game is too large, so training happens on a **reduced version**, used identically in training and in play (`poker/ai/blueprint`):

- **heads-up only**, at two depths: 100 and 25 big blinds (or antes);
- bet sizes: half pot, pot, all-in (in the Italian game the all-in only if it fits in the pot); per round at most two raises in Texas (three preflop) and four in the Italian game, plus the all-in where allowed;
- bucketed hands: 169 starting types; on flop and turn by win probability and potential (45 buckets), 40 on the river; in the Italian game 53 buckets before the draw and 54 after;
- in Italian poker the draw only decides **how many** cards; which ones is set by a fixed rule.

| Strategy | Information sets | Iterations |
|---|---:|---:|
| Texas, 100 bb | 998,740 | 596,085,224 |
| Texas, 25 bb | 248,104 | 211,728,552 |
| Italian, 100 antes | 1,693,728 | 1,520,640,300 |
| Italian, 25 antes | 513,766 | 663,524,370 |

Trained on a Ryzen 9 8940HX (28 threads for Texas, 30 for the Italian game), about 3 hours in all. The strategies ship in the APK (`poker/*.bin`, about 4 MB). They are regenerated with:

```bash
./gradlew :tools:poker-trainer:run --args="--game=texas --stack=100 --minutes=90 --out=$PWD/games/poker/ai/src/main/resources/poker/texas-100.bin"
```

Threads update the tables without locks: two training runs **do not produce identical files**.

**What it is not.** It is not an optimal strategy of real poker: it is approximate on the reduced game, and nobody has measured how much an opponent who studies it could exploit it. Opposing bets of a different size are mapped to the closest one; if the hand leaves the reduced game anyway (for instance with a raise beyond the cap), level 7 falls back to level 6 play, with more simulations.

It is used when two players are left in Texas, and in Italian poker only in games that started with two, because the deck changes with the number of players.

### Level 7 at larger tables

A small **neural network** (two layers of 128 units, about 24,000 weights, under 100 KB for each game) chooses the bet. It is code of the project (`poker/ai/table`, `tools/poker-trainer`), with no library.

- **What it sees**, all from the seat's own observation: position, stacks, pot and bets; the street and what was raised; its chance of winning against random hands and against the hands the others' moves suggest (estimated by simulation); the shape of hand and board (Italian: category, draws, how many cards each changed); the others' habits.
- **What it answers:** fold, check or call, three sizes of raise and, in Texas, the all-in. The answer is a probability for each: it plays a mixed strategy.
- **The card change** of Italian poker is not learned: it is the computed one of level 6.
- **Training:** proximal policy optimisation (Schulman et al. 2017) by playing tables of 3 to 7 with stacks of 15 to 200 big blinds against itself, its earlier selves, levels 2 to 6 and extreme styles. The part that scores decisions during training (the critic) is told the true cards, to learn from less noise; **the network that plays is never told them**, and an automated test only feeds it observations.
- **How long:** on a Ryzen 9 8940HX, 14 threads per game, in several runs each resumed from the network of the one before: about 107 million decisions for Texas (with more play against levels 4 and 5 from the second run, which the first had left it weak against) and 50 million for the Italian game. The runs are not equally good at everything: the last made level 7 stronger against the other levels, and in Texas weaker against one extreme style.

```bash
./gradlew :tools:poker-trainer:run --args="--mode=table --game=texas --minutes=90 --work=/tmp/texas --out=$PWD/games/poker/ai/src/main/resources/poker/texas-table.bin"
```

Threads and sampling make two runs differ.

**What it is not.** It learned against the opponents listed above, not against people. Nobody has measured how much a player who studies it could exploit it, and it may have habits a person would find. The measurements are in [AI_BENCHMARKS.md](AI_BENCHMARKS.md).

## Budget

Simulations are counted (reproducible results); the time limit (3 s at the table) is a safety net for slow devices. The search is cancelled when you leave the game.

## IS-MCTS

`core/ai` contains a generic Information Set MCTS (Cowling, Powley, Whitehouse, 2012). On Scopa it was compared with Monte Carlo: it did not beat the Champion level and is slower, so it is **not used at the table**; it stays in the benchmark as the `ismcts` variant and for future games.

## Known limits

- No model of the opponent's style beyond the inference described.
- With four players, partners are coordinated only through the team score: there are no playing conventions.
- Heuristic weights are chosen by hand and validated only by the benchmark.
- The times measured are from a PC; on cheap phones they still have to be measured.

Results: [AI_BENCHMARKS.md](AI_BENCHMARKS.md).
