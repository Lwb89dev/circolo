package io.github.lwb89dev.circolo.dama

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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
import kotlin.math.roundToInt

@Composable
fun DamaFan() {
    Box(Modifier.size(78.dp, 54.dp), contentAlignment = Alignment.Center) {
        Image(
            painterResource(BoardStyle.ENDGRAIN_WALNUT_MAPLE.squareDrawable),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(66.dp, 46.dp).clip(RoundedCornerShape(6.dp)),
        )
        Image(
            painterResource(BoardPieceArt.dama(king = false, white = true)),
            contentDescription = null,
            modifier = Modifier.size(34.dp).offset(x = (-16).dp, y = 4.dp),
        )
        Image(
            painterResource(BoardPieceArt.dama(king = true, white = false)),
            contentDescription = null,
            modifier = Modifier.size(38.dp).offset(x = 14.dp, y = (-3).dp),
        )
    }
}

@Composable
fun DamaSetupScreen(
    initial: TableSetup,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (TableSetup) -> Unit,
) {
    val decoded = remember(initial.config) { DamaGame.decode(initial.config) }
    var style by rememberSaveable { mutableStateOf(decoded.boardStyle) }
    var humanWhite by rememberSaveable { mutableStateOf(decoded.humanWhite) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty.coerceIn(1, 7)) }
    val shared = LocalTableSeats.current.role != null

    val levelDetails = listOf(
        stringResource(R.string.dama_level_1),
        stringResource(R.string.dama_level_2),
        stringResource(R.string.dama_level_3),
        stringResource(R.string.dama_level_4),
        stringResource(R.string.dama_level_5),
        stringResource(R.string.dama_level_6),
        stringResource(R.string.dama_level_7),
    )

    PageScaffold(stringResource(R.string.dama_title), onBack) {
        Text(stringResource(R.string.dama_tagline), style = MaterialTheme.typography.bodyLarge)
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
                        config = DamaGame.encode(DamaConfig(boardStyle = style, humanWhite = humanWhite)),
                    ),
                )
            },
            Modifier.fillMaxWidth().padding(top = 20.dp).testTag("start"),
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
fun DamaRulesText() = RulesSections(
    listOf(
        R.string.dama_rules_board_title to R.string.dama_rules_board,
        R.string.dama_rules_moves_title to R.string.dama_rules_moves,
        R.string.dama_rules_capture_title to R.string.dama_rules_capture,
        R.string.dama_rules_end_title to R.string.dama_rules_end,
    ),
)

@Composable
fun DamaTableScreen(
    model: DamaViewModel,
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

    LaunchedEffect(view?.moveCount, ui.myTurn) {
        selectedSquare = null
    }

    NamedSeats(ui.names) {
        TableFrame(
            theme = theme,
            ui = ui,
            deckId = DAMA_GAME_ID,
            rulesTitle = stringResource(R.string.dama_rules_title),
            rules = { DamaRulesText() },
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
            val mustCapture = legalMoves.isNotEmpty() && legalMoves[0].isCapture
            val movableSources = remember(legalMoves) { legalMoves.map { it.from }.toSet() }
            val movesForSelected = remember(legalMoves, selectedSquare) {
                selectedSquare?.let { s -> legalMoves.filter { it.from == s } }.orEmpty()
            }
            val advisedMove = (ui.advice as? DamaAction.Play)?.move

            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp, vertical = 4.dp).testTag("dama-table"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                BoardTopBar(
                    title = stringResource(R.string.dama_title),
                    subtitle = if (diffLabel.isNotEmpty()) "$diffLabel · $styleTitle" else styleTitle,
                    theme = theme,
                    onMenu = openMenu,
                    onSwitchStyle = { showStyleDialog = true },
                )

                // Opponent seat row + captured count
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
                    CapturedBadge(
                        whitePiece = myColorWhite,
                        count = if (myColorWhite) view.whiteCaptured else view.blackCaptured,
                        theme = theme,
                    )
                }

                // 8x8 Realistic Dama Board with 3D pieces
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    DamaBoardCanvas(
                        board = view.board,
                        style = activeStyle,
                        flipped = flipped,
                        selectedSquare = selectedSquare,
                        lastMove = view.lastMove,
                        movableSources = movableSources,
                        mustCapture = mustCapture,
                        movesForSelected = movesForSelected,
                        advisedMove = advisedMove,
                        onTapSquare = { sq ->
                            if (!ui.myTurn) return@DamaBoardCanvas
                            // Check if tapping a legal destination of the currently selected piece
                            val matchingDest = movesForSelected.filter { it.to == sq || (it.path.size > 2 && sq in it.path.drop(1)) }
                            if (matchingDest.isNotEmpty()) {
                                val chosen = matchingDest.firstOrNull { it.to == sq } ?: matchingDest.first()
                                feedback.play(Cue.PLACE)
                                selectedSquare = null
                                model.play(DamaAction.Play(chosen))
                            } else if (sq in movableSources) {
                                feedback.play(Cue.SELECT)
                                selectedSquare = if (selectedSquare == sq) null else sq
                            } else {
                                selectedSquare = null
                            }
                        },
                    )
                }

                // Player seat row + captured count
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
                    CapturedBadge(
                        whitePiece = !myColorWhite,
                        count = if (myColorWhite) view.blackCaptured else view.whiteCaptured,
                        theme = theme,
                    )
                }

                // Status & actions OR finish banner
                val end = view.end
                if (end != null) {
                    val headline = when (end.winnerSeat) {
                        view.me -> stringResource(TableR.string.table_match_won)
                        null -> stringResource(TableR.string.table_match_drawn)
                        else -> stringResource(TableR.string.table_match_lost)
                    }
                    val detail = when (end.reason) {
                        DamaOutcomeReason.NO_PIECES -> stringResource(R.string.dama_end_no_pieces)
                        DamaOutcomeReason.NO_MOVES -> stringResource(R.string.dama_end_no_moves)
                        DamaOutcomeReason.DRAW_REPETITION -> stringResource(R.string.dama_end_repetition)
                        DamaOutcomeReason.DRAW_FORTY_MOVES -> stringResource(R.string.dama_end_forty_moves)
                    }
                    BoardFinishCard(
                        headline = headline,
                        detail = detail,
                        theme = theme,
                        onRematch = {
                            val current = ui.setup ?: return@BoardFinishCard
                            onRematch(current.copy(config = DamaGame.encode(DamaGame.decode(current.config).copy(boardStyle = activeStyle))))
                        },
                        onExit = onExit,
                    )
                } else {
                    val statusText = when {
                        ui.thinking != null -> stringResource(TableR.string.table_thinking, seatName(oppSeat, 2))
                        ui.myTurn && mustCapture -> stringResource(R.string.dama_status_must_capture)
                        ui.myTurn -> stringResource(TableR.string.table_turn_yours)
                        else -> stringResource(TableR.string.table_turn_other, seatName(oppSeat, 2))
                    }
                    StatusLine(statusText, theme, mine = ui.myTurn)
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
}

