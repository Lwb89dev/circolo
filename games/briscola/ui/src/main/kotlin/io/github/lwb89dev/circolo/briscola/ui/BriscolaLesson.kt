package io.github.lwb89dev.circolo.briscola.ui

import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.table.LessonDeck
import io.github.lwb89dev.circolo.table.LessonStep
import io.github.lwb89dev.circolo.table.LessonVerdict
import io.github.lwb89dev.circolo.table.LessonZone
import io.github.lwb89dev.circolo.table.endStep
import io.github.lwb89dev.circolo.table.playTask
import io.github.lwb89dev.circolo.table.throwStep
import io.github.lwb89dev.circolo.table.R as TableR

/** The guided game of Briscola. Coins are trumps throughout. */
fun briscolaLesson(compositionId: String): List<LessonStep> {
    val deck = LessonDeck(compositionId)
    val trump = LessonZone(TableR.string.table_tutorial_trump, listOf(deck.card(Rank.FOUR, Suit.COINS)))
    fun table(vararg cards: io.github.lwb89dev.circolo.cards.Card) = LessonZone(TableR.string.table_tutorial_table, cards.toList())
    fun hand(vararg cards: io.github.lwb89dev.circolo.cards.Card) =
        LessonZone(TableR.string.table_tutorial_hand, cards.toList(), selectable = true)

    val opening = listOf(deck.card(Rank.ACE, Suit.CUPS), deck.card(Rank.THREE, Suit.SWORDS), deck.card(Rank.FIVE, Suit.CLUBS))
    val ranking = listOf(Rank.ACE, Rank.THREE, Rank.KING, Rank.KNIGHT, Rank.JACK, Rank.SEVEN).map { deck.card(it, Suit.CUPS) }

    val led = deck.card(Rank.KING, Suit.CUPS)
    val ace = deck.card(Rank.ACE, Suit.SWORDS)
    val small = deck.card(Rank.FOUR, Suit.CUPS)
    val aceOfTrumps = deck.card(Rank.ACE, Suit.COINS)
    val loaded = deck.card(Rank.THREE, Suit.CLUBS)

    return listOf(
        LessonStep(
            R.string.briscola_rules_goal_title, R.string.briscola_rules_goal,
            listOf(trump, LessonZone(TableR.string.table_tutorial_hand, opening)),
        ),
        LessonStep(
            R.string.briscola_rules_values_title, R.string.briscola_rules_values,
            listOf(LessonZone(TableR.string.table_tutorial_ranking, ranking)),
        ),
        LessonStep(
            R.string.briscola_rules_deal_title, R.string.briscola_rules_deal,
            listOf(trump, LessonZone(TableR.string.table_tutorial_hand, opening)),
        ),
        LessonStep(
            R.string.briscola_lesson_take_title, R.string.briscola_lesson_take_body,
            listOf(trump, table(led), hand(deck.card(Rank.ACE, Suit.CUPS), deck.card(Rank.FIVE, Suit.CUPS), deck.card(Rank.SIX, Suit.SWORDS))),
            playTask(goesTo = 1) { card ->
                if (BriscolaValues.beats(card, led, Suit.COINS)) {
                    LessonVerdict(true, R.string.briscola_lesson_take_done)
                } else {
                    LessonVerdict(false, R.string.briscola_lesson_take_retry)
                }
            },
        ),
        LessonStep(
            R.string.briscola_lesson_trump_title, R.string.briscola_lesson_trump_body,
            listOf(trump, table(ace), hand(loaded, deck.card(Rank.TWO, Suit.COINS), led)),
            playTask(goesTo = 1) { card ->
                if (BriscolaValues.beats(card, ace, Suit.COINS)) {
                    LessonVerdict(true, R.string.briscola_lesson_trump_done)
                } else {
                    LessonVerdict(false, R.string.briscola_lesson_trump_retry)
                }
            },
        ),
        LessonStep(
            R.string.briscola_lesson_free_title, R.string.briscola_lesson_free_body,
            listOf(trump, table(small), hand(aceOfTrumps, deck.card(Rank.FIVE, Suit.SWORDS), loaded)),
            playTask(goesTo = 1) { card ->
                when {
                    BriscolaValues.beats(card, small, Suit.COINS) -> LessonVerdict(false, R.string.briscola_lesson_free_wasted)
                    BriscolaValues.points(card) > 0 -> LessonVerdict(false, R.string.briscola_lesson_free_gift)
                    else -> LessonVerdict(true, R.string.briscola_lesson_free_done)
                }
            },
        ),
        throwStep(opening),
        LessonStep(R.string.briscola_rules_match_title, R.string.briscola_rules_match),
        endStep(),
    )
}
