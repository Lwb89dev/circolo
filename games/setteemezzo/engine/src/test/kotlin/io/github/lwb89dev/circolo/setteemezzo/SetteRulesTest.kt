package io.github.lwb89dev.circolo.setteemezzo

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Invariants
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val deck = SetteRules.deck(SetteConfig())

private fun card(suit: Suit, rank: Rank): Card = deck.first { it.face == CardFace.Suited(suit, rank) }

private typealias SetteMatch = Match<SetteState, SetteAction, SetteEvent, SetteObservation>

/**
 * Banker at seat 0, a single player at seat 1: the first card goes to the player, the second to the banker, the next
 * are drawn in the given order.
 */
private fun dealt(vararg first: Card, config: SetteConfig = SetteConfig(firstBanker = 0)): SetteMatch {
    val match = Match(SetteRules, SetteRules.newGame(config))
    val order = first.toList() + deck.filterNot { it in first }
    assertTrue(match.submit(SetteAction.Deal(order.map { it.id })) is Outcome.Accepted)
    return match
}

private fun SetteMatch.act(action: SetteAction): List<SetteEvent> {
    val outcome = submit(action)
    assertTrue("$outcome", outcome is Outcome.Accepted)
    return (outcome as Outcome.Accepted).events
}

private fun List<SetteEvent>.scored(): SetteHandResult = filterIsInstance<SetteEvent.HandScored>().single().result

class SetteRulesTest {

    @Test
    fun `values are in half points`() {
        assertEquals(15, SetteValues.total(listOf(card(Suit.CUPS, Rank.SEVEN), card(Suit.CUPS, Rank.JACK)), matta = false))
        assertEquals(3, SetteValues.total(listOf(card(Suit.CUPS, Rank.ACE), card(Suit.CUPS, Rank.KING)), matta = true))
    }

    @Test
    fun `the matta takes the best value`() {
        val matta = card(Suit.COINS, Rank.KING)
        assertEquals(15, SetteValues.total(listOf(matta, card(Suit.CUPS, Rank.FOUR), card(Suit.SWORDS, Rank.JACK)), true))
        // With a four: the best without going bust is 7 (4 + 3).
        assertEquals(14, SetteValues.total(listOf(matta, card(Suit.CUPS, Rank.FOUR)), true))
        assertTrue(SetteValues.reale(listOf(matta, card(Suit.CUPS, Rank.JACK)), true))
        // Without the matta the king of coins is a court card like the others.
        assertEquals(9, SetteValues.total(listOf(matta, card(Suit.CUPS, Rank.FOUR)), false))
    }

    @Test
    fun `whoever goes bust loses at once and the banker need not even draw`() {
        val match = dealt(card(Suit.CUPS, Rank.SEVEN), card(Suit.CUPS, Rank.TWO), card(Suit.SWORDS, Rank.FIVE))
        val events = match.act(SetteAction.Hit(1))
        assertTrue(events.any { it is SetteEvent.Busted })
        val result = events.scored()
        assertEquals(-1, result.punters.single().points)
        assertEquals(1, result.bankerPoints)
    }

    @Test
    fun `ties go to the banker`() {
        val match = dealt(card(Suit.CUPS, Rank.FIVE), card(Suit.SWORDS, Rank.FIVE))
        match.act(SetteAction.Stand(1))
        assertEquals(Actor.Player(0), match.actor)
        val result = match.act(SetteAction.Stand(0)).scored()
        assertEquals(-1, result.punters.single().points)
    }

    @Test
    fun `the royal sette e mezzo counts double and takes the bank`() {
        val match = dealt(
            card(Suit.CUPS, Rank.SEVEN), card(Suit.SWORDS, Rank.SIX),
            card(Suit.CUPS, Rank.KNIGHT),
        )
        val events = match.act(SetteAction.Hit(1))
        assertTrue(events.any { it is SetteEvent.SevenAndHalf && it.reale })
        val after = match.act(SetteAction.Stand(0))
        val result = after.scored()
        assertEquals(2, result.punters.single().points)
        assertEquals(1, result.nextBanker)
        assertTrue(after.any { it is SetteEvent.BankPassed })
        assertEquals(1, match.state.banker)
    }

    @Test
    fun `until the banker's turn their card stays face down`() {
        val match = dealt(card(Suit.CUPS, Rank.FIVE), card(Suit.SWORDS, Rank.SIX))
        assertNull(SetteRules.observe(match.state, 1).seats[0].hidden)
        assertNull(SetteRules.observe(match.state, 0).seats[1].hidden)
        match.act(SetteAction.Stand(1))
        assertEquals(card(Suit.SWORDS, Rank.SIX), SetteRules.observe(match.state, 1).seats[0].hidden)
        assertNull(SetteRules.observe(match.state, 0).seats[1].hidden)
    }

    @Test
    fun `random games conserve cards, points balance out and games can be replayed`() {
        repeat(2_000) { game ->
            val config = SetteConfig(
                players = 2 + game % 5,
                hands = 5,
                firstBanker = game % (2 + game % 5),
                bankRule = if (game % 2 == 0) BankRule.TRADITIONAL else BankRule.ROTATING,
                matta = game % 3 != 0,
            )
            val match = Match(SetteRules, SetteRules.newGame(config))
            val authority = SeededDeckAuthority(game.toLong())
            val random = SplitMix64(game * 7L)
            var guard = 0
            while (match.actor != Actor.Nobody) {
                if (match.actor == Actor.Dealer) {
                    match.dealWith(authority)
                } else {
                    val actions = SetteRules.legalActions(match.state)
                    assertTrue(match.submit(actions[random.below(actions.size)]) is Outcome.Accepted)
                }
                assertEquals(
                    emptyList<String>(),
                    Invariants.cardConservation(SetteRules.deck(match.state), SetteRules.zones(match.state)),
                )
                assertEquals(0, match.state.scores.sum())
                check(guard++ < 500)
            }
            assertEquals(5, match.state.handIndex)
            val serializer = ListSerializer(SetteAction.serializer())
            val log = Json.decodeFromString(serializer, Json.encodeToString(serializer, match.log))
            assertEquals(match.state, Match(SetteRules, SetteRules.newGame(config), log).state)
        }
    }
}
