package io.github.lwb89dev.circolo.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.design.CardEmphasis
import io.github.lwb89dev.circolo.design.CircoloIcons
import io.github.lwb89dev.circolo.design.Cue
import io.github.lwb89dev.circolo.design.LocalPresentation
import io.github.lwb89dev.circolo.design.LocalTableFeedback
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.Spots
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.backKey
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.cardSlot
import io.github.lwb89dev.circolo.design.deckStyle
import io.github.lwb89dev.circolo.design.motionAnchor
import io.github.lwb89dev.circolo.design.motionKey
import io.github.lwb89dev.circolo.design.thrownTilt
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Tocco per scegliere, pressione lunga per ingrandire (anche da TalkBack). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tappable(onClick: () -> Unit, onLongClick: () -> Unit): Modifier = combinedClickable(
    onClick = onClick,
    onLongClick = onLongClick,
    onLongClickLabel = stringResource(R.string.table_button_zoom),
)

/** Riga di intestazione: menu, punteggio e poche informazioni di contorno. */
@Composable
fun ScoreHeader(
    line: String,
    details: List<String>,
    theme: TableTheme,
    onMenu: () -> Unit,
    openCards: Boolean = false,
    below: String? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onMenu) { Icon(CircoloIcons.Menu, stringResource(R.string.table_button_menu)) }
            Text(
                line,
                Modifier.weight(1f).testTag("score"),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 4.dp)) {
                details.forEach { Text(it, style = MaterialTheme.typography.labelMedium) }
            }
        }
        below?.let { Text(it, Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.labelMedium) }
        if (openCards) {
            Text(
                stringResource(R.string.table_open_cards_badge),
                Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.labelMedium,
                color = theme.accent,
            )
        }
    }
}

/** Nome di un posto, con un punto quando tocca a lui. */
@Composable
fun SeatLabel(name: String, active: Boolean, theme: TableTheme, detail: String? = null, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // Il turno è segnato da un punto, non dal solo colore.
        if (active) Box(Modifier.size(8.dp).background(theme.accent, RoundedCornerShape(50)))
        Text(name, style = MaterialTheme.typography.titleSmall, color = if (active) theme.accent else theme.onTable)
        detail?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
    }
}

/** Le carte di un altro posto: coperte, oppure scoperte nella partita guidata. */
@Composable
fun OpponentHand(
    deck: String,
    name: String,
    count: Int,
    open: List<Card>?,
    cardHeight: Dp,
    modifier: Modifier = Modifier,
    onZoom: (Card) -> Unit = {},
    /** Il posto al tavolo, perché le carte partano e arrivino da qui. */
    seat: Int? = null,
) {
    val description = stringResource(R.string.table_hand_count, name, count)
    BoxWithConstraints(
        modifier
            .then(if (seat != null) Modifier.motionAnchor(Spots.seat(seat)) else Modifier)
            .semantics { if (open == null) contentDescription = description },
    ) {
        val shown = open?.size ?: count
        val width = cardHeight * deckStyle(deck).ratio
        val step = handStep(shown, width, maxWidth, if (open != null) 4.dp else (-width.value * 0.45f).dp)
        val total = if (shown == 0) 0.dp else width + step * (shown - 1)
        Box(Modifier.align(Alignment.Center).width(total).height(cardHeight)) {
            repeat(shown) { index ->
                val card = open?.getOrNull(index)
                key(card?.id ?: CardId(-1 - index)) {
                    // I dorsi stanno a ventaglio, come in mano a qualcuno.
                    val fan = if (card == null) (index - (shown - 1) / 2f) * 3.5f else 0f
                    PlayingCard(
                        deck,
                        card?.face,
                        Modifier.offset(x = step * index, y = (abs(fan) * 0.35f).dp)
                            .then(
                                if (seat != null) {
                                    val slot = card?.let { motionKey(it.id) } ?: backKey(seat, index)
                                    Modifier.cardSlot(slot, deck, card?.face, from = Spots.STOCK, tilt = fan)
                                } else {
                                    Modifier
                                },
                            )
                            .height(cardHeight)
                            .then(if (card != null) Modifier.tappable(onClick = {}, onLongClick = { onZoom(card) }) else Modifier),
                        describe = card != null,
                    )
                }
            }
        }
    }
}

