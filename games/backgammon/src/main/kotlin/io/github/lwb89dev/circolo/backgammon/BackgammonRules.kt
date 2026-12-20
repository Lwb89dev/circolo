package io.github.lwb89dev.circolo.backgammon

import io.github.lwb89dev.circolo.board.BoardStyle
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation
import io.github.lwb89dev.circolo.engine.SplitMix64
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Standard Backgammon rules engine.
 *
 * Board array `points` has length 26 (indices 1..24 are the 24 points; 0 and 25 are off/bar sentinels):
 * - Positive values = White checkers (Seat 0), moving 24 -> 1 and bearing off to 0. Bar = 25.
 * - Negative values = Black checkers (Seat 1), moving 1 -> 24 and bearing off to 25. Bar = 0.
 *
 * Enforces:
 * - Mandatory re-entry from the bar before any other move
 * - Hitting single enemy blots onto the bar
 * - Bearing off only when all remaining checkers are in the home board (exact die or higher die from highest occupied point)
 * - Maximum-dice usage rule & higher-die rule when only one of two distinct dice can be used
 * - Gammon (2 pts) and Backgammon (3 pts) scoring across single games or 3/5-point matches
 */

const val BG_WHITE_BAR = 25
const val BG_WHITE_OFF = 0
const val BG_BLACK_BAR = 0
const val BG_BLACK_OFF = 25

@Serializable
data class BackgammonConfig(
    val boardStyle: BoardStyle = BoardStyle.ENDGRAIN_WALNUT_MAPLE,
    val targetPoints: Int = 1,
    val seed: Long = 0L,
)

@Serializable
data class BackgammonStep(
    /** Origin point (1..24), or 25 (White bar) / 0 (Black bar). */
    val from: Int,
    /** Destination point (1..24), or 0 (White bear-off) / 25 (Black bear-off). */
    val to: Int,
    /** Die face consumed (1..6). */
    val die: Int,
)

@Serializable
sealed interface BackgammonAction {
    @Serializable data class Move(val step: BackgammonStep) : BackgammonAction
    @Serializable data object Pass : BackgammonAction
    @Serializable data object NextGame : BackgammonAction
}

@Serializable
enum class BackgammonWinKind(val points: Int) {
    SINGLE(1),
    GAMMON(2),
    BACKGAMMON(3),
}

@Serializable
data class BackgammonGameEnd(
    val winnerSeat: Int,
    val kind: BackgammonWinKind,
    val matchOver: Boolean,
)

@Serializable
enum class BackgammonEvent { MOVED, HIT, BORNE_OFF, PASSED, GAME_ENDED, MATCH_ENDED }

data class BackgammonState(
    val config: BackgammonConfig,
    val points: List<Int>,
    val barWhite: Int,
    val barBlack: Int,
    val offWhite: Int,
    val offBlack: Int,
    val whiteTurn: Boolean,
    val rolledDice: List<Int>,
    val remainingDice: List<Int>,
    val rollCounter: Int,
    val scores: List<Int>,
    val gameNumber: Int,
    val lastStep: BackgammonStep?,
    val gameEnd: BackgammonGameEnd?,
) {
    val activeSeat: Int get() = if (whiteTurn) 0 else 1
    val matchOver: Boolean get() = gameEnd?.matchOver == true
}

@Serializable
data class BackgammonView(
    val me: Int,
    val boardStyle: BoardStyle,
    val targetPoints: Int,
    val points: List<Int>,
    val barWhite: Int,
    val barBlack: Int,
    val offWhite: Int,
    val offBlack: Int,
    val whiteTurn: Boolean,
    val activeSeat: Int,
    val rolledDice: List<Int>,
    val remainingDice: List<Int>,
    val scores: List<Int>,
    val gameNumber: Int,
    val pipWhite: Int,
    val pipBlack: Int,
    val lastStep: BackgammonStep?,
    val legalSteps: List<BackgammonStep>,
    val mustPass: Boolean,
    val gameEnd: BackgammonGameEnd?,
)

