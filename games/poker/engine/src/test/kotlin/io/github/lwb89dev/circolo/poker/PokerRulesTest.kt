package io.github.lwb89dev.circolo.poker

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

private fun texas(players: Int, stack: Int = 1_000, button: Int = 0): PokerState = TexasRules.newGame(
    PokerConfig(PokerVariant.TEXAS, players = players, startingStack = stack, stake = 10, firstButton = button),
)

private fun italian(players: Int, button: Int = 0): PokerState = ItalianPokerRules.newGame(
    PokerConfig(PokerVariant.ITALIAN, players = players, startingStack = 500, stake = 10, firstButton = button),
)

private fun PokerRules.dealt(state: PokerState, seed: Long = 1): PokerState =
    act(state, PokerAction.Deal(SeededDeckAuthority(seed).order(state.shuffleCount, deck(state))))

private fun PokerRules.act(state: PokerState, action: PokerAction): PokerState {
    val outcome = apply(state, action)
    assertTrue("rifiutata: $action $outcome", outcome is Outcome.Accepted)
    return (outcome as Outcome.Accepted).state
}

private fun PokerRules.rejected(state: PokerState, action: PokerAction): String =
    (apply(state, action) as Outcome.Rejected).violation.code

/** A card from the deck of [state], to build situations by hand. */
private fun PokerRules.card(state: PokerState, rank: Rank, suit: Suit): Card =
    deck(state).first { it.face == CardFace.Suited(suit, rank) }

class TexasRulesTest {

    @Test
    fun `blinds and acting order, three-handed and heads-up`() {
        val three = TexasRules.dealt(texas(3))
        assertEquals(listOf(0, 5, 10), three.bets)
        assertEquals(0, three.turn) // after the big blind
        val two = TexasRules.dealt(texas(2))
        assertEquals(listOf(5, 10), two.bets) // the dealer posts the small one
        assertEquals(0, two.turn) // and acts first before the flop
        val after = TexasRules.act(TexasRules.act(two, PokerAction.Call(0)), PokerAction.Check(1))
        assertEquals(Street.FLOP, after.street)
        assertEquals(3, after.board.size)
        assertEquals(1, after.turn) // after the flop the dealer acts last
    }

    @Test
    fun `the big blind can raise when everyone has only called`() {
        var state = TexasRules.dealt(texas(3))
        state = TexasRules.act(state, PokerAction.Call(0))
        state = TexasRules.act(state, PokerAction.Call(1))
        assertEquals(2, state.turn)
        assertEquals(20..1_000, TexasRules.raiseRange(state))
    }

    @Test
    fun `the minimum raise equals the last one`() {
        var state = TexasRules.dealt(texas(3))
        assertEquals(PokerViolations.BET_TOO_SMALL, TexasRules.rejected(state, PokerAction.Raise(0, 15)))
        state = TexasRules.act(state, PokerAction.Raise(0, 40))
        assertEquals(70, TexasRules.raiseRange(state)!!.first)
    }

    @Test
    fun `an all-in below the minimum does not reopen for those who already acted`() {
        var state = TexasRules.dealt(texas(3))
        // Seat 1 has very few chips.
        state = state.copy(stacks = listOf(state.stacks[0], 45, state.stacks[2]))
        state = TexasRules.act(state, PokerAction.Raise(0, 40))
        state = TexasRules.act(state, PokerAction.Raise(1, 50)) // all in: only 10 more
        assertEquals(2, state.turn)
        assertTrue(TexasRules.raiseRange(state) != null) // had not acted yet
        state = TexasRules.act(state, PokerAction.Call(2))
        assertEquals(0, state.turn)
        assertNull(TexasRules.raiseRange(state))
        assertEquals(PokerViolations.CANNOT_RAISE, TexasRules.rejected(state, PokerAction.Raise(0, 200)))
    }

