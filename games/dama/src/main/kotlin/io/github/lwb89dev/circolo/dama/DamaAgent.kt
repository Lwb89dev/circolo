package io.github.lwb89dev.circolo.dama

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.BudgetClock
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.SplitMix64
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Seven-level Italian Dama AI engine:
 *  1 (Beginner)     – shallow 1-ply with frequent casual errors
 *  2 (Casual)       – 2-ply search with noisy evaluation
 *  3 (Expert)       – 4-ply alpha-beta with light noise
 *  4 (Master)       – 6-ply alpha-beta + transposition table + capture quiescence
 *  5 (Champion)     – 8-ply iterative deepening + PVS + TT + positional evaluation
 *  6 (Grandmaster)  – up to 12-ply iterative deepening + LMR + full endgame cornering
 *  7 (Extreme)      – up to 18-ply iterative deepening + 64K Zobrist TT + PVS + LMR + capture extensions
 */
fun damaAgent(level: Int): Agent<DamaView, DamaAction> = DamaEngine(level.coerceIn(1, 7))

fun damaAgent(difficulty: Difficulty): Agent<DamaView, DamaAction> = damaAgent(difficulty.level)

private const val INF = 100_000
private const val WIN_SCORE = 50_000
private const val TT_BITS = 16
private const val TT_SIZE = 1 shl TT_BITS
private const val TT_MASK = TT_SIZE - 1
private const val TT_EXACT = 0
private const val TT_LOWER = 1
private const val TT_UPPER = 2

private object DamaZobrist {
    // 64 squares x 5 states (0..4 mapped from -2..+2)
    val piece = LongArray(64 * 5)
    val side: Long

    init {
        val rng = SplitMix64(0x4441_4D41_4954_414CL)
        for (i in piece.indices) piece[i] = rng.nextLong()
        side = rng.nextLong()
    }

    fun hash(board: IntArray, whiteTurn: Boolean): Long {
        var h = if (whiteTurn) side else 0L
        for (sq in 0 until 64) {
            val p = board[sq]
            if (p != 0) h = h xor piece[sq * 5 + (p + 2)]
        }
        return h
    }
}

private class DamaEngine(private val level: Int) : Agent<DamaView, DamaAction> {

    private val ttKey = LongArray(TT_SIZE)
    private val ttDepth = IntArray(TT_SIZE) { -1 }
    private val ttFlag = ByteArray(TT_SIZE)
    private val ttScore = IntArray(TT_SIZE)
    private val ttBestFrom = ByteArray(TT_SIZE) { -1 }
    private val ttBestTo = ByteArray(TT_SIZE) { -1 }
    private val history = IntArray(64 * 64)
    private var nodes = 0
    private var aborted = false

