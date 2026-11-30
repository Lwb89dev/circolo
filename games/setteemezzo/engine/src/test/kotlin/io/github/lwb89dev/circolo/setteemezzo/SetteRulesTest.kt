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
 * Banco al posto 0, un solo giocatore al posto 1: la prima carta va a lui, la
 * seconda al banco, le successive si pescano nell'ordine dato.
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
    fun `i valori sono in mezzi punti`() {
        assertEquals(15, SetteValues.total(listOf(card(Suit.CUPS, Rank.SEVEN), card(Suit.CUPS, Rank.JACK)), matta = false))
        assertEquals(3, SetteValues.total(listOf(card(Suit.CUPS, Rank.ACE), card(Suit.CUPS, Rank.KING)), matta = true))
    }

    @Test
    fun `la matta prende il valore migliore`() {
        val matta = card(Suit.COINS, Rank.KING)
        assertEquals(15, SetteValues.total(listOf(matta, card(Suit.CUPS, Rank.FOUR), card(Suit.SWORDS, Rank.JACK)), true))
        // Con quattro: il meglio senza sballare è 7 (4 + 3).
        assertEquals(14, SetteValues.total(listOf(matta, card(Suit.CUPS, Rank.FOUR)), true))
        assertTrue(SetteValues.reale(listOf(matta, card(Suit.CUPS, Rank.JACK)), true))
        // Senza matta il re di denari è una figura come le altre.
        assertEquals(9, SetteValues.total(listOf(matta, card(Suit.CUPS, Rank.FOUR)), false))
    }

    @Test
    fun `chi sballa perde subito e il banco non deve nemmeno pescare`() {
        val match = dealt(card(Suit.CUPS, Rank.SEVEN), card(Suit.CUPS, Rank.TWO), card(Suit.SWORDS, Rank.FIVE))
        val events = match.act(SetteAction.Hit(1))
        assertTrue(events.any { it is SetteEvent.Busted })
        val result = events.scored()
        assertEquals(-1, result.punters.single().points)
        assertEquals(1, result.bankerPoints)
    }

    @Test
    fun `i pari vanno al banco`() {
        val match = dealt(card(Suit.CUPS, Rank.FIVE), card(Suit.SWORDS, Rank.FIVE))
        match.act(SetteAction.Stand(1))
        assertEquals(Actor.Player(0), match.actor)
        val result = match.act(SetteAction.Stand(0)).scored()
        assertEquals(-1, result.punters.single().points)
    }

    @Test
    fun `il sette e mezzo reale vale doppio e prende il banco`() {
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
    fun `finché non è il turno del banco la sua carta resta coperta`() {
        val match = dealt(card(Suit.CUPS, Rank.FIVE), card(Suit.SWORDS, Rank.SIX))
        assertNull(SetteRules.observe(match.state, 1).seats[0].hidden)
        assertNull(SetteRules.observe(match.state, 0).seats[1].hidden)
        match.act(SetteAction.Stand(1))
        assertEquals(card(Suit.SWORDS, Rank.SIX), SetteRules.observe(match.state, 1).seats[0].hidden)
        assertNull(SetteRules.observe(match.state, 0).seats[1].hidden)
    }

    @Test
    fun `partite casuali conservano le carte, i punti si compensano e si rigiocano`() {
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