    @Test
    fun `side pots, each to the best among those who put into it`() {
        var state = TexasRules.dealt(texas(3))
        // Chosen cards: the short stack has aces, the other two kings and queens.
        fun c(rank: Rank, suit: Suit) = TexasRules.card(state, rank, suit)
        val hands = listOf(
            listOf(c(Rank.KING, Suit.CUPS), c(Rank.KING, Suit.COINS)),
            listOf(c(Rank.ACE, Suit.CUPS), c(Rank.ACE, Suit.COINS)),
            listOf(c(Rank.QUEEN, Suit.CUPS), c(Rank.QUEEN, Suit.COINS)),
        )
        val board = listOf(
            c(Rank.TWO, Suit.SWORDS), c(Rank.SEVEN, Suit.CLUBS), c(Rank.NINE, Suit.SWORDS),
            c(Rank.FOUR, Suit.CLUBS), c(Rank.JACK, Suit.SWORDS),
        )
        val used = (hands.flatten() + board).toSet()
        state = state.copy(
            hands = hands,
            stock = board + state.deckLeft(used),
            stacks = listOf(995, 100 - 5, 1_000 - 10),
            bets = listOf(0, 5, 10),
            committed = listOf(0, 5, 10),
            muck = emptyList(),
        )
        state = TexasRules.act(state, PokerAction.Raise(0, 300))
        state = TexasRules.act(state, PokerAction.Call(1)) // all-in for 100
        val outcome = TexasRules.apply(state, PokerAction.Call(2)) as Outcome.Accepted
        var next = outcome.state
        // Whoever still has chips checks down to the showdown.
        while (next.phase == PokerPhase.BETTING) next = TexasRules.act(next, PokerAction.Check(next.turn))
        val result = requireNotNull(next.lastHand)
        assertEquals(listOf(300, 400), result.pots.map { it.amount })
        assertEquals(listOf(1), result.pots[0].winners) // aces win the main pot
        assertEquals(listOf(0), result.pots[1].winners) // kings the side pot
        assertEquals(0, result.delta.sum())
    }

    private fun PokerState.deckLeft(used: Set<Card>): List<Card> = TexasRules.deck(config).filterNot { it in used }

    @Test
    fun `the last one in takes the pot without showing`() {
        var state = TexasRules.dealt(texas(3))
        state = TexasRules.act(state, PokerAction.Fold(0))
        val outcome = TexasRules.apply(state, PokerAction.Fold(1)) as Outcome.Accepted
        val result = outcome.events.filterIsInstance<PokerEvent.HandEnded>().single().result
        assertTrue(result.shown.isEmpty())
        assertEquals(listOf(0, -5, 5), result.delta)
        assertEquals(PokerPhase.AWAITING_DEAL, outcome.state.phase)
        assertEquals(1, outcome.state.button)
    }

    @Test
    fun `one does not fold when one can check`() {
        var state = TexasRules.dealt(texas(2))
        state = TexasRules.act(state, PokerAction.Call(0))
        assertEquals(PokerViolations.NOTHING_TO_CALL, TexasRules.rejected(state, PokerAction.Fold(1)))
    }
}

class ItalianPokerRulesTest {

    @Test
    fun `short deck, ante and five cards`() {
        val state = ItalianPokerRules.dealt(italian(4))
        assertEquals(32, ItalianPokerRules.deck(state).size)
        assertTrue(state.hands.all { it.size == 5 })
        assertEquals(40, ItalianPokerRules.pot(state))
        assertEquals(1, state.turn)
        assertEquals(40, ItalianPokerRules.deck(italian(6)).size)
    }