fun initialBackgammonPoints(): List<Int> {
    val pts = IntArray(26)
    // White (+): 2 on 24, 5 on 13, 3 on 8, 5 on 6
    pts[24] = 2
    pts[13] = 5
    pts[8] = 3
    pts[6] = 5
    // Black (-): symmetric
    pts[1] = -2
    pts[12] = -5
    pts[17] = -3
    pts[19] = -5
    return pts.toList()
}

fun pipCount(points: IntArray, barWhite: Int, barBlack: Int, white: Boolean): Int {
    var sum = if (white) barWhite * 25 else barBlack * 25
    for (pt in 1..24) {
        val c = points[pt]
        if (white && c > 0) sum += c * pt
        else if (!white && c < 0) sum += (-c) * (25 - pt)
    }
    return sum
}

fun pipCount(points: List<Int>, barWhite: Int, barBlack: Int, white: Boolean): Int {
    var sum = if (white) barWhite * 25 else barBlack * 25
    for (pt in 1..24) {
        val c = points[pt]
        if (white && c > 0) sum += c * pt
        else if (!white && c < 0) sum += (-c) * (25 - pt)
    }
    return sum
}

internal fun rollDiceDeterministic(seed: Long, counter: Int, opening: Boolean): Pair<Int, Int> {
    val rng = SplitMix64(seed xor ((counter + 1L) * -7046029254386353131L))
    var d1 = rng.nextInt(6) + 1
    var d2 = rng.nextInt(6) + 1
    if (opening) {
        while (d1 == d2) {
            d1 = rng.nextInt(6) + 1
            d2 = rng.nextInt(6) + 1
        }
    }
    return d1 to d2
}

fun diceListOf(d1: Int, d2: Int): List<Int> =
    if (d1 == d2) listOf(d1, d1, d1, d1) else listOf(d1, d2)

fun initialBackgammonState(config: BackgammonConfig, scores: List<Int> = listOf(0, 0), gameNumber: Int = 1, rollBase: Int = 0): BackgammonState {
    val (d1, d2) = rollDiceDeterministic(config.seed, rollBase, opening = true)
    val whiteStarts = d1 > d2
    val dice = listOf(d1, d2)
    return BackgammonState(
        config = config,
        points = initialBackgammonPoints(),
        barWhite = 0,
        barBlack = 0,
        offWhite = 0,
        offBlack = 0,
        whiteTurn = whiteStarts,
        rolledDice = dice,
        remainingDice = dice,
        rollCounter = rollBase + 1,
        scores = scores,
        gameNumber = gameNumber,
        lastStep = null,
        gameEnd = null,
    )
}

