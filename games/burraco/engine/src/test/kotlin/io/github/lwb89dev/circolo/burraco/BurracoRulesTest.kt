package io.github.lwb89dev.circolo.burraco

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

private val deck = BurracoRules.deck(BurracoConfig())

private val S = Suit.SWORDS // spades
private val H = Suit.CUPS // hearts
private val D = Suit.COINS // diamonds
private val C = Suit.CLUBS // clubs

/** The [copy]-th copy of a card (0 or 1). */
private fun c(rank: Rank, suit: Suit, copy: Int = 0): Card = deck.filter { it.face == CardFace.Suited(suit, rank) }[copy]

private fun joker(index: Int = 0): Card = deck.filter { it.isJoker }[index]

private fun meld(vararg cards: Card, id: Int = 1, side: Int = 0): Meld = requireNotNull(Melds.of(cards.toList(), id, side))

/** The ranks in order, with `*` before the wild: easy to read in comparisons. */
private fun Meld?.show(): String? = this?.cards?.mapIndexed { index, card ->
    (if (index == wild) "*" else "") + (card.rank?.code ?: "J")
}?.joinToString(" ")

private val ranks = listOf(
    Rank.ACE, Rank.TWO, Rank.THREE, Rank.FOUR, Rank.FIVE, Rank.SIX, Rank.SEVEN,
    Rank.EIGHT, Rank.NINE, Rank.TEN, Rank.JACK, Rank.QUEEN, Rank.KING,
)

/** A natural run of spades (or of [suit]) from [from] to [to]. */
private fun run(from: Int, to: Int, suit: Suit = S, copy: Int = 0): List<Card> =
    (from..to).map { c(ranks[(it - 1) % 13], suit, copy) }

/** A hand-built state, in the playing phase. */
private fun playing(
    vararg hands: List<Card>,
    melds: List<Meld> = emptyList(),
    taken: List<Boolean> = listOf(false, false),
    discard: List<Card> = listOf(c(Rank.FOUR, D, 1)),
    stock: Int = 20,
    phase: BurracoPhase = BurracoPhase.PLAY,
    turn: Int = 0,
    config: BurracoConfig = BurracoConfig(players = hands.size),
): BurracoState {
    val used = (hands.flatMap { it } + melds.flatMap { it.cards } + discard).toSet()
    val rest = deck.filterNot { it in used }
    val free = taken.count { !it }
    return BurracoState(
        config = config,
        phase = phase,
        turn = turn,
        hands = hands.toList(),
        melds = melds,
        taken = taken,
        discard = discard,
        pozzetti = List(free) { rest.subList(it * 11, it * 11 + 11) },
        stock = rest.drop(free * 11).take(stock),
    )
}

private fun BurracoState.act(action: BurracoAction): BurracoState {
    val outcome = BurracoRules.apply(this, action)
    assertTrue("rifiutata: $action $outcome", outcome is Outcome.Accepted)
    return (outcome as Outcome.Accepted).state
}

private fun BurracoState.rejected(action: BurracoAction): String =
    (BurracoRules.apply(this, action) as Outcome.Rejected).violation.code

private fun lay(seat: Int, cards: List<Card>) = BurracoAction.Lay(seat, cards.map { it.id })

private fun discard(seat: Int, card: Card) = BurracoAction.Discard(seat, card.id)

class BurracoMeldTest {

    @Test
    fun `sets with a single wild and no set of twos`() {
        assertEquals("king king king", meld(c(Rank.KING, S), c(Rank.KING, H), c(Rank.KING, S, 1)).show())
        assertEquals("king king *J", meld(c(Rank.KING, S), joker(), c(Rank.KING, H)).show())
        assertEquals("king king *2", meld(c(Rank.KING, S), c(Rank.TWO, S), c(Rank.KING, H)).show())
        assertNull(Melds.of(listOf(c(Rank.KING, S), joker(), c(Rank.TWO, H))))
        assertNull(Melds.of(listOf(c(Rank.TWO, S), c(Rank.TWO, H), c(Rank.TWO, D))))
        assertNull(Melds.of(listOf(c(Rank.KING, S), joker(), joker(1))))
    }