    @Test
    fun `opening needs the requirement, which goes up if everyone passes`() {
        val state = ItalianPokerRules.dealt(italian(2))
        fun c(rank: Rank, suit: Suit) = ItalianPokerRules.card(state, rank, suit)
        val tens = listOf(
            c(Rank.TEN, Suit.CUPS), c(Rank.TEN, Suit.COINS), c(Rank.QUEEN, Suit.SWORDS),
            c(Rank.KING, Suit.CLUBS), c(Rank.ACE, Suit.CLUBS),
        )
        val jacks = listOf(
            c(Rank.JACK, Suit.CUPS), c(Rank.JACK, Suit.COINS), c(Rank.QUEEN, Suit.SWORDS),
            c(Rank.NINE, Suit.CLUBS), c(Rank.ACE, Suit.CUPS),
        )
        assertTrue(!ItalianPokerRules.canOpen(tens, 0, 9))
        // "Jacks or better": a low two pair opens too.
        val twoPair = listOf(
            c(Rank.NINE, Suit.CUPS), c(Rank.NINE, Suit.COINS), c(Rank.TEN, Suit.SWORDS),
            c(Rank.TEN, Suit.CLUBS), c(Rank.ACE, Suit.CLUBS),
        )
        assertTrue(ItalianPokerRules.canOpen(twoPair, 2, 9))
        assertTrue(ItalianPokerRules.canOpen(jacks, 0, 9))
        assertTrue(!ItalianPokerRules.canOpen(jacks, 1, 9)) // now queens are needed
        assertTrue(ItalianPokerRules.canOpen(jacks, 3, 9)) // and after kings it starts over
        // Four in a row of the same suit open without a pair.
        val draw = listOf(
            c(Rank.NINE, Suit.CUPS), c(Rank.TEN, Suit.CUPS), c(Rank.JACK, Suit.CUPS),
            c(Rank.QUEEN, Suit.CUPS), c(Rank.ACE, Suit.CLUBS),
        )
        assertTrue(ItalianPokerRules.canOpen(draw, 2, 9))

        var passing = state.copy(hands = listOf(tens, tens))
        passing = ItalianPokerRules.act(passing, PokerAction.Check(passing.turn))
        assertEquals(PokerViolations.CANNOT_OPEN, ItalianPokerRules.rejected(passing, PokerAction.Raise(passing.turn, 20)))
        val outcome = ItalianPokerRules.apply(passing, PokerAction.Check(passing.turn)) as Outcome.Accepted
        assertEquals(PokerEvent.PassedOut(20, 12), outcome.events.last())
        assertEquals(20, outcome.state.carried)
        assertEquals(PokerPhase.AWAITING_DEAL, outcome.state.phase)
        assertEquals(1, outcome.state.button)
    }

    @Test
    fun `after the opening those who passed also act, then the draw`() {
        var state = ItalianPokerRules.dealt(italian(3))
        fun c(rank: Rank, suit: Suit) = ItalianPokerRules.card(state, rank, suit)
        val queens = listOf(
            c(Rank.QUEEN, Suit.CUPS), c(Rank.QUEEN, Suit.COINS), c(Rank.EIGHT, Suit.SWORDS),
            c(Rank.NINE, Suit.CLUBS), c(Rank.ACE, Suit.CUPS),
        )
        state = state.copy(hands = state.hands.mapIndexed { seat, hand -> if (seat == 2) queens else hand })
        state = ItalianPokerRules.act(state, PokerAction.Check(1))
        state = ItalianPokerRules.act(state, PokerAction.Raise(2, 20))
        assertEquals(2, state.opener)
        state = ItalianPokerRules.act(state, PokerAction.Call(0))
        state = ItalianPokerRules.act(state, PokerAction.Call(1))
        assertEquals(PokerPhase.DRAWING, state.phase)
        assertEquals(1, state.turn)
        val discards = state.hands[1].take(3).map { it.id }
        assertEquals(31, ItalianPokerRules.legalActions(state).size)
        state = ItalianPokerRules.act(state, PokerAction.Draw(1, discards))
        assertEquals(5, state.hands[1].size)
        assertEquals(3, state.drawn[1])
        assertEquals(3, state.discards[1].size)
        state = ItalianPokerRules.act(state, PokerAction.Draw(2, emptyList()))
        state = ItalianPokerRules.act(state, PokerAction.Draw(0, state.hands[0].take(4).map { it.id }))
        assertEquals(PokerPhase.BETTING, state.phase)
        assertEquals(Street.SECOND, state.street)
        assertEquals(2, state.turn) // the opener
        // Pot limit: no more than what is there.
        assertEquals(ItalianPokerRules.pot(state), ItalianPokerRules.raiseRange(state)!!.last)
    }

