package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.Invariants
import io.github.lwb89dev.circolo.engine.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun options(table: List<Card>, played: Card): Set<Set<Card>> =
    Captures.options(table, ScopaValues.capture(played)).map { it.toSet() }.toSet()

private fun ScopaState.after(action: ScopaAction): ScopaState =
    when (val outcome = ScopaRules.apply(this, action)) {
        is Outcome.Accepted -> outcome.state.also { assertConserved(it) }
        is Outcome.Rejected -> error("action rejected: ${outcome.violation.code}")
    }

private fun ScopaState.rejection(action: ScopaAction): String =
    (ScopaRules.apply(this, action) as Outcome.Rejected).violation.code

private fun assertConserved(state: ScopaState) {
    assertEquals(emptyList<String>(), Invariants.cardConservation(DECK, ScopaRules.zones(state)))
}

/** The capture examples of the reference page (pagat, table A 3 4 5 7). */
class CaptureTest {
    private val table = cards("AD", "3K", "4S", "5B", "7K")

    @Test
    fun `a card of equal value takes precedence over the sum`() {
        assertEquals(setOf(setOf(c("3K"))), options(table, c("3D")))
        assertEquals(setOf(setOf(c("5B"))), options(table, c("5D")))
    }

    @Test
    fun `without a single card all sums are valid`() {
        // With the 9 both 4+5 and ace+3+5 are fine.
        assertEquals(
            setOf(setOf(c("4S"), c("5B")), setOf(c("AD"), c("3K"), c("5B"))),
            options(table, c("CD")),
        )
        assertEquals(setOf(setOf(c("AD"), c("5B"))), options(table, c("6D")))
        assertEquals(
            setOf(
                setOf(c("5B"), c("3K")),
                setOf(c("4S"), c("3K"), c("AD")),
                setOf(c("7K"), c("AD")),
            ),
            options(table, c("FD")),
        )
    }

    @Test
    fun `with several cards of equal value only one is taken`() {
        val pair = cards("4D", "4K", "AS", "3B")
        assertEquals(setOf(setOf(c("4D")), setOf(c("4K"))), options(pair, c("4S")))
        assertEquals(ScopaViolations.TAKE_ONLY_ONE, Captures.violation(pair, c("4S"), cards("4D", "4K")))
        assertEquals(ScopaViolations.MUST_TAKE_SINGLE, Captures.violation(pair, c("4S"), cards("AS", "3B")))
    }

    @Test
    fun `violations are distinct and explainable`() {
        assertEquals(ScopaViolations.MUST_CAPTURE, Captures.violation(table, c("3D"), emptyList()))
        assertEquals(ScopaViolations.SUM_MISMATCH, Captures.violation(table, c("6D"), cards("3K")))
        assertNull(Captures.violation(cards("RD"), c("2D"), emptyList()))
    }
}

class ScopaPlayTest {

    @Test
    fun `capturing is mandatory`() {
        val state = playing(listOf(cards("3D", "RD"), cards("2K", "2S")), cards("3K"))
        assertEquals(ScopaViolations.MUST_CAPTURE, state.rejection(ScopaAction.Play.of(0, c("3D"))))
        // But one is free to play another card that captures nothing.
        val next = state.after(ScopaAction.Play.of(0, c("RD")))
        assertEquals(cards("3K", "RD").toSet(), next.table.toSet())
    }

    @Test
    fun `out of turn and cards not held are rejected`() {
        val state = playing(listOf(cards("3D"), cards("2K")), cards("RK"))
        assertEquals(ScopaViolations.NOT_YOUR_TURN, state.rejection(ScopaAction.Play.of(1, c("2K"))))
        assertEquals(ScopaViolations.CARD_NOT_IN_HAND, state.rejection(ScopaAction.Play.of(0, c("2K"))))
        assertEquals(ScopaViolations.CARD_NOT_ON_TABLE, state.rejection(ScopaAction.Play(0, c("3D").id, listOf(c("7B").id))))
        assertEquals(ScopaViolations.WRONG_PHASE, state.rejection(ScopaAction.Deal(DECK.map { it.id })))
    }

