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

/** Una carta del mazzo di [state], per costruire situazioni a mano. */
private fun PokerRules.card(state: PokerState, rank: Rank, suit: Suit): Card =
    deck(state).first { it.face == CardFace.Suited(suit, rank) }

class TexasRulesTest {

    @Test
    fun `bui e ordine di parola, in tre e in due`() {
        val three = TexasRules.dealt(texas(3))
        assertEquals(listOf(0, 5, 10), three.bets)
        assertEquals(0, three.turn) // dopo il grande buio
        val two = TexasRules.dealt(texas(2))
        assertEquals(listOf(5, 10), two.bets) // il mazziere mette il piccolo
        assertEquals(0, two.turn) // e parla per primo prima del flop
        val after = TexasRules.act(TexasRules.act(two, PokerAction.Call(0)), PokerAction.Check(1))
        assertEquals(Street.FLOP, after.street)
        assertEquals(3, after.board.size)
        assertEquals(1, after.turn) // dopo il flop il mazziere parla per ultimo
    }

    @Test
    fun `il grande buio può rilanciare quando tutti hanno solo visto`() {
        var state = TexasRules.dealt(texas(3))
        state = TexasRules.act(state, PokerAction.Call(0))
        state = TexasRules.act(state, PokerAction.Call(1))
        assertEquals(2, state.turn)
        assertEquals(20..1_000, TexasRules.raiseRange(state))
    }

    @Test
    fun `il rilancio minimo è pari all'ultimo`() {
        var state = TexasRules.dealt(texas(3))
        assertEquals(PokerViolations.BET_TOO_SMALL, TexasRules.rejected(state, PokerAction.Raise(0, 15)))
        state = TexasRules.act(state, PokerAction.Raise(0, 40))
        assertEquals(70, TexasRules.raiseRange(state)!!.first)
    }

    @Test
    fun `un all-in sotto il minimo non riapre a chi ha già parlato`() {
        var state = TexasRules.dealt(texas(3))
        // Il posto 1 ha pochissime fiches.
        state = state.copy(stacks = listOf(state.stacks[0], 45, state.stacks[2]))
        state = TexasRules.act(state, PokerAction.Raise(0, 40))
        state = TexasRules.act(state, PokerAction.Raise(1, 50)) // tutto: solo 10 in più
        assertEquals(2, state.turn)
        assertTrue(TexasRules.raiseRange(state) != null) // non aveva ancora parlato
        state = TexasRules.act(state, PokerAction.Call(2))
        assertEquals(0, state.turn)
        assertNull(TexasRules.raiseRange(state))
        assertEquals(PokerViolations.CANNOT_RAISE, TexasRules.rejected(state, PokerAction.Raise(0, 200)))
    }

    @Test
    fun `piatti laterali, ciascuno al migliore tra chi vi ha messo`() {
        var state = TexasRules.dealt(texas(3))
        // Carte scelte: il corto ha gli assi, gli altri due re e donne.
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
        state = TexasRules.act(state, PokerAction.Call(1)) // all-in per 100
        val outcome = TexasRules.apply(state, PokerAction.Call(2)) as Outcome.Accepted
        var next = outcome.state
        // Chi ha ancora fiches bussa fino allo showdown.
        while (next.phase == PokerPhase.BETTING) next = TexasRules.act(next, PokerAction.Check(next.turn))
        val result = requireNotNull(next.lastHand)
        assertEquals(listOf(300, 400), result.pots.map { it.amount })
        assertEquals(listOf(1), result.pots[0].winners) // gli assi vincono il piatto principale
        assertEquals(listOf(0), result.pots[1].winners) // i re il laterale
        assertEquals(0, result.delta.sum())
    }

    private fun PokerState.deckLeft(used: Set<Card>): List<Card> = TexasRules.deck(config).filterNot { it in used }

    @Test
    fun `chi resta solo prende il piatto senza mostrare`() {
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
    fun `non si lascia quando si può bussare`() {
        var state = TexasRules.dealt(texas(2))
        state = TexasRules.act(state, PokerAction.Call(0))
        assertEquals(PokerViolations.NOTHING_TO_CALL, TexasRules.rejected(state, PokerAction.Fold(1)))
    }
}

class ItalianPokerRulesTest {

