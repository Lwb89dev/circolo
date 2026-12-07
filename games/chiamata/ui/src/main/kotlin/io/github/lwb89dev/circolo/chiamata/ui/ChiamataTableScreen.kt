package io.github.lwb89dev.circolo.chiamata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.chiamata.ChiamataAction
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.chiamata.ChiamataEvent
import io.github.lwb89dev.circolo.chiamata.ChiamataObservation
import io.github.lwb89dev.circolo.chiamata.ChiamataPhase
import io.github.lwb89dev.circolo.chiamata.ChiamataRules
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.design.AdaptiveText
import io.github.lwb89dev.circolo.design.CardEmphasis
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
import io.github.lwb89dev.circolo.design.suitName
import io.github.lwb89dev.circolo.design.thrownTilt
import io.github.lwb89dev.circolo.table.ActionRow
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.NameTag
import io.github.lwb89dev.circolo.table.OpponentHand
import io.github.lwb89dev.circolo.table.PlayerHand
import io.github.lwb89dev.circolo.table.RoleBadge
import io.github.lwb89dev.circolo.table.RoleBadges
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
import io.github.lwb89dev.circolo.table.matchTitle
import io.github.lwb89dev.circolo.table.onAccent
import io.github.lwb89dev.circolo.table.seatName
import io.github.lwb89dev.circolo.table.tappable
import io.github.lwb89dev.circolo.table.turnHighlight
import io.github.lwb89dev.circolo.table.R as TableR

private typealias Ui = TableUi<ChiamataAction, ChiamataEvent, ChiamataObservation>

private const val PLAYERS = ChiamataConfig.PLAYERS

/** The widest an opponent's seat is lit: half a phone's width, also on a tablet. */
private val SEAT_LIGHT = 260.dp

