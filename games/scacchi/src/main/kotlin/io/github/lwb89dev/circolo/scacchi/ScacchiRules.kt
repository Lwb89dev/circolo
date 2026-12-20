package io.github.lwb89dev.circolo.scacchi

import io.github.lwb89dev.circolo.board.BoardStyle
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Complete FIDE Chess rules engine.
 * Board indexing: 0..63 where row = sq / 8 (0 = rank 8 / Black back rank, 7 = rank 1 / White back rank),
 * col = sq % 8 (0 = file a, 7 = file h).
 * Pieces: 0 empty; +1..+6 White (P, N, B, R, Q, K); -1..-6 Black (p, n, b, r, q, k).
 */

const val CHESS_EMPTY = 0
const val CHESS_PAWN = 1
const val CHESS_KNIGHT = 2
const val CHESS_BISHOP = 3
const val CHESS_ROOK = 4
const val CHESS_QUEEN = 5
const val CHESS_KING = 6

const val CASTLE_WK = 1
const val CASTLE_WQ = 2
const val CASTLE_BK = 4
const val CASTLE_BQ = 8
const val CASTLE_ALL = CASTLE_WK or CASTLE_WQ or CASTLE_BK or CASTLE_BQ

@Serializable
data class ScacchiConfig(
    val boardStyle: BoardStyle = BoardStyle.ENDGRAIN_WALNUT_MAPLE,
    val humanWhite: Boolean = true,
    val seed: Long = 0L,
)

@Serializable
data class ScacchiMove(
    val from: Int,
    val to: Int,
    /** Promotion piece type ('q', 'r', 'b', 'n') or null. */
    val promotion: Char? = null,
) {
    fun uci(): String = buildString {
        append(('a' + from % 8))
        append(8 - from / 8)
        append(('a' + to % 8))
        append(8 - to / 8)
        if (promotion != null) append(promotion)
    }
}

@Serializable
sealed interface ScacchiAction {
    @Serializable data class Play(val move: ScacchiMove) : ScacchiAction
}

@Serializable
enum class ScacchiOutcomeReason {
    CHECKMATE,
    STALEMATE,
    DRAW_FIFTY_MOVES,
    DRAW_REPETITION,
    DRAW_INSUFFICIENT_MATERIAL,
}

@Serializable
data class ScacchiEnd(
    /** Winning seat (0 or 1), or null for draw. */
    val winnerSeat: Int?,
    val reason: ScacchiOutcomeReason,
)

@Serializable
enum class ScacchiEvent { MOVED, CAPTURED, CASTLED, PROMOTED, CHECK, ENDED }

data class ScacchiState(
    val config: ScacchiConfig,
    val board: List<Int> = initialChessBoard(),
    val whiteTurn: Boolean = true,
    val castling: Int = CASTLE_ALL,
    /** En passant target square (0..63), or -1 if none. */
    val enPassant: Int = -1,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1,
    val lastMove: ScacchiMove? = null,
    val moveHistoryUci: List<String> = emptyList(),
    /** Pieces captured BY White (positive piece types 1..5). */
    val capturedByWhite: List<Int> = emptyList(),
    /** Pieces captured BY Black (positive piece types 1..5). */
    val capturedByBlack: List<Int> = emptyList(),
    val positionCounts: Map<String, Int> = mapOf(chessPositionKey(initialChessBoard(), true, CASTLE_ALL, -1) to 1),
    val end: ScacchiEnd? = null,
) {
    val whiteSeat: Int get() = if (config.humanWhite) 0 else 1
    val blackSeat: Int get() = 1 - whiteSeat
    fun seatOf(white: Boolean): Int = if (white) whiteSeat else blackSeat
    val activeSeat: Int get() = seatOf(whiteTurn)
}

@Serializable
data class ScacchiView(
    val me: Int,
    val humanWhite: Boolean,
    val boardStyle: BoardStyle,
    val board: List<Int>,
    val whiteTurn: Boolean,
    val activeSeat: Int,
    val castling: Int,
    val enPassant: Int,
    val halfMoveClock: Int,
    val fullMoveNumber: Int,
    val inCheck: Boolean,
    val checkedKingSquare: Int?,
    val lastMove: ScacchiMove?,
    val moveHistoryUci: List<String>,
    val capturedByWhite: List<Int>,
    val capturedByBlack: List<Int>,
    val legalMoves: List<ScacchiMove>,
    val end: ScacchiEnd?,
)

