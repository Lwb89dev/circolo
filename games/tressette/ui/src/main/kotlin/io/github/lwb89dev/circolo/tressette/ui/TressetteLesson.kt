package io.github.lwb89dev.circolo.tressette.ui

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.table.LessonButton
import io.github.lwb89dev.circolo.table.LessonDeck
import io.github.lwb89dev.circolo.table.LessonStep
import io.github.lwb89dev.circolo.table.LessonTask
import io.github.lwb89dev.circolo.table.LessonVerdict
import io.github.lwb89dev.circolo.table.LessonZone
import io.github.lwb89dev.circolo.table.endStep
import io.github.lwb89dev.circolo.tressette.TressetteRules
import io.github.lwb89dev.circolo.tressette.TressetteValues
import io.github.lwb89dev.circolo.tressette.TrickPlay
import io.github.lwb89dev.circolo.table.R as TableR

/** The guided game of Tressette. */
fun tressetteLesson(compositionId: String): List<LessonStep> {
    val deck = LessonDeck(compositionId)
    val ranking = listOf(Rank.THREE, Rank.TWO, Rank.ACE, Rank.KING, Rank.KNIGHT, Rank.JACK, Rank.SEVEN)
        .map { deck.card(it, Suit.CUPS) }
    val napoletana = listOf(Rank.THREE, Rank.TWO, Rank.ACE).map { deck.card(it, Suit.SWORDS) }
    val sample = listOf(
        deck.card(Rank.THREE, Suit.COINS), deck.card(Rank.KNIGHT, Suit.CUPS), deck.card(Rank.SEVEN, Suit.CLUBS),
    )

    /** A card played on [table]: one that may not be played is refused with the rule, the rest are judged. */
    fun answer(table: List<Card>, hand: List<Card>, judge: (Card) -> LessonVerdict) = listOf(
        LessonZone(TableR.string.table_tutorial_table, table),
        LessonZone(TableR.string.table_tutorial_hand, hand, selectable = true),
    ) to LessonTask(listOf(LessonButton(TableR.string.table_button_play, picks = 1..1)), goesTo = 0) { picked, _ ->
        val card = picked.single()
        val led = table.mapIndexed { seat, played -> TrickPlay(seat + 1, played) }
        if (card in TressetteRules.playable(hand, led)) judge(card) else LessonVerdict(false, R.string.tressette_must_follow)
    }

    fun step(title: Int, body: Int, exercise: Pair<List<LessonZone>, LessonTask>) =
        LessonStep(title, body, exercise.first, exercise.second)

    val led = deck.card(Rank.FIVE, Suit.CUPS)
    val knight = deck.card(Rank.KNIGHT, Suit.SWORDS)
    val point = deck.card(Rank.ACE, Suit.COINS)

    return listOf(
        LessonStep(
            R.string.tressette_rules_goal_title, R.string.tressette_rules_goal,
            listOf(LessonZone(TableR.string.table_tutorial_hand, sample)),
        ),
        LessonStep(
            R.string.tressette_rules_values_title, R.string.tressette_rules_values,
            listOf(LessonZone(TableR.string.table_tutorial_ranking, ranking)),
        ),
        LessonStep(R.string.tressette_rules_trick_title, R.string.tressette_rules_trick),
        step(
            R.string.tressette_lesson_follow_title, R.string.tressette_lesson_follow_body,
            answer(listOf(led), listOf(deck.card(Rank.THREE, Suit.COINS), deck.card(Rank.SIX, Suit.CUPS), deck.card(Rank.KING, Suit.SWORDS))) {
                LessonVerdict(true, R.string.tressette_lesson_follow_done)
            },
        ),
        step(
            R.string.tressette_lesson_win_title, R.string.tressette_lesson_win_body,
            answer(listOf(knight), listOf(deck.card(Rank.SEVEN, Suit.SWORDS), deck.card(Rank.TWO, Suit.SWORDS), deck.card(Rank.FOUR, Suit.SWORDS))) { card ->
                if (TressetteValues.strength(card) > TressetteValues.strength(knight)) {
                    LessonVerdict(true, R.string.tressette_lesson_win_done)
                } else {
                    LessonVerdict(false, R.string.tressette_lesson_win_retry)
                }
            },
        ),
        step(
            R.string.tressette_lesson_feed_title, R.string.tressette_lesson_feed_body,
            answer(
                listOf(deck.card(Rank.THREE, Suit.COINS), deck.card(Rank.FOUR, Suit.COINS)),
                listOf(deck.card(Rank.FIVE, Suit.COINS), point, deck.card(Rank.KING, Suit.CLUBS)),
            ) { card ->
                if (card == point) {
                    LessonVerdict(true, R.string.tressette_lesson_feed_done)
                } else {
                    LessonVerdict(false, R.string.tressette_lesson_feed_retry)
                }
            },
        ),
        LessonStep(
            R.string.tressette_rules_declare_title, R.string.tressette_rules_declare,
            listOf(LessonZone(TableR.string.table_tutorial_example, napoletana)),
        ),
        LessonStep(R.string.tressette_rules_signals_title, R.string.tressette_rules_signals),
        LessonStep(R.string.tressette_rules_two_title, R.string.tressette_rules_two),
        endStep(),
    )
}
