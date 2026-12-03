package io.github.lwb89dev.circolo.poker.ui

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.poker.ItalianEvaluator
import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.TexasEvaluator
import io.github.lwb89dev.circolo.poker.encode
import io.github.lwb89dev.circolo.table.LessonButton
import io.github.lwb89dev.circolo.table.LessonDeck
import io.github.lwb89dev.circolo.table.LessonStep
import io.github.lwb89dev.circolo.table.LessonTask
import io.github.lwb89dev.circolo.table.LessonVerdict
import io.github.lwb89dev.circolo.table.LessonZone
import io.github.lwb89dev.circolo.table.endStep
import io.github.lwb89dev.circolo.table.R as TableR

/** The examples of the Italian game are for four players: the deck starts from the sevens. */
private const val LOWEST = 7

private fun codes(cards: List<Card>): IntArray = cards.map(::encode).toIntArray()

private fun texas(cards: List<Card>): Int = TexasEvaluator.evaluate(codes(cards))

/** A question answered by one of two buttons. */
private fun choice(first: LessonButton, second: LessonButton, right: Int, done: Int, retry: Int) =
    LessonTask(listOf(first, second)) { _, button ->
        if (button == right) LessonVerdict(true, done) else LessonVerdict(false, retry)
    }

/** The guided game of Italian poker. */
fun italianPokerLesson(compositionId: String): List<LessonStep> {
    val deck = LessonDeck(compositionId)
    val flush = listOf(Rank.SEVEN, Rank.NINE, Rank.JACK, Rank.KING, Rank.ACE).map { deck.card(it, Suit.CUPS) }
    val full = listOf(
        deck.card(Rank.QUEEN, Suit.SWORDS), deck.card(Rank.QUEEN, Suit.CLUBS), deck.card(Rank.QUEEN, Suit.COINS),
        deck.card(Rank.NINE, Suit.SWORDS), deck.card(Rank.NINE, Suit.CLUBS),
    )
    val tens = listOf(
        deck.card(Rank.TEN, Suit.SWORDS), deck.card(Rank.TEN, Suit.CUPS), deck.card(Rank.KING, Suit.CLUBS),
        deck.card(Rank.EIGHT, Suit.COINS), deck.card(Rank.SEVEN, Suit.SWORDS),
    )
    val kings = listOf(
        deck.card(Rank.KING, Suit.SWORDS), deck.card(Rank.KING, Suit.CUPS), deck.card(Rank.NINE, Suit.CLUBS),
        deck.card(Rank.EIGHT, Suit.COINS), deck.card(Rank.ACE, Suit.SWORDS),
    )
    val queens = listOf(deck.card(Rank.QUEEN, Suit.SWORDS), deck.card(Rank.QUEEN, Suit.CUPS))
    val others = listOf(deck.card(Rank.EIGHT, Suit.CUPS), deck.card(Rank.TEN, Suit.CLUBS), deck.card(Rank.SEVEN, Suit.COINS))

    val evaluator = ItalianEvaluator(LOWEST)
    val better = evaluator.winners(mapOf(0 to evaluator.evaluate(codes(flush)), 1 to evaluator.evaluate(codes(full)))).single()

    fun opening(hand: List<Card>, done: Int, retry: Int) = choice(
        LessonButton(R.string.poker_pass),
        LessonButton(R.string.poker_lesson_open_button),
        if (ItalianPokerRules.canOpen(hand, 0, LOWEST)) 1 else 0,
        done,
        retry,
    )

    val change = LessonTask(listOf(LessonButton(R.string.poker_lesson_change_button, picks = 1..4))) { picked, _ ->
        when {
            picked.any { it in queens } -> LessonVerdict(false, R.string.poker_lesson_draw_pair)
            picked.size < others.size -> LessonVerdict(false, R.string.poker_lesson_draw_more)
            else -> LessonVerdict(true, R.string.poker_lesson_draw_done)
        }
    }

    return listOf(
        LessonStep(R.string.poker_rules_goal_title, R.string.poker_italian_rules_goal),
        LessonStep(R.string.poker_rules_ranks_title, R.string.poker_italian_rules_ranks),
        LessonStep(
            R.string.poker_lesson_compare_title, R.string.poker_lesson_compare_body,
            listOf(LessonZone(R.string.poker_lesson_first, flush), LessonZone(R.string.poker_lesson_second, full)),
            choice(
                LessonButton(R.string.poker_lesson_first),
                LessonButton(R.string.poker_lesson_second),
                better,
                R.string.poker_lesson_compare_done,
                R.string.poker_lesson_compare_retry,
            ),
        ),
        LessonStep(R.string.poker_rules_open_title, R.string.poker_italian_rules_open),
        LessonStep(
            R.string.poker_lesson_tens_title, R.string.poker_lesson_tens_body,
            listOf(LessonZone(TableR.string.table_tutorial_hand, tens)),
            opening(tens, R.string.poker_lesson_tens_done, R.string.poker_cannot_open),
        ),
        LessonStep(
            R.string.poker_lesson_kings_title, R.string.poker_lesson_kings_body,
            listOf(LessonZone(TableR.string.table_tutorial_hand, kings)),
            opening(kings, R.string.poker_lesson_kings_done, R.string.poker_lesson_kings_retry),
        ),
        LessonStep(
            R.string.poker_lesson_draw_title, R.string.poker_lesson_draw_body,
            listOf(
                LessonZone(
                    TableR.string.table_tutorial_hand,
                    listOf(queens[0], others[0], queens[1], others[1], others[2]),
                    selectable = true,
                ),
            ),
            change,
        ),
        LessonStep(R.string.poker_rules_betting_title, R.string.poker_italian_rules_betting),
        LessonStep(R.string.poker_rules_end_title, R.string.poker_rules_end),
        endStep(),
    )
}