fun initialChessBoard(): List<Int> {
    val back = intArrayOf(CHESS_ROOK, CHESS_KNIGHT, CHESS_BISHOP, CHESS_QUEEN, CHESS_KING, CHESS_BISHOP, CHESS_KNIGHT, CHESS_ROOK)
    return List(64) { sq ->
        val r = sq / 8
        val c = sq % 8
        when (r) {
            0 -> -back[c]
            1 -> -CHESS_PAWN
            6 -> CHESS_PAWN
            7 -> back[c]
            else -> CHESS_EMPTY
        }
    }
}

fun chessPieceChar(absPiece: Int): Char = when (absPiece) {
    CHESS_KING -> 'k'
    CHESS_QUEEN -> 'q'
    CHESS_ROOK -> 'r'
    CHESS_BISHOP -> 'b'
    CHESS_KNIGHT -> 'n'
    else -> 'p'
}

fun promoCharToType(ch: Char?): Int = when (ch?.lowercaseChar()) {
    'q' -> CHESS_QUEEN
    'r' -> CHESS_ROOK
    'b' -> CHESS_BISHOP
    'n' -> CHESS_KNIGHT
    else -> CHESS_EMPTY
}

private val KNIGHT_DR = intArrayOf(-2, -2, -1, -1, 1, 1, 2, 2)
private val KNIGHT_DC = intArrayOf(-1, 1, -2, 2, -2, 2, -1, 1)
private val KING_DR = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
private val KING_DC = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
private val BISHOP_DR = intArrayOf(-1, -1, 1, 1)
private val BISHOP_DC = intArrayOf(-1, 1, -1, 1)
private val ROOK_DR = intArrayOf(-1, 1, 0, 0)
private val ROOK_DC = intArrayOf(0, 0, -1, 1)

fun findKingSquare(board: IntArray, white: Boolean): Int {
    val target = if (white) CHESS_KING else -CHESS_KING
    for (sq in 0 until 64) if (board[sq] == target) return sq
    return -1
}

/** Returns true if [sq] is attacked by any piece belonging to [byWhite]. */
fun isSquareAttacked(board: IntArray, sq: Int, byWhite: Boolean): Boolean {
    val r = sq / 8
    val c = sq % 8
    val sign = if (byWhite) 1 else -1

    // Pawn attacks
    val pawnRow = if (byWhite) r + 1 else r - 1
    if (pawnRow in 0..7) {
        val pawn = sign * CHESS_PAWN
        if (c > 0 && board[pawnRow * 8 + c - 1] == pawn) return true
        if (c < 7 && board[pawnRow * 8 + c + 1] == pawn) return true
    }

    // Knight attacks
    val knight = sign * CHESS_KNIGHT
    for (i in 0 until 8) {
        val nr = r + KNIGHT_DR[i]
        val nc = c + KNIGHT_DC[i]
        if (nr in 0..7 && nc in 0..7 && board[nr * 8 + nc] == knight) return true
    }

    // King attacks
    val king = sign * CHESS_KING
    for (i in 0 until 8) {
        val nr = r + KING_DR[i]
        val nc = c + KING_DC[i]
        if (nr in 0..7 && nc in 0..7 && board[nr * 8 + nc] == king) return true
    }

    // Diagonal sliders (Bishop / Queen)
    val bishop = sign * CHESS_BISHOP
    val queen = sign * CHESS_QUEEN
    for (d in 0 until 4) {
        var nr = r + BISHOP_DR[d]
        var nc = c + BISHOP_DC[d]
        while (nr in 0..7 && nc in 0..7) {
            val p = board[nr * 8 + nc]
            if (p != 0) {
                if (p == bishop || p == queen) return true
                break
            }
            nr += BISHOP_DR[d]
            nc += BISHOP_DC[d]
        }
    }

    // Orthogonal sliders (Rook / Queen)
    val rook = sign * CHESS_ROOK
    for (d in 0 until 4) {
        var nr = r + ROOK_DR[d]
        var nc = c + ROOK_DC[d]
        while (nr in 0..7 && nc in 0..7) {
            val p = board[nr * 8 + nc]
            if (p != 0) {
                if (p == rook || p == queen) return true
                break
            }
            nr += ROOK_DR[d]
            nc += ROOK_DC[d]
        }
    }

    return false
}

