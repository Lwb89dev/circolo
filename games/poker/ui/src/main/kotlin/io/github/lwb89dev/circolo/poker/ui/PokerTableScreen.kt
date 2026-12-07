package io.github.lwb89dev.circolo.poker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.design.AdaptiveText
import io.github.lwb89dev.circolo.design.CardBackStyle
import io.github.lwb89dev.circolo.design.Celebration
import io.github.lwb89dev.circolo.design.Chip
import io.github.lwb89dev.circolo.design.ChipToss
import io.github.lwb89dev.circolo.design.Cue
import io.github.lwb89dev.circolo.design.DeckStack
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
import io.github.lwb89dev.circolo.poker.HandCategory
import io.github.lwb89dev.circolo.poker.ItalianEvaluator
import io.github.lwb89dev.circolo.poker.MoveKind
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerEvent
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.Street
import io.github.lwb89dev.circolo.poker.TexasEvaluator
import io.github.lwb89dev.circolo.poker.encode
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.NameTag
import io.github.lwb89dev.circolo.table.PlayerHand
import io.github.lwb89dev.circolo.table.RoleBadges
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

private typealias Ui = TableUi<PokerAction, PokerEvent, PokerObservation>

@Composable
fun PokerTableScreen(
    viewModel: PokerViewModel,
    theme: TableTheme,
    assistant: Boolean,
    onExit: () -> Unit,
    onRematch: (TableSetup) -> Unit,
) {
    val ui by viewModel.table.collectAsStateWithLifecycle()
    val discards by viewModel.discards.collectAsStateWithLifecycle()
    val amount by viewModel.amount.collectAsStateWithLifecycle()
    val deck = ui.setup?.deckId ?: "francesi"
    val italian = viewModel.pokerGame == ItalianGame

    TableFrame(
        theme = theme,
        ui = ui,
        deckId = deck,
        rulesTitle = stringResource(if (italian) R.string.poker_italian_rules_title else R.string.poker_texas_rules_title),
        rules = { if (italian) ItalianPokerRulesText() else TexasRulesText() },
        onExit = onExit,
        onAbandon = { viewModel.abandon(onExit) },
        cardBack = CardBackStyle.POKER,
    ) { menu, zoom ->
        val view = ui.view!!
        // Places round the table counted from one's own: 1 is the first to the left.
        fun after(places: Int) = (view.seat + places) % view.config.players
        val players = view.config.players
        val result = view.lastHand
        val revealed = result?.shown.orEmpty()

        Chips(ui, view)

        val tablet = isTablet()
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().testTag("poker-table")) {
            val landscape = maxWidth > maxHeight
            // Tablets and unfolded phones: bigger cards, and the table gets the whole width.
            val large = tablet
            val ratio = deckStyle(deck).ratio
            // A full table on a small phone: one line per seat and shorter controls.
            val compact = !large && players > 4 && if (landscape) maxWidth < 760.dp else maxHeight < 700.dp
            val tall = large && !landscape
            val handHeight = when {
                // Five cards side by side must fit the width of the controls with some air.
                tall -> min(min(maxHeight * 0.18f, 200.dp), (min(maxWidth, CONTROLS_WIDTH) / 5.6f) / ratio)
                landscape -> min(maxHeight * if (compact) 0.22f else 0.3f, 130.dp)
                else -> min(maxHeight * 0.14f, (maxWidth / 6f) / ratio)
            }
            val boardHeight = when {
                tall -> min(maxHeight * 0.15f, (maxWidth / 8f) / ratio)
                landscape -> maxHeight * if (compact) 0.17f else 0.2f
                else -> min(maxHeight * 0.11f, (maxWidth / 6.2f) / ratio)
            }
            // With many seats on a small screen their cards shrink.
            val seatCard = when {
                compact -> min(boardHeight * 0.55f, 30.dp)
                players > 4 && !large -> boardHeight * 0.5f
                else -> boardHeight * 0.62f
            }
            // Seats go around the table only if the community cards fit between the two side columns, and there is
            // height for two seats on a side above the controls: otherwise the controls go to the right.
            val around = large && maxHeight >= RING_HEIGHT && maxWidth >= boardHeight * ratio * 6.4f + RING_SEAT * 2 + 24.dp

            @Composable
            fun header() {
                ScoreHeader(
                    stringResource(if (italian) R.string.poker_italian_name else R.string.poker_texas_name),
                    listOf(
                        stringResource(R.string.poker_hand_number, view.handIndex + if (result == null) 1 else 0),
                        if (italian) {
                            stringResource(R.string.poker_ante_line, view.stake)
                        } else {
                            stringResource(R.string.poker_blinds_line, view.stake / 2, view.stake)
                        },
                    ),
                    theme,
                    menu,
                    openCards = ui.setup?.openCards == true,
                )
            }

            @Composable
            fun opponent(seat: Int, modifier: Modifier) {
                OpponentSeat(
                    ui, view, seat, revealed[seat] ?: ui.openHands?.get(seat)?.takeIf { it.isNotEmpty() },
                    deck, seatCard, compact, theme, modifier.padding(horizontal = 2.dp), zoom,
                )
            }

            // The pot: chips fly here.
            @Composable
            fun pot(modifier: Modifier = Modifier) {
                Row(
                    modifier.motionAnchor(Spots.POT).testTag("pot"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    Chip(Color(0xFFC8912E), Modifier.size(20.dp))
                    val amountInPot = if (result != null) result.pots.sumOf { it.amount } else view.pot
                    Text(stringResource(R.string.poker_pot, amountInPot), style = MaterialTheme.typography.titleLarge)
                }
            }

            @Composable
            fun board() {
                Row(
                    Modifier.padding(top = if (compact) 4.dp else 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DeckStack(
                        deck, view.stockSize, boardHeight,
                        stringResource(R.string.poker_deck), Modifier.padding(end = 8.dp),
                    )
                    if (!italian) {
                        repeat(5) { index ->
                            val card = view.board.getOrNull(index)
                            Box(Modifier.height(boardHeight).width(boardHeight * ratio)) {
                                if (card != null) {
                                    key(card.id) {
                                        PlayingCard(
                                            deck, card.face,
                                            Modifier
                                                .cardSlot(motionKey(card.id), deck, card.face, from = Spots.STOCK, exit = Spots.STOCK)
                                                .height(boardHeight)
                                                .tappable({ zoom(card) }, { zoom(card) }),
                                        )
                                    }
                                } else {
                                    Box(
                                        Modifier.fillMaxSize().alpha(0.35f)
                                            .border(1.dp, theme.onTable, RoundedCornerShape(5.dp)),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            /**
             * Up to three opponents sit in one row. With more, they make a horseshoe: the first and the last one
             * flank the pot, the others are across the top. Play goes clockwise, so seat 1 is on the left.
             */
            @Composable
            fun rows(modifier: Modifier) {
                val horseshoe = players > 4
                Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        (if (horseshoe) 2..players - 2 else 1..players - 1).forEach { place ->
                            opponent(after(place), Modifier.weight(1f).widthIn(max = RING_SEAT))
                        }
                    }
                    if (horseshoe) {
                        val gap = if (compact) 3.dp else 6.dp
                        Row(Modifier.fillMaxWidth().padding(top = gap), verticalAlignment = Alignment.CenterVertically) {
                            opponent(after(1), Modifier.weight(1f))
                            Box(Modifier.weight(1.6f), contentAlignment = Alignment.Center) { pot() }
                            opponent(after(players - 1), Modifier.weight(1f))
                        }
                    }
                    Column(
                        Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (!horseshoe) pot()
                        board()
                    }
                }
            }

            @Composable
            fun bottom() {
                val canOpen = !ui.myTurn || !italianOpening(view) || viewModel.pokerGame.rules.raiseRange(view.asState()) != null
                StatusLine(statusText(ui, view, canOpen), theme, framed = ui.violation != null, mine = ui.myTurn)
                OwnLine(view, italian, theme)
                PlayerHand(
                    deck, view.hand, handHeight,
                    onTap = viewModel::toggleDiscard,
                    onZoom = zoom,
                    selected = discards,
                    suggested = (ui.advice as? PokerAction.Draw)?.discards?.toSet().orEmpty(),
                    perRow = 5,
                )
                Actions(ui, view, viewModel, amount, discards.size, compact, theme, assistant || ui.setup?.openCards == true)
            }

            when {
                landscape && !around -> Row(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        header()
                        rows(Modifier.weight(1f).fillMaxWidth())
                    }
                    Column(
                        // On a narrow screen the controls need more than their usual share.
                        Modifier.width(this@BoxWithConstraints.maxWidth * if (compact) 0.52f else 0.44f)
                            .fillMaxHeight().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        // Where there is height to spare, as on a tablet, the controls sit in the middle of it.
                        verticalArrangement = Arrangement.Center,
                    ) { bottom() }
                }

                else -> Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    header()
                    if (around) {
                        TableRing(players, Modifier.weight(1f).fillMaxWidth(), seat = { opponent(after(it), Modifier.fillMaxWidth()) }) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                pot()
                                board()
                            }
                        }
                    } else {
                        rows(Modifier.weight(1f).fillMaxWidth())
                    }
                    // On a wide screen the controls stay within reach, in the middle.
                    Column(Modifier.widthIn(max = CONTROLS_WIDTH).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        bottom()
                    }
                }
            }
        }

        // A winning flush, full house or better deserves a celebration.
        val showdown = result?.takeIf { it.shown.isNotEmpty() }
        val best = showdown?.let { r -> r.pots.flatMap { it.winners }.mapNotNull { r.categories[it] }.maxOrNull() }
        val big = best != null && best >= if (italian) HandCategory.FULL_HOUSE else HandCategory.FLUSH
        Celebration(showdown.takeIf { big }, best?.let { categoryName(it, italian) }.orEmpty() + "!")
    }

    val view = ui.view
    if (view != null && ui.finished && ui.pause == null && ui.shown == null) {
        val players = view.config.players
        SummaryDialog(
            title = matchTitle(if (view.winner == view.seat) "win" else if (view.winner == null) "draw" else "loss"),
            columns = listOf(stringResource(R.string.poker_column_chips)),
            rows = (0 until players).sortedByDescending { view.stacks[it] }.map { seat ->
                SummaryRow(seatName(seat, players, partnership = false), listOf(view.stacks[seat].toString()), bold = seat == view.seat)
            },
            finished = true,
            onContinue = {},
            onRematch = { ui.setup?.let(onRematch) },
            onLeave = onExit,
            won = view.winner == view.seat,
        )
    }
}

private val RING_SEAT = 150.dp
private val RING_HEIGHT = 700.dp
private val CONTROLS_WIDTH = 640.dp

/**
 * Opponents around the middle of a wide table: a column on each side and a row on top. Play goes clockwise, so from
 * the player's left the seats go up the left column, across the top and down the right one.
 */
@Composable
private fun TableRing(
    players: Int,
    modifier: Modifier,
    seat: @Composable (Int) -> Unit,
    middle: @Composable () -> Unit,
) {
    val seats = (1 until players).toList()
    val side = when {
        seats.size >= 5 -> 2
        seats.size >= 2 -> 1
        else -> 0
    }

    @Composable
    fun column(numbers: List<Int>) {
        Column(
            Modifier.width(RING_SEAT).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) { numbers.forEach { key(it) { seat(it) } } }
    }
    Row(modifier) {
        column(seats.take(side).reversed())
        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                seats.drop(side).dropLast(side).forEach { key(it) { Box(Modifier.width(RING_SEAT)) { seat(it) } } }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { middle() }
        }
        column(seats.takeLast(side))
    }
}

/** Flying chips: towards the pot at every bet, from the pot to the winner. */
@Composable
private fun Chips(ui: Ui, view: PokerObservation) {
    view.history.forEachIndexed { index, move ->
        val paid = move.kind == MoveKind.BLIND || move.kind == MoveKind.CALL ||
            move.kind == MoveKind.BET || move.kind == MoveKind.RAISE
        if (paid) key(ui.deals, index) { ChipToss(index, Spots.seat(move.seat), Spots.POT) }
    }
    val result = view.lastHand ?: return
    result.pots.flatMap { it.winners }.distinct().forEach { winner ->
        key(view.handIndex, winner) { ChipToss(view.handIndex, Spots.POT, Spots.seat(winner), count = 7, sound = Cue.POT) }
    }
}

@Composable
private fun OpponentSeat(
    ui: Ui,
    view: PokerObservation,
    seat: Int,
    open: List<Card>?,
    deck: String,
    cardHeight: Dp,
    compact: Boolean,
    theme: TableTheme,
    modifier: Modifier,
    onZoom: (Card) -> Unit,
) {
    val players = view.config.players
    val name = seatName(seat, players, partnership = false)
    val active = ui.turn == seat || ui.thinking == seat
    val folded = view.folded[seat] || view.out[seat]
    val state = seatState(view, seat)
    val description = stringResource(R.string.poker_seat_description, name, view.stacks[seat], state)
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .motionAnchor(Spots.seat(seat))
                .background(Color.Black.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                .turnHighlight(active, theme, corner = 8.dp)
                .padding(4.dp)
                .alpha(if (folded) 0.55f else 1f)
                .semantics { contentDescription = description }
                .testTag("seat-$seat"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            @Composable
            fun nameText(text: String) = NameTag(text, active, theme, style = MaterialTheme.typography.labelMedium)

            // The tags sit by the chips: next to the name they would cut it short on narrow seats.
            @Composable
            fun chips() = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // On a compact seat there is no room even there: they lie on the corner instead.
                if (!compact) RoleBadges(roles(view, seat), short = true)
                Text(view.stacks[seat].toString(), style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
            }
            if (compact) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    nameText(LocalTableSeats.current.names.getOrNull(seat) ?: stringResource(R.string.poker_seat_short, seat))
                    chips()
                }
            } else {
                nameText(name)
                chips()
            }
            val count = open?.size ?: view.handSizes[seat]
            val width = cardHeight * deckStyle(deck).ratio
            // Five cards overlap; two sit almost side by side.
            val step = width * if (count > 2) 0.42f else 0.85f
            Box(Modifier.height(cardHeight).width(if (count == 0) 0.dp else width + step * (count - 1))) {
                repeat(count) { index ->
                    val card = open?.getOrNull(index)
                    val slot = card?.let { motionKey(it.id) } ?: backKey(seat, index)
                    key(slot) {
                        PlayingCard(
                            deck, card?.face,
                            Modifier
                                .offset(x = step * index)
                                // Whoever folds throws the cards into the deck; at showdown they are turned over.
                                .cardSlot(
                                    slot, deck, card?.face,
                                    from = if (card != null) Spots.seat(seat) else Spots.STOCK,
                                    exit = Spots.STOCK,
                                )
                                .height(cardHeight)
                                .then(if (card != null) Modifier.tappable({ onZoom(card) }, { onZoom(card) }) else Modifier),
                            describe = card != null,
                        )
                    }
                }
            }
            Text(state, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
        }
        if (compact) {
            RoleBadges(roles(view, seat), Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-7).dp), short = true)
        }
    }
}

