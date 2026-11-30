package io.github.lwb89dev.circolo.scopa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.design.CARD_RATIO
import io.github.lwb89dev.circolo.design.CardEmphasis
import io.github.lwb89dev.circolo.design.CardMotionLayer
import io.github.lwb89dev.circolo.design.Celebration
import io.github.lwb89dev.circolo.design.CircoloIcons
import io.github.lwb89dev.circolo.design.Cue
import io.github.lwb89dev.circolo.design.DeckStack
import io.github.lwb89dev.circolo.design.LocalTableFeedback
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.ProvideDeckStyle
import io.github.lwb89dev.circolo.design.Spots
import io.github.lwb89dev.circolo.design.TableSurface
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.backKey
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.cardSlot
import io.github.lwb89dev.circolo.design.deckStyle
import io.github.lwb89dev.circolo.design.motionAnchor
import io.github.lwb89dev.circolo.design.motionKey
import io.github.lwb89dev.circolo.design.thrownTilt
import io.github.lwb89dev.circolo.scopa.ScopaObservation

data class TableOptions(
    val theme: TableTheme = TableTheme.CIRCOLO,
    val showLegalCaptures: Boolean = true,
    val assistant: Boolean = true,
)

/**
 * Il tavolo della Scopa.
 *
 * @param onExit esce lasciando la partita salvata
 * @param onRematch nuova partita con le stesse impostazioni
 */
@Composable
fun ScopaTableScreen(
    viewModel: ScopaTableViewModel,
    options: TableOptions,
    onExit: () -> Unit,
    onRematch: (ScopaSetup) -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var rules by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf<Card?>(null) }

    BackHandler(enabled = !menu && !ui.corrupted && ui.winner == null) { menu = true }
    val feedback = LocalTableFeedback.current
    LaunchedEffect(ui.deals) { if (ui.deals > 0) feedback.play(Cue.SHUFFLE) }
    LaunchedEffect(ui.violation) { if (ui.violation != null) feedback.play(Cue.REJECT) }

    ProvideDeckStyle(ui.setup.deckId) {
    TableSurface(options.theme, Modifier.fillMaxSize()) {
        val view = ui.view
        when {
            ui.corrupted -> CorruptedNotice(onExit) { viewModel.abandon(onExit) }
            view != null -> CardMotionLayer(Modifier.fillMaxSize()) {
                TableLayout(
                    ui = ui,
                    view = view,
                    options = options,
                    onMenu = { menu = true },
                    onZoom = { zoomed = it },
                    onSelect = viewModel::selectCard,
                    onToggle = viewModel::toggleTable,
                    onConfirm = viewModel::confirm,
                    onCancel = viewModel::clearSelection,
                    onAdvice = viewModel::requestAdvice,
                )
                Celebration(ui.staged?.takeIf { it.sweep }, stringResource(R.string.celebrate_sweep))
            }
        }
    }

    zoomed?.let { card -> ZoomDialog(ui.setup.deckId, card) { zoomed = null } }
    if (rules) RulesDialog { rules = false }
    if (menu) {
        PauseDialog(
            onResume = { menu = false },
            onRules = { rules = true },
            onExit = onExit,
            onAbandon = { viewModel.abandon(onExit) },
        )
    }
    val summary = ui.roundSummary
    // Prima si mostra l'ultima giocata, poi il conteggio.
    if (summary != null && ui.staged == null && ui.view != null) {
        RoundDialog(
            score = summary,
            totals = ui.view!!.totals,
            pairs = ui.setup.players == 4,
            winner = ui.winner,
            onContinue = viewModel::continueAfterRound,
            onRematch = { onRematch(ui.setup) },
            onLeave = onExit,
        )
    }
    }
}

@Composable
internal fun seatName(seat: Int, players: Int): String = stringResource(
    when {
        seat == HUMAN -> R.string.you
        players == 2 -> R.string.opponent
        seat == 1 -> R.string.opponent_right
        seat == 2 -> R.string.partner
        else -> R.string.opponent_left
    },
)

