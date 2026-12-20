package io.github.lwb89dev.circolo.dama

import io.github.lwb89dev.circolo.board.BoardStyle
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation
import kotlinx.serialization.Serializable

/**
 * Italian Checkers (Dama Italiana, FID rules):
 * - 8x8 board, dark square on bottom-right: playable squares satisfy (row + col) % 2 == 0.
 * - Row 0 is Black's back rank (top), Row 7 is White's back rank (bottom).
 * - White moves first. Men move and capture diagonally forward only and CANNOT capture Kings (Dame).
 * - Kings move and capture diagonally in all four directions.
 * - Mandatory capture with full Italian priority rules:
 *   1. Maximum number of pieces captured
 *   2. Capture by a King over capture by a Man
 *   3. Maximum number of enemy Kings captured
 *   4. Earliest capture of an enemy King in the sequence
 * - Draw by 80 half-moves (40 full moves) without a man move or capture, or threefold repetition.
 */

const val DAMA_EMPTY = 0
const val DAMA_WHITE_MAN = 1
const val DAMA_WHITE_KING = 2
const val DAMA_BLACK_MAN = -1
const val DAMA_BLACK_KING = -2

@Serializable
data class DamaConfig(
    val boardStyle: BoardStyle = BoardStyle.ENDGRAIN_WALNUT_MAPLE,
    val humanWhite: Boolean = true,
    val seed: Long = 0L,
)

@Serializable
data class DamaMove(
    /** Full path of visited squares [from, hop1, ..., to]. Non-captures have size 2. */
    val path: List<Int>,
    /** Squares of enemy pieces captured in order; empty for quiet moves. */
    val captured: List<Int> = emptyList(),
) {
    val from: Int get() = path.first()
    val to: Int get() = path.last()
    val isCapture: Boolean get() = captured.isNotEmpty()
}

@Serializable
sealed interface DamaAction {
    @Serializable data class Play(val move: DamaMove) : DamaAction
}

@Serializable
enum class DamaOutcomeReason {
    NO_PIECES,
    NO_MOVES,
    DRAW_REPETITION,
    DRAW_FORTY_MOVES,
}

@Serializable
data class DamaEnd(
    /** Winning seat (0 or 1), or null for draw. */
    val winnerSeat: Int?,
    val reason: DamaOutcomeReason,
)

@Serializable
enum class DamaEvent { MOVED, CAPTURED, CROWNED, ENDED }

data class DamaState(
    val config: DamaConfig,
    val board: List<Int> = initialDamaBoard(),
    val whiteTurn: Boolean = true,
    val quietPlies: Int = 0,
    val moveCount: Int = 0,
    val lastMove: DamaMove? = null,
    val whiteCaptured: Int = 0,
    val blackCaptured: Int = 0,
    val positionCounts: Map<String, Int> = mapOf(positionKey(initialDamaBoard(), true) to 1),
    val end: DamaEnd? = null,
) {
    val whiteSeat: Int get() = if (config.humanWhite) 0 else 1
    val blackSeat: Int get() = 1 - whiteSeat
    fun seatOf(white: Boolean): Int = if (white) whiteSeat else blackSeat
    val activeSeat: Int get() = seatOf(whiteTurn)
}

@Serializable
data class DamaView(
    val me: Int,
    val humanWhite: Boolean,
    val boardStyle: BoardStyle,
    val board: List<Int>,
    val whiteTurn: Boolean,
    val activeSeat: Int,
    val moveCount: Int,
    val quietPlies: Int,
    val lastMove: DamaMove?,
    val whiteCaptured: Int,
    val blackCaptured: Int,
    val legalMoves: List<DamaMove>,
    val end: DamaEnd?,
)

fun isPlayableDamaSquare(row: Int, col: Int): Boolean =
    row in 0..7 && col in 0..7 && ((row + col) and 1) == 0

