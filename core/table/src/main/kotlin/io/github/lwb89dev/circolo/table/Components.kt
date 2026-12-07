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
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import io.github.lwb89dev.circolo.design.AdaptiveText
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
import io.github.lwb89dev.circolo.design.isTablet
import io.github.lwb89dev.circolo.design.motionAnchor
import io.github.lwb89dev.circolo.design.motionKey
import io.github.lwb89dev.circolo.design.thrownTilt
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Tap to choose, long press to enlarge (from TalkBack too). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tappable(onClick: () -> Unit, onLongClick: () -> Unit): Modifier = combinedClickable(
    onClick = onClick,
    onLongClick = onLongClick,
    onLongClickLabel = stringResource(R.string.table_button_zoom),
)

/** Header row: menu, score and a little side information. */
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
            AdaptiveText(
                line,
                Modifier.weight(1f).testTag("score"),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 4.dp)) {
                details.forEach { Text(it, style = MaterialTheme.typography.labelMedium) }
            }
            SpeedToggleButton(theme)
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

/** Name of a seat, on a filled tag when it is its turn, with what it is for this hand. */
@Composable
fun SeatLabel(
    name: String,
    active: Boolean,
    theme: TableTheme,
    detail: String? = null,
    modifier: Modifier = Modifier,
    roles: List<SeatRole> = emptyList(),
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        NameTag(name, active, theme)
        RoleBadges(roles)
        detail?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
    }
}