    @Test
    fun `the free wild goes to the bottom, to the top only if the ace is below`() {
        assertEquals("*J 5 6", meld(c(Rank.FIVE, S), c(Rank.SIX, S), joker()).show())
        assertEquals(4, meld(c(Rank.FIVE, S), c(Rank.SIX, S), joker()).low)
        assertEquals("4 *J 6", meld(c(Rank.SIX, S), joker(), c(Rank.FOUR, S)).show())
        assertEquals("ace 2 *J", meld(c(Rank.ACE, S), c(Rank.TWO, S), joker()).show())
        assertEquals("*J queen king ace".drop(3), meld(c(Rank.QUEEN, S), c(Rank.KING, S), c(Rank.ACE, S)).show())
        assertNull(Melds.of(listOf(c(Rank.FIVE, S), c(Rank.SIX, H), c(Rank.SEVEN, S))))
        assertNull(Melds.of(listOf(c(Rank.FIVE, S), c(Rank.EIGHT, S), joker())))
    }

    @Test
    fun `the suit's pinella in the place of the two is natural`() {
        assertNull(meld(c(Rank.TWO, S), c(Rank.THREE, S), c(Rank.FOUR, S)).wild)
        assertEquals("*2 3 4", meld(c(Rank.TWO, H), c(Rank.THREE, S), c(Rank.FOUR, S)).show())
        assertEquals("*J 2 3", meld(c(Rank.TWO, S), c(Rank.THREE, S), joker()).show())
    }

    @Test
    fun `the wild stays put until the card it replaces arrives`() {
        val low = meld(c(Rank.FOUR, S), c(Rank.FIVE, S), joker()) // joker 4 5, joker in place of the 3
        assertEquals("*J 4 5 6", Melds.attach(low, c(Rank.SIX, S)).show())
        assertNull(Melds.attach(low, c(Rank.SEVEN, S)))
        // The 3 arrives: the joker moves down.
        assertEquals("*J 3 4 5", Melds.attach(low, c(Rank.THREE, S)).show())

        val inside = meld(c(Rank.FOUR, S), joker(), c(Rank.SIX, S))
        assertEquals("*J 4 5 6", Melds.attach(inside, c(Rank.FIVE, S)).show())
        assertEquals("3 4 *J 6", Melds.attach(inside, c(Rank.THREE, S)).show())
        assertNull(Melds.attach(inside, joker(1)))
        assertNull(Melds.attach(inside, c(Rank.SEVEN, H)))
    }

    @Test
    fun `several cards together, also with the wild covering a gap`() {
        val low = meld(*run(3, 5).toTypedArray())
        assertEquals("3 4 5 *J 7", Melds.attachAll(low, listOf(c(Rank.SEVEN, S), joker())).show())
        assertEquals("3 4 5 6 7", Melds.attachAll(low, listOf(c(Rank.SEVEN, S), c(Rank.SIX, S))).show())
        assertNull(Melds.attachAll(low, listOf(c(Rank.EIGHT, S), joker())))
        assertNull(Melds.attachAll(low, listOf(joker(), joker(1))))
        val high = meld(*run(9, 11).toTypedArray())
        assertEquals("9 10 jack *J king ace", Melds.attachAll(high, listOf(c(Rank.KING, S), joker(), c(Rank.ACE, S))).show())
    }

    @Test
    fun `example of article 10, the natural pinella becomes wild and then goes back`() {
        val start = meld(*run(2, 6).toTypedArray())
        val moved = Melds.attach(start, c(Rank.EIGHT, S))
        assertEquals("3 4 5 6 *2 8", moved.show())
        assertEquals("2 3 4 5 6 7 8", Melds.attach(moved!!, c(Rank.SEVEN, S)).show())
        assertNull(Melds.attach(moved, c(Rank.SEVEN, H)))
    }

    @Test
    fun `a pinella that ends up in the place of the two becomes natural again`() {
        // The pinella of spades stands for the 3; when the 3 arrives it moves down to its place.
        val dirty = meld(c(Rank.TWO, S), c(Rank.FOUR, S), c(Rank.FIVE, S))
        assertEquals("*2 4 5", dirty.show())
        val clean = Melds.attach(dirty, c(Rank.THREE, S))!!
        assertEquals("2 3 4 5", clean.show())
        assertNull(clean.wild)
    }

    @Test
    fun `the ace goes at the top or bottom, and at most thirteen naturals plus one wild`() {
        val full = meld(*(run(1, 13).toTypedArray()))
        assertEquals(13, full.cards.size)
        assertNull(Melds.attach(full, c(Rank.ACE, S, 1)))
        val fourteen = Melds.attach(full, joker())!!
        assertEquals(14, fourteen.cards.size)
        assertEquals(13, fourteen.wild)
        val high = meld(c(Rank.QUEEN, S), c(Rank.KING, S), c(Rank.ACE, S))
        assertEquals("jack queen king ace", Melds.attach(high, c(Rank.JACK, S)).show())
    }

