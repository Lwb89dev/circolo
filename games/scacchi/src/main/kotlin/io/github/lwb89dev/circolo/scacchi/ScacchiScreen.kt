package io.github.lwb89dev.circolo.scacchi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.board.BoardDifficultyPicker
import io.github.lwb89dev.circolo.board.BoardFinishCard
import io.github.lwb89dev.circolo.board.BoardGeometry
import io.github.lwb89dev.circolo.board.BoardPieceArt
import io.github.lwb89dev.circolo.board.BoardSidePicker
import io.github.lwb89dev.circolo.board.BoardStyle
import io.github.lwb89dev.circolo.board.BoardStyleDialog
import io.github.lwb89dev.circolo.board.BoardStylePicker
import io.github.lwb89dev.circolo.board.BoardTopBar
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.Cue
import io.github.lwb89dev.circolo.design.LocalTableFeedback
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.table.ActionRow
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.NamedSeats
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.SeatLabel
import io.github.lwb89dev.circolo.table.StatusLine
import io.github.lwb89dev.circolo.table.TableFrame
import io.github.lwb89dev.circolo.table.TableOutlinedButton
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.difficultyName
import io.github.lwb89dev.circolo.table.seatName
import io.github.lwb89dev.circolo.table.R as TableR
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ScacchiFan() {
    Box(Modifier.size(78.dp, 54.dp), contentAlignment = Alignment.Center) {
        Image(
            painterResource(BoardStyle.ENDGRAIN_WALNUT_MAPLE.squareDrawable),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(66.dp, 46.dp).clip(RoundedCornerShape(6.dp)),
        )
        Image(
            painterResource(BoardPieceArt.chess('n', white = false)),
            contentDescription = null,
            modifier = Modifier.size(40.dp).offset(x = (-16).dp, y = (-2).dp),
        )
        Image(
            painterResource(BoardPieceArt.chess('k', white = true)),
            contentDescription = null,
            modifier = Modifier.size(46.dp).offset(x = 12.dp, y = (-4).dp),
        )
    }
}