    @Test
    fun `clearing the table is a scopa`() {
        val state = playing(listOf(cards("5D", "RD"), cards("2K", "2S")), cards("2B", "3B"))
        val next = state.after(ScopaAction.Play.of(0, c("5D"), cards("2B", "3B")))
        assertEquals(listOf(1, 0), next.sweeps)
        assertTrue(next.table.isEmpty())
        assertTrue(next.moves.single().sweep)
        assertEquals(0, next.lastCapturingTeam)
    }

    @Test
    fun `the last play of the hand does not make a scopa`() {
        val state = playing(
            hands = listOf(emptyList(), cards("5D")),
            table = cards("2B", "3B"),
            turn = 1,
            stock = emptyList(),
            captured = listOf(DECK.filterNot { it in cards("5D", "2B", "3B") }, emptyList()),
        )
        val next = state.after(ScopaAction.Play.of(1, c("5D"), cards("2B", "3B")))
        assertEquals(listOf(0, 0), next.sweeps)
        assertEquals(1, next.roundIndex)
    }

    @Test
    fun `remaining cards go to whoever captured last`() {
        val taken = DECK.filterNot { it in cards("5D", "RK", "RS") }
        val state = playing(
            hands = listOf(emptyList(), cards("5D")),
            table = cards("RK", "RS"),
            turn = 1,
            stock = emptyList(),
            captured = listOf(taken, emptyList()),
        ).copy(lastCapturingTeam = 0)
        val next = state.after(ScopaAction.Play.of(1, c("5D")))
        assertTrue(next.table.isEmpty())
        assertEquals(40, next.captured[0].size)
        assertEquals(ScopaPhase.AWAITING_DEAL, next.phase)
    }

    @Test
    fun `when hands are empty three cards are dealt without touching the table`() {
        val stock = cards("AB", "2B", "3B", "4B", "5B", "6B")
        val state = playing(
            hands = listOf(emptyList(), cards("RD")),
            table = cards("7K"),
            turn = 1,
            stock = stock,
            captured = listOf(emptyList(), DECK.filterNot { it in stock + cards("RD", "7K") }),
        )
        val next = state.after(ScopaAction.Play.of(1, c("RD")))
        // Dealer = seat 1, so the first card goes to seat 0.
        assertEquals(cards("AB", "3B", "5B"), next.hands[0])
        assertEquals(cards("2B", "4B", "6B"), next.hands[1])
        assertEquals(cards("7K", "RD"), next.table)
        assertEquals(1, next.deal)
        assertEquals(0, next.turn)
    }
}

class ScopaDealTest {

    /** Deck order that puts exactly [table] on the table (2 players). */
    private fun orderWithTable(table: List<Card>): List<Card> {
        val others = DECK.filterNot { it in table }
        return others.take(6) + table + others.drop(6)
    }

    @Test
    fun `three cards each and four on the table`() {
        val config = ScopaConfig(players = 4)
        val state = ScopaRules.newGame(config).after(ScopaAction.Deal(DECK.map { it.id }))
        assertTrue(state.hands.all { it.size == 3 })
        assertEquals(4, state.table.size)
        assertEquals(40 - 12 - 4, state.stock.size)
        assertEquals(1, state.turn)
    }

    @Test
    fun `with three kings on the table the hand is redealt`() {
        val order = orderWithTable(cards("RD", "RK", "RS", "2B"))
        val start = ScopaRules.newGame(ScopaConfig())
        val state = start.after(ScopaAction.Deal(order.map { it.id }))
        assertEquals(ScopaPhase.AWAITING_DEAL, state.phase)
        assertEquals(1, state.shuffleCount)
        assertEquals(start.dealer, state.dealer)
        assertTrue(state.hands.all { it.isEmpty() })
    }