fun isInCheck(board: IntArray, white: Boolean): Boolean {
    val kSq = findKingSquare(board, white)
    return kSq >= 0 && isSquareAttacked(board, kSq, !white)
}

internal data class ChessStepResult(
    val nextCastling: Int,
    val nextEnPassant: Int,
    val capturedType: Int,
    val wasCastle: Boolean,
    val wasPromotion: Boolean,
    val wasPawnMove: Boolean,
)

internal fun applyMoveUnchecked(
    board: IntArray,
    move: ScacchiMove,
    whiteTurn: Boolean,
    castling: Int,
    enPassant: Int,
): ChessStepResult {
    val piece = board[move.from]
    val absType = abs(piece)
    var captured = abs(board[move.to])
    var nextCastling = castling
    var nextEp = -1
    var wasCastle = false
    var wasPromo = false

    board[move.from] = CHESS_EMPTY

    // En passant capture
    if (absType == CHESS_PAWN && move.to == enPassant) {
        val capSq = if (whiteTurn) move.to + 8 else move.to - 8
        captured = abs(board[capSq])
        board[capSq] = CHESS_EMPTY
    }

    // Double pawn push sets en passant target square
    if (absType == CHESS_PAWN && abs(move.to - move.from) == 16) {
        nextEp = (move.from + move.to) / 2
    }

    // Castling rook shift
    if (absType == CHESS_KING && abs(move.to - move.from) == 2) {
        wasCastle = true
        when (move.to) {
            62 -> { board[63] = CHESS_EMPTY; board[61] = CHESS_ROOK }   // White O-O
            58 -> { board[56] = CHESS_EMPTY; board[59] = CHESS_ROOK }   // White O-O-O
            6 -> { board[7] = CHESS_EMPTY; board[5] = -CHESS_ROOK }     // Black O-O
            2 -> { board[0] = CHESS_EMPTY; board[3] = -CHESS_ROOK }     // Black O-O-O
        }
    }

    // Promotion or normal placement
    val placed = if (absType == CHESS_PAWN && (move.to / 8 == 0 || move.to / 8 == 7)) {
        wasPromo = true
        val pt = promoCharToType(move.promotion).takeIf { it != 0 } ?: CHESS_QUEEN
        if (whiteTurn) pt else -pt
    } else {
        piece
    }
    board[move.to] = placed

    // Update castling rights when king or rook moves or rook is captured
    if (move.from == 60 || move.to == 60) nextCastling = nextCastling and (CASTLE_WK or CASTLE_WQ).inv()
    if (move.from == 4 || move.to == 4) nextCastling = nextCastling and (CASTLE_BK or CASTLE_BQ).inv()
    if (move.from == 63 || move.to == 63) nextCastling = nextCastling and CASTLE_WK.inv()
    if (move.from == 56 || move.to == 56) nextCastling = nextCastling and CASTLE_WQ.inv()
    if (move.from == 7 || move.to == 7) nextCastling = nextCastling and CASTLE_BK.inv()
    if (move.from == 0 || move.to == 0) nextCastling = nextCastling and CASTLE_BQ.inv()

    return ChessStepResult(nextCastling, nextEp, captured, wasCastle, wasPromo, absType == CHESS_PAWN)
}