/** Fast mutable position snapshot used by move generation and the Expectiminimax AI. */
data class BgBoard(
    val points: IntArray,
    var barWhite: Int,
    var barBlack: Int,
    var offWhite: Int,
    var offBlack: Int,
) {
    fun copy(): BgBoard = BgBoard(points.copyOf(), barWhite, barBlack, offWhite, offBlack)

    fun canBearOff(white: Boolean): Boolean {
        if (white) {
            if (barWhite > 0) return false
            for (pt in 7..24) if (points[pt] > 0) return false
            return true
        } else {
            if (barBlack > 0) return false
            for (pt in 1..18) if (points[pt] < 0) return false
            return true
        }
    }

    /** Highest occupied point in home board: 1..6 for White (distance to off), 1..6 for Black (25 - pt). */
    fun highestHomeDist(white: Boolean): Int {
        if (white) {
            for (pt in 6 downTo 1) if (points[pt] > 0) return pt
            return 0
        } else {
            for (pt in 19..24) if (points[pt] < 0) return 25 - pt
            return 0
        }
    }

    /** Generates all legal single-die steps for [die] given [white] to move. */
    fun singleDieSteps(white: Boolean, die: Int, out: MutableList<BackgammonStep>) {
        if (white) {
            if (barWhite > 0) {
                val dest = 25 - die
                if (points[dest] >= -1) out.add(BackgammonStep(BG_WHITE_BAR, dest, die))
                return
            }
            val bearOff = canBearOff(true)
            val highest = if (bearOff) highestHomeDist(true) else 0
            for (pt in 24 downTo 1) {
                if (points[pt] <= 0) continue
                val dest = pt - die
                if (dest >= 1) {
                    if (points[dest] >= -1) out.add(BackgammonStep(pt, dest, die))
                } else if (bearOff && (dest == 0 || pt == highest)) {
                    out.add(BackgammonStep(pt, BG_WHITE_OFF, die))
                }
            }
        } else {
            if (barBlack > 0) {
                val dest = die
                if (points[dest] <= 1) out.add(BackgammonStep(BG_BLACK_BAR, dest, die))
                return
            }
            val bearOff = canBearOff(false)
            val highest = if (bearOff) highestHomeDist(false) else 0
            for (pt in 1..24) {
                if (points[pt] >= 0) continue
                val dest = pt + die
                if (dest <= 24) {
                    if (points[dest] <= 1) out.add(BackgammonStep(pt, dest, die))
                } else if (bearOff && (dest == 25 || (25 - pt) == highest)) {
                    out.add(BackgammonStep(pt, BG_BLACK_OFF, die))
                }
            }
        }
    }

    /** Applies [step] in place; returns true if an opponent blot was hit. */
    fun applyStep(white: Boolean, step: BackgammonStep): Boolean {
        var hit = false
        if (white) {
            if (step.from == BG_WHITE_BAR) barWhite-- else points[step.from]--
            if (step.to == BG_WHITE_OFF) {
                offWhite++
            } else {
                if (points[step.to] == -1) {
                    points[step.to] = 0
                    barBlack++
                    hit = true
                }
                points[step.to]++
            }
        } else {
            if (step.from == BG_BLACK_BAR) barBlack-- else points[step.from]++
            if (step.to == BG_BLACK_OFF) {
                offBlack++
            } else {
                if (points[step.to] == 1) {
                    points[step.to] = 0
                    barWhite++
                    hit = true
                }
                points[step.to]--
            }
        }
        return hit
    }

    /** Fast canonical board key for deduplicating equivalent turn outcomes. */
    fun canonicalKey(): Long {
        var h = (barWhite.toLong() * 31 + barBlack) * 31 + offWhite * 17 + offBlack
        for (i in 1..24) {
            h = h * 37L + (points[i] + 16)
        }
        return h
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BgBoard) return false
        return barWhite == other.barWhite && barBlack == other.barBlack &&
            offWhite == other.offWhite && offBlack == other.offBlack &&
            points.contentEquals(other.points)
    }

    override fun hashCode(): Int {
        var r = points.contentHashCode()
        r = 31 * r + barWhite
        r = 31 * r + barBlack
        r = 31 * r + offWhite
        r = 31 * r + offBlack
        return r
    }
}

data class BgTurnCandidate(
    val steps: List<BackgammonStep>,
    val result: BgBoard,
)

/**
 * Generates all unique-outcome maximal legal complete turn sequences for [white] given [remainingDice].
 * Automatically enforces:
 *  - Using the maximum possible number of dice
 *  - When only 1 of 2 distinct dice can be used, forcing the higher die
 */
