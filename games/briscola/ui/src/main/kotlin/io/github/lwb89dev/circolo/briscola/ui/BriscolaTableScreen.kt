package io.github.lwb89dev.circolo.briscola.ui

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaEvent
import io.github.lwb89dev.circolo.briscola.BriscolaObservation
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.Spots
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.cardSlot
import io.github.lwb89dev.circolo.design.deckStyle
import io.github.lwb89dev.circolo.design.motionAnchor
import io.github.lwb89dev.circolo.design.motionKey
import io.github.lwb89dev.circolo.design.suitName
import io.github.lwb89dev.circolo.table.ActionRow
import io.github.lwb89dev.circolo.table.OpponentHand
import io.github.lwb89dev.circolo.table.PlayerHand
import io.github.lwb89dev.circolo.table.ScoreHeader
import io.github.lwb89dev.circolo.table.SeatLabel
import io.github.lwb89dev.circolo.table.SeatRole
import io.github.lwb89dev.circolo.table.SideSeat
import io.github.lwb89dev.circolo.table.StatusLine
import io.github.lwb89dev.circolo.table.SummaryDialog
import io.github.lwb89dev.circolo.table.SummaryRow
import io.github.lwb89dev.circolo.table.TableButton
import io.github.lwb89dev.circolo.table.TableFrame
import io.github.lwb89dev.circolo.table.TableOutlinedButton
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.TableUi
import io.github.lwb89dev.circolo.table.Throwing
import io.github.lwb89dev.circolo.table.TrickArea
import io.github.lwb89dev.circolo.table.matchTitle
import io.github.lwb89dev.circolo.table.seatName
import io.github.lwb89dev.circolo.table.tappable
import io.github.lwb89dev.circolo.table.teamName
import io.github.lwb89dev.circolo.table.turnHighlight
import io.github.lwb89dev.circolo.table.R as TableR

private typealias Ui = TableUi<BriscolaAction, BriscolaEvent, BriscolaObservation>

/** The widest an opponent's seat is lit: a phone's width, also on a tablet. */
private val SEAT_LIGHT = 420.dp

