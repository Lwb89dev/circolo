package io.github.lwb89dev.circolo.scacchi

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
 * Seven-level Chess Engine with PeSTO Tapered Evaluation, Opening Book, Zobrist TT,
 * Iterative Deepening, Aspiration Windows, PVS, Null-Move Pruning, LMR, Futility Pruning,
 * Check Extensions, and MVV-LVA Quiescence Search.
 *
 * Levels:
 *  1 (Beginner)     – 1-ply, frequent casual blunders
 *  2 (Casual)       – 2-ply with high eval jitter
 *  3 (Expert)       – 2-ply + quiescence, moderate noise
 *  4 (Master)       – 4-ply + TT + quiescence + opening book
 *  5 (Champion)     – 5-ply iterative deepening + PVS + TT + full tapered eval + book
 *  6 (Grandmaster)  – up to 7-ply iterative deepening + NMP + LMR + extensions + book
 *  7 (Extreme)      – full-strength engine: up to 12-ply ID + Aspiration + 64K TT + PVS + NMP + LMR + Futility + Mop-Up + Book
 */
fun scacchiAgent(level: Int): Agent<ScacchiView, ScacchiAction> = ScacchiEngine(level.coerceIn(1, 7))

fun scacchiAgent(difficulty: Difficulty): Agent<ScacchiView, ScacchiAction> = scacchiAgent(difficulty.level)

private const val INF = 30_000
private const val MATE_SCORE = 25_000
private const val MAX_PLY = 48
private const val TT_BITS = 16
private const val TT_SIZE = 1 shl TT_BITS
private const val TT_MASK = TT_SIZE - 1
private const val TT_EXACT = 0
private const val TT_LOWER = 1
private const val TT_UPPER = 2

// Packed move layout (Int):
// bits 0..5:   from (0..63)
// bits 6..11:  to (0..63)
// bits 12..14: promo (0 none, 2 N, 3 B, 4 R, 5 Q)
// bits 15..16: flags (0 normal, 1 ep, 2 castle, 3 double-push)
private const val FLAG_EP = 1
private const val FLAG_CASTLE = 2
private const val FLAG_DOUBLE = 3

private fun packMove(from: Int, to: Int, promo: Int = 0, flag: Int = 0): Int =
    from or (to shl 6) or (promo shl 12) or (flag shl 15)

private fun moveFrom(m: Int): Int = m and 63
private fun moveTo(m: Int): Int = (m ushr 6) and 63
private fun movePromo(m: Int): Int = (m ushr 12) and 7
private fun moveFlag(m: Int): Int = (m ushr 15) and 3

private object ChessZobrist {
    // 64 squares x 13 states (-6..+6 shifted by +6)
    val piece = LongArray(64 * 13)
    val side: Long
    val castling = LongArray(16)
    val epFile = LongArray(8)

    init {
        val rng = SplitMix64(0x5343_4143_4348_4937L)
        for (i in piece.indices) piece[i] = rng.nextLong()
        side = rng.nextLong()
        for (i in castling.indices) castling[i] = rng.nextLong()
        for (i in epFile.indices) epFile[i] = rng.nextLong()
    }
}

// ============================================================================
// TUNED PeSTO TAPERED EVALUATION TABLES (from White's perspective, index 0 = a8 .. 63 = h1)
// ============================================================================
private object PestoTables {
    val MG_VAL = intArrayOf(0, 82, 337, 365, 477, 1025, 0)
    val EG_VAL = intArrayOf(0, 94, 281, 297, 512, 936, 0)
    val PHASE_WEIGHT = intArrayOf(0, 0, 1, 1, 2, 4, 0)

