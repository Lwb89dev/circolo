package io.github.lwb89dev.circolo.scopa.ui

import androidx.annotation.StringRes
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.scopa.Captures
import io.github.lwb89dev.circolo.scopa.ScopaValues

private val DECK = DeckCompositions.LATIN_40.instantiate()

private fun card(rank: Rank, suit: Suit): Card = DECK.single { it.rank == rank && it.suit == suit }

/** La giocata del giocatore in un passo del tutorial. */
data class TutorialPlay(val card: Card, val take: List<Card>)

/** Giudizio su una giocata *legale*: giusta, oppure con un suggerimento per riprovare. */
data class Verdict(val solved: Boolean, @StringRes val message: Int)

/**
 * Uno scenario costruito a tavolino. Le carte degli altri sono scoperte.
 *
 * @param judge `null` per i passi di sola lettura
 */
data class TutorialStep(
    @StringRes val title: Int,
    @StringRes val body: Int,
    val hand: List<Card> = emptyList(),
    val table: List<Card> = emptyList(),
    val opponent: List<Card> = emptyList(),
    val judge: ((TutorialPlay) -> Verdict)? = null,
)

/** Risultato di un tentativo. */
sealed interface Attempt {
    /** Mossa vietata dalle regole: si spiega perché. */
    data class Illegal(val violation: String) : Attempt

    data class Judged(val verdict: Verdict, val table: List<Card>) : Attempt
}

fun TutorialStep.attempt(cardId: CardId, take: Set<CardId>): Attempt {
    val played = hand.single { it.id == cardId }
    val taken = table.filter { it.id in take }
    Captures.violation(table, played, taken)?.let { return Attempt.Illegal(it) }
    val verdict = requireNotNull(judge) { "passo di sola lettura" }(TutorialPlay(played, taken))
    val after = if (taken.isEmpty()) table + played else table - taken.toSet()
    return Attempt.Judged(verdict, after)
}

private fun Card.value() = ScopaValues.capture(this)

object ScopaTutorial {

    private val SEVEN_CUPS = card(Rank.SEVEN, Suit.CUPS)
    private val SETTEBELLO = card(Rank.SEVEN, Suit.COINS)

    val steps: List<TutorialStep> = listOf(
        TutorialStep(
            R.string.tutorial_goal_title,
            R.string.tutorial_goal_body,
            hand = listOf(SEVEN_CUPS, card(Rank.THREE, Suit.CLUBS), card(Rank.KING, Suit.SWORDS)),
            table = listOf(card(Rank.THREE, Suit.COINS), card(Rank.FOUR, Suit.SWORDS), card(Rank.TWO, Suit.CLUBS)),
            opponent = listOf(card(Rank.TWO, Suit.COINS), card(Rank.FIVE, Suit.CUPS), card(Rank.JACK, Suit.CLUBS)),
        ),
        TutorialStep(
            R.string.tutorial_sum_title,
            R.string.tutorial_sum_body,
            hand = listOf(SEVEN_CUPS),
            table = listOf(card(Rank.THREE, Suit.COINS), card(Rank.FOUR, Suit.SWORDS), card(Rank.TWO, Suit.CLUBS)),
            judge = { play ->
                // L'unica presa del sette è tre più quattro.
                Verdict(play.take.isNotEmpty(), R.string.tutorial_sum_done)
            },
        ),
        TutorialStep(
            R.string.tutorial_single_title,
            R.string.tutorial_single_body,
            hand = listOf(SEVEN_CUPS),
            table = listOf(card(Rank.SEVEN, Suit.CLUBS), card(Rank.THREE, Suit.COINS), card(Rank.FOUR, Suit.SWORDS)),
            judge = { Verdict(true, R.string.tutorial_single_done) },
        ),
        TutorialStep(
            R.string.tutorial_choice_title,
            R.string.tutorial_choice_body,
            hand = listOf(card(Rank.KNIGHT, Suit.COINS)),
            table = listOf(
                card(Rank.ACE, Suit.CLUBS), card(Rank.THREE, Suit.CUPS),
                card(Rank.FOUR, Suit.SWORDS), card(Rank.FIVE, Suit.CLUBS),
            ),
            judge = { play ->
                Verdict(true, if (play.take.size == 3) R.string.tutorial_choice_three else R.string.tutorial_choice_two)
            },
        ),
        TutorialStep(
            R.string.tutorial_forced_title,
            R.string.tutorial_forced_body,
            hand = listOf(card(Rank.SIX, Suit.COINS), card(Rank.KING, Suit.SWORDS)),
            table = listOf(card(Rank.FOUR, Suit.CLUBS), card(Rank.TWO, Suit.CUPS)),
            judge = { play ->
                if (play.card.value() == 6) {
                    Verdict(true, R.string.tutorial_forced_done)
                } else {
                    Verdict(false, R.string.tutorial_forced_king)
                }
            },
        ),
        TutorialStep(
            R.string.tutorial_sweep_title,
            R.string.tutorial_sweep_body,
            hand = listOf(card(Rank.FIVE, Suit.CUPS), card(Rank.THREE, Suit.SWORDS)),
            table = listOf(card(Rank.TWO, Suit.COINS), card(Rank.THREE, Suit.CLUBS)),
            judge = { play ->
                if (play.take.size == 2) {
                    Verdict(true, R.string.tutorial_sweep_done)
                } else {
                    Verdict(false, R.string.tutorial_sweep_retry)
                }
            },
        ),
        TutorialStep(
            R.string.tutorial_settebello_title,
            R.string.tutorial_settebello_body,
            hand = listOf(card(Rank.SEVEN, Suit.SWORDS)),
            table = listOf(SETTEBELLO, card(Rank.SEVEN, Suit.CLUBS), card(Rank.KING, Suit.CUPS)),
            judge = { play ->
                if (SETTEBELLO in play.take) {
                    Verdict(true, R.string.tutorial_settebello_done)
                } else {
                    Verdict(false, R.string.tutorial_settebello_retry)
                }
            },
        ),
        TutorialStep(
            R.string.tutorial_defence_title,
            R.string.tutorial_defence_body,
            hand = listOf(card(Rank.THREE, Suit.COINS), card(Rank.KING, Suit.SWORDS)),
            table = listOf(card(Rank.TWO, Suit.CUPS)),
            opponent = listOf(card(Rank.FIVE, Suit.CLUBS)),
            judge = { play ->
                if (play.card.value() == 10) {
                    Verdict(true, R.string.tutorial_defence_done)
                } else {
                    Verdict(false, R.string.tutorial_defence_retry)
                }
            },
        ),
        TutorialStep(
            R.string.tutorial_primiera_title,
            R.string.tutorial_primiera_body,
            hand = listOf(SETTEBELLO, card(Rank.SIX, Suit.CUPS), card(Rank.ACE, Suit.SWORDS), card(Rank.KING, Suit.CLUBS)),
        ),
        TutorialStep(R.string.tutorial_end_title, R.string.tutorial_end_body),
    )
}