@Composable
fun BriscolaTableScreen(
    viewModel: BriscolaViewModel,
    theme: TableTheme,
    assistant: Boolean,
    onExit: () -> Unit,
    onRematch: (TableSetup) -> Unit,
) {
    val ui by viewModel.table.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val deck = ui.setup?.deckId ?: "napoletane"

    TableFrame(
        theme = theme,
        ui = ui,
        deckId = deck,
        rulesTitle = stringResource(R.string.briscola_rules_title),
        rules = { BriscolaRulesText() },
        onExit = onExit,
        onAbandon = { viewModel.abandon(onExit) },
    ) { menu, zoom ->
        val view = ui.view!!
        val players = view.config.players
        val me = view.seat
        // The seat a number of places round the table: 1 on the right, 2 across, 3 on the left.
        fun after(places: Int) = (me + places) % players
        // While the move is shown you see the trick with the card just played.
        val shownPlay = ui.shown?.events?.filterIsInstance<BriscolaEvent.Played>()?.singleOrNull()?.play
        val taken = ui.shown?.events?.filterIsInstance<BriscolaEvent.TrickTaken>()?.singleOrNull()?.trick
        val trick = (taken?.plays ?: (view.current + listOfNotNull(shownPlay))).map { it.seat to it.card }
        val hand = if (shownPlay?.seat == me) view.hand - shownPlay.card else view.hand

        val ratio = deckStyle(deck).ratio
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().testTag("briscola-table")) {
            val landscape = maxWidth > maxHeight
            val handHeight = if (landscape) {
                min(maxHeight * 0.46f, (maxWidth * 0.40f / 3.4f) / ratio)
            } else {
                min(maxHeight * 0.22f, (maxWidth / 3.6f) / ratio)
            }
            val seatHeight = handHeight * if (landscape) 0.32f else 0.45f

            @Composable
            fun header() {
                val long = view.config.handsToWin > 1
                val details = listOfNotNull(
                    stringResource(R.string.briscola_stock_count, view.stockSize),
                    if (long) stringResource(R.string.briscola_best_of, view.config.handsToWin * 2 - 1) else null,
                )
                // Before the deal there is no trump yet.
                val trump = view.trump?.suit?.let { stringResource(R.string.briscola_trump_line, suitName(it)) }
                val line = if (long) {
                    stringResource(
                        R.string.briscola_hands_line,
                        teamName(0, players), view.handsWon[0], teamName(1, players), view.handsWon[1],
                    )
                } else {
                    trump ?: stringResource(R.string.briscola_name)
                }
                ScoreHeader(line, details, theme, menu, openCards = ui.setup?.openCards == true, below = trump.takeIf { long })
            }

            @Composable
            fun opponent(seat: Int, modifier: Modifier = Modifier) {
                val name = seatName(seat, players)
                Box(modifier, contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.widthIn(max = SEAT_LIGHT).fillMaxWidth()
                            .turnHighlight(ui.turn == seat || ui.thinking == seat, theme).padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SeatLabel(
                            name, ui.turn == seat || ui.thinking == seat, theme,
                            modifier = Modifier.motionAnchor(Spots.pile(seat)), roles = roles(view, seat),
                        )
                        OpponentHand(
                            deck, name, view.handSizes[seat], ui.openHands?.get(seat),
                            if (ui.openHands != null) seatHeight * 1.2f else seatHeight,
                            Modifier.fillMaxWidth().padding(top = 4.dp),
                            zoom,
                            seat = seat,
                        )
                    }
                }
            }

            @Composable
            fun side(seat: Int) {
                SideSeat(
                    deck, seatName(seat, players), ui.turn == seat || ui.thinking == seat, view.handSizes[seat],
                    ui.openHands?.get(seat), seatHeight * 0.8f, theme, null, zoom,
                    seat = seat, roles = roles(view, seat),
                )
            }

            @Composable
            fun middle(modifier: Modifier) {
                Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (players == 4) side(after(3)) else Stock(view, deck, handHeight * 0.55f, zoom)
                    TrickArea(
                        deck, trick, players, handHeight * 0.8f,
                        Modifier.weight(1f).fillMaxHeight().testTag("trick"),
                        winner = taken?.winner,
                        onZoom = zoom,
                    )
                    if (players == 4) side(after(1))
                }
            }

            @Composable
            fun bottom() {
                // With four players the deck sits above the hand, to leave the sides to the players.
                if (players == 4 && !landscape) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Stock(view, deck, handHeight * 0.4f, zoom)
                        Box(Modifier.weight(1f)) { StatusLine(statusText(ui, view), theme, large = taken != null, mine = ui.myTurn) }
                    }
                } else {
                    StatusLine(statusText(ui, view), theme, large = taken != null, mine = ui.myTurn)
                }
                val mine = view.tricks.filter { view.config.teamOf(it.winner) == view.team }.sumOf { it.plays.size }
                val others = view.tricks.sumOf { it.plays.size } - mine
                SeatLabel(
                    seatName(me, players),
                    ui.myTurn,
                    theme,
                    stringResource(R.string.briscola_taken_line, mine, others),
                    Modifier.motionAnchor(Spots.pile(me)),
                    roles = roles(view, me),
                )
                PlayerHand(
                    deck, hand, handHeight,
                    onTap = viewModel::tap,
                    onZoom = zoom,
                    selected = setOfNotNull(selected),
                    suggested = setOfNotNull((ui.advice as? BriscolaAction.Play)?.card),
                    throwing = Throwing(ui.myTurn, ui.busy, viewModel::throwCard),
                )
                ActionRow {
                    if (selected != null) TableOutlinedButton(stringResource(TableR.string.table_button_cancel), theme, viewModel::cancel)
                    TableButton(
                        stringResource(if (selected == null) TableR.string.table_button_pick_card else TableR.string.table_button_play),
                        theme,
                        viewModel::confirm,
                        Modifier.testTag("confirm"),
                        enabled = ui.myTurn && selected != null,
                    )
                    if ((assistant || ui.setup?.openCards == true) && selected == null) {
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
                        opponent(after(if (players == 2) 1 else 2), Modifier.fillMaxWidth())
                        middle(Modifier.weight(1f))
                    }
                    Column(
                        Modifier.width(this@BoxWithConstraints.maxWidth * 0.40f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (players == 4) Stock(view, deck, handHeight * 0.4f, zoom)
                        bottom()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    header()
                    opponent(after(if (players == 2) 1 else 2), Modifier.fillMaxWidth())
                    middle(Modifier.weight(1f))
                    bottom()
                }
            }
        }
    }

    val pause = ui.pause
    val view = ui.view
    if (pause != null && view != null && ui.shown == null) {
        val scored = pause.filterIsInstance<BriscolaEvent.HandScored>().single()
        val team = view.team
        val players = view.config.players
        val finished = ui.finished
        val title = if (finished) {
            matchTitle(
                when (view.winner) {
                    null -> "draw"
                    team -> "win"
                    else -> "loss"
                },
            )
        } else {
            stringResource(
                when (scored.result.winner) {
                    null -> R.string.briscola_hand_drawn
                    team -> R.string.briscola_hand_won
                    else -> R.string.briscola_hand_lost
                },
            )
        }
        val rows = buildList {
            add(SummaryRow(stringResource(R.string.briscola_points), scored.result.points.map(Int::toString), bold = view.config.handsToWin == 1))
            if (view.config.handsToWin > 1) {
                add(
                    SummaryRow(
                        stringResource(R.string.briscola_hands_won), scored.handsWon.map(Int::toString), bold = true,
                        from = scored.handsWon.mapIndexed { team, wins -> wins - if (scored.result.winner == team) 1 else 0 },
                    ),
                )
            }
        }
        SummaryDialog(
            title = title,
            columns = listOf(teamName(0, players), teamName(1, players)),
            rows = rows,
            finished = finished,
            onContinue = viewModel::proceed,
            onRematch = { ui.setup?.let(onRematch) },
            onLeave = onExit,
            note = stringResource(R.string.briscola_total_points_note),
            won = view.winner == team,
        )
    }
}