/**
 * Un posto ai lati del tavolo: nome in alto, carte impilate in verticale. È
 * stretto, per lasciare il centro alle carte giocate.
 */
@Composable
fun SideSeat(
    deck: String,
    name: String,
    active: Boolean,
    count: Int,
    open: List<Card>?,
    cardHeight: Dp,
    theme: TableTheme,
    detail: String? = null,
    onZoom: (Card) -> Unit = {},
    seat: Int? = null,
) {
    val description = stringResource(R.string.table_hand_count, name, count)
    val shown = open?.size ?: count
    // Con molte carte la pila si stringe, per non uscire dal tavolo.
    val step = if (shown <= 4) cardHeight * 0.62f else (cardHeight * 2.4f) / (shown - 1)
    Column(
        Modifier.width(cardHeight * deckStyle(deck).ratio + 28.dp)
            .then(if (seat != null) Modifier.motionAnchor(Spots.seat(seat)).motionAnchor(Spots.pile(seat)) else Modifier)
            .semantics { if (open == null) contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            name,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) theme.accent else theme.onTable,
            textAlign = TextAlign.Center,
        )
        detail?.let { Text(it, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center) }
        if (active) Box(Modifier.padding(top = 2.dp).size(8.dp).background(theme.accent, RoundedCornerShape(50)))
        val total = if (shown == 0) 0.dp else cardHeight + step * (shown - 1)
        Box(Modifier.padding(top = 6.dp).width(cardHeight * deckStyle(deck).ratio).height(total)) {
            repeat(shown) { index ->
                val card = open?.getOrNull(index)
                key(card?.id ?: CardId(-1 - index)) {
                    PlayingCard(
                        deck,
                        card?.face,
                        Modifier.offset(y = step * index)
                            .then(
                                if (seat != null) {
                                    val slot = card?.let { motionKey(it.id) } ?: backKey(seat, index)
                                    Modifier.cardSlot(slot, deck, card?.face, from = Spots.STOCK)
                                } else {
                                    Modifier
                                },
                            )
                            .height(cardHeight)
                            .then(if (card != null) Modifier.tappable(onClick = {}, onLongClick = { onZoom(card) }) else Modifier),
                        describe = card != null,
                    )
                }
            }
        }
    }
}

/**
 * La mano del giocatore. Le carte si sovrappongono quando non stanno affiancate;
 * oltre [perRow] si dispongono su più file.
 *
 * @param onReorder se presente, le carte si possono trascinare: riceve la carta
 *   e il suo nuovo posto. Chi lo usa offre anche un modo senza trascinamento.
 * @param arrivesFrom da dove vola una carta appena entrata in mano
 */
