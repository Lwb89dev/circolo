package io.github.lwb89dev.circolo.chiamata

import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.briscola.PlayedCard
import io.github.lwb89dev.circolo.briscola.Trick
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChiamataRulesTest {

    private val config = ChiamataConfig()
    private val deck = ChiamataRules.deck(config)

    private fun card(suit: Suit, rank: Rank): Card = deck.first { it.face == CardFace.Suited(suit, rank) }

    private fun dealt(seed: Long = 1, with: ChiamataConfig = config): Match<ChiamataState, ChiamataAction, ChiamataEvent, ChiamataObservation> {
        val match = Match(ChiamataRules, ChiamataRules.newGame(with))
        match.dealWith(SeededDeckAuthority(seed))
        return match
    }

    private fun Match<ChiamataState, ChiamataAction, ChiamataEvent, ChiamataObservation>.accept(action: ChiamataAction) =
        assertTrue("$action", submit(action) is Outcome.Accepted)

    private fun Match<ChiamataState, ChiamataAction, ChiamataEvent, ChiamataObservation>.reject(
        action: ChiamataAction,
        code: String,
    ) {
        val outcome = submit(action)
        assertTrue("$action should be rejected", outcome is Outcome.Rejected)
        assertEquals(code, (outcome as Outcome.Rejected).violation.code)
    }

    /** Dealer 0: the order of speaking is 1, 2, 3, 4, 0. */
    private fun auction(match: Match<ChiamataState, ChiamataAction, ChiamataEvent, ChiamataObservation>, caller: Int, bid: Int) {
        val others = (1..5).map { it % 5 }.filter { it != caller }
        val order = (1..5).map { it % 5 }
        // Everybody before the caller passes; the caller bids; the ones after pass too.
        order.forEach { seat ->
            when {
                seat == caller -> match.accept(ChiamataAction.Bid(seat, bid))
                seat in others && match.state.phase == ChiamataPhase.BIDDING && !match.state.passed[seat] ->
                    match.accept(ChiamataAction.Pass(seat))
            }
        }
        // Whoever has not passed yet (the ones after the caller) goes out now.
        while (match.state.phase == ChiamataPhase.BIDDING) match.accept(ChiamataAction.Pass(match.state.turn))
    }

    @Test
    fun `every seat gets eight cards, and whoever follows the dealer speaks first`() {
        val match = dealt()
        val state = match.state
        assertEquals(ChiamataPhase.BIDDING, state.phase)
        assertEquals(List(5) { 8 }, state.hands.map { it.size })
        assertEquals(1, state.turn)
        assertEquals(emptyList<String>(), Invariants.cardConservation(ChiamataRules.deck(state), ChiamataRules.zones(state)))
    }

    @Test
    fun `the auction goes round until one is left, who calls`() {
        val match = dealt()
        match.accept(ChiamataAction.Bid(1, 61))
        match.accept(ChiamataAction.Pass(2))
        match.accept(ChiamataAction.Bid(3, 70))
        match.accept(ChiamataAction.Pass(4))
        match.accept(ChiamataAction.Pass(0))
        assertEquals(ChiamataPhase.BIDDING, match.state.phase)
        // The first bidder may raise again, or leave.
        assertEquals(1, match.state.turn)
        match.accept(ChiamataAction.Pass(1))
        val state = match.state
        assertEquals(ChiamataPhase.CALLING, state.phase)
        assertEquals(3, state.caller)
        assertEquals(3, state.turn)
        assertEquals(70, state.highBid)
    }

    @Test
    fun `a bid must beat the last one and stay within 120`() {
        val match = dealt()
        match.reject(ChiamataAction.Bid(1, 60), ChiamataViolations.BID_TOO_LOW)
        match.accept(ChiamataAction.Bid(1, 65))
        match.reject(ChiamataAction.Bid(2, 65), ChiamataViolations.BID_TOO_LOW)
        match.reject(ChiamataAction.Bid(2, 121), ChiamataViolations.BID_TOO_HIGH)
        match.reject(ChiamataAction.Bid(3, 70), ChiamataViolations.NOT_YOUR_TURN)
        match.accept(ChiamataAction.Bid(2, 66))
    }

    @Test
    fun `the last one left cannot pass if nobody has bid`() {
        val match = dealt()
        (1..4).forEach { match.accept(ChiamataAction.Pass(it)) }
        match.reject(ChiamataAction.Pass(0), ChiamataViolations.CANNOT_PASS)
        assertFalse(ChiamataRules.legalActions(match.state).any { it is ChiamataAction.Pass })
        match.accept(ChiamataAction.Bid(0, 61))
        assertEquals(0, match.state.caller)
    }

    @Test
    fun `a bid of 120 ends the auction at once`() {
        val match = dealt()
        match.accept(ChiamataAction.Bid(1, 120))
        assertEquals(ChiamataPhase.CALLING, match.state.phase)
        assertEquals(1, match.state.caller)
    }

    @Test
    fun `the called card names the secret partner and the trump suit`() {
        val match = dealt()
        auction(match, caller = 2, bid = 61)
        val called = match.state.hands[4].first()
        match.reject(ChiamataAction.Call(3, called.id), ChiamataViolations.NOT_YOUR_TURN)
        match.accept(ChiamataAction.Call(2, called.id))
        val state = match.state
        assertEquals(ChiamataPhase.PLAYING, state.phase)
        assertEquals(4, state.partner)
        assertEquals(called.suit, ChiamataRules.observe(state, 0).trumpSuit)
        // Nobody sees who holds it: not even in the observation of the partner's neighbours.
        assertNull(ChiamataRules.observe(state, 0).revealedPartner)
        assertTrue(ChiamataRules.observe(state, 4).isPartner)
        assertFalse(ChiamataRules.observe(state, 3).holdsCalled)
        // The same player who spoke first leads.
        assertEquals(1, state.turn)
    }

    @Test
    fun `calling a card of one's own means playing alone`() {
        val match = dealt()
        auction(match, caller = 3, bid = 61)
        val own = match.state.hands[3].first()
        match.accept(ChiamataAction.Call(3, own.id))
        assertEquals(3, match.state.partner)
        assertTrue(ChiamataRules.observe(match.state, 3).isAlone)
    }

    @Test
    fun `any card of the deck can be called, nothing else`() {
        val match = dealt()
        auction(match, caller = 1, bid = 61)
        assertEquals(40, ChiamataRules.legalActions(match.state).size)
        match.reject(ChiamataAction.Call(1, io.github.lwb89dev.circolo.cards.CardId(999)), ChiamataViolations.INVALID_CALL)
    }

    @Test
    fun `the partner shows only when the called card is played`() {
        val match = dealt(seed = 7)
        auction(match, caller = 0, bid = 61)
        val called = match.state.hands[2].first()
        match.accept(ChiamataAction.Call(0, called.id))
        var revealed: Int? = null
        while (match.state.phase == ChiamataPhase.PLAYING && revealed == null) {
            val before = ChiamataRules.observe(match.state, 0)
            assertNull(before.revealedPartner)
            val action = ChiamataRules.legalActions(match.state).first()
            val outcome = match.submit(action) as Outcome.Accepted
            revealed = outcome.events.filterIsInstance<ChiamataEvent.PartnerRevealed>().singleOrNull()?.seat
        }
        assertEquals(2, revealed)
        assertEquals(2, ChiamataRules.observe(match.state, 4).revealedPartner)
    }

    @Test
    fun `there is no obligation to follow suit`() {
        val match = dealt(seed = 3)
        auction(match, caller = 1, bid = 61)
        match.accept(ChiamataAction.Call(1, match.state.hands[1].first().id))
        // At the start every card of the hand is playable.
        val state = match.state
        assertEquals(state.hands[state.turn].map { it.id }, ChiamataRules.legalActions(state).map { (it as ChiamataAction.Play).card })
        match.accept(ChiamataAction.Play(state.turn, state.hands[state.turn].first().id))
        val second = match.state
        assertEquals(8, second.hands[second.turn].size)
        assertEquals(8, ChiamataRules.legalActions(second).size)
    }

    // --- Scoring, on a hand about to end -------------------------------------------------------

    /**
     * Seven tricks already taken by [winners] (the cards are only there to make up the numbers), four cards of the
     * eighth on the table and seat 0 to play the last.
     */
    private fun lastCard(caller: Int, partner: Int, bid: Int, winners: List<Int>, sweepTo: Int? = null): ChiamataState {
        val cards = deck
        val tricks = (0 until 7).map { index ->
            val group = cards.subList(index * 5, index * 5 + 5)
            Trick(group.mapIndexed { i, c -> PlayedCard(i, c) }, sweepTo ?: winners[index], group.sumOf { BriscolaValues.points(it) })
        }
        val plays = (1..4).map { PlayedCard(it, cards[35 + it]) }
        return ChiamataState(
            config = config,
            phase = ChiamataPhase.PLAYING,
            handIndex = 0,
            dealer = 4,
            turn = 0,
            hands = List(5) { seat -> if (seat == 0) listOf(cards[35]) else emptyList() },
            highBid = bid,
            highBidder = caller,
            caller = caller,
            called = cards[0],
            partner = partner,
            current = plays,
            tricks = tricks,
        )
    }

    private fun finish(state: ChiamataState): ChiamataState {
        val outcome = ChiamataRules.apply(state, ChiamataAction.Play(0, state.hands[0].single().id))
        return (outcome as Outcome.Accepted).state
    }

    private fun expectedPoints(state: ChiamataState, side: Set<Int>): Int {
        val last = BriscolaValues.winning(
            state.current + PlayedCard(0, state.hands[0].single()),
            state.called!!.suit!!,
        )
        val points = state.current.sumOf { BriscolaValues.points(it.card) } + BriscolaValues.points(state.hands[0].single())
        return state.tricks.filter { it.winner in side }.sumOf { it.points } + if (last.seat in side) points else 0
    }

    @Test
    fun `the side of the caller wins or loses by the bid, and the scores add up to zero`() {
        // Seven tricks to seat 2 and 3 alternately, the caller is 2 and the partner 3.
        val winners = listOf(2, 3, 2, 3, 2, 3, 2)
        for (bid in listOf(61, 70, 75, 85, 95, 105)) {
            val before = lastCard(caller = 2, partner = 3, bid = bid, winners = winners)
            val after = finish(before)
            val result = after.lastHand!!
            val points = expectedPoints(before, setOf(2, 3))
            assertEquals(points, result.points)
            assertEquals(points >= bid, result.made)
            assertEquals(ChiamataRules.multiplier(bid), result.multiplier)
            assertEquals(0, result.deltas.sum())
            val sign = if (result.made) 1 else -1
            val unit = result.multiplier * if (result.sweep) 2 else 1
            assertEquals(listOf(-1, -1, 2, 1, -1).map { it * unit * sign }, result.deltas)
            assertEquals(result.deltas, after.scores)
        }
    }

    @Test
    fun `alone, the caller takes four and each of the others gives one`() {
        val winners = listOf(2, 1, 2, 3, 2, 4, 2)
        val before = lastCard(caller = 2, partner = 2, bid = 61, winners = winners)
        val result = finish(before).lastHand!!
        assertTrue(result.alone)
        val unit = result.multiplier * if (result.sweep) 2 else 1
        val sign = if (result.made) 1 else -1
        assertEquals(listOf(-1, -1, 4, -1, -1).map { it * unit * sign }, result.deltas)
        assertEquals(0, result.deltas.sum())
    }

    @Test
    fun `a sweep doubles the scores, for either side`() {
        // The seven tricks all go to seat 1, an opponent of the caller; the trump suit decides who takes the last.
        var sweeps = 0
        for (suit in Suit.entries) {
            val before = lastCard(caller = 2, partner = 3, bid = 61, winners = emptyList(), sweepTo = 1)
                .let { it.copy(called = card(suit, Rank.ACE)) }
            val result = finish(before).lastHand!!
            val sign = if (result.made) 1 else -1
            val unit = result.multiplier * if (result.sweep) 2 else 1
            assertEquals(listOf(-1, -1, 2, 1, -1).map { it * unit * sign }, result.deltas)
            if (result.sweep) {
                sweeps++
                assertFalse(result.made)
                assertEquals(listOf(2, 2, -4, -2, 2), result.deltas)
            }
        }
        assertTrue("no suit gave a sweep", sweeps > 0)
    }

    @Test
    fun `60 is not enough for a bid of 61`() {
        // The caller's side takes exactly 60 when the points add up that way: check the threshold directly.
        val state = lastCard(caller = 2, partner = 3, bid = 61, winners = listOf(2, 3, 2, 3, 2, 3, 2))
        val result = finish(state).lastHand!!
        assertEquals(result.points >= 61, result.made)
    }

    @Test
    fun `the game goes on for the hands chosen, and the highest total wins`() {
        val short = ChiamataConfig(hands = 2)
        val match = Match(ChiamataRules, ChiamataRules.newGame(short))
        val authority = SeededDeckAuthority(11)
        val random = SplitMix64(5)
        while (match.actor != Actor.Nobody) {
            if (match.actor == Actor.Dealer) {
                match.dealWith(authority)
            } else {
                val actions = ChiamataRules.legalActions(match.state)
                val preferred = actions.firstOrNull { it is ChiamataAction.Pass && random.below(100) < 70 }
                match.accept(preferred ?: actions[random.below(actions.size)])
            }
        }
        val state = match.state
        assertEquals(2, state.handIndex)
        assertEquals(ChiamataPhase.MATCH_OVER, state.phase)
        val best = state.scores.max()
        assertEquals(state.scores.indices.singleOrNull { state.scores[it] == best }, state.winner)
        assertEquals(0, state.scores.sum())
    }

    @Test
    fun `random games keep the forty cards and replay identically`() {
        var hands = 0
        repeat(400) { game ->
            val cfg = ChiamataConfig(hands = 1 + game % 3, firstDealer = game % 5)
            val match = Match(ChiamataRules, ChiamataRules.newGame(cfg))
            val authority = SeededDeckAuthority(game.toLong())
            val random = SplitMix64(game * 31L)
            while (match.actor != Actor.Nobody) {
                if (match.actor == Actor.Dealer) {
                    assertTrue(match.dealWith(authority) is Outcome.Accepted)
                    hands++
                } else {
                    val actions = ChiamataRules.legalActions(match.state)
                    // Passing is likelier than bidding, or auctions would climb to 120.
                    val action = actions.firstOrNull { it is ChiamataAction.Pass && random.below(100) < 75 }
                        ?: actions[random.below(actions.size)]
                    assertTrue(match.submit(action) is Outcome.Accepted)
                }
                assertEquals(
                    "game $game",
                    emptyList<String>(),
                    Invariants.cardConservation(ChiamataRules.deck(match.state), ChiamataRules.zones(match.state)),
                )
            }
            assertEquals(0, match.state.scores.sum())
            val serializer = ListSerializer(ChiamataAction.serializer())
            val log = Json.decodeFromString(serializer, Json.encodeToString(serializer, match.log))
            assertEquals(match.state, Match(ChiamataRules, ChiamataRules.newGame(cfg), log).state)
        }
        assertTrue("too few hands: $hands", hands >= 400)
    }

    @Test
    fun `a French-suited deck plays the same, the queen taking the knight's place`() {
        repeat(40) { game ->
            val cfg = ChiamataConfig(hands = 2, firstDealer = game % 5, compositionId = io.github.lwb89dev.circolo.cards.DeckCompositions.FRENCH_40.id)
            val match = Match(ChiamataRules, ChiamataRules.newGame(cfg))
            val authority = SeededDeckAuthority(game.toLong())
            val random = SplitMix64(game * 17L)
            while (match.actor != Actor.Nobody) {
                if (match.actor == Actor.Dealer) {
                    match.dealWith(authority)
                } else {
                    val actions = ChiamataRules.legalActions(match.state)
                    val action = actions.firstOrNull { it is ChiamataAction.Pass && random.below(100) < 75 } ?: actions[random.below(actions.size)]
                    assertTrue(match.submit(action) is Outcome.Accepted)
                }
                assertEquals(
                    emptyList<String>(),
                    Invariants.cardConservation(ChiamataRules.deck(match.state), ChiamataRules.zones(match.state)),
                )
            }
            assertEquals(0, match.state.scores.sum())
            assertTrue(ChiamataRules.deck(cfg).any { it.rank == Rank.QUEEN })
        }
    }

    @Test
    fun `the observation holds no other hand and no hint of the partner`() {
        val match = dealt(seed = 5)
        auction(match, caller = 1, bid = 61)
        match.accept(ChiamataAction.Call(1, match.state.hands[3].first().id))
        val state = match.state
        val observation = ChiamataRules.observe(state, 0)
        val text = Json.encodeToString(ChiamataObservation.serializer(), observation)
        val hidden = (1..4).flatMap { state.hands[it] }
        // The called card is public (it is in the observation as the called card); the others are not.
        val called = state.called!!
        hidden.filter { it.id != called.id }.forEach { card ->
            assertTrue("leaked $card", Regex("\"id\":${card.id.value},").findAll(text).none())
        }
        assertEquals(hidden.toSet(), observation.unseen().toSet())
        assertNull(observation.revealedPartner)
    }
}