fun initialDamaBoard(): List<Int> = List(64) { sq ->
    val r = sq / 8
    val c = sq % 8
    when {
        !isPlayableDamaSquare(r, c) -> DAMA_EMPTY
        r <= 2 -> DAMA_BLACK_MAN
        r >= 5 -> DAMA_WHITE_MAN
        else -> DAMA_EMPTY
    }
}

private fun positionKey(board: List<Int>, whiteTurn: Boolean): String = buildString(33) {
    append(if (whiteTurn) 'W' else 'B')
    for (sq in 0 until 64) {
        val r = sq / 8
        val c = sq % 8
        if (((r + c) and 1) == 0) {
            append(
                when (board[sq]) {
                    DAMA_WHITE_MAN -> 'w'
                    DAMA_WHITE_KING -> 'W'
                    DAMA_BLACK_MAN -> 'b'
                    DAMA_BLACK_KING -> 'B'
                    else -> '.'
                },
            )
        }
    }
}

internal data class ScoredCapture(
    val move: DamaMove,
    val moverIsKing: Boolean,
    val kingsCaptured: Int,
    val firstKingStep: Int,
)

/**
 * Generates all legal Italian Dama moves for [whiteTurn] on [board] (size 64),
 * enforcing all four FID mandatory capture priority rules.
 */
fun generateDamaMoves(board: IntArray, whiteTurn: Boolean): List<DamaMove> {
    val captures = ArrayList<ScoredCapture>(16)
    for (sq in 0 until 64) {
        val p = board[sq]
        if (whiteTurn && p > 0 || !whiteTurn && p < 0) {
            val isKing = p == DAMA_WHITE_KING || p == DAMA_BLACK_KING
            collectCaptures(board, sq, p, isKing, whiteTurn, listOf(sq), emptyList(), 0, Int.MAX_VALUE, captures)
        }
    }
    if (captures.isNotEmpty()) {
        // Italian Dama priority:
        // 1) max total captured
        // 2) King mover beats Man mover
        // 3) max enemy Kings captured
        // 4) earliest enemy King captured (smallest firstKingStep)
        var bestCount = 0
        var bestByKing = false
        var bestKings = -1
        var bestFirstKing = Int.MAX_VALUE
        for (c in captures) {
            val cnt = c.move.captured.size
            val better = when {
                cnt != bestCount -> cnt > bestCount
                c.moverIsKing != bestByKing -> c.moverIsKing
                c.kingsCaptured != bestKings -> c.kingsCaptured > bestKings
                else -> c.firstKingStep < bestFirstKing
            }
            if (better) {
                bestCount = cnt
                bestByKing = c.moverIsKing
                bestKings = c.kingsCaptured
                bestFirstKing = c.firstKingStep
            }
        }
        val filtered = ArrayList<DamaMove>(captures.size)
        for (c in captures) {
            if (c.move.captured.size == bestCount &&
                c.moverIsKing == bestByKing &&
                c.kingsCaptured == bestKings &&
                c.firstKingStep == bestFirstKing
            ) {
                filtered.add(c.move)
            }
        }
        return filtered
    }

    val quiet = ArrayList<DamaMove>(24)
    for (sq in 0 until 64) {
        val p = board[sq]
        if (whiteTurn && p > 0 || !whiteTurn && p < 0) {
            val r = sq / 8
            val c = sq % 8
            val isKing = p == DAMA_WHITE_KING || p == DAMA_BLACK_KING
            val drStart = if (isKing || whiteTurn) -1 else 1
            val drEnd = if (isKing || !whiteTurn) 1 else -1
            var dr = drStart
            while (dr <= drEnd) {
                val nr = r + dr
                if (nr in 0..7) {
                    if (c > 0 && board[nr * 8 + c - 1] == DAMA_EMPTY) {
                        quiet.add(DamaMove(listOf(sq, nr * 8 + c - 1)))
                    }
                    if (c < 7 && board[nr * 8 + c + 1] == DAMA_EMPTY) {
                        quiet.add(DamaMove(listOf(sq, nr * 8 + c + 1)))
                    }
                }
                dr += 2
            }
        }
    }
    return quiet
}

