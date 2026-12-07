package io.github.lwb89dev.circolo.mahjong

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.design.CircoloIcons
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.NamedSeats
import io.github.lwb89dev.circolo.table.SharedRole
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.StatusLine
import io.github.lwb89dev.circolo.table.TableButton
import io.github.lwb89dev.circolo.table.TableFrame
import io.github.lwb89dev.circolo.table.TableOutlinedButton
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.difficultyName
import io.github.lwb89dev.circolo.table.seatName
import io.github.lwb89dev.circolo.table.R as TableR
import io.github.lwb89dev.circolo.design.TableTheme

private val tileImages = listOf(
    R.drawable.mahjong_tile_0, R.drawable.mahjong_tile_1, R.drawable.mahjong_tile_2, R.drawable.mahjong_tile_3,
    R.drawable.mahjong_tile_4, R.drawable.mahjong_tile_5, R.drawable.mahjong_tile_6, R.drawable.mahjong_tile_7,
    R.drawable.mahjong_tile_8, R.drawable.mahjong_tile_9, R.drawable.mahjong_tile_10, R.drawable.mahjong_tile_11,
    R.drawable.mahjong_tile_12, R.drawable.mahjong_tile_13, R.drawable.mahjong_tile_14, R.drawable.mahjong_tile_15,
    R.drawable.mahjong_tile_16, R.drawable.mahjong_tile_17, R.drawable.mahjong_tile_18, R.drawable.mahjong_tile_19,
    R.drawable.mahjong_tile_20, R.drawable.mahjong_tile_21, R.drawable.mahjong_tile_22, R.drawable.mahjong_tile_23,
    R.drawable.mahjong_tile_24, R.drawable.mahjong_tile_25, R.drawable.mahjong_tile_26, R.drawable.mahjong_tile_27,
    R.drawable.mahjong_tile_28, R.drawable.mahjong_tile_29, R.drawable.mahjong_tile_30, R.drawable.mahjong_tile_31,
    R.drawable.mahjong_tile_32, R.drawable.mahjong_tile_33, R.drawable.mahjong_tile_34, R.drawable.mahjong_tile_35,
    R.drawable.mahjong_tile_36, R.drawable.mahjong_tile_37, R.drawable.mahjong_tile_38, R.drawable.mahjong_tile_39,
    R.drawable.mahjong_tile_40, R.drawable.mahjong_tile_41,
)

@Composable
fun mahjongVariantName(variant: MahjongVariant): String = stringResource(
    if (variant == MahjongVariant.CHINESE) R.string.mahjong_chinese else R.string.mahjong_romagnolo,
)

@Composable
private fun tileName(tile: Int): String = if (tile < 27) {
    stringResource(R.string.mahjong_numbered, tile % 9 + 1, stringArrayResource(R.array.mahjong_suits)[tile / 9])
} else stringArrayResource(R.array.mahjong_specials)[tile - 27]

