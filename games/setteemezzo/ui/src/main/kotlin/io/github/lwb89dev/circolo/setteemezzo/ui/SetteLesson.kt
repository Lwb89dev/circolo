package io.github.lwb89dev.circolo.setteemezzo.ui

import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.table.LessonButton
import io.github.lwb89dev.circolo.table.LessonDeck
import io.github.lwb89dev.circolo.table.LessonStep
import io.github.lwb89dev.circolo.table.LessonTask
import io.github.lwb89dev.circolo.table.LessonVerdict
import io.github.lwb89dev.circolo.table.LessonZone
import io.github.lwb89dev.circolo.table.endStep
import io.github.lwb89dev.circolo.table.R as TableR

private const val HIT = 0
private const val STAND = 1

/** The guided game of Sette e Mezzo. */
fun setteLesson(compositionId: String): List<LessonStep> {
    val deck = LessonDeck(compositionId)
    val values = listOf(Rank.ACE, Rank.THREE, Rank.FIVE, Rank.SEVEN, Rank.JACK, Rank.KNIGHT, Rank.KING)
        .map { deck.card(it, Suit.CUPS) }
    val low = listOf(deck.card(Rank.THREE, Suit.CUPS))
    val high = listOf(deck.card(Rank.SIX, Suit.SWORDS), deck.card(Rank.JACK, Suit.CUPS))
    val royal = listOf(deck.card(Rank.SEVEN, Suit.COINS), deck.card(Rank.KING, Suit.CUPS))

    fun choice(right: Int, done: Int, retry: Int) = LessonTask(
        listOf(LessonButton(R.string.sette_hit), LessonButton(R.string.sette_stand)),
    ) { _, button -> if (button == right) LessonVerdict(true, done) else LessonVerdict(false, retry) }

    return listOf(
        LessonStep(
            R.string.sette_rules_goal_title, R.string.sette_rules_goal,
            listOf(LessonZone(TableR.string.table_tutorial_example, royal)),
        ),
        LessonStep(
            R.string.sette_rules_values_title, R.string.sette_rules_values,
            listOf(LessonZone(TableR.string.table_tutorial_example, values)),
        ),
        LessonStep(R.string.sette_rules_turn_title, R.string.sette_rules_turn),
        LessonStep(
            R.string.sette_lesson_low_title, R.string.sette_lesson_low_body,
            listOf(LessonZone(TableR.string.table_tutorial_hand, low)),
            choice(HIT, R.string.sette_lesson_low_done, R.string.sette_lesson_low_retry),
        ),
        LessonStep(
            R.string.sette_lesson_high_title, R.string.sette_lesson_high_body,
            listOf(LessonZone(TableR.string.table_tutorial_hand, high)),
            choice(STAND, R.string.sette_lesson_high_done, R.string.sette_lesson_high_retry),
        ),
        LessonStep(
            R.string.sette_rules_score_title, R.string.sette_rules_score,
            listOf(LessonZone(TableR.string.table_tutorial_example, royal)),
        ),
        LessonStep(R.string.sette_rules_bank_title, R.string.sette_rules_bank),
        endStep(),
    )
}