    val MG_PAWN = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        98, 134, 61, 95, 68, 126, 34, -11,
        -6, 7, 26, 31, 65, 56, 25, -20,
        -14, 13, 6, 21, 23, 12, 17, -23,
        -27, -2, -5, 12, 17, 6, 10, -25,
        -26, -4, -4, -10, 3, 3, 33, -12,
        -35, -1, -20, -23, -15, 24, 38, -22,
        0, 0, 0, 0, 0, 0, 0, 0,
    )
    val EG_PAWN = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        178, 173, 158, 134, 147, 132, 165, 187,
        94, 100, 85, 67, 56, 53, 82, 84,
        32, 24, 13, 5, -2, 4, 17, 17,
        13, 9, -3, -7, -7, -8, 3, -1,
        4, 7, -6, 1, 0, -5, -1, -8,
        13, 8, 8, 10, 13, 0, 2, -7,
        0, 0, 0, 0, 0, 0, 0, 0,
    )
    val MG_KNIGHT = intArrayOf(
        -167, -89, -34, -49, 61, -97, -15, -107,
        -73, -41, 72, 36, 23, 62, 7, -17,
        -47, 60, 37, 65, 84, 129, 73, 44,
        -9, 17, 19, 53, 37, 69, 18, 22,
        -13, 4, 16, 13, 28, 19, 21, -8,
        -23, -9, 12, 10, 19, 17, 25, -16,
        -29, -53, -12, -3, -1, 18, -14, -19,
        -105, -21, -58, -33, -17, -28, -19, -23,
    )
    val EG_KNIGHT = intArrayOf(
        -58, -38, -13, -28, -31, -27, -63, -99,
        -25, -8, -25, -2, -9, -25, -24, -52,
        -24, -20, 10, 9, -1, -9, -19, -41,
        -17, 3, 22, 22, 22, 11, 8, -18,
        -18, -6, 16, 25, 16, 17, 4, -18,
        -23, -3, -1, 15, 10, -3, -20, -22,
        -42, -20, -10, -5, -2, -20, -23, -44,
        -29, -51, -23, -15, -22, -18, -50, -64,
    )
    val MG_BISHOP = intArrayOf(
        -29, 4, -82, -37, -25, -42, 7, -8,
        -26, 16, -18, -13, 30, 59, 18, -47,
        -16, 37, 43, 40, 35, 50, 37, -2,
        -4, 5, 19, 50, 37, 37, 7, -2,
        -6, 13, 13, 26, 34, 12, 10, 4,
        0, 15, 15, 15, 14, 27, 18, 10,
        4, 15, 16, 0, 7, 21, 33, 1,
        -33, -3, -14, -21, -13, -12, -39, -21,
    )
    val EG_BISHOP = intArrayOf(
        -14, -21, -11, -8, -7, -9, -17, -24,
        -8, -4, 7, -12, -3, -13, -4, -14,
        2, -8, 0, -1, -2, 6, 0, 4,
        -3, 9, 12, 9, 14, 10, 3, 2,
        -6, 3, 13, 19, 7, 10, -3, -9,
        -12, -3, 8, 10, 13, 3, -7, -15,
        -14, -18, -7, -1, 4, -9, -15, -27,
        -23, -9, -23, -5, -9, -16, -5, -17,
    )
    val MG_ROOK = intArrayOf(
        32, 42, 32, 51, 63, 9, 31, 43,
        27, 32, 58, 62, 80, 67, 26, 44,
        -5, 19, 26, 36, 17, 45, 61, 16,
        -24, -11, 7, 26, 24, 35, -8, -20,
        -36, -26, -12, -1, 9, -7, 6, -23,
        -45, -25, -16, -17, 3, 0, -5, -33,
        -44, -16, -20, -9, -1, 11, -6, -71,
        -19, -13, 1, 17, 16, 7, -37, -26,
    )
    val EG_ROOK = intArrayOf(
        13, 10, 18, 15, 12, 12, 8, 5,
        11, 13, 13, 11, -3, 3, 8, 3,
        7, 7, 7, 5, 4, -3, -5, -3,
        4, 3, 13, 1, 2, 1, -1, 2,
        3, 5, 8, 4, -5, -6, -8, -11,
        -4, 0, -5, -1, -7, -12, -8, -16,
        -6, -6, 0, 2, -9, -9, -11, -3,
        -9, 2, 3, -1, -5, -13, 4, -20,
    )
    val MG_QUEEN = intArrayOf(
        -28, 0, 29, 12, 59, 44, 43, 45,
        -24, -39, -5, 1, -16, 57, 28, 54,
        -13, -17, 7, 8, 29, 56, 47, 57,
        -27, -27, -16, -16, -1, 17, -2, 1,
        -9, -26, -9, -10, -2, -4, 3, -3,
        -14, 2, -11, -2, -5, 2, 14, 5,
        -35, -8, 11, 2, 8, 15, -3, 1,
        -1, -18, -9, 10, -15, -25, -31, -50,
    )
    val EG_QUEEN = intArrayOf(
        -9, 22, 22, 27, 27, 19, 10, 20,
        -17, 20, 32, 41, 58, 25, 30, 0,
        -20, 6, 9, 49, 47, 35, 19, 9,
        3, 22, 24, 45, 57, 40, 57, 36,
        -18, 28, 19, 47, 31, 34, 39, 23,
        -16, -27, 15, 6, 9, 17, 10, 5,
        -22, -23, -30, -16, -16, -23, -36, -32,
        -33, -28, -22, -43, -5, -32, -20, -41,
    )
    val MG_KING = intArrayOf(
        -65, 23, 16, -15, -56, -34, 2, 13,
        29, -1, -20, -7, -8, -4, -38, -29,
        -9, 24, 2, -16, -20, 6, 22, -22,
        -17, -20, -12, -27, -30, -25, -14, -36,
        -49, -1, -27, -39, -46, -44, -33, -51,
        -14, -14, -22, -46, -44, -30, -15, -27,
        1, 7, -8, -64, -43, -16, 9, 8,
        -15, 36, 12, -54, 8, -28, 24, 14,
    )
    val EG_KING = intArrayOf(
        -74, -35, -18, -18, -11, 15, 4, -17,
        -12, 17, 14, 17, 17, 38, 23, 11,
        10, 17, 23, 15, 20, 45, 44, 13,
        -8, 22, 24, 27, 26, 33, 26, 3,
        -18, -4, 21, 24, 27, 23, 9, -11,
        -19, -3, 11, 21, 23, 16, 7, -9,
        -27, -11, 4, 13, 14, 4, -5, -17,
        -53, -34, -21, -11, -28, -14, -24, -43,
    )

    val MG = arrayOf(IntArray(64), MG_PAWN, MG_KNIGHT, MG_BISHOP, MG_ROOK, MG_QUEEN, MG_KING)
    val EG = arrayOf(IntArray(64), EG_PAWN, EG_KNIGHT, EG_BISHOP, EG_ROOK, EG_QUEEN, EG_KING)
}

// Curated grandmaster opening repertoire (UCI history prefix -> strong replies)
private object ChessOpeningBook {
    private val lines: List<List<String>> = listOf(
        // Ruy Lopez (Spanish)
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5a4", "g8f6", "e1g1", "f8e7"),
        // Italian Game (Giuoco Piano)
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5", "c2c3", "g8f6", "d2d3", "d7d6"),
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "d2d3", "f8c5", "e1g1", "d7d6"),
        // Sicilian Najdorf / Classical
        listOf("e2e4", "c7c5", "g1f3", "d7d6", "d2d4", "c5d4", "f3d4", "g8f6", "b1c3", "a7a6"),
        listOf("e2e4", "c7c5", "g1f3", "b8c6", "d2d4", "c5d4", "f3d4", "g8f6", "b1c3", "e7e5"),
        // French Defense
        listOf("e2e4", "e7e6", "d2d4", "d7d5", "b1c3", "g8f6", "e4e5", "f6d7", "f2f4", "c7c5"),
        // Caro-Kann
        listOf("e2e4", "c7c6", "d2d4", "d7d5", "b1c3", "d5e4", "c3e4", "c8f5", "e4g3", "f5g6"),
        // Queen's Gambit Declined
        listOf("d2d4", "d7d5", "c2c4", "e7e6", "b1c3", "g8f6", "c1g5", "f8e7", "e2e3", "e8g8"),
        // Slav Defense
        listOf("d2d4", "d7d5", "c2c4", "c7c6", "g1f3", "g8f6", "b1c3", "d5c4", "a2a4", "c8f5"),
        // King's Indian Defense
        listOf("d2d4", "g8f6", "c2c4", "g7g6", "b1c3", "f8g7", "e2e4", "d7d6", "g1f3", "e8g8"),
        // Nimzo-Indian Defense
        listOf("d2d4", "g8f6", "c2c4", "e7e6", "b1c3", "f8b4", "e2e3", "e8g8", "f1d3", "d7d5"),
        // London System
        listOf("d2d4", "d7d5", "c1f4", "g8f6", "e2e3", "c7c5", "c2c3", "b8c6", "g1f3", "e7e6"),
        // English Opening
        listOf("c2c4", "e7e5", "b1c3", "g8f6", "g1f3", "b8c6", "g2g3", "f8b4", "f1g2", "e8g8"),
    )

    fun lookup(history: List<String>, legal: List<ScacchiMove>, random: Random): ScacchiMove? {
        val ply = history.size
        if (ply >= 10) return null
        val candidates = mutableListOf<String>()
        for (line in lines) {
            if (line.size > ply) {
                var matches = true
                for (i in 0 until ply) {
                    if (line[i] != history[i]) {
                        matches = false
                        break
                    }
                }
                if (matches) candidates.add(line[ply])
            }
        }
        if (candidates.isEmpty()) return null
        val chosenUci = candidates[random.nextInt(candidates.size)]
        return legal.firstOrNull { it.uci() == chosenUci }
    }
}

