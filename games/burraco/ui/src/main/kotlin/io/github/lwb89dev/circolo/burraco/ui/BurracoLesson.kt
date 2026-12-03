package io.github.lwb89dev.circolo.burraco.ui

import io.github.lwb89dev.circolo.burraco.Melds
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
import io.github.lwb89dev.circolo.table.R as TableR

/** The guided game of Burraco. */
fun burracoLesson(compositionId: String): List<LessonStep> {
    val deck = LessonDeck(compositionId)
    val run = listOf(deck.card(Rank.EIGHT, Suit.CLUBS), deck.card(Rank.NINE, Suit.CLUBS), deck.card(Rank.TEN, Suit.CLUBS))
    val queens = listOf(deck.card(Rank.QUEEN, Suit.SWORDS), deck.card(Rank.QUEEN, Suit.CUPS))
    val joker = deck.joker()
    val seven = listOf(Rank.THREE, Rank.FOUR, Rank.FIVE, Rank.SIX, Rank.SEVEN, Rank.EIGHT, Rank.NINE)
        .map { deck.card(it, Suit.CUPS) }

    fun lay(done: Int) = LessonTask(listOf(LessonButton(R.string.burraco_lay, picks = 3..5))) { picked, _ ->
        if (Melds.of(picked) != null) LessonVerdict(true, done) else LessonVerdict(false, R.string.burraco_error_meld)
    }

    val closing = LessonTask(listOf(LessonButton(R.string.burraco_discard, picks = 1..1))) { picked, _ ->
        if (Melds.isWild(picked.single())) {
            LessonVerdict(false, R.string.burraco_error_wild)
        } else {
            LessonVerdict(true, R.string.burraco_lesson_close_done)
        }
    }

    fun hand(cards: List<Card>) = LessonZone(TableR.string.table_tutorial_hand, cards, selectable = true)

    return listOf(
        LessonStep(R.string.burraco_rules_goal_title, R.string.burraco_rules_goal),
        LessonStep(R.string.burraco_rules_turn_title, R.string.burraco_rules_turn),
        LessonStep(
            R.string.burraco_rules_melds_title, R.string.burraco_rules_melds,
            listOf(LessonZone(TableR.string.table_tutorial_example, run)),
        ),
        LessonStep(
            R.string.burraco_lesson_run_title, R.string.burraco_lesson_run_body,
            listOf(hand(listOf(run[1], deck.card(Rank.FOUR, Suit.COINS), run[0], deck.card(Rank.KING, Suit.CUPS), run[2]))),
            lay(R.string.burraco_lesson_run_done),
        ),
        LessonStep(
            R.string.burraco_lesson_wild_title, R.string.burraco_lesson_wild_body,
            listOf(hand(listOf(queens[0], deck.card(Rank.FIVE, Suit.COINS), joker, queens[1], deck.card(Rank.NINE, Suit.CLUBS)))),
            lay(R.string.burraco_lesson_wild_done),
        ),
        LessonStep(
            R.string.burraco_rules_burraco_title, R.string.burraco_rules_burraco,
            listOf(LessonZone(TableR.string.table_tutorial_example, seven)),
        ),
        LessonStep(R.string.burraco_rules_pozzetto_title, R.string.burraco_rules_pozzetto),
        LessonStep(
            R.string.burraco_lesson_close_title, R.string.burraco_lesson_close_body,
            listOf(hand(listOf(joker, deck.card(Rank.KING, Suit.COINS)))),
            closing,
        ),
        LessonStep(R.string.burraco_rules_close_title, R.string.burraco_rules_close),
        LessonStep(R.string.burraco_rules_score_title, R.string.burraco_rules_score),
        endStep(),
    )
}
