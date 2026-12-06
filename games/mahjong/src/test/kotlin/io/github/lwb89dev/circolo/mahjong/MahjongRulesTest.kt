package io.github.lwb89dev.circolo.mahjong

import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MahjongRulesTest {
    private val romagnolo = MahjongConfig(MahjongVariant.ROMAGNOLO)

    @Test
    fun `Romagnolo cannot call a chow to continue the hand`() {
        val east = MahjongSeat(hand = listOf(2))
        val south = MahjongSeat(hand = listOf(0, 1))
        val state = MahjongState(romagnolo, seats = listOf(east, south, MahjongSeat(), MahjongSeat()),
            handsDealt = 1, wall = listOf(20))
        val next = accepted(state, MahjongAction.Discard(2))
        assertEquals(Actor.Player(1), MahjongRules.actor(next))
        assertEquals(20, next.drawn)
        assertEquals(listOf(2), next.seats[0].discards)
    }

    @Test
    fun `two claims for the seventh pair draw the hand and repeat East`() {
        val east = MahjongSeat(hand = listOf(0))
        fun waiting(first: Int) = MahjongSeat(hand = (first..first + 5).flatMap { listOf(it, it) } + 0)
        val initial = MahjongState(romagnolo,
            seats = listOf(east, waiting(1), waiting(10), MahjongSeat()),
            handsDealt = 1, wall = listOf(20))
        val discard = accepted(initial, MahjongAction.Discard(0))
        val first = accepted(discard, MahjongAction.Win)
        assertEquals(Actor.Player(2), MahjongRules.actor(first))
        val draw = accepted(first, MahjongAction.Win)
        assertTrue(draw.end!!.doubleWin)
        assertTrue(draw.drawRepeated)
        assertEquals(0, draw.rotations)
        val second = accepted(accepted(accepted(initial.copy(drawRepeated = true), MahjongAction.Discard(0)), MahjongAction.Win),
            MahjongAction.Win)
        assertEquals(1, second.rotations)
        assertFalse(second.drawRepeated)
    }

    @Test
    fun `Romagnolo scoring doubles East and rounds final differences`() {
        val initial = MahjongState(romagnolo, dealer = 0)
        assertEquals(listOf(-170, 330, -80, -80), ravennatePayments(initial, 1, 84))
        assertEquals(listOf(240, -80, -80, -80), ravennatePayments(initial, 0, 42))
        assertEquals(listOf(46, -30, -8, -8), chinesePayments(0, 1, 22))
        assertEquals(listOf(90, -30, -30, -30), chinesePayments(0, null, 22))
    }

    @Test
    fun `deterministic Romagnolo match preserves all tiles and can be replayed`() {
        val initial = MahjongState(romagnolo.copy(seed = 82))
        val match = Match(MahjongRules, initial)
        var turns = 0
        while (match.actor != Actor.Nobody) {
            assertTrue(turns++ < 4_000)
            val actions = MahjongRules.legalActions(match.state)
            val action = when {
                match.actor == Actor.Dealer -> MahjongAction.Deal
                MahjongAction.Win in actions -> MahjongAction.Win
                MahjongAction.ExposedKong in actions -> MahjongAction.ExposedKong
                else -> actions.first()
            }
            assertTrue(match.submit(action) is Outcome.Accepted)
            val state = match.state
            val tiles = state.wall + state.reserve + state.seats.flatMap { it.hand + it.flowers + it.discards + it.melds.flatMap(Meld::tiles) }
            assertEquals(state.toString(), 144, tiles.size)
            assertEquals((0..41).associateWith { if (it < 34) 4 else 1 }, tiles.groupingBy { it }.eachCount())
            assertEquals(8000, state.scores.sum())
        }
        assertEquals(match.state, Match(MahjongRules, initial, match.log).state)
    }

    private fun accepted(state: MahjongState, action: MahjongAction): MahjongState =
        (MahjongRules.apply(state, action) as Outcome.Accepted).state
}