private val KNIGHT_DR = intArrayOf(-2, -2, -1, -1, 1, 1, 2, 2)
private val KNIGHT_DC = intArrayOf(-1, 1, -2, 2, -2, 2, -1, 1)
private val KING_DR = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
private val KING_DC = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
private val BISHOP_DR = intArrayOf(-1, -1, 1, 1)
private val BISHOP_DC = intArrayOf(-1, 1, -1, 1)
private val ROOK_DR = intArrayOf(-1, 1, 0, 0)
private val ROOK_DC = intArrayOf(0, 0, -1, 1)

/** Fast mutable chess board with zero-allocation make/unmake and incremental Zobrist hash. */
private class FastChessPos(
    initBoard: IntArray,
    var whiteTurn: Boolean,
    var castling: Int,
    var enPassant: Int,
) {
    val board = initBoard.copyOf()
    var wKingSq = findKingSquare(board, true)
    var bKingSq = findKingSquare(board, false)
    var hash: Long = computeHash()

    // Fixed undo stack (zero heap allocations during search!)
    private val undoCaptured = IntArray(MAX_PLY + 8)
    private val undoCastling = IntArray(MAX_PLY + 8)
    private val undoEp = IntArray(MAX_PLY + 8)
    private val undoHash = LongArray(MAX_PLY + 8)
    private var sp = 0

    private fun computeHash(): Long {
        var h = if (whiteTurn) ChessZobrist.side else 0L
        for (sq in 0 until 64) {
            val p = board[sq]
            if (p != 0) h = h xor ChessZobrist.piece[sq * 13 + p + 6]
        }
        h = h xor ChessZobrist.castling[castling]
        if (enPassant >= 0) h = h xor ChessZobrist.epFile[enPassant % 8]
        return h
    }

    fun makeMove(move: Int): Boolean {
        val from = moveFrom(move)
        val to = moveTo(move)
        val promo = movePromo(move)
        val flag = moveFlag(move)
        val piece = board[from]
        val captured = board[to]

        undoCaptured[sp] = captured
        undoCastling[sp] = castling
        undoEp[sp] = enPassant
        undoHash[sp] = hash
        sp++

        // Update Zobrist: remove old ep & castling
        if (enPassant >= 0) hash = hash xor ChessZobrist.epFile[enPassant % 8]
        hash = hash xor ChessZobrist.castling[castling]

        // Remove moving piece from origin
        hash = hash xor ChessZobrist.piece[from * 13 + piece + 6]
        board[from] = 0

        if (captured != 0) {
            hash = hash xor ChessZobrist.piece[to * 13 + captured + 6]
        }

        // Handle special moves
        if (flag == FLAG_EP) {
            val capSq = if (whiteTurn) to + 8 else to - 8
            val epPawn = board[capSq]
            hash = hash xor ChessZobrist.piece[capSq * 13 + epPawn + 6]
            board[capSq] = 0
        } else if (flag == FLAG_CASTLE) {
            when (to) {
                62 -> moveRookFast(63, 61, CHESS_ROOK)
                58 -> moveRookFast(56, 59, CHESS_ROOK)
                6 -> moveRookFast(7, 5, -CHESS_ROOK)
                2 -> moveRookFast(0, 3, -CHESS_ROOK)
            }
        }

        val placed = if (promo != 0) (if (whiteTurn) promo else -promo) else piece
        board[to] = placed
        hash = hash xor ChessZobrist.piece[to * 13 + placed + 6]

        if (piece == CHESS_KING) wKingSq = to
        else if (piece == -CHESS_KING) bKingSq = to

        enPassant = if (flag == FLAG_DOUBLE) (from + to) ushr 1 else -1
        if (enPassant >= 0) hash = hash xor ChessZobrist.epFile[enPassant % 8]

        if (castling != 0) {
            if (from == 60 || to == 60) castling = castling and (CASTLE_WK or CASTLE_WQ).inv()
            if (from == 4 || to == 4) castling = castling and (CASTLE_BK or CASTLE_BQ).inv()
            if (from == 63 || to == 63) castling = castling and CASTLE_WK.inv()
            if (from == 56 || to == 56) castling = castling and CASTLE_WQ.inv()
            if (from == 7 || to == 7) castling = castling and CASTLE_BK.inv()
            if (from == 0 || to == 0) castling = castling and CASTLE_BQ.inv()
        }
        hash = hash xor ChessZobrist.castling[castling]

        val movedWhite = whiteTurn
        whiteTurn = !whiteTurn
        hash = hash xor ChessZobrist.side

        // Legality check: did we leave our own king in check?
        val kingSq = if (movedWhite) wKingSq else bKingSq
        if (isSquareAttacked(board, kingSq, !movedWhite)) {
            unmakeMove(move)
            return false
        }
        return true
    }

    fun unmakeMove(move: Int) {
        sp--
        val from = moveFrom(move)
        val to = moveTo(move)
        val promo = movePromo(move)
        val flag = moveFlag(move)

        whiteTurn = !whiteTurn
        val placed = board[to]
        val origPiece = if (promo != 0) (if (whiteTurn) CHESS_PAWN else -CHESS_PAWN) else placed

        board[from] = origPiece
        board[to] = undoCaptured[sp]

        if (origPiece == CHESS_KING) wKingSq = from
        else if (origPiece == -CHESS_KING) bKingSq = from

        if (flag == FLAG_EP) {
            val capSq = if (whiteTurn) to + 8 else to - 8
            board[capSq] = if (whiteTurn) -CHESS_PAWN else CHESS_PAWN
        } else if (flag == FLAG_CASTLE) {
            when (to) {
                62 -> { board[61] = 0; board[63] = CHESS_ROOK }
                58 -> { board[59] = 0; board[56] = CHESS_ROOK }
                6 -> { board[5] = 0; board[7] = -CHESS_ROOK }
                2 -> { board[3] = 0; board[0] = -CHESS_ROOK }
            }
        }

        castling = undoCastling[sp]
        enPassant = undoEp[sp]
        hash = undoHash[sp]
    }

    fun makeNullMove() {
        undoEp[sp] = enPassant
        undoHash[sp] = hash
        sp++
        if (enPassant >= 0) hash = hash xor ChessZobrist.epFile[enPassant % 8]
        enPassant = -1
        whiteTurn = !whiteTurn
        hash = hash xor ChessZobrist.side
    }

    fun unmakeNullMove() {
        sp--
        whiteTurn = !whiteTurn
        enPassant = undoEp[sp]
        hash = undoHash[sp]
    }

    private fun moveRookFast(from: Int, to: Int, rook: Int) {
        hash = hash xor ChessZobrist.piece[from * 13 + rook + 6]
        hash = hash xor ChessZobrist.piece[to * 13 + rook + 6]
        board[from] = 0
        board[to] = rook
    }

    fun inCheck(): Boolean {
        val kSq = if (whiteTurn) wKingSq else bKingSq
        return kSq >= 0 && isSquareAttacked(board, kSq, !whiteTurn)
    }

    fun hasNonPawnMaterial(): Boolean {
        for (sq in 0 until 64) {
            val p = board[sq]
            if (whiteTurn && p in CHESS_KNIGHT..CHESS_QUEEN) return true
            if (!whiteTurn && p in -CHESS_QUEEN..-CHESS_KNIGHT) return true
        }
        return false
    }

    /** Generates pseudo-legal moves into [out] starting at 0; returns count. */
    fun generatePseudoMoves(out: IntArray, capturesOnly: Boolean): Int {
        var n = 0
        val w = whiteTurn
        val sign = if (w) 1 else -1

        for (sq in 0 until 64) {
            val p = board[sq]
            if (p == 0 || (p > 0) != w) continue
            val r = sq ushr 3
            val c = sq and 7
            when (abs(p)) {
                CHESS_PAWN -> {
                    val dir = if (w) -1 else 1
                    val startRow = if (w) 6 else 1
                    val promoRow = if (w) 0 else 7
                    val nr = r + dir
                    if (nr in 0..7) {
                        val fwd = (nr shl 3) or c
                        if (board[fwd] == 0) {
                            if (nr == promoRow) {
                                out[n++] = packMove(sq, fwd, CHESS_QUEEN)
                                if (!capturesOnly) {
                                    out[n++] = packMove(sq, fwd, CHESS_ROOK)
                                    out[n++] = packMove(sq, fwd, CHESS_BISHOP)
                                    out[n++] = packMove(sq, fwd, CHESS_KNIGHT)
                                }
                            } else if (!capturesOnly) {
                                out[n++] = packMove(sq, fwd)
                                if (r == startRow) {
                                    val fwd2 = ((r + dir * 2) shl 3) or c
                                    if (board[fwd2] == 0) out[n++] = packMove(sq, fwd2, 0, FLAG_DOUBLE)
                                }
                            }
                        }
                        // Captures & en passant
                        if (c > 0) {
                            val capSq = (nr shl 3) or (c - 1)
                            val t = board[capSq]
                            if (t != 0 && (t > 0) != w) {
                                if (nr == promoRow) {
                                    out[n++] = packMove(sq, capSq, CHESS_QUEEN)
                                    out[n++] = packMove(sq, capSq, CHESS_KNIGHT)
                                    if (!capturesOnly) {
                                        out[n++] = packMove(sq, capSq, CHESS_ROOK)
                                        out[n++] = packMove(sq, capSq, CHESS_BISHOP)
                                    }
                                } else {
                                    out[n++] = packMove(sq, capSq)
                                }
                            } else if (capSq == enPassant) {
                                out[n++] = packMove(sq, capSq, 0, FLAG_EP)
                            }
                        }
                        if (c < 7) {
                            val capSq = (nr shl 3) or (c + 1)
                            val t = board[capSq]
                            if (t != 0 && (t > 0) != w) {
                                if (nr == promoRow) {
                                    out[n++] = packMove(sq, capSq, CHESS_QUEEN)
                                    out[n++] = packMove(sq, capSq, CHESS_KNIGHT)
                                    if (!capturesOnly) {
                                        out[n++] = packMove(sq, capSq, CHESS_ROOK)
                                        out[n++] = packMove(sq, capSq, CHESS_BISHOP)
                                    }
                                } else {
                                    out[n++] = packMove(sq, capSq)
                                }
                            } else if (capSq == enPassant) {
                                out[n++] = packMove(sq, capSq, 0, FLAG_EP)
                            }
                        }
                    }
                }
                CHESS_KNIGHT -> {
                    for (i in 0 until 8) {
                        val nr = r + KNIGHT_DR[i]; val nc = c + KNIGHT_DC[i]
                        if (nr in 0..7 && nc in 0..7) {
                            val to = (nr shl 3) or nc
                            val t = board[to]
                            if (t * sign < 0 || (!capturesOnly && t == 0)) out[n++] = packMove(sq, to)
                        }
                    }
                }
                CHESS_BISHOP -> n = addSliders(sq, r, c, sign, BISHOP_DR, BISHOP_DC, capturesOnly, out, n)
                CHESS_ROOK -> n = addSliders(sq, r, c, sign, ROOK_DR, ROOK_DC, capturesOnly, out, n)
                CHESS_QUEEN -> {
                    n = addSliders(sq, r, c, sign, BISHOP_DR, BISHOP_DC, capturesOnly, out, n)
                    n = addSliders(sq, r, c, sign, ROOK_DR, ROOK_DC, capturesOnly, out, n)
                }
                CHESS_KING -> {
                    for (i in 0 until 8) {
                        val nr = r + KING_DR[i]; val nc = c + KING_DC[i]
                        if (nr in 0..7 && nc in 0..7) {
                            val to = (nr shl 3) or nc
                            val t = board[to]
                            if (t * sign < 0 || (!capturesOnly && t == 0)) out[n++] = packMove(sq, to)
                        }
                    }
                    if (!capturesOnly) {
                        if (w && sq == 60 && !isSquareAttacked(board, 60, false)) {
                            if ((castling and CASTLE_WK) != 0 && board[61] == 0 && board[62] == 0 && board[63] == CHESS_ROOK &&
                                !isSquareAttacked(board, 61, false) && !isSquareAttacked(board, 62, false)
                            ) out[n++] = packMove(60, 62, 0, FLAG_CASTLE)
                            if ((castling and CASTLE_WQ) != 0 && board[59] == 0 && board[58] == 0 && board[57] == 0 && board[56] == CHESS_ROOK &&
                                !isSquareAttacked(board, 59, false) && !isSquareAttacked(board, 58, false)
                            ) out[n++] = packMove(60, 58, 0, FLAG_CASTLE)
                        } else if (!w && sq == 4 && !isSquareAttacked(board, 4, true)) {
                            if ((castling and CASTLE_BK) != 0 && board[5] == 0 && board[6] == 0 && board[7] == -CHESS_ROOK &&
                                !isSquareAttacked(board, 5, true) && !isSquareAttacked(board, 6, true)
                            ) out[n++] = packMove(4, 6, 0, FLAG_CASTLE)
                            if ((castling and CASTLE_BQ) != 0 && board[3] == 0 && board[2] == 0 && board[1] == 0 && board[0] == -CHESS_ROOK &&
                                !isSquareAttacked(board, 3, true) && !isSquareAttacked(board, 2, true)
                            ) out[n++] = packMove(4, 2, 0, FLAG_CASTLE)
                        }
                    }
                }
            }
        }
        return n
    }

    private fun addSliders(
        sq: Int, r: Int, c: Int, sign: Int, drs: IntArray, dcs: IntArray,
        capturesOnly: Boolean, out: IntArray, startN: Int,
    ): Int {
        var n = startN
        for (d in 0 until 4) {
            var nr = r + drs[d]
            var nc = c + dcs[d]
            while (nr in 0..7 && nc in 0..7) {
                val to = (nr shl 3) or nc
                val t = board[to]
                if (t == 0) {
                    if (!capturesOnly) out[n++] = packMove(sq, to)
                } else {
                    if (t * sign < 0) out[n++] = packMove(sq, to)
                    break
                }
                nr += drs[d]
                nc += dcs[d]
            }
        }
        return n
    }
}