@Composable
fun ChiamataTableScreen(
    viewModel: ChiamataViewModel,
    theme: TableTheme,
    assistant: Boolean,
    onExit: () -> Unit,
    onRematch: (TableSetup) -> Unit,
    handSort: ChiamataHandSort = ChiamataHandSort.BY_SUIT,
    onHandSort: (ChiamataHandSort) -> Unit = {},
) {
    val ui by viewModel.table.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val bid by viewModel.bid.collectAsStateWithLifecycle()
    var currentSort by rememberSaveable(handSort) { mutableStateOf(handSort) }
    val deck = ui.setup?.deckId ?: "napoletane"

    TableFrame(
        theme = theme,
        ui = ui,
        deckId = deck,
        rulesTitle = stringResource(R.string.chiamata_rules_title),
        rules = { ChiamataRulesText() },
        onExit = onExit,
        onAbandon = { viewModel.abandon(onExit) },
    ) { menu, zoom ->
        val view = ui.view!!
        val me = view.seat
        // The seat a number of places round the table: 1 on the right, then the two across, then the left.
        fun after(places: Int) = (me + places) % PLAYERS
        val names = (0 until PLAYERS).map { seatName(it, PLAYERS, partnership = false) }
        val shownEvents = ui.shown?.events.orEmpty()
        // While the move is shown you see the trick with the card just played.
        val shownPlay = shownEvents.filterIsInstance<ChiamataEvent.Played>().singleOrNull()?.play
        val taken = shownEvents.filterIsInstance<ChiamataEvent.TrickTaken>().singleOrNull()?.trick
        val trick = (taken?.plays ?: (view.current + listOfNotNull(shownPlay))).map { it.seat to it.card }
        val rawHand = if (shownPlay?.seat == me) view.hand - shownPlay.card else view.hand
        val hand = sortChiamataHand(rawHand, currentSort, view.trumpSuit)
        val biddingNow = ui.myTurn && view.phase == ChiamataPhase.BIDDING
        val callingNow = ui.myTurn && view.phase == ChiamataPhase.CALLING

        val ratio = deckStyle(deck).ratio
        val tablet = isTablet()
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().testTag("chiamata-table")) {
            val landscape = maxWidth > maxHeight
            val phone = !tablet
            val portraitPhone = phone && !landscape
            val splitHand = portraitPhone && maxHeight >= 580.dp &&
                LocalDensity.current.fontScale <= 1.25f && !(biddingNow && ui.openHands != null)
            val handHeight = when {
                landscape -> min(maxHeight * 0.40f, (maxWidth * 0.40f / 3.4f) / ratio)
                splitHand -> minOf(maxHeight * (if (maxHeight < 700.dp) 0.16f else 0.18f), maxWidth / (4.6f * ratio), 116.dp)
                phone -> min(maxHeight * 0.17f, maxWidth / (5f * ratio))
                else -> min(maxHeight * 0.20f, (maxWidth / 3.6f) / ratio)
            }
            val seatHeight = handHeight * if (landscape) 0.34f else 0.42f

            @Composable
            fun header() {
                val details = listOfNotNull(
                    stringResource(R.string.chiamata_hand_of, view.handIndex + 1, view.config.hands),
                    view.highBid?.let { stringResource(R.string.chiamata_bid_line, it) },
                )
                val trump = view.trumpSuit?.let { stringResource(R.string.chiamata_trump_line, suitName(it)) }
                val called = view.called?.let {
                    stringResource(R.string.chiamata_called_line, names[view.caller ?: 0], cardName(it.face))
                }
                ScoreHeader(
                    trump ?: stringResource(R.string.chiamata_name), details, theme, menu,
                    openCards = ui.setup?.openCards == true, below = called,
                )
            }

            @Composable
            fun opponent(seat: Int, modifier: Modifier = Modifier) {
                val active = ui.turn == seat || ui.thinking == seat
                Box(modifier, contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.widthIn(max = SEAT_LIGHT).fillMaxWidth().turnHighlight(active, theme).padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SeatLabel(
                            names[seat], active, theme,
                            modifier = Modifier.motionAnchor(Spots.pile(seat)), roles = roles(view, seat),
                        )
                        Text(seatDetail(view, seat), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        OpponentHand(
                            deck, names[seat], view.handSizes[seat], ui.openHands?.get(seat),
                            if (ui.openHands != null) seatHeight * 1.2f else seatHeight,
                            Modifier.fillMaxWidth().padding(top = 4.dp),
                            zoom,
                            seat = seat,
                        )
                    }
                }
            }

            @Composable
            fun phoneOpponent(seat: Int, modifier: Modifier = Modifier) {
                PhoneOpponentSeat(
                    deck = deck,
                    name = names[seat],
                    active = ui.turn == seat || ui.thinking == seat,
                    count = view.handSizes[seat],
                    open = ui.openHands?.get(seat),
                    detail = seatDetail(view, seat),
                    roles = roles(view, seat),
                    theme = theme,
                    seat = seat,
                    onZoom = zoom,
                    modifier = modifier,
                )
            }

            @Composable
            fun side(seat: Int) {
                SideSeat(
                    deck, names[seat], ui.turn == seat || ui.thinking == seat, view.handSizes[seat],
                    ui.openHands?.get(seat), seatHeight * 0.8f, theme, seatDetail(view, seat), zoom,
                    seat = seat, roles = roles(view, seat),
                )
            }

            @Composable
            fun middle(modifier: Modifier) {
                if (portraitPhone) {
                    val shape = RoundedCornerShape(24.dp)
                    Column(
                        modifier.fillMaxWidth().padding(top = 5.dp, bottom = 4.dp)
                            .border(1.dp, theme.onTable.copy(alpha = 0.16f), shape)
                            .background(Color.Black.copy(alpha = 0.10f), shape)
                            .padding(horizontal = 7.dp, vertical = 6.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            val sideWidth = (this@BoxWithConstraints.maxWidth - 30.dp) * 0.45f
                            phoneOpponent(after(4), Modifier.width(sideWidth))
                            phoneOpponent(after(1), Modifier.width(sideWidth))
                        }
                        TrickArea(
                            deck, trick, this@BoxWithConstraints.maxWidth / (4.2f * ratio),
                            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 7.dp).testTag("trick"),
                            winner = taken?.winner,
                            onZoom = zoom,
                        )
                    }
                } else if (phone) {
                    TrickArea(
                        deck, trick, handHeight * 0.90f,
                        modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("trick"),
                        winner = taken?.winner,
                        onZoom = zoom,
                    )
                } else {
                    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        side(after(4))
                        TrickArea(
                            deck, trick, handHeight * 0.85f,
                            Modifier.weight(1f).fillMaxHeight().testTag("trick"),
                            winner = taken?.winner,
                            onZoom = zoom,
                        )
                        side(after(1))
                    }
                }
            }

            @Composable
            fun opponents() {
                if (phone) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = if (portraitPhone) 7.dp else 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (portraitPhone) 18.dp else 8.dp),
                        ) {
                            phoneOpponent(after(3), Modifier.weight(1f))
                            phoneOpponent(after(2), Modifier.weight(1f))
                        }
                        if (!portraitPhone) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                phoneOpponent(after(4), Modifier.weight(1f))
                                phoneOpponent(after(1), Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth()) {
                        opponent(after(3), Modifier.weight(1f))
                        opponent(after(2), Modifier.weight(1f))
                    }
                }
            }

            @Composable
            fun bottom() {
                val showAdvice = (assistant || ui.setup?.openCards == true) && selected == null
                StatusLine(statusText(ui, view, names), theme, large = taken != null, mine = ui.myTurn)
                SeatLabel(
                    names[me], ui.myTurn, theme, seatDetail(view, me),
                    Modifier.motionAnchor(Spots.pile(me)), roles = roles(view, me),
                )
                PlayerHand(
                    deck, hand, handHeight,
                    onTap = viewModel::tap,
                    onZoom = zoom,
                    selected = setOfNotNull(selected),
                    suggested = setOfNotNull((ui.advice as? ChiamataAction.Play)?.card),
                    perRow = if (splitHand) 4 else 8,
                    throwing = Throwing(ui.myTurn && view.phase == ChiamataPhase.PLAYING, ui.busy, viewModel::throwCard),
                )
                HandSortBar(
                    selected = currentSort,
                    theme = theme,
                    onSelect = { mode ->
                        currentSort = mode
                        onHandSort(mode)
                    },
                )
                if (biddingNow) {
                    BidPanel(
                        view, theme, bid,
                        onChange = viewModel::setBid,
                        onBid = viewModel::placeBid,
                        onPass = viewModel::pass,
                        advice = ui.advice,
                        onAdvise = if (showAdvice) viewModel::advise else null,
                        canAdvise = ui.myTurn && !ui.advising,
                    )
                } else {
                    ActionRow {
                        if (selected != null) TableOutlinedButton(stringResource(TableR.string.table_button_cancel), theme, viewModel::cancel)
                        if (view.phase == ChiamataPhase.PLAYING) {
                            TableButton(
                                stringResource(if (selected == null) TableR.string.table_button_pick_card else TableR.string.table_button_play),
                                theme,
                                viewModel::confirm,
                                Modifier.testTag("confirm"),
                                enabled = ui.myTurn && selected != null,
                            )
                        }
                        if (showAdvice) {
                            TableOutlinedButton(
                                stringResource(TableR.string.table_button_advice), theme, viewModel::advise,
                                Modifier.testTag("advice"), enabled = ui.myTurn && !ui.advising,
                            )
                        }
                    }
                }
            }

            if (landscape) {
                Row(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        header()
                        opponents()
                        middle(Modifier.weight(1f))
                    }
                    Column(
                        Modifier.width(this@BoxWithConstraints.maxWidth * 0.40f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) { bottom() }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    header()
                    opponents()
                    middle(Modifier.weight(1f))
                    bottom()
                }
            }
        }

        if (callingNow) {
            CallDialog(
                view, deck, theme,
                hand = sortChiamataHand(view.hand, currentSort, view.trumpSuit),
                advice = (ui.advice as? ChiamataAction.Call)?.card,
                onCall = viewModel::call,
            )
        }
    }

    val pause = ui.pause
    val view = ui.view
    if (pause != null && view != null && ui.shown == null) {
        val scored = pause.filterIsInstance<ChiamataEvent.HandScored>().single()
        val result = scored.result
        val names = (0 until PLAYERS).map { seatName(it, PLAYERS, partnership = false) }
        val finished = ui.finished
        val me = view.seat
        val title = if (finished) {
            matchTitle(
                when {
                    view.winner == me -> "win"
                    view.scores[me] == view.scores.max() -> "draw"
                    else -> "loss"
                },
            )
        } else {
            stringResource(if (result.made) R.string.chiamata_hand_made else R.string.chiamata_hand_failed)
        }
        val rows = listOf(
            SummaryRow(stringResource(R.string.chiamata_row_hand), result.deltas.map(::signed)),
            SummaryRow(
                stringResource(R.string.chiamata_row_total), scored.scores.map(Int::toString), bold = true,
                from = scored.scores.mapIndexed { seat, total -> total - result.deltas[seat] },
            ),
        )
        val caller = names[result.caller]
        val card = cardName(result.called.face)
        val note = buildString {
            append(
                if (result.alone) {
                    stringResource(R.string.chiamata_summary_alone, caller, card, result.bid, result.points, result.multiplier)
                } else {
                    stringResource(
                        R.string.chiamata_summary_partner, caller, card, names[result.partner], result.bid, result.points,
                        result.multiplier,
                    )
                },
            )
            if (result.sweep) append(' ').append(stringResource(R.string.chiamata_summary_sweep))
        }
        SummaryDialog(
            title = title,
            columns = names,
            rows = rows,
            finished = finished,
            onContinue = viewModel::proceed,
            onRematch = { ui.setup?.let(onRematch) },
            onLeave = onExit,
            note = note,
            won = view.winner == me,
        )
    }
}