    override fun decide(observation: DamaView, budget: ThinkingBudget, random: Random): DamaAction {
        val legal = observation.legalMoves
        require(legal.isNotEmpty()) { "No legal Dama moves available" }
        if (legal.size == 1) return DamaAction.Play(legal[0])

        val board = observation.board.toIntArray()
        val white = observation.whiteTurn

        // Level 1: occasional random blunder for an inviting beginner experience
        if (level == 1 && random.nextDouble() < 0.38) {
            return DamaAction.Play(legal[random.nextInt(legal.size)])
        }

        val maxDepth = when (level) {
            1 -> 1
            2 -> 2
            3 -> 4
            4 -> 6
            5 -> 8
            6 -> 12
            else -> 18
        }
        val timeLimitMs = when (level) {
            1 -> 80L
            2 -> 120L
            3 -> 220L
            4 -> 420L
            5 -> 750L
            6 -> 1_350L
            else -> min(budget.maxTimeMillis, 2_600L)
        }
        val noise = when (level) {
            1 -> 130
            2 -> 68
            3 -> 26
            4 -> 9
            else -> 0
        }
        val useQuiescence = level >= 3
        val useTT = level >= 4
        val useLmr = level >= 6

        val subBudget = ThinkingBudget(effort = budget.effort, maxTimeMillis = timeLimitMs)
        val clock = subBudget.clock()
        val outerClock = budget.clock()

        if (useTT) {
            ttDepth.fill(-1)
            history.fill(0)
        }

        // Iterative deepening with aspiration/PVS
        var bestMove = legal[0]
        var bestScore = -INF
        val ordered = legal.toMutableList()

        for (depth in 1..maxDepth) {
            aborted = false
            nodes = 0
            var iterBest = ordered[0]
            var iterBestScore = -INF
            var alpha = -INF
            val beta = INF

            // Root search
            for (i in ordered.indices) {
                val move = ordered[i]
                val next = board.copyOf()
                applyDamaMoveToArray(next, move)
                val score = if (i == 0 || !useTT) {
                    -negamax(next, !white, depth - 1, -beta, -alpha, 1, useQuiescence, useTT, useLmr, clock, outerClock)
                } else {
                    var s = -negamax(next, !white, depth - 1, -alpha - 1, -alpha, 1, useQuiescence, useTT, useLmr, clock, outerClock)
                    if (!aborted && s > alpha) {
                        s = -negamax(next, !white, depth - 1, -beta, -alpha, 1, useQuiescence, useTT, useLmr, clock, outerClock)
                    }
                    s
                }
                if (aborted) break

                val adjusted = if (noise > 0) score + random.nextInt(-noise, noise + 1) else score
                if (adjusted > iterBestScore) {
                    iterBestScore = adjusted
                    iterBest = move
                }
                if (score > alpha) alpha = score
            }

            if (!aborted) {
                bestMove = iterBest
                bestScore = iterBestScore
                // Move PV to front for next iteration
                val idx = ordered.indexOf(bestMove)
                if (idx > 0) {
                    ordered.removeAt(idx)
                    ordered.add(0, bestMove)
                }
                // Stop early on forced win/loss found
                if (abs(bestScore) > WIN_SCORE - 500) break
            } else {
                break
            }
            if (clock.expired() || outerClock.expired()) break
        }

        return DamaAction.Play(bestMove)
    }

    private fun negamax(
        board: IntArray,
        white: Boolean,
        depth: Int,
        alphaIn: Int,
        betaIn: Int,
        ply: Int,
        useQuiescence: Boolean,
        useTT: Boolean,
        useLmr: Boolean,
        clock: BudgetClock,
        outerClock: BudgetClock,
    ): Int {
        if ((++nodes and 1023) == 0) {
            if (clock.expired() || outerClock.expired()) {
                aborted = true
                return 0
            }
        }

        var alpha = alphaIn
        var beta = betaIn
        val hash = if (useTT) DamaZobrist.hash(board, white) else 0L
        val ttIdx = (hash.toInt() and TT_MASK)
        var ttFrom = -1
        var ttTo = -1

        if (useTT && ttDepth[ttIdx] >= 0 && ttKey[ttIdx] == hash) {
            ttFrom = ttBestFrom[ttIdx].toInt()
            ttTo = ttBestTo[ttIdx].toInt()
            if (ttDepth[ttIdx] >= depth) {
                val sc = scoreFromTT(ttScore[ttIdx], ply)
                when (ttFlag[ttIdx].toInt()) {
                    TT_EXACT -> return sc
                    TT_LOWER -> if (sc > alpha) alpha = sc
                    TT_UPPER -> if (sc < beta) beta = sc
                }
                if (alpha >= beta) return sc
            }
        }

        val moves = generateDamaMoves(board, white)
        if (moves.isEmpty()) return -WIN_SCORE + ply

        if (depth <= 0) {
            return if (useQuiescence && moves[0].isCapture && ply < 26) {
                quiesce(board, white, moves, alpha, beta, ply, clock, outerClock)
            } else {
                evaluate(board, white)
            }
        }

        // Single forced move extension (vital in Dama tactical combinations!)
        val ext = if (moves.size == 1 && depth < 14 && ply < 24) 1 else 0
        val effectiveDepth = depth + ext

        val ordered = orderMoves(moves, ttFrom, ttTo)
        var bestScore = -INF
        var bestMove = ordered[0]
        val origAlpha = alpha

        for (i in ordered.indices) {
            val move = ordered[i]
            val next = board.copyOf()
            val crowned = applyDamaMoveToArray(next, move)

            val reduction = if (useLmr && i >= 3 && effectiveDepth >= 3 && !move.isCapture && !crowned) 1 else 0
            var score: Int
            if (i == 0) {
                score = -negamax(next, !white, effectiveDepth - 1, -beta, -alpha, ply + 1, useQuiescence, useTT, useLmr, clock, outerClock)
            } else {
                score = -negamax(next, !white, effectiveDepth - 1 - reduction, -alpha - 1, -alpha, ply + 1, useQuiescence, useTT, useLmr, clock, outerClock)
                if (!aborted && score > alpha && reduction > 0) {
                    score = -negamax(next, !white, effectiveDepth - 1, -alpha - 1, -alpha, ply + 1, useQuiescence, useTT, useLmr, clock, outerClock)
                }
                if (!aborted && score > alpha && score < beta) {
                    score = -negamax(next, !white, effectiveDepth - 1, -beta, -alpha, ply + 1, useQuiescence, useTT, useLmr, clock, outerClock)
                }
            }
            if (aborted) return 0

            if (score > bestScore) {
                bestScore = score
                bestMove = move
            }
            if (score > alpha) {
                alpha = score
                if (alpha >= beta) {
                    if (useTT && !move.isCapture) {
                        val hIdx = move.from * 64 + move.to
                        history[hIdx] = (history[hIdx] + effectiveDepth * effectiveDepth).coerceAtMost(100_000)
                    }
                    break
                }
            }
        }

        if (useTT && !aborted) {
            ttKey[ttIdx] = hash
            ttDepth[ttIdx] = depth
            ttScore[ttIdx] = scoreToTT(bestScore, ply)
            ttBestFrom[ttIdx] = bestMove.from.toByte()
            ttBestTo[ttIdx] = bestMove.to.toByte()
            ttFlag[ttIdx] = when {
                bestScore <= origAlpha -> TT_UPPER.toByte()
                bestScore >= beta -> TT_LOWER.toByte()
                else -> TT_EXACT.toByte()
            }
        }

        return bestScore
    }