/** Generates all strictly legal FIDE chess moves for [whiteTurn]. */
fun generateLegalChessMoves(
    board: IntArray,
    whiteTurn: Boolean,
    castling: Int,
    enPassant: Int,
): List<ScacchiMove> {
    val pseudo = ArrayList<ScacchiMove>(44)
    val sign = if (whiteTurn) 1 else -1

    for (sq in 0 until 64) {
        val p = board[sq]
        if (p == 0 || (p > 0) != whiteTurn) continue
        val r = sq / 8
        val c = sq % 8
        when (abs(p)) {
            CHESS_PAWN -> {
                val dir = if (whiteTurn) -1 else 1
                val startRow = if (whiteTurn) 6 else 1
                val promoRow = if (whiteTurn) 0 else 7
                val nr = r + dir
                if (nr in 0..7) {
                    val fwd = nr * 8 + c
                    if (board[fwd] == 0) {
                        if (nr == promoRow) {
                            for (pr in charArrayOf('q', 'r', 'b', 'n')) pseudo.add(ScacchiMove(sq, fwd, pr))
                        } else {
                            pseudo.add(ScacchiMove(sq, fwd))
                            if (r == startRow) {
                                val fwd2 = (r + dir * 2) * 8 + c
                                if (board[fwd2] == 0) pseudo.add(ScacchiMove(sq, fwd2))
                            }
                        }
                    }
                    // Diagonal captures & en passant
                    for (dc in intArrayOf(-1, 1)) {
                        val nc = c + dc
                        if (nc in 0..7) {
                            val capSq = nr * 8 + nc
                            val target = board[capSq]
                            if ((target != 0 && (target > 0) != whiteTurn) || capSq == enPassant) {
                                if (nr == promoRow) {
                                    for (pr in charArrayOf('q', 'r', 'b', 'n')) pseudo.add(ScacchiMove(sq, capSq, pr))
                                } else {
                                    pseudo.add(ScacchiMove(sq, capSq))
                                }
                            }
                        }
                    }
                }
            }
            CHESS_KNIGHT -> {
                for (i in 0 until 8) {
                    val nr = r + KNIGHT_DR[i]; val nc = c + KNIGHT_DC[i]
                    if (nr in 0..7 && nc in 0..7) {
                        val to = nr * 8 + nc
                        if (board[to] * sign <= 0) pseudo.add(ScacchiMove(sq, to))
                    }
                }
            }
            CHESS_BISHOP -> addSliderMoves(board, sq, r, c, sign, BISHOP_DR, BISHOP_DC, pseudo)
            CHESS_ROOK -> addSliderMoves(board, sq, r, c, sign, ROOK_DR, ROOK_DC, pseudo)
            CHESS_QUEEN -> {
                addSliderMoves(board, sq, r, c, sign, BISHOP_DR, BISHOP_DC, pseudo)
                addSliderMoves(board, sq, r, c, sign, ROOK_DR, ROOK_DC, pseudo)
            }
            CHESS_KING -> {
                for (i in 0 until 8) {
                    val nr = r + KING_DR[i]; val nc = c + KING_DC[i]
                    if (nr in 0..7 && nc in 0..7) {
                        val to = nr * 8 + nc
                        if (board[to] * sign <= 0) pseudo.add(ScacchiMove(sq, to))
                    }
                }
                // Castling
                if (whiteTurn && sq == 60 && !isSquareAttacked(board, 60, false)) {
                    if ((castling and CASTLE_WK) != 0 &&
                        board[61] == 0 && board[62] == 0 && board[63] == CHESS_ROOK &&
                        !isSquareAttacked(board, 61, false) && !isSquareAttacked(board, 62, false)
                    ) pseudo.add(ScacchiMove(60, 62))
                    if ((castling and CASTLE_WQ) != 0 &&
                        board[59] == 0 && board[58] == 0 && board[57] == 0 && board[56] == CHESS_ROOK &&
                        !isSquareAttacked(board, 59, false) && !isSquareAttacked(board, 58, false)
                    ) pseudo.add(ScacchiMove(60, 58))
                } else if (!whiteTurn && sq == 4 && !isSquareAttacked(board, 4, true)) {
                    if ((castling and CASTLE_BK) != 0 &&
                        board[5] == 0 && board[6] == 0 && board[7] == -CHESS_ROOK &&
                        !isSquareAttacked(board, 5, true) && !isSquareAttacked(board, 6, true)
                    ) pseudo.add(ScacchiMove(4, 6))
                    if ((castling and CASTLE_BQ) != 0 &&
                        board[3] == 0 && board[2] == 0 && board[1] == 0 && board[0] == -CHESS_ROOK &&
                        !isSquareAttacked(board, 3, true) && !isSquareAttacked(board, 2, true)
                    ) pseudo.add(ScacchiMove(4, 2))
                }
            }
        }
    }

    val legal = ArrayList<ScacchiMove>(pseudo.size)
    for (m in pseudo) {
        val copy = board.copyOf()
        applyMoveUnchecked(copy, m, whiteTurn, castling, enPassant)
        if (!isInCheck(copy, whiteTurn)) legal.add(m)
    }
    return legal
}