private class ScacchiEngine(private val level: Int) : Agent<ScacchiView, ScacchiAction> {
    private val ttKey = LongArray(TT_SIZE)
    private val ttDepth = ByteArray(TT_SIZE) { -1 }
    private val ttFlag = ByteArray(TT_SIZE)
    private val ttScore = ShortArray(TT_SIZE)
    private val ttMove = IntArray(TT_SIZE)

    private val killer1 = IntArray(MAX_PLY)
    private val killer2 = IntArray(MAX_PLY)
    private val history = IntArray(64 * 64)
    private val moveBuf = Array(MAX_PLY + 8) { IntArray(218) }
    private val scoreBuf = Array(MAX_PLY + 8) { IntArray(218) }

    // Reusable per-file pawn counts for fast structure evaluation (zero alloc!)
    private val wPawnFiles = IntArray(8)
    private val bPawnFiles = IntArray(8)
    private val wPawnMaxRow = IntArray(8)
    private val bPawnMinRow = IntArray(8)

    private var nodes = 0
    private var aborted = false

    override fun decide(observation: ScacchiView, budget: ThinkingBudget, random: Random): ScacchiAction {
        val legal = observation.legalMoves
        require(legal.isNotEmpty()) { "No legal chess moves available" }
        if (legal.size == 1) return ScacchiAction.Play(legal[0])

        // Curated grandmaster opening book for Master..Extreme levels
        if (level >= 4) {
            val book = ChessOpeningBook.lookup(observation.moveHistoryUci, legal, random)
            if (book != null) return ScacchiAction.Play(book)
        }

        // Level 1: occasional casual mistake so beginners can win games
        if (level == 1 && random.nextDouble() < 0.34) {
            return ScacchiAction.Play(legal[random.nextInt(legal.size)])
        }

        val maxDepth = when (level) {
            1 -> 1
            2 -> 2
            3 -> 2
            4 -> 4
            5 -> 5
            6 -> 7
            else -> 12
        }
        val timeLimitMs = when (level) {
            1 -> 90L
            2 -> 140L
            3 -> 250L
            4 -> 450L
            5 -> 750L
            6 -> 1_450L
            else -> min(budget.maxTimeMillis, 2_800L)
        }
        val noise = when (level) {
            1 -> 240
            2 -> 105
            3 -> 40
            4 -> 10
            else -> 0
        }
        val useQuiesce = level >= 3
        val useTT = level >= 4
        val useNullMove = level >= 6
        val useLmr = level >= 6
        val useAspiration = level >= 7

        val pos = FastChessPos(
            observation.board.toIntArray(),
            observation.whiteTurn,
            observation.castling,
            observation.enPassant,
        )

        if (useTT) {
            ttDepth.fill(-1)
            killer1.fill(0)
            killer2.fill(0)
            history.fill(0)
        }

        val subClock = ThinkingBudget(effort = budget.effort, maxTimeMillis = timeLimitMs).clock()
        val outerClock = budget.clock()

        // Pre-pack all legal root moves
        val rootMoves = IntArray(legal.size)
        for (i in legal.indices) {
            val m = legal[i]
            val piece = abs(pos.board[m.from])
            val flag = when {
                piece == CHESS_PAWN && m.to == pos.enPassant -> FLAG_EP
                piece == CHESS_KING && abs(m.to - m.from) == 2 -> FLAG_CASTLE
                piece == CHESS_PAWN && abs(m.to - m.from) == 16 -> FLAG_DOUBLE
                else -> 0
            }
            rootMoves[i] = packMove(m.from, m.to, promoCharToType(m.promotion), flag)
        }

        var bestMoveIdx = 0
        var prevScore = 0

        for (depth in 1..maxDepth) {
            aborted = false
            nodes = 0
            var alpha = if (useAspiration && depth >= 4) prevScore - 55 else -INF
            var beta = if (useAspiration && depth >= 4) prevScore + 55 else INF

            var iterBestIdx = bestMoveIdx
            var iterBestScore = -INF

            // Aspiration loop (widens to full window if aspiration fails)
            while (true) {
                var a = alpha
                iterBestScore = -INF
                // Move previous iteration's PV to front
                if (bestMoveIdx > 0) {
                    val tmp = rootMoves[bestMoveIdx]
                    rootMoves[bestMoveIdx] = rootMoves[0]
                    rootMoves[0] = tmp
                    bestMoveIdx = 0
                }

                for (i in rootMoves.indices) {
                    val pm = rootMoves[i]
                    if (!pos.makeMove(pm)) continue
                    val score = if (i == 0 || !useTT) {
                        -search(pos, depth - 1, -beta, -a, 1, true, useQuiesce, useTT, useNullMove, useLmr, subClock, outerClock)
                    } else {
                        var s = -search(pos, depth - 1, -a - 1, -a, 1, true, useQuiesce, useTT, useNullMove, useLmr, subClock, outerClock)
                        if (!aborted && s > a && s < beta) {
                            s = -search(pos, depth - 1, -beta, -a, 1, true, useQuiesce, useTT, useNullMove, useLmr, subClock, outerClock)
                        }
                        s
                    }
                    pos.unmakeMove(pm)
                    if (aborted) break

                    val noisy = if (noise > 0) score + random.nextInt(-noise, noise + 1) else score
                    if (noisy > iterBestScore) {
                        iterBestScore = noisy
                        iterBestIdx = i
                    }
                    if (score > a) a = score
                }

                if (aborted) break
                if (useAspiration && depth >= 4 && (iterBestScore <= alpha || iterBestScore >= beta)) {
                    alpha = -INF
                    beta = INF
                } else {
                    break
                }
            }

            if (!aborted) {
                bestMoveIdx = iterBestIdx
                prevScore = iterBestScore
                if (abs(prevScore) > MATE_SCORE - 100) break
            } else {
                break
            }
            if (subClock.expired() || outerClock.expired()) break
        }

        val chosen = rootMoves[bestMoveIdx]
        val from = moveFrom(chosen)
        val to = moveTo(chosen)
        val promo = when (movePromo(chosen)) {
            CHESS_QUEEN -> 'q'
            CHESS_ROOK -> 'r'
            CHESS_BISHOP -> 'b'
            CHESS_KNIGHT -> 'n'
            else -> null
        }
        val matched = legal.firstOrNull { it.from == from && it.to == to && it.promotion == promo } ?: legal[0]
        return ScacchiAction.Play(matched)
    }