/** What a seat is doing: the bet, the fold, the hand shown. */
@Composable
private fun seatState(view: PokerObservation, seat: Int): String {
    val result = view.lastHand
    if (result != null && seat in result.shown) {
        val italian = view.config.variant == PokerVariant.ITALIAN
        val category = result.categories[seat]?.let { categoryName(it, italian) }.orEmpty()
        val won = result.delta[seat]
        return if (won > 0) stringResource(R.string.poker_seat_won, category, won) else category
    }
    if (result != null && result.delta[seat] > 0) return stringResource(R.string.poker_seat_takes, result.delta[seat])
    val draw = view.drawn[seat]
    return when {
        view.out[seat] -> stringResource(R.string.poker_seat_out)
        view.folded[seat] -> stringResource(R.string.poker_seat_folded)
        view.stacks[seat] == 0 -> stringResource(R.string.poker_seat_all_in)
        view.bets[seat] > 0 -> stringResource(R.string.poker_seat_bet, view.bets[seat])
        draw == 0 && view.street >= Street.DRAW -> stringResource(R.string.poker_seat_pat)
        draw != null && view.street >= Street.DRAW -> pluralStringResource(R.plurals.poker_seat_drew, draw, draw)
        else -> ""
    }
}

/** While the cards are being looked at, the dealer is the one of the hand just ended. */
private fun dealer(view: PokerObservation): Int = view.lastHand?.button ?: view.button

