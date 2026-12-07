package io.github.lwb89dev.circolo.burraco.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.burraco.Burraco
import io.github.lwb89dev.circolo.burraco.BurracoAction
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.BurracoEvent
import io.github.lwb89dev.circolo.burraco.BurracoObservation
import io.github.lwb89dev.circolo.burraco.BurracoPhase
import io.github.lwb89dev.circolo.burraco.BurracoViolations
import io.github.lwb89dev.circolo.burraco.HandEnd
import io.github.lwb89dev.circolo.burraco.Meld
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.design.CardEmphasis
import io.github.lwb89dev.circolo.design.CardToss
import io.github.lwb89dev.circolo.design.Celebration
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.Spots
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.cardSlot
import io.github.lwb89dev.circolo.design.deckStyle
import io.github.lwb89dev.circolo.design.isTablet
import io.github.lwb89dev.circolo.design.motionAnchor
import io.github.lwb89dev.circolo.design.motionKey
import io.github.lwb89dev.circolo.design.thrownTilt
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.NameTag
import io.github.lwb89dev.circolo.table.PlayerHand
import io.github.lwb89dev.circolo.table.RoleBadge
import io.github.lwb89dev.circolo.table.ScoreHeader
import io.github.lwb89dev.circolo.table.SeatRole
import io.github.lwb89dev.circolo.table.ShownMove
import io.github.lwb89dev.circolo.table.StatusLine
import io.github.lwb89dev.circolo.table.SummaryDialog
import io.github.lwb89dev.circolo.table.SummaryRow
import io.github.lwb89dev.circolo.table.TableButton
import io.github.lwb89dev.circolo.table.TableFrame
import io.github.lwb89dev.circolo.table.TableOutlinedButton
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.TableUi
import io.github.lwb89dev.circolo.table.matchTitle
import io.github.lwb89dev.circolo.table.seatName
import io.github.lwb89dev.circolo.table.tappable
import io.github.lwb89dev.circolo.table.turnHighlight
import io.github.lwb89dev.circolo.design.R as DesignR
import io.github.lwb89dev.circolo.table.R as TableR

private typealias Ui = TableUi<BurracoAction, BurracoEvent, BurracoObservation>

/** A card being dragged out of the hand: which, where it is in the window, and the meld of ours under it. */
private class HandDrag {
    var card by mutableStateOf<Card?>(null)
    var centre by mutableStateOf(Offset.Zero)
    var hover by mutableStateOf<Int?>(null)
}

