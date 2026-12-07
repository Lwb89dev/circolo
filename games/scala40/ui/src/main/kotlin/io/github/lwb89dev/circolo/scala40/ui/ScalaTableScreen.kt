package io.github.lwb89dev.circolo.scala40.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.design.CardEmphasis
import io.github.lwb89dev.circolo.design.CardToss
import io.github.lwb89dev.circolo.design.Celebration
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.Spots
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.cardSlot
import io.github.lwb89dev.circolo.design.deckStyle
import io.github.lwb89dev.circolo.design.motionAnchor
import io.github.lwb89dev.circolo.design.motionKey
import io.github.lwb89dev.circolo.design.thrownTilt
import io.github.lwb89dev.circolo.scala40.Meld
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaEvent
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ScalaPhase
import io.github.lwb89dev.circolo.scala40.ScalaViolations
import io.github.lwb89dev.circolo.table.NameTag
import io.github.lwb89dev.circolo.table.PlayerHand
import io.github.lwb89dev.circolo.table.RoleBadge
import io.github.lwb89dev.circolo.table.ScoreHeader
import io.github.lwb89dev.circolo.table.SeatRole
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
import io.github.lwb89dev.circolo.table.R as TableR

private typealias Ui = TableUi<ScalaAction, ScalaEvent, ScalaObservation>

