package io.github.lwb89dev.circolo.scala40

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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val deck = ScalaRules.deck(ScalaConfig())

/** The [copy]-th copy of a card (0 or 1). */
private fun c(rank: Rank, suit: Suit, copy: Int = 0): Card = deck.filter { it.face == CardFace.Suited(suit, rank) }[copy]

private fun joker(index: Int = 0): Card = deck.filter { it.isJoker }[index]

private val S = Suit.SWORDS // spades
private val H = Suit.CUPS // hearts
private val D = Suit.COINS // diamonds
private val C = Suit.CLUBS // clubs

/** A hand-built state, in the playing phase for seat [turn]. */
private fun playing(
    vararg hands: List<Card>,
    melds: List<Meld> = emptyList(),
    opened: Boolean = false,
    turnsCompleted: Int = 10,
    discard: List<Card> = listOf(c(Rank.TWO, D, 1)),
    phase: ScalaPhase = ScalaPhase.PLAY,
    turn: Int = 0,
): ScalaState {
    val config = ScalaConfig(players = hands.size)
    val used = (hands.flatMap { it } + melds.flatMap { it.cards } + discard).toSet()
    return ScalaState(
        config = config,
        phase = phase,
        turn = turn,
        stock = deck.filterNot { it in used },
        discard = discard,
        hands = hands.toList(),
        melds = melds,
        opened = List(hands.size) { opened },
        turnsCompleted = turnsCompleted,
    )
}

private fun meld(id: Int, vararg cards: Card, jokerSuit: Suit? = null): Meld =
    requireNotNull(Melds.of(cards.toList(), jokerSuit, id, 1))

private fun ScalaState.act(action: ScalaAction): ScalaState {
    val outcome = ScalaRules.apply(this, action)
    assertTrue("rifiutata: $outcome", outcome is Outcome.Accepted)
    return (outcome as Outcome.Accepted).state
}

private fun ScalaState.rejected(action: ScalaAction): String =
    (ScalaRules.apply(this, action) as Outcome.Rejected).violation.code

private fun lay(seat: Int, vararg melds: List<Card>) = ScalaAction.Lay(seat, melds.map { m -> MeldSpec(m.map { it.id }) })

class ScalaMeldTest {

    @Test
    fun `sets of different suits, at most four, one joker only`() {
        assertNotNull(Melds.of(listOf(c(Rank.NINE, S), c(Rank.NINE, H), c(Rank.NINE, D))))
        assertNull(Melds.of(listOf(c(Rank.NINE, S), c(Rank.NINE, S, 1), c(Rank.NINE, D))))
        assertNotNull(Melds.of(listOf(c(Rank.NINE, S), joker(), c(Rank.NINE, D))))
        assertNull(Melds.of(listOf(c(Rank.NINE, S), joker(), joker(1))))
        assertEquals(27, Melds.of(listOf(c(Rank.NINE, S), c(Rank.NINE, H), c(Rank.NINE, D)))!!.points)
        assertEquals(33, Melds.of(listOf(c(Rank.ACE, S), c(Rank.ACE, H), c(Rank.ACE, D)))!!.points)
    }

    @Test
    fun `runs have the ace low or high, without wrapping`() {
        val low = Melds.of(listOf(c(Rank.ACE, S), c(Rank.TWO, S), c(Rank.THREE, S)))!!
        assertEquals(1, low.low)
        assertEquals(6, low.points)
        val high = Melds.of(listOf(c(Rank.QUEEN, S), c(Rank.KING, S), c(Rank.ACE, S)))!!
        assertEquals(31, high.points)
        assertNull(Melds.of(listOf(c(Rank.KING, S), c(Rank.ACE, S), c(Rank.TWO, S))))
        // The joker is worth the card it stands for.
        assertEquals(30, Melds.of(listOf(c(Rank.JACK, S), joker(), c(Rank.KING, S)))!!.points)
        assertNull(Melds.of(listOf(c(Rank.JACK, S), c(Rank.QUEEN, H), c(Rank.KING, S))))
    }

