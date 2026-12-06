# AI benchmarks

Measured on 2026-11-30 with `tools/ai-benchmark`. Raw output in [`benchmarks/`](benchmarks/).

## Method

- Complete games (Scopa to 11 points, Briscola single hand), without an interface; every move goes through the real rules.
- For each seed **two games with swapped seats** are played with the same deals, to reduce the weight of luck.
- Base seed 40: results are repeatable (simulations are counted; the time limit plays no part here).
- 95% Wilson confidence interval.
- Machine: AMD Ryzen 9 8940HX (16 cores, 32 threads), 28 games in parallel, JDK 21.

```bash
./gradlew :tools:ai-benchmark:run --args="--games=1000 --threads=28 --pairs=2:1,3:2,4:3,5:4,5:3,5:1,ismcts:4"
./gradlew :tools:ai-benchmark:run --args="--games=400 --players=4 --threads=28 --pairs=2:1,3:2,4:3,5:4,5:1"
```

## Two-player Scopa (1,000 games per row)

| A against B | A's wins | 95% CI | Average points | A: mean ms / p95 | Violations |
|---|---:|---|---|---|---:|
| Casual – Beginner | 75.4% | 72.6–78.0 | 11.32 – 7.65 | 0.07 / 0.12 | 0 |
| Expert – Casual | 59.6% | 56.5–62.6 | 10.24 – 8.91 | 0.13 / 0.37 | 0 |
| Master – Expert | 66.4% | 63.4–69.3 | 10.69 – 8.25 | 6.5 / 16.8 | 0 |
| Champion – Master | 62.4% | 59.4–65.3 | 10.48 – 8.88 | 88 / 258 | 0 |
| Champion – Expert | 73.3% | 70.5–75.9 | 11.10 – 7.84 | 87 / 256 | 0 |
| Champion – Beginner | 93.4% | 91.7–94.8 | 12.25 – 5.35 | 87 / 255 | 0 |
| *IS-MCTS – Master* | 60.6% | 57.5–63.6 | 10.51 – 8.99 | 299 / 712 | 0 |

## Four-player Scopa, in pairs (400 games per row)

| A against B | A's wins | 95% CI | Average points | A: mean ms / p95 | Violations |
|---|---:|---|---|---|---:|
| Casual – Beginner | 78.8% | 74.5–82.5 | 11.51 – 7.23 | 0.08 / 0.17 | 0 |
| Expert – Casual | 55.8% | 50.9–60.5 | 9.97 – 9.18 | 0.18 / 0.47 | 0 |
| Master – Expert | 60.3% | 55.4–64.9 | 10.29 – 8.85 | 6.9 / 17.0 | 0 |
| Champion – Master | 66.8% | 62.0–71.2 | 10.82 – 8.56 | 386 / 2,096 | 0 |
| Champion – Beginner | 91.0% | 87.8–93.4 | 12.32 – 5.69 | 388 / 2,062 | 0 |

Every level beats the one immediately below with the interval above 50%. The weakest step is Expert–Casual with four players (lower bound 50.9%): there is room for improvement there.

Scopa has a lot of luck: the highest level does **not** win every game.

## Memory

Heap in use sampled at the end of a comparison, with 28 games in parallel: 826 MiB two-player, 405 MiB four-player. It is a figure for the whole virtual machine, not the cost of a single decision. The app, idle at the table, uses about 44 MB (see [TEST_REPORT.md](TEST_REPORT.md)).

## Briscola

Measured on 2026-11-30, single hand, seed 40, draws counted as half a win. Raw output: [`briscola-2-players.txt`](benchmarks/briscola-2-players.txt), [`briscola-4-players.txt`](benchmarks/briscola-4-players.txt).

| A against B | Two (1,000) | 95% CI | Four (600) | 95% CI |
|---|---:|---|---:|---|
| Casual – Beginner | 71.6% | 68.7–74.3 | 60.3% | 56.4–64.2 |
| Expert – Casual | 62.7% | 59.6–65.6 | 61.8% | 57.8–65.6 |
| Master – Expert | 63.3% | 60.2–66.2 | 67.8% | 64.0–71.4 |
| Champion – Master | 58.3% | 55.2–61.3 | 55.1% | 51.1–59.0 |
| Champion – Beginner | 93.0% | 91.2–94.4 | 87.0% | 84.1–89.5 |