@Composable
fun BurracoTableScreen(
    viewModel: BurracoViewModel,
    theme: TableTheme,
    assistant: Boolean,
    onExit: () -> Unit,
    onRematch: (TableSetup) -> Unit,
) {
    val ui by viewModel.table.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val order by viewModel.order.collectAsStateWithLifecycle()
    var lookingAtPile by remember { mutableStateOf(false) }
    val deck = ui.setup?.deckId ?: "francesi"
    val drag = remember { HandDrag() }
    // Where the melds of ours are in the window: a dragged card is dropped on one of them.
    val meldBounds = remember { HashMap<Int, Rect>() }
    var meldsArea by remember { mutableStateOf(Rect.Zero) }
    var tableOrigin by remember { mutableStateOf(Offset.Zero) }

    TableFrame(
        theme = theme,
        ui = ui,
        deckId = deck,
        rulesTitle = stringResource(R.string.burraco_rules_title),
        rules = { BurracoRulesText() },
        onExit = onExit,
        onAbandon = { viewModel.abandon(onExit) },
    ) { menu, zoom ->
        val view = ui.view!!
        val me = view.seat
        // The seat a number of places round the table: 1 on the right, 2 across, 3 on the left.
        fun after(places: Int) = (me + places) % view.config.players
        val ourSide = view.side
        val players = view.config.players
        val ratio = deckStyle(deck).ratio
        val hand = ordered(view.hand, sortMode, order)
        val chosen = hand.mapNotNull { card -> card.id.takeIf { it in selected } }.toSet()
        val playing = ui.myTurn && view.phase == BurracoPhase.PLAY
        val drawing = ui.myTurn && view.phase == BurracoPhase.DRAW
        val advised = ui.advice
        // Whoever just moved: their cards arrive from their seat.
        val moved = ui.shown
        val arriving = moved?.seat?.let(Spots::seat)
        val recent = moved?.events ?: ui.events
        // Cards picked up from the pile fly from there; the others from the stock or the pozzetto.
        val fromPile = recent.filterIsInstance<BurracoEvent.TookDiscard>().flatMap { event -> event.cards.map { it.id } }.toSet()
        moved?.events?.forEach { event ->
            when {
                event is BurracoEvent.DrewStock && event.seat != me ->
                    CardToss(event, deck, Spots.STOCK, Spots.seat(event.seat))
                event is BurracoEvent.TookDiscard && event.seat != me ->
                    CardToss(event, deck, Spots.DISCARD, Spots.seat(event.seat), count = minOf(event.cards.size - 1, 5))
                event is BurracoEvent.TookPozzetto && event.seat != me ->
                    CardToss(event, deck, Spots.STOCK, Spots.seat(event.seat), count = 6)
            }
        }

        val tablet = isTablet()
        /** The meld of ours under [point] of the window, if the point is in the visible part of the list. */
        fun meldAt(point: Offset): Int? = if (!meldsArea.contains(point)) {
            null
        } else {
            view.melds.firstOrNull { it.side == ourSide && meldBounds[it.id]?.contains(point) == true }?.id
        }
        BoxWithConstraints(
            Modifier.fillMaxSize().safeDrawingPadding()
                .onGloballyPositioned { tableOrigin = it.positionInRoot() }
                .testTag("burraco-table"),
        ) {
            val landscape = maxWidth > maxHeight
            val handHeight = if (landscape) min(maxHeight * 0.24f, 110.dp) else min(maxHeight * 0.11f, (maxWidth / 6.5f) / ratio)
            val meldHeight = handHeight * 0.68f

            @Composable
            fun header() {
                ScoreHeader(
                    stringResource(
                        if (players == 4) R.string.burraco_score_pairs else R.string.burraco_score_two,
                        view.scores[ourSide], view.scores[1 - ourSide],
                    ),
                    listOf(
                        stringResource(R.string.burraco_hand_number, view.handIndex + 1),
                        stringResource(R.string.burraco_stock, view.stockSize),
                    ),
                    theme,
                    menu,
                    openCards = ui.setup?.openCards == true,
                )
            }

            @Composable
            fun seats() {
                // Left, partner, right: as at the table.
                val seats = if (players == 4) listOf(after(3), after(2), after(1)) else listOf(after(1))
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    seats.forEach { seat ->
                        // In three columns short names are needed; TalkBack reads them in full.
                        val name = seatName(seat, players)
                        val short = when {
                            players == 2 -> name
                            LocalTableSeats.current.names.getOrNull(seat) != null -> name
                            seat == after(1) -> stringResource(R.string.burraco_seat_right)
                            seat == after(3) -> stringResource(R.string.burraco_seat_left)
                            else -> name
                        }
                        val active = ui.turn == seat || ui.thinking == seat
                        val detail = pluralStringResource(R.plurals.burraco_seat_cards, view.handSizes[seat], view.handSizes[seat])
                        Column(
                            Modifier.weight(1f)
                                .motionAnchor(Spots.seat(seat))
                                .turnHighlight(active, theme)
                                .padding(2.dp)
                                .semantics { contentDescription = "$name, $detail" },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            NameTag(short, active, theme)
                            if (players == 4 && seat == after(2)) RoleBadge(SeatRole.PARTNER)
                            if (view.dealer == seat) RoleBadge(SeatRole.DEALER)
                            Text(detail, style = MaterialTheme.typography.labelSmall)
                            ui.openHands?.get(seat)?.let { Strip(deck, it, meldHeight * 0.7f, 0.22f, zoom) }
                        }
                    }
                }
            }

            @OptIn(ExperimentalLayoutApi::class)
            @Composable
            fun melds(side: Int, modifier: Modifier) {
                val name = sideName(side, players)
                val pozzetto = stringResource(if (view.taken[side]) R.string.burraco_pozzetto_taken else R.string.burraco_pozzetto_waiting)
                val target = side == ourSide && playing && chosen.isNotEmpty()
                Column(modifier.fillMaxWidth()) {
                    Text("$name · $pozzetto", style = MaterialTheme.typography.labelMedium, color = theme.accent)
                    val mine = view.melds.filter { it.side == side }
                    if (mine.isEmpty()) {
                        Text(
                            stringResource(R.string.burraco_no_melds),
                            Modifier.alpha(0.6f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    FlowRow(
                        Modifier.fillMaxWidth()
                            .onGloballyPositioned { if (side == ourSide) meldsArea = it.boundsInRoot() }
                            .verticalScroll(rememberScrollState())
                            .testTag("melds-$side"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        mine.forEach { meld ->
                            key(meld.id) {
                                TableMeld(
                                    deck, meld, meldHeight, theme, target, { viewModel.attach(meld.id) }, zoom, arriving,
                                    hovered = drag.hover == meld.id,
                                    onBounds = { if (side == ourSide) meldBounds[meld.id] = it },
                                )
                            }
                        }
                    }
                }
            }

            @Composable
            fun piles() {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val height = handHeight * 0.8f
                    val draw = stringResource(R.string.burraco_draw)
                    PlayingCard(
                        deck, null,
                        Modifier.height(height)
                            .motionAnchor(Spots.STOCK)
                            .semantics { contentDescription = draw }
                            .tappable(onClick = { if (drawing) viewModel.drawStock() }, onLongClick = {})
                            .testTag("draw-stock"),
                        emphasis = if (drawing && advised !is BurracoAction.TakeDiscard) CardEmphasis.HIGHLIGHTED else CardEmphasis.NONE,
                        describe = false,
                    )
                    val top = view.topDiscard()
                    if (top != null) {
                        val take = pluralStringResource(
                            R.plurals.burraco_pile_description, view.discard.size, cardName(top.face), view.discard.size,
                        )
                        val discarded = moved?.action is BurracoAction.Discard
                        key(top.id) {
                        PlayingCard(
                            deck, top.face,
                            Modifier
                                .motionAnchor(Spots.DISCARD)
                                .cardSlot(
                                    motionKey(top.id), deck, top.face,
                                    from = arriving.takeIf { discarded },
                                    exit = view.turn.takeIf { it != me }?.let(Spots::seat),
                                    tilt = thrownTilt(top.id),
                                )
                                .height(height)
                                .semantics { contentDescription = take }
                                .tappable(
                                    onClick = { if (drawing) viewModel.takeDiscard() else lookingAtPile = true },
                                    onLongClick = { lookingAtPile = true },
                                )
                                .testTag("take-discard"),
                            emphasis = if (advised is BurracoAction.TakeDiscard) CardEmphasis.HIGHLIGHTED else CardEmphasis.NONE,
                            describe = false,
                        )
                        }
                    } else {
                        Box(Modifier.height(height).width(height * ratio))
                    }
                    TextButton({ lookingAtPile = true }, enabled = view.discard.isNotEmpty()) {
                        Text(stringResource(R.string.burraco_look_pile, view.discard.size), color = theme.onTable)
                    }
                }
            }

            @Composable
            fun handArea() {
                StatusLine(statusText(ui, view), theme, framed = ui.violation != null, mine = ui.myTurn)
                if (view.dealer == view.seat) RoleBadge(SeatRole.DEALER, Modifier.padding(bottom = 2.dp))
                // After picking up the pile the hand can get long: it scrolls.
                Column(Modifier.heightIn(max = handHeight * 2.6f).verticalScroll(rememberScrollState())) {
                    PlayerHand(
                        deck, hand, handHeight,
                        onTap = viewModel::toggle,
                        onZoom = zoom,
                        selected = chosen,
                        suggested = suggested(advised),
                        // A tablet has room for two rows with every card in sight.
                        perRow = if (tablet) 7 else 11,
                        onReorder = viewModel::moveTo,
                        // Dragged on a meld of ours, a card (and the chosen ones with it) is added to it.
                        onDragCard = { card, centre ->
                            drag.card = centre?.let { card }
                            drag.hover = if (centre != null && playing) meldAt(centre) else null
                            if (centre != null) drag.centre = centre
                        },
                        onDropCard = { card, centre ->
                            val meld = if (playing) meldAt(centre) else null
                            meld?.let { viewModel.attachDropped(it, card.id) }
                            meld != null
                        },
                        // Without much to scroll, the drag may also begin upwards: towards the melds.
                        dragAnywhere = hand.size <= (if (tablet) 7 else 11) * 3,
                        arrivesFrom = { if (it.id in fromPile) Spots.DISCARD else Spots.STOCK },
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton({ viewModel.sort(SortMode.BY_SUIT) }) { Text(stringResource(R.string.burraco_sort_suit), color = theme.onTable) }
                    TextButton({ viewModel.sort(SortMode.BY_RANK) }) { Text(stringResource(R.string.burraco_sort_rank), color = theme.onTable) }
                    if (chosen.size == 1) {
                        val left = stringResource(R.string.burraco_move_left)
                        val right = stringResource(R.string.burraco_move_right)
                        TextButton({ viewModel.move(-1) }, Modifier.semantics { contentDescription = left }) {
                            Text("◀", color = theme.onTable)
                        }
                        TextButton({ viewModel.move(1) }, Modifier.semantics { contentDescription = right }) {
                            Text("▶", color = theme.onTable)
                        }
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    TableButton(
                        stringResource(R.string.burraco_lay), theme, viewModel::lay,
                        Modifier.testTag("lay"), enabled = playing && chosen.size >= 3,
                    )
                    TableButton(
                        stringResource(R.string.burraco_discard), theme, viewModel::discard,
                        Modifier.testTag("discard"), enabled = playing && chosen.size == 1,
                    )
                    if ((assistant || ui.setup?.openCards == true) && chosen.isEmpty()) {
                        TableOutlinedButton(
                            stringResource(TableR.string.table_button_advice), theme, viewModel::advise,
                            Modifier.testTag("advice"), enabled = ui.myTurn && !ui.advising,
                        )
                    }
                }
            }

            if (landscape) {
                Row(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        header()
                        seats()
                        melds(1 - ourSide, Modifier.weight(1f))
                        piles()
                        melds(ourSide, Modifier.weight(1.2f))
                    }
                    Column(
                        Modifier.width(this@BoxWithConstraints.maxWidth * 0.46f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) { handArea() }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    header()
                    seats()
                    melds(1 - ourSide, Modifier.weight(1f))
                    piles()
                    melds(ourSide, Modifier.weight(1.2f))
                    handArea()
                }
            }
            // The card under the finger, above everything: the hand would clip it where it leaves it.
            drag.card?.let { card ->
                val ghost = handHeight
                val ghostWidth = ghost * ratio
                PlayingCard(
                    deck, card.face,
                    Modifier
                        .offset {
                            IntOffset(
                                (drag.centre.x - tableOrigin.x - ghostWidth.toPx() / 2).roundToInt(),
                                (drag.centre.y - tableOrigin.y - ghost.toPx() / 2).roundToInt(),
                            )
                        }
                        .zIndex(10f)
                        .height(ghost),
                    emphasis = CardEmphasis.SELECTED,
                    describe = false,
                )
            }
        }

        Cheer(moved)

        if (lookingAtPile) PileDialog(deck, view.discard, zoom) { lookingAtPile = false }
    }

    val pause = ui.pause
    val view = ui.view
    if (pause != null && view != null && ui.shown == null) {
        val ended = pause.filterIsInstance<BurracoEvent.HandEnded>().single()
        HandSummary(ui, view, ended, viewModel::proceed, { ui.setup?.let(onRematch) }, onExit)
    }
}

/** "Us" and "Them" in pairs; with two players, you and the opponent. */
@Composable
private fun sideName(side: Int, players: Int): String {
    // The sides are the odd and the even seats, also with two players.
    val seats = LocalTableSeats.current
    return when {
        side == seats.me % 2 -> stringResource(if (players == 4) R.string.burraco_us else R.string.burraco_you)
        players == 4 -> stringResource(R.string.burraco_them)
        else -> seats.names.getOrNull(side) ?: stringResource(R.string.burraco_opponent)
    }
}

/** A new burraco and going out deserve a celebration. */
@Composable
private fun Cheer(moved: ShownMove<BurracoAction, BurracoEvent, BurracoObservation>?) {
    val fresh = moved?.events?.firstNotNullOfOrNull { event ->
        when (event) {
            is BurracoEvent.Laid -> event.meld.burraco
            // Only when the meld reaches seven, not at every extra card.
            is BurracoEvent.Attached ->
                event.meld.burraco.takeIf { event.meld.cards.size - event.cards.size < BurracoConfig.BURRACO_SIZE }
            else -> null
        }
    }
    val closed = moved?.events?.filterIsInstance<BurracoEvent.HandEnded>()?.any { it.result.closer != null } == true
    val text = when {
        closed -> R.string.burraco_cheer_closed
        fresh == Burraco.CLEAN -> R.string.burraco_cheer_clean
        fresh == Burraco.SEMI -> R.string.burraco_cheer_semi
        fresh == Burraco.DIRTY -> R.string.burraco_cheer_dirty
        else -> null
    }
    Celebration(moved.takeIf { text != null }, text?.let { stringResource(it) }.orEmpty())
}

@Composable
private fun HandSummary(
    ui: Ui,
    view: BurracoObservation,
    ended: BurracoEvent.HandEnded,
    onContinue: () -> Unit,
    onRematch: () -> Unit,
    onLeave: () -> Unit,
) {
    val me = view.seat
    val ourSide = view.side
    val players = view.config.players
    val result = ended.result
    val closer = result.closer
    val sides = result.sides

    @Composable
    fun row(label: Int, values: List<Int>, bold: Boolean = false, from: List<Int>? = null, separated: Boolean = false) =
        SummaryRow(stringResource(label), values.map(Int::toString), bold, from, separated)

    SummaryDialog(
        title = when {
            ui.finished -> matchTitle(if (view.winner == ourSide) "win" else "loss")
            closer == me -> stringResource(R.string.burraco_you_closed)
            closer != null -> stringResource(R.string.burraco_closed_by, seatName(closer, players))
            result.end == HandEnd.STALEMATE -> stringResource(R.string.burraco_stalemate)
            else -> stringResource(R.string.burraco_stock_out)
        },
        columns = listOf(sideName(ourSide, players), sideName(1 - ourSide, players)),
        rows = listOf(
            row(R.string.burraco_row_table, sides.map { it.table }),
            row(R.string.burraco_row_burraco, sides.map { it.burraco }),
            row(R.string.burraco_row_closing, sides.map { it.closing }),
            row(R.string.burraco_row_hand, sides.map { -it.hand }),
            row(R.string.burraco_row_pozzetto, sides.map { -it.pozzetto }),
            row(R.string.burraco_row_total, sides.map { it.total }, bold = true, separated = true),
            row(
                R.string.burraco_row_score, ended.scores, bold = true,
                from = ended.scores.mapIndexed { side, score -> score - sides[side].total },
            ),
        ),
        finished = ui.finished,
        won = view.winner == ourSide,
        onContinue = onContinue,
        onRematch = onRematch,
        onLeave = onLeave,
        note = stringResource(R.string.burraco_target_note, view.config.targetScore),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PileDialog(deck: String, pile: List<Card>, onZoom: (Card) -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.burraco_pile_title, pile.size)) },
        text = {
            FlowRow(
                Modifier.verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // From the last discard to the first.
                pile.asReversed().forEach { card ->
                    key(card.id) {
                        PlayingCard(deck, card.face, Modifier.height(72.dp).tappable({ onZoom(card) }, { onZoom(card) }))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text(stringResource(DesignR.string.action_close)) } },
    )
}

private fun suggested(advice: BurracoAction?): Set<CardId> = when (advice) {
    is BurracoAction.Discard -> setOf(advice.card)
    is BurracoAction.Attach -> advice.cards.toSet()
    is BurracoAction.Lay -> advice.cards.toSet()
    else -> emptySet()
}

/** Cards in a row, overlapping by [overlap] widths. */
@Composable
private fun Strip(deck: String, cards: List<Card>, height: Dp, overlap: Float, onZoom: (Card) -> Unit) {
    val width = height * deckStyle(deck).ratio
    val step = width * overlap
    Box(Modifier.width(if (cards.isEmpty()) 0.dp else width + step * (cards.size - 1)).height(height)) {
        cards.forEachIndexed { index, card ->
            key(card.id) {
                PlayingCard(
                    deck, card.face,
                    Modifier.offset(x = step * index).height(height).tappable({ onZoom(card) }, { onZoom(card) }),
                )
            }
        }
    }
}

@Composable
private fun burracoName(burraco: Burraco): String = stringResource(
    when (burraco) {
        Burraco.CLEAN -> R.string.burraco_clean
        Burraco.SEMI -> R.string.burraco_semi
        Burraco.DIRTY -> R.string.burraco_dirty
    },
)

@Composable
private fun TableMeld(
    deck: String,
    meld: Meld,
    height: Dp,
    theme: TableTheme,
    target: Boolean,
    onAttach: () -> Unit,
    onZoom: (Card) -> Unit,
    arriving: String?,
    hovered: Boolean = false,
    onBounds: (Rect) -> Unit = {},
) {
    val names = meld.cards.map { cardName(it.face) }.joinToString(", ")
    val burraco = meld.burraco?.let { burracoName(it) }
    val description = stringResource(R.string.burraco_meld_description, names) + burraco?.let { ". $it" }.orEmpty()
    val width = height * deckStyle(deck).ratio
    // Runs are read from the corner; long melds tighten.
    val step = width * if (meld.cards.size >= 7) 0.3f else 0.42f
    Column(
        Modifier
            .onGloballyPositioned { onBounds(it.boundsInRoot()) }
            .heightIn(min = 48.dp)
            .then(
                when {
                    // A card being dragged is over it: it will be added here.
                    hovered -> Modifier.border(3.dp, theme.accent, RoundedCornerShape(6.dp))
                    target -> Modifier.border(1.5.dp, theme.accent, RoundedCornerShape(6.dp))
                    burraco != null -> Modifier.border(1.dp, theme.onTable.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    else -> Modifier
                },
            )
            .tappable(
                onClick = { if (target) onAttach() else onZoom(meld.cards.first()) },
                onLongClick = { onZoom(meld.cards.first()) },
            )
            .padding(3.dp)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .testTag("meld-${meld.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(width + step * (meld.cards.size - 1)).height(height)) {
            meld.cards.forEachIndexed { index, card ->
                key(card.id) {
                    // When a card is added the others move aside.
                    val x by animateDpAsState(step * index, label = "meld")
                    PlayingCard(
                        deck, card.face,
                        Modifier.offset { IntOffset(x.roundToPx(), 0) }
                            .cardSlot(motionKey(card.id), deck, card.face, from = arriving)
                            .height(height),
                        describe = false,
                    )
                }
            }
        }
        burraco?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = theme.accent, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun statusText(ui: Ui, view: BurracoObservation): String {
    val players = view.config.players
    // The pozzetto is the news: it takes precedence over the move that caused it.
    val event = ui.shown?.events?.let { events ->
        events.firstOrNull { it is BurracoEvent.TookPozzetto } ?: events.firstOrNull()
    }
    val advice = ui.advice

    @Composable
    fun who(seat: Int) = seatName(seat, players)

    return when {
        ui.violation != null -> violationText(ui.violation!!)
        event != null && movedByYou(event, view.seat) -> yourMove(event)
        event is BurracoEvent.TookPozzetto -> stringResource(R.string.burraco_took_pozzetto, who(event.seat))
        event is BurracoEvent.DrewStock ->
            stringResource(if (event.lastTurn) R.string.burraco_drew_last else R.string.burraco_drew, who(event.seat))
        event is BurracoEvent.TookDiscard ->
            pluralStringResource(R.plurals.burraco_took_pile, event.cards.size, who(event.seat), event.cards.size)
        event is BurracoEvent.Laid -> stringResource(R.string.burraco_lays, who(event.seat))
        event is BurracoEvent.Attached ->
            pluralStringResource(R.plurals.burraco_attaches, event.cards.size, who(event.seat), event.cards.size)
        event is BurracoEvent.Discarded ->
            stringResource(R.string.burraco_discards, who(event.seat), cardName(event.card.face))
        advice != null -> stringResource(TableR.string.table_advice_prefix, adviceText(advice, view))
        ui.thinking != null -> stringResource(TableR.string.table_thinking, who(ui.thinking!!))
        ui.myTurn && view.lastTurn -> stringResource(R.string.burraco_last_turn)
        ui.myTurn && view.phase == BurracoPhase.DRAW -> stringResource(R.string.burraco_draw_or_take)
        ui.myTurn -> stringResource(R.string.burraco_play_then_discard)
        ui.turn == view.seat -> stringResource(TableR.string.table_turn_yours)
        ui.turn >= 0 -> stringResource(TableR.string.table_turn_other, who(ui.turn))
        else -> ""
    }
}

private fun movedByYou(event: BurracoEvent, me: Int): Boolean = when (event) {
    is BurracoEvent.TookPozzetto -> event.seat
    is BurracoEvent.DrewStock -> event.seat
    is BurracoEvent.TookDiscard -> event.seat
    is BurracoEvent.Laid -> event.seat
    is BurracoEvent.Attached -> event.seat
    is BurracoEvent.Discarded -> event.seat
    else -> -1
} == me

/** One's own move, told in the second person. */
@Composable
private fun yourMove(event: BurracoEvent): String = when (event) {
    is BurracoEvent.TookPozzetto -> stringResource(R.string.burraco_you_pozzetto)
    is BurracoEvent.DrewStock ->
        stringResource(if (event.lastTurn) R.string.burraco_you_draw_last else R.string.burraco_you_draw)
    is BurracoEvent.TookDiscard -> pluralStringResource(R.plurals.burraco_you_take_pile, event.cards.size, event.cards.size)
    is BurracoEvent.Laid -> stringResource(R.string.burraco_you_lay)
    is BurracoEvent.Attached -> pluralStringResource(R.plurals.burraco_you_attach, event.cards.size, event.cards.size)
    is BurracoEvent.Discarded -> stringResource(R.string.burraco_you_discard, cardName(event.card.face))
    else -> ""
}

@Composable
private fun adviceText(advice: BurracoAction, view: BurracoObservation): String = when (advice) {
    is BurracoAction.DrawStock -> stringResource(R.string.burraco_advice_stock)
    is BurracoAction.TakeDiscard -> stringResource(R.string.burraco_advice_pile)
    is BurracoAction.Lay -> stringResource(R.string.burraco_advice_lay)
    is BurracoAction.Attach -> stringResource(R.string.burraco_advice_attach)
    is BurracoAction.Discard -> view.hand.firstOrNull { it.id == advice.card }
        ?.let { stringResource(R.string.burraco_advice_discard, cardName(it.face)) }.orEmpty()
    is BurracoAction.Deal -> ""
}

@Composable
private fun violationText(code: String): String = stringResource(
    when (code) {
        BurracoViolations.INVALID_MELD -> R.string.burraco_error_meld
        BurracoViolations.CANNOT_ATTACH -> R.string.burraco_error_attach
        BurracoViolations.DUPLICATE_SET -> R.string.burraco_error_duplicate
        BurracoViolations.MUST_KEEP_CARD -> R.string.burraco_error_keep
        BurracoViolations.DISCARD_TAKEN -> R.string.burraco_error_taken
        BurracoViolations.NO_BURRACO -> R.string.burraco_error_no_burraco
        BurracoViolations.CLOSE_WITH_WILD -> R.string.burraco_error_wild
        else -> R.string.burraco_error_other
    },
)