    @Test
    fun `if the deck runs out the discards are reshuffled, not one's own`() {
        var state = ItalianPokerRules.dealt(italian(6))
        state = state.copy(phase = PokerPhase.DRAWING, street = Street.DRAW, turn = 1, stock = state.stock.take(2))
        val folded = state.hands[0]
        state = state.copy(folded = state.folded.mapIndexed { seat, it -> seat == 0 || it }, muck = folded,
            hands = state.hands.mapIndexed { seat, hand -> if (seat == 0) emptyList() else hand })
        val mine = state.hands[1].take(4)
        state = ItalianPokerRules.act(state, PokerAction.Draw(1, mine.map { it.id }))
        assertEquals(PokerPhase.AWAITING_RESHUFFLE, state.phase)
        assertEquals(Actor.Dealer, ItalianPokerRules.actor(state))
        val order = SeededDeckAuthority(3).order(state.shuffleCount, ItalianPokerRules.deck(state))
        state = ItalianPokerRules.act(state, PokerAction.Deal(order))
        assertEquals(5, state.hands[1].size)
        assertTrue(state.hands[1].none { it in mine })
    }
}

class PokerPropertyTest {

    private fun play(rules: PokerRules, config: PokerConfig, seed: Long): Pair<Int, Int> {
        val match = Match(rules, rules.newGame(config))
        val authority = SeededDeckAuthority(seed)
        val random = SplitMix64(seed * 7)
        val total = config.players * config.startingStack
        var steps = 0
        var showdowns = 0
        var hands = 0
        while (match.actor != Actor.Nobody && steps < 5_000) {
            steps++
            if (match.actor == Actor.Dealer) {
                match.dealWith(authority)
            } else {
                val actions = rules.legalActions(match.state)
                assertTrue("stuck: ${match.state.phase} seed $seed", actions.isNotEmpty())
                // Players stay in more often, so that showdowns are reached.
                val passive = actions.filter { it !is PokerAction.Fold }
                val action = if (random.below(10) < 7) passive[random.below(passive.size)] else actions[random.below(actions.size)]
                val outcome = match.submit(action)
                assertTrue("$action", outcome is Outcome.Accepted)
                (outcome as Outcome.Accepted).events.filterIsInstance<PokerEvent.HandEnded>().forEach {
                    hands++
                    if (it.result.shown.isNotEmpty()) showdowns++
                    // No seat wins more than there was in the pots.
                    assertTrue(it.result.delta.max() <= it.result.pots.sumOf { pot -> pot.amount })
                }
            }
            val state = match.state
            assertEquals("chips lost, seed $seed", total, state.stacks.sum() + state.committed.sum() + state.carried)
            assertEquals(
                "cards, seed $seed",
                emptyList<String>(),
                Invariants.cardConservation(rules.deck(state), rules.zones(state)),
            )
        }
        assertEquals("endless game $seed", Actor.Nobody, match.actor)
        val serializer = ListSerializer(PokerAction.serializer())
        val log = Json.decodeFromString(serializer, Json.encodeToString(serializer, match.log))
        assertEquals(match.state, Match(rules, rules.newGame(config), log).state)
        return hands to showdowns
    }

    @Test
    fun `random games conserve chips and cards, end and can be replayed`() {
        for (rules in listOf(TexasRules, ItalianPokerRules)) {
            var hands = 0
            var showdowns = 0
            repeat(150) { game ->
                val config = PokerConfig(
                    rules.variant,
                    players = 2 + game % (PokerConfig.MAX_PLAYERS - 1),
                    startingStack = 200,
                    stake = 10,
                    rising = true,
                    handsPerLevel = 3,
                    handLimit = if (game % 2 == 0) 30 else 0,
                )
                val (played, shown) = play(rules, config, game.toLong())
                hands += played
                showdowns += shown
            }
            assertTrue("${rules.variant}: $hands hands, $showdowns showdowns", hands > 250 && showdowns > 100)
        }
    }

    @Test
    fun `the observation reveals neither others' cards nor the deck`() {
        var state = TexasRules.dealt(texas(4))
        state = TexasRules.act(state, PokerAction.Call(state.turn))
        val observation = TexasRules.observe(state, state.turn)
        assertEquals(state.hands[state.turn], observation.hand)
        assertEquals(state.stock.size, observation.stockSize)
        val rebuilt = observation.asState()
        assertTrue(rebuilt.hands.filterIndexed { seat, _ -> seat != state.turn }.all { it.isEmpty() })
        assertEquals(TexasRules.legalActions(state), TexasRules.legalActions(rebuilt))
    }
}