Zero illegal moves. Champion's time per move: 83 ms mean and 185 ms at the 95th percentile with two players, 137 and 306 ms with four (PC, 28 games in parallel).

```bash
./gradlew :tools:ai-benchmark:run --args="--game=briscola --games=1000 --threads=28 --pairs=2:1,3:2,4:3,5:4,5:3,5:1"
./gradlew :tools:ai-benchmark:run --args="--game=briscola --players=4 --games=600 --threads=28 --pairs=2:1,3:2,4:3,5:4,5:1"
```

**Tuning:** the first Expert did not beat Casual with four players (48.5%). The cause was too little weight given to trumps; with different weights for two and four players it now beats it in both cases.

## Briscola chiamata

Measured on 2026-12-02, five players, games of five hands, seed 100, 400 games per row, draws counted as half a win. Raw output: [`chiamata-5-players.txt`](benchmarks/chiamata-5-players.txt).

Everybody plays for themselves, so each comparison seats contender A at two places (0 and 2, or 1 and 3, with the seats swapped on the next game with the same deals) and contender B at the other three. A **wins** a game when A's seats end above zero in total (the scores of a game always add up to zero).

| A against B | A's wins | 95% CI | A: mean ms / p95 per decision |
|---|---:|---|---:|
| Casual – Beginner | 80.6% | 76.5–84.2 | 0.04 / 0.09 |
| Expert – Casual | 92.5% | 89.5–94.7 | 8 / 20 |
| Master – Expert | 50.8% | 45.9–55.6 | 20 / 55 |
| Champion – Master | 52.1% | 47.2–57.0 | 42 / 129 |
| Champion – Expert | 52.6% | 47.7–57.5 | 38 / 116 |

Zero illegal moves. **Master and Champion are not yet distinguishable from the Expert**: more simulated worlds in the play and in the bid do not change the result within the noise of a game as chancy as this one. The levels are offered as they are; telling them apart is open work.

```bash
./gradlew :tools:ai-benchmark:run --args="--game=chiamata --players=5 --games=400 --seed=100 --pairs=2:1,3:2,4:3,5:4,5:3"
```

## Mahjong and Mercante in Fiera

Measured on 2026-12-06 with the same agents and rules as the app. Both levels alternate seats, then swap for a second game with the same starting seed. The higher level scores a win when its seats finish with the higher average score or chip count. Ties count as half a win. Tuning used seed 40, and these results use seed 8040. The agents made zero illegal moves.

| Game | Players | Games per comparison | Casual vs Beginner | Expert vs Casual |
|---|---:|---:|---:|---:|
| Mahjong MCR | 4 | 320 | 89.38% | 64.06% |
| Mahjong Ravennate | 4 | 320 | 86.56% | 58.75% |
| Mercante in Fiera | 3 | 10,000 | 53.19% | 59.27% |
| Mercante in Fiera | 4 | 10,000 | 54.22% | 56.47% |
| Mercante in Fiera | 5 | 10,000 | 53.79% | 53.29% |
| Mercante in Fiera | 6 | 10,000 | 53.89% | 53.12% |
| Mercante in Fiera | 7 | 10,000 | 54.22% | 53.64% |
| Mercante in Fiera | 8 | 10,000 | 54.09% | 52.89% |

In Mahjong, Casual prioritises fewer draws to a winning shape. Expert also counts how many tiles can improve the hand, using the tiles it can see and the tiles it holds. In Mercante in Fiera, Expert prices lots using their known size, the observed auction prices and its share of the remaining prizes. The change at larger tables is smaller because the prize draw still accounts for much of the result.

## Tressette

Measured on 2026-11-30, one hand (on a tie play goes on), seed 40. Raw output: [`tressette-4-players.txt`](benchmarks/tressette-4-players.txt), [`tressette-2-players.txt`](benchmarks/tressette-2-players.txt).

| A against B (1,000 games) | Four | 95% CI | Two | 95% CI |
|---|---:|---|---:|---|
| Casual – Beginner | 68.7% | 65.8–71.5 | 72.8% | 70.0–75.5 |
| Expert – Casual | 52.6% | 49.5–55.7 | 52.8% | 49.7–55.9 |
| Master – Expert | 64.5% | 61.5–67.4 | 67.4% | 64.4–70.2 |
| Champion – Master | 57.2% | 54.1–60.2 | 59.4% | 56.3–62.4 |
| Champion – Beginner | 82.2% | 79.7–84.4 | 84.2% | 81.8–86.3 |