fun generateMaximalTurns(board: BgBoard, white: Boolean, remainingDice: List<Int>): List<BgTurnCandidate> {
    if (remainingDice.isEmpty()) return emptyList()

    val isDouble = remainingDice.size >= 2 && remainingDice.all { it == remainingDice[0] }
    val rawSequences = ArrayList<Pair<List<BackgammonStep>, BgBoard>>(32)
    var maxUsed = 0

    fun dfs(cur: BgBoard, diceLeft: List<Int>, path: List<BackgammonStep>, minFromDouble: Int) {
        if (diceLeft.isEmpty() || (white && cur.offWhite == 15) || (!white && cur.offBlack == 15)) {
            if (path.isNotEmpty()) {
                if (path.size > maxUsed) {
                    maxUsed = path.size
                    rawSequences.clear()
                    rawSequences.add(path to cur.copy())
                } else if (path.size == maxUsed) {
                    rawSequences.add(path to cur.copy())
                }
            }
            return
        }

        val triedDice = HashSet<Int>(2)
        var anyMove = false
        for (idx in diceLeft.indices) {
            val die = diceLeft[idx]
            if (!triedDice.add(die)) continue
            val steps = ArrayList<BackgammonStep>(16)
            cur.singleDieSteps(white, die, steps)
            if (steps.isEmpty()) continue
            val nextDice = diceLeft.toMutableList().apply { removeAt(idx) }
            for (st in steps) {
                // For doubles, prune symmetric permutations by ordering origin squares when bar is empty
                if (isDouble && minFromDouble >= 0 && st.from != BG_WHITE_BAR && st.from != BG_BLACK_BAR) {
                    if (white && st.from > minFromDouble) continue
                    if (!white && st.from < minFromDouble) continue
                }
                anyMove = true
                val nextBoard = cur.copy()
                nextBoard.applyStep(white, st)
                val nextMin = if (isDouble && (st.from != BG_WHITE_BAR && st.from != BG_BLACK_BAR)) st.from else -1
                dfs(nextBoard, nextDice, path + st, nextMin)
            }
        }

        if (!anyMove && path.isNotEmpty()) {
            if (path.size > maxUsed) {
                maxUsed = path.size
                rawSequences.clear()
                rawSequences.add(path to cur.copy())
            } else if (path.size == maxUsed) {
                rawSequences.add(path to cur.copy())
            }
        }
    }

    dfs(board, remainingDice, emptyList(), -1)
    if (rawSequences.isEmpty()) return emptyList()

    // Official Backgammon rule: if only 1 of 2 distinct dice can be played, you MUST play the higher die!
    val filtered = if (maxUsed == 1 && remainingDice.size == 2 && remainingDice[0] != remainingDice[1]) {
        val high = maxOf(remainingDice[0], remainingDice[1])
        val highOnly = rawSequences.filter { it.first[0].die == high }
        highOnly.ifEmpty { rawSequences }
    } else {
        rawSequences
    }

    // Deduplicate by final resulting board while preserving first-step variety?
    // For AI search we deduplicate by resulting board; for legal first-step validation we keep all distinct first steps!
    val byBoard = LinkedHashMap<BgBoard, List<BackgammonStep>>(filtered.size)
    for ((seq, res) in filtered) {
        if (res !in byBoard) byBoard[res] = seq
    }
    return byBoard.entries.map { BgTurnCandidate(it.value, it.key) }
}

/** Returns all distinct legal single steps that begin a maximal legal turn from the current [remainingDice]. */
fun generateLegalSteps(board: BgBoard, white: Boolean, remainingDice: List<Int>): List<BackgammonStep> {
    if (remainingDice.isEmpty()) return emptyList()
    val rawSequences = ArrayList<List<BackgammonStep>>(48)
    var maxUsed = 0

    fun dfs(cur: BgBoard, diceLeft: List<Int>, path: List<BackgammonStep>) {
        if (diceLeft.isEmpty() || (white && cur.offWhite == 15) || (!white && cur.offBlack == 15)) {
            if (path.isNotEmpty()) {
                if (path.size > maxUsed) {
                    maxUsed = path.size
                    rawSequences.clear()
                    rawSequences.add(path)
                } else if (path.size == maxUsed) {
                    rawSequences.add(path)
                }
            }
            return
        }
        val tried = HashSet<Int>(2)
        var any = false
        for (i in diceLeft.indices) {
            val die = diceLeft[i]
            if (!tried.add(die)) continue
            val steps = ArrayList<BackgammonStep>(16)
            cur.singleDieSteps(white, die, steps)
            if (steps.isEmpty()) continue
            val nextDice = diceLeft.toMutableList().apply { removeAt(i) }
            for (st in steps) {
                any = true
                val nextBoard = cur.copy()
                nextBoard.applyStep(white, st)
                dfs(nextBoard, nextDice, path + st)
            }
        }
        if (!any && path.isNotEmpty()) {
            if (path.size > maxUsed) {
                maxUsed = path.size
                rawSequences.clear()
                rawSequences.add(path)
            } else if (path.size == maxUsed) {
                rawSequences.add(path)
            }
        }
    }

    dfs(board, remainingDice, emptyList())
    if (rawSequences.isEmpty()) return emptyList()

    val filtered = if (maxUsed == 1 && remainingDice.size == 2 && remainingDice[0] != remainingDice[1]) {
        val high = maxOf(remainingDice[0], remainingDice[1])
        val highOnly = rawSequences.filter { it[0].die == high }
        highOnly.ifEmpty { rawSequences }
    } else {
        rawSequences
    }

    val seen = LinkedHashSet<BackgammonStep>()
    for (seq in filtered) seen.add(seq[0])
    return seen.toList()
}

