package io.github.lwb89dev.circolo.backgammon

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.BudgetClock
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Seven-level Backgammon AI engine:
 *  1 (Beginner)     – crude pip heuristic with frequent random moves
 *  2 (Casual)       – basic blot/hit/pip heuristic with heavy noise
 *  3 (Expert)       – 1-ply full positional evaluation with moderate noise
 *  4 (Master)       – 1-ply multi-phase evaluator (exact 36-roll shots, primes, anchors, race)
 *  5 (Champion)     – 2-ply expectiminimax over all 21 opponent dice rolls (top 6 candidates)
 *  6 (Grandmaster)  – 2-ply expectiminimax over all 21 opponent dice rolls (top 12 candidates)
 *  7 (Extreme)      – full 2-ply expectiminimax (top 18) + selective 3-ply Monte Carlo rollout refinement
 */
fun backgammonAgent(level: Int): Agent<BackgammonView, BackgammonAction> = BackgammonEngine(level.coerceIn(1, 7))

fun backgammonAgent(difficulty: Difficulty): Agent<BackgammonView, BackgammonAction> = backgammonAgent(difficulty.level)

// All 21 distinct 2-die outcomes with exact probability weights (doubles = 1/36, non-doubles = 2/36)
private data class DiceOutcome(val d1: Int, val d2: Int, val weight: Double, val dice: List<Int>)

private val ALL_21_ROLLS: List<DiceOutcome> = buildList(21) {
    for (d1 in 1..6) {
        for (d2 in d1..6) {
            val w = if (d1 == d2) 1.0 / 36.0 else 2.0 / 36.0
            add(DiceOutcome(d1, d2, w, diceListOf(d1, d2)))
        }
    }
}

// Precomputed exact 2-die sum counts out of 36 rolls for distance 1..24 (used for fast indirect shot probability!)
// Index = pip distance d; value = number of 2-die rolls (out of 36) that hit distance d (direct or combined).
private val SHOT_COUNT = intArrayOf(
    0,
    11, // 1: (1,x)
    12, // 2: (2,x) + (1,1)
    14, // 3: (3,x) + (1,2),(2,1) + (1,1)
    15, // 4: (4,x) + (1,3),(3,1),(2,2) + (1,1)
    15, // 5: (5,x) + (1,4),(4,1),(2,3),(3,2)
    17, // 6: (6,x) + (1,5),(5,1),(2,4),(4,2),(3,3) + (2,2)
    6,  // 7: (1,6),(6,1),(2,5),(5,2),(3,4),(4,3)
    6,  // 8: (2,6),(6,2),(3,5),(5,3),(4,4),(2,2)
    5,  // 9: (3,6),(6,3),(4,5),(5,4),(3,3)
    3,  // 10: (4,6),(6,4),(5,5)
    2,  // 11: (5,6),(6,5)
    3,  // 12: (6,6),(4,4),(3,3)
    0, 0,
    1,  // 15: (5,5)
    1,  // 16: (4,4)
    0,
    1,  // 18: (6,6)
    0,
    1,  // 20: (5,5)
    0, 0, 0,
    1,  // 24: (6,6)
)

private class BackgammonEngine(private val level: Int) : Agent<BackgammonView, BackgammonAction> {