@Composable
fun ScalaTableScreen(
    viewModel: ScalaViewModel,
    theme: TableTheme,
    assistant: Boolean,
    onExit: () -> Unit,
    onRematch: (TableSetup) -> Unit,
) {
    val ui by viewModel.table.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val prepared by viewModel.prepared.collectAsStateWithLifecycle()
    val order by viewModel.order.collectAsStateWithLifecycle()
    val deck = ui.setup?.deckId ?: "francesi"

    TableFrame(
        theme = theme,
        ui = ui,
        deckId = deck,
        rulesTitle = stringResource(R.string.scala_rules_title),
        rules = { ScalaRulesText() },
        onExit = onExit,
        onAbandon = { viewModel.abandon(onExit) },
    ) { menu, zoom ->
        val view = ui.view!!
        val me = view.seat
        val ratio = deckStyle(deck).ratio
        val ids = view.hand.mapTo(HashSet()) { it.id }
        val staged = prepared.filter { meld -> meld.cards.all { it.id in ids } }
        val stagedIds = staged.flatMapTo(HashSet()) { meld -> meld.cards.map { it.id } }
        val hand = ordered(view.hand, order).filterNot { it.id in stagedIds }
        val playing = ui.myTurn && view.phase == ScalaPhase.PLAY
        val drawing = ui.myTurn && view.phase == ScalaPhase.DRAW
        val advised = ui.advice
        // Whoever just moved: their cards arrive from their seat.
        val moved = ui.shown
        val arriving = moved?.seat?.let(Spots::seat)
        val drew = moved?.events?.filterIsInstance<ScalaEvent.DrewStock>()?.singleOrNull()
        if (drew != null && drew.seat != me) CardToss(drew, deck, Spots.STOCK, Spots.seat(drew.seat))

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().testTag("scala-table")) {
            val landscape = maxWidth > maxHeight
            val handHeight = if (landscape) min(maxHeight * 0.30f, 130.dp) else min(maxHeight * 0.13f, (maxWidth / 6f) / ratio)
            val meldHeight = handHeight * 0.62f

            @Composable
            fun header() {
                ScoreHeader(
                    stringResource(R.string.scala_score_line, view.scores[me], view.config.targetScore),
                    listOf(
                        stringResource(R.string.scala_hand_number, view.handIndex + 1),
                        stringResource(R.string.scala_stock, view.stockSize),
                    ),
                    theme,
                    menu,
                    openCards = ui.setup?.openCards == true,
                )
            }

            @Composable
            fun opponents() {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    (1 until view.config.players).map { (me + it) % view.config.players }.forEach { seat ->
                        val name = seatName(seat, view.config.players, partnership = false)
                        val active = ui.turn == seat || ui.thinking == seat
                        val detail = if (view.active[seat]) {
                            stringResource(
                                if (view.opened[seat]) R.string.scala_opponent_opened else R.string.scala_opponent_closed,
                                pluralStringResource(R.plurals.scala_cards, view.handSizes[seat], view.handSizes[seat]),
                                view.scores[seat],
                            )
                        } else {
                            stringResource(R.string.scala_out)
                        }
                        Column(
                            Modifier.weight(1f)
                                .motionAnchor(Spots.seat(seat))
                                .turnHighlight(active, theme)
                                .padding(4.dp)
                                .semantics { contentDescription = "$name, $detail" },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            NameTag(name, active, theme)
                            if (view.dealer == seat) RoleBadge(SeatRole.DEALER)
                            Text(detail, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                            ui.openHands?.get(seat)?.let { open ->
                                MeldStrip(deck, open, meldHeight * 0.75f, zoom)
                            }
                        }
                    }
                }
            }

            @OptIn(ExperimentalLayoutApi::class)
            @Composable
            fun melds(modifier: Modifier) {
                Box(modifier.fillMaxWidth()) {
                    if (view.melds.isEmpty()) {
                        Text(
                            stringResource(R.string.scala_no_melds),
                            Modifier.align(Alignment.Center).alpha(0.7f),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("melds"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        view.melds.forEach { meld ->
                            key(meld.id) {
                                TableMeld(deck, meld, meldHeight, theme, playing && selected.size == 1, viewModel::tapMeld, zoom, arriving)
                            }
                        }
                    }
                }
            }

            @Composable
            fun piles() {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val pileHeight = handHeight * 0.8f
                    PileColumn(stringResource(R.string.scala_draw_stock)) {
                        PlayingCard(
                            deck, null,
                            Modifier.height(pileHeight)
                                .motionAnchor(Spots.STOCK)
                                .clickable(enabled = drawing, onClickLabel = stringResource(R.string.scala_draw_stock)) {
                                    viewModel.drawStock()
                                }
                                .testTag("draw-stock"),
                            emphasis = if (drawing) CardEmphasis.HIGHLIGHTED else CardEmphasis.NONE,
                        )
                    }
                    val top = view.topDiscard()
                    PileColumn(stringResource(R.string.scala_discard_pile), Modifier.motionAnchor(Spots.DISCARD)) {
                        if (top != null) {
                            val label = stringResource(R.string.scala_discard_description, cardName(top.face))
                            // If an opponent takes it, it flies to them.
                            val discarded = moved?.action is ScalaAction.Discard
                            key(top.id) {
                            PlayingCard(
                                deck, top.face,
                                Modifier
                                    .cardSlot(
                                        motionKey(top.id), deck, top.face,
                                        from = arriving.takeIf { discarded },
                                        exit = view.turn.takeIf { it != me }?.let(Spots::seat),
                                        tilt = thrownTilt(top.id),
                                    )
                                    .height(pileHeight)
                                    .semantics { contentDescription = label }
                                    .clickable(enabled = drawing && view.opened[view.seat]) { viewModel.drawDiscard() }
                                    .testTag("draw-discard"),
                                emphasis = if (advised is ScalaAction.DrawDiscard) CardEmphasis.HIGHLIGHTED else CardEmphasis.NONE,
                                describe = false,
                            )
                            }
                        } else {
                            Box(Modifier.height(pileHeight).width(pileHeight * ratio))
                        }
                    }
                }
            }

            @Composable
            fun stagedRow() {
                if (staged.isEmpty()) return
                val points = staged.sumOf { it.points }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        staged.forEach { meld ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                MeldStrip(deck, meld.cards, meldHeight * 0.8f, zoom)
                                TextButton({ viewModel.unprepare(meld) }) {
                                    Text(stringResource(R.string.scala_unprepare, meld.points), color = theme.accent)
                                }
                            }
                        }
                    }
                    if (!view.opened[view.seat]) {
                        Text(
                            stringResource(R.string.scala_opening_total, points, ScalaConfig.OPENING),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.testTag("opening-total"),
                        )
                    }
                }
            }

            @Composable
            fun handArea() {
                StatusLine(statusText(ui, view), theme, framed = ui.violation != null, mine = ui.myTurn)
                if (view.dealer == view.seat) RoleBadge(SeatRole.DEALER, Modifier.padding(bottom = 2.dp))
                stagedRow()
                PlayerHand(
                    deck, hand, handHeight,
                    onTap = viewModel::toggle,
                    onZoom = zoom,
                    selected = selected.toSet(),
                    suggested = suggested(advised),
                    perRow = 7,
                    onReorder = viewModel::moveTo,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton({ viewModel.sort(SortMode.BY_SUIT) }) { Text(stringResource(R.string.scala_sort_suit), color = theme.onTable) }
                    TextButton({ viewModel.sort(SortMode.BY_RANK) }) { Text(stringResource(R.string.scala_sort_rank), color = theme.onTable) }
                    if (selected.size == 1) {
                        val left = stringResource(R.string.scala_move_left)
                        val right = stringResource(R.string.scala_move_right)
                        TextButton({ viewModel.move(-1) }, Modifier.semantics { contentDescription = left }) {
                            Text("◀", color = theme.onTable)
                        }
                        TextButton({ viewModel.move(1) }, Modifier.semantics { contentDescription = right }) {
                            Text("▶", color = theme.onTable)
                        }
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selected.size >= 3) {
                        TableOutlinedButton(stringResource(R.string.scala_prepare), theme, viewModel::prepare, Modifier.testTag("prepare"))
                    }
                    TableButton(
                        stringResource(if (view.opened[view.seat]) R.string.scala_lay else R.string.scala_open),
                        theme,
                        viewModel::lay,
                        Modifier.testTag("lay"),
                        enabled = playing && (staged.isNotEmpty() || selected.size >= 3),
                    )
                    TableButton(
                        stringResource(R.string.scala_discard),
                        theme,
                        viewModel::discard,
                        Modifier.testTag("discard"),
                        enabled = playing && selected.size == 1,
                    )
                    if ((assistant || ui.setup?.openCards == true) && selected.isEmpty()) {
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
                        opponents()
                        melds(Modifier.weight(1f))
                        piles()
                    }
                    Column(
                        Modifier.width(this@BoxWithConstraints.maxWidth * 0.48f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) { handArea() }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    header()
                    opponents()
                    melds(Modifier.weight(1f))
                    piles()
                    handArea()
                }
            }
        }
        val closed = moved?.events?.filterIsInstance<ScalaEvent.HandEnded>()?.any { it.result.closer != null } == true
        Celebration(moved.takeIf { closed }, stringResource(R.string.scala_cheer_closed))
    }

    val pause = ui.pause
    val view = ui.view
    if (pause != null && view != null && ui.shown == null) {
        val ended = pause.filterIsInstance<ScalaEvent.HandEnded>().single()
        val players = view.config.players
        val result = ended.result
        val closer = result.closer
        SummaryDialog(
            title = when {
                ui.finished -> matchTitle(
                    if (view.winner == view.seat) "win" else if (view.winner == null && view.active[view.seat]) "draw" else "loss",
                )
                closer == null -> stringResource(R.string.scala_hand_void)
                closer == view.seat -> stringResource(R.string.scala_you_closed)
                else -> stringResource(R.string.scala_closed_by, seatName(closer, players, partnership = false))
            },
            columns = listOf(stringResource(R.string.scala_column_hand), stringResource(R.string.scala_column_total)),
            rows = (0 until players).map { seat ->
                val name = seatName(seat, players, partnership = false) +
                    if (seat in result.eliminated) " (${stringResource(R.string.scala_out)})" else ""
                SummaryRow(
                    name, listOf(result.points[seat].toString(), ended.scores[seat].toString()), bold = seat == view.seat,
                    from = listOf(0, ended.scores[seat] - result.points[seat]),
                )
            },
            finished = ui.finished,
            won = view.winner == view.seat,
            onContinue = viewModel::proceed,
            onRematch = { ui.setup?.let(onRematch) },
            onLeave = onExit,
            note = stringResource(R.string.scala_target_note, view.config.targetScore),
        )
    }
}

