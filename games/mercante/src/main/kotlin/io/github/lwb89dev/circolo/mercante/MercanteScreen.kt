package io.github.lwb89dev.circolo.mercante

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.design.CircoloIcons
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.TitleFont
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.NamedSeats
import io.github.lwb89dev.circolo.table.SharedRole
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.TableButton
import io.github.lwb89dev.circolo.table.TableFrame
import io.github.lwb89dev.circolo.table.TableOutlinedButton
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.difficultyName
import io.github.lwb89dev.circolo.table.seatName
import io.github.lwb89dev.circolo.table.R as TableR

private val faces = listOf(
    R.drawable.mercante_face_0, R.drawable.mercante_face_1, R.drawable.mercante_face_2, R.drawable.mercante_face_3,
    R.drawable.mercante_face_4, R.drawable.mercante_face_5, R.drawable.mercante_face_6, R.drawable.mercante_face_7,
    R.drawable.mercante_face_8, R.drawable.mercante_face_9, R.drawable.mercante_face_10, R.drawable.mercante_face_11,
    R.drawable.mercante_face_12, R.drawable.mercante_face_13, R.drawable.mercante_face_14, R.drawable.mercante_face_15,
    R.drawable.mercante_face_16, R.drawable.mercante_face_17, R.drawable.mercante_face_18, R.drawable.mercante_face_19,
    R.drawable.mercante_face_20, R.drawable.mercante_face_21, R.drawable.mercante_face_22, R.drawable.mercante_face_23,
    R.drawable.mercante_face_24, R.drawable.mercante_face_25, R.drawable.mercante_face_26, R.drawable.mercante_face_27,
    R.drawable.mercante_face_28, R.drawable.mercante_face_29, R.drawable.mercante_face_30, R.drawable.mercante_face_31,
    R.drawable.mercante_face_32, R.drawable.mercante_face_33, R.drawable.mercante_face_34, R.drawable.mercante_face_35,
    R.drawable.mercante_face_36, R.drawable.mercante_face_37, R.drawable.mercante_face_38, R.drawable.mercante_face_39,
)

@Composable
private fun Figure(
    card: Int?, width: Dp, red: Boolean = false, withName: Boolean = false,
    selected: Boolean = false, onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(width / 10)
    val ink = if (red) Color(0xFF893830) else Color(0xFF294E68)
    val paper = Color(0xFFFAEFD7)
    val label = if (card != null) stringArrayResource(R.array.mercante_faces)[card] else stringResource(R.string.mercante_card_back)
    Column(
        Modifier.size(width, width * 1.5f).clip(shape)
            .background(if (card != null) paper else ink)
            .border(if (selected) 3.dp else 1.dp, if (selected) Color(0xFFB88024) else ink, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .then(if (withName && card != null) Modifier else Modifier.semantics { contentDescription = label })
            .padding((width / 15).coerceIn(2.dp, 4.dp)),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (card != null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                Image(painterResource(faces[card]), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                if (withName) {
                    Box(
                        Modifier.padding(bottom = 2.dp).size((width / 4).coerceIn(11.dp, 15.dp))
                            .background(paper, RoundedCornerShape(50)).clearAndSetSemantics {},
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            (card + 1).toString(), color = ink, fontFamily = TitleFont,
                            fontSize = 9.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (withName) Text(
                label, color = ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall, fontFamily = TitleFont, fontWeight = FontWeight.Bold,
                fontSize = (width.value / 5).coerceIn(9f, 12f).sp, lineHeight = 11.sp,
            )
        } else {
            Box(
                Modifier.fillMaxSize().border(1.dp, Color(0xFFDFCAA2), RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center,
            ) { Text("✧", color = Color(0xFFDFCAA2), style = MaterialTheme.typography.titleLarge) }
        }
    }
}

@Composable
fun MercanteFan() {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(0, 22, 29).forEach { Figure(it, 24.dp) }
    }
}

@Composable
fun MercanteSetupScreen(
    initial: TableSetup, canResume: Boolean, onBack: () -> Unit, onResume: () -> Unit,
    onRules: () -> Unit, onStart: (TableSetup) -> Unit,
) {
    var players by rememberSaveable { mutableIntStateOf(initial.players) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty.coerceIn(1, 3)) }
    PageScaffold(stringResource(R.string.mercante_title), onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(0, 22, 29).forEach { Figure(it, 46.dp, withName = true) }
        }
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.mercante_setup), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.mercante_choose_players), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (count in 3..8) FilterChip(players == count, { players = count }, label = { Text(count.toString()) })
            }
            Text(stringResource(TableR.string.table_setup_difficulty), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (level in 1..3) FilterChip(difficulty == level, { difficulty = level }, label = { Text(difficultyName(level)) })
            }
            Button(
                { onStart(initial.copy(difficulty = difficulty, players = players, config = MercanteGame.encode(MercanteConfig(players)))) },
                Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.mercante_play)) }
            if (canResume) OutlinedButton(onResume, Modifier.fillMaxWidth()) { Text(stringResource(R.string.mercante_resume)) }
            OutlinedButton(onRules, Modifier.fillMaxWidth()) { Text(stringResource(R.string.mercante_rules)) }
        }
    }
}