@Composable
internal fun teamName(team: Int, players: Int): String = stringResource(
    when {
        team == 0 -> if (players == 4) R.string.us else R.string.you
        players == 4 -> R.string.them
        else -> R.string.opponent
    },
)

@Composable
private fun TableLayout(
    ui: ScopaTableUi,
    view: ScopaObservation,
    options: TableOptions,
    onMenu: () -> Unit,
    onZoom: (Card) -> Unit,
    onSelect: (CardId) -> Unit,
    onToggle: (CardId) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onAdvice: () -> Unit,
) {
    val players = view.config.players
    val deck = ui.setup.deckId
    val top = if (players == 2) 1 else 2

    @Composable
    fun middle(maxCardHeight: Dp, seatHeight: Dp, modifier: Modifier) {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (players == 4) SideSeat(ui, view, 3, deck, seatHeight, options.theme)
            TableCards(ui, view, deck, options, maxCardHeight, Modifier.weight(1f), onToggle, onZoom)
            if (players == 4) SideSeat(ui, view, 1, deck, seatHeight, options.theme)
        }
    }

    val ratio = deckStyle(deck).ratio
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().testTag("scopa-table")) {
        if (maxWidth > maxHeight) {
            // In orizzontale: tavolo a sinistra, mano e comandi a destra.
            val sideWidth = maxWidth * 0.40f
            val handHeight = min(maxHeight * 0.50f, ((sideWidth - 20.dp) / 3) / ratio)
            val seatHeight = min(maxHeight * 0.14f, handHeight * 0.45f)
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    ScoreBar(view, ui.setup.openCards, options.theme, onMenu)
                    Seat(ui, view, top, deck, seatHeight, options.theme, Modifier.fillMaxWidth(), onZoom, inline = true)
                    middle(handHeight, seatHeight, Modifier.weight(1f))
                }
                Column(
                    Modifier.width(sideWidth).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    DeckAndStatus(ui, view, deck, seatHeight, options.theme)
                    PlayerInfo(view, HUMAN, options.theme)
                    Hand(ui, view, deck, handHeight, onSelect, onZoom)
                    Actions(ui, options, onConfirm, onCancel, onAdvice)
                }
            }
        } else {
            // La mano è l'elemento più grande: il resto si adatta intorno.
            val handHeight = min(maxHeight * 0.22f, (maxWidth / 3.6f) / ratio)
            val seatHeight = handHeight * 0.45f
            Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                ScoreBar(view, ui.setup.openCards, options.theme, onMenu)
                Seat(ui, view, top, deck, seatHeight, options.theme, Modifier.fillMaxWidth(), onZoom)
                middle(handHeight * 0.9f, seatHeight, Modifier.weight(1f))
                DeckAndStatus(ui, view, deck, seatHeight, options.theme)
                PlayerInfo(view, HUMAN, options.theme, Modifier.align(Alignment.CenterHorizontally))
                Hand(ui, view, deck, handHeight, onSelect, onZoom)
                Actions(ui, options, onConfirm, onCancel, onAdvice)
            }
        }
    }
}

/** Il mazzo da cui il mazziere distribuisce, accanto a ciò che succede. */
@Composable
private fun DeckAndStatus(ui: ScopaTableUi, view: ScopaObservation, deck: String, cardHeight: Dp, theme: TableTheme) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        DeckStack(
            deck, view.stockSize, cardHeight * 0.9f,
            stringResource(R.string.stock_count, view.stockSize),
            Modifier.padding(start = 16.dp, end = 8.dp),
        )
        Box(Modifier.weight(1f)) { Status(ui, view, theme) }
    }
}