private fun suggested(advice: ScalaAction?): Set<io.github.lwb89dev.circolo.cards.CardId> = when (advice) {
    is ScalaAction.Discard -> setOf(advice.card)
    is ScalaAction.Attach -> setOf(advice.card)
    is ScalaAction.Swap -> setOf(advice.card)
    is ScalaAction.Lay -> advice.melds.flatMap { it.cards }.toSet()
    else -> emptySet()
}

@Composable
private fun PileColumn(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        content()
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

/** Cards in a row, overlapping. */
@Composable
private fun MeldStrip(deck: String, cards: List<Card>, height: Dp, onZoom: (Card) -> Unit) {
    val width = height * deckStyle(deck).ratio
    val step = width * 0.42f
    Box(Modifier.width(if (cards.isEmpty()) 0.dp else width + step * (cards.size - 1)).height(height)) {
        cards.forEachIndexed { index, card ->
            key(card.id) {
                PlayingCard(
                    deck, card.face,
                    Modifier.offset(x = step * index)
                        .cardSlot(motionKey(card.id), deck, card.face)
                        .height(height)
                        .tappable({ onZoom(card) }, { onZoom(card) }),
                )
            }
        }
    }
}

@Composable
private fun TableMeld(
    deck: String,
    meld: Meld,
    height: Dp,
    theme: TableTheme,
    target: Boolean,
    onTap: (Meld) -> Unit,
    onZoom: (Card) -> Unit,
    arriving: String?,
) {
    val names = meld.cards.map { cardName(it.face) }.joinToString(", ")
    val description = stringResource(R.string.scala_meld_description, names, meld.points)
    val width = height * deckStyle(deck).ratio
    val step = width * 0.42f
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .then(if (target) Modifier.border(1.5.dp, theme.accent, RoundedCornerShape(6.dp)) else Modifier)
            .tappable(
                onClick = { if (target) onTap(meld) else onZoom(meld.cards.first()) },
                onLongClick = { onZoom(meld.cards.first()) },
            )
            .padding(3.dp)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .testTag("meld-${meld.id}"),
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
    }
}