Zero illegal moves. Champion: 55 ms mean and 190 ms at the 95th percentile with four, 87 and 243 ms with two.

**The weakest step in the whole project is Expert – Casual** (the interval touches 50% over 1,000 games; over 2,000 the same policy gave 54%, interval 52–56). Tried and rejected because they made it worse: cashing commanding cards as early as possible, avoiding suits where the opponent is void, leading low in the suit where one holds the three or the two. The first Expert lost to Casual (37.5% two-player) because of a risk estimate that also gave the opponent the cards in the deck.

## Sette e mezzo

Measured on 2026-11-30: games of 20 hands, one against one, rotating banker, 2,000 games per row, ties counted as half a win. Raw output: [`setteemezzo-2-players.txt`](benchmarks/setteemezzo-2-players.txt).

| A against B | A's score | 95% CI | Extra points on average |
|---|---:|---|---:|
| Casual – Beginner | 56.4% | 54.2–58.5 | 1.6 |
| Expert – Casual | 52.2% | 50.0–54.4 | 0.5 |
| Master – Expert | 52.9% | 50.7–55.1 | 0.9 |
| Champion – Master | 51.0% | 48.8–53.1 | 0.3 |
| Champion – Casual | 55.0% | 52.8–57.2 | 1.1 |
| Champion – Beginner | 59.7% | 57.5–61.8 | 2.4 |

**It is a game of almost pure luck:** even the best strategy wins little more than half of the games. Champion is **not distinguishable** from Master. The rule "draw below five" (Casual) is already very good; the first expected-value versions rarely beat it or lost to it, because they imagined that whoever had stood could have very little.

## Scala Quaranta

Measured on 2026-11-30: knock-out games at 101, two players, 1,000 per row. Points are accumulated penalties (fewer is better). Raw output: [`scala40-2-players.txt`](benchmarks/scala40-2-players.txt).

| A against B | A's wins | 95% CI | Average penalties A – B |
|---|---:|---|---|
| Casual – Beginner | 96.1% | 94.7–97.1 | 13 – 132 |
| Expert – Casual | 66.9% | 63.9–69.7 | 62 – 104 |
| Expert – Beginner | 99.1% | 98.3–99.5 | 6 – 135 |

Zero illegal moves. Expert: 0.67 ms mean, 3 ms at the 95th percentile.

**Only three levels.** For Master and Champion these were tried: simulating future draws, an exact count of the first draw with a simulated second one, and five changes of style (lay off everything, spend the joker, weigh points or potential more, choose the longest melds, do not feed the opponent). None beat Expert significantly (41–51%), so the app does not offer them.

## Burraco

Measured on 2026-11-30: games to 1005, 2,000 per row. Raw output: [`burraco-2-players.txt`](benchmarks/burraco-2-players.txt), [`burraco-4-players.txt`](benchmarks/burraco-4-players.txt).

| A against B | Two: A's wins | 95% CI | Four: A's wins | 95% CI |
|---|---:|---|---:|---|
| Casual – Beginner | 87.0% | 85.5–88.4 | 87.4% | 85.8–88.7 |
| Expert – Casual | 89.9% | 88.5–91.1 | 58.2% | 56.0–60.3 |
| Master – Expert | 69.5% | 67.4–71.5 | 68.5% | 66.4–70.4 |
| Master – Beginner | 93.5% | 92.3–94.5 | 93.8% | 92.7–94.8 |

Zero illegal moves; mean times under 0.25 ms per decision, 95th percentile around 1 ms.

What came out of tuning the weights (comparisons of 2,000 to 4,000 games, not saved):

- **With two players it pays to always pick up the pile** from two cards up: with that rule alone Expert beats the version that chooses case by case about 80 to 20.
- **With four it is the opposite:** always picking up loses to Casual (44%). Expert in pairs picks up only if the useful cards outnumber those to be held.
- Never swap a single card for nothing: two opponents doing that end every hand in a stalemate and the game never finishes.
- Champion is not offered: there is no variant stronger than Master yet.

## Poker

Measured on 2026-12-01. Unit: **bb/100**, big blinds (or antes) won by A per 100 hands. Each comparison: 300 sessions of 100 hands, replayed with swapped seats and the same cards, with the compute effort used at the table; chips are refilled every hand. The 95% interval is over sessions: if it includes zero, the difference is **not demonstrated**.