private fun collectCaptures(
    board: IntArray,
    sq: Int,
    piece: Int,
    isKing: Boolean,
    whiteTurn: Boolean,
    path: List<Int>,
    captured: List<Int>,
    kingsCaptured: Int,
    firstKingStep: Int,
    out: MutableList<ScoredCapture>,
) {
    val r = sq / 8
    val c = sq % 8
    var extended = false
    val drStart = if (isKing || whiteTurn) -1 else 1
    val drEnd = if (isKing || !whiteTurn) 1 else -1

    var dr = drStart
    while (dr <= drEnd) {
        var dc = -1
        while (dc <= 1) {
            val mr = r + dr
            val mc = c + dc
            val lr = r + dr * 2
            val lc = c + dc * 2
            if (lr in 0..7 && lc in 0..7) {
                val midSq = mr * 8 + mc
                val landSq = lr * 8 + lc
                val midPiece = board[midSq]
                val isEnemy = if (whiteTurn) midPiece < 0 else midPiece > 0
                if (isEnemy && board[landSq] == DAMA_EMPTY && midSq !in captured) {
                    val midIsKing = midPiece == DAMA_WHITE_KING || midPiece == DAMA_BLACK_KING
                    // Italian Dama rule: a Man CANNOT capture a King!
                    if (isKing || !midIsKing) {
                        extended = true
                        val savedStart = board[sq]
                        val savedMid = board[midSq]
                        board[sq] = DAMA_EMPTY
                        board[midSq] = DAMA_EMPTY
                        board[landSq] = piece

                        val nextKings = kingsCaptured + if (midIsKing) 1 else 0
                        val nextFirstKing = if (midIsKing && firstKingStep == Int.MAX_VALUE) captured.size else firstKingStep
                        val newPath = path + landSq
                        val newCap = captured + midSq

                        // In Italian Dama, if a Man reaches the promotion row, its move ends immediately.
                        val promotedNow = !isKing && ((whiteTurn && lr == 0) || (!whiteTurn && lr == 7))
                        if (promotedNow) {
                            out.add(ScoredCapture(DamaMove(newPath, newCap), false, nextKings, nextFirstKing))
                        } else {
                            collectCaptures(board, landSq, piece, isKing, whiteTurn, newPath, newCap, nextKings, nextFirstKing, out)
                        }

                        board[sq] = savedStart
                        board[midSq] = savedMid
                        board[landSq] = DAMA_EMPTY
                    }
                }
            }
            dc += 2
        }
        dr += 2
    }

    if (!extended && captured.isNotEmpty()) {
        out.add(ScoredCapture(DamaMove(path, captured), isKing, kingsCaptured, firstKingStep))
    }
}

fun applyDamaMoveToArray(board: IntArray, move: DamaMove): Boolean {
    val piece = board[move.from]
    board[move.from] = DAMA_EMPTY
    for (cap in move.captured) {
        board[cap] = DAMA_EMPTY
    }
    val destRow = move.to / 8
    var crowned = false
    val finalPiece = when {
        piece == DAMA_WHITE_MAN && destRow == 0 -> {
            crowned = true
            DAMA_WHITE_KING
        }
        piece == DAMA_BLACK_MAN && destRow == 7 -> {
            crowned = true
            DAMA_BLACK_KING
        }
        else -> piece
    }
    board[move.to] = finalPiece
    return crowned
}

object DamaRules : GameRules<DamaState, DamaAction, DamaEvent, DamaView> {
    override val rulesId: String = "dama-italiana/1"

    override fun actor(state: DamaState): Actor =
        if (state.end != null) Actor.Nobody else Actor.Player(state.activeSeat)