@Composable
fun PlayerHand(
    deck: String,
    cards: List<Card>,
    cardHeight: Dp,
    onTap: (Card) -> Unit,
    onZoom: (Card) -> Unit,
    modifier: Modifier = Modifier,
    selected: Set<CardId> = emptySet(),
    suggested: Set<CardId> = emptySet(),
    dimmed: Set<CardId> = emptySet(),
    perRow: Int = 8,
    onReorder: ((CardId, Int) -> Unit)? = null,
    arrivesFrom: (Card) -> String = { Spots.STOCK },
) {
    val lines = ((cards.size + perRow - 1) / perRow).coerceAtLeast(1)
    val rows = if (lines > 1) cards.chunked((cards.size + lines - 1) / lines) else listOf(cards)
    val rowHeight = if (rows.size > 1) cardHeight * 0.82f else cardHeight
    val rowSizes = rows.map { it.size }
    val pitch = rowHeight + ROW_GAP
    val glide = LocalPresentation.current.millis(240)
    val feedback = LocalTableFeedback.current
    // Un solo contenitore per tutte le file: passando da una fila all'altra la
    // carta scivola, invece di sparire e ricomparire.
    BoxWithConstraints(
        modifier.fillMaxWidth().motionAnchor(Spots.seat(HUMAN_SEAT)).padding(top = 12.dp)
            .height(pitch * rows.size - ROW_GAP).testTag("hand"),
    ) {
        val width = rowHeight * deckStyle(deck).ratio
        var offsetInRow = 0
        val places = rows.flatMapIndexed { rowIndex, row ->
            val step = handStep(row.size, width, maxWidth, 8.dp)
            val total = if (row.isEmpty()) 0.dp else width + step * (row.size - 1)
            val left = (maxWidth - total) / 2
            val start = offsetInRow
            offsetInRow += row.size
            row.mapIndexed { column, card ->
                HandPlace(card, rowIndex, column, start + column, step, left + step * column, pitch * rowIndex)
            }
        }
        places.forEach { place ->
            key(place.card.id) {
                val card = place.card
                val isSelected = card.id in selected
                val name = stringResource(R.string.table_in_hand, cardName(card.face))
                val state = when {
                    isSelected -> stringResource(R.string.table_state_selected)
                    card.id in dimmed -> stringResource(R.string.table_state_not_playable)
                    card.id in suggested -> stringResource(R.string.table_state_suggested)
                    else -> ""
                }
                var drag by remember { mutableStateOf(Offset.Zero) }
                val dragged = drag != Offset.Zero
                val move by rememberUpdatedState(onReorder)
                val x = remember { Animatable(place.x, Dp.VectorConverter) }
                val y = remember { Animatable(place.y, Dp.VectorConverter) }
                LaunchedEffect(place.x) { x.animateTo(place.x, tween(glide)) }
                LaunchedEffect(place.y) { y.animateTo(place.y, tween(glide)) }
                val lift by animateDpAsState(if (isSelected) (-12).dp else 0.dp, tween(glide / 2), label = "lift")
                val scope = rememberCoroutineScope()
                PlayingCard(
                    deck,
                    card.face,
                    Modifier
                        .offset { IntOffset(x.value.roundToPx(), (y.value + lift).roundToPx()) }
                        .zIndex(if (dragged) cards.size.toFloat() else place.index.toFloat())
                        .then(
                            if (onReorder == null) {
                                Modifier
                            } else {
                                Modifier.pointerInput(card.id, rowSizes, place.index, place.step) {
                                    // Parte solo con un movimento orizzontale: quello
                                    // verticale resta allo scorrimento della mano.
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                            change.consume()
                                            drag = Offset(over, 0f)
                                        } ?: return@awaitEachGesture
                                        val completed = drag(start.id) { change ->
                                            drag += change.positionChange()
                                            change.consume()
                                        }
                                        if (completed) {
                                            val to = dropIndex(
                                                rowSizes, place.row, place.column, drag.x, drag.y,
                                                place.step.toPx(), pitch.toPx(),
                                            )
                                            // Riparte da dove è stata lasciata.
                                            val droppedX = x.value + drag.x.toDp()
                                            val droppedY = y.value + drag.y.toDp()
                                            scope.launch {
                                                x.snapTo(droppedX)
                                                y.snapTo(droppedY)
                                                x.animateTo(place.x, tween(glide))
                                                y.animateTo(place.y, tween(glide))
                                            }
                                            move?.invoke(card.id, to)
                                        }
                                        drag = Offset.Zero
                                    }
                                }
                            },
                        )
                        .offset { IntOffset(drag.x.roundToInt(), drag.y.roundToInt()) }
                        .cardSlot(motionKey(card.id), deck, card.face, from = arrivesFrom(card))
                        .height(rowHeight)
                        .semantics {
                            contentDescription = name
                            stateDescription = state
                        }
                        .tappable(
                            onClick = {
                                feedback.play(Cue.SELECT)
                                onTap(card)
                            },
                            onLongClick = { onZoom(card) },
                        )
                        .testTag("hand-${card.face.key}"),
                    emphasis = when {
                        isSelected -> CardEmphasis.SELECTED
                        card.id in dimmed -> CardEmphasis.DIMMED
                        card.id in suggested -> CardEmphasis.HIGHLIGHTED
                        else -> CardEmphasis.NONE
                    },
                    describe = false,
                )
            }
        }
    }
}