```bash
./gradlew :tools:ai-benchmark:run --args="--game=texas --games=300 --hands=100 --effort=1.0 --pairs=2:1,3:2,4:3,5:4,6:5,7:6,7:5,7:4,7:1"
# Italian poker: --game=poker-italiano; 25 blinds: --stack=25; four-handed: --players=4 --games=100
# probes: --pairs=6:maniac,7:maniac,6:bettor,7:bettor,6:caller,7:caller
```

Heads-up at 100 blinds every level beats the one before with the whole interval above zero, in both pokers. The margin of 7 over 6 is clear in Texas (+30.6), smaller in the Italian game (+10.8). Heads-up, level 7 is a different player from the one at larger tables: a strategy computed in advance (see [AI_DESIGN.md](AI_DESIGN.md)).

### Heads-up, 100 blinds

| A against B | Texas: bb/100 | 95% CI | Italian: bb/100 | 95% CI |
|---|---:|---|---:|---|
| 2 vs 1 | +161.1 | +152.5 … +169.8 | +142.0 | +139.0 … +145.0 |
| 3 vs 2 | +95.7 | +85.3 … +106.2 | +46.8 | +42.5 … +51.1 |
| 4 vs 3 | +52.3 | +47.3 … +57.2 | +12.8 | +1.2 … +24.4 |
| 5 vs 4 | +66.9 | +61.1 … +72.7 | +86.4 | +79.3 … +93.6 |
| 6 vs 5 | +26.8 | +21.9 … +31.7 | +13.1 | +9.5 … +16.8 |
| 7 vs 6 | +30.6 | +22.4 … +38.7 | +10.8 | +4.8 … +16.9 |
| 7 vs 5 | +17.8 | +11.5 … +24.1 | +9.5 | +3.4 … +15.6 |
| 7 vs 4 | +44.7 | +36.2 … +53.1 | +27.9 | +18.7 … +37.0 |
| 7 vs 1 | +184.9 | +173.3 … +196.5 | +168.9 | +163.4 … +174.3 |

### Heads-up, 25 blinds

| A against B | Texas: bb/100 | 95% CI | Italian: bb/100 | 95% CI |
|---|---:|---|---:|---|
| 7 vs 6 | +8.3 | +4.3 … +12.2 | +19.8 | +16.4 … +23.2 |
| 7 vs 5 | +6.4 | +3.2 … +9.7 | +18.0 | +14.4 … +21.6 |
| 7 vs 4 | +13.8 | +9.9 … +17.8 | +26.2 | +21.9 … +30.4 |
| 7 vs 1 | +121.5 | +114.8 … +128.1 | +168.1 | +163.6 … +172.7 |

### Four-handed (A in one seat, B in the other three)

| A against B | Texas: bb/100 | 95% CI | Italian: bb/100 | 95% CI |
|---|---:|---|---:|---|
| 2 vs 1 | +1021.6 | +970.7 … +1072.5 | +612.2 | +592.9 … +631.6 |
| 4 vs 2 | +266.4 | +242.7 … +290.2 | +291.8 | +270.5 … +313.1 |
| 6 vs 4 | +98.1 | +85.8 … +110.4 | +122.3 | +109.0 … +135.6 |
| 7 vs 6 | +268.7 | +242.2 … +295.3 | +120.0 | +103.4 … +136.6 |
| 6 vs 7 | −196.2 | −215.3 … −177.0 | −94.4 | −108.9 … −79.9 |
| 7 vs 4 | +109.7 | +96.4 … +123.0 | +381.7 | +351.5 … +411.9 |
| 4 vs 7 | −87.8 | −101.8 … −73.9 | −323.1 | −351.2 … −295.1 |

### Seven-handed, a full table (A in one seat, B in the other six)

100 sessions of 100 hands (40 for the Italian rows of level 7).

| A against B | Texas: bb/100 | 95% CI | Italian: bb/100 | 95% CI |
|---|---:|---|---:|---|
| 2 vs 1 | +1962.0 | +1887.0 … +2037.1 | +1890.9 | +1839.3 … +1942.5 |
| 4 vs 2 | +451.4 | +424.6 … +478.1 | +754.5 | +685.5 … +823.5 |
| 6 vs 4 | +94.2 | +80.4 … +107.9 | +78.3 | +67.4 … +89.2 |
| 7 vs 6 | +651.3 | +593.8 … +708.8 | +128.9 | +108.9 … +148.9 |
| 6 vs 7 | −396.8 | −423.2 … −370.4 | −153.8 | −174.4 … −133.1 |
| 7 vs 4 | +128.8 | +112.6 … +144.9 | +317.5 | +286.4 … +348.6 |
| 4 vs 7 | −131.4 | −145.1 … −117.7 | −453.6 | −494.4 … −412.9 |