@Composable
fun MercanteRulesText() = RulesSections(listOf(
    R.string.mercante_rules_auction_title to R.string.mercante_rules_auction,
    R.string.mercante_rules_draw_title to R.string.mercante_rules_draw,
    R.string.mercante_rules_deck_title to R.string.mercante_rules_deck,
))

@Composable
fun MercanteTableScreen(
    model: MercanteViewModel, theme: TableTheme, onExit: () -> Unit, onRematch: (TableSetup) -> Unit,
) {
    val ui by model.table.collectAsStateWithLifecycle()
    val table: @Composable () -> Unit = {
        TableFrame(
            theme, ui, MERCANTE_GAME_ID, stringResource(R.string.mercante_rules), { MercanteRulesText() },
            onExit, { model.abandon(onExit) },
        ) { menu, _ ->
            val view = ui.view ?: return@TableFrame
            var showTrade by rememberSaveable { mutableStateOf(false) }
            var showHands by rememberSaveable { mutableStateOf(false) }
            var showEliminated by rememberSaveable { mutableStateOf(false) }
            val lot = view.lot
            val players = view.hands.size
            val wallet = view.chips[view.me]
            var bid by remember(lot?.number, view.minimumBid) { mutableIntStateOf(view.minimumBid) }
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mercante_title), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.mercante_pot, view.pot), style = MaterialTheme.typography.labelLarge)
                    }
                    Text(chipCount(wallet), style = MaterialTheme.typography.labelLarge)
                    IconButton(menu) { Icon(CircoloIcons.Menu, stringResource(R.string.mercante_menu)) }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (lot != null) {
                        Text(stringResource(R.string.mercante_lot, lot.number, lot.total), style = MaterialTheme.typography.titleLarge)
                        if (lot.shown.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                lot.shown.forEach { Figure(it, 62.dp, withName = true) }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                repeat(lot.count ?: 1) { Figure(null, 58.dp) }
                            }
                            Text(lot.count?.let { pluralStringResource(R.plurals.mercante_blind_lot, it, it) }
                                ?: stringResource(R.string.mercante_unknown_lot))
                        }
                        val leader = view.leader
                        Text(
                            if (leader == null) stringResource(R.string.mercante_no_bid)
                            else stringResource(R.string.mercante_bid_status, seatName(leader, players, false), view.minimumBid - 1),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        when {
                            view.turn == view.me -> Text(stringResource(TableR.string.table_turn_yours))
                            view.turn >= 0 -> Text(stringResource(R.string.mercante_turn, seatName(view.turn, players, false)))
                        }
                    } else {
                        if (!ui.finished) {
                            if (view.turn >= 0 && view.turn != view.me) {
                                Text(stringResource(R.string.mercante_turn, seatName(view.turn, players, false)))
                            }
                            Text(pluralStringResource(R.plurals.mercante_elimination, view.toEliminate, view.toEliminate),
                                style = MaterialTheme.typography.titleLarge)
                            if (view.eliminated.isEmpty()) {
                                Text(stringResource(R.string.mercante_no_elimination))
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Figure(view.eliminated.last(), 58.dp, red = true, withName = true)
                                    Text(stringResource(R.string.mercante_last_eliminated))
                                }
                            }
                        }
                        Text(stringResource(R.string.mercante_prizes), style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            view.amounts.forEachIndexed { index, amount ->
                                val prize = view.prizes.getOrNull(index)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = theme.onTable.copy(alpha = 0.08f),
                                    contentColor = theme.onTable,
                                ) {
                                    Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Figure(prize?.card, 48.dp, red = true, withName = prize != null)
                                        Text(
                                            if (prize == null) chipCount(amount)
                                            else stringResource(R.string.mercante_prize_winner, seatName(prize.seat, players, false), amount),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (ui.finished) {
                        val winner = view.chips.indices.maxBy { view.chips[it] }
                        Text(
                            when {
                                wallet < view.chips[winner] ->
                                    stringResource(R.string.mercante_final_loss, seatName(winner, players, false))
                                view.chips.count { it == wallet } > 1 -> stringResource(R.string.mercante_final_tie)
                                else -> stringResource(R.string.mercante_final_win)
                            },
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    if (lot != null) view.lastAuction?.let { result ->
                        Text(
                            result.seat?.let { stringResource(R.string.mercante_sold, seatName(it, players, false), chipCount(result.price)) }
                                ?: stringResource(R.string.mercante_unsold),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(stringResource(R.string.mercante_your_cards), style = MaterialTheme.typography.titleMedium)
                    Figures(view.hands[view.me], 54.dp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TableOutlinedButton(stringResource(R.string.mercante_table_cards), theme, { showHands = !showHands })
                        if (view.eliminated.isNotEmpty()) {
                            TableOutlinedButton(stringResource(R.string.mercante_eliminated), theme, { showEliminated = !showEliminated })
                        }
                    }
                    if (showHands || ui.finished) for (seat in view.hands.indices.filter { it != view.me }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(seatName(seat, players, false), style = MaterialTheme.typography.titleSmall)
                            Text(chipCount(view.chips[seat]), style = MaterialTheme.typography.bodySmall)
                        }
                        if (view.hands[seat].isNotEmpty()) Figures(view.hands[seat], 48.dp)
                    }
                    if (showEliminated) Figures(view.eliminated.asReversed(), 42.dp, red = true)
                }
                HorizontalDivider(color = theme.onTable.copy(alpha = 0.25f))
                FlowRow(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    when {
                        ui.finished -> {
                            if (LocalTableSeats.current.role != SharedRole.GUEST) {
                                TableButton(stringResource(R.string.mercante_rematch), theme, { ui.setup?.let(onRematch) })
                            }
                            TableOutlinedButton(stringResource(R.string.mercante_exit), theme, onExit)
                        }
                        lot != null && view.turn == view.me -> {
                            if (view.minimumBid <= wallet) {
                                CounterButton("−", R.string.mercante_less, ui.myTurn && bid > view.minimumBid, theme) { bid-- }
                                TableButton(stringResource(R.string.mercante_bid, bid), theme, { model.play(MercanteAction.Bid(bid)) },
                                    enabled = ui.myTurn)
                                CounterButton("+", R.string.mercante_more, ui.myTurn && bid < wallet, theme) { bid++ }
                            }
                            TableOutlinedButton(stringResource(R.string.mercante_pass), theme,
                                { model.play(MercanteAction.Pass) }, enabled = ui.myTurn)
                        }
                        lot == null && view.turn == view.me -> {
                            TableButton(
                                stringResource(if (view.toEliminate > 0) R.string.mercante_reveal else R.string.mercante_reveal_prize),
                                theme, { model.play(MercanteAction.Reveal) }, enabled = ui.myTurn,
                            )
                            if (view.allowBotTrades && view.hands.any { it.isNotEmpty() }) {
                                TableOutlinedButton(stringResource(R.string.mercante_trade), theme, { showTrade = true }, enabled = ui.myTurn)
                            }
                        }
                    }
                }
                when (ui.events.lastOrNull()) {
                    MercanteEvent.TRADED -> Text(stringResource(R.string.mercante_trade_accepted), Modifier.padding(bottom = 6.dp))
                    MercanteEvent.DECLINED -> Text(stringResource(R.string.mercante_trade_declined), Modifier.padding(bottom = 6.dp))
                    else -> Unit
                }
            }
            if (showTrade && view.allowBotTrades && !ui.finished) TradeDialog(view, { showTrade = false }) { action ->
                showTrade = false
                model.play(action)
            }
        }
    }
    if (LocalTableSeats.current.role == null) NamedSeats(ui.names, table) else table()
}

@Composable
private fun chipCount(amount: Int) = pluralStringResource(R.plurals.mercante_chips, amount, amount)

@Composable
private fun Figures(cards: List<Int>, width: Dp, red: Boolean = false) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        cards.forEach { Figure(it, width, red = red, withName = width >= 48.dp) }
    }
}