private fun signed(points: Int): String = if (points > 0) "+$points" else points.toString()

@Composable
private fun roles(view: ChiamataObservation, seat: Int): List<SeatRole> = buildList {
    if (view.dealer == seat) add(SeatRole.DEALER)
    // The partner is known to all once the called card is out, and to the partner from the deal.
    val shown = view.revealedPartner == seat && seat != view.caller
    if (shown || (seat == view.seat && view.isPartner)) add(SeatRole.PARTNER)
}

/** What is known of a seat besides its name: its bid or that it passed, whether it called, and its score. */
@Composable
private fun seatDetail(view: ChiamataObservation, seat: Int): String {
    val parts = ArrayList<String>(3)
    val bid = view.highBid
    when {
        view.phase == ChiamataPhase.BIDDING && view.passed[seat] -> parts.add(stringResource(R.string.chiamata_seat_passed))
        view.phase == ChiamataPhase.BIDDING && view.highBidder == seat && bid != null ->
            parts.add(stringResource(R.string.chiamata_seat_bid, bid))
        view.phase != ChiamataPhase.BIDDING && view.caller == seat && bid != null ->
            parts.add(stringResource(R.string.chiamata_seat_caller, bid))
    }
    val alone = view.caller == seat && (view.revealedPartner == seat || (seat == view.seat && view.isAlone))
    if (alone) parts.add(stringResource(R.string.chiamata_seat_alone))
    parts.add(signed(view.scores[seat]))
    return parts.joinToString(" · ")
}

