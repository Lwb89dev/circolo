package io.github.lwb89dev.circolo.chiamata.ui

import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.table.LessonButton
import io.github.lwb89dev.circolo.table.LessonDeck
import io.github.lwb89dev.circolo.table.LessonStep
import io.github.lwb89dev.circolo.table.LessonTask
import io.github.lwb89dev.circolo.table.LessonVerdict
import io.github.lwb89dev.circolo.table.LessonZone
import io.github.lwb89dev.circolo.table.endStep
import io.github.lwb89dev.circolo.table.playTask
import io.github.lwb89dev.circolo.table.throwStep
import io.github.lwb89dev.circolo.table.R as TableR

private const val PASS = 0
private const val BID = 1

/** The guided game of Briscola chiamata. */
fun chiamataLesson(compositionId: String): List<LessonStep> {
    val deck = LessonDeck(compositionId)

    // Two points and no long suit.
    val weak = listOf(
        deck.card(Rank.TWO, Suit.CUPS), deck.card(Rank.FOUR, Suit.CUPS),
        deck.card(Rank.SIX, Suit.COINS), deck.card(Rank.FIVE, Suit.COINS),
        deck.card(Rank.JACK, Suit.SWORDS), deck.card(Rank.FOUR, Suit.SWORDS),
        deck.card(Rank.SEVEN, Suit.CLUBS), deck.card(Rank.TWO, Suit.CLUBS),
    )
    // Five coins without the three, and two more point cards in cups.
    val strong = listOf(
        deck.card(Rank.ACE, Suit.COINS), deck.card(Rank.KING, Suit.COINS), deck.card(Rank.KNIGHT, Suit.COINS),
        deck.card(Rank.SEVEN, Suit.COINS), deck.card(Rank.FIVE, Suit.COINS),
        deck.card(Rank.ACE, Suit.CUPS), deck.card(Rank.THREE, Suit.CUPS),
        deck.card(Rank.FOUR, Suit.SWORDS),
    )
    val missing = deck.card(Rank.THREE, Suit.COINS)

    fun auction(right: Int, done: Int, retry: Int) = LessonTask(
        listOf(
            LessonButton(R.string.chiamata_pass_button),
            LessonButton(R.string.chiamata_bid_button, amount = ChiamataConfig.MIN_BID),
        ),
    ) { _, button -> if (button == right) LessonVerdict(true, done) else LessonVerdict(false, retry) }

    val trumpAce = deck.card(Rank.ACE, Suit.COINS)
    val gift = deck.card(Rank.ACE, Suit.CUPS)

    return listOf(
        LessonStep(
            R.string.chiamata_rules_goal_title, R.string.chiamata_rules_goal,
            listOf(LessonZone(TableR.string.table_tutorial_hand, strong)),
        ),
        LessonStep(R.string.chiamata_rules_auction_title, R.string.chiamata_rules_auction),
        LessonStep(
            R.string.chiamata_lesson_weak_title, R.string.chiamata_lesson_weak_body,
            listOf(LessonZone(TableR.string.table_tutorial_hand, weak)),
            auction(PASS, R.string.chiamata_lesson_weak_done, R.string.chiamata_lesson_weak_retry),
        ),
        LessonStep(
            R.string.chiamata_lesson_strong_title, R.string.chiamata_lesson_strong_body,
            listOf(LessonZone(TableR.string.table_tutorial_hand, strong)),
            auction(BID, R.string.chiamata_lesson_strong_done, R.string.chiamata_lesson_strong_retry),
        ),
        LessonStep(R.string.chiamata_rules_call_title, R.string.chiamata_rules_call),
        LessonStep(
            R.string.chiamata_lesson_call_title, R.string.chiamata_lesson_call_body,
            listOf(
                LessonZone(
                    R.string.chiamata_call_title,
                    listOf(missing, deck.card(Rank.TWO, Suit.SWORDS), deck.card(Rank.ACE, Suit.CLUBS)),
                    selectable = true,
                ),
                LessonZone(TableR.string.table_tutorial_hand, strong),
            ),
            LessonTask(listOf(LessonButton(TableR.string.table_tutorial_confirm, picks = 1..1))) { picked, _ ->
                if (picked.single() == missing) {
                    LessonVerdict(true, R.string.chiamata_lesson_call_done)
                } else {
                    LessonVerdict(false, R.string.chiamata_lesson_call_retry)
                }
            },
        ),
        LessonStep(
            R.string.chiamata_lesson_feed_title, R.string.chiamata_lesson_feed_body,
            listOf(
                LessonZone(TableR.string.table_tutorial_table, listOf(deck.card(Rank.FOUR, Suit.SWORDS), trumpAce)),
                LessonZone(
                    TableR.string.table_tutorial_hand,
                    listOf(deck.card(Rank.SIX, Suit.SWORDS), gift, deck.card(Rank.TWO, Suit.CLUBS)),
                    selectable = true,
                ),
            ),
            playTask(goesTo = 0) { card ->
                if (card == gift) {
                    LessonVerdict(true, R.string.chiamata_lesson_feed_done)
                } else {
                    LessonVerdict(false, R.string.chiamata_lesson_feed_retry)
                }
            },
        ),
        LessonStep(R.string.chiamata_rules_score_title, R.string.chiamata_rules_score),
        throwStep(strong.take(3)),
        endStep(),
    )
}
