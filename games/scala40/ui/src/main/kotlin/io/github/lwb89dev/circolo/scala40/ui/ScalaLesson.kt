package io.github.lwb89dev.circolo.scala40.ui

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.scala40.Meld
import io.github.lwb89dev.circolo.scala40.MeldKind
import io.github.lwb89dev.circolo.scala40.Melds
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.table.LessonButton
import io.github.lwb89dev.circolo.table.LessonDeck
import io.github.lwb89dev.circolo.table.LessonStep
import io.github.lwb89dev.circolo.table.LessonTask
import io.github.lwb89dev.circolo.table.LessonVerdict
import io.github.lwb89dev.circolo.table.LessonZone
import io.github.lwb89dev.circolo.table.endStep
import io.github.lwb89dev.circolo.table.R as TableR

/** The meld of [cards] as one would lay them, in rank order. The lesson has no jokers to place. */
private fun meldOf(cards: List<Card>): Meld? = Melds.of(cards.sortedBy { Melds.position(it.rank!!) })

/** The guided game of Scala Quaranta. */
fun scalaLesson(compositionId: String): List<LessonStep> {
    val deck = LessonDeck(compositionId)
    val set = listOf(deck.card(Rank.NINE, Suit.CUPS), deck.card(Rank.NINE, Suit.SWORDS), deck.card(Rank.NINE, Suit.CLUBS))
    val run = listOf(deck.card(Rank.FIVE, Suit.CUPS), deck.card(Rank.SIX, Suit.CUPS), deck.card(Rank.SEVEN, Suit.CUPS))
    val kings = listOf(deck.card(Rank.KING, Suit.SWORDS), deck.card(Rank.KING, Suit.CUPS), deck.card(Rank.KING, Suit.COINS))
    val low = listOf(deck.card(Rank.THREE, Suit.CLUBS), deck.card(Rank.FOUR, Suit.CLUBS), deck.card(Rank.FIVE, Suit.CLUBS))

    fun lay(kind: MeldKind, done: Int) = LessonTask(listOf(LessonButton(R.string.scala_lay, picks = 3..4))) { picked, _ ->
        if (meldOf(picked)?.kind == kind) LessonVerdict(true, done) else LessonVerdict(false, R.string.scala_error_meld)
    }

    val opening = LessonTask(listOf(LessonButton(R.string.scala_open, picks = 3..7))) { picked, _ ->
        // Every meld this hand allows is either among the kings or among the others.
        val groups = picked.partition { it.rank == Rank.KING }.toList().filter { it.isNotEmpty() }
        val melds = groups.map(::meldOf)
        when {
            melds.any { it == null } -> LessonVerdict(false, R.string.scala_error_meld)
            melds.sumOf { Melds.points(it!!) } < ScalaConfig.OPENING -> LessonVerdict(false, R.string.scala_error_opening)
            else -> LessonVerdict(true, R.string.scala_lesson_open_done)
        }
    }

    val table = meldOf(run)!!
    val fits = deck.card(Rank.EIGHT, Suit.CUPS)
    val discard = LessonTask(listOf(LessonButton(R.string.scala_discard, picks = 1..1))) { picked, _ ->
        if (Melds.fits(picked.single(), listOf(table))) {
            LessonVerdict(false, R.string.scala_error_fits)
        } else {
            LessonVerdict(true, R.string.scala_lesson_discard_done)
        }
    }

    fun hand(cards: List<Card>) = LessonZone(TableR.string.table_tutorial_hand, cards, selectable = true)

    return listOf(
        LessonStep(R.string.scala_rules_goal_title, R.string.scala_rules_goal),
        LessonStep(R.string.scala_rules_turn_title, R.string.scala_rules_turn),
        LessonStep(
            R.string.scala_rules_melds_title, R.string.scala_rules_melds,
            listOf(LessonZone(R.string.scala_lesson_set_label, set), LessonZone(R.string.scala_lesson_run_label, run)),
        ),
        LessonStep(
            R.string.scala_lesson_set_title, R.string.scala_lesson_set_body,
            listOf(hand(listOf(set[0], deck.card(Rank.FOUR, Suit.COINS), set[1], deck.card(Rank.KING, Suit.CLUBS), set[2]))),
            lay(MeldKind.SET, R.string.scala_lesson_set_done),
        ),
        LessonStep(
            R.string.scala_lesson_run_title, R.string.scala_lesson_run_body,
            listOf(hand(listOf(run[1], deck.card(Rank.SEVEN, Suit.SWORDS), run[0], deck.card(Rank.QUEEN, Suit.COINS), run[2]))),
            lay(MeldKind.RUN, R.string.scala_lesson_run_done),
        ),
        LessonStep(
            R.string.scala_lesson_open_title, R.string.scala_lesson_open_body,
            listOf(hand(kings + low + deck.card(Rank.EIGHT, Suit.CUPS))),
            opening,
        ),
        LessonStep(R.string.scala_rules_after_title, R.string.scala_rules_after),
        LessonStep(
            R.string.scala_lesson_discard_title, R.string.scala_lesson_discard_body,
            listOf(LessonZone(TableR.string.table_tutorial_table, run), hand(listOf(fits, deck.card(Rank.KING, Suit.CLUBS)))),
            discard,
        ),
        LessonStep(R.string.scala_rules_discard_title, R.string.scala_rules_discard),
        LessonStep(R.string.scala_rules_score_title, R.string.scala_rules_score),
        endStep(),
    )
}