@Composable
private fun statusText(ui: Ui, view: ScalaObservation): String {
    val players = view.config.players
    val event = ui.shown?.events?.firstOrNull()
    val advice = ui.advice
    return when {
        ui.violation != null -> violationText(ui.violation!!)
        event != null && movedByYou(event, view.seat) -> yourMove(event)
        event is ScalaEvent.DrewStock -> stringResource(R.string.scala_drew_stock, seatName(event.seat, players, false))
        event is ScalaEvent.DrewDiscard ->
            stringResource(R.string.scala_drew_discard, seatName(event.seat, players, false), cardName(event.card.face))
        event is ScalaEvent.Laid -> stringResource(
            if (event.opening) R.string.scala_opens else R.string.scala_lays,
            seatName(event.seat, players, false), event.melds.sumOf { it.points },
        )
        event is ScalaEvent.Attached ->
            stringResource(R.string.scala_attaches, seatName(event.seat, players, false), cardName(event.card.face))
        event is ScalaEvent.Swapped -> stringResource(R.string.scala_takes_joker, seatName(event.seat, players, false))
        event is ScalaEvent.Discarded ->
            stringResource(R.string.scala_discards, seatName(event.seat, players, false), cardName(event.card.face))
        advice != null -> stringResource(TableR.string.table_advice_prefix, adviceText(advice, view))
        ui.thinking != null -> stringResource(TableR.string.table_thinking, seatName(ui.thinking!!, players, false))
        ui.myTurn && view.phase == ScalaPhase.DRAW ->
            stringResource(if (view.opened[view.seat]) R.string.scala_draw_either else R.string.scala_draw_first)
        ui.myTurn && view.obligations.isNotEmpty() -> stringResource(R.string.scala_must_use)
        ui.myTurn -> stringResource(R.string.scala_play_then_discard)
        ui.turn == view.seat -> stringResource(TableR.string.table_turn_yours)
        ui.turn >= 0 -> stringResource(TableR.string.table_turn_other, seatName(ui.turn, players, false))
        else -> ""
    }
}