    @Test
    fun `mazzo ridotto, invito e cinque carte`() {
        val state = ItalianPokerRules.dealt(italian(4))
        assertEquals(32, ItalianPokerRules.deck(state).size)
        assertTrue(state.hands.all { it.size == 5 })
        assertEquals(40, ItalianPokerRules.pot(state))
        assertEquals(1, state.turn)
        assertEquals(40, ItalianPokerRules.deck(italian(6)).size)
    }

    @Test
    fun `si apre solo con il requisito, che sale se passano tutti`() {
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
        // «Fanti o meglio»: anche una doppia coppia bassa apre.
        val twoPair = listOf(
            c(Rank.NINE, Suit.CUPS), c(Rank.NINE, Suit.COINS), c(Rank.TEN, Suit.SWORDS),
            c(Rank.TEN, Suit.CLUBS), c(Rank.ACE, Suit.CLUBS),
        )
        assertTrue(ItalianPokerRules.canOpen(twoPair, 2, 9))
        assertTrue(ItalianPokerRules.canOpen(jacks, 0, 9))
        assertTrue(!ItalianPokerRules.canOpen(jacks, 1, 9)) // ora servono le donne
        assertTrue(ItalianPokerRules.canOpen(jacks, 3, 9)) // e dopo i re si ricomincia
        // Quattro di fila dello stesso seme aprono senza coppie.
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
    fun `dopo l'apertura anche chi aveva passato parla, poi si cambia`() {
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
        assertEquals(2, state.turn) // chi ha aperto
        // Al piatto: non più di quanto c'è.
        assertEquals(ItalianPokerRules.pot(state), ItalianPokerRules.raiseRange(state)!!.last)
    }

    @Test
    fun `se il mazzo finisce si rimescolano gli scarti, non i propri`() {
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
                assertTrue("bloccato: ${match.state.phase} seme $seed", actions.isNotEmpty())
                // Più spesso si resta in gioco, così si arriva agli showdown.
                val passive = actions.filter { it !is PokerAction.Fold }
                val action = if (random.below(10) < 7) passive[random.below(passive.size)] else actions[random.below(actions.size)]
                val outcome = match.submit(action)
                assertTrue("$action", outcome is Outcome.Accepted)
                (outcome as Outcome.Accepted).events.filterIsInstance<PokerEvent.HandEnded>().forEach {
                    hands++
                    if (it.result.shown.isNotEmpty()) showdowns++
                    // Nessun posto vince più di quanto c'era nei piatti.
                    assertTrue(it.result.delta.max() <= it.result.pots.sumOf { pot -> pot.amount })
                }
            }
            val state = match.state
            assertEquals("fiches perse, seme $seed", total, state.stacks.sum() + state.committed.sum() + state.carried)
            assertEquals(
                "carte, seme $seed",
                emptyList<String>(),
                Invariants.cardConservation(rules.deck(state), rules.zones(state)),
            )
        }
        assertEquals("partita $seed senza fine", Actor.Nobody, match.actor)
        val serializer = ListSerializer(PokerAction.serializer())
        val log = Json.decodeFromString(serializer, Json.encodeToString(serializer, match.log))
        assertEquals(match.state, Match(rules, rules.newGame(config), log).state)
        return hands to showdowns
    }

    @Test
    fun `partite casuali conservano fiches e carte, finiscono e si rigiocano`() {
        for (rules in listOf(TexasRules, ItalianPokerRules)) {
            var hands = 0
            var showdowns = 0
            repeat(150) { game ->
                val config = PokerConfig(
                    rules.variant,
                    players = 2 + game % 5,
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
            assertTrue("${rules.variant}: $hands mani, $showdowns showdown", hands > 250 && showdowns > 100)
        }
    }

    @Test
    fun `l'osservazione non svela carte altrui né il mazzo`() {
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