    @Test
    fun `clean, semi-clean and dirty burraco`() {
        assertEquals(Burraco.CLEAN, meld(*run(3, 9).toTypedArray()).burraco)
        assertEquals(Burraco.CLEAN, meld(*run(2, 8).toTypedArray()).burraco)
        assertNull(meld(*run(3, 8).toTypedArray()).burraco)
        assertEquals(Burraco.DIRTY, meld(*(run(3, 6) + joker() + run(8, 9)).toTypedArray()).burraco)
        assertEquals(Burraco.SEMI, meld(*(run(3, 9) + joker()).toTypedArray()).burraco)
        assertEquals(Burraco.DIRTY, meld(*(run(3, 8) + joker()).toTypedArray()).burraco)
        val kings = listOf(c(Rank.KING, S), c(Rank.KING, H), c(Rank.KING, D), c(Rank.KING, C))
        val more = listOf(c(Rank.KING, S, 1), c(Rank.KING, H, 1))
        assertEquals(Burraco.DIRTY, meld(*(kings + more + joker()).toTypedArray()).burraco)
        assertEquals(Burraco.SEMI, meld(*(kings + more + c(Rank.KING, D, 1) + joker()).toTypedArray()).burraco)
    }

    @Test
    fun `two sets of the same rank only if the first is full with a wild`() {
        val clean = meld(c(Rank.KING, S), c(Rank.KING, H), c(Rank.KING, D))
        val dirty = meld(c(Rank.KING, S, 1), c(Rank.KING, H, 1), joker(1))
        assertTrue(Melds.duplicates(dirty, listOf(clean)))
        val full = meld(c(Rank.KING, C), c(Rank.KING, C, 1), joker())
        assertTrue(!Melds.duplicates(dirty, listOf(full)))
    }
}

class BurracoRulesTest {

    @Test
    fun `eleven cards, two pozzetti and the first discard`() {
        for ((players, stock) in listOf(4 to 41, 2 to 63)) {
            val match = Match(BurracoRules, BurracoRules.newGame(BurracoConfig(players = players)))
            match.dealWith(SeededDeckAuthority(1))
            val state = match.state
            assertTrue(state.hands.all { it.size == 11 })
            assertEquals(listOf(11, 11), state.pozzetti.map { it.size })
            assertEquals(1, state.discard.size)
            assertEquals(stock, state.stock.size)
            assertEquals(Actor.Player(1), BurracoRules.actor(state))
        }
    }

    @Test
    fun `the only card picked up cannot be discarded again, its twin can`() {
        val taken = c(Rank.NINE, H)
        val twin = c(Rank.NINE, H, 1)
        val state = playing(listOf(twin, c(Rank.KING, S)), listOf(c(Rank.ACE, D)), discard = listOf(taken), phase = BurracoPhase.DRAW)
        val after = state.act(BurracoAction.TakeDiscard(0))
        assertEquals(3, after.hands[0].size)
        assertEquals(BurracoViolations.DISCARD_TAKEN, after.rejected(discard(0, taken)))
        after.act(discard(0, twin))
        // If the pile has more cards, any of them may be discarded.
        val two = state.copy(discard = listOf(c(Rank.THREE, C), taken)).act(BurracoAction.TakeDiscard(0))
        two.act(discard(0, taken))
    }

    @Test
    fun `pozzetto on the fly by laying everything down`() {
        val trio = listOf(c(Rank.NINE, S), c(Rank.NINE, H), c(Rank.NINE, D))
        val state = playing(trio, listOf(c(Rank.ACE, D)))
        val after = state.act(lay(0, trio))
        assertEquals(11, after.hands[0].size)
        assertEquals(listOf(true, false), after.taken)
        assertEquals(1, after.pozzetti.size)
        assertEquals(BurracoPhase.PLAY, after.phase)
        assertEquals(0, after.turn)
    }

    @Test
    fun `pozzetto with the discard, played from the next turn`() {
        val last = joker()
        val state = playing(listOf(last), listOf(c(Rank.ACE, D)))
        val after = state.act(discard(0, last))
        assertEquals(11, after.hands[0].size)
        assertEquals(1, after.turn)
        assertEquals(BurracoPhase.DRAW, after.phase)
    }