    override fun decide(observation: BackgammonView, budget: ThinkingBudget, random: Random): BackgammonAction {
        if (observation.gameEnd != null) return BackgammonAction.NextGame
        if (observation.mustPass || observation.legalSteps.isEmpty()) return BackgammonAction.Pass

        val board = BgBoard(
            observation.points.toIntArray(),
            observation.barWhite,
            observation.barBlack,
            observation.offWhite,
            observation.offBlack,
        )
        val white = observation.whiteTurn
        val candidates = generateMaximalTurns(board, white, observation.remainingDice)
        if (candidates.isEmpty()) return BackgammonAction.Pass
        if (candidates.size == 1) return BackgammonAction.Move(candidates[0].steps[0])

        // Level 1: beginner plays casually with frequent random errors
        if (level == 1) {
            if (random.nextDouble() < 0.42) {
                val pick = candidates[random.nextInt(candidates.size)]
                return BackgammonAction.Move(pick.steps[0])
            }
            val chosen = candidates.maxBy { simpleEvaluate(it.result, white) + random.nextDouble(-14.0, 14.0) }
            return BackgammonAction.Move(chosen.steps[0])
        }

        // Level 2: casual player with basic blot & pip heuristic
        if (level == 2) {
            val chosen = candidates.maxBy { simpleEvaluate(it.result, white) + random.nextDouble(-6.5, 6.5) }
            return BackgammonAction.Move(chosen.steps[0])
        }

        // Score all candidates with 1-ply full multi-phase positional evaluator
        val scored1Ply = candidates.map { cand ->
            cand to evaluatePosition(cand.result, white)
        }.sortedByDescending { it.second }

        // Level 3: Expert (1-ply with slight noise)
        if (level == 3) {
            val chosen = scored1Ply.maxBy { it.second + random.nextDouble(-2.4, 2.4) }.first
            return BackgammonAction.Move(chosen.steps[0])
        }

        // Level 4: Master (exact 1-ply full multi-phase positional evaluation)
        if (level == 4) {
            return BackgammonAction.Move(scored1Ply[0].first.steps[0])
        }

        // Levels 5, 6, 7: 2-ply Expectiminimax over all 21 opponent dice rolls!
        val topK = when (level) {
            5 -> 6
            6 -> 12
            else -> 18
        }
        val timeLimitMs = when (level) {
            5 -> 650L
            6 -> 1_350L
            else -> min(budget.maxTimeMillis, 2_700L)
        }
        val subClock = ThinkingBudget(effort = budget.effort, maxTimeMillis = timeLimitMs).clock()
        val outerClock = budget.clock()

        val shortlist = scored1Ply.take(topK).map { it.first }
        val scored2Ply = ArrayList<Pair<BgTurnCandidate, Double>>(shortlist.size)

        for (cand in shortlist) {
            // Immediate winning bear-off needs no lookahead!
            if ((white && cand.result.offWhite == 15) || (!white && cand.result.offBlack == 15)) {
                return BackgammonAction.Move(cand.steps[0])
            }
            val eq = expectiminimax2Ply(cand.result, white, subClock, outerClock)
            scored2Ply.add(cand to eq)
            if (subClock.expired() || outerClock.expired()) break
        }

        if (scored2Ply.isEmpty()) return BackgammonAction.Move(scored1Ply[0].first.steps[0])
        scored2Ply.sortByDescending { it.second }

        // Level 7 Extreme: selective 3-ply rollout refinement on the closest top candidates!
        if (level >= 7 && scored2Ply.size >= 2 && !subClock.expired() && !outerClock.expired()) {
            val best2 = scored2Ply[0].second
            // Refine top candidates within 2.5 equity points of the leader
            val finalists = scored2Ply.take(4).filter { best2 - it.second <= 2.8 }
            if (finalists.size >= 2) {
                var bestCand = finalists[0].first
                var bestTotal = Double.NEGATIVE_INFINITY
                for ((cand, eq2) in finalists) {
                    val rolloutEq = selectiveRollout(cand.result, white, games = 14, maxPlies = 10, random = random, subClock, outerClock)
                    val combined = eq2 * 0.62 + rolloutEq * 0.38
                    if (combined > bestTotal) {
                        bestTotal = combined
                        bestCand = cand
                    }
                    if (subClock.expired() || outerClock.expired()) break
                }
                return BackgammonAction.Move(bestCand.steps[0])
            }
        }

        return BackgammonAction.Move(scored2Ply[0].first.steps[0])
    }

    /**
     * Exact 2-ply Expectiminimax: averages over all 21 weighted opponent dice rolls,
     * assuming the opponent chooses their strongest 1-ply counter-turn!
     */
    private fun expectiminimax2Ply(afterMyMove: BgBoard, myWhite: Boolean, subClock: BudgetClock, outerClock: BudgetClock): Double {
        val oppWhite = !myWhite
        var expected = 0.0
        var weightSum = 0.0
        for (roll in ALL_21_ROLLS) {
            if (subClock.expired() || outerClock.expired()) break
            val replies = generateMaximalTurns(afterMyMove, oppWhite, roll.dice)
            val valForMe = if (replies.isEmpty()) {
                evaluatePosition(afterMyMove, myWhite)
            } else {
                // Opponent minimizes MY equity (maximizes their own)
                var worstForMe = Double.POSITIVE_INFINITY
                for (rep in replies) {
                    val v = evaluatePosition(rep.result, myWhite)
                    if (v < worstForMe) worstForMe = v
                }
                worstForMe
            }
            expected += roll.weight * valForMe
            weightSum += roll.weight
        }
        return if (weightSum > 0.0) expected / weightSum else evaluatePosition(afterMyMove, myWhite)
    }