private fun addSliderMoves(
    board: IntArray,
    sq: Int,
    r: Int,
    c: Int,
    sign: Int,
    drs: IntArray,
    dcs: IntArray,
    out: MutableList<ScacchiMove>,
) {
    for (d in 0 until 4) {
        var nr = r + drs[d]
        var nc = c + dcs[d]
        while (nr in 0..7 && nc in 0..7) {
            val to = nr * 8 + nc
            val t = board[to]
            if (t == 0) {
                out.add(ScacchiMove(sq, to))
            } else {
                if (t * sign < 0) out.add(ScacchiMove(sq, to))
                break
            }
            nr += drs[d]
            nc += dcs[d]
        }
    }
}

fun isInsufficientMaterial(board: IntArray): Boolean {
    var minors = 0
    var bishopColorSum = -1
    var sameColorBishops = true
    for (sq in 0 until 64) {
        val a = abs(board[sq])
        if (a == CHESS_EMPTY || a == CHESS_KING) continue
        if (a == CHESS_PAWN || a == CHESS_ROOK || a == CHESS_QUEEN) return false
        minors++
        if (a == CHESS_BISHOP) {
            val col = ((sq / 8) + (sq % 8)) and 1
            if (bishopColorSum == -1) bishopColorSum = col
            else if (bishopColorSum != col) sameColorBishops = false
        } else {
            // Knight present
            sameColorBishops = false
        }
        if (minors > 2) return false
    }
    // K vs K, K+N vs K, K+B vs K, or K+B vs K+B on same-colored squares
    return minors <= 1 || (minors == 2 && sameColorBishops)
}

private fun chessPositionKey(board: List<Int>, whiteTurn: Boolean, castling: Int, enPassant: Int): String =
    buildString(72) {
        for (p in board) {
            append(
                when (p) {
                    1 -> 'P'; 2 -> 'N'; 3 -> 'B'; 4 -> 'R'; 5 -> 'Q'; 6 -> 'K'
                    -1 -> 'p'; -2 -> 'n'; -3 -> 'b'; -4 -> 'r'; -5 -> 'q'; -6 -> 'k'
                    else -> '.'
                },
            )
        }
        append(if (whiteTurn) 'w' else 'b')
        append(castling)
        append(':')
        append(if (enPassant >= 0) enPassant else -1)
    }

object ScacchiRules : GameRules<ScacchiState, ScacchiAction, ScacchiEvent, ScacchiView> {
    override val rulesId: String = "scacchi-fide/1"

    override fun actor(state: ScacchiState): Actor =
        if (state.end != null) Actor.Nobody else Actor.Player(state.activeSeat)

    override fun legalActions(state: ScacchiState): List<ScacchiAction> {
        if (state.end != null) return emptyList()
        return generateLegalChessMoves(state.board.toIntArray(), state.whiteTurn, state.castling, state.enPassant)
            .map { ScacchiAction.Play(it) }
    }

