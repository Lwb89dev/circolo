package io.github.lwb89dev.circolo.table

import androidx.annotation.StringRes
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.DeckComposition
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/*
 * A guided game: a few scripted situations, with the cards face up, each explained on the table. Some only tell,
 * others ask the player to try. Every game writes its own steps; the screen is the same for all (see LessonScreen).
 */

/** The cards a lesson is laid out with, taken from the deck its game is played with. */
class LessonDeck(compositionId: String) {

    private val composition: DeckComposition = DeckCompositions.byId(compositionId)
    private val cards = composition.instantiate()

    /**
     * French decks of forty have a queen where the Italian ones have the knight.
     *
     * @param copy tells apart the two identical cards of a double deck
     */
    fun card(rank: Rank, suit: Suit, copy: Int = 0): Card {
        val actual = if (rank == Rank.KNIGHT && composition.id.startsWith("french")) Rank.QUEEN else rank
        return cards.filter { it.rank == actual && it.suit == suit }[copy]
    }

    fun joker(copy: Int = 0): Card = cards.filter { it.isJoker }[copy]
}

/**
 * A row of cards with its name.
 *
 * @param selectable the player picks among these cards to answer
 */
class LessonZone(@StringRes val label: Int, val cards: List<Card>, val selectable: Boolean = false)

/**
 * One way of answering.
 *
 * @param picks how many cards must be chosen for the button to work
 * @param amount the number in the label, if it has one
 */
class LessonButton(@StringRes val label: Int, val picks: IntRange = 0..0, val amount: Int? = null)

/** Judgement on an answer: right, or with a hint to try again. */
class LessonVerdict(val solved: Boolean, @StringRes val message: Int)

/**
 * What the player is asked to do.
 *
 * @param goesTo the zone (by position) the chosen cards move to once judged, as when a card is played
 * @param swipe a card can be played as at the table, by swiping it up or tapping it twice: it answers with the first
 *   button
 */
class LessonTask(
    val buttons: List<LessonButton>,
    val goesTo: Int? = null,
    val swipe: Boolean = false,
    val judge: (picked: List<Card>, button: Int) -> LessonVerdict,
) {
    /** The most cards any answer takes. */
    val mostPicks: Int = buttons.maxOf { it.picks.last }
}

/** A scripted situation; without a [task] it is only read. */
class LessonStep(
    @StringRes val title: Int,
    @StringRes val body: Int,
    val zones: List<LessonZone> = emptyList(),
    val task: LessonTask? = null,
)

/** The zones after an answer: the chosen cards have gone where the task sends them. */
fun LessonStep.zonesAfter(picked: List<Card>): List<LessonZone> {
    val target = task?.goesTo ?: return zones
    return zones.mapIndexed { index, zone ->
        val cards = zone.cards.filterNot { it in picked } + if (index == target) picked else emptyList()
        LessonZone(zone.label, cards, zone.selectable)
    }
}

/** Playing one card from the hand, the answer of most trick-taking lessons. */
fun playTask(goesTo: Int, judge: (Card) -> LessonVerdict) = LessonTask(
    listOf(LessonButton(R.string.table_button_play, picks = 1..1)),
    goesTo = goesTo,
    swipe = true,
) { picked, _ -> judge(picked.single()) }

/** The step that teaches the two ways of throwing a card, to be tried on [hand]. */
fun throwStep(hand: List<Card>) = LessonStep(
    R.string.table_tutorial_throw_title,
    R.string.table_tutorial_throw_body,
    zones = listOf(
        LessonZone(R.string.table_tutorial_table, emptyList()),
        LessonZone(R.string.table_tutorial_hand, hand, selectable = true),
    ),
    task = playTask(goesTo = 0) { LessonVerdict(true, R.string.table_tutorial_throw_done) },
)

/** The step every lesson ends with. */
fun endStep() = LessonStep(R.string.table_tutorial_end_title, R.string.table_tutorial_end_body)
