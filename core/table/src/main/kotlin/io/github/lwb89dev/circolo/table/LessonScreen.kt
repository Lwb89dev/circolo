package io.github.lwb89dev.circolo.table

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.zIndex
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.design.CardEmphasis
import io.github.lwb89dev.circolo.design.CircoloIcons
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.ProvideDeckStyle
import io.github.lwb89dev.circolo.design.TableSurface
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.deckStyle
import io.github.lwb89dev.circolo.design.R as DesignR

/** The most cards side by side. */
private const val LINE = 7

private fun lines(cards: Int) = maxOf(1, (cards + LINE - 1) / LINE)

/** How many cards go on each line of a row: a long hand is split evenly, not seven and one. */
private fun perLine(cards: Int) = maxOf(1, (cards + lines(cards) - 1) / lines(cards))

/** What the player has done on the step in front of them. */
private class Answer(val picked: List<Card>, val verdict: LessonVerdict)

/**
 * The guided game of one of the games: a step at a time, with the cards on the table and the explanation next to them.
 * It saves nothing and does not touch the statistics.
 *
 * @param onCompleted called when the last step is reached
 * @param onPlay starts a real game, with open cards or against the beginner
 */
@Composable
fun LessonScreen(
    steps: List<LessonStep>,
    deck: String,
    theme: TableTheme,
    onExit: () -> Unit,
    onCompleted: () -> Unit,
    onPlay: (openCards: Boolean) -> Unit,
) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    // Goes up to clear the step: for a retry, or for coming back to it.
    var visit by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[index.coerceAtMost(steps.lastIndex)]
    var chosen by remember(index, visit) { mutableStateOf(emptyList<CardId>()) }
    var answer by remember(index, visit) { mutableStateOf<Answer?>(null) }
    val last = index == steps.lastIndex
    if (last) LaunchedEffect(Unit) { onCompleted() }

    val task = step.task
    val offered = step.zones.filter { it.selectable }.flatMap { it.cards }
    fun picked() = chosen.mapNotNull { id -> offered.firstOrNull { it.id == id } }
    fun respond(cards: List<Card>, button: Int) {
        val judge = task?.judge ?: return
        chosen = cards.map { it.id }
        answer = Answer(cards, judge(cards, button))
    }
    fun tap(card: Card) {
        if (task == null || answer != null || task.mostPicks == 0) return
        when {
            // As at the table: the second tap on the chosen card plays it.
            task.swipe && card.id in chosen -> respond(listOf(card), 0)
            card.id in chosen -> chosen = chosen - card.id
            task.mostPicks == 1 -> chosen = listOf(card.id)
            chosen.size < task.mostPicks -> chosen = chosen + card.id
        }
    }

    val zones = answer?.let { step.zonesAfter(it.picked) } ?: step.zones
    val open = task != null && answer == null

    ProvideDeckStyle(deck) {
        TableSurface(theme, Modifier.fillMaxSize(), followDisplay = true) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().testTag("lesson")) {
                val landscape = maxWidth > maxHeight
                val ratio = deckStyle(deck).ratio
                val cardsWidth = if (landscape) maxWidth * 0.52f else maxWidth
                // Cards are sized for the longest line of the step, and no larger than five across would give.
                val across = (step.zones.maxOfOrNull { perLine(it.cards.size) } ?: 0).coerceIn(5, LINE)
                val cardHeight = min(
                    if (landscape) maxHeight * 0.24f else maxHeight * 0.15f,
                    (cardsWidth - 40.dp - 8.dp * (across - 1)) / across / ratio,
                )

                val table: @Composable (Modifier) -> Unit = { modifier ->
                    BoxWithConstraints(modifier) {
                        val area = maxHeight
                        // On its side the screen is short: the cards shrink until every row is in sight.
                        val rows = step.zones.sumOf { lines(it.cards.size) }
                        val size = if (landscape && rows > 0) {
                            min(cardHeight, max((area - 44.dp * step.zones.size) / rows, 56.dp))
                        } else {
                            cardHeight
                        }
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = area),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            zones.forEachIndexed { number, zone ->
                                Zone(stringResource(zone.label), size) {
                                    key(index, visit) {
                                        CardLine(
                                            deck, zone.cards, size, "lesson-$number",
                                            selected = chosen.toSet(),
                                            onClick = if (open && zone.selectable) ::tap else null,
                                            onSwipe = if (open && zone.selectable && task?.swipe == true) {
                                                { card -> respond(listOf(card), 0) }
                                            } else {
                                                null
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val panel: @Composable (Modifier, Boolean) -> Unit = { modifier, fill ->
                    Surface(
                        modifier,
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // The text scrolls; the buttons stay in sight.
                            Column(
                                Modifier.weight(1f, fill = fill).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    stringResource(step.title),
                                    Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                Text(stringResource(step.body), style = MaterialTheme.typography.bodyMedium)
                            }
                            val feedback = answer?.verdict?.message ?: when {
                                task == null -> null
                                task.mostPicks == 0 -> R.string.table_tutorial_try_answer
                                else -> R.string.table_tutorial_try_cards
                            }
                            feedback?.let {
                                Text(
                                    stringResource(it),
                                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("lesson-feedback"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            LessonButtons(
                                first = index == 0,
                                last = last,
                                task = task,
                                answered = answer != null,
                                solved = task == null || answer?.verdict?.solved == true,
                                chosen = chosen.size,
                                onAnswer = { respond(picked(), it) },
                                onRetry = { visit++ },
                                onPrevious = { index--; visit++ },
                                onNext = { index++; visit++ },
                                onPlay = onPlay,
                            )
                        }
                    }
                }

                Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onExit) { Icon(CircoloIcons.Back, stringResource(DesignR.string.action_back)) }
                        Text(
                            stringResource(R.string.table_tutorial_title),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            stringResource(R.string.table_tutorial_step, index + 1, steps.size),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    if (step.zones.isEmpty()) {
                        // Only words: they stand in the middle, not under an empty table.
                        Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
                            panel(Modifier.widthIn(max = 560.dp).fillMaxWidth(), false)
                        }
                    } else if (landscape) {
                        Row(Modifier.weight(1f).padding(bottom = 8.dp), Arrangement.spacedBy(12.dp)) {
                            table(Modifier.weight(1f).fillMaxHeight())
                            panel(Modifier.width(this@BoxWithConstraints.maxWidth * 0.44f).fillMaxHeight(), true)
                        }
                    } else {
                        table(Modifier.weight(1f).fillMaxWidth())
                        panel(Modifier.fillMaxWidth().heightIn(max = this@BoxWithConstraints.maxHeight * 0.52f), false)
                    }
                }
            }
        }
    }
}

@Composable
private fun Zone(label: String, cardHeight: Dp, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        // An empty zone keeps its place: a played card lands there.
        Box(Modifier.heightIn(min = cardHeight)) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonButtons(
    first: Boolean,
    last: Boolean,
    task: LessonTask?,
    answered: Boolean,
    solved: Boolean,
    chosen: Int,
    onAnswer: (Int) -> Unit,
    onRetry: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPlay: (openCards: Boolean) -> Unit,
) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        if (!first) TextButton(onPrevious) { Text(stringResource(R.string.table_tutorial_previous)) }
        if (answered) TextButton(onRetry) { Text(stringResource(R.string.table_tutorial_retry)) }
        when {
            last -> {
                TextButton({ onPlay(false) }, Modifier.testTag("lesson-real-match")) {
                    Text(stringResource(R.string.table_tutorial_real_match))
                }
                Button({ onPlay(true) }, Modifier.testTag("lesson-open-match")) {
                    Text(stringResource(R.string.table_tutorial_open_match))
                }
            }
            task != null && !answered -> {
                TextButton(onNext, Modifier.testTag("lesson-skip")) { Text(stringResource(R.string.table_tutorial_skip)) }
                task.buttons.forEachIndexed { number, button ->
                    Button({ onAnswer(number) }, Modifier.testTag("lesson-button-$number"), enabled = chosen in button.picks) {
                        Text(
                            if (button.amount == null) {
                                stringResource(button.label)
                            } else {
                                stringResource(button.label, button.amount)
                            },
                        )
                    }
                }
            }
            else -> Button(onNext, Modifier.testTag("lesson-next"), enabled = solved) {
                Text(stringResource(R.string.table_tutorial_next))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardLine(
    deck: String,
    cards: List<Card>,
    height: Dp,
    tag: String,
    selected: Set<CardId>,
    onClick: ((Card) -> Unit)?,
    onSwipe: ((Card) -> Unit)?,
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = perLine(cards.size),
        ) {
            cards.forEach { card ->
                key(card.id) {
                    val name = cardName(card.face)
                    val chosen = card.id in selected
                    val flick = rememberFlick(card.id)
                    PlayingCard(
                        deck,
                        card.face,
                        Modifier
                            .zIndex(if (flick.lifted) 1f else 0f)
                            .then(
                                if (onSwipe == null) {
                                    Modifier
                                } else {
                                    // The answer moves the card, so there is nothing to hold in place.
                                    Modifier.flickUp(flick, ready = true, pending = false, slot = null) {
                                        onSwipe(card)
                                        false
                                    }
                                },
                            )
                            .height(height)
                            .width(height * deckStyle(deck).ratio)
                            .semantics {
                                contentDescription = name
                                this.selected = chosen
                            }
                            .then(if (onClick != null) Modifier.clickable { onClick(card) } else Modifier)
                            .testTag("$tag-${card.face.key}"),
                        emphasis = if (chosen) CardEmphasis.SELECTED else CardEmphasis.NONE,
                        describe = false,
                    )
                }
            }
        }
    }
}