    /**
     * Fast truncated 1-ply rollout from [startBoard] (opponent to roll next) used by Level 7 Extreme
     * to resolve subtle priming, backgame, and racing trade-offs across multiple future rolls!
     */
    private fun selectiveRollout(
        startBoard: BgBoard,
        myWhite: Boolean,
        games: Int,
        maxPlies: Int,
        random: Random,
        subClock: BudgetClock,
        outerClock: BudgetClock,
    ): Double {
        var acc = 0.0
        var completed = 0
        for (g in 0 until games) {
            if (subClock.expired() || outerClock.expired()) break
            var cur = startBoard.copy()
            var turnWhite = !myWhite
            for (ply in 0 until maxPlies) {
                if (cur.offWhite == 15 || cur.offBlack == 15) break
                val d1 = random.nextInt(1, 7)
                val d2 = random.nextInt(1, 7)
                val turns = generateMaximalTurns(cur, turnWhite, diceListOf(d1, d2))
                if (turns.isNotEmpty()) {
                    var bestTurn = turns[0]
                    var bestSc = Double.NEGATIVE_INFINITY
                    for (t in turns) {
                        val sc = evaluatePosition(t.result, turnWhite)
                        if (sc > bestSc) {
                            bestSc = sc
                            bestTurn = t
                        }
                    }
                    cur = bestTurn.result
                }
                turnWhite = !turnWhite
            }
            acc += evaluatePosition(cur, myWhite)
            completed++
        }
        return if (completed > 0) acc / completed else evaluatePosition(startBoard, myWhite)
    }

    private fun simpleEvaluate(b: BgBoard, white: Boolean): Double {
        if (white && b.offWhite == 15) return 500.0
        if (!white && b.offBlack == 15) return 500.0
        val myPip = pipCount(b.points, b.barWhite, b.barBlack, white)
        val oppPip = pipCount(b.points, b.barWhite, b.barBlack, !white)
        var score = (oppPip - myPip) * 0.45
        val oppBar = if (white) b.barBlack else b.barWhite
        val myBar = if (white) b.barWhite else b.barBlack
        score += oppBar * 9.0 - myBar * 11.0
        for (pt in 1..24) {
            val c = if (white) b.points[pt] else -b.points[pt]
            if (c == 1) score -= 3.5
            else if (c >= 2) score += 2.2
        }
        return score
    }

    /**
     * Master-level multi-phase Backgammon positional evaluation from [forWhite]'s perspective.
     * Distinguishes Pure Race / Bearoff from Contact / Priming / Blitzing / Holding games.
     */
    private fun evaluatePosition(b: BgBoard, forWhite: Boolean): Double {
        // Terminal win check (with Gammon & Backgammon value!)
        if (b.offWhite == 15) {
            val pts = when {
                b.offBlack > 0 -> 1.0
                b.barBlack > 0 || (1..6).any { b.points[it] < 0 } -> 3.0
                else -> 2.0
            }
            return if (forWhite) 250.0 * pts else -250.0 * pts
        }
        if (b.offBlack == 15) {
            val pts = when {
                b.offWhite > 0 -> 1.0
                b.barWhite > 0 || (19..24).any { b.points[it] > 0 } -> 3.0
                else -> 2.0
            }
            return if (forWhite) -250.0 * pts else 250.0 * pts
        }

        // Determine if the position is a pure race (no contact possible)
        var highestWhite = if (b.barWhite > 0) 25 else 0
        var lowestBlack = if (b.barBlack > 0) 0 else 25
        for (pt in 24 downTo 1) {
            if (b.points[pt] > 0 && pt > highestWhite) highestWhite = pt
            if (b.points[pt] < 0 && pt < lowestBlack) lowestBlack = pt
        }
        val pureRace = highestWhite < lowestBlack

        val rawWhite = if (pureRace) evaluateRace(b) else evaluateContact(b, highestWhite, lowestBlack)
        return if (forWhite) rawWhite else -rawWhite
    }