@Composable
private fun Tile(
    tile: Int?,
    width: Dp,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(5.dp)
    val rim = if (selected) Color(0xFFDBA546) else Color(0xFFCEC4A7)
    val height = width * 1.25f
    val label = if (tile != null) tileName(tile) else stringResource(R.string.mahjong_tile_back)
    Box(
        modifier.size(width, height).clip(shape)
            .background(if (tile == null) Color(0xFF547B70) else Color(0xFFFBF2DA))
            .border(if (selected) 2.dp else 1.dp, rim, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics { contentDescription = label }
            .padding(3.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (tile != null) {
            Image(painterResource(tileImages[tile]), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else {
            Box(
                Modifier.fillMaxSize().border(1.dp, Color(0xFF98BBAD), RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center,
            ) { Text("◆", color = Color(0xFFCEDFDA)) }
        }
    }
}

@Composable
fun MahjongFan() {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(0, 13, 31).forEach { Tile(it, 24.dp) }
    }
}

@Composable
fun MahjongSetupScreen(
    initial: TableSetup, canResume: Boolean, onBack: () -> Unit, onResume: () -> Unit,
    onRules: () -> Unit, onStart: (TableSetup) -> Unit,
) {
    var variant by rememberSaveable { mutableStateOf(MahjongGame.decode(initial.config).variant) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty.coerceIn(1, 3)) }
    PageScaffold(stringResource(R.string.mahjong_title), onBack) {
        MahjongFan()
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MahjongVariant.entries.forEach { candidate ->
                FilterChip(variant == candidate, { variant = candidate }, label = { Text(mahjongVariantName(candidate)) })
                Text(
                    stringResource(if (candidate == MahjongVariant.CHINESE) R.string.mahjong_chinese_setup else R.string.mahjong_romagnolo_setup),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(stringResource(TableR.string.table_setup_difficulty), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (level in 1..3) FilterChip(difficulty == level, { difficulty = level }, label = { Text(difficultyName(level)) })
            }
            Button({ onStart(initial.copy(difficulty = difficulty, config = MahjongGame.encode(MahjongConfig(variant)))) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mahjong_play))
            }
            if (canResume) OutlinedButton(onResume, Modifier.fillMaxWidth()) { Text(stringResource(R.string.mahjong_resume)) }
            OutlinedButton(onRules, Modifier.fillMaxWidth()) { Text(stringResource(R.string.mahjong_rules)) }
        }
    }
}

@Composable
fun MahjongRulesText() = RulesSections(listOf(
    R.string.mahjong_rules_goal_title to R.string.mahjong_rules_goal,
    R.string.mahjong_chinese to R.string.mahjong_rules_chinese,
    R.string.mahjong_romagnolo to R.string.mahjong_rules_romagnolo,
    R.string.mahjong_rules_tiles_title to R.string.mahjong_rules_tiles,
))

@Composable
fun MahjongTableScreen(
    model: MahjongViewModel, theme: TableTheme, onExit: () -> Unit, onRematch: (TableSetup) -> Unit,
) {
    val ui by model.table.collectAsStateWithLifecycle()
    val table: @Composable () -> Unit = {
        TableFrame(
            theme, ui, MAHJONG_GAME_ID, stringResource(R.string.mahjong_rules), { MahjongRulesText() },
            onExit, { model.abandon(onExit) },
        ) { menu, _ ->
            val view = ui.view ?: return@TableFrame
            var selected by remember(view.hand, ui.myTurn) { mutableStateOf<Int?>(null) }
            var showTiles by rememberSaveable { mutableStateOf(false) }
            val claim = view.claim
            val discarding = view.legal.any { it is MahjongAction.Discard }
            val end = view.end
            val status = when {
                end?.doubleWin == true -> stringResource(R.string.mahjong_double_win)
                end?.winner != null -> stringResource(R.string.mahjong_winner, seatName(end.winner, 4, false))
                end != null -> stringResource(R.string.mahjong_draw)
                ui.myTurn && claim != null -> stringResource(R.string.mahjong_call_prompt)
                ui.myTurn -> stringResource(R.string.mahjong_discard_prompt)
                view.turn == view.me -> stringResource(TableR.string.table_turn_yours)
                view.turn >= 0 -> stringResource(R.string.mahjong_turn, seatName(view.turn, 4, false))
                else -> ""
            }
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(mahjongVariantName(view.variant), style = MaterialTheme.typography.titleMedium)
                        Text(pluralStringResource(R.plurals.mahjong_round, view.wallLeft, view.handNumber, view.wallLeft),
                            style = MaterialTheme.typography.bodySmall)
                        if (view.variant == MahjongVariant.CHINESE) {
                            Text(stringResource(R.string.mahjong_wind, tileName(27 + view.prevalentWind)),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    IconButton(menu) {
                        Icon(CircoloIcons.Menu, stringResource(R.string.mahjong_menu))
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (seat in 0..3) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = theme.onTable.copy(alpha = 0.08f),
                                contentColor = theme.onTable,
                                border = if (seat == view.turn) BorderStroke(1.dp, theme.accent) else null,
                            ) {
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text(stringResource(R.string.mahjong_seat, seatName(seat, 4, false), tileName(27 + view.winds[seat])),
                                        style = MaterialTheme.typography.labelLarge)
                                    Text(stringResource(R.string.mahjong_points, view.scores[seat]), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    (claim ?: view.lastDiscard)?.let { tile ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Tile(tile, 42.dp)
                            Text(if (claim != null) tileName(tile) else stringResource(R.string.mahjong_last_discard))
                        }
                    }
                    if (end != null) {
                        end.value?.let { value ->
                            Text(stringResource(
                                if (view.variant == MahjongVariant.CHINESE) R.string.mahjong_fan else R.string.mahjong_points, value.total,
                            ), style = MaterialTheme.typography.titleLarge)
                            val names = stringArrayResource(R.array.mahjong_fans)
                            value.patterns.forEach { (pattern, points) ->
                                Text(stringResource(R.string.mahjong_fan_line, names[pattern], points))
                            }
                        }
                        if (end.winner != null) for (seat in 0..3) {
                            Text(stringResource(R.string.mahjong_change, seatName(seat, 4, false), end.changes[seat]))
                        }
                        if (ui.finished) {
                            val winner = view.scores.indices.maxBy { view.scores[it] }
                            Text(
                                when {
                                    view.scores[view.me] < view.scores[winner] ->
                                        stringResource(R.string.mahjong_final_loss, seatName(winner, 4, false))
                                    view.scores.count { it == view.scores[winner] } > 1 -> stringResource(R.string.mahjong_final_tie)
                                    else -> stringResource(R.string.mahjong_final_win)
                                },
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                    }
                    TableOutlinedButton(stringResource(R.string.mahjong_table_tiles), theme, { showTiles = !showTiles })
                    if (showTiles || end?.winner != null) {
                        for (seat in 0..3) {
                            val tiles = view.seats[seat]
                            Text(stringResource(R.string.mahjong_seat, seatName(seat, 4, false), tileName(27 + view.winds[seat])),
                                style = MaterialTheme.typography.titleSmall)
                            if (tiles.hand != null) TileGroup(tiles.hand, 25.dp)
                            else Text(stringResource(R.string.mahjong_concealed_count, tiles.tileCount), style = MaterialTheme.typography.bodySmall)
                            if (tiles.melds.isNotEmpty() || tiles.flowers.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    tiles.melds.forEach { meld -> Row { meld.forEach { Tile(it, 22.dp) } } }
                                    Row { tiles.flowers.forEach { Tile(it, 22.dp) } }
                                }
                            }
                            if (showTiles && tiles.discards.isNotEmpty()) {
                                Text(stringResource(R.string.mahjong_discards), style = MaterialTheme.typography.bodySmall)
                                TileGroup(tiles.discards, 22.dp)
                            }
                        }
                    } else {
                        val mine = view.seats[view.me]
                        if (mine.melds.isNotEmpty() || mine.flowers.isNotEmpty()) {
                            Text(stringResource(R.string.mahjong_open_tiles), style = MaterialTheme.typography.labelMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                mine.melds.forEach { meld -> Row { meld.forEach { Tile(it, 22.dp) } } }
                                Row { mine.flowers.forEach { Tile(it, 22.dp) } }
                            }
                        }
                    }
                }
                StatusLine(status, theme, mine = ui.myTurn)
                if (end == null) {
                    val drawn = view.drawn
                    val sorted = if (drawn == null) view.hand else (view.hand - drawn) + drawn
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.mahjong_your_hand), style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            sorted.forEachIndexed { index, tile ->
                                Tile(tile, 38.dp, Modifier.padding(start = if (drawn != null && index == sorted.lastIndex) 5.dp else 0.dp),
                                    selected == index, onClick = if (ui.myTurn && discarding) ({ selected = index }) else null)
                            }
                        }
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (discarding && view.turn == view.me) {
                            val tile = selected?.let(sorted::getOrNull)
                            TableButton(stringResource(R.string.mahjong_discard), theme,
                                { tile?.let { model.play(MahjongAction.Discard(it)) } }, enabled = tile != null && ui.myTurn)
                        }
                        if (ui.myTurn) view.legal.filterNot { it is MahjongAction.Discard }.forEach { action ->
                            TableOutlinedButton(actionLabel(action), theme, { model.play(action) })
                        }
                    }
                } else if (ui.finished) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (LocalTableSeats.current.role != SharedRole.GUEST) {
                            TableButton(stringResource(R.string.mahjong_rematch), theme, { ui.setup?.let(onRematch) })
                        }
                        TableOutlinedButton(stringResource(R.string.mahjong_exit), theme, onExit)
                    }
                } else if (ui.pause != null) {
                    TableButton(stringResource(R.string.mahjong_continue), theme, model::proceed)
                }
            }
        }
    }
    if (LocalTableSeats.current.role == null) NamedSeats(ui.names, table) else table()
}


@Composable
private fun TileGroup(tiles: List<Int>, width: Dp) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        tiles.forEach { Tile(it, width) }
    }
}

@Composable
private fun actionLabel(action: MahjongAction): String = when (action) {
    MahjongAction.Win -> stringResource(R.string.mahjong_win)
    MahjongAction.Pass -> stringResource(R.string.mahjong_pass)
    MahjongAction.Pung -> stringResource(R.string.mahjong_pung)
    MahjongAction.ExposedKong -> stringResource(R.string.mahjong_kong)
    is MahjongAction.Chow -> stringResource(R.string.mahjong_chow,
        (action.middle - 1..action.middle + 1).joinToString("–") { (it % 9 + 1).toString() })
    is MahjongAction.ConcealedKong -> stringResource(R.string.mahjong_concealed_kong, tileName(action.tile))
    is MahjongAction.AddedKong -> stringResource(R.string.mahjong_added_kong, tileName(action.tile))
    else -> error("action is not shown as a button")
}