    @Test
    fun `lay-offs and joker swap`() {
        val run = meld(1, c(Rank.SEVEN, H), joker(), c(Rank.NINE, H))
        assertNotNull(Melds.attach(run, c(Rank.TEN, H)))
        assertNotNull(Melds.attach(run, c(Rank.SIX, H)))
        assertNull(Melds.attach(run, c(Rank.EIGHT, H)))
        assertNull(Melds.attach(run, joker(1)))
        val (changed, freed) = Melds.swap(run, c(Rank.EIGHT, H, 1))!!
        assertTrue(freed.isJoker)
        assertEquals(24, changed.points)
        // The set with a joker declares a suit: only that one replaces it.
        val set = meld(2, c(Rank.KING, S), c(Rank.KING, H), joker(), jokerSuit = D)
        assertNull(Melds.swap(set, c(Rank.KING, C)))
        assertNotNull(Melds.swap(set, c(Rank.KING, D)))
        assertNotNull(Melds.attach(set, c(Rank.KING, C)))
        assertNull(Melds.attach(set, c(Rank.KING, D)))
    }

    @Test
    fun `the search finds the best opening`() {
        val hand = listOf(
            c(Rank.NINE, S), c(Rank.NINE, H), c(Rank.NINE, D),
            c(Rank.TEN, C), c(Rank.JACK, C), c(Rank.QUEEN, C),
            c(Rank.TWO, S), c(Rank.FIVE, H),
        )
        val best = MeldFinder.best(hand)
        assertEquals(57, best.sumOf { it.points })
    }
}

class ScalaRulesTest {

    @Test
    fun `opening needs at least 40 points`() {
        val fours = listOf(c(Rank.FOUR, S), c(Rank.FOUR, H), c(Rank.FOUR, D))
        val run = listOf(c(Rank.THREE, C), c(Rank.FOUR, C), c(Rank.FIVE, C), c(Rank.SIX, C), c(Rank.SEVEN, C))
        val low = playing(fours + run + c(Rank.KING, S) + c(Rank.TWO, H), listOf(c(Rank.ACE, D)))
        assertEquals(ScalaViolations.OPENING_TOO_LOW, low.rejected(lay(0, fours, run)))

        val nines = listOf(c(Rank.NINE, S), c(Rank.NINE, H), c(Rank.NINE, D))
        val high = listOf(c(Rank.TEN, C), c(Rank.JACK, C), c(Rank.QUEEN, C), c(Rank.KING, C))
        val state = playing(nines + high + c(Rank.TWO, H) + c(Rank.TWO, S), listOf(c(Rank.ACE, D)))
        val next = state.act(lay(0, nines, high))
        assertTrue(next.opened[0])
        assertEquals(2, next.hands[0].size)
    }

    @Test
    fun `before opening nothing is taken from the pile and afterwards the taken card must be used`() {
        val table = listOf(meld(1, c(Rank.FIVE, S), c(Rank.FIVE, H), c(Rank.FIVE, D)))
        val hand = listOf(c(Rank.TWO, S), c(Rank.KING, H), c(Rank.QUEEN, D))
        val closed = playing(hand, listOf(c(Rank.ACE, D)), melds = table, phase = ScalaPhase.DRAW, discard = listOf(c(Rank.FIVE, C)))
        assertEquals(ScalaViolations.NOT_OPENED, closed.rejected(ScalaAction.DrawDiscard(0)))

        val opened = closed.copy(opened = listOf(true, true))
        val drawn = opened.act(ScalaAction.DrawDiscard(0))
        assertEquals(ScalaViolations.MUST_USE_TAKEN, drawn.rejected(ScalaAction.Discard(0, c(Rank.TWO, S).id)))
        val used = drawn.act(ScalaAction.Attach(0, 1, c(Rank.FIVE, C).id))
        assertTrue(used.obligations.isEmpty())
        used.act(ScalaAction.Discard(0, c(Rank.TWO, S).id))

        // A card that cannot be used cannot be taken.
        val useless = opened.copy(discard = listOf(c(Rank.EIGHT, C)))
        assertEquals(ScalaViolations.UNUSABLE, useless.rejected(ScalaAction.DrawDiscard(0)))
    }