@Composable
private fun CapturedBadge(whitePiece: Boolean, count: Int, theme: TableTheme) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Image(
            painterResource(BoardPieceArt.dama(king = false, white = whitePiece)),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Text("×$count", style = MaterialTheme.typography.labelMedium, color = theme.onTable)
    }
}

@Composable
private fun DamaBoardCanvas(
    board: List<Int>,
    style: BoardStyle,
    flipped: Boolean,
    selectedSquare: Int?,
    lastMove: DamaMove?,
    movableSources: Set<Int>,
    mustCapture: Boolean,
    movesForSelected: List<DamaMove>,
    advisedMove: DamaMove?,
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

        Box(Modifier.size(boardSize)) {
            // Realistic JS-rendered board texture rotated 90 deg so bottom-right is DARK (Italian Dama!)
            Image(
                painter = painterResource(style.squareDrawable),
                contentDescription = stringResource(style.titleRes),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .graphicsLayer { rotationZ = 90f },
            )

            // Inner 8x8 interactive layer
            Box(Modifier.offset(borderDp, borderDp).size(innerDp)) {
                // Highlight overlays (last move, mandatory capture sources, selected, advice path)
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

                    // Mandatory capture source rings
                    if (mustCapture && selectedSquare == null) {
                        for (sq in movableSources) {
                            drawCircle(
                                color = Color(0xDDF4C44E),
                                radius = cellPx * 0.44f,
                                center = centerOf(sq),
                                style = Stroke(width = cellPx * 0.07f),
                            )
                        }
                    }

                    // Advice path arrow
                    advisedMove?.let { adv ->
                        for (i in 0 until adv.path.size - 1) {
                            drawLine(
                                color = Color(0xDD48C78E),
                                start = centerOf(adv.path[i]),
                                end = centerOf(adv.path[i + 1]),
                                strokeWidth = cellPx * 0.11f,
                                cap = StrokeCap.Round,
                            )
                        }
                        drawCircle(
                            color = Color(0xDD48C78E),
                            radius = cellPx * 0.20f,
                            center = centerOf(adv.to),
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

                    // Legal destinations & multi-jump hops for selected piece
                    for (m in movesForSelected) {
                        for (i in 1 until m.path.size) {
                            val isFinal = i == m.path.size - 1
                            val pt = centerOf(m.path[i])
                            if (m.path.size > 2) {
                                drawLine(
                                    color = Color(0x99F4C44E),
                                    start = centerOf(m.path[i - 1]),
                                    end = pt,
                                    strokeWidth = cellPx * 0.06f,
                                    cap = StrokeCap.Round,
                                )
                            }
                            drawCircle(
                                color = if (isFinal) Color(0xCCF4C44E) else Color(0x88F4C44E),
                                radius = if (isFinal) cellPx * 0.18f else cellPx * 0.11f,
                                center = pt,
                            )
                        }
                    }
                }

                // Touch targets & 3D pieces
                for (sq in 0 until 64) {
                    val r = sq / 8
                    val c = sq % 8
                    if (!isPlayableDamaSquare(r, c)) continue
                    val dr = toDisplayRow(r)
                    val dc = toDisplayCol(c)
                    val piece = board[sq]
                    val isSel = sq == selectedSquare
                    val desc = buildString {
                        append(('a' + c))
                        append(8 - r)
                        when (piece) {
                            DAMA_WHITE_MAN -> append(", white man")
                            DAMA_WHITE_KING -> append(", white king")
                            DAMA_BLACK_MAN -> append(", black man")
                            DAMA_BLACK_KING -> append(", black king")
                        }
                    }

                    Box(
                        Modifier
                            .offset(cellDp * dc, cellDp * dr)
                            .size(cellDp)
                            .semantics { contentDescription = desc }
                            .clickable { onTapSquare(sq) }
                            .testTag("dama-sq-$sq"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (piece != DAMA_EMPTY) {
                            val isWhite = piece > 0
                            val isKing = piece == DAMA_WHITE_KING || piece == DAMA_BLACK_KING
                            val lift = if (isSel) (-4).dp else 0.dp
                            Image(
                                painter = painterResource(BoardPieceArt.dama(king = isKing, white = isWhite)),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(cellDp * 0.94f)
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