    @Test
    fun `going out needs pozzetto, burraco and a discard that is not wild`() {
        val trio = listOf(c(Rank.NINE, H), c(Rank.NINE, D), c(Rank.NINE, C))
        // Without a burraco one cannot be left with a single card after the pozzetto.
        val none = playing(trio + c(Rank.KING, H), listOf(c(Rank.ACE, D)), taken = listOf(true, false))
        assertEquals(BurracoViolations.NO_BURRACO, none.rejected(lay(0, trio)))

        val burraco = meld(*run(3, 9).toTypedArray())
        val wild = playing(trio + joker(1), listOf(c(Rank.ACE, D)), melds = listOf(burraco), taken = listOf(true, false))
        assertEquals(BurracoViolations.CLOSE_WITH_WILD, wild.rejected(lay(0, trio)))
        // Going out by laying everything down is not allowed.
        val all = playing(trio, listOf(c(Rank.ACE, D)), melds = listOf(burraco), taken = listOf(true, false))
        assertEquals(BurracoViolations.MUST_KEEP_CARD, all.rejected(lay(0, trio)))
    }

    @Test
    fun `whoever goes out scores a hundred, the other pair pays hand and missed pozzetto`() {
        val burraco = meld(*run(3, 9).toTypedArray())
        val last = c(Rank.KING, H)
        val other = listOf(joker(), c(Rank.ACE, D))
        val state = playing(listOf(last), other, melds = listOf(burraco), taken = listOf(true, false))
        val outcome = BurracoRules.apply(state, discard(0, last)) as Outcome.Accepted
        val result = outcome.events.filterIsInstance<BurracoEvent.HandEnded>().single().result
        assertEquals(HandEnd.CLOSED, result.end)
        assertEquals(SideScore(table = 45, burraco = 200, closing = 100, hand = 0, pozzetto = 0), result.sides[0])
        assertEquals(SideScore(table = 0, burraco = 0, closing = 0, hand = 45, pozzetto = 100), result.sides[1])
        assertEquals(listOf(345, -145), outcome.state.scores)
        assertEquals(BurracoPhase.AWAITING_DEAL, outcome.state.phase)
        assertEquals(1, outcome.state.dealer)
    }

    @Test
    fun `with four players the pair shares melds, pozzetto and points`() {
        val burraco = meld(*run(3, 9).toTypedArray())
        val ten = c(Rank.TEN, S)
        val state = playing(
            listOf(c(Rank.KING, H)), listOf(c(Rank.ACE, D)), listOf(ten, c(Rank.FOUR, H)), listOf(c(Rank.ACE, H)),
            melds = listOf(burraco),
            turn = 2,
        )
        val after = state.act(BurracoAction.Attach(2, 1, listOf(ten.id)))
        assertEquals(8, after.melds.single().cards.size)
        assertEquals(BurracoViolations.CANNOT_ATTACH, after.copy(turn = 3).rejected(BurracoAction.Attach(3, 1, listOf(c(Rank.ACE, H).id))))
    }

    @Test
    fun `whoever draws the third-from-last card takes the last turn`() {
        val state = playing(listOf(c(Rank.KING, S)), listOf(c(Rank.ACE, D)), stock = 3, phase = BurracoPhase.DRAW)
        val drawn = state.act(BurracoAction.DrawStock(0))
        assertTrue(drawn.lastTurn)
        val outcome = BurracoRules.apply(drawn, discard(0, c(Rank.KING, S))) as Outcome.Accepted
        val result = outcome.events.filterIsInstance<BurracoEvent.HandEnded>().single().result
        assertEquals(HandEnd.STOCK, result.end)
        assertTrue(result.sides.all { it.closing == 0 })
    }

    @Test
    fun `four card swaps in a row stop the hand`() {
        var state = playing(
            listOf(c(Rank.KING, S), c(Rank.SEVEN, H)),
            listOf(c(Rank.ACE, D), c(Rank.NINE, C)),
            discard = listOf(c(Rank.FIVE, D)),
            phase = BurracoPhase.DRAW,
        )
        repeat(4) {
            assertEquals(null, state.lastHand)
            val seat = state.turn
            val own = state.hands[seat].first()
            state = state.act(BurracoAction.TakeDiscard(seat)).act(discard(seat, own))
        }
        val result = requireNotNull(state.lastHand)
        assertEquals(HandEnd.STALEMATE, result.end)
        // Nobody went to the pozzetto: the penalty is not counted.
        assertTrue(result.sides.all { it.pozzetto == 0 })
    }

    @Test
    fun `you win by passing the target, on a tie play goes on`() {
        val burraco = meld(*run(3, 9).toTypedArray())
        val last = c(Rank.KING, H)
        val config = BurracoConfig(players = 2, targetScore = 1005)
        val state = playing(listOf(last), listOf(c(Rank.ACE, D)), melds = listOf(burraco), taken = listOf(true, true), config = config)
        val won = state.copy(scores = listOf(700, 900)).act(discard(0, last))
        assertEquals(0, won.winner)
        assertEquals(BurracoPhase.MATCH_OVER, won.phase)
        val tie = state.copy(scores = listOf(800, 800 + 345 + 15)).act(discard(0, last))
        assertEquals(null, tie.winner)
        assertEquals(BurracoPhase.AWAITING_DEAL, tie.phase)
    }
}

