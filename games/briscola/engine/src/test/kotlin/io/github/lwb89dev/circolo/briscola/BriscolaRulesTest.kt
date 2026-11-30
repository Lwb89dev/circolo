package io.github.lwb89dev.circolo.briscola

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val deck = BriscolaRules.deck(BriscolaConfig())

private fun card(suit: Suit, rank: Rank): Card = deck.first { it.face == CardFace.Suited(suit, rank) }

/**
 * Un mazzo ordinato a mano: [first] sono le carte in cima, il resto segue.
 * In due, con mazziere 0: le prime sei vanno alternate a 1 e 0, la settima è la briscola.
 */
private fun order(vararg first: Card) = (first.toList() + deck.filterNot { it in first }).map { it.id }

private fun dealt(config: BriscolaConfig = BriscolaConfig(), vararg first: Card): Match<BriscolaState, BriscolaAction, BriscolaEvent, BriscolaObservation> {
    val match = Match(BriscolaRules, BriscolaRules.newGame(config))
    assertTrue(match.submit(BriscolaAction.Deal(order(*first))) is Outcome.Accepted)
    return match
}

private fun Match<BriscolaState, BriscolaAction, BriscolaEvent, BriscolaObservation>.play(seat: Int, card: Card): List<BriscolaEvent> {
    val outcome = submit(BriscolaAction.Play(seat, card.id))
    assertTrue("rifiutata: $outcome", outcome is Outcome.Accepted)
    return (outcome as Outcome.Accepted).events
}

class BriscolaRulesTest {

    // Seat 1 riceve le carte 0, 2, 4; il posto 0 le 1, 3, 5; la settima è la briscola.
    private val seat1 = listOf(card(Suit.CUPS, Rank.ACE), card(Suit.COINS, Rank.TWO), card(Suit.SWORDS, Rank.KING))
    private val seat0 = listOf(card(Suit.CUPS, Rank.THREE), card(Suit.CLUBS, Rank.ACE), card(Suit.SWORDS, Rank.FOUR))
    private val trump = card(Suit.COINS, Rank.FIVE)

    private fun standard() = dealt(
        BriscolaConfig(),
        seat1[0], seat0[0], seat1[1], seat0[1], seat1[2], seat0[2], trump,
    )

    @Test
    fun distribuzione_tre_carte_e_briscola_in_fondo_al_mazzo() {
        val state = standard().state
        assertEquals(seat1, state.hands[1])
        assertEquals(seat0, state.hands[0])
        assertEquals(trump, state.trump)
        assertEquals(trump, state.stock.last())
        assertEquals(34, state.stock.size)
        assertEquals(1, state.turn)
    }

    @Test
    fun stesso_seme_vince_la_più_alta_con_il_tre_sopra_il_re() {
        val match = standard()
        match.play(1, seat1[0]) // asso di coppe
        val events = match.play(0, seat0[0]) // tre di coppe: più basso dell'asso
        val taken = events.filterIsInstance<BriscolaEvent.TrickTaken>().single().trick
        assertEquals(1, taken.winner)
        assertEquals(21, taken.points)
    }

    @Test
    fun seme_diverso_senza_briscola_vince_chi_è_uscito() {
        val match = standard()
        match.play(1, seat1[2]) // re di spade
        val taken = match.play(0, seat0[1]).filterIsInstance<BriscolaEvent.TrickTaken>().single().trick // asso di bastoni
        assertEquals(1, taken.winner)
        assertEquals(15, taken.points)
    }

    @Test
    fun la_briscola_più_bassa_batte_l_asso_di_un_altro_seme() {
        val match = standard()
        match.play(1, seat1[1]) // due di denari, briscola
        val taken = match.play(0, seat0[1]).filterIsInstance<BriscolaEvent.TrickTaken>().single().trick
        assertEquals(1, taken.winner)
    }

    @Test
    fun dopo_la_presa_pesca_per_primo_chi_ha_vinto_e_gioca_per_primo() {
        val match = standard()
        match.play(1, seat1[2])
        val stockBefore = match.state.stock
        val events = match.play(0, seat0[2]) // quattro di spade: vince il re, posto 1
        val drawn = events.filterIsInstance<BriscolaEvent.Drawn>().single()
        assertEquals(listOf(1, 0), drawn.seats)
        assertNull(drawn.trumpTakenBy)
        assertTrue(stockBefore[0] in match.state.hands[1])
        assertTrue(stockBefore[1] in match.state.hands[0])
        assertEquals(Actor.Player(1), match.actor)
    }

    @Test
    fun la_briscola_scoperta_viene_pescata_per_ultima_e_tutti_lo_sanno() {
        val match = standard()
        var trumpTaker: Int? = null
        while (trumpTaker == null) {
            val state = match.state
            val seat = state.turn
            val events = match.play(seat, state.hands[seat].first())
            trumpTaker = events.filterIsInstance<BriscolaEvent.Drawn>().firstOrNull()?.trumpTakenBy
        }
        val state = match.state
        assertTrue(state.stock.isEmpty())
        assertEquals(trumpTaker, state.trumpDrawnBy)
        // L'avversario sa dov'è la briscola scoperta: non è tra le carte ignote.
        val observer = 1 - trumpTaker
        val observation = BriscolaRules.observe(state, observer)
        assertTrue(trump !in observation.unseen() || trump in state.stock)
        assertEquals(trumpTaker, observation.trumpHolder)
    }

    @Test
    fun una_mano_intera_vale_120_e_con_60_pari_la_partita_singola_è_patta() {
        repeat(200) { seed ->
            val match = Match(BriscolaRules, BriscolaRules.newGame(BriscolaConfig(firstDealer = seed % 2)))
            val random = kotlin.random.Random(seed)
            match.submit(BriscolaAction.Deal(deck.map { it.id }.shuffled(random)))
            while (match.actor is Actor.Player) {
                val actions = BriscolaRules.legalActions(match.state)
                match.submit(actions[random.nextInt(actions.size)])
            }
            val result = match.state.lastHand!!
            assertEquals(120, result.points.sum())
            assertEquals(BriscolaPhase.MATCH_OVER, match.state.phase)
            assertEquals(result.winner, match.state.winner)
            if (result.points[0] == 60) assertNull(match.state.winner)
        }
    }

    @Test
    fun al_meglio_di_tre_servono_due_mani_vinte() {
        val random = kotlin.random.Random(7)
        val match = Match(BriscolaRules, BriscolaRules.newGame(BriscolaConfig(handsToWin = 2)))
        var hands = 0
        while (match.actor != Actor.Nobody) {
            if (match.actor == Actor.Dealer) {
                match.submit(BriscolaAction.Deal(deck.map { it.id }.shuffled(random)))
                hands++
            } else {
                match.submit(BriscolaRules.legalActions(match.state).random(random))
            }
        }
        val winner = match.state.winner!!
        assertEquals(2, match.state.handsWon[winner])
        assertTrue(hands >= 2)
    }

    @Test
    fun giocate_non_ammesse_sono_rifiutate() {
        val match = standard()
        val outOfTurn = match.submit(BriscolaAction.Play(0, seat0[0].id))
        assertEquals(BriscolaViolations.NOT_YOUR_TURN, (outOfTurn as Outcome.Rejected).violation.code)
        val notMine = match.submit(BriscolaAction.Play(1, seat0[0].id))
        assertEquals(BriscolaViolations.CARD_NOT_IN_HAND, (notMine as Outcome.Rejected).violation.code)
    }
}