private fun winKindFor(board: BgBoard, whiteWon: Boolean): BackgammonWinKind {
    if (whiteWon) {
        if (board.offBlack > 0) return BackgammonWinKind.SINGLE
        val blackInWhiteHomeOrBar = board.barBlack > 0 || (1..6).any { board.points[it] < 0 }
        return if (blackInWhiteHomeOrBar) BackgammonWinKind.BACKGAMMON else BackgammonWinKind.GAMMON
    } else {
        if (board.offWhite > 0) return BackgammonWinKind.SINGLE
        val whiteInBlackHomeOrBar = board.barWhite > 0 || (19..24).any { board.points[it] > 0 }
        return if (whiteInBlackHomeOrBar) BackgammonWinKind.BACKGAMMON else BackgammonWinKind.GAMMON
    }
}

object BackgammonRules : GameRules<BackgammonState, BackgammonAction, BackgammonEvent, BackgammonView> {
    override val rulesId: String = "backgammon/1"

    override fun actor(state: BackgammonState): Actor = when {
        state.matchOver -> Actor.Nobody
        state.gameEnd != null -> Actor.Player(0) // Human taps Next Game between match games
        else -> Actor.Player(state.activeSeat)
    }

    override fun legalActions(state: BackgammonState): List<BackgammonAction> {
        if (state.matchOver) return emptyList()
        if (state.gameEnd != null) return listOf(BackgammonAction.NextGame)
        val b = BgBoard(state.points.toIntArray(), state.barWhite, state.barBlack, state.offWhite, state.offBlack)
        val steps = generateLegalSteps(b, state.whiteTurn, state.remainingDice)
        return if (steps.isEmpty()) listOf(BackgammonAction.Pass) else steps.map { BackgammonAction.Move(it) }
    }

