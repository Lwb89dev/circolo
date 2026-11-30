package io.github.lwb89dev.circolo.setteemezzo.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.design.Celebration
import io.github.lwb89dev.circolo.design.DeckStack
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
import io.github.lwb89dev.circolo.setteemezzo.SeatStatus
import io.github.lwb89dev.circolo.setteemezzo.SetteAction
import io.github.lwb89dev.circolo.setteemezzo.SetteEvent
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
import io.github.lwb89dev.circolo.setteemezzo.SetteValues
import io.github.lwb89dev.circolo.table.ActionRow
import io.github.lwb89dev.circolo.table.HUMAN_SEAT
import io.github.lwb89dev.circolo.table.PlayerHand
import io.github.lwb89dev.circolo.table.ScoreHeader
import io.github.lwb89dev.circolo.table.SeatLabel
import io.github.lwb89dev.circolo.table.StatusLine
import io.github.lwb89dev.circolo.table.SummaryDialog
import io.github.lwb89dev.circolo.table.SummaryRow
import io.github.lwb89dev.circolo.table.TableButton
import io.github.lwb89dev.circolo.table.TableFrame
import io.github.lwb89dev.circolo.table.TableOutlinedButton
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.TableUi
import io.github.lwb89dev.circolo.table.handStep
import io.github.lwb89dev.circolo.table.matchTitle
import io.github.lwb89dev.circolo.table.seatName
import io.github.lwb89dev.circolo.table.tappable
import io.github.lwb89dev.circolo.table.R as TableR

private typealias Ui = TableUi<SetteAction, SetteEvent, SetteObservation>

