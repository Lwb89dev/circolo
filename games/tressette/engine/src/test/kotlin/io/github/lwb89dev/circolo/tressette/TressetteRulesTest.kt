package io.github.lwb89dev.circolo.tressette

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
import org.junit.Assert.assertTrue
import org.junit.Test

private val deck = TressetteRules.deck(TressetteConfig())

private fun card(suit: Suit, rank: Rank): Card = deck.first { it.face == CardFace.Suited(suit, rank) }

private typealias TressetteMatch = Match<TressetteState, TressetteAction, TressetteEvent, TressetteObservation>

/** Dealer 0: the first five cards go to seat 1, then 2, 3, 0 and again. */
private fun dealt(vararg hands: List<Card>, players: Int = 4): TressetteMatch {
    val config = TressetteConfig(players = players)
    val order = ArrayList<Card>()
    repeat(2) { round ->
        for (offset in 1..players) {
            val seat = offset % players
            order.addAll(hands.getOrElse(seat) { emptyList() }.subList(round * 5, round * 5 + 5))
        }
    }
    order.addAll(deck.filterNot { it in order })
    val match = Match(TressetteRules, TressetteRules.newGame(config))
    assertTrue(match.submit(TressetteAction.Deal(order.map { it.id })) is Outcome.Accepted)
    return match
}

private fun suitHand(suit: Suit): List<Card> = deck.filter { it.suit == suit }

private fun TressetteMatch.play(seat: Int, card: Card, signal: Signal? = null): List<TressetteEvent> {
    val outcome = submit(TressetteAction.Play(seat, card.id, signal))
    assertTrue("rifiutata: $outcome", outcome is Outcome.Accepted)
    return (outcome as Outcome.Accepted).events
}

private fun TressetteMatch.rejection(seat: Int, card: Card, signal: Signal? = null): String =
    (submit(TressetteAction.Play(seat, card.id, signal)) as Outcome.Rejected).violation.code

class TressetteRulesTest {

    @Test
    fun `the three beats the two which beats the ace which beats the king`() {
        val coins = suitHand(Suit.COINS)
        val order = listOf(Rank.THREE, Rank.TWO, Rank.ACE, Rank.KING, Rank.KNIGHT, Rank.JACK, Rank.SEVEN, Rank.SIX, Rank.FIVE, Rank.FOUR)
        val strengths = order.map { rank -> TressetteValues.strength(coins.first { it.rank == rank }) }
        assertEquals(strengths.sortedDescending(), strengths)
    }

    @Test
    fun `a deck is worth 11 points and two thirds`() {
        assertEquals(TressetteValues.TOTAL_THIRDS - TressetteValues.LAST_TRICK_THIRDS, deck.sumOf(TressetteValues::thirds))
    }

    @Test
    fun `one must follow suit`() {
        // Seat 1 has all the coins, seat 2 all the cups, and so on.
        val match = dealt(suitHand(Suit.CLUBS), suitHand(Suit.COINS), suitHand(Suit.CUPS), suitHand(Suit.SWORDS))
        val mine = match.state.hands[1]
        match.play(1, mine.first())
        // Seat 2 has no coins: it can play any cup.
        assertEquals(10, TressetteRules.legalActions(match.state).size)

        val mixed = dealt(
            suitHand(Suit.CLUBS),
            suitHand(Suit.COINS).take(9) + card(Suit.CUPS, Rank.ACE),
            suitHand(Suit.CUPS).filterNot { it.rank == Rank.ACE } + card(Suit.COINS, Rank.KING),
            suitHand(Suit.SWORDS),
        )
        mixed.play(1, mixed.state.hands[1].first { it.suit == Suit.COINS })
        val held = mixed.state.hands[2].first { it.suit == Suit.COINS }
        val other = mixed.state.hands[2].first { it.suit == Suit.CUPS }
        assertEquals(TressetteViolations.MUST_FOLLOW, mixed.rejection(2, other))
        mixed.play(2, held)
    }

    @Test
    fun `the highest of the suit led wins and the others do not count`() {
        val match = dealt(suitHand(Suit.CLUBS), suitHand(Suit.COINS), suitHand(Suit.CUPS), suitHand(Suit.SWORDS))
        match.play(1, card(Suit.COINS, Rank.FOUR))
        match.play(2, card(Suit.CUPS, Rank.THREE))
        match.play(3, card(Suit.SWORDS, Rank.THREE))
        val trick = match.play(0, card(Suit.CLUBS, Rank.THREE)).filterIsInstance<TressetteEvent.TrickTaken>().single().trick
        assertEquals(1, trick.winner)
        assertEquals(3, trick.thirds)
    }

    @Test
    fun `declarations are made after the first trick with the starting hand`() {
        val match = dealt(suitHand(Suit.CLUBS), suitHand(Suit.COINS), suitHand(Suit.CUPS), suitHand(Suit.SWORDS))
        match.play(1, card(Suit.COINS, Rank.THREE))
        match.play(2, card(Suit.CUPS, Rank.FOUR))
        match.play(3, card(Suit.SWORDS, Rank.FOUR))
        val events = match.play(0, card(Suit.CLUBS, Rank.FOUR))
        val declared = events.filterIsInstance<TressetteEvent.Declared>().single().declarations
        // Each has a whole suit: four napoletane, even though the three of coins has already been played.
        assertEquals(4, declared.size)
        assertTrue(declared.all { it.kind == DeclarationKind.NAPOLETANA && it.points == 3 })
    }