/** Another seat's cards: face down, or face up in the open-card practice game. */
@Composable
fun OpponentHand(
    deck: String,
    name: String,
    count: Int,
    open: List<Card>?,
    cardHeight: Dp,
    modifier: Modifier = Modifier,
    onZoom: (Card) -> Unit = {},
    /** The seat at the table, so that cards leave and arrive here. */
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
                    // The card backs are fanned, as in someone's hand.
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
 * A seat at the side of the table: name on top, cards stacked vertically. It is narrow, to leave the middle to the
 * cards played.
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
    roles: List<SeatRole> = emptyList(),
) {
    val description = stringResource(R.string.table_hand_count, name, count)
    val shown = open?.size ?: count
    // With many cards the stack tightens, so as not to leave the table.
    val step = if (shown <= 4) cardHeight * 0.62f else (cardHeight * 2.4f) / (shown - 1)
    Column(
        Modifier.width(cardHeight * deckStyle(deck).ratio + 28.dp)
            .turnHighlight(active, theme)
            .then(if (seat != null) Modifier.motionAnchor(Spots.seat(seat)).motionAnchor(Spots.pile(seat)) else Modifier)
            .semantics { if (open == null) contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NameTag(name, active, theme, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelSmall, lines = 3)
        RoleBadges(roles, Modifier.padding(top = 2.dp))
        detail?.let { Text(it, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center) }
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
 * The player's hand. Cards overlap when they do not fit side by side; beyond [perRow] they are laid out in several
 * rows.
 *
 * @param onReorder if present, cards can be dragged: it receives the card and its new position. Whoever uses it also
 *   offers a way without dragging.
 * @param onDragCard if present, it is told where the dragged card is (its centre, in the window) while it moves, and
 *   `null` when it is let go. The card in the hand is then hidden: the caller draws it above everything, so it stays in
 *   sight when it leaves the hand, which clips what is outside.
 * @param onDropCard if present, it receives the card and the point (in the window) where it is let go, and answers
 *   whether it was dropped on something that took it (a meld). In that case the hand is not reordered, and a drop
 *   outside the hand leaves the order as it was.
 * @param dragAnywhere the drag starts in any direction, not only sideways: for hands that never need to scroll.
 * @param arrivesFrom where a card that has just entered the hand flies from
 * @param throwing if present, a card can also be played by swiping it up. Not together with [onReorder].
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
    onDragCard: ((Card, Offset?) -> Unit)? = null,
    onDropCard: ((Card, Offset) -> Boolean)? = null,
    dragAnywhere: Boolean = false,
    arrivesFrom: (Card) -> String = { Spots.STOCK },
    throwing: Throwing? = null,
) {
    val lines = ((cards.size + perRow - 1) / perRow).coerceAtLeast(1)
    val rows = if (lines > 1) cards.chunked((cards.size + lines - 1) / lines) else listOf(cards)
    val rowHeight = if (rows.size > 1) cardHeight * 0.82f else cardHeight
    val rowSizes = rows.map { it.size }
    val pitch = rowHeight + ROW_GAP
    val glide = LocalPresentation.current.millis(240)
    val feedback = LocalTableFeedback.current
    val own = mySeat()
    // A single container for all the rows: moving from one row to another the card slides instead of disappearing and
    // reappearing.
    BoxWithConstraints(
        modifier.fillMaxWidth().motionAnchor(Spots.seat(own)).padding(top = 12.dp)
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
                // The centre of the card in the window, while it is at rest: the drag moves from here.
                var origin by remember { mutableStateOf(Offset.Zero) }
                val move by rememberUpdatedState(onReorder)
                val dragging by rememberUpdatedState(onDragCard)
                val drop by rememberUpdatedState(onDropCard)
                val x = remember { Animatable(place.x, Dp.VectorConverter) }
                val y = remember { Animatable(place.y, Dp.VectorConverter) }
                LaunchedEffect(place.x) { x.animateTo(place.x, tween(glide)) }
                LaunchedEffect(place.y) { y.animateTo(place.y, tween(glide)) }
                val lift by animateDpAsState(if (isSelected) (-12).dp else 0.dp, tween(glide / 2), label = "lift")
                val scope = rememberCoroutineScope()
                val flick = rememberFlick(card.id)
                PlayingCard(
                    deck,
                    card.face,
                    Modifier
                        .offset { IntOffset(x.value.roundToPx(), (y.value + lift).roundToPx()) }
                        .zIndex(if (dragged || flick.lifted) cards.size.toFloat() else place.index.toFloat())
                        .then(
                            if (onReorder == null) {
                                Modifier
                            } else {
                                Modifier.pointerInput(card.id, rowSizes, place.index, place.step) {
                                    // Starts only with a horizontal movement, unless [dragAnywhere]: the vertical one then
                                    // stays with the scrolling of the hand.
                                    awaitEachGesture {
                                        var began = false
                                        // Whatever ends the gesture (a lift, a cancel, the hand changing under it) the card
                                        // goes back to its place: it must never stay displaced and out of sight.
                                        try {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val start = if (dragAnywhere) {
                                                awaitTouchSlopOrCancellation(down.id) { change, over ->
                                                    change.consume()
                                                    drag = over
                                                }
                                            } else {
                                                awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                                    change.consume()
                                                    drag = Offset(over, 0f)
                                                }
                                            } ?: return@awaitEachGesture
                                            began = true
                                            dragging?.invoke(card, origin + drag)
                                            val completed = drag(start.id) { change ->
                                                drag += change.positionChange()
                                                change.consume()
                                                dragging?.invoke(card, origin + drag)
                                            }
                                            if (completed) {
                                                val dropped = drop?.invoke(card, origin + drag) == true
                                                // Let go well outside the hand (and not on a meld): nothing changes.
                                                val centreY = place.y.toPx() + rowHeight.toPx() / 2 + drag.y
                                                val outside = drop != null &&
                                                    (centreY < -rowHeight.toPx() / 2 || centreY > (pitch * rows.size).toPx())
                                                val to = dropIndex(
                                                    rowSizes, place.row, place.column, drag.x, drag.y,
                                                    place.step.toPx(), pitch.toPx(),
                                                )
                                                // Resumes from where it was dropped.
                                                val droppedX = x.value + drag.x.toDp()
                                                val droppedY = y.value + drag.y.toDp()
                                                scope.launch {
                                                    x.snapTo(droppedX)
                                                    y.snapTo(droppedY)
                                                    x.animateTo(place.x, tween(glide))
                                                    y.animateTo(place.y, tween(glide))
                                                }
                                                if (!dropped && !outside) move?.invoke(card.id, to)
                                            }
                                        } finally {
                                            drag = Offset.Zero
                                            if (began) dragging?.invoke(card, null)
                                        }
                                    }
                                }
                            },
                        )
                        .then(
                            if (throwing == null) {
                                Modifier
                            } else {
                                Modifier.flickUp(flick, throwing.ready, throwing.pending, motionKey(card.id)) {
                                    throwing.play(card)
                                }
                            },
                        )
                        .offset { IntOffset(drag.x.roundToInt(), drag.y.roundToInt()) }
                        .onGloballyPositioned { at ->
                            if (drag == Offset.Zero) {
                                origin = at.positionInRoot() + Offset(at.size.width / 2f, at.size.height / 2f)
                            }
                        }
                        .then(if (dragged && onDragCard != null) Modifier.alpha(0f) else Modifier)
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

/** The position of a card in the hand. */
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
 * The trick cards in the middle, each in front of whoever played it: one's own at the bottom, then right, top and left
 * (with two players: bottom and top).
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
    val seats = LocalTableSeats.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Three cards in height and three in width must fit without covering each other too much.
        val height = minOf(maxCardHeight, maxHeight / 2.1f, maxWidth / (3f * ratio))
        val width = height * ratio
        plays.forEach { (seat, card) ->
            key(card.id) {
                val place = seats.placeOf(seat, players)
                val side = if (players == 2) place * 2 else place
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
                                // Trick closed: the cards fly to whoever won it.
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

/** A message on the table, also read by TalkBack. Two lines reserved. [mine]: the player is being waited for. */
@Composable
fun StatusLine(message: String, theme: TableTheme, framed: Boolean = false, large: Boolean = false, mine: Boolean = false) {
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
        Text(
            message,
            Modifier
                .then(
                    when {
                        framed ->
                            Modifier.border(1.5.dp, theme.accent, RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 2.dp)
                        // One's own turn is a filled tag, lit up as it arrives: hard to miss.
                        mine ->
                            Modifier.turnHighlight(true, theme, corner = 24.dp).padding(5.dp)
                                .background(theme.accent, RoundedCornerShape(50)).padding(horizontal = 18.dp, vertical = 6.dp)
                        else -> Modifier
                    },
                )
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("status"),
            style = when {
                large -> MaterialTheme.typography.titleLarge
                mine && !framed -> MaterialTheme.typography.titleSmall
                else -> MaterialTheme.typography.bodyMedium
            },
            color = if (mine && !framed) theme.onAccent else Color.Unspecified,
            textAlign = TextAlign.Center,
            maxLines = 3,
        )
    }
}

/** Filled button in the colour of the table setting. */
@Composable
fun TableButton(text: String, theme: TableTheme, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val light = theme == TableTheme.TERRAZZA
    val horizontal = if (isTablet()) 20.dp else 14.dp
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
        contentPadding = PaddingValues(horizontal = horizontal, vertical = 8.dp),
    ) {
        AdaptiveText(
            text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** Outlined button, for secondary actions on the table. */
@Composable
fun TableOutlinedButton(text: String, theme: TableTheme, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val horizontal = if (isTablet()) 20.dp else 14.dp
    OutlinedButton(
        onClick,
        modifier.heightIn(min = 48.dp),
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = theme.onTable),
        border = BorderStroke(1.dp, theme.onTable.copy(alpha = if (enabled) 0.7f else 0.25f)),
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = horizontal, vertical = 8.dp),
    ) {
        AdaptiveText(
            text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** Row of buttons below the hand; wraps whole buttons onto a new line rather than squeezing a label. */
@Composable
fun ActionRow(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { content() }
}