@Composable
private fun CounterButton(symbol: String, label: Int, enabled: Boolean, theme: TableTheme, change: () -> Unit) {
    val description = stringResource(label)
    TableOutlinedButton(symbol, theme, change, Modifier.semantics { contentDescription = description }, enabled)
}

private enum class TradeMode { BUY, SELL, SWAP }

@Composable
private fun TradeDialog(view: MercanteView, onDismiss: () -> Unit, onTrade: (MercanteAction.Trade) -> Unit) {
    var mode by rememberSaveable { mutableStateOf(TradeMode.BUY) }
    var other by rememberSaveable { mutableIntStateOf(1) }
    var give by rememberSaveable { mutableStateOf<Int?>(null) }
    var receive by rememberSaveable { mutableStateOf<Int?>(null) }
    var price by rememberSaveable { mutableIntStateOf(1) }
    val cash = if (mode == TradeMode.BUY) view.chips[0] else view.chips[other]
    val possible = when (mode) {
        TradeMode.BUY -> receive in view.hands[other] && price <= cash
        TradeMode.SELL -> give in view.hands[0] && price <= cash
        TradeMode.SWAP -> give in view.hands[0] && receive in view.hands[other]
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mercante_trade)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for ((option, name) in listOf(TradeMode.BUY to R.string.mercante_trade_buy,
                        TradeMode.SELL to R.string.mercante_trade_sell, TradeMode.SWAP to R.string.mercante_trade_swap)) {
                        FilterChip(mode == option, { mode = option; price = 1 }, label = { Text(stringResource(name)) })
                    }
                }
                Text(stringResource(R.string.mercante_trade_person))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (seat in 1 until view.hands.size) FilterChip(
                        other == seat, { other = seat; receive = null; price = 1 },
                        label = { Text(seatName(seat, view.hands.size, false)) },
                    )
                }
                if (mode != TradeMode.BUY) {
                    Text(stringResource(R.string.mercante_trade_give))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        view.hands[0].forEach { card -> Figure(card, 48.dp, withName = true, selected = give == card, onClick = { give = card }) }
                    }
                }
                if (mode != TradeMode.SELL) {
                    Text(stringResource(R.string.mercante_trade_receive))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        view.hands[other].forEach { card -> Figure(card, 48.dp, withName = true, selected = receive == card, onClick = { receive = card }) }
                    }
                }
                if (mode != TradeMode.SWAP) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ price-- }, enabled = price > 1) { Text("−") }
                        Text(chipCount(price.coerceAtMost(cash)))
                        TextButton({ price++ }, enabled = price < cash) { Text("+") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                {
                    onTrade(when (mode) {
                        TradeMode.BUY -> MercanteAction.Trade(other, null, receive, price)
                        TradeMode.SELL -> MercanteAction.Trade(other, give, null, -price)
                        TradeMode.SWAP -> MercanteAction.Trade(other, give, receive)
                    })
                }, enabled = possible,
            ) { Text(stringResource(R.string.mercante_trade_propose)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.mercante_trade_cancel)) } },
    )
}