/** The guided game of Texas Hold'em. */
fun texasLesson(compositionId: String): List<LessonStep> {
    val deck = LessonDeck(compositionId)
    val board = listOf(
        deck.card(Rank.ACE, Suit.SWORDS), deck.card(Rank.KING, Suit.SWORDS), deck.card(Rank.SEVEN, Suit.COINS),
        deck.card(Rank.SEVEN, Suit.CLUBS), deck.card(Rank.TWO, Suit.SWORDS),
    )
    val pocket = listOf(deck.card(Rank.QUEEN, Suit.SWORDS), deck.card(Rank.JACK, Suit.SWORDS))
    val best = texas(board + pocket)
    val five = LessonTask(listOf(LessonButton(TableR.string.table_tutorial_confirm, picks = 5..5))) { picked, _ ->
        if (texas(picked) == best) {
            LessonVerdict(true, R.string.poker_lesson_best_done)
        } else {
            LessonVerdict(false, R.string.poker_lesson_best_retry)
        }
    }

    val shown = listOf(
        deck.card(Rank.NINE, Suit.CUPS), deck.card(Rank.NINE, Suit.CLUBS), deck.card(Rank.FOUR, Suit.COINS),
        deck.card(Rank.JACK, Suit.SWORDS), deck.card(Rank.TWO, Suit.CUPS),
    )
    val mine = listOf(deck.card(Rank.JACK, Suit.CUPS), deck.card(Rank.THREE, Suit.CLUBS))
    val theirs = listOf(deck.card(Rank.ACE, Suit.SWORDS), deck.card(Rank.ACE, Suit.COINS))

    val poor = listOf(deck.card(Rank.SEVEN, Suit.COINS), deck.card(Rank.TWO, Suit.CLUBS))
    val flop = listOf(deck.card(Rank.KING, Suit.SWORDS), deck.card(Rank.NINE, Suit.CUPS), deck.card(Rank.FOUR, Suit.COINS))

    return listOf(
        LessonStep(R.string.poker_rules_goal_title, R.string.poker_texas_rules_goal),
        LessonStep(
            R.string.poker_rules_hand_title, R.string.poker_texas_rules_hand,
            listOf(LessonZone(R.string.poker_lesson_board, board), LessonZone(TableR.string.table_tutorial_hand, pocket)),
        ),
        LessonStep(R.string.poker_rules_ranks_title, R.string.poker_texas_rules_ranks),
        LessonStep(
            R.string.poker_lesson_best_title, R.string.poker_lesson_best_body,
            listOf(
                LessonZone(R.string.poker_lesson_board, board, selectable = true),
                LessonZone(TableR.string.table_tutorial_hand, pocket, selectable = true),
            ),
            five,
        ),
        LessonStep(
            R.string.poker_lesson_showdown_title, R.string.poker_lesson_showdown_body,
            listOf(
                LessonZone(TableR.string.table_tutorial_opponent_cards, theirs),
                LessonZone(R.string.poker_lesson_board, shown),
                LessonZone(TableR.string.table_tutorial_hand, mine),
            ),
            choice(
                LessonButton(R.string.poker_lesson_i_win),
                LessonButton(R.string.poker_lesson_they_win),
                if (texas(shown + mine) > texas(shown + theirs)) 0 else 1,
                R.string.poker_lesson_showdown_done,
                R.string.poker_lesson_showdown_retry,
            ),
        ),
        LessonStep(
            R.string.poker_lesson_free_title, R.string.poker_lesson_free_body,
            listOf(LessonZone(R.string.poker_lesson_board, flop), LessonZone(TableR.string.table_tutorial_hand, poor)),
            choice(
                LessonButton(R.string.poker_fold),
                LessonButton(R.string.poker_check),
                1,
                R.string.poker_lesson_free_done,
                R.string.poker_lesson_free_retry,
            ),
        ),
        LessonStep(R.string.poker_rules_betting_title, R.string.poker_texas_rules_betting),
        LessonStep(R.string.poker_rules_end_title, R.string.poker_rules_end),
        endStep(),
    )
}
