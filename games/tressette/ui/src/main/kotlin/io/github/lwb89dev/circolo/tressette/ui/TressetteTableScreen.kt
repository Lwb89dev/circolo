package io.github.lwb89dev.circolo.tressette.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.design.Celebration
import io.github.lwb89dev.circolo.design.DeckStack
import io.github.lwb89dev.circolo.design.Spots
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.deckStyle
import io.github.lwb89dev.circolo.design.motionAnchor
import io.github.lwb89dev.circolo.design.rankName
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
import io.github.lwb89dev.circolo.table.TrickArea
import io.github.lwb89dev.circolo.table.matchTitle
import io.github.lwb89dev.circolo.table.mySeat
import io.github.lwb89dev.circolo.table.seatName
import io.github.lwb89dev.circolo.table.teamName
import io.github.lwb89dev.circolo.table.turnHighlight
import io.github.lwb89dev.circolo.tressette.Declaration
import io.github.lwb89dev.circolo.tressette.DeclarationKind
import io.github.lwb89dev.circolo.tressette.Signal
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteEvent
import io.github.lwb89dev.circolo.tressette.TressetteObservation
import io.github.lwb89dev.circolo.tressette.TressetteRules
import io.github.lwb89dev.circolo.tressette.TressetteViolations
import io.github.lwb89dev.circolo.table.R as TableR

private typealias Ui = TableUi<TressetteAction, TressetteEvent, TressetteObservation>

/** The widest an opponent's seat is lit: a phone's width, also on a tablet. */
private val SEAT_LIGHT = 420.dp