@Composable
fun ScacchiSetupScreen(
    initial: TableSetup,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (TableSetup) -> Unit,
) {
    val decoded = remember(initial.config) { ScacchiGame.decode(initial.config) }
    var style by rememberSaveable { mutableStateOf(decoded.boardStyle) }
    var humanWhite by rememberSaveable { mutableStateOf(decoded.humanWhite) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty.coerceIn(1, 7)) }
    val shared = LocalTableSeats.current.role != null

    val levelDetails = listOf(
        stringResource(R.string.scacchi_level_1),
        stringResource(R.string.scacchi_level_2),
        stringResource(R.string.scacchi_level_3),
        stringResource(R.string.scacchi_level_4),
        stringResource(R.string.scacchi_level_5),
        stringResource(R.string.scacchi_level_6),
        stringResource(R.string.scacchi_level_7),
    )

    PageScaffold(stringResource(R.string.scacchi_title), onBack) {
        Text(stringResource(R.string.scacchi_tagline), style = MaterialTheme.typography.bodyLarge)
        if (canResume && !shared) {
            CircoloButton(
                stringResource(TableR.string.table_setup_resume),
                onResume,
                Modifier.fillMaxWidth().padding(top = 14.dp).testTag("resume"),
            )
            Text(
                stringResource(TableR.string.table_setup_replaces),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        CircoloOutlinedButton(
            stringResource(TableR.string.table_setup_rules),
            onRules,
            Modifier.fillMaxWidth().padding(top = 10.dp).testTag("setup-rules"),
        )

        BoardStylePicker(selected = style, backgammon = false, onSelect = { style = it })
        if (!shared) {
            BoardSidePicker(humanWhite = humanWhite, onSelect = { humanWhite = it })
        }
        BoardDifficultyPicker(selected = difficulty, details = levelDetails, onSelect = { difficulty = it })

        CircoloButton(
            stringResource(if (shared) TableR.string.table_setup_open_table else TableR.string.table_setup_start),
            {
                onStart(
                    initial.copy(
                        difficulty = difficulty,
                        players = 2,
                        config = ScacchiGame.encode(ScacchiConfig(boardStyle = style, humanWhite = humanWhite)),
                    ),
                )
            },
            Modifier.fillMaxWidth().padding(top = 20.dp).testTag("start"),
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
fun ScacchiRulesText() = RulesSections(
    listOf(
        R.string.scacchi_rules_goal_title to R.string.scacchi_rules_goal,
        R.string.scacchi_rules_pieces_title to R.string.scacchi_rules_pieces,
        R.string.scacchi_rules_special_title to R.string.scacchi_rules_special,
        R.string.scacchi_rules_draws_title to R.string.scacchi_rules_draws,
    ),
)

@Composable
fun ScacchiTableScreen(
    model: ScacchiViewModel,
    theme: TableTheme,
    assistant: Boolean,
    onExit: () -> Unit,
    onRematch: (TableSetup) -> Unit,
) {
    val ui by model.table.collectAsStateWithLifecycle()
    val view = ui.view
    val feedback = LocalTableFeedback.current

    var activeStyle by rememberSaveable(ui.setup?.config?.toString()) {
        mutableStateOf(view?.boardStyle ?: BoardStyle.ENDGRAIN_WALNUT_MAPLE)
    }
    LaunchedEffect(view?.boardStyle) {
        if (view != null) activeStyle = view.boardStyle
    }

    var showStyleDialog by remember { mutableStateOf(false) }
    var selectedSquare by remember { mutableStateOf<Int?>(null) }
    var pendingPromotions by remember { mutableStateOf<List<ScacchiMove>>(emptyList()) }

    LaunchedEffect(view?.moveHistoryUci?.size, ui.myTurn) {
        selectedSquare = null
        pendingPromotions = emptyList()
    }

    NamedSeats(ui.names) {
        TableFrame(
            theme = theme,
            ui = ui,
            deckId = SCACCHI_GAME_ID,
            rulesTitle = stringResource(R.string.scacchi_rules_title),
            rules = { ScacchiRulesText() },
            onExit = onExit,
            onAbandon = { model.abandon(onExit) },
        ) { openMenu, _ ->
            if (view == null) return@TableFrame

            val myColorWhite = (view.me == 0) == view.humanWhite
            val flipped = !myColorWhite
            val oppSeat = 1 - view.me
            val diffLabel = ui.setup?.let { difficultyName(it.difficulty.coerceIn(1, 7)) } ?: ""
            val styleTitle = stringResource(activeStyle.titleRes)

            val legalMoves = if (ui.myTurn) view.legalMoves else emptyList()
            val movableSources = remember(legalMoves) { legalMoves.map { it.from }.toSet() }
            val movesForSelected = remember(legalMoves, selectedSquare) {
                selectedSquare?.let { s -> legalMoves.filter { it.from == s } }.orEmpty()
            }
            val advisedMove = (ui.advice as? ScacchiAction.Play)?.move

            val matWhite = materialScore(view.capturedByWhite)
            val matBlack = materialScore(view.capturedByBlack)
            val myMatLead = if (myColorWhite) matWhite - matBlack else matBlack - matWhite

            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp, vertical = 4.dp).testTag("scacchi-table"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                BoardTopBar(
                    title = stringResource(R.string.scacchi_title),
                    subtitle = if (diffLabel.isNotEmpty()) "$diffLabel · $styleTitle" else styleTitle,
                    theme = theme,
                    onMenu = openMenu,
                    onSwitchStyle = { showStyleDialog = true },
                )

                // Opponent seat & captured pieces
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SeatLabel(
                        name = seatName(oppSeat, 2),
                        active = view.end == null && view.activeSeat == oppSeat,
                        theme = theme,
                    )
                    CapturedChessRow(
                        captured = if (myColorWhite) view.capturedByBlack else view.capturedByWhite,
                        whitePieces = myColorWhite,
                        advantage = (-myMatLead).coerceAtLeast(0),
                        theme = theme,
                    )
                }

                // 8x8 Realistic Chessboard with 3D Staunton pieces
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ScacchiBoardCanvas(
                        board = view.board,
                        style = activeStyle,
                        flipped = flipped,
                        selectedSquare = selectedSquare,
                        lastMove = view.lastMove,
                        checkedKingSquare = view.checkedKingSquare,
                        movesForSelected = movesForSelected,
                        advisedMove = advisedMove,
                        onTapSquare = { sq ->
                            if (!ui.myTurn) return@ScacchiBoardCanvas
                            val toMatches = movesForSelected.filter { it.to == sq }
                            if (toMatches.isNotEmpty()) {
                                if (toMatches.size > 1 && toMatches[0].promotion != null) {
                                    pendingPromotions = toMatches
                                } else {
                                    feedback.play(Cue.PLACE)
                                    selectedSquare = null
                                    model.play(ScacchiAction.Play(toMatches[0]))
                                }
                            } else if (sq in movableSources) {
                                feedback.play(Cue.SELECT)
                                selectedSquare = if (selectedSquare == sq) null else sq
                            } else {
                                selectedSquare = null
                            }
                        },
                    )
                }

                // Player seat & captured pieces
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SeatLabel(
                        name = seatName(view.me, 2),
                        active = view.end == null && view.activeSeat == view.me,
                        theme = theme,
                    )
                    CapturedChessRow(
                        captured = if (myColorWhite) view.capturedByWhite else view.capturedByBlack,
                        whitePieces = !myColorWhite,
                        advantage = myMatLead.coerceAtLeast(0),
                        theme = theme,
                    )
                }

                // Status / finish banner
                val end = view.end
                if (end != null) {
                    val headline = when (end.winnerSeat) {
                        view.me -> stringResource(TableR.string.table_match_won)
                        null -> stringResource(TableR.string.table_match_drawn)
                        else -> stringResource(TableR.string.table_match_lost)
                    }
                    val detail = when (end.reason) {
                        ScacchiOutcomeReason.CHECKMATE -> stringResource(R.string.scacchi_end_checkmate)
                        ScacchiOutcomeReason.STALEMATE -> stringResource(R.string.scacchi_end_stalemate)
                        ScacchiOutcomeReason.DRAW_FIFTY_MOVES -> stringResource(R.string.scacchi_end_fifty)
                        ScacchiOutcomeReason.DRAW_REPETITION -> stringResource(R.string.scacchi_end_repetition)
                        ScacchiOutcomeReason.DRAW_INSUFFICIENT_MATERIAL -> stringResource(R.string.scacchi_end_insufficient)
                    }
                    BoardFinishCard(
                        headline = headline,
                        detail = detail,
                        theme = theme,
                        onRematch = {
                            val current = ui.setup ?: return@BoardFinishCard
                            onRematch(current.copy(config = ScacchiGame.encode(ScacchiGame.decode(current.config).copy(boardStyle = activeStyle))))
                        },
                        onExit = onExit,
                    )
                } else {
                    val statusText = when {
                        ui.thinking != null -> stringResource(TableR.string.table_thinking, seatName(oppSeat, 2))
                        ui.myTurn && view.inCheck -> stringResource(R.string.scacchi_status_check_yours)
                        view.inCheck -> stringResource(R.string.scacchi_status_check_other, seatName(oppSeat, 2))
                        ui.myTurn -> stringResource(TableR.string.table_turn_yours)
                        else -> stringResource(TableR.string.table_turn_other, seatName(oppSeat, 2))
                    }
                    StatusLine(statusText, theme, mine = ui.myTurn, framed = view.inCheck && ui.myTurn)
                    if (assistant && LocalTableSeats.current.role == null) {
                        ActionRow {
                            TableOutlinedButton(
                                text = stringResource(TableR.string.table_button_advice),
                                theme = theme,
                                onClick = { model.requestAdvice() },
                                enabled = ui.myTurn && !ui.advising,
                                modifier = Modifier.testTag("advice"),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showStyleDialog) {
        BoardStyleDialog(
            selected = activeStyle,
            backgammon = false,
            onSelect = { activeStyle = it },
            onDismiss = { showStyleDialog = false },
        )
    }

    if (pendingPromotions.isNotEmpty() && view != null) {
        val isWhite = view.whiteTurn
        AlertDialog(
            onDismissRequest = { pendingPromotions = emptyList() },
            title = { Text(stringResource(R.string.scacchi_promote_title)) },
            text = {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    for (promoMove in pendingPromotions) {
                        val ch = promoMove.promotion ?: 'q'
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            tonalElevation = 2.dp,
                            modifier = Modifier.clickable {
                                feedback.play(Cue.PLACE)
                                selectedSquare = null
                                pendingPromotions = emptyList()
                                model.play(ScacchiAction.Play(promoMove))
                            },
                        ) {
                            Image(
                                painter = painterResource(BoardPieceArt.chess(ch, isWhite)),
                                contentDescription = ch.toString(),
                                modifier = Modifier.size(62.dp).padding(4.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton({ pendingPromotions = emptyList() }) {
                    Text(stringResource(TableR.string.table_button_cancel))
                }
            },
        )
    }
}

private fun materialScore(captured: List<Int>): Int = captured.sumOf {
    when (it) {
        CHESS_PAWN -> 1
        CHESS_KNIGHT, CHESS_BISHOP -> 3
        CHESS_ROOK -> 5
        CHESS_QUEEN -> 9
        else -> 0
    }
}

@Composable
private fun CapturedChessRow(captured: List<Int>, whitePieces: Boolean, advantage: Int, theme: TableTheme) {
    val sorted = remember(captured) { captured.sortedByDescending { it } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        sorted.take(10).forEach { pt ->
            Image(
                painterResource(BoardPieceArt.chess(chessPieceChar(pt), whitePieces)),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
        if (advantage > 0) {
            Text(
                "+$advantage",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = theme.accent,
                modifier = Modifier.padding(start = 3.dp),
            )
        }
    }
}

@Composable
private fun ScacchiBoardCanvas(
    board: List<Int>,
    style: BoardStyle,
    flipped: Boolean,
    selectedSquare: Int?,
    lastMove: ScacchiMove?,
    checkedKingSquare: Int?,
    movesForSelected: List<ScacchiMove>,
    advisedMove: ScacchiMove?,
    onTapSquare: (Int) -> Unit,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .aspectRatio(1f, matchHeightConstraintsFirst = false),
        contentAlignment = Alignment.Center,
    ) {
        val boardSize = minOf(maxWidth, maxHeight)
        val borderDp = boardSize * BoardGeometry.SQUARE_BORDER_FRAC
        val innerDp = boardSize * BoardGeometry.SQUARE_INNER_FRAC
        val cellDp = innerDp / 8f

        fun toDisplayRow(r: Int) = if (flipped) 7 - r else r
        fun toDisplayCol(c: Int) = if (flipped) 7 - c else c

        val destSet = remember(movesForSelected) { movesForSelected.map { it.to }.toSet() }

        Box(Modifier.size(boardSize)) {
            // Realistic JS-rendered board texture (bottom-right h1 is LIGHT for Chess!)
            Image(
                painter = painterResource(style.squareDrawable),
                contentDescription = stringResource(style.titleRes),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
            )

            // File (a..h) & rank (1..8) coordinates cleanly inlaid inside the frame border
            for (i in 0..7) {
                val fileChar = ('a' + if (flipped) 7 - i else i).toString()
                val rankChar = (if (flipped) i + 1 else 8 - i).toString()
                Text(
                    fileChar,
                    color = style.coordinateColor.copy(alpha = 0.88f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .offset(x = borderDp + cellDp * i, y = boardSize - borderDp)
                        .size(cellDp, borderDp),
                )
                Box(
                    Modifier.offset(x = 0.dp, y = borderDp + cellDp * i).size(borderDp, cellDp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        rankChar,
                        color = style.coordinateColor.copy(alpha = 0.88f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Inner 8x8 playing area
            Box(Modifier.offset(borderDp, borderDp).size(innerDp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val cellPx = size.width / 8f

                    fun centerOf(sq: Int): Offset {
                        val dr = toDisplayRow(sq / 8)
                        val dc = toDisplayCol(sq % 8)
                        return Offset((dc + 0.5f) * cellPx, (dr + 0.5f) * cellPx)
                    }

                    // Last move highlight
                    lastMove?.let { m ->
                        for (sq in listOf(m.from, m.to)) {
                            val dr = toDisplayRow(sq / 8)
                            val dc = toDisplayCol(sq % 8)
                            drawRect(
                                color = Color(0x55E9C46A),
                                topLeft = Offset(dc * cellPx, dr * cellPx),
                                size = androidx.compose.ui.geometry.Size(cellPx, cellPx),
                            )
                        }
                    }

                    // Checked king crimson radial glow
                    checkedKingSquare?.let { kSq ->
                        val c = centerOf(kSq)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xD8E02828), Color(0x66C81818), Color.Transparent),
                                center = c,
                                radius = cellPx * 0.58f,
                            ),
                            radius = cellPx * 0.58f,
                            center = c,
                        )
                    }

                    // Selected square glow
                    selectedSquare?.let { sel ->
                        val dr = toDisplayRow(sel / 8)
                        val dc = toDisplayCol(sel % 8)
                        drawRect(
                            color = Color(0x70F4C44E),
                            topLeft = Offset(dc * cellPx, dr * cellPx),
                            size = androidx.compose.ui.geometry.Size(cellPx, cellPx),
                        )
                    }

                    // Advice move arrow
                    advisedMove?.let { adv ->
                        val s = centerOf(adv.from)
                        val e = centerOf(adv.to)
                        drawLine(
                            color = Color(0xDD48C78E),
                            start = s,
                            end = e,
                            strokeWidth = cellPx * 0.12f,
                            cap = StrokeCap.Round,
                        )
                        drawCircle(
                            color = Color(0xDD48C78E),
                            radius = cellPx * 0.20f,
                            center = e,
                        )
                    }

                    // Legal destination dots / capture rings
                    for (dest in destSet) {
                        val c = centerOf(dest)
                        val occupied = board[dest] != CHESS_EMPTY
                        if (occupied) {
                            drawCircle(
                                color = Color(0xDDF4C44E),
                                radius = cellPx * 0.44f,
                                center = c,
                                style = Stroke(width = cellPx * 0.08f),
                            )
                        } else {
                            drawCircle(
                                color = Color(0xBBF4C44E),
                                radius = cellPx * 0.16f,
                                center = c,
                            )
                        }
                    }
                }

                // Touch squares & 3D Staunton pieces (z-ordered top-to-bottom for natural 3D overlap!)
                for (sq in 0 until 64) {
                    val r = sq / 8
                    val c = sq % 8
                    val dr = toDisplayRow(r)
                    val dc = toDisplayCol(c)
                    val piece = board[sq]
                    val isSel = sq == selectedSquare
                    val desc = buildString {
                        append(('a' + c))
                        append(8 - r)
                        if (piece != CHESS_EMPTY) {
                            append(if (piece > 0) ", white " else ", black ")
                            append(chessPieceChar(abs(piece)))
                        }
                    }

                    Box(
                        Modifier
                            .offset(cellDp * dc, cellDp * dr)
                            .size(cellDp)
                            .zIndex(dr.toFloat() + if (isSel) 10f else 0f)
                            .semantics { contentDescription = desc }
                            .clickable { onTapSquare(sq) }
                            .testTag("scacchi-sq-$sq"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (piece != CHESS_EMPTY) {
                            val lift = if (isSel) (-5).dp else (-2).dp
                            Image(
                                painter = painterResource(BoardPieceArt.chess(chessPieceChar(abs(piece)), piece > 0)),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(cellDp * 1.06f)
                                    .offset { IntOffset(0, lift.roundToPx()) }
                                    .graphicsLayer {
                                        val s = if (isSel) 1.08f else 1.0f
                                        scaleX = s
                                        scaleY = s
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}