class BurracoPropertyTest {

    private fun checkMeld(meld: Meld) {
        val naturals = meld.cards.indices.filter { it != meld.wild }
        if (meld.kind == MeldKind.SET) {
            assertTrue(naturals.all { Melds.position(meld.cards[it].rank!!) == meld.low })
        } else {
            assertTrue("$meld", meld.low >= 1 && meld.high <= 14)
            for (index in naturals) {
                val card = meld.cards[index]
                val position = meld.low + index
                val expected = Melds.position(card.rank!!)
                assertTrue("$meld", card.suit == meld.suit && (expected == position || expected == 1 && position == 14))
            }
            assertTrue("$meld", naturals.count { meld.cards[it].rank == Rank.ACE } <= 1)
        }
        meld.wild?.let { assertTrue(Melds.isWild(meld.cards[it])) }
        assertTrue(meld.cards.size >= 3)
    }

    @Test
    fun `random games keep all 108 cards, never get stuck and can be replayed`() {
        val ends = HashMap<HandEnd, Int>()
        var burracos = 0
        var pozzetti = 0
        repeat(200) { game ->
            val config = BurracoConfig(players = if (game % 2 == 0) 2 else 4, targetScore = 1)
            val match = Match(BurracoRules, BurracoRules.newGame(config))
            val authority = SeededDeckAuthority(game.toLong())
            val random = SplitMix64(game * 7L)
            var steps = 0
            while (match.actor != Actor.Nobody && steps < 3_000) {
                steps++
                if (match.actor == Actor.Dealer) {
                    match.dealWith(authority)
                } else {
                    val actions = BurracoRules.legalActions(match.state)
                    assertTrue("stuck: ${match.state.phase} game $game", actions.isNotEmpty())
                    val progress = actions.filter { it is BurracoAction.Lay || it is BurracoAction.Attach }
                    val action = if (progress.isNotEmpty() && random.below(10) < 9) {
                        progress[random.below(progress.size)]
                    } else {
                        actions[random.below(actions.size)]
                    }
                    val outcome = match.submit(action)
                    assertTrue("$action", outcome is Outcome.Accepted)
                    (outcome as Outcome.Accepted).events.forEach { event ->
                        if (event is BurracoEvent.HandEnded) ends.merge(event.result.end, 1, Int::plus)
                        if (event is BurracoEvent.TookPozzetto) pozzetti++
                    }
                    burracos += outcome.events.filterIsInstance<BurracoEvent.Attached>()
                        .count { it.meld.cards.size == BurracoConfig.BURRACO_SIZE }
                }
                assertEquals(
                    "game $game",
                    emptyList<String>(),
                    Invariants.cardConservation(deck, BurracoRules.zones(match.state)),
                )
                match.state.melds.forEach(::checkMeld)
            }
            assertEquals("endless game $game", Actor.Nobody, match.actor)
            val serializer = ListSerializer(BurracoAction.serializer())
            val log = Json.decodeFromString(serializer, Json.encodeToString(serializer, match.log))
            assertEquals(match.state, Match(BurracoRules, BurracoRules.newGame(config), log).state)
        }
        assertTrue("too few goings out: $ends", (ends[HandEnd.CLOSED] ?: 0) > 20)
        assertTrue("never reached the pozzetto", pozzetti > 100)
        assertTrue("never a burraco", burracos > 20)
    }

    @Test
    fun `the observation reveals no hands, pozzetti or stock`() {
        val match = Match(BurracoRules, BurracoRules.newGame(BurracoConfig(players = 4)))
        match.dealWith(SeededDeckAuthority(4))
        repeat(12) { match.submit(BurracoRules.legalActions(match.state).first()) }
        val state = match.state
        val seat = state.turn
        val observation = BurracoRules.observe(state, seat)
        val hidden = state.hands.filterIndexed { index, _ -> index != seat }.flatten() +
            state.stock + state.pozzetti.flatten()
        assertEquals(hidden.size, observation.unseen().size)
        assertNotNull(observation.asState())
        BurracoRules.legalActions(observation.asState()).forEach { action ->
            if (action !is BurracoAction.DrawStock) assertTrue("$action", BurracoRules.apply(state, action) is Outcome.Accepted)
        }
    }
}