private val ROW_GAP = 6.dp

/** Il posto di una carta nella mano. */
private data class HandPlace(
    val card: Card,
    val row: Int,
    val column: Int,
    val index: Int,
    val step: Dp,
    val x: Dp,
    val y: Dp,
)

/**
 * Le carte della presa al centro, ciascuna davanti a chi l'ha giocata: posto 0
 * in basso, poi a destra, in alto e a sinistra (in due: in basso e in alto).
 */
@Composable
fun TrickArea(
    deck: String,
    plays: List<Pair<Int, Card>>,
    players: Int,
    maxCardHeight: Dp,
    modifier: Modifier = Modifier,
    winner: Int? = null,
    onZoom: (Card) -> Unit = {},
) {
    val ratio = deckStyle(deck).ratio
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Tre carte in altezza e tre in larghezza devono starci senza coprirsi troppo.
        val height = minOf(maxCardHeight, maxHeight / 2.1f, maxWidth / (3f * ratio))
        val width = height * ratio
        plays.forEach { (seat, card) ->
            key(card.id) {
                val side = if (players == 2) seat * 2 else seat
                val (dx, dy) = when (side) {
                    0 -> 0.dp to height * 0.52f
                    1 -> width * 1.05f to 0.dp
                    2 -> 0.dp to -height * 0.52f
                    else -> -width * 1.05f to 0.dp
                }
                val name = stringResource(R.string.table_played_by, cardName(card.face), seatName(seat, players))
                Box(Modifier.offset(dx, dy)) {
                    PlayingCard(
                        deck,
                        card.face,
                        Modifier
                            .cardSlot(
                                motionKey(card.id), deck, card.face,
                                from = Spots.seat(seat),
                                // Presa chiusa: le carte volano da chi l'ha vinta.
                                exit = winner?.let(Spots::pile),
                                tilt = thrownTilt(card.id),
                            )
                            .height(height)
                            .semantics { contentDescription = name }
                            .tappable(onClick = {}, onLongClick = { onZoom(card) })
                            .testTag("trick-${card.face.key}"),
                        emphasis = if (winner == seat) CardEmphasis.SELECTED else CardEmphasis.NONE,
                        describe = false,
                    )
                }
            }
        }
    }
}

/** Un messaggio sul tavolo, letto anche da TalkBack. Due righe riservate. */
@Composable
fun StatusLine(message: String, theme: TableTheme, framed: Boolean = false, large: Boolean = false) {
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
        Text(
            message,
            Modifier
                .then(
                    if (framed) {
                        Modifier.border(1.5.dp, theme.accent, RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 2.dp)
                    } else {
                        Modifier
                    },
                )
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("status"),
            style = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 3,
        )
    }
}

/** Pulsante pieno nel colore dell'ambientazione. */
@Composable
fun TableButton(text: String, theme: TableTheme, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val light = theme == TableTheme.TERRAZZA
    Button(
        onClick,
        modifier.heightIn(min = 48.dp),
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = theme.accent,
            contentColor = if (light) Color.White else Color(0xFF25231F),
            disabledContainerColor = theme.onTable.copy(alpha = 0.14f),
            disabledContentColor = theme.onTable.copy(alpha = 0.75f),
        ),
        shape = MaterialTheme.shapes.small,
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Pulsante a contorno, per le azioni secondarie sul tavolo. */
@Composable
fun TableOutlinedButton(text: String, theme: TableTheme, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick,
        modifier.heightIn(min = 48.dp),
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = theme.onTable),
        border = BorderStroke(1.dp, theme.onTable.copy(alpha = if (enabled) 0.7f else 0.25f)),
        shape = MaterialTheme.shapes.small,
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Riga dei pulsanti sotto la mano. */
@Composable
fun ActionRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}