    /** Pure race & bear-off evaluation (positive favors White). */
    private fun evaluateRace(b: BgBoard): Double {
        val wPip = pipCount(b.points, b.barWhite, b.barBlack, true)
        val bPip = pipCount(b.points, b.barWhite, b.barBlack, false)

        // Effective pip adjustments: wastage, crossovers, checkers left, home board distribution
        var wEff = wPip.toDouble()
        var bEff = bPip.toDouble()

        val wLeft = 15 - b.offWhite
        val bLeft = 15 - b.offBlack
        wEff += wLeft * 0.45
        bEff += bLeft * 0.45

        // Wastage penalty for excess checkers piled on points 1-2 during bear-off
        if (b.points[1] > 2) wEff += (b.points[1] - 2) * 1.4
        if (b.points[2] > 3) wEff += (b.points[2] - 3) * 0.65
        if (-b.points[24] > 2) bEff += (-b.points[24] - 2) * 1.4
        if (-b.points[23] > 3) bEff += (-b.points[23] - 3) * 0.65

        // Gap penalty in home board when checkers exist on higher points
        var wHigher = 0
        for (pt in 6 downTo 1) {
            val c = b.points[pt]
            if (c > 0) wHigher += c else if (wHigher > 0) wEff += 0.9
        }
        var bHigher = 0
        for (pt in 19..24) {
            val c = -b.points[pt]
            if (c > 0) bHigher += c else if (bHigher > 0) bEff += 0.9
        }

        // Crossover penalty for checkers still outside home board
        for (pt in 7..24) if (b.points[pt] > 0) wEff += b.points[pt] * ((pt - 1) / 6) * 0.75
        for (pt in 1..18) if (b.points[pt] < 0) bEff += (-b.points[pt]) * ((24 - pt) / 6) * 0.75

        // Extra bonus for bearing off checkers (especially pushing for/saving a gammon!)
        var score = (bEff - wEff) * 1.35 + (b.offWhite - b.offBlack) * 2.4
        if (b.offWhite > 0 && b.offBlack == 0) score += 6.0
        if (b.offBlack > 0 && b.offWhite == 0) score -= 6.0
        return score
    }

    /** Full contact-game evaluation (positive favors White). */
    private fun evaluateContact(b: BgBoard, highestWhite: Int, lowestBlack: Int): Double {
        val pts = b.points
        val wPip = pipCount(pts, b.barWhite, b.barBlack, true)
        val bPip = pipCount(pts, b.barWhite, b.barBlack, false)

        // 1. Home board strength (1..6 for White, 19..24 for Black)
        var wHomeMade = 0
        var bHomeMade = 0
        var wHomeQuality = 0.0
        var bHomeQuality = 0.0
        val homeWeights = doubleArrayOf(0.0, 1.4, 2.2, 3.2, 4.1, 4.9, 3.8) // 5-pt is the golden point!
        for (d in 1..6) {
            if (pts[d] >= 2) {
                wHomeMade++
                wHomeQuality += homeWeights[d]
            }
            if (pts[25 - d] <= -2) {
                bHomeMade++
                bHomeQuality += homeWeights[d]
            }
        }

        var score = (bPip - wPip) * 0.42 + (wHomeQuality - bHomeQuality) * 1.25

        // 2. Bar pressure & blitzing (exponential with home board points made!)
        if (b.barBlack > 0) {
            val trapFactor = if (wHomeMade == 6) 18.0 else wHomeMade * wHomeMade * 0.55
            score += b.barBlack * (9.5 + trapFactor)
        }
        if (b.barWhite > 0) {
            val trapFactor = if (bHomeMade == 6) 18.0 else bHomeMade * bHomeMade * 0.55
            score -= b.barWhite * (9.5 + trapFactor)
        }

        // 3. Prime length & trapping enemy back checkers behind the prime!
        score += primeScore(pts, white = true, oppBackPoint = lowestBlack)
        score -= primeScore(pts, white = false, oppBackPoint = highestWhite)

        // 4. Exact 36-roll blot exposure (weighted by pip loss & opponent home strength!)
        val bHomeThreat = 1.0 + bHomeMade * 0.34
        val wHomeThreat = 1.0 + wHomeMade * 0.34
        for (pt in 1..24) {
            val c = pts[pt]
            if (c == 1) {
                // White blot at pt: can Black hit it from bar (0) or any Black point < pt?
                val shots = countHittingRolls(b, target = pt, attackerWhite = false)
                if (shots > 0) {
                    val pipLoss = (25 - pt) * 0.22 + 3.2
                    score -= (shots / 36.0) * pipLoss * bHomeThreat * 4.2
                }
            } else if (c == -1) {
                // Black blot at pt: can White hit it from bar (25) or any White point > pt?
                val shots = countHittingRolls(b, target = pt, attackerWhite = true)
                if (shots > 0) {
                    val pipLoss = pt * 0.22 + 3.2
                    score += (shots / 36.0) * pipLoss * wHomeThreat * 4.2
                }
            }
        }

        // 5. Key strategic points, anchors, builders & stack penalties
        // Bar points (7 for White, 18 for Black) & golden anchors (20/21/22 for White, 5/4/3 for Black)
        if (pts[7] >= 2) score += 4.2
        if (pts[18] <= -2) score -= 4.2
        if (pts[8] >= 2) score += 2.2
        if (pts[17] <= -2) score -= 2.2
        if (pts[20] >= 2) score += 4.4
        if (pts[5] <= -2) score -= 4.4
        if (pts[21] >= 2) score += 3.2
        if (pts[4] <= -2) score -= 3.2
        if (pts[18] >= 2) score += 3.4
        if (pts[7] <= -2) score -= 3.4

        // Flexibility & builders vs buried/candlestick stacks
        for (pt in 1..24) {
            val c = pts[pt]
            if (c >= 2) {
                if (c >= 6) score -= (c - 5) * 1.8 // heavy stack wastes builders
                if (pt in 8..13 && c in 3..4) score += 0.9 // useful midfield builders
            } else if (c <= -2) {
                val ac = -c
                if (ac >= 6) score += (ac - 5) * 1.8
                if (pt in 12..17 && ac in 3..4) score -= 0.9
            }
        }
        // Buried checkers on the 1-point during a contact game are dead weight
        if (pts[1] >= 3) score -= (pts[1] - 2) * 1.8
        if (pts[24] <= -3) score += (-pts[24] - 2) * 1.8

        // Borne-off progress
        score += (b.offWhite - b.offBlack) * 2.5

        return score
    }