@Composable
fun TressetteTableScreen(
    viewModel: TressetteViewModel,
    theme: TableTheme,
    assistant: Boolean,
    onExit: () -> Unit,
    onRematch: (TableSetup) -> Unit,
) {
    val ui by viewModel.table.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val signal by viewModel.signal.collectAsStateWithLifecycle()
    val deck = ui.setup?.deckId ?: "napoletane"

    TableFrame(
        theme = theme,
        ui = ui,
        deckId = deck,
        rulesTitle = stringResource(R.string.tressette_rules_title),
        rules = { TressetteRulesText() },
        onExit = onExit,
        onAbandon = { viewModel.abandon(onExit) },
    ) { menu, zoom ->
        val view = ui.view!!
        val players = view.config.players
        val me = view.seat
        // The seat a number of places round the table: 1 on the right, 2 across, 3 on the left.
        fun after(places: Int) = (me + places) % players
        val played = ui.shown?.events?.filterIsInstance<TressetteEvent.Played>()?.singleOrNull()?.play
        val taken = ui.shown?.events?.filterIsInstance<TressetteEvent.TrickTaken>()?.singleOrNull()?.trick
        val trick = (taken?.plays ?: (view.current + listOfNotNull(played))).map { it.seat to it.card }
        val hand = sortedHand(if (played?.seat == me) view.hand - played.card else view.hand)
        val playable = if (ui.myTurn) TressetteRules.playable(view.hand, view.current).toSet() else emptySet()
        val chosen = view.hand.firstOrNull { it.id == selected }
        val signals = if (chosen != null && view.current.isEmpty()) {
            TressetteRules.signals(view.config, view.tricks, view.hand, chosen)
        } else {
            emptyList()
        }

        val ratio = deckStyle(deck).ratio
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().testTag("tressette-table")) {
            val landscape = maxWidth > maxHeight
            // Ten cards: two rows of five, smaller than in Briscola.
            val handHeight = if (landscape) {
                min(maxHeight * 0.32f, (maxWidth * 0.46f / 5.4f) / ratio)
            } else {
                min(maxHeight * 0.17f, (maxWidth / 5.4f) / ratio)
            }
            val seatHeight = if (landscape) maxHeight * 0.11f else maxHeight * 0.075f

            @Composable
            fun header() {
                ScoreHeader(
                    stringResource(
                        R.string.tressette_score_line,
                        teamName(0, players), view.totals[0], teamName(1, players), view.totals[1],
                    ),
                    listOf(
                        stringResource(R.string.tressette_target, view.config.targetScore),
                        if (players == 2) {
                            stringResource(R.string.tressette_stock, view.stockSize)
                        } else {
                            stringResource(R.string.tressette_trick_number, minOf(view.tricks.size + 1, 10))
                        },
                    ),
                    theme,
                    menu,
                    openCards = ui.setup?.openCards == true,
                )
            }

            @Composable
            fun top() {
                val seat = after(if (players == 2) 1 else 2)
                val name = seatName(seat, players)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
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
                            if (ui.openHands != null) seatHeight * 1.25f else seatHeight,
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
                    ui.openHands?.get(seat), seatHeight * 0.75f, theme, null, zoom,
                    seat = seat, roles = roles(view, seat),
                )
            }

            @Composable
            fun middle(modifier: Modifier) {
                Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (players == 4) {
                        side(after(3))
                    } else {
                        DeckStack(
                            deck, view.stockSize, seatHeight * 1.1f,
                            stringResource(R.string.tressette_stock, view.stockSize),
                            Modifier.padding(end = 6.dp),
                        )
                    }
                    TrickArea(
                        deck, trick, players, handHeight * 1.05f,
                        Modifier.weight(1f).fillMaxHeight().testTag("trick"),
                        winner = taken?.winner,
                        onZoom = zoom,
                    )
                    if (players == 4) side(after(1))
                }
            }

            @Composable
            fun bottom() {
                StatusLine(statusText(ui, view), theme, framed = ui.violation != null, mine = ui.myTurn)
                val mine = view.tricks.count { view.config.teamOf(it.winner) == view.team }
                SeatLabel(
                    seatName(me, players),
                    ui.myTurn,
                    theme,
                    stringResource(R.string.tressette_tricks_line, mine, view.tricks.size - mine),
                    Modifier.motionAnchor(Spots.pile(me)),
                    roles = roles(view, me),
                )
                PlayerHand(
                    deck, hand, handHeight,
                    onTap = viewModel::tap,
                    onZoom = zoom,
                    selected = setOfNotNull(selected),
                    suggested = setOfNotNull((ui.advice as? TressetteAction.Play)?.card),
                    dimmed = if (ui.myTurn) hand.filterNot { it in playable }.map(Card::id).toSet() else emptySet(),
                    perRow = 5,
                )
                if (signals.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("signals")) {
                        signals.forEach { option ->
                            FilterChip(
                                selected = signal == option,
                                onClick = { viewModel.toggleSignal(option) },
                                label = { Text(signalName(option)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    labelColor = theme.onTable,
                                    selectedContainerColor = theme.accent,
                                    selectedLabelColor = androidx.compose.ui.graphics.Color(0xFF25231F),
                                ),
                            )
                        }
                    }
                }
                ActionRow {
                    if (selected != null) {
                        TableOutlinedButton(stringResource(TableR.string.table_button_cancel), theme, viewModel::cancel)
                    }
                    TableButton(
                        stringResource(
                            if (selected == null) TableR.string.table_button_pick_card else TableR.string.table_button_play,
                        ),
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
                        top()
                        middle(Modifier.weight(1f))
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
                    top()
                    middle(Modifier.weight(1f))
                    bottom()
                }
            }
        }
        val napoletana = (ui.shown?.events ?: ui.events).takeIf { events ->
            events.filterIsInstance<TressetteEvent.Declared>()
                .any { event -> event.declarations.any { it.kind == DeclarationKind.NAPOLETANA } }
        }
        Celebration(napoletana, stringResource(R.string.tressette_cheer_napoletana))
    }

    val pause = ui.pause
    val view = ui.view
    if (pause != null && view != null && ui.shown == null) {
        val scored = pause.filterIsInstance<TressetteEvent.HandScored>().single()
        val players = view.config.players
        val result = scored.result
        SummaryDialog(
            title = if (ui.finished) {
                matchTitle(if (view.winner == view.team) "win" else "loss")
            } else {
                stringResource(R.string.tressette_hand_over)
            },
            columns = listOf(teamName(0, players), teamName(1, players)),
            rows = listOf(
                SummaryRow(
                    stringResource(R.string.tressette_cards_points),
                    result.points.indices.map { (result.points[it] - result.declared[it]).toString() },
                ),
                SummaryRow(stringResource(R.string.tressette_declared_points), result.declared.map(Int::toString)),
                SummaryRow(stringResource(R.string.tressette_hand_points), result.points.map(Int::toString)),
                SummaryRow(
                    stringResource(R.string.tressette_total), scored.totals.map(Int::toString), bold = true,
                    from = scored.totals.mapIndexed { team, total -> total - result.points[team] }, separated = true,
                ),
            ),
            finished = ui.finished,
            onContinue = viewModel::proceed,
            onRematch = { ui.setup?.let(onRematch) },
            onLeave = onExit,
            won = view.winner == view.team,
            note = stringResource(R.string.tressette_last_trick_note, teamName(result.lastTrickTeam, players)),
        )
    }
}

@Composable
private fun roles(view: TressetteObservation, seat: Int): List<SeatRole> = buildList {
    // With names on the seats, who plays with you has to be said.
    if (view.config.players == 4 && seat != view.seat && view.config.teamOf(seat) == view.team) add(SeatRole.PARTNER)
    if (view.dealer == seat) add(SeatRole.DEALER)
}