/**
 * Keeps the seat name, role, bid and score alongside its cards in the compact layout.
 */
@Composable
private fun PhoneOpponentSeat(
    deck: String,
    name: String,
    active: Boolean,
    count: Int,
    open: List<Card>?,
    detail: String,
    roles: List<SeatRole>,
    theme: TableTheme,
    seat: Int,
    onZoom: (Card) -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(TableR.string.table_hand_count, name, count)
    val dealer = roles.filter { it == SeatRole.DEALER }
    val partner = SeatRole.PARTNER in roles
    Column(
        modifier
            .motionAnchor(Spots.pile(seat))
            .background(Color.Black.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
            .turnHighlight(active, theme, corner = 10.dp)
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .semantics { if (open == null) contentDescription = description }
            .testTag("seat-$seat"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NameTag(
                    name, active, theme,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelMedium,
                )
                RoleBadges(dealer, short = true)
            }
            if (open == null) {
                MiniHandBacks(deck, count, seat, cardHeight = 30.dp)
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (partner) RoleBadge(SeatRole.PARTNER)
            Text(
                detail,
                style = MaterialTheme.typography.labelSmall,
                color = theme.onTable.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (open != null) {
            OpponentHand(
                deck, name, count, open,
                cardHeight = 38.dp,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                onZoom = onZoom,
                seat = seat,
            )
        }
    }
}

/** Compact horizontal overlap of face-down cards for phone opponent tiles, keeping seat anchors intact. */
@Composable
private fun MiniHandBacks(deck: String, count: Int, seat: Int, cardHeight: Dp) {
    val width = cardHeight * deckStyle(deck).ratio
    val maxTotal = 46.dp
    val step = if (count <= 1) 0.dp else min(width * 0.45f, (maxTotal - width) / (count - 1))
    val total = if (count == 0) 0.dp else width + step * (count - 1)
    Box(
        Modifier
            .motionAnchor(Spots.seat(seat))
            .width(maxTotal)
            .height(cardHeight),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(Modifier.width(total).height(cardHeight)) {
            repeat(count) { index ->
                androidx.compose.runtime.key(CardId(-1 - index)) {
                    PlayingCard(
                        deck,
                        null,
                        Modifier
                            .offset(x = step * index)
                            .cardSlot(backKey(seat, index), deck, null, from = Spots.STOCK)
                            .height(cardHeight),
                        describe = false,
                    )
                }
            }
        }
    }
}

/**
 * The cards of the trick, each in front of whoever played it: two across the top (seats +3, +2) and three below
 * (left +4, own 0, right +1) so all five stay cleanly separated with no overlap.
 */
@Composable
private fun TrickArea(
    deck: String,
    plays: List<Pair<Int, Card>>,
    maxCardHeight: Dp,
    modifier: Modifier = Modifier,
    winner: Int? = null,
    onZoom: (Card) -> Unit = {},
) {
    val ratio = deckStyle(deck).ratio
    val seats = LocalTableSeats.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Three cards plus gaps across and two rows plus gaps vertically.
        val height = minOf(maxCardHeight, maxHeight / 2.28f, maxWidth / (3.45f * ratio))
        val width = height * ratio
        plays.forEach { (seat, card) ->
            androidx.compose.runtime.key(card.id) {
                val (dx, dy) = when (seats.placeOf(seat, PLAYERS)) {
                    0 -> 0.dp to height * 0.58f
                    1 -> width * 1.16f to height * 0.48f
                    2 -> width * 0.62f to -height * 0.56f
                    3 -> -width * 0.62f to -height * 0.56f
                    else -> -width * 1.16f to height * 0.48f
                }
                val name = stringResource(TableR.string.table_played_by, cardName(card.face), seatName(seat, PLAYERS, partnership = false))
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

@Composable
private fun statusText(ui: Ui, view: ChiamataObservation, names: List<String>): String {
    val me = view.seat
    val events = ui.shown?.events.orEmpty()
    val taken = events.filterIsInstance<ChiamataEvent.TrickTaken>().singleOrNull()?.trick
    val played = events.filterIsInstance<ChiamataEvent.Played>().singleOrNull()?.play
    val revealed = events.filterIsInstance<ChiamataEvent.PartnerRevealed>().singleOrNull()
    val called = events.filterIsInstance<ChiamataEvent.Called>().singleOrNull()
    val won = events.filterIsInstance<ChiamataEvent.AuctionWon>().singleOrNull()
    val bade = events.filterIsInstance<ChiamataEvent.Bade>().singleOrNull()
    val passed = events.filterIsInstance<ChiamataEvent.Passed>().singleOrNull()
    val advice = ui.advice?.let { adviceText(it, view) }
    return when {
        revealed != null && revealed.seat == view.caller ->
            stringResource(R.string.chiamata_alone_revealed, names[revealed.seat])
        revealed != null -> stringResource(R.string.chiamata_partner_revealed, names[revealed.seat])
        taken?.winner == me -> stringResource(R.string.chiamata_trick_taken_you, taken.points)
        taken != null -> stringResource(R.string.chiamata_trick_taken, names[taken.winner], taken.points)
        called?.caller == me -> stringResource(R.string.chiamata_called_you, cardName(called.card.face))
        called != null -> stringResource(R.string.chiamata_called, names[called.caller], cardName(called.card.face))
        won?.caller == me -> stringResource(R.string.chiamata_auction_won_you, won.bid)
        won != null -> stringResource(R.string.chiamata_auction_won, names[won.caller], won.bid)
        bade?.seat == me -> stringResource(R.string.chiamata_bade_you, bade.points)
        bade != null -> stringResource(R.string.chiamata_bade, names[bade.seat], bade.points)
        passed?.seat == me -> stringResource(R.string.chiamata_pass_you)
        passed != null -> stringResource(R.string.chiamata_pass_other, names[passed.seat])
        played?.seat == me -> stringResource(R.string.chiamata_played_you, cardName(played.card.face))
        played != null -> stringResource(R.string.chiamata_played, names[played.seat], cardName(played.card.face))
        advice != null -> stringResource(TableR.string.table_advice_prefix, advice)
        ui.thinking != null -> stringResource(TableR.string.table_thinking, names[ui.thinking!!])
        ui.myTurn && view.mustBid -> stringResource(R.string.chiamata_must_bid)
        ui.myTurn -> stringResource(TableR.string.table_turn_yours)
        ui.turn == me -> stringResource(TableR.string.table_turn_yours)
        ui.turn >= 0 -> stringResource(TableR.string.table_turn_other, names[ui.turn])
        else -> ""
    }
}

@Composable
private fun adviceText(action: ChiamataAction, view: ChiamataObservation): String? = when (action) {
    is ChiamataAction.Bid -> stringResource(R.string.chiamata_advice_bid, action.points)
    is ChiamataAction.Pass -> stringResource(R.string.chiamata_advice_pass)
    is ChiamataAction.Call ->
        ChiamataRules.deck(view.config).firstOrNull { it.id == action.card }
            ?.let { stringResource(R.string.chiamata_advice_call, cardName(it.face)) }
    is ChiamataAction.Play ->
        view.hand.firstOrNull { it.id == action.card }?.let { stringResource(R.string.chiamata_advice_play, cardName(it.face)) }
    else -> null
}

/** The auction: choose how many points to take on and bid, or leave it. */
@Composable
private fun BidPanel(
    view: ChiamataObservation,
    theme: TableTheme,
    chosen: Int,
    onChange: (Int) -> Unit,
    onBid: () -> Unit,
    onPass: () -> Unit,
    advice: ChiamataAction?,
    onAdvise: (() -> Unit)? = null,
    canAdvise: Boolean = false,
) {
    val lowest = view.lowestBid
    val points = chosen.coerceIn(lowest, ChiamataConfig.MAX_BID)
    Column(Modifier.fillMaxWidth().testTag("bid-panel"), horizontalAlignment = Alignment.CenterHorizontally) {
        if (lowest < ChiamataConfig.MAX_BID) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TableOutlinedButton(
                    "−", theme, { onChange(points - 1) }, Modifier.testTag("bid-less"), enabled = points > lowest,
                )
                Slider(
                    value = points.toFloat(),
                    onValueChange = { onChange(it.roundToInt()) },
                    valueRange = lowest.toFloat()..ChiamataConfig.MAX_BID.toFloat(),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp).testTag("bid-slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = theme.accent,
                        activeTrackColor = theme.accent,
                        inactiveTrackColor = theme.onTable.copy(alpha = 0.25f),
                    ),
                )
                TableOutlinedButton(
                    "+", theme, { onChange(points + 1) }, Modifier.testTag("bid-more"), enabled = points < ChiamataConfig.MAX_BID,
                )
            }
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            TableButton(stringResource(R.string.chiamata_bid_button, points), theme, onBid, Modifier.testTag("bid"))
            TableOutlinedButton(
                stringResource(R.string.chiamata_pass_button), theme, onPass, Modifier.testTag("pass"),
                enabled = !view.mustBid,
            )
            if (onAdvise != null) {
                TableOutlinedButton(
                    stringResource(TableR.string.table_button_advice), theme, onAdvise,
                    Modifier.testTag("advice"), enabled = canAdvise,
                )
            }
        }
    }
    // The adviser's bid becomes the one being set.
    LaunchedEffect(advice) { if (advice is ChiamataAction.Bid) onChange(advice.points) }
}

/** Compact segmented bar letting the player switch hand ordering live at the table. */
@Composable
private fun HandSortBar(
    selected: ChiamataHandSort,
    theme: TableTheme,
    onSelect: (ChiamataHandSort) -> Unit,
) {
    val barShape = RoundedCornerShape(50)
    Row(
        Modifier
            .padding(top = 4.dp)
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .selectableGroup()
            .background(Color.Black.copy(alpha = 0.18f), barShape)
            .border(1.dp, theme.onTable.copy(alpha = 0.22f), barShape)
            .padding(2.dp)
            .testTag("hand-sort-bar"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChiamataHandSort.entries.forEach { mode ->
            val active = mode == selected
            val label = stringResource(
                when (mode) {
                    ChiamataHandSort.BY_SUIT -> R.string.chiamata_sort_suit
                    ChiamataHandSort.BY_POINTS -> R.string.chiamata_sort_points
                    ChiamataHandSort.AS_DEALT -> R.string.chiamata_sort_dealt
                },
            )
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 32.dp)
                    .clip(barShape)
                    .background(if (active) theme.accent else Color.Transparent)
                    .selectable(active, role = Role.RadioButton) { onSelect(mode) }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("sort-${mode.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                AdaptiveText(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (active) theme.onAccent else theme.onTable.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The call, after winning the auction: its suit will be trumps and whoever holds it is the partner. One's own card
 * is allowed, and means playing alone.
 */
@Composable
private fun CallDialog(
    view: ChiamataObservation,
    deck: String,
    theme: TableTheme,
    hand: List<Card>,
    advice: CardId?,
    onCall: (CardId) -> Unit,
) {
    val cards = ChiamataRules.deck(view.config)
    val bySuit = Suit.entries.filter { suit -> cards.any { it.suit == suit } }
    val advised = advice?.let { id -> cards.firstOrNull { it.id == id } }
    val fullest = bySuit.maxBy { suit -> view.hand.count { it.suit == suit } }
    var suitIndex by rememberSaveable { mutableIntStateOf(bySuit.indexOf(advised?.suit ?: fullest)) }
    var chosen by rememberSaveable { mutableIntStateOf(-1) }
    val suit = bySuit[suitIndex.coerceIn(0, bySuit.lastIndex)]
    val choice = cards.firstOrNull { it.id.value == chosen }
    val own = choice != null && view.hand.any { it.id == choice.id }
    val ratio = deckStyle(deck).ratio

    AlertDialog(
        onDismissRequest = {},
        modifier = Modifier.testTag("call-dialog"),
        title = { Text(stringResource(R.string.chiamata_call_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.chiamata_call_prompt), style = MaterialTheme.typography.bodyMedium)
                // One's own cards, to choose with them in sight.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val width = min(maxWidth / 8.5f, 44.dp)
                    Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        hand.forEach { card ->
                            PlayingCard(deck, card.face, Modifier.height(width / ratio), thumbnail = true, describe = false)
                        }
                    }
                }
                bySuit.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { s ->
                            FilterChip(
                                selected = s == suit,
                                onClick = { suitIndex = bySuit.indexOf(s); chosen = -1 },
                                label = { AdaptiveText(suitName(s), maxLines = 1) },
                                modifier = Modifier.weight(1f).testTag("call-suit-${s.name.lowercase()}"),
                            )
                        }
                    }
                }
                val ranked = cards.filter { it.suit == suit }.sortedByDescending(BriscolaValues::strength)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val width = (maxWidth - 4.dp * 4) / 5
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ranked.chunked(5).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                row.forEach { card ->
                                    PlayingCard(
                                        deck, card.face,
                                        Modifier.width(width).clickable { chosen = card.id.value }.testTag("call-${card.face.key}"),
                                        emphasis = when {
                                            card.id.value == chosen -> CardEmphasis.SELECTED
                                            card.id == advice -> CardEmphasis.HIGHLIGHTED
                                            view.hand.any { it.id == card.id } -> CardEmphasis.DIMMED
                                            else -> CardEmphasis.NONE
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                if (own) Text(stringResource(R.string.chiamata_call_own_hint), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TableButton(
                if (choice == null) stringResource(R.string.chiamata_call_pick) else stringResource(R.string.chiamata_call_button, cardName(choice.face)),
                theme,
                { choice?.let { onCall(it.id) } },
                Modifier.testTag("call"),
                enabled = choice != null,
            )
        },
    )
}