@Composable
private fun roles(view: BriscolaObservation, seat: Int): List<SeatRole> = buildList {
    // With names on the seats, who plays with you has to be said.
    if (view.config.players == 4 && seat != view.seat && view.config.teamOf(seat) == view.team) add(SeatRole.PARTNER)
    if (view.dealer == seat) add(SeatRole.DEALER)
}

/** The deck with the face-up trump sticking out sideways. */
@Composable
private fun Stock(view: BriscolaObservation, deck: String, height: Dp, onZoom: (Card) -> Unit) {
    val trump = view.trump ?: return
    val width = height * deckStyle(deck).ratio
    val trumpName = cardName(trump.face)
    val description = if (view.stockSize > 0) {
        stringResource(R.string.briscola_stock_description, view.stockSize, trumpName)
    } else {
        stringResource(R.string.briscola_trump_taken_description, trumpName)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
        Box(
            Modifier.width(height + 4.dp).height(height)
                .motionAnchor(Spots.STOCK)
                .semantics { contentDescription = description }
                .testTag("stock"),
        ) {
            if (view.stockSize > 0) {
                PlayingCard(
                    deck, trump.face,
                    // The trump drawn last flies from here into the hand.
                    Modifier.offset(x = width * 0.55f).cardSlot(motionKey(trump.id), deck, trump.face, tilt = 90f).height(height)
                        .tappable(onClick = {}, onLongClick = { onZoom(trump) }),
                    describe = false,
                )
                if (view.stockSize > 1) PlayingCard(deck, null, Modifier.height(height), describe = false)
            } else {
                // The trump has been drawn: its suit is remembered.
                PlayingCard(
                    deck, trump.face,
                    Modifier.align(Alignment.Center).height(height * 0.7f)
                        .tappable(onClick = {}, onLongClick = { onZoom(trump) }),
                    emphasis = io.github.lwb89dev.circolo.design.CardEmphasis.DIMMED,
                    describe = false,
                )
            }
        }
        Text(
            suitName(trump.suit!!),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun statusText(ui: Ui, view: BriscolaObservation): String {
    val players = view.config.players
    val me = view.seat
    val shown = ui.shown
    val taken = shown?.events?.filterIsInstance<BriscolaEvent.TrickTaken>()?.singleOrNull()?.trick
    val played = shown?.events?.filterIsInstance<BriscolaEvent.Played>()?.singleOrNull()?.play
    val trumpTaker = ui.events.filterIsInstance<BriscolaEvent.Drawn>().firstOrNull()?.trumpTakenBy
    val advice = (ui.advice as? BriscolaAction.Play)?.let { action -> view.hand.firstOrNull { it.id == action.card } }
    return when {
        taken?.winner == me -> stringResource(R.string.briscola_trick_taken_you, taken.points)
        taken != null -> stringResource(R.string.briscola_trick_taken, seatName(taken.winner, players), taken.points)
        played?.seat == me -> stringResource(R.string.briscola_played_you, cardName(played.card.face))
        played != null -> stringResource(R.string.briscola_played, seatName(played.seat, players), cardName(played.card.face))
        advice != null -> stringResource(
            TableR.string.table_advice_prefix,
            stringResource(R.string.briscola_advice_play, cardName(advice.face), adviceReasonText(explain(view, advice))),
        )
        ui.thinking != null -> stringResource(TableR.string.table_thinking, seatName(ui.thinking!!, players))
        ui.myTurn && trumpTaker == me -> stringResource(R.string.briscola_trump_drawn_you)
        ui.myTurn && trumpTaker != null -> stringResource(R.string.briscola_trump_drawn, seatName(trumpTaker, players))
        ui.myTurn -> stringResource(TableR.string.table_turn_yours)
        ui.turn == me -> stringResource(TableR.string.table_turn_yours)
        ui.turn >= 0 -> stringResource(TableR.string.table_turn_other, seatName(ui.turn, players))
        else -> ""
    }
}

@Composable
private fun adviceReasonText(reason: AdviceReason): String = stringResource(
    when (reason) {
        AdviceReason.TAKES_POINTS -> R.string.briscola_advice_takes_points
        AdviceReason.TAKES_CHEAPLY -> R.string.briscola_advice_takes_cheaply
        AdviceReason.TRUMP_FOR_POINTS -> R.string.briscola_advice_trump
        AdviceReason.FEEDS_PARTNER -> R.string.briscola_advice_partner
        AdviceReason.DISCARDS_LOW -> R.string.briscola_advice_discard
        AdviceReason.LEADS_LOW -> R.string.briscola_advice_lead_low
        AdviceReason.LEADS_SAFE_HIGH -> R.string.briscola_advice_lead_high
        AdviceReason.KEEPS_TRUMPS -> R.string.briscola_advice_keep_trumps
    },
)