@Composable
private fun signalName(signal: Signal): String = stringResource(
    when (signal) {
        Signal.BUSSO -> R.string.tressette_signal_busso
        Signal.STRISCIO -> R.string.tressette_signal_striscio
        Signal.VOLO -> R.string.tressette_signal_volo
    },
)

@Composable
private fun declarationText(declaration: Declaration, players: Int): String {
    val who = seatName(declaration.seat, players)
    val what = when (declaration.kind) {
        DeclarationKind.NAPOLETANA -> stringResource(R.string.tressette_napoletana, suitName(declaration.suit!!))
        DeclarationKind.THREE_OF_A_KIND ->
            stringResource(R.string.tressette_three_of, rankName(declaration.rank!!).lowercase())
        DeclarationKind.FOUR_OF_A_KIND ->
            stringResource(R.string.tressette_four_of, rankName(declaration.rank!!).lowercase())
    }
    return if (declaration.seat == mySeat()) {
        stringResource(R.string.tressette_declares_you, what, declaration.points)
    } else {
        stringResource(R.string.tressette_declares, who, what, declaration.points)
    }
}

@Composable
private fun statusText(ui: Ui, view: TressetteObservation): String {
    val players = view.config.players
    val me = view.seat
    val events = ui.shown?.events ?: ui.events
    val declared = events.filterIsInstance<TressetteEvent.Declared>().flatMap { it.declarations }
    val drawn = events.filterIsInstance<TressetteEvent.Drawn>().flatMap { it.cards }
    val taken = ui.shown?.events?.filterIsInstance<TressetteEvent.TrickTaken>()?.singleOrNull()?.trick
    val played = ui.shown?.events?.filterIsInstance<TressetteEvent.Played>()?.singleOrNull()?.play
    val advice = (ui.advice as? TressetteAction.Play)?.let { action -> view.hand.firstOrNull { it.id == action.card } }
    val lead = view.current.firstOrNull()
    return when {
        ui.violation == TressetteViolations.MUST_FOLLOW -> stringResource(R.string.tressette_must_follow)
        ui.violation != null -> stringResource(R.string.tressette_not_allowed)
        declared.isNotEmpty() -> declared.map { declarationText(it, players) }.joinToString(" · ")
        played?.signal != null && played.seat == me -> stringResource(
            R.string.tressette_played_signal_you, cardName(played.card.face), signalName(played.signal!!),
        )
        played?.signal != null -> stringResource(
            R.string.tressette_played_signal,
            seatName(played.seat, players), cardName(played.card.face), signalName(played.signal!!),
        )
        drawn.isNotEmpty() && (ui.shown != null || ui.myTurn) -> drawn.map {
            if (it.seat == me) {
                stringResource(R.string.tressette_drew_you, cardName(it.card.face))
            } else {
                stringResource(R.string.tressette_drew, seatName(it.seat, players), cardName(it.card.face))
            }
        }.joinToString(" · ")
        taken?.winner == me -> stringResource(R.string.tressette_trick_taken_you)
        taken != null -> stringResource(R.string.tressette_trick_taken, seatName(taken.winner, players))
        played?.seat == me -> stringResource(R.string.tressette_played_you, cardName(played.card.face))
        played != null -> stringResource(R.string.tressette_played, seatName(played.seat, players), cardName(played.card.face))
        advice != null -> stringResource(
            TableR.string.table_advice_prefix,
            stringResource(R.string.tressette_advice_play, cardName(advice.face), reasonText(explain(view, advice))),
        )
        ui.thinking != null -> stringResource(TableR.string.table_thinking, seatName(ui.thinking!!, players))
        ui.myTurn && lead?.signal != null ->
            stringResource(R.string.tressette_your_turn_signal, seatName(lead.seat, players), signalName(lead.signal!!))
        ui.myTurn -> stringResource(TableR.string.table_turn_yours)
        ui.turn == me -> stringResource(TableR.string.table_turn_yours)
        ui.turn >= 0 -> stringResource(TableR.string.table_turn_other, seatName(ui.turn, players))
        else -> ""
    }
}

@Composable
private fun reasonText(reason: AdviceReason): String = stringResource(
    when (reason) {
        AdviceReason.FOLLOW_WIN -> R.string.tressette_advice_win
        AdviceReason.GIVE_PARTNER -> R.string.tressette_advice_partner
        AdviceReason.DISCARD_LOW -> R.string.tressette_advice_discard
        AdviceReason.LEAD_BOSS -> R.string.tressette_advice_boss
        AdviceReason.LEAD_LOW -> R.string.tressette_advice_lead
    },
)