    private fun primeScore(pts: IntArray, white: Boolean, oppBackPoint: Int): Double {
        var bestRun = 0
        var run = 0
        var bestRunCoversOpp = false
        for (pt in 1..24) {
            val made = if (white) pts[pt] >= 2 else pts[pt] <= -2
            if (made) {
                run++
                val inFrontOfOpp = if (white) pt > oppBackPoint else pt < oppBackPoint
                if (run > bestRun) {
                    bestRun = run
                    bestRunCoversOpp = inFrontOfOpp
                }
            } else {
                run = 0
            }
        }
        val base = when {
            bestRun >= 6 -> 26.0
            bestRun == 5 -> 16.0
            bestRun == 4 -> 8.5
            bestRun == 3 -> 3.4
            else -> 0.0
        }
        return if (bestRunCoversOpp) base * 1.45 else base * 0.75
    }

    /**
     * Estimates how many of the 36 two-die rolls allow [attackerWhite] to hit [target],
     * accounting for direct 1-die shots, bar re-entry shots, and indirect 2-die shots.
     */
    private fun countHittingRolls(b: BgBoard, target: Int, attackerWhite: Boolean): Int {
        val pts = b.points
        if (attackerWhite) {
            if (b.barWhite > 0) {
                // Must enter from bar (25): can only hit if target in 19..24
                val d = 25 - target
                return if (d in 1..6) 11 else 0
            }
            var best = 0
            var directMask = 0
            for (pt in (target + 1)..min(24, target + 12)) {
                if (pts[pt] > 0) {
                    val d = pt - target
                    if (d <= 6) directMask = directMask or (1 shl d)
                    else best = max(best, SHOT_COUNT[d])
                }
            }
            // Exact union of direct 1-die shots: if k distinct faces hit, 36 - (6-k)^2 rolls contain at least one!
            val k = Integer.bitCount(directMask)
            val directRolls = 36 - (6 - k) * (6 - k)
            return min(36, directRolls + best / 2)
        } else {
            if (b.barBlack > 0) {
                val d = target
                return if (d in 1..6) 11 else 0
            }
            var best = 0
            var directMask = 0
            for (pt in max(1, target - 12) until target) {
                if (pts[pt] < 0) {
                    val d = target - pt
                    if (d <= 6) directMask = directMask or (1 shl d)
                    else best = max(best, SHOT_COUNT[d])
                }
            }
            val k = Integer.bitCount(directMask)
            val directRolls = 36 - (6 - k) * (6 - k)
            return min(36, directRolls + best / 2)
        }
    }
}