    private fun search(
        pos: FastChessPos,
        depthIn: Int,
        alphaIn: Int,
        betaIn: Int,
        ply: Int,
        allowNull: Boolean,
        useQuiesce: Boolean,
        useTT: Boolean,
        useNullMove: Boolean,
        useLmr: Boolean,
        subClock: BudgetClock,
        outerClock: BudgetClock,
    ): Int {
        if ((++nodes and 2047) == 0 && (subClock.expired() || outerClock.expired())) {
            aborted = true
            return 0
        }
        if (ply >= MAX_PLY) return evaluate(pos)

        var alpha = alphaIn
        val beta = betaIn
        val isPv = beta - alpha > 1

        // Check extension: never drop into quiescence while in check!
        val inCheck = pos.inCheck()
        val depth = if (inCheck && ply < MAX_PLY - 4) depthIn + 1 else depthIn

        if (depth <= 0) {
            return if (useQuiesce) quiesce(pos, alpha, beta, ply, subClock, outerClock) else evaluate(pos)
        }

        // Transposition table probe
        val ttIdx = (pos.hash.toInt() and TT_MASK)
        var ttBest = 0
        if (useTT && ttDepth[ttIdx] >= 0 && ttKey[ttIdx] == pos.hash) {
            ttBest = ttMove[ttIdx]
            if (!isPv && ttDepth[ttIdx] >= depth) {
                val sc = scoreFromTT(ttScore[ttIdx].toInt(), ply)
                when (ttFlag[ttIdx].toInt()) {
                    TT_EXACT -> return sc
                    TT_LOWER -> if (sc >= beta) return sc
                    TT_UPPER -> if (sc <= alpha) return sc
                }
            }
        }

        // Static eval for pruning heuristics
        val staticEval = if (!inCheck && !isPv && (useNullMove || depth <= 2)) evaluate(pos) else 0

        // Null-Move Pruning (skipped in check, PV nodes, and pawn-only zugzwang endgames)
        if (useNullMove && allowNull && !inCheck && !isPv && depth >= 3 && staticEval >= beta && pos.hasNonPawnMaterial()) {
            val r = if (depth >= 6) 3 else 2
            pos.makeNullMove()
            val nullScore = -search(pos, depth - 1 - r, -beta, -beta + 1, ply + 1, false, useQuiesce, useTT, useNullMove, useLmr, subClock, outerClock)
            pos.unmakeNullMove()
            if (aborted) return 0
            if (nullScore >= beta && nullScore < MATE_SCORE - 200) return beta
        }

        val futility = useLmr && !inCheck && !isPv && depth <= 2 && staticEval + depth * 145 <= alpha

        val moves = moveBuf[ply]
        val scores = scoreBuf[ply]
        val count = pos.generatePseudoMoves(moves, capturesOnly = false)
        scoreMoves(pos, moves, scores, count, ttBest, ply)

        var legalCount = 0
        var bestScore = -INF
        var bestMove = 0
        val origAlpha = alpha

        for (i in 0 until count) {
            val m = pickNextMove(moves, scores, i, count)
            val isCapture = pos.board[moveTo(m)] != 0 || moveFlag(m) == FLAG_EP
            val isPromo = movePromo(m) != 0

            if (!pos.makeMove(m)) continue
            legalCount++

            // Futility pruning on quiet moves far below alpha
            if (futility && legalCount > 1 && !isCapture && !isPromo && !pos.inCheck()) {
                pos.unmakeMove(m)
                continue
            }

            var score: Int
            if (legalCount == 1) {
                score = -search(pos, depth - 1, -beta, -alpha, ply + 1, true, useQuiesce, useTT, useNullMove, useLmr, subClock, outerClock)
            } else {
                // Late Move Reductions on late quiet moves
                val reduction = if (useLmr && depth >= 3 && legalCount >= 4 && !inCheck && !isCapture && !isPromo) {
                    if (legalCount >= 10 && depth >= 5) 2 else 1
                } else {
                    0
                }
                score = -search(pos, depth - 1 - reduction, -alpha - 1, -alpha, ply + 1, true, useQuiesce, useTT, useNullMove, useLmr, subClock, outerClock)
                if (!aborted && score > alpha && reduction > 0) {
                    score = -search(pos, depth - 1, -alpha - 1, -alpha, ply + 1, true, useQuiesce, useTT, useNullMove, useLmr, subClock, outerClock)
                }
                if (!aborted && score > alpha && score < beta) {
                    score = -search(pos, depth - 1, -beta, -alpha, ply + 1, true, useQuiesce, useTT, useNullMove, useLmr, subClock, outerClock)
                }
            }

            pos.unmakeMove(m)
            if (aborted) return 0

            if (score > bestScore) {
                bestScore = score
                bestMove = m
            }
            if (score > alpha) {
                alpha = score
                if (alpha >= beta) {
                    if (useTT && !isCapture) {
                        if (killer1[ply] != m) {
                            killer2[ply] = killer1[ply]
                            killer1[ply] = m
                        }
                        val hIdx = (moveFrom(m) shl 6) or moveTo(m)
                        history[hIdx] = (history[hIdx] + depth * depth).coerceAtMost(500_000)
                    }
                    break
                }
            }
        }

        if (legalCount == 0) {
            return if (inCheck) -MATE_SCORE + ply else 0
        }

        if (useTT && !aborted) {
            ttKey[ttIdx] = pos.hash
            ttDepth[ttIdx] = depth.coerceAtMost(120).toByte()
            ttScore[ttIdx] = scoreToTT(bestScore, ply).toShort()
            ttMove[ttIdx] = bestMove
            ttFlag[ttIdx] = when {
                bestScore <= origAlpha -> TT_UPPER.toByte()
                bestScore >= beta -> TT_LOWER.toByte()
                else -> TT_EXACT.toByte()
            }
        }

        return bestScore
    }