@Composable
private fun ScoreBar(view: ScopaObservation, openCards: Boolean, theme: TableTheme, onMenu: () -> Unit) {
    val players = view.config.players
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onMenu) { Icon(CircoloIcons.Menu, stringResource(R.string.button_menu)) }
            Text(
                stringResource(R.string.score_line, teamName(0, players), view.totals[0], teamName(1, players), view.totals[1]),
                Modifier.weight(1f).testTag("score"),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 4.dp)) {
                Text(stringResource(R.string.score_target, view.config.targetScore), style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.stock_count, view.stockSize), style = MaterialTheme.typography.labelSmall)
            }
        }
        // A coppie gli avversari siedono ai lati: il loro mucchio si legge qui.
        if (players == 4) {
            Text(
                teamName(1, players) + ": " + stringResource(R.string.pile, view.captured[1].size, view.sweeps[1]),
                Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.labelMedium,
            )
        }
        if (openCards) {
            Text(
                stringResource(R.string.open_cards_badge),
                Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.labelMedium,
                color = theme.accent,
            )
        }
    }
}

@Composable
private fun PlayerInfo(view: ScopaObservation, seat: Int, theme: TableTheme, modifier: Modifier = Modifier) {
    val players = view.config.players
    val team = view.config.teamOf(seat)
    val active = view.turn == seat
    val name = seatName(seat, players) + if (view.dealer == seat) " (${stringResource(R.string.dealer_mark)})" else ""
    val pile = stringResource(R.string.pile, view.captured[team].size, view.sweeps[team])
    // Le carte prese volano accanto al nome di chi le ha prese.
    Row(
        modifier.motionAnchor(Spots.pile(seat)),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Il turno è segnato da un punto e da una sottolineatura, non dal solo colore.
        if (active) Box(Modifier.size(8.dp).background(theme.accent, RoundedCornerShape(50)))
        Text(name, style = MaterialTheme.typography.titleSmall, color = if (active) theme.accent else theme.onTable)
        // Il mucchio è per squadra: lo si indica accanto a te e, in due, accanto all'avversario.
        if (seat == HUMAN || (seat == 1 && players == 2)) Text(pile, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Seat(
    ui: ScopaTableUi,
    view: ScopaObservation,
    seat: Int,
    deck: String,
    cardHeight: Dp,
    theme: TableTheme,
    modifier: Modifier,
    onZoom: (Card) -> Unit,
    /** Nome e carte sulla stessa riga, quando l'altezza è poca. */
    inline: Boolean = false,
) {
    val info: @Composable () -> Unit = { PlayerInfo(view, seat, theme) }
    val cards: @Composable () -> Unit = {
        val open = ui.openHands?.get(seat)
        val description = stringResource(R.string.hand_count, seatName(seat, view.config.players), view.handSizes[seat])
        Row(
            Modifier.height(if (open != null) cardHeight * 1.35f else cardHeight)
                .motionAnchor(Spots.seat(seat))
                .semantics { if (open == null) contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(if (open != null) 6.dp else (-14).dp),
        ) {
            if (open != null) {
                open.filter { it != ui.staged?.card }.forEach { card ->
                    key(card.id) {
                        PlayingCard(
                            deck, card.face,
                            Modifier.cardSlot(motionKey(card.id), deck, card.face, from = Spots.STOCK)
                                .tappable(onClick = {}, onLongClick = { onZoom(card) }),
                        )
                    }
                }
            } else {
                val count = view.handSizes[seat]
                repeat(count) { index ->
                    // A ventaglio, come in mano a qualcuno.
                    val fan = (index - (count - 1) / 2f) * 6f
                    key(index) {
                        PlayingCard(
                            deck, null,
                            Modifier.cardSlot(backKey(seat, index), deck, null, from = Spots.STOCK, tilt = fan),
                            describe = false,
                        )
                    }
                }
            }
        }
    }
    if (inline) {
        Row(modifier, Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            info()
            cards()
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            info()
            cards()
        }
    }
}

@Composable
private fun SideSeat(ui: ScopaTableUi, view: ScopaObservation, seat: Int, deck: String, cardHeight: Dp, theme: TableTheme) {
    val name = seatName(seat, view.config.players)
    val description = stringResource(R.string.hand_count, name, view.handSizes[seat])
    val active = view.turn == seat
    Column(
        Modifier.width(cardHeight * deckStyle(deck).ratio + 24.dp)
            .motionAnchor(Spots.seat(seat))
            .motionAnchor(Spots.pile(seat))
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((-cardHeight.value / 3).dp),
    ) {
        Text(
            name,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) theme.accent else theme.onTable,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = cardHeight / 3 + 4.dp),
        )
        val open = ui.openHands?.get(seat)
        repeat(view.handSizes[seat]) { index ->
            val card = open?.getOrNull(index)
            val slot = card?.let { motionKey(it.id) } ?: backKey(seat, index)
            key(slot) {
                PlayingCard(
                    deck, card?.face,
                    Modifier.cardSlot(slot, deck, card?.face, from = Spots.STOCK).height(cardHeight),
                    describe = false,
                )
            }
        }
    }
}

/** Larghezza di ogni carta e carte per riga. */
internal data class CardGrid(val width: Dp, val columns: Int)

/**
 * La disposizione con le carte più grandi in cui tutte le [count] carte stanno
 * nell'area. Le righe sono costruite a mano: un contenitore "a flusso" scarta in
 * silenzio ciò che non entra, e sul tavolo non deve mai sparire una carta.
 */
internal fun fitCards(count: Int, width: Dp, height: Dp, maxHeight: Dp, gap: Dp, ratio: Float = CARD_RATIO): CardGrid {
    val cards = count.coerceAtLeast(1)
    val cap = min(maxHeight * ratio, width / 2)
    var best = CardGrid(0.dp, cards)
    for (columns in 1..cards) {
        val rows = (cards + columns - 1) / columns
        val byWidth = (width - gap * (columns - 1)) / columns
        val byHeight = ((height - gap * (rows - 1)) / rows) * ratio
        // Un dp di margine assorbe gli arrotondamenti in pixel.
        val candidate = min(min(byWidth, byHeight), cap) - 1.dp
        // A parità di grandezza vince la riga più lunga (meno righe).
        if (candidate >= best.width) best = CardGrid(candidate, columns)
    }
    return best.copy(width = maxOf(best.width, 0.dp))
}

@Composable
private fun TableCards(
    ui: ScopaTableUi,
    view: ScopaObservation,
    deck: String,
    options: TableOptions,
    maxCardHeight: Dp,
    modifier: Modifier,
    onToggle: (CardId) -> Unit,
    onZoom: (Card) -> Unit,
) {
    val staged = ui.staged
    // Durante la mostra della mossa la carta calata compare accanto a quelle in tavola.
    val cards = if (staged != null) view.table + staged.card else view.table
    val candidates = if (options.showLegalCaptures && ui.selected != null) ui.options.flatten().toSet() else emptySet()
    val ratio = deckStyle(deck).ratio
    BoxWithConstraints(modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
        if (cards.isEmpty()) {
            Text(stringResource(R.string.table_empty), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.alpha(0.7f))
        }
        val gap = 8.dp
        val grid = fitCards(cards.size, maxWidth, maxHeight, maxCardHeight, gap, ratio)
        val width = grid.width
        Column(
            Modifier.testTag("table-cards"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            cards.chunked(grid.columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { card ->
                        key(card.id) {
                            val selected = card.id in ui.take
                            val emphasis = when {
                                staged != null && (card == staged.card || card in staged.take) -> CardEmphasis.SELECTED
                                staged != null -> CardEmphasis.NONE
                                selected -> CardEmphasis.SELECTED
                                card.id in candidates -> CardEmphasis.HIGHLIGHTED
                                else -> CardEmphasis.NONE
                            }
                            val name = stringResource(R.string.on_table, cardName(card.face))
                            val state = when {
                                selected -> stringResource(R.string.state_selected)
                                card.id in candidates -> stringResource(R.string.takeable)
                                else -> ""
                            }
                            // La carta giocata arriva da chi la cala; le altre dal mazzo.
                            val from = if (staged != null && card == staged.card) Spots.seat(staged.seat) else Spots.STOCK
                            // Presa: la giocata e le carte catturate volano da chi le prende.
                            val winner = staged?.takeIf { it.take.isNotEmpty() && (card == it.card || card in it.take) }?.seat
                            PlayingCard(
                                deck,
                                card.face,
                                Modifier
                                    .cardSlot(
                                        motionKey(card.id), deck, card.face,
                                        from = from,
                                        exit = winner?.let(Spots::pile),
                                        tilt = thrownTilt(card.id) * 0.6f,
                                    )
                                    .width(width)
                                    .semantics {
                                        contentDescription = name
                                        stateDescription = state
                                    }
                                    .tappable(onClick = { onToggle(card.id) }, onLongClick = { onZoom(card) })
                                    .testTag("table-${card.face.key}"),
                                emphasis = emphasis,
                                describe = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.tappable(onClick: () -> Unit, onLongClick: () -> Unit): Modifier = combinedClickable(
    onClick = onClick,
    onLongClick = onLongClick,
    onLongClickLabel = stringResource(R.string.button_zoom),
)

@Composable
private fun Status(ui: ScopaTableUi, view: ScopaObservation, theme: TableTheme) {
    val players = view.config.players
    val staged = ui.staged
    val message = when {
        ui.violation != null -> violationText(ui.violation)
        staged != null && staged.seat == HUMAN -> stringResource(
            when {
                staged.sweep -> R.string.move_sweep_you
                staged.take.isNotEmpty() -> R.string.move_takes_you
                else -> R.string.move_places_you
            },
            cardName(staged.card.face),
        )
        staged != null && staged.sweep ->
            stringResource(R.string.move_sweep, seatName(staged.seat, players), cardName(staged.card.face))
        staged != null && staged.take.isNotEmpty() ->
            stringResource(R.string.move_takes, seatName(staged.seat, players), cardName(staged.card.face))
        staged != null -> stringResource(R.string.move_places, seatName(staged.seat, players), cardName(staged.card.face))
        ui.advice != null -> adviceText(ui.advice)
        ui.notice == TableNotice.MISDEAL -> stringResource(R.string.notice_misdeal)
        ui.notice == TableNotice.TABLE_AWARDED && ui.noticeSeat == 0 ->
            stringResource(if (players == 4) R.string.notice_table_awarded_us else R.string.notice_table_awarded_you)
        ui.notice == TableNotice.TABLE_AWARDED ->
            stringResource(R.string.notice_table_awarded, teamName(ui.noticeSeat, players))
        ui.thinking -> stringResource(R.string.thinking, seatName(view.turn, players))
        ui.notice == TableNotice.NEW_HANDS -> stringResource(R.string.notice_new_hands)
        ui.myTurn || view.turn == HUMAN -> stringResource(R.string.turn_yours)
        else -> stringResource(R.string.turn_other, seatName(view.turn, players))
    }
    // Due righe riservate: il tavolo non cambia misura a ogni messaggio.
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
        Text(
            message,
            Modifier
                .then(
                    if (ui.violation != null || staged?.sweep == true) {
                        Modifier.border(1.5.dp, theme.accent, RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 2.dp)
                    } else {
                        Modifier
                    },
                )
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("status"),
            style = if (staged?.sweep == true) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 3,
        )
    }
}

@Composable
private fun violationText(code: String): String = stringResource(
    when (code) {
        "scopa.must-capture" -> R.string.violation_must_capture
        "scopa.must-take-single" -> R.string.violation_single
        "scopa.take-only-one" -> R.string.violation_only_one
        "scopa.sum-mismatch" -> R.string.violation_sum
        ScopaTableViewModel.SELECT_HAND_FIRST -> R.string.violation_select_hand
        else -> R.string.violation_other
    },
)

@Composable
internal fun adviceText(advice: Advice): String {
    val reasons = advice.reasons.map { reason ->
        stringResource(
            when (reason) {
                AdviceReason.SWEEP -> R.string.advice_sweep
                AdviceReason.SETTEBELLO -> R.string.advice_settebello
                AdviceReason.COINS -> R.string.advice_coins
                AdviceReason.SEVEN -> R.string.advice_seven
                AdviceReason.MANY_CARDS -> R.string.advice_many
                AdviceReason.SAFE_TABLE -> R.string.advice_safe
                AdviceReason.SWEEPABLE_TABLE -> R.string.advice_sweepable
                AdviceReason.LAY_LOW -> R.string.advice_lay_low
            },
        )
    }
    return stringResource(R.string.advice_title) + ": " + reasons.joinToString("; ") + "."
}

@Composable
private fun Hand(
    ui: ScopaTableUi,
    view: ScopaObservation,
    deck: String,
    height: Dp,
    onSelect: (CardId) -> Unit,
    onZoom: (Card) -> Unit,
) {
    val feedback = LocalTableFeedback.current
    Row(
        Modifier.fillMaxWidth().height(height + 16.dp).motionAnchor(Spots.seat(HUMAN)).padding(top = 12.dp).testTag("hand"),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Bottom,
    ) {
        view.hand.forEach { card ->
            key(card.id) {
                val selected = ui.selected == card.id
                val name = stringResource(R.string.in_hand, cardName(card.face))
                val state = if (selected) stringResource(R.string.state_selected) else ""
                val lift by animateDpAsState(if (selected) (-12).dp else 0.dp, label = "lift")
                PlayingCard(
                    deck,
                    card.face,
                    Modifier
                        .offset { IntOffset(0, lift.roundToPx()) }
                        .cardSlot(motionKey(card.id), deck, card.face, from = Spots.STOCK)
                        .height(height)
                        .semantics {
                            contentDescription = name
                            stateDescription = state
                        }
                        .tappable(
                            onClick = {
                                feedback.play(Cue.SELECT)
                                onSelect(card.id)
                            },
                            onLongClick = { onZoom(card) },
                        )
                        .testTag("hand-${card.face.key}"),
                    emphasis = when {
                        selected -> CardEmphasis.SELECTED
                        ui.advice?.card == card.id -> CardEmphasis.HIGHLIGHTED
                        else -> CardEmphasis.NONE
                    },
                    describe = false,
                )
            }
        }
    }
}

@Composable
private fun Actions(
    ui: ScopaTableUi,
    options: TableOptions,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onAdvice: () -> Unit,
) {
    val light = options.theme == TableTheme.TERRAZZA
    val onTable = options.theme.onTable
    val colors = ButtonDefaults.buttonColors(
        containerColor = options.theme.accent,
        contentColor = if (light) Color.White else Color(0xFF25231F),
        disabledContainerColor = onTable.copy(alpha = 0.14f),
        disabledContentColor = onTable.copy(alpha = 0.75f),
    )
    val label = when {
        ui.selected == null -> R.string.button_pick_card
        ui.take.isNotEmpty() -> R.string.button_take
        ui.options.isEmpty() -> R.string.button_place
        else -> R.string.button_choose
    }
    // Con le prese evidenziate disattivate il pulsante resta attivo: la scelta si
    // controlla alla conferma e l'eventuale errore viene spiegato.
    val enabled = if (options.showLegalCaptures) ui.canConfirm else ui.myTurn && ui.selected != null
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(ui.selected != null, enter = fadeIn(), exit = fadeOut()) {
            OutlinedButton(
                onCancel,
                Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = onTable),
                border = BorderStroke(1.dp, onTable.copy(alpha = 0.7f)),
                shape = MaterialTheme.shapes.small,
            ) { Text(stringResource(R.string.button_cancel)) }
        }
        Button(
            onConfirm,
            Modifier.heightIn(min = 48.dp).testTag("confirm"),
            enabled = enabled,
            colors = colors,
            shape = MaterialTheme.shapes.small,
        ) { Text(stringResource(label), style = MaterialTheme.typography.labelLarge) }
        if (options.assistant && ui.selected == null) {
            Spacer(Modifier.width(4.dp))
            OutlinedButton(
                onAdvice,
                Modifier.heightIn(min = 48.dp).testTag("advice"),
                enabled = ui.myTurn && !ui.advising,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = onTable),
                border = BorderStroke(1.dp, onTable.copy(alpha = if (ui.myTurn) 0.7f else 0.25f)),
                shape = MaterialTheme.shapes.small,
            ) { Text(stringResource(R.string.button_advice)) }
        }
    }
}