@Composable
fun SetteTableScreen(
    viewModel: SetteViewModel,
    theme: TableTheme,
    assistant: Boolean,
    onExit: () -> Unit,
    onRematch: (TableSetup) -> Unit,
) {
    val ui by viewModel.table.collectAsStateWithLifecycle()
    val deck = ui.setup?.deckId ?: "napoletane"

    TableFrame(
        theme = theme,
        ui = ui,
        deckId = deck,
        rulesTitle = stringResource(R.string.sette_rules_title),
        rules = { SetteRulesText() },
        onExit = onExit,
        onAbandon = { viewModel.abandon(onExit) },
    ) { menu, zoom ->
        val view = ui.view!!
        val players = view.config.players
        val drawn = ui.shown?.events?.filterIsInstance<SetteEvent.Drew>()?.singleOrNull()
        val ratio = deckStyle(deck).ratio

        /** Le carte visibili di un posto, con quella appena pescata ancora in arrivo. */
        fun cardsOf(seat: Int): List<Card?> {
            val hand = view.seats[seat]
            val open = ui.openHands?.get(seat)
            val extra = drawn?.takeIf { it.seat == seat }?.card
            val cards: List<Card?> = open?.toList() ?: (listOf(hand.hidden) + hand.open)
            return if (extra != null && extra !in cards) cards + extra else cards
        }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().testTag("sette-table")) {
            val landscape = maxWidth > maxHeight
            val handHeight = if (landscape) min(maxHeight * 0.40f, 220.dp) else min(maxHeight * 0.22f, (maxWidth / 3.6f) / ratio)
            val seatHeight = if (landscape) maxHeight * 0.16f else maxHeight * if (players > 3) 0.095f else 0.13f

            @Composable
            fun header() {
                ScoreHeader(
                    stringResource(R.string.sette_hand_line, minOf(view.handIndex + 1, view.config.hands), view.config.hands),
                    listOf(
                        stringResource(R.string.sette_points, view.scores[HUMAN_SEAT]),
                        stringResource(R.string.sette_banker_is, seatName(view.banker, players, partnership = false)),
                    ),
                    theme,
                    menu,
                    openCards = ui.setup?.openCards == true,
                )
            }

            @Composable
            fun opponents(modifier: Modifier) {
                val seats = (1 until players).toList()
                val perRow = if (seats.size <= 3) seats.size else (seats.size + 1) / 2
                Column(
                    modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    seats.chunked(perRow).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            row.forEach { seat ->
                                OpponentPanel(
                                    ui, view, seat, cardsOf(seat), deck, seatHeight, theme,
                                    Modifier.weight(1f).padding(horizontal = 4.dp), zoom,
                                )
                            }
                        }
                    }
                }
            }

            @Composable
            fun bottom() {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Il mazzo da cui il banco distribuisce.
                    DeckStack(deck, 40, seatHeight * 0.8f, stringResource(R.string.sette_deck), Modifier.padding(start = 16.dp, end = 8.dp))
                    Box(Modifier.weight(1f)) {
                        StatusLine(statusText(ui, view), theme, framed = ownStatus(view) != null)
                    }
                }
                val cards = cardsOf(HUMAN_SEAT).filterNotNull()
                val total = SetteValues.total(cards, view.config.matta)
                SeatLabel(
                    seatName(HUMAN_SEAT, players),
                    ui.myTurn,
                    theme,
                    listOfNotNull(
                        stringResource(R.string.sette_you_have, formatHalves(total)),
                        if (view.isBanker) stringResource(R.string.sette_banker_mark) else null,
                        ownStatus(view),
                    ).joinToString(" · "),
                    Modifier.motionAnchor(Spots.pile(HUMAN_SEAT)),
                )
                PlayerHand(
                    deck, cards, handHeight,
                    onTap = zoom,
                    onZoom = zoom,
                    modifier = Modifier.testTag("own-cards"),
                    perRow = 12,
                )
                ActionRow {
                    TableButton(
                        stringResource(R.string.sette_hit), theme, viewModel::hit,
                        Modifier.testTag("hit"), enabled = ui.myTurn,
                    )
                    TableButton(
                        stringResource(R.string.sette_stand), theme, viewModel::stand,
                        Modifier.testTag("stand"), enabled = ui.myTurn,
                    )
                    if (assistant || ui.setup?.openCards == true) {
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
                        opponents(Modifier.weight(1f))
                    }
                    Column(
                        Modifier.width(this@BoxWithConstraints.maxWidth * 0.46f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) { bottom() }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    header()
                    opponents(Modifier.weight(1f))
                    bottom()
                }
            }
        }
        val seven = ui.shown?.events?.filterIsInstance<SetteEvent.SevenAndHalf>()?.firstOrNull()
        Celebration(
            ui.shown.takeIf { seven != null },
            stringResource(if (seven?.reale == true) R.string.sette_cheer_reale else R.string.sette_cheer),
        )
    }

    val pause = ui.pause
    val view = ui.view
    if (pause != null && view != null && ui.shown == null) {
        val scored = pause.filterIsInstance<SetteEvent.HandScored>().single()
        val players = view.config.players
        val result = scored.result
        val rows = (0 until players).map { seat ->
            val delta = if (seat == result.banker) result.bankerPoints else result.punters.first { it.seat == seat }.points
            val cards = view.seats[seat].visible
            val total = formatHalves(SetteValues.total(cards, view.config.matta))
            val name = seatName(seat, players, partnership = false) +
                if (seat == result.banker) " (${stringResource(R.string.sette_banker_mark)})" else ""
            SummaryRow(
                name,
                listOf(total, if (delta > 0) "+$delta" else delta.toString(), scored.scores[seat].toString()),
                bold = seat == HUMAN_SEAT,
                // La prima colonna sono carte, non punti: appare così com'è. Il
                // punteggio parte da quello di prima della mano.
                from = listOf(total.toIntOrNull() ?: 0, 0, scored.scores[seat] - delta),
            )
        }
        val best = view.scores.filterIndexed { seat, _ -> seat != HUMAN_SEAT }.max()
        val note = if (result.nextBanker != result.banker) {
            stringResource(R.string.sette_bank_passes, seatName(result.nextBanker, players, partnership = false))
        } else {
            null
        }
        SummaryDialog(
            title = if (ui.finished) {
                val mine = view.scores[HUMAN_SEAT]
                matchTitle(if (mine > best) "win" else if (mine == best) "draw" else "loss")
            } else {
                stringResource(R.string.sette_hand_over)
            },
            columns = listOf(
                stringResource(R.string.sette_column_total),
                stringResource(R.string.sette_column_hand),
                stringResource(R.string.sette_column_score),
            ),
            rows = rows,
            finished = ui.finished,
            won = view.scores[HUMAN_SEAT] > best,
            onContinue = viewModel::proceed,
            onRematch = { ui.setup?.let(onRematch) },
            onLeave = onExit,
            note = note,
        )
    }
}