    override fun legalActions(state: DamaState): List<DamaAction> {
        if (state.end != null) return emptyList()
        return generateDamaMoves(state.board.toIntArray(), state.whiteTurn).map { DamaAction.Play(it) }
    }

    override fun apply(state: DamaState, action: DamaAction): Outcome<DamaState, DamaEvent> {
        if (state.end != null) return Outcome.Rejected(RuleViolation("game_over"))
        val move = (action as DamaAction.Play).move
        val arr = state.board.toIntArray()
        val legal = generateDamaMoves(arr, state.whiteTurn)
        if (move !in legal) return Outcome.Rejected(RuleViolation("illegal_move"))

        val movedPiece = arr[move.from]
        val wasMan = movedPiece == DAMA_WHITE_MAN || movedPiece == DAMA_BLACK_MAN
        val crowned = applyDamaMoveToArray(arr, move)
        val nextBoard = arr.toList()
        val nextWhiteTurn = !state.whiteTurn
        val nextQuiet = if (wasMan || move.isCapture) 0 else state.quietPlies + 1

        val nextWhiteCaptured = state.whiteCaptured + if (!state.whiteTurn) move.captured.size else 0
        val nextBlackCaptured = state.blackCaptured + if (state.whiteTurn) move.captured.size else 0

        val events = mutableListOf(if (move.isCapture) DamaEvent.CAPTURED else DamaEvent.MOVED)
        if (crowned) events.add(DamaEvent.CROWNED)

        val key = positionKey(nextBoard, nextWhiteTurn)
        val repCount = (state.positionCounts[key] ?: 0) + 1
        val nextCounts = state.positionCounts + (key to repCount)

        // Check game end conditions for the side now to move
        val opponentHasPieces = nextBoard.any { if (nextWhiteTurn) it > 0 else it < 0 }
        val end: DamaEnd? = when {
            !opponentHasPieces -> DamaEnd(state.seatOf(state.whiteTurn), DamaOutcomeReason.NO_PIECES)
            generateDamaMoves(arr, nextWhiteTurn).isEmpty() -> DamaEnd(state.seatOf(state.whiteTurn), DamaOutcomeReason.NO_MOVES)
            repCount >= 3 -> DamaEnd(null, DamaOutcomeReason.DRAW_REPETITION)
            nextQuiet >= 80 -> DamaEnd(null, DamaOutcomeReason.DRAW_FORTY_MOVES)
            else -> null
        }
        if (end != null) events.add(DamaEvent.ENDED)

        return Outcome.Accepted(
            state.copy(
                board = nextBoard,
                whiteTurn = nextWhiteTurn,
                quietPlies = nextQuiet,
                moveCount = state.moveCount + 1,
                lastMove = move,
                whiteCaptured = nextWhiteCaptured,
                blackCaptured = nextBlackCaptured,
                positionCounts = nextCounts,
                end = end,
            ),
            events,
        )
    }

    override fun observe(state: DamaState, seat: Int): DamaView = DamaView(
        me = seat,
        humanWhite = state.config.humanWhite,
        boardStyle = state.config.boardStyle,
        board = state.board,
        whiteTurn = state.whiteTurn,
        activeSeat = state.activeSeat,
        moveCount = state.moveCount,
        quietPlies = state.quietPlies,
        lastMove = state.lastMove,
        whiteCaptured = state.whiteCaptured,
        blackCaptured = state.blackCaptured,
        legalMoves = if (state.end == null && state.activeSeat == seat) {
            generateDamaMoves(state.board.toIntArray(), state.whiteTurn)
        } else {
            emptyList()
        },
        end = state.end,
    )

    override fun deck(state: DamaState): List<Card> = emptyList()
    override fun shuffleCount(state: DamaState): Int = 0
    override fun dealAction(order: List<CardId>): DamaAction = error("Dama uses no deck")
    override fun zones(state: DamaState): Map<String, List<Card>> = emptyMap()
}