    private fun quiesce(
        board: IntArray,
        white: Boolean,
        captures: List<DamaMove>,
        alphaIn: Int,
        beta: Int,
        ply: Int,
        clock: BudgetClock,
        outerClock: BudgetClock,
    ): Int {
        if ((++nodes and 1023) == 0 && (clock.expired() || outerClock.expired())) {
            aborted = true
            return 0
        }
        var alpha = alphaIn
        var best = -INF
        for (move in captures) {
            val next = board.copyOf()
            applyDamaMoveToArray(next, move)
            val nextMoves = generateDamaMoves(next, !white)
            val sc = when {
                nextMoves.isEmpty() -> WIN_SCORE - ply - 1
                nextMoves[0].isCapture && ply < 28 ->
                    -quiesce(next, !white, nextMoves, -beta, -alpha, ply + 1, clock, outerClock)
                else -> -evaluate(next, !white)
            }
            if (aborted) return 0
            if (sc > best) best = sc
            if (sc > alpha) alpha = sc
            if (alpha >= beta) break
        }
        return best
    }

    private fun orderMoves(moves: List<DamaMove>, ttFrom: Int, ttTo: Int): List<DamaMove> {
        if (moves.size <= 1) return moves
        return moves.sortedByDescending { m ->
            when {
                m.from == ttFrom && m.to == ttTo -> 1_000_000
                m.isCapture -> 500_000 + m.captured.size * 1_000
                else -> history[m.from * 64 + m.to]
            }
        }
    }

    private fun scoreToTT(score: Int, ply: Int): Int = when {
        score > WIN_SCORE - 1000 -> score + ply
        score < -WIN_SCORE + 1000 -> score - ply
        else -> score
    }

    private fun scoreFromTT(score: Int, ply: Int): Int = when {
        score > WIN_SCORE - 1000 -> score - ply
        score < -WIN_SCORE + 1000 -> score + ply
        else -> score
    }

