package io.github.lwb89dev.circolo.chiamata.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.SearchCancelled
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.briscola.PlayedCard
import io.github.lwb89dev.circolo.briscola.Trick
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.chiamata.ChiamataAction
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.chiamata.ChiamataObservation
import io.github.lwb89dev.circolo.chiamata.ChiamataPhase
import io.github.lwb89dev.circolo.chiamata.ChiamataRules
import io.github.lwb89dev.circolo.chiamata.ChiamataState
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plays [hands] hands with the given level at each seat and returns the match. */
private fun play(
    levels: List<Difficulty>,
    hands: Int,
    seed: Long,
    effort: Double = 0.05,
    composition: String = ChiamataConfig().compositionId,
): Match<ChiamataState, ChiamataAction, *, *> {
    val config = ChiamataConfig(hands = hands, firstDealer = (seed % 5).toInt(), compositionId = composition)
    val match = Match(ChiamataRules, ChiamataRules.newGame(config))
    val authority = SeededDeckAuthority(seed)
    val random = SplitMix64(seed * 7 + 1)
    val budget = ThinkingBudget(effort = effort, maxTimeMillis = 60_000)
    while (match.actor != Actor.Nobody) {
        if (match.actor == Actor.Dealer) {
            match.dealWith(authority)
        } else {
            val seat = (match.actor as Actor.Player).seat
            val action = ChiamataAgents.of(levels[seat]).decide(ChiamataRules.observe(match.state, seat), budget, random)
            assertTrue("${levels[seat]} $action", match.submit(action) is Outcome.Accepted)
        }
    }
    return match
}

class ChiamataAgentsTest {

    @Test
    fun `every level plays legal moves, from the auction to the last card`() {
        Difficulty.entries.forEach { level ->
            val match = play(List(5) { level }, hands = 2, seed = 11L + level.level)
            assertEquals(ChiamataPhase.MATCH_OVER, match.state.phase)
            assertEquals(0, match.state.scores.sum())
        }
    }

    @Test
    fun `every level plays a French-suited deck too`() {
        Difficulty.entries.forEach { level ->
            val match = play(List(5) { level }, hands = 2, seed = 5L + level.level, composition = io.github.lwb89dev.circolo.cards.DeckCompositions.FRENCH_40.id)
            assertEquals(ChiamataPhase.MATCH_OVER, match.state.phase)
            assertEquals(0, match.state.scores.sum())
        }
    }

    @Test
    fun `mixed levels share a table`() {
        val levels = listOf(Difficulty.BEGINNER, Difficulty.CASUAL, Difficulty.EXPERT, Difficulty.MASTER, Difficulty.CHAMPION)
        val match = play(levels, hands = 5, seed = 3)
        assertEquals(5, match.state.handIndex)
    }

    @Test
    fun `the decision does not change if the hidden cards are shuffled`() {
        for (level in listOf(Difficulty.CASUAL, Difficulty.EXPERT, Difficulty.CHAMPION)) {
            for (moves in listOf(0, 6, 13, 30)) {
                val match = Match(ChiamataRules, ChiamataRules.newGame(ChiamataConfig()))
                match.dealWith(SeededDeckAuthority(21))
                val random = SplitMix64(4)
                val agent = ChiamataAgents.of(Difficulty.CASUAL)
                val budget = ThinkingBudget(effort = 0.05)
                repeat(moves) {
                    val seat = (match.actor as Actor.Player).seat
                    match.submit(agent.decide(ChiamataRules.observe(match.state, seat), budget, random))
                }
                val state = match.state
                val seat = state.turn
                val observation = ChiamataRules.observe(state, seat)
                // The other hands, redistributed among the other seats, keeping the number each holds.
                val others = (0 until 5).filter { it != seat }
                val pool = others.flatMap { state.hands[it] }.reversed()
                var index = 0
                val shuffled = state.hands.mapIndexed { s, hand ->
                    if (s == seat) hand else pool.subList(index, index + hand.size).also { index += hand.size }
                }
                // Who holds the called card follows the cards, unless it was already out and so is public.
                val holder = state.called?.let { called -> shuffled.indexOfFirst { h -> h.any { it.id == called.id } } }
                val altered = state.copy(
                    hands = shuffled,
                    partner = if (state.revealed) state.partner else holder?.takeIf { it >= 0 } ?: state.partner,
                )
                val alteredObservation = ChiamataRules.observe(altered, seat)
                assertEquals("$level $moves", observation, alteredObservation)
                val thinking = ThinkingBudget(effort = 0.1, maxTimeMillis = 60_000)
                assertEquals(
                    "$level after $moves moves",
                    ChiamataAgents.of(level).decide(observation, thinking, SplitMix64(9)),
                    ChiamataAgents.of(level).decide(alteredObservation, thinking, SplitMix64(9)),
                )
            }
        }
    }

