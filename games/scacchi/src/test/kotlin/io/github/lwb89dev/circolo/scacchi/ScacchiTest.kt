package io.github.lwb89dev.circolo.scacchi

import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.Outcome
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScacchiTest {

    private fun perft(board: IntArray, white: Boolean, castling: Int, ep: Int, depth: Int): Long {
        if (depth == 0) return 1L
        val moves = generateLegalChessMoves(board, white, castling, ep)
        if (depth == 1) return moves.size.toLong()
        var total = 0L
        for (m in moves) {
            val next = board.copyOf()
            val step = applyMoveUnchecked(next, m, white, castling, ep)
            total += perft(next, !white, step.nextCastling, step.nextEnPassant, depth - 1)
        }
        return total
    }

    @Test
    fun `standard chess perft matches exact FIDE move counts up to depth 3`() {
        val board = initialChessBoard().toIntArray()
        assertEquals(20L, perft(board, true, CASTLE_ALL, -1, 1))
        assertEquals(400L, perft(board, true, CASTLE_ALL, -1, 2))
        assertEquals(8902L, perft(board, true, CASTLE_ALL, -1, 3))
    }

    @Test
    fun `fools mate ends in checkmate`() {
        var state = ScacchiState(ScacchiConfig())
        val moves = listOf(
            ScacchiMove(6 * 8 + 5, 5 * 8 + 5), // f2-f3
            ScacchiMove(1 * 8 + 4, 3 * 8 + 4), // e7-e5
            ScacchiMove(6 * 8 + 6, 4 * 8 + 6), // g2-g4
            ScacchiMove(0 * 8 + 3, 4 * 8 + 7), // Qd8-h4#
        )
        for (m in moves) {
            val out = ScacchiRules.apply(state, ScacchiAction.Play(m))
            assertTrue(out is Outcome.Accepted)
            state = (out as Outcome.Accepted).state
        }
        assertNotNull(state.end)
        assertEquals(ScacchiOutcomeReason.CHECKMATE, state.end?.reason)
        assertEquals(1, state.end?.winnerSeat)
    }

    @Test
    fun `en passant capture works and rejects horizontal pin discovered check`() {
        // Horizontal pin: White King on a5 (row 3, col 0), White pawn d5 (3,3), Black pawn e5 (3,4), Black rook h5 (3,7)
        val board = IntArray(64)
        board[3 * 8 + 0] = CHESS_KING
        board[3 * 8 + 3] = CHESS_PAWN
        board[3 * 8 + 4] = -CHESS_PAWN
        board[3 * 8 + 7] = -CHESS_ROOK
        board[0 * 8 + 4] = -CHESS_KING
        val epTarget = 2 * 8 + 4 // e6
        val legal = generateLegalChessMoves(board, true, 0, epTarget)
        assertTrue("Pinned en passant must be forbidden", legal.none { it.from == 3 * 8 + 3 && it.to == epTarget })
    }

    @Test
    fun `castling is blocked through attacked square and permitted when clear`() {
        val board = IntArray(64)
        board[60] = CHESS_KING
        board[63] = CHESS_ROOK
        board[4] = -CHESS_KING
        assertTrue(generateLegalChessMoves(board, true, CASTLE_WK, -1).any { it.from == 60 && it.to == 62 })

        // Enemy rook attacking f1 (61) blocks O-O
        board[5] = -CHESS_ROOK
        assertTrue(generateLegalChessMoves(board, true, CASTLE_WK, -1).none { it.from == 60 && it.to == 62 })
    }

    @Test
    fun `all 7 levels return legal moves and level 7 Extreme finds forced mate in 1`() {
        val start = ScacchiState(ScacchiConfig())
        val startView = ScacchiRules.observe(start, 0)
        val rng = Random(7)
        for (level in 1..7) {
            val action = scacchiAgent(level).decide(startView, ThinkingBudget(maxTimeMillis = 300), rng)
            assertTrue("Level $level legal", (action as ScacchiAction.Play).move in startView.legalMoves)
        }

        // Back-rank Mate in 1: White Rook on e1 (60->63? e1=60), Black King on g8 (6), Black pawns f7,g7,h7 (13,14,15)
        val mateBoard = IntArray(64)
        mateBoard[62] = CHESS_KING
        mateBoard[52] = CHESS_ROOK // e2
        mateBoard[6] = -CHESS_KING // g8
        mateBoard[13] = -CHESS_PAWN
        mateBoard[14] = -CHESS_PAWN
        mateBoard[15] = -CHESS_PAWN
        val mateState = ScacchiState(ScacchiConfig(), board = mateBoard.toList(), whiteTurn = true, castling = 0)
        val mateView = ScacchiRules.observe(mateState, 0)
        val chosen = (scacchiAgent(7).decide(mateView, ThinkingBudget(maxTimeMillis = 600), rng) as ScacchiAction.Play).move
        assertEquals(52, chosen.from)
        assertEquals(4, chosen.to) // Re8#
    }
}