    private fun quiesce(
        pos: FastChessPos,
        alphaIn: Int,
        beta: Int,
        ply: Int,
        subClock: BudgetClock,
        outerClock: BudgetClock,
    ): Int {
        if ((++nodes and 2047) == 0 && (subClock.expired() || outerClock.expired())) {
            aborted = true
            return 0
        }
        val standPat = evaluate(pos)
        if (ply >= MAX_PLY - 1) return standPat
        var alpha = alphaIn
        if (standPat >= beta) return beta
        // Big delta pruning
        if (standPat + 1050 < alpha) return alpha
        if (standPat > alpha) alpha = standPat

        val moves = moveBuf[ply]
        val scores = scoreBuf[ply]
        val count = pos.generatePseudoMoves(moves, capturesOnly = true)
        scoreMoves(pos, moves, scores, count, 0, ply)

        for (i in 0 until count) {
            val m = pickNextMove(moves, scores, i, count)
            if (!pos.makeMove(m)) continue
            val sc = -quiesce(pos, -beta, -alpha, ply + 1, subClock, outerClock)
            pos.unmakeMove(m)
            if (aborted) return 0
            if (sc >= beta) return beta
            if (sc > alpha) alpha = sc
        }
        return alpha
    }

    private fun scoreMoves(pos: FastChessPos, moves: IntArray, scores: IntArray, count: Int, ttBest: Int, ply: Int) {
        val k1 = if (ply < MAX_PLY) killer1[ply] else 0
        val k2 = if (ply < MAX_PLY) killer2[ply] else 0
        for (i in 0 until count) {
            val m = moves[i]
            val to = moveTo(m)
            val from = moveFrom(m)
            val vic = abs(pos.board[to])
            val att = abs(pos.board[from])
            val promo = movePromo(m)
            scores[i] = when {
                m == ttBest -> 2_000_000
                vic != 0 -> 1_000_000 + vic * 100 - att
                moveFlag(m) == FLAG_EP -> 1_000_090
                promo != 0 -> 950_000 + promo * 50
                m == k1 -> 850_000
                m == k2 -> 800_000
                else -> history[(from shl 6) or to]
            }
        }
    }

