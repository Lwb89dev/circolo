package io.github.lwb89dev.circolo.mercante

import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MercanteRulesTest {
    @Test
    fun `all table sizes settle the entire prize pool and replay identically`() {
        for (players in 3..8) {
            val initial = MercanteState(MercanteConfig(players, 4240))
            val match = Match(MercanteRules, initial)
            submit(match, MercanteAction.Deal)
            assertEquals(players * MERCANTE_ANTE, match.state.pot)
            assertTrue(match.state.hands.all { it.size == 3 })
            assertEquals((0..39).toList(), (match.state.hands.flatten() + match.state.lots.flatMap { it.cards }).sorted())
            while (match.state.auction != null) {
                val auction = checkNotNull(match.state.auction)
                val view = MercanteRules.observe(match.state, 0)
                val lot = match.state.lots[auction.lot]
                assertEquals(lot.cards.size.takeIf { lot.visibility != LotVisibility.SECRET }, view.lot?.count)
                assertEquals(lot.cards.takeIf { lot.visibility == LotVisibility.OPEN }.orEmpty(), view.lot?.shown)
                val action = if (MercanteAction.Bid(4) in MercanteRules.legalActions(match.state) && auction.leader == null) {
                    MercanteAction.Bid(4)
                } else MercanteAction.Pass
                submit(match, action)
            }
            assertEquals(players * MERCANTE_INITIAL_CHIPS, match.state.chips.sum() + match.state.pot)
            repeat(40 - match.state.prizeCount) {
                submit(match, MercanteAction.Reveal)
                assertTrue(match.state.prizes.isEmpty())
            }
            repeat(match.state.prizeCount) { submit(match, MercanteAction.Reveal) }
            assertEquals(Actor.Nobody, match.actor)
            assertEquals(players * MERCANTE_INITIAL_CHIPS, match.state.chips.sum())
            assertEquals(match.state.pot, match.state.prizes.sumOf { it.amount })
            assertEquals((0..39).toList(), (match.state.eliminated + match.state.prizes.map { it.card }).sorted())
            assertEquals(match.state, Match(MercanteRules, initial, match.log).state)
        }
    }

    @Test
    fun `all lots can go unsold and cards can still change owners during the draw`() {
        val match = Match(MercanteRules, MercanteState(MercanteConfig()))
        submit(match, MercanteAction.Deal)
        assertTrue(match.submit(MercanteAction.Bid(-2)) is Outcome.Rejected)
        while (match.state.auction != null) submit(match, MercanteAction.Pass)
        val first = match.state.hands[0].first()
        val second = match.state.hands[1].first()
        submit(match, MercanteAction.Trade(1, first, second))
        assertTrue(first in match.state.hands[1])
        assertTrue(second in match.state.hands[0])
        val firstLosingCard = match.state.drawPile.first()
        submit(match, MercanteAction.Reveal)
        assertFalse(MercanteRules.observe(match.state, 0).hands.any { firstLosingCard in it })
        assertTrue(match.submit(MercanteAction.Trade(1, null, firstLosingCard, 10)) is Outcome.Rejected)
        assertTrue(match.state.prizeCards.all { card -> match.state.hands.any { card in it } })
    }

    private fun submit(match: Match<MercanteState, MercanteAction, MercanteEvent, MercanteView>, action: MercanteAction) {
        assertTrue(match.submit(action) is Outcome.Accepted)
    }
}