Mean decision time at levels 6 and 7 is under 10 ms on the PC.

### Level 7 at every size of table

A in one seat, B in all the others; every interval is above zero. Raw output: `texas-N-players.txt` and `poker-italiano-N-players.txt` in [`benchmarks/`](benchmarks/).

| Players | Texas: 7 vs 6 | Texas: 7 vs 4 | Italian: 7 vs 6 | Italian: 7 vs 4 |
|---:|---:|---:|---:|---:|
| 3 | +177.4 | +79.4 | +79.5 | +298.0 |
| 4 | +268.7 | +109.7 | +120.0 | +381.7 |
| 5 | +405.5 | +124.8 | +127.5 | +358.1 |
| 6 | +553.5 | +124.7 | +113.0 | +352.5 |
| 7 | +651.3 | +128.8 | +128.9 | +317.5 |

**How to read the large numbers against level 6.** The network was trained partly against levels 6 and 4 and learned where they give way; against a table of level 4 it earns about what level 6 earns there (Texas) or far more (Italian). +651 against a table of sixes says level 6 has habits that can be punished, not that level 7 is that much better against everyone.

### Against extreme styles

Three predictable "probes": **maniac** (raises the pot six times out of ten, never folds), **bettor** (attacks when able to act first, folds to a counter-attack without a pair), **caller** (never raises and never folds).

Heads-up:

| Opponent | Texas: 6 | Texas: 7 | Italian: 6 | Italian: 7 |
|---|---:|---:|---:|---:|
| maniac | +599.4 | +252.3 | +1042.0 | +141.9 |
| bettor | +37.3 | +119.5 | +99.7 | +63.6 |
| caller | +479.8 | +162.8 | +791.5 | +196.7 |

Neither loses here (all intervals are above zero). Against players who never fold, **level 6 earns far more than level 7** heads-up; against "bettor" the same happens in the Italian game, while in Texas it is level 7 that earns more. Heads-up level 7 follows a fixed strategy that does not change with the opponent: it is built not to be exploited rather than to squeeze.

At larger tables, against probes in every other seat (Texas seven-handed, Italian four-handed):

| Opponent | Texas: 6 | Texas: 7 | Italian: 6 | Italian: 7 |
|---|---:|---:|---:|---:|
| maniac | +793.4 | +386.5 | +2216.4 | +2588.6 |
| bettor | +163.3 | +789.9 | +716.9 | +2672.0 |
| caller | +2551.8 | +5939.1 | +2129.5 | +2516.3 |

Against "maniac" seven-handed in Texas, level 6 earns about twice what level 7 does: the longer training that improved level 7 against the other levels cost it there (it earned +683.9 before it).

How much an opponent who studies level 7 could exploit it **has not been measured**, heads-up or at larger tables.

### A flaw found by the benchmark

The first version of the Italian level 7 came out equal to level 6 (+0.7 bb/100, interval −7.4 … +8.7). Breaking the hands down showed that in 2.9% of them the situation left the reduced tree (almost always a third raise in the first round) and that there, falling back on level 6 play, it lost 6 antes per hand on average. The Italian tree now allows four raises and was retrained: in the same diagnosis (40,000 hands against level 6) the fallback no longer triggers, and the advantage is the one in the table. The flip side: against the "maniac" the Italian level 7 now earns less than before (+141.9 instead of +293.7), because those raises no longer go to level 6 play.

## What these numbers do not say

- **Timing on a phone.** The four-player Champion reaches about 2 s at the 95th percentile on this PC (with many threads competing). On a slow phone it may hit the 3 s cap: the search then stops earlier, with fewer simulated worlds, and plays a little worse. To be measured on real devices.
- **Strength against people.** Not measured.

## Choices made with the benchmark

For the Champion level variants were compared (400 games against Master): Monte Carlo with 384 worlds (64.8–65.5%), an IS-MCTS hybrid with exact endgame (61.8%), 96 worlds with simple simulations (57.3%). Monte Carlo with 384 worlds and a reduced heuristic weight was kept.