private fun movedByYou(event: ScalaEvent, me: Int): Boolean = when (event) {
    is ScalaEvent.DrewStock -> event.seat
    is ScalaEvent.DrewDiscard -> event.seat
    is ScalaEvent.Laid -> event.seat
    is ScalaEvent.Attached -> event.seat
    is ScalaEvent.Swapped -> event.seat
    is ScalaEvent.Discarded -> event.seat
    else -> -1
} == me

/** One's own move, told in the second person. */
@Composable
private fun yourMove(event: ScalaEvent): String = when (event) {
    is ScalaEvent.DrewStock -> stringResource(R.string.scala_you_draw)
    is ScalaEvent.DrewDiscard -> stringResource(R.string.scala_you_take, cardName(event.card.face))
    is ScalaEvent.Laid -> stringResource(
        if (event.opening) R.string.scala_you_open else R.string.scala_you_lay,
        event.melds.sumOf { it.points },
    )
    is ScalaEvent.Attached -> stringResource(R.string.scala_you_attach, cardName(event.card.face))
    is ScalaEvent.Swapped -> stringResource(R.string.scala_you_take_joker)
    is ScalaEvent.Discarded -> stringResource(R.string.scala_you_discard, cardName(event.card.face))
    else -> ""
}

@Composable
private fun adviceText(advice: ScalaAction, view: ScalaObservation): String {
    fun name(id: io.github.lwb89dev.circolo.cards.CardId) = view.hand.firstOrNull { it.id == id }
    return when (advice) {
        is ScalaAction.DrawStock -> stringResource(R.string.scala_advice_stock)
        is ScalaAction.DrawDiscard -> stringResource(R.string.scala_advice_discard_pile)
        is ScalaAction.Lay -> stringResource(R.string.scala_advice_lay)
        is ScalaAction.Attach -> name(advice.card)?.let { stringResource(R.string.scala_advice_attach, cardName(it.face)) }.orEmpty()
        is ScalaAction.Swap -> name(advice.card)?.let { stringResource(R.string.scala_advice_swap, cardName(it.face)) }.orEmpty()
        is ScalaAction.Discard -> name(advice.card)?.let { stringResource(R.string.scala_advice_discard, cardName(it.face)) }.orEmpty()
        is ScalaAction.Deal -> ""
    }
}

@Composable
private fun violationText(code: String): String = stringResource(
    when (code) {
        ScalaViolations.OPENING_TOO_LOW -> R.string.scala_error_opening
        ScalaViolations.INVALID_MELD -> R.string.scala_error_meld
        ScalaViolations.NOT_OPENED -> R.string.scala_error_not_opened
        ScalaViolations.CANNOT_ATTACH -> R.string.scala_error_attach
        ScalaViolations.CANNOT_SWAP -> R.string.scala_error_attach
        ScalaViolations.MUST_KEEP_CARD -> R.string.scala_error_keep
        ScalaViolations.UNUSABLE -> R.string.scala_error_unusable
        ScalaViolations.MUST_USE_TAKEN -> R.string.scala_must_use
        ScalaViolations.CARD_FITS_TABLE -> R.string.scala_error_fits
        ScalaViolations.CANNOT_DISCARD_JOKER -> R.string.scala_error_joker
        ScalaViolations.NO_CLOSING_FIRST_ROUND -> R.string.scala_error_first_round
        else -> R.string.scala_error_other
    },
)