    @Test
    fun `with two kings on the table play goes on`() {
        val order = orderWithTable(cards("RD", "RK", "3S", "2B"))
        val state = ScopaRules.newGame(ScopaConfig()).after(ScopaAction.Deal(order.map { it.id }))
        assertEquals(ScopaPhase.PLAYING, state.phase)
    }

    @Test
    fun `an incomplete or duplicated deck is rejected`() {
        val start = ScopaRules.newGame(ScopaConfig())
        assertEquals(ScopaViolations.INVALID_DECK, start.rejection(ScopaAction.Deal(DECK.drop(1).map { it.id })))
        assertEquals(
            ScopaViolations.INVALID_DECK,
            start.rejection(ScopaAction.Deal((DECK.drop(1) + DECK[1]).map { it.id })),
        )
    }
}

class ScopaScoringTest {

    @Test
    fun `primiera with the traditional values`() {
        assertEquals(84, ScopaScoring.primiera(cards("7D", "7K", "7S", "7B")))
        assertEquals(16 + 18 + 15 + 10, ScopaScoring.primiera(cards("AD", "6K", "5S", "RB", "2D")))
    }

    @Test
    fun `without a suit one does not compete for the primiera`() {
        assertNull(ScopaScoring.primiera(cards("7D", "7K", "7S")))
        val score = ScopaScoring.score(
            listOf(cards("7D", "7K", "7S"), cards("2D", "2K", "2S", "2B")),
            listOf(0, 0),
        )
        assertEquals(1, score.primieraWinner)
    }

    @Test
    fun `ties award no points`() {
        val score = ScopaScoring.score(
            listOf(cards("7D", "6K", "7S", "6B"), cards("6D", "7K", "6S", "7B")),
            listOf(0, 0),
        )
        assertNull(score.cardsWinner)
        assertNull(score.coinsWinner)
        assertEquals(0, score.settebelloWinner)
        assertNull(score.primieraWinner)
    }

    @Test
    fun `cards coins settebello primiera and sweeps`() {
        val mine = cards("7D", "6D", "2D", "7K", "7S", "7B", "AD")
        val theirs = cards("3K", "4K", "5K", "2S", "2B")
        val score = ScopaScoring.score(listOf(mine, theirs), listOf(2, 1))
        assertEquals(0, score.cardsWinner)
        assertEquals(0, score.coinsWinner)
        assertEquals(0, score.settebelloWinner)
        assertEquals(0, score.primieraWinner)
        assertEquals(6, score.teams[0].points)
        assertEquals(1, score.teams[1].points)
    }
}

class ScopaMatchEndTest {

    private fun lastPlay(totals: List<Int>, target: Int = 11): ScopaState {
        // Team 0: all the cards except a 2 of clubs in seat 1's hand.
        val last = c("2B")
        val state = playing(
            hands = listOf(emptyList(), listOf(last)),
            table = emptyList(),
            turn = 1,
            stock = emptyList(),
            captured = listOf(DECK - last, emptyList()),
            config = ScopaConfig(targetScore = target, firstDealer = 1),
        ).copy(totals = totals, lastCapturingTeam = 0)
        return state.after(ScopaAction.Play.of(1, last))
    }

    @Test
    fun `whoever reaches the target with more points wins`() {
        // Team 0 takes cards, coins, settebello and primiera: 4 points.
        val state = lastPlay(totals = listOf(8, 9))
        assertEquals(ScopaPhase.MATCH_OVER, state.phase)
        assertEquals(0, state.winner)
        assertEquals(listOf(12, 9), state.totals)
    }

    @Test
    fun `on a tie above the target another hand is played`() {
        val state = lastPlay(totals = listOf(8, 12))
        assertEquals(listOf(12, 12), state.totals)
        assertEquals(ScopaPhase.AWAITING_DEAL, state.phase)
        assertNull(state.winner)
    }

    @Test
    fun `below the target the game goes on and the dealer rotates`() {
        val state = lastPlay(totals = listOf(0, 0))
        assertEquals(ScopaPhase.AWAITING_DEAL, state.phase)
        assertEquals(0, state.dealer)
    }
}