    override fun apply(state: BackgammonState, action: BackgammonAction): Outcome<BackgammonState, BackgammonEvent> {
        if (state.matchOver) return Outcome.Rejected(RuleViolation("match_over"))

        if (state.gameEnd != null) {
            if (action != BackgammonAction.NextGame) return Outcome.Rejected(RuleViolation("game_over"))
            val next = initialBackgammonState(
                config = state.config,
                scores = state.scores,
                gameNumber = state.gameNumber + 1,
                rollBase = state.rollCounter,
            )
            return Outcome.Accepted(next, listOf(BackgammonEvent.MOVED))
        }

        val b = BgBoard(state.points.toIntArray(), state.barWhite, state.barBlack, state.offWhite, state.offBlack)
        val legalSteps = generateLegalSteps(b, state.whiteTurn, state.remainingDice)

        when (action) {
            BackgammonAction.NextGame -> return Outcome.Rejected(RuleViolation("not_ended"))
            BackgammonAction.Pass -> {
                if (legalSteps.isNotEmpty()) return Outcome.Rejected(RuleViolation("must_move"))
                val (d1, d2) = rollDiceDeterministic(state.config.seed, state.rollCounter, opening = false)
                val nextDice = diceListOf(d1, d2)
                return Outcome.Accepted(
                    state.copy(
                        whiteTurn = !state.whiteTurn,
                        rolledDice = listOf(d1, d2),
                        remainingDice = nextDice,
                        rollCounter = state.rollCounter + 1,
                        lastStep = null,
                    ),
                    listOf(BackgammonEvent.PASSED),
                )
            }
            is BackgammonAction.Move -> {
                val step = action.step
                if (step !in legalSteps) return Outcome.Rejected(RuleViolation("illegal_move"))
                val hit = b.applyStep(state.whiteTurn, step)
                val nextRemaining = state.remainingDice.toMutableList().apply {
                    val i = indexOf(step.die)
                    if (i >= 0) removeAt(i)
                }

                val events = mutableListOf(BackgammonEvent.MOVED)
                if (hit) events.add(BackgammonEvent.HIT)
                if ((state.whiteTurn && step.to == BG_WHITE_OFF) || (!state.whiteTurn && step.to == BG_BLACK_OFF)) {
                    events.add(BackgammonEvent.BORNE_OFF)
                }

                // Did current player bear off all 15 checkers?
                val wonNow = (state.whiteTurn && b.offWhite == 15) || (!state.whiteTurn && b.offBlack == 15)
                if (wonNow) {
                    val winnerSeat = state.activeSeat
                    val kind = winKindFor(b, state.whiteTurn)
                    val newScores = state.scores.toMutableList().apply { this[winnerSeat] += kind.points }
                    val matchOver = newScores[winnerSeat] >= state.config.targetPoints
                    events.add(if (matchOver) BackgammonEvent.MATCH_ENDED else BackgammonEvent.GAME_ENDED)
                    return Outcome.Accepted(
                        state.copy(
                            points = b.points.toList(),
                            barWhite = b.barWhite,
                            barBlack = b.barBlack,
                            offWhite = b.offWhite,
                            offBlack = b.offBlack,
                            remainingDice = emptyList(),
                            scores = newScores,
                            lastStep = step,
                            gameEnd = BackgammonGameEnd(winnerSeat, kind, matchOver),
                        ),
                        events,
                    )
                }

                // Check if current player still has usable dice left
                val moreSteps = if (nextRemaining.isNotEmpty()) generateLegalSteps(b, state.whiteTurn, nextRemaining) else emptyList()
                return if (moreSteps.isNotEmpty()) {
                    Outcome.Accepted(
                        state.copy(
                            points = b.points.toList(),
                            barWhite = b.barWhite,
                            barBlack = b.barBlack,
                            offWhite = b.offWhite,
                            offBlack = b.offBlack,
                            remainingDice = nextRemaining,
                            lastStep = step,
                        ),
                        events,
                    )
                } else {
                    // Turn finishes -> roll next player's dice
                    val (d1, d2) = rollDiceDeterministic(state.config.seed, state.rollCounter, opening = false)
                    val nextDice = diceListOf(d1, d2)
                    Outcome.Accepted(
                        state.copy(
                            points = b.points.toList(),
                            barWhite = b.barWhite,
                            barBlack = b.barBlack,
                            offWhite = b.offWhite,
                            offBlack = b.offBlack,
                            whiteTurn = !state.whiteTurn,
                            rolledDice = listOf(d1, d2),
                            remainingDice = nextDice,
                            rollCounter = state.rollCounter + 1,
                            lastStep = step,
                        ),
                        events,
                    )
                }
            }
        }
    }

    override fun observe(state: BackgammonState, seat: Int): BackgammonView {
        val b = BgBoard(state.points.toIntArray(), state.barWhite, state.barBlack, state.offWhite, state.offBlack)
        val myTurn = state.gameEnd == null && state.activeSeat == seat
        val legal = if (myTurn) generateLegalSteps(b, state.whiteTurn, state.remainingDice) else emptyList()
        return BackgammonView(
            me = seat,
            boardStyle = state.config.boardStyle,
            targetPoints = state.config.targetPoints,
            points = state.points,
            barWhite = state.barWhite,
            barBlack = state.barBlack,
            offWhite = state.offWhite,
            offBlack = state.offBlack,
            whiteTurn = state.whiteTurn,
            activeSeat = state.activeSeat,
            rolledDice = state.rolledDice,
            remainingDice = state.remainingDice,
            scores = state.scores,
            gameNumber = state.gameNumber,
            pipWhite = pipCount(b.points, b.barWhite, b.barBlack, true),
            pipBlack = pipCount(b.points, b.barWhite, b.barBlack, false),
            lastStep = state.lastStep,
            legalSteps = legal,
            mustPass = myTurn && legal.isEmpty(),
            gameEnd = state.gameEnd,
        )
    }

    override fun deck(state: BackgammonState): List<Card> = emptyList()
    override fun shuffleCount(state: BackgammonState): Int = 0
    override fun dealAction(order: List<CardId>): BackgammonAction = error("Backgammon uses no deck")
    override fun zones(state: BackgammonState): Map<String, List<Card>> = emptyMap()
}