/** Un altro giocatore: nome, punti, carte e come è andata. */
@Composable
private fun OpponentPanel(
    ui: Ui,
    view: SetteObservation,
    seat: Int,
    cards: List<Card?>,
    deck: String,
    cardHeight: Dp,
    theme: TableTheme,
    modifier: Modifier,
    onZoom: (Card) -> Unit,
) {
    val players = view.config.players
    val name = seatName(seat, players, partnership = false)
    val hand = view.seats[seat]
    val active = ui.turn == seat || ui.thinking == seat
    val openTotal = SetteValues.total(cards.filterNotNull(), view.config.matta)
    val status = when {
        hand.status == SeatStatus.BUSTED -> stringResource(R.string.sette_busted)
        cards.none { it == null } && openTotal == SetteValues.TARGET -> stringResource(R.string.sette_seven_and_half)
        hand.status == SeatStatus.STOOD -> stringResource(R.string.sette_stood)
        else -> null
    }
    val shownTotal = if (cards.none { it == null }) {
        formatHalves(openTotal)
    } else {
        stringResource(R.string.sette_plus_hidden, formatHalves(openTotal))
    }
    val description = stringResource(R.string.sette_seat_description, name, shownTotal, view.scores[seat])
    Column(
        modifier
            .then(if (view.banker == seat) Modifier.border(1.dp, theme.accent, RoundedCornerShape(8.dp)) else Modifier)
            .motionAnchor(Spots.seat(seat))
            .padding(4.dp)
            .semantics { contentDescription = description }
            .testTag("seat-$seat"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SeatLabel(name, active, theme)
        Text(
            listOfNotNull(
                stringResource(R.string.sette_points, view.scores[seat]),
                if (view.banker == seat) stringResource(R.string.sette_banker_mark) else null,
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
        )
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp).height(cardHeight)) {
            val width = cardHeight * deckStyle(deck).ratio
            val step = handStep(cards.size, width, maxWidth, 2.dp)
            val total = if (cards.isEmpty()) 0.dp else width + step * (cards.size - 1)
            Box(Modifier.align(Alignment.Center).width(total).height(cardHeight)) {
                cards.forEachIndexed { index, card ->
                    key(card?.id ?: CardId(-1 - index)) {
                        val label = card?.let { cardName(it.face) }
                        PlayingCard(
                            deck,
                            card?.face,
                            Modifier.offset(x = step * index)
                                .cardSlot(
                                    card?.let { motionKey(it.id) } ?: backKey(seat, index),
                                    deck, card?.face, from = Spots.STOCK, tilt = card?.let { thrownTilt(it.id) * 0.4f } ?: 0f,
                                )
                                .height(cardHeight)
                                .then(if (card != null) Modifier.tappable({ onZoom(card) }, { onZoom(card) }) else Modifier)
                                .semantics { if (label != null) contentDescription = label },
                            describe = false,
                        )
                    }
                }
            }
        }
        Text(
            listOfNotNull(shownTotal, status).joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ownStatus(view: SetteObservation): String? = when {
    view.seats[HUMAN_SEAT].status == SeatStatus.BUSTED -> stringResource(R.string.sette_busted)
    view.total() == SetteValues.TARGET -> stringResource(R.string.sette_seven_and_half)
    else -> null
}

@Composable
private fun statusText(ui: Ui, view: SetteObservation): String {
    val players = view.config.players
    val events = ui.shown?.events.orEmpty()
    val busted = events.filterIsInstance<SetteEvent.Busted>().firstOrNull()
    val seven = events.filterIsInstance<SetteEvent.SevenAndHalf>().firstOrNull()
    val drew = events.filterIsInstance<SetteEvent.Drew>().firstOrNull()
    val stood = events.filterIsInstance<SetteEvent.Stood>().firstOrNull()
    val advice = ui.advice
    return when {
        busted != null -> stringResource(R.string.sette_someone_busted, seatName(busted.seat, players, false))
        seven != null -> stringResource(
            if (seven.reale) R.string.sette_someone_reale else R.string.sette_someone_seven,
            seatName(seven.seat, players, false),
        )
        drew?.seat == HUMAN_SEAT -> stringResource(R.string.sette_drew_you, cardName(drew.card.face))
        drew != null -> stringResource(R.string.sette_drew, seatName(drew.seat, players, false), cardName(drew.card.face))
        stood?.seat == HUMAN_SEAT -> stringResource(R.string.sette_you_stand)
        stood != null -> stringResource(R.string.sette_someone_stands, seatName(stood.seat, players, false))
        advice != null -> stringResource(
            TableR.string.table_advice_prefix,
            stringResource(
                if (advice is SetteAction.Hit) R.string.sette_advice_hit else R.string.sette_advice_stand,
                bustChance(view),
            ),
        )
        ui.thinking != null -> stringResource(TableR.string.table_thinking, seatName(ui.thinking!!, players, false))
        ui.myTurn -> stringResource(TableR.string.table_turn_yours)
        ui.turn == HUMAN_SEAT -> stringResource(TableR.string.table_turn_yours)
        ui.turn >= 0 -> stringResource(TableR.string.table_turn_other, seatName(ui.turn, players, false))
        else -> ""
    }
}