    @Test
    fun `three or four equal cards are declared`() {
        val hand = listOf(
            card(Suit.COINS, Rank.THREE), card(Suit.CUPS, Rank.THREE), card(Suit.SWORDS, Rank.THREE),
            card(Suit.COINS, Rank.ACE), card(Suit.CUPS, Rank.ACE), card(Suit.SWORDS, Rank.ACE), card(Suit.CLUBS, Rank.ACE),
        )
        val declared = TressetteValues.declarations(hand, 0)
        assertEquals(listOf(DeclarationKind.THREE_OF_A_KIND, DeclarationKind.FOUR_OF_A_KIND), declared.map { it.kind })
        assertEquals(listOf(3, 4), declared.map { it.points })
    }

    @Test
    fun `signals can only be given if true and only when leading`() {
        val match = dealt(
            suitHand(Suit.CLUBS),
            suitHand(Suit.COINS).take(9) + card(Suit.CUPS, Rank.FOUR),
            suitHand(Suit.CUPS).filterNot { it.rank == Rank.FOUR } + card(Suit.COINS, Rank.KING),
            suitHand(Suit.SWORDS),
        )
        val loneCup = match.state.hands[1].first { it.suit == Suit.CUPS }
        assertEquals(TressetteViolations.SIGNAL_NOT_ALLOWED, match.rejection(1, loneCup, Signal.BUSSO))
        assertTrue(TressetteRules.signals(match.state.config, emptyList(), match.state.hands[1], loneCup) == listOf(Signal.VOLO))
        val coin = match.state.hands[1].first { it.suit == Suit.COINS }
        assertEquals(TressetteViolations.SIGNAL_NOT_ALLOWED, match.rejection(1, coin, Signal.VOLO))
        match.play(1, loneCup, Signal.VOLO)
        val response = match.state.hands[2].first { it.suit == Suit.CUPS }
        assertEquals(TressetteViolations.SIGNAL_NOT_ALLOWED, match.rejection(2, response, Signal.STRISCIO))
        // The volo is public information.
        assertTrue(Suit.CUPS in TressetteRules.observe(match.state, 0).voids()[1])
    }

    @Test
    fun `a hand always deals out 11 points plus declarations and respects the cards`() {
        var hands = 0
        repeat(600) { game ->
            val players = if (game % 3 == 0) 2 else 4
            val config = TressetteConfig(players = players, firstDealer = game % players)
            val match = Match(TressetteRules, TressetteRules.newGame(config))
            val authority = SeededDeckAuthority(game.toLong())
            val random = SplitMix64(game * 17L)
            while (match.actor != Actor.Nobody) {
                if (match.actor == Actor.Dealer) {
                    assertTrue(match.dealWith(authority) is Outcome.Accepted)
                    hands++
                } else {
                    val actions = TressetteRules.legalActions(match.state)
                    val outcome = match.submit(actions[random.below(actions.size)])
                    assertTrue(outcome is Outcome.Accepted)
                    (outcome as Outcome.Accepted).events.filterIsInstance<TressetteEvent.HandScored>().forEach { event ->
                        val result = event.result
                        assertEquals(TressetteValues.TOTAL_THIRDS, result.thirds.sum())
                        assertEquals(11, result.points.sum() - result.declared.sum())
                    }
                }
                val problems = Invariants.cardConservation(
                    TressetteRules.deck(match.state),
                    TressetteRules.zones(match.state),
                )
                assertEquals("game $game", emptyList<String>(), problems)
                // The observation must never promise a seat cards it does not have.
                val observation = TressetteRules.observe(match.state, 0)
                observation.knownCards().forEach { (seat, known) ->
                    assertTrue(match.state.hands[seat].containsAll(known))
                }
                observation.voids().forEachIndexed { seat, suits ->
                    if (match.state.phase == TressettePhase.PLAYING) {
                        assertTrue("false void $game", match.state.hands[seat].none { it.suit in suits })
                    }
                }
            }
            val serializer = ListSerializer(TressetteAction.serializer())
            val log = Json.decodeFromString(serializer, Json.encodeToString(serializer, match.log))
            assertEquals(match.state, Match(TressetteRules, TressetteRules.newGame(config), log).state)
        }
        assertTrue(hands > 600)
    }

    @Test
    fun `unknown cards are exactly the hidden ones`() {
        val match = Match(TressetteRules, TressetteRules.newGame(TressetteConfig(players = 2)))
        match.dealWith(SeededDeckAuthority(3))
        repeat(9) { match.submit(TressetteRules.legalActions(match.state).first()) }
        val state = match.state
        val observation = TressetteRules.observe(state, 0)
        val known = observation.knownCards()[1].orEmpty()
        assertEquals((state.hands[1] - known.toSet() + state.stock).toSet(), observation.unseen().toSet())
        assertTrue(known.isNotEmpty())
    }
}