/** What a seat is for this hand: the button and, in Texas, the blinds; in the Italian game, who opened. */
private fun roles(view: PokerObservation, seat: Int): List<SeatRole> = buildList {
    if (dealer(view) == seat) add(SeatRole.DEALER)
    if (view.config.variant == PokerVariant.TEXAS) {
        // The two blinds are the first things that happen in a hand: small, then big.
        val blinds = view.history.filter { it.kind == MoveKind.BLIND }
        if (blinds.getOrNull(0)?.seat == seat) add(SeatRole.SMALL_BLIND)
        if (blinds.getOrNull(1)?.seat == seat) add(SeatRole.BIG_BLIND)
    } else if (view.opener == seat) {
        add(SeatRole.OPENER)
    }
}

/** One's own chips, the current bet and the hand one holds. */
@Composable
private fun OwnLine(view: PokerObservation, italian: Boolean, theme: TableTheme) {
    val hand = view.hand
    val category = when {
        hand.isEmpty() -> null
        italian -> if (hand.size == 5) ItalianEvaluator(view.config.lowestValue).evaluate(hand.map(::encode).toIntArray()).category else null
        view.board.size >= 3 -> TexasEvaluator.category(TexasEvaluator.evaluate((hand + view.board).map(::encode).toIntArray()))
        hand.size == 2 && hand[0].rank == hand[1].rank -> HandCategory.PAIR
        else -> null
    }
    Row(
        Modifier.fillMaxWidth().testTag("own-line"),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoleBadges(roles(view, view.seat), short = true)
        Text(stringResource(R.string.poker_own_chips, view.stacks[view.seat]), style = MaterialTheme.typography.titleSmall)
        if (view.bets[view.seat] > 0) {
            Text(stringResource(R.string.poker_seat_bet, view.bets[view.seat]), style = MaterialTheme.typography.labelMedium)
        }
        category?.let { Text(categoryName(it, italian), style = MaterialTheme.typography.labelMedium, color = theme.accent) }
    }
}