    @Test
    fun `the champion stops when the search is cancelled`() {
        val match = Match(ChiamataRules, ChiamataRules.newGame(ChiamataConfig()))
        match.dealWith(SeededDeckAuthority(4))
        val seat = (match.actor as Actor.Player).seat
        val observation = ChiamataRules.observe(match.state, seat)
        assertThrows(SearchCancelled::class.java) {
            ChiamataAgents.of(Difficulty.CHAMPION).decide(observation, ThinkingBudget(cancelled = { true }), SplitMix64(1))
        }
    }

    @Test
    fun `a beginner does not always pass, nor always bid`() {
        val bids = (0 until 60).count { seed ->
            val match = Match(ChiamataRules, ChiamataRules.newGame(ChiamataConfig()))
            match.dealWith(SeededDeckAuthority(seed.toLong()))
            val seat = (match.actor as Actor.Player).seat
            ChiamataAgents.of(Difficulty.CASUAL)
                .decide(ChiamataRules.observe(match.state, seat), ThinkingBudget(), SplitMix64(seed.toLong())) is ChiamataAction.Bid
        }
        assertTrue("never bids", bids > 0)
        assertNotEquals("always bids", 60, bids)
    }

    @Test
    fun `revealed partner still knows caller as ally`() {
        val config = ChiamataConfig()
        val deck = ChiamataRules.deck(config)
        fun card(suit: Suit, rank: Rank) = deck.first { it.face == CardFace.Suited(suit, rank) }
        val called = card(Suit.COINS, Rank.ACE)
        val obs = ChiamataObservation(
            config = config,
            seat = 2,
            phase = ChiamataPhase.PLAYING,
            handIndex = 0,
            dealer = 0,
            turn = 2,
            hand = listOf(card(Suit.CUPS, Rank.ACE), card(Suit.SWORDS, Rank.FOUR)),
            handSizes = listOf(2, 2, 2, 2, 2),
            passed = listOf(false, true, true, true, true),
            highBid = 65,
            highBidder = 0,
            caller = 0,
            called = called,
            revealedPartner = 2,
            current = listOf(PlayedCard(0, card(Suit.COINS, Rank.THREE))),
            tricks = emptyList(),
            scores = List(5) { 0 },
            lastHand = null,
            winner = null,
        )
        assertTrue(obs.isPartner)
        assertEquals(setOf(0), knownAllies(obs))
    }

    @Test
    fun `defender does not feed a carico to the caller late in the hand when holding a liscio`() {
        val config = ChiamataConfig()
        val deck = ChiamataRules.deck(config)
        fun card(suit: Suit, rank: Rank) = deck.first { it.face == CardFace.Suited(suit, rank) }
        val trump = Suit.COINS
        val called = card(trump, Rank.ACE)
        // Seat 0 is caller, seat 1 is revealed partner; seats 2, 3, 4 are the three defenders.
        // Trick 7 of 8: caller leads 3 of trumps (beating everything left); defender seat 2 holds Ace of Cups (first!)
        // and 4 of Swords (second!). Remaining unseen cards are 6 cards held by the other seats (including last trumps
        // so caller may even take trick 8 too).
        val aceOfCups = card(Suit.CUPS, Rank.ACE)
        val fourOfSwords = card(Suit.SWORDS, Rank.FOUR)
        val callerTrump = card(trump, Rank.THREE)
        val partnerCard = card(Suit.CLUBS, Rank.FIVE)
        val unseen = listOf(
            card(trump, Rank.KING),
            card(trump, Rank.KNIGHT),
            card(trump, Rank.JACK),
            card(Suit.SWORDS, Rank.TWO),
            card(Suit.CUPS, Rank.TWO),
            card(Suit.CLUBS, Rank.TWO),
        )
        val usedNow = setOf(aceOfCups, fourOfSwords, callerTrump, partnerCard) + unseen
        val previous = deck.filterNot { it in usedNow }
        assertEquals(30, previous.size)
        val tricks = (0 until 6).map { i ->
            val group = previous.subList(i * 5, i * 5 + 5)
            Trick(group.mapIndexed { s, c -> PlayedCard(s, c) }, winner = if (i < 4) 0 else 3, points = group.sumOf(::worth))
        }
        val obs = ChiamataObservation(
            config = config,
            seat = 2,
            phase = ChiamataPhase.PLAYING,
            handIndex = 0,
            dealer = 4,
            turn = 2,
            // Carico deliberately placed FIRST in hand to catch tie-breaking bugs!
            hand = listOf(aceOfCups, fourOfSwords),
            handSizes = listOf(1, 1, 2, 2, 2),
            passed = listOf(false, true, true, true, true),
            highBid = 65,
            highBidder = 0,
            caller = 0,
            called = called,
            revealedPartner = 1,
            current = listOf(PlayedCard(0, callerTrump), PlayedCard(1, partnerCard)),
            tricks = tricks,
            scores = List(5) { 0 },
            lastHand = null,
            winner = null,
        )
        val budget = ThinkingBudget(effort = 1.0, maxTimeMillis = 10_000)
        for (level in Difficulty.entries) {
            val action = ChiamataAgents.of(level).decide(obs, budget, SplitMix64(42)) as ChiamataAction.Play
            assertEquals("$level should throw the liscio, not the Ace", fourOfSwords.id, action.card)
        }
    }
}