    /**
     * Rich Italian Dama positional & endgame evaluation from the side-to-move perspective.
     */
    private fun evaluate(board: IntArray, whiteTurn: Boolean): Int {
        var wMen = 0
        var bMen = 0
        var wKings = 0
        var bKings = 0
        var wPos = 0
        var bPos = 0

        for (sq in 0 until 64) {
            val p = board[sq]
            if (p == 0) continue
            val r = sq / 8
            val c = sq % 8
            val centerBonus = if (r in 2..5 && c in 2..5) 14 else if (r in 1..6 && c in 1..6) 6 else 0
            val edgePenalty = if (c == 0 || c == 7) -6 else 0

            when (p) {
                DAMA_WHITE_MAN -> {
                    wMen++
                    val adv = 7 - r // 0..6
                    // Men advancing toward promotion (row 0) gain tempo & promotion threat
                    wPos += adv * 7 + centerBonus + edgePenalty
                    // Back-row bridge defense on row 7 (squares 57, 59, 61, 63)
                    if (r == 7) wPos += if (c == 1 || c == 5) 22 else 14
                    // Protected diagonal support from behind
                    if (r < 7) {
                        if (c > 0 && board[(r + 1) * 8 + c - 1] > 0) wPos += 7
                        if (c < 7 && board[(r + 1) * 8 + c + 1] > 0) wPos += 7
                    }
                    // Free runway toward promotion
                    if (r == 1) wPos += 24
                }
                DAMA_BLACK_MAN -> {
                    bMen++
                    val adv = r // 0..6
                    bPos += adv * 7 + centerBonus + edgePenalty
                    if (r == 0) bPos += if (c == 2 || c == 6) 22 else 14
                    if (r > 0) {
                        if (c > 0 && board[(r - 1) * 8 + c - 1] < 0) bPos += 7
                        if (c < 7 && board[(r - 1) * 8 + c + 1] < 0) bPos += 7
                    }
                    if (r == 6) bPos += 24
                }
                DAMA_WHITE_KING -> {
                    wKings++
                    // Kings dominate central diagonals and the main diagonal (r == c)
                    val mainDiag = if (r == c) 14 else 0
                    wPos += centerBonus * 2 + mainDiag + edgePenalty * 2
                }
                DAMA_BLACK_KING -> {
                    bKings++
                    val mainDiag = if (r == c) 14 else 0
                    bPos += centerBonus * 2 + mainDiag + edgePenalty * 2
                }
            }
        }

        val totalPieces = wMen + bMen + wKings + bKings
        // In Italian Dama a King is extraordinarily strong (men cannot capture kings!)
        val kingValue = if (totalPieces <= 8) 335 else 295
        val manValue = 100

        var score = (wMen - bMen) * manValue + (wKings - bKings) * kingValue + (wPos - bPos)

        // Encourage simplifying / trading when clearly ahead in material
        val wMat = wMen * manValue + wKings * kingValue
        val bMat = bMen * manValue + bKings * kingValue
        if (wMat > bMat + 90) score += (24 - totalPieces) * 5
        else if (bMat > wMat + 90) score -= (24 - totalPieces) * 5

        // Endgame king hunting & cornering (ensures AI converts winning king endgames cleanly!)
        if (totalPieces <= 7 && abs(wMat - bMat) >= 120) {
            val whiteAhead = wMat > bMat
            var distSum = 0
            var edgeDrive = 0
            for (sq1 in 0 until 64) {
                val p1 = board[sq1]
                if (whiteAhead && p1 == DAMA_WHITE_KING || !whiteAhead && p1 == DAMA_BLACK_KING) {
                    val r1 = sq1 / 8; val c1 = sq1 % 8
                    var minD = 14
                    for (sq2 in 0 until 64) {
                        val p2 = board[sq2]
                        if (whiteAhead && p2 < 0 || !whiteAhead && p2 > 0) {
                            val r2 = sq2 / 8; val c2 = sq2 % 8
                            minD = min(minD, max(abs(r1 - r2), abs(c1 - c2)))
                            // Drive enemy pieces away from center / double-corner escape
                            val centerDist = abs(r2 - 3) + abs(c2 - 3)
                            edgeDrive += centerDist * 3
                        }
                    }
                    distSum += (8 - minD) * 10
                }
            }
            if (whiteAhead) score += distSum + edgeDrive else score -= distSum + edgeDrive
        }

        // Small tempo bonus for side to move
        val finalScore = if (whiteTurn) score + 6 else -score + 6
        return finalScore
    }
}