    @Test
    fun `the swapped joker goes back into play in the same turn`() {
        val table = listOf(meld(1, c(Rank.SEVEN, H), joker(), c(Rank.NINE, H)))
        val state = playing(
            listOf(c(Rank.EIGHT, H), c(Rank.TWO, S), c(Rank.KING, D)),
            listOf(c(Rank.ACE, D)),
            melds = table,
            opened = true,
        )
        val swapped = state.act(ScalaAction.Swap(0, 1, c(Rank.EIGHT, H).id))
        assertTrue(swapped.hands[0].any { it.isJoker })
        assertEquals(ScalaViolations.MUST_USE_TAKEN, swapped.rejected(ScalaAction.Discard(0, c(Rank.TWO, S).id)))
        val placed = swapped.act(ScalaAction.Attach(0, 1, joker().id, high = true))
        assertEquals(4, placed.melds.single().cards.size)
    }

    @Test
    fun `cards that can be laid off are not discarded, with the FISCA exceptions`() {
        val table = listOf(meld(1, c(Rank.FIVE, S), c(Rank.FIVE, H), c(Rank.FIVE, D)))
        val hand = listOf(c(Rank.FIVE, C), c(Rank.TWO, S), joker())
        val closed = playing(hand, listOf(c(Rank.ACE, D)), melds = table)
        assertEquals(ScalaViolations.CARD_FITS_TABLE, closed.rejected(ScalaAction.Discard(0, c(Rank.FIVE, C).id)))
        assertEquals(ScalaViolations.CANNOT_DISCARD_JOKER, closed.rejected(ScalaAction.Discard(0, joker().id)))
        // With two players, after opening, it is allowed.
        closed.copy(opened = listOf(true, true)).act(ScalaAction.Discard(0, c(Rank.FIVE, C).id))
        // With three it is not, not even after opening.
        val three = playing(hand, listOf(c(Rank.ACE, D)), listOf(c(Rank.ACE, H)), melds = table, opened = true)
        assertEquals(ScalaViolations.CARD_FITS_TABLE, three.rejected(ScalaAction.Discard(0, c(Rank.FIVE, C).id)))
    }

    @Test
    fun `nobody goes out in the first round or is left without a discard`() {
        val state = playing(listOf(c(Rank.TWO, S)), listOf(c(Rank.ACE, D)), turnsCompleted = 1, opened = true)
        assertEquals(ScalaViolations.NO_CLOSING_FIRST_ROUND, state.rejected(ScalaAction.Discard(0, c(Rank.TWO, S).id)))
        val nines = listOf(c(Rank.NINE, S), c(Rank.NINE, H), c(Rank.NINE, D))
        val all = playing(nines, listOf(c(Rank.ACE, D)), opened = true)
        assertEquals(ScalaViolations.MUST_KEEP_CARD, all.rejected(lay(0, nines)))
    }

    @Test
    fun `whoever goes out scores zero, the others the cards in hand and can be eliminated`() {
        val other = listOf(joker(), c(Rank.ACE, S), c(Rank.KING, H), c(Rank.SEVEN, D))
        val state = playing(listOf(c(Rank.TWO, S)), other, opened = true).copy(
            config = ScalaConfig(players = 2, targetScore = 50),
        )
        val outcome = ScalaRules.apply(state, ScalaAction.Discard(0, c(Rank.TWO, S).id)) as Outcome.Accepted
        val result = outcome.events.filterIsInstance<ScalaEvent.HandEnded>().single().result
        assertEquals(listOf(0, 25 + 11 + 10 + 7), result.points)
        assertEquals(listOf(1), result.eliminated)
        assertEquals(0, outcome.state.winner)
        assertEquals(ScalaPhase.MATCH_OVER, outcome.state.phase)
    }

    @Test
    fun `when the stock is finished the discards are reshuffled except the last`() {
        val last = c(Rank.THREE, C)
        val state = playing(
            listOf(c(Rank.TWO, S), c(Rank.TWO, H)),
            listOf(c(Rank.ACE, D)),
            discard = listOf(c(Rank.FOUR, S), c(Rank.SIX, H), c(Rank.EIGHT, D)),
        ).let { it.copy(stock = listOf(last), phase = ScalaPhase.DRAW) }
        val discarded = state.act(ScalaAction.DrawStock(0)).act(ScalaAction.Discard(0, last.id))
        assertEquals(ScalaPhase.AWAITING_RESHUFFLE, discarded.phase)
        val order = SeededDeckAuthority(1).order(discarded.shuffleCount, deck)
        val reshuffled = discarded.act(ScalaAction.Deal(order))
        assertEquals(listOf(last), reshuffled.discard)
        assertEquals(3, reshuffled.stock.size)
        assertEquals(Actor.Player(1), ScalaRules.actor(reshuffled))
    }

