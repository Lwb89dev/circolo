package io.github.lwb89dev.circolo.scopa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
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
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.design.CardEmphasis
import io.github.lwb89dev.circolo.design.CircoloIcons
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.ProvideDeckStyle
import io.github.lwb89dev.circolo.design.deckStyle
import io.github.lwb89dev.circolo.design.TableSurface
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.R as DesignR

/**
 * A step-by-step course, with open cards and explanations on the table (no chains of dialogs). It saves no games and
 * does not touch the statistics.
 *
 * @param onCompleted called the first time the last step is reached
 */
@Composable
fun ScopaTutorialScreen(
    deck: String,
    theme: TableTheme,
    onExit: () -> Unit,
    onCompleted: () -> Unit,
    onPlay: (openCards: Boolean) -> Unit,
) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    // The repetition counter clears the choice without changing step.
    var attemptNumber by rememberSaveable { mutableIntStateOf(0) }
    val step = ScopaTutorial.steps[index]
    var selected by remember(index, attemptNumber) { mutableStateOf<CardId?>(null) }
    var take by remember(index, attemptNumber) { mutableStateOf(emptySet<CardId>()) }
    var attempt by remember(index, attemptNumber) { mutableStateOf<Attempt?>(null) }
    val last = index == ScopaTutorial.steps.lastIndex
    if (last) androidx.compose.runtime.LaunchedEffect(Unit) { onCompleted() }

    val judged = attempt as? Attempt.Judged
    val solved = step.judge == null || judged?.verdict?.solved == true
    val shownTable = judged?.table ?: step.table
    val shownHand = if (judged != null) step.hand.filter { it.id != selected } else step.hand

    ProvideDeckStyle(deck) {
    TableSurface(theme, Modifier.fillMaxSize(), followDisplay = true) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().testTag("tutorial")) {
            val cardHeight = if (maxWidth > maxHeight) maxHeight * 0.22f else maxHeight * 0.16f
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onExit) { Icon(CircoloIcons.Back, stringResource(DesignR.string.action_back)) }
                    Text(stringResource(R.string.tutorial_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.tutorial_step, index + 1, ScopaTutorial.steps.size),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                // Opponent on top, table in the middle, hand at the bottom: as at a real table.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val area = maxHeight
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = area),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        if (step.opponent.isNotEmpty()) {
                            Zone(stringResource(R.string.tutorial_opponent_cards)) {
                                CardLine(deck, step.opponent, cardHeight * 0.7f, "opp")
                            }
                        }
                        if (step.table.isNotEmpty()) {
                            Zone(stringResource(R.string.tutorial_table_label)) {
                                CardLine(
                                    deck, shownTable, cardHeight, "table",
                                    emphasis = {
                                        if (it.id in take && judged == null) CardEmphasis.SELECTED else CardEmphasis.NONE
                                    },
                                    onClick = { card ->
                                        if (judged == null && step.judge != null) {
                                            take = if (card.id in take) take - card.id else take + card.id
                                            attempt = null
                                        }
                                    },
                                )
                            }
                        }
                        if (step.hand.isNotEmpty()) {
                            Zone(stringResource(R.string.tutorial_hand_label)) {
                                CardLine(
                                    deck, shownHand, cardHeight * 1.15f, "hand",
                                    emphasis = { if (it.id == selected) CardEmphasis.SELECTED else CardEmphasis.NONE },
                                    onClick = { card ->
                                        if (judged == null && step.judge != null) {
                                            selected = card.id
                                            attempt = null
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Surface(
                    Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        Modifier.heightIn(max = cardHeight * 3f).verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(step.title),
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(stringResource(step.body), style = MaterialTheme.typography.bodyMedium)
                        val feedback = when (val result = attempt) {
                            is Attempt.Illegal -> stringResource(
                                when (result.violation) {
                                    "scopa.must-capture" -> R.string.violation_must_capture
                                    "scopa.must-take-single" -> R.string.violation_single
                                    "scopa.take-only-one" -> R.string.violation_only_one
                                    else -> R.string.violation_sum
                                },
                            )
                            is Attempt.Judged -> stringResource(result.verdict.message)
                            null -> if (step.judge != null) stringResource(R.string.tutorial_try) else null
                        }
                        feedback?.let {
                            Text(
                                it,
                                Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("tutorial-feedback"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        TutorialButtons(
                            index = index,
                            solved = solved,
                            last = last,
                            interactive = step.judge != null,
                            judged = judged != null,
                            canPlay = selected != null,
                            hasTake = take.isNotEmpty(),
                            onPlay = { attempt = step.attempt(selected!!, take) },
                            onRetry = { attemptNumber++ },
                            onPrevious = { index--; attemptNumber++ },
                            onNext = { index++; attemptNumber++ },
                            onMatch = onPlay,
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun Zone(label: String, content: @Composable () -> Unit) {
    Column(
        Modifier.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        content()
    }
}

@Composable
private fun TutorialButtons(
    index: Int,
    solved: Boolean,
    last: Boolean,
    interactive: Boolean,
    judged: Boolean,
    canPlay: Boolean,
    hasTake: Boolean,
    onPlay: () -> Unit,
    onRetry: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onMatch: (Boolean) -> Unit,
) {
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        if (index > 0) TextButton(onPrevious) { Text(stringResource(R.string.tutorial_previous)) }
        if (interactive && judged) TextButton(onRetry) { Text(stringResource(R.string.tutorial_retry)) }
        when {
            last -> {
                TextButton({ onMatch(false) }) { Text(stringResource(R.string.tutorial_real_match)) }
                Button({ onMatch(true) }, Modifier.testTag("tutorial-open-match")) {
                    Text(stringResource(R.string.tutorial_open_match))
                }
            }
            interactive && !judged -> {
                TextButton(onNext) { Text(stringResource(R.string.tutorial_skip)) }
                Button(onPlay, Modifier.testTag("tutorial-play"), enabled = canPlay) {
                    Text(stringResource(if (hasTake) R.string.button_take else R.string.button_place))
                }
            }
            else -> Button(onNext, Modifier.testTag("tutorial-next"), enabled = solved) {
                Text(stringResource(R.string.tutorial_next))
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
    emphasis: (Card) -> CardEmphasis = { CardEmphasis.NONE },
    onClick: ((Card) -> Unit)? = null,
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            cards.forEach { card ->
                val name = cardName(card.face)
                val chosen = emphasis(card) == CardEmphasis.SELECTED
                PlayingCard(
                    deck,
                    card.face,
                    Modifier
                        .height(height)
                        .width(height * deckStyle(deck).ratio)
                        .semantics {
                            contentDescription = name
                            selected = chosen
                        }
                        .then(if (onClick != null) Modifier.clickable { onClick(card) } else Modifier)
                        .testTag("tutorial-$tag-${card.face.key}"),
                    emphasis = emphasis(card),
                    describe = false,
                )
            }
        }
    }
}