    override fun apply(state: ScacchiState, action: ScacchiAction): Outcome<ScacchiState, ScacchiEvent> {
        if (state.end != null) return Outcome.Rejected(RuleViolation("game_over"))
        val move = (action as ScacchiAction.Play).move
        val arr = state.board.toIntArray()
        val legal = generateLegalChessMoves(arr, state.whiteTurn, state.castling, state.enPassant)
        if (move !in legal) return Outcome.Rejected(RuleViolation("illegal_move"))

        val step = applyMoveUnchecked(arr, move, state.whiteTurn, state.castling, state.enPassant)
        val nextBoard = arr.toList()
        val nextWhiteTurn = !state.whiteTurn
        val nextHalf = if (step.wasPawnMove || step.capturedType != 0) 0 else state.halfMoveClock + 1
        val nextFull = if (!state.whiteTurn) state.fullMoveNumber + 1 else state.fullMoveNumber

        val nextCapWhite = if (state.whiteTurn && step.capturedType != 0) state.capturedByWhite + step.capturedType else state.capturedByWhite
        val nextCapBlack = if (!state.whiteTurn && step.capturedType != 0) state.capturedByBlack + step.capturedType else state.capturedByBlack

        val events = mutableListOf<ScacchiEvent>()
        events.add(
            when {
                step.wasCastle -> ScacchiEvent.CASTLED
                step.capturedType != 0 -> ScacchiEvent.CAPTURED
                else -> ScacchiEvent.MOVED
            },
        )
        if (step.wasPromotion) events.add(ScacchiEvent.PROMOTED)

        val oppInCheck = isInCheck(arr, nextWhiteTurn)
        if (oppInCheck) events.add(ScacchiEvent.CHECK)

        val oppLegal = generateLegalChessMoves(arr, nextWhiteTurn, step.nextCastling, step.nextEnPassant)
        val key = chessPositionKey(nextBoard, nextWhiteTurn, step.nextCastling, step.nextEnPassant)
        val repCount = (state.positionCounts[key] ?: 0) + 1
        val nextCounts = state.positionCounts + (key to repCount)

        val end: ScacchiEnd? = when {
            oppLegal.isEmpty() && oppInCheck -> ScacchiEnd(state.seatOf(state.whiteTurn), ScacchiOutcomeReason.CHECKMATE)
            oppLegal.isEmpty() -> ScacchiEnd(null, ScacchiOutcomeReason.STALEMATE)
            isInsufficientMaterial(arr) -> ScacchiEnd(null, ScacchiOutcomeReason.DRAW_INSUFFICIENT_MATERIAL)
            repCount >= 3 -> ScacchiEnd(null, ScacchiOutcomeReason.DRAW_REPETITION)
            nextHalf >= 100 -> ScacchiEnd(null, ScacchiOutcomeReason.DRAW_FIFTY_MOVES)
            else -> null
        }
        if (end != null) events.add(ScacchiEvent.ENDED)

        return Outcome.Accepted(
            state.copy(
                board = nextBoard,
                whiteTurn = nextWhiteTurn,
                castling = step.nextCastling,
                enPassant = step.nextEnPassant,
                halfMoveClock = nextHalf,
                fullMoveNumber = nextFull,
                lastMove = move,
                moveHistoryUci = state.moveHistoryUci + move.uci(),
                capturedByWhite = nextCapWhite,
                capturedByBlack = nextCapBlack,
                positionCounts = nextCounts,
                end = end,
            ),
            events,
        )
    }

    override fun observe(state: ScacchiState, seat: Int): ScacchiView {
        val arr = state.board.toIntArray()
        val inCheck = isInCheck(arr, state.whiteTurn)
        return ScacchiView(
            me = seat,
            humanWhite = state.config.humanWhite,
            boardStyle = state.config.boardStyle,
            board = state.board,
            whiteTurn = state.whiteTurn,
            activeSeat = state.activeSeat,
            castling = state.castling,
            enPassant = state.enPassant,
            halfMoveClock = state.halfMoveClock,
            fullMoveNumber = state.fullMoveNumber,
            inCheck = inCheck,
            checkedKingSquare = if (inCheck) findKingSquare(arr, state.whiteTurn) else null,
            lastMove = state.lastMove,
            moveHistoryUci = state.moveHistoryUci,
            capturedByWhite = state.capturedByWhite,
            capturedByBlack = state.capturedByBlack,
            legalMoves = if (state.end == null && state.activeSeat == seat) {
                generateLegalChessMoves(arr, state.whiteTurn, state.castling, state.enPassant)
            } else {
                emptyList()
            },
            end = state.end,
        )
    }

    override fun deck(state: ScacchiState): List<Card> = emptyList()
    override fun shuffleCount(state: ScacchiState): Int = 0
    override fun dealAction(order: List<CardId>): ScacchiAction = error("Scacchi uses no deck")
    override fun zones(state: ScacchiState): Map<String, List<Card>> = emptyMap()
}