    @Test
    fun `at the fourth exhaustion of the stock the hand is void with no points`() {
        val last = c(Rank.THREE, C)
        val state = playing(
            listOf(c(Rank.TWO, S), c(Rank.TWO, H)),
            listOf(c(Rank.KING, D)),
            discard = listOf(c(Rank.FOUR, S), c(Rank.SIX, H)),
        ).copy(stock = listOf(last), phase = ScalaPhase.DRAW, reshuffles = ScalaConfig.MAX_RESHUFFLES)
        val drawn = state.act(ScalaAction.DrawStock(0))
        val outcome = ScalaRules.apply(drawn, ScalaAction.Discard(0, last.id)) as Outcome.Accepted
        val result = outcome.events.filterIsInstance<ScalaEvent.HandEnded>().single().result
        assertNull(result.closer)
        assertEquals(listOf(0, 0), result.points)
        assertEquals(ScalaPhase.AWAITING_DEAL, outcome.state.phase)
    }
}

class ScalaPropertyTest {

    @Test
    fun `random games keep all 108 cards, never get stuck and can be replayed`() {
        var closed = 0
        var swaps = 0
        var reshuffles = 0
        repeat(250) { game ->
            val config = ScalaConfig(players = 2 + game % 3, targetScore = 1, firstDealer = 0)
            val match = Match(ScalaRules, ScalaRules.newGame(config))
            val authority = SeededDeckAuthority(game.toLong())
            val random = SplitMix64(game * 5L)
            var steps = 0
            while (match.actor != Actor.Nobody && steps < 1_500) {
                steps++
                if (match.actor == Actor.Dealer) {
                    val outcome = match.dealWith(authority) as Outcome.Accepted
                    if (ScalaEvent.Reshuffled in outcome.events) reshuffles++
                } else {
                    val actions = ScalaRules.legalActions(match.state)
                    assertTrue("stuck: ${match.state.phase} game $game", actions.isNotEmpty())
                    // Laying down and off whenever possible moves the hand forward.
                    val progress = actions.filter { it is ScalaAction.Lay || it is ScalaAction.Attach || it is ScalaAction.Swap }
                    val action = if (progress.isNotEmpty() && random.below(10) < 8) {
                        progress[random.below(progress.size)]
                    } else {
                        actions[random.below(actions.size)]
                    }
                    if (action is ScalaAction.Swap) swaps++
                    val outcome = match.submit(action)
                    assertTrue("$action", outcome is Outcome.Accepted)
                    (outcome as Outcome.Accepted).events.filterIsInstance<ScalaEvent.HandEnded>()
                        .forEach { if (it.result.closer != null) closed++ }
                }
                assertEquals(
                    "game $game",
                    emptyList<String>(),
                    Invariants.cardConservation(deck, ScalaRules.zones(match.state)),
                )
                match.state.melds.forEach { meld ->
                    assertNotNull("invalid meld", Melds.of(meld.cards, meld.jokerSuit))
                }
            }
            val serializer = ListSerializer(ScalaAction.serializer())
            val log = Json.decodeFromString(serializer, Json.encodeToString(serializer, match.log))
            assertEquals(match.state, Match(ScalaRules, ScalaRules.newGame(config), log).state)
        }
        assertTrue("too few goings out: $closed", closed > 100)
        assertTrue("a joker was never swapped", swaps > 0)
        assertTrue("never reshuffled", reshuffles > 0)
    }

    @Test
    fun `the observation reveals neither hands nor stock and is enough to check the moves`() {
        val match = Match(ScalaRules, ScalaRules.newGame(ScalaConfig(players = 3)))
        match.dealWith(SeededDeckAuthority(4))
        repeat(6) {
            match.submit(ScalaRules.legalActions(match.state).first())
        }
        val state = match.state
        val seat = state.turn
        val observation = ScalaRules.observe(state, seat)
        val hidden = state.hands.filterIndexed { index, _ -> index != seat }.flatten() + state.stock
        assertEquals(hidden.size, observation.unseen().size + observation.known.sumOf { it.size })
        // Moves computed from the observation are legal in the true state.
        ScalaRules.legalActions(observation.asState()).forEach { action ->
            if (action !is ScalaAction.DrawStock) assertTrue(ScalaRules.apply(state, action) is Outcome.Accepted)
        }
    }
}