@Composable
private fun Actions(
    ui: Ui,
    view: PokerObservation,
    viewModel: PokerViewModel,
    amount: Int?,
    discarding: Int,
    compact: Boolean,
    theme: TableTheme,
    advice: Boolean,
) {
    val rules = viewModel.pokerGame.rules
    val mine = ui.myTurn
    val betting = mine && view.phase == PokerPhase.BETTING
    val range = if (betting) rules.raiseRange(view.asState()) else null
    val to = range?.let { (amount ?: it.first).coerceIn(it.first, it.last) }

    val sliding = range != null && to != null && range.first < range.last

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Fixed heights: the hand does not move when the controls appear.
        Row(
            Modifier.fillMaxWidth().height(40.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sliding) {
                val full = view.pot + view.toCall
                fun share(fraction: Double) = (view.currentBet + full * fraction).toInt().coerceIn(range.first, range.last)
                Preset(stringResource(R.string.poker_half_pot), theme) { viewModel.setAmount(share(0.5)) }
                Preset(stringResource(R.string.poker_full_pot), theme) { viewModel.setAmount(share(1.0)) }
                Preset(stringResource(R.string.poker_max), theme) { viewModel.setAmount(range.last) }
            }
            if (advice && ui.pause == null) {
                TextButton(viewModel::advise, Modifier.testTag("advice"), enabled = mine && !ui.advising) {
                    AdaptiveText(
                        stringResource(R.string.poker_advice),
                        color = theme.accent.copy(alpha = if (mine) 1f else 0.4f),
                        maxLines = 1,
                    )
                }
            }
        }
        val slider = if (compact) 30.dp else 36.dp
        Box(Modifier.fillMaxWidth().height(slider).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            if (sliding) {
                val label = stringResource(R.string.poker_amount, to)
                Slider(
                    value = to.toFloat(),
                    onValueChange = { viewModel.setAmount(it.toInt()) },
                    valueRange = range.first.toFloat()..range.last.toFloat(),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }.testTag("amount"),
                    colors = SliderDefaults.colors(
                        thumbColor = theme.accent,
                        activeTrackColor = theme.accent,
                        inactiveTrackColor = theme.onTable.copy(alpha = 0.22f),
                    ),
                )
            }
        }
        // A button that does not fit goes to the next line rather than being squeezed.
        FlowRow(
            Modifier.fillMaxWidth().padding(vertical = if (compact) 2.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                ui.pause != null -> TableButton(
                    stringResource(TableR.string.table_round_continue), theme, viewModel::proceed, Modifier.testTag("next-hand"),
                )
                // Out of the hand: nothing is left to decide, and the others may take a while.
                view.folded[view.seat] && viewModel.canHurry -> TableButton(
                    stringResource(if (ui.hurrying) R.string.poker_hurrying else R.string.poker_hurry),
                    theme, viewModel::hurryUp, Modifier.testTag("hurry"), enabled = !ui.hurrying,
                )
                view.phase == PokerPhase.DRAWING -> TableButton(
                    if (discarding == 0) {
                        stringResource(R.string.poker_stand_pat)
                    } else {
                        pluralStringResource(R.plurals.poker_change_cards, discarding, discarding)
                    },
                    theme, viewModel::draw, Modifier.testTag("draw"), enabled = mine,
                )
                else -> {
                    if (betting && view.toCall > 0) {
                        TableOutlinedButton(stringResource(R.string.poker_fold), theme, viewModel::fold, Modifier.testTag("fold"))
                    }
                    TableButton(
                        when {
                            view.toCall > 0 -> stringResource(R.string.poker_call, view.toCall)
                            italianOpening(view) -> stringResource(R.string.poker_pass)
                            else -> stringResource(R.string.poker_check)
                        },
                        theme, viewModel::checkOrCall, Modifier.testTag("call"), enabled = betting,
                    )
                    if (to != null) {
                        TableButton(
                            when {
                                to == range.last && to - view.bets[view.seat] == view.stacks[view.seat] ->
                                    stringResource(R.string.poker_all_in)
                                italianOpening(view) -> stringResource(R.string.poker_open, to)
                                view.currentBet == 0 -> stringResource(R.string.poker_bet, to)
                                else -> stringResource(R.string.poker_raise, to)
                            },
                            theme, { viewModel.raise(to) }, Modifier.testTag("raise"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Preset(text: String, theme: TableTheme, onClick: () -> Unit) {
    TextButton(onClick) { Text(text, color = theme.onTable) }
}

private fun italianOpening(view: PokerObservation): Boolean =
    view.config.variant == PokerVariant.ITALIAN && view.street == Street.FIRST && view.currentBet == 0

@Composable
fun categoryName(category: HandCategory, italian: Boolean): String = stringResource(
    when (category) {
        HandCategory.HIGH_CARD -> R.string.poker_high_card
        HandCategory.PAIR -> R.string.poker_pair
        HandCategory.TWO_PAIR -> R.string.poker_two_pair
        HandCategory.TRIPS -> R.string.poker_trips
        HandCategory.STRAIGHT -> R.string.poker_straight
        HandCategory.FLUSH -> R.string.poker_flush
        HandCategory.FULL_HOUSE -> R.string.poker_full
        HandCategory.QUADS -> R.string.poker_quads
        HandCategory.STRAIGHT_FLUSH -> if (italian) R.string.poker_royal_flush else R.string.poker_straight_flush
    },
)

@Composable
private fun statusText(ui: Ui, view: PokerObservation, canOpen: Boolean): String {
    val players = view.config.players
    val events = ui.shown?.events ?: ui.events
    val move = ui.shown?.events?.firstOrNull()
    val ended = events.filterIsInstance<PokerEvent.HandEnded>().firstOrNull()
    val passed = events.filterIsInstance<PokerEvent.PassedOut>().firstOrNull()
    val advice = ui.advice

    @Composable
    fun who(seat: Int) = seatName(seat, players, partnership = false)

    @Composable
    fun said(seat: Int, mine: Int, theirs: Int, vararg values: Any): String =
        if (seat == view.seat) stringResource(mine, *values) else stringResource(theirs, who(seat), *values)

    return when {
        ui.violation != null -> stringResource(R.string.poker_not_allowed)
        passed != null -> stringResource(R.string.poker_passed_out, passed.carried)
        ended != null && view.lastHand != null -> {
            val result = view.lastHand!!
            // Uncovered chips coming back do not make a second winner.
            val contested = result.pots.filter { it.eligible.size > 1 }.ifEmpty { result.pots }
            val winners = contested.flatMap { it.winners }.distinct()
            val mine = result.delta[view.seat]
            when {
                winners.size == 1 ->
                    said(winners.single(), R.string.poker_you_win, R.string.poker_wins, contested.sumOf { it.amount })
                view.seat in winners && mine > 0 -> stringResource(R.string.poker_split_you, mine)
                else -> stringResource(R.string.poker_split)
            }
        }
        move is PokerEvent.Folded -> said(move.seat, R.string.poker_you_folded, R.string.poker_folded)
        move is PokerEvent.Checked && italianOpening(view) -> said(move.seat, R.string.poker_you_passed, R.string.poker_passed)
        move is PokerEvent.Checked -> said(move.seat, R.string.poker_you_checked, R.string.poker_checked)
        move is PokerEvent.Called -> said(move.seat, R.string.poker_you_called, R.string.poker_called, move.amount)
        move is PokerEvent.Raised && move.allIn -> said(move.seat, R.string.poker_you_all_in, R.string.poker_goes_all_in, move.to)
        move is PokerEvent.Raised && move.bet -> said(move.seat, R.string.poker_you_bet, R.string.poker_bets, move.to)
        move is PokerEvent.Raised -> said(move.seat, R.string.poker_you_raised, R.string.poker_raises, move.to)
        move is PokerEvent.Drew && move.count == 0 -> said(move.seat, R.string.poker_you_stand, R.string.poker_stands)
        move is PokerEvent.Drew && move.seat == view.seat ->
            pluralStringResource(R.plurals.poker_you_drew, move.count, move.count)
        move is PokerEvent.Drew -> pluralStringResource(R.plurals.poker_draws, move.count, who(move.seat), move.count)
        advice != null -> stringResource(TableR.string.table_advice_prefix, adviceText(advice, view))
        ui.thinking != null -> stringResource(TableR.string.table_thinking, who(ui.thinking!!))
        ui.myTurn && view.phase == PokerPhase.DRAWING -> stringResource(R.string.poker_choose_discards)
        ui.myTurn && !canOpen -> stringResource(R.string.poker_cannot_open)
        ui.myTurn && italianOpening(view) && view.passedOut % 3 != 0 -> stringResource(
            R.string.poker_requirement,
            stringResource(if (view.passedOut % 3 == 1) R.string.poker_queens else R.string.poker_kings),
        )
        ui.myTurn || ui.turn == view.seat -> stringResource(TableR.string.table_turn_yours)
        ui.turn >= 0 -> stringResource(TableR.string.table_turn_other, who(ui.turn))
        else -> ""
    }
}

@Composable
private fun adviceText(advice: PokerAction, view: PokerObservation): String = when (advice) {
    is PokerAction.Fold -> stringResource(R.string.poker_advice_fold)
    is PokerAction.Check -> stringResource(R.string.poker_advice_check)
    is PokerAction.Call -> stringResource(R.string.poker_advice_call)
    is PokerAction.Raise -> stringResource(R.string.poker_advice_raise, advice.to)
    is PokerAction.Draw -> if (advice.discards.isEmpty()) {
        stringResource(R.string.poker_advice_stand)
    } else {
        val names = view.hand.filter { it.id in advice.discards }.map { cardName(it.face) }.joinToString(", ")
        stringResource(R.string.poker_advice_draw, names)
    }
    is PokerAction.Deal -> ""
}