    private fun pickNextMove(moves: IntArray, scores: IntArray, start: Int, count: Int): Int {
        var bestIdx = start
        var bestSc = scores[start]
        for (j in start + 1 until count) {
            if (scores[j] > bestSc) {
                bestSc = scores[j]
                bestIdx = j
            }
        }
        if (bestIdx != start) {
            val tm = moves[start]; moves[start] = moves[bestIdx]; moves[bestIdx] = tm
            val ts = scores[start]; scores[start] = scores[bestIdx]; scores[bestIdx] = ts
        }
        return moves[start]
    }

    private fun scoreToTT(score: Int, ply: Int): Int = when {
        score > MATE_SCORE - 500 -> score + ply
        score < -MATE_SCORE + 500 -> score - ply
        else -> score
    }

    private fun scoreFromTT(score: Int, ply: Int): Int = when {
        score > MATE_SCORE - 500 -> score - ply
        score < -MATE_SCORE + 500 -> score + ply
        else -> score
    }

    /**
     * Full PeSTO tapered evaluation + pawn structure + bishop pair + rook files + king shield + endgame mop-up.
     * Returned from the side-to-move perspective in centipawns.
     */
    private fun evaluate(pos: FastChessPos): Int {
        val board = pos.board
        var mg = 0
        var eg = 0
        var phase = 0
        var wBishops = 0
        var bBishops = 0

        wPawnFiles.fill(0)
        bPawnFiles.fill(0)
        wPawnMaxRow.fill(8)
        bPawnMinRow.fill(-1)

        for (sq in 0 until 64) {
            val p = board[sq]
            if (p == 0) continue
            val white = p > 0
            val a = if (white) p else -p
            val pstSq = if (white) sq else (sq xor 56) // vertical mirror for Black

            phase += PestoTables.PHASE_WEIGHT[a]
            val mgPiece = PestoTables.MG_VAL[a] + PestoTables.MG[a][pstSq]
            val egPiece = PestoTables.EG_VAL[a] + PestoTables.EG[a][pstSq]
            if (white) {
                mg += mgPiece
                eg += egPiece
                if (a == CHESS_BISHOP) wBishops++
                else if (a == CHESS_PAWN) {
                    val f = sq and 7; val r = sq ushr 3
                    wPawnFiles[f]++
                    if (r < wPawnMaxRow[f]) wPawnMaxRow[f] = r
                }
            } else {
                mg -= mgPiece
                eg -= egPiece
                if (a == CHESS_BISHOP) bBishops++
                else if (a == CHESS_PAWN) {
                    val f = sq and 7; val r = sq ushr 3
                    bPawnFiles[f]++
                    if (r > bPawnMinRow[f]) bPawnMinRow[f] = r
                }
            }
        }

        // Bishop pair bonus
        if (wBishops >= 2) { mg += 32; eg += 52 }
        if (bBishops >= 2) { mg -= 32; eg -= 52 }

        // Pawn structure: doubled, isolated, passed pawns
        for (f in 0 until 8) {
            val wp = wPawnFiles[f]
            if (wp > 1) { mg -= 12 * (wp - 1); eg -= 20 * (wp - 1) }
            if (wp > 0) {
                val left = if (f > 0) wPawnFiles[f - 1] else 0
                val right = if (f < 7) wPawnFiles[f + 1] else 0
                if (left == 0 && right == 0) { mg -= 14; eg -= 16 }
                // Passed pawn check
                val r = wPawnMaxRow[f]
                val blocked = bPawnMinRow[f] < r && bPawnFiles[f] > 0 ||
                    (f > 0 && bPawnFiles[f - 1] > 0 && bPawnMinRow[f - 1] < r) ||
                    (f < 7 && bPawnFiles[f + 1] > 0 && bPawnMinRow[f + 1] < r)
                if (!blocked) {
                    val adv = 7 - r
                    mg += adv * adv * 2
                    eg += adv * adv * 4 + 12
                }
            }

            val bp = bPawnFiles[f]
            if (bp > 1) { mg += 12 * (bp - 1); eg += 20 * (bp - 1) }
            if (bp > 0) {
                val left = if (f > 0) bPawnFiles[f - 1] else 0
                val right = if (f < 7) bPawnFiles[f + 1] else 0
                if (left == 0 && right == 0) { mg += 14; eg += 16 }
                val r = bPawnMinRow[f]
                val blocked = wPawnMaxRow[f] > r && wPawnFiles[f] > 0 ||
                    (f > 0 && wPawnFiles[f - 1] > 0 && wPawnMaxRow[f - 1] > r) ||
                    (f < 7 && wPawnFiles[f + 1] > 0 && wPawnMaxRow[f + 1] > r)
                if (!blocked) {
                    val adv = r
                    mg -= adv * adv * 2
                    eg -= adv * adv * 4 + 12
                }
            }
        }

        // Rooks on open/semi-open files & 7th rank
        for (sq in 0 until 64) {
            val p = board[sq]
            if (p == CHESS_ROOK) {
                val f = sq and 7; val r = sq ushr 3
                if (wPawnFiles[f] == 0) {
                    mg += if (bPawnFiles[f] == 0) 24 else 12
                    eg += if (bPawnFiles[f] == 0) 14 else 8
                }
                if (r == 1) { mg += 18; eg += 26 }
            } else if (p == -CHESS_ROOK) {
                val f = sq and 7; val r = sq ushr 3
                if (bPawnFiles[f] == 0) {
                    mg -= if (wPawnFiles[f] == 0) 24 else 12
                    eg -= if (wPawnFiles[f] == 0) 14 else 8
                }
                if (r == 6) { mg -= 18; eg -= 26 }
            }
        }

        // Midgame King pawn shield
        val wkR = pos.wKingSq ushr 3
        val wkC = pos.wKingSq and 7
        if (wkR == 7 && (wkC <= 2 || wkC >= 5)) {
            for (df in -1..1) {
                val fc = wkC + df
                if (fc in 0..7) {
                    if (board[48 + fc] == CHESS_PAWN) mg += 14
                    else if (board[40 + fc] == CHESS_PAWN) mg += 7
                }
            }
        }
        val bkR = pos.bKingSq ushr 3
        val bkC = pos.bKingSq and 7
        if (bkR == 0 && (bkC <= 2 || bkC >= 5)) {
            for (df in -1..1) {
                val fc = bkC + df
                if (fc in 0..7) {
                    if (board[8 + fc] == -CHESS_PAWN) mg -= 14
                    else if (board[16 + fc] == -CHESS_PAWN) mg -= 7
                }
            }
        }

        // Endgame mop-up evaluation (forces swift checkmates in KQ/KR/KBB vs K!)
        if (phase <= 6 && abs(eg) >= 320) {
            val wAhead = eg > 0
            val loseR = if (wAhead) bkR else wkR
            val loseC = if (wAhead) bkC else wkC
            val centerDist = max(abs(loseR - 3), abs(loseR - 4)) + max(abs(loseC - 3), abs(loseC - 4))
            val kingDist = abs(wkR - bkR) + abs(wkC - bkC)
            val mop = centerDist * 14 + (14 - kingDist) * 7
            if (wAhead) eg += mop else eg -= mop
        }

        val mgPhase = phase.coerceAtMost(24)
        val egPhase = 24 - mgPhase
        val score = (mg * mgPhase + eg * egPhase) / 24
        return if (pos.whiteTurn) score + 10 else -score + 10
    }
}
