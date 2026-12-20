package io.github.lwb89dev.circolo.backgammon

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.board.BoardDifficultyPicker
import io.github.lwb89dev.circolo.board.BoardFinishCard
import io.github.lwb89dev.circolo.board.BoardGeometry
import io.github.lwb89dev.circolo.board.BoardPieceArt
import io.github.lwb89dev.circolo.board.BoardStyle
import io.github.lwb89dev.circolo.board.BoardStyleDialog
import io.github.lwb89dev.circolo.board.BoardStylePicker
import io.github.lwb89dev.circolo.board.BoardTopBar
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.Cue
import io.github.lwb89dev.circolo.design.LocalTableFeedback
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.table.ActionRow
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.NamedSeats
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.SeatLabel
import io.github.lwb89dev.circolo.table.StatusLine
import io.github.lwb89dev.circolo.table.TableButton
import io.github.lwb89dev.circolo.table.TableFrame
import io.github.lwb89dev.circolo.table.TableOutlinedButton
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.difficultyName
import io.github.lwb89dev.circolo.table.seatName
import io.github.lwb89dev.circolo.table.R as TableR
import kotlin.math.abs

@Composable
fun BackgammonFan() {
    Box(Modifier.size(78.dp, 54.dp), contentAlignment = Alignment.Center) {
        Image(
            painterResource(BoardStyle.ENDGRAIN_WALNUT_MAPLE.backgammonDrawable),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(68.dp, 48.dp).clip(RoundedCornerShape(6.dp)),
        )
        Image(
            painterResource(BoardPieceArt.backgammonChecker(white = true)),
            contentDescription = null,
            modifier = Modifier.size(26.dp).offset(x = (-18).dp, y = 7.dp),
        )
        Image(
            painterResource(BoardPieceArt.die(6)),
            contentDescription = null,
            modifier = Modifier.size(22.dp).offset(x = 6.dp, y = (-7).dp),
        )
        Image(
            painterResource(BoardPieceArt.die(1)),
            contentDescription = null,
            modifier = Modifier.size(22.dp).offset(x = 20.dp, y = 7.dp),
        )
    }
}

@Composable
fun BackgammonSetupScreen(
    initial: TableSetup,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (TableSetup) -> Unit,
) {
    val decoded = remember(initial.config) { BackgammonGame.decode(initial.config) }
    var style by rememberSaveable { mutableStateOf(decoded.boardStyle) }
    var targetPoints by rememberSaveable { mutableIntStateOf(decoded.targetPoints.coerceIn(1, 5)) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty.coerceIn(1, 7)) }
    val shared = LocalTableSeats.current.role != null

    val levelDetails = listOf(
        stringResource(R.string.backgammon_level_1),
        stringResource(R.string.backgammon_level_2),
        stringResource(R.string.backgammon_level_3),
        stringResource(R.string.backgammon_level_4),
        stringResource(R.string.backgammon_level_5),
        stringResource(R.string.backgammon_level_6),
        stringResource(R.string.backgammon_level_7),
    )

    PageScaffold(stringResource(R.string.backgammon_title), onBack) {
        Text(stringResource(R.string.backgammon_tagline), style = MaterialTheme.typography.bodyLarge)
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

        BoardStylePicker(selected = style, backgammon = true, onSelect = { style = it })

        SectionTitle(stringResource(R.string.backgammon_match_length))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (pts in listOf(1, 3, 5)) {
                FilterChip(
                    selected = targetPoints == pts,
                    onClick = { targetPoints = pts },
                    label = {
                        Text(
                            if (pts == 1) stringResource(R.string.backgammon_single_game)
                            else stringResource(R.string.backgammon_match_to, pts),
                        )
                    },
                )
            }
        }

        BoardDifficultyPicker(selected = difficulty, details = levelDetails, onSelect = { difficulty = it })

        CircoloButton(
            stringResource(if (shared) TableR.string.table_setup_open_table else TableR.string.table_setup_start),
            {
                onStart(
                    initial.copy(
                        difficulty = difficulty,
                        players = 2,
                        config = BackgammonGame.encode(BackgammonConfig(boardStyle = style, targetPoints = targetPoints)),
                    ),
                )
            },
            Modifier.fillMaxWidth().padding(top = 20.dp).testTag("start"),
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
fun BackgammonRulesText() = RulesSections(
    listOf(
        R.string.backgammon_rules_goal_title to R.string.backgammon_rules_goal,
        R.string.backgammon_rules_move_title to R.string.backgammon_rules_move,
        R.string.backgammon_rules_hit_title to R.string.backgammon_rules_hit,
        R.string.backgammon_rules_bearoff_title to R.string.backgammon_rules_bearoff,
    ),
)

@Composable
fun BackgammonTableScreen(
    model: BackgammonViewModel,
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
    var selectedFrom by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(view?.remainingDice, view?.whiteTurn, view?.gameNumber, ui.myTurn) {
        selectedFrom = null
        // Auto-select bar when player has checkers on the bar and must re-enter!
        if (ui.myTurn && view != null && view.legalSteps.isNotEmpty()) {
            val barOrigin = if (view.whiteTurn) BG_WHITE_BAR else BG_BLACK_BAR
            if (view.legalSteps.all { it.from == barOrigin }) {
                selectedFrom = barOrigin
            }
        }
    }

    NamedSeats(ui.names) {
        TableFrame(
            theme = theme,
            ui = ui,
            deckId = BACKGAMMON_GAME_ID,
            rulesTitle = stringResource(R.string.backgammon_rules_title),
            rules = { BackgammonRulesText() },
            onExit = onExit,
            onAbandon = { model.abandon(onExit) },
        ) { openMenu, _ ->
            if (view == null) return@TableFrame

            val oppSeat = 1 - view.me
            val flipped = view.me == 1
            val diffLabel = ui.setup?.let { difficultyName(it.difficulty.coerceIn(1, 7)) } ?: ""
            val styleTitle = stringResource(activeStyle.titleRes)

            val legalSteps = if (ui.myTurn && view.gameEnd == null) view.legalSteps else emptyList()
            val movableSources = remember(legalSteps) { legalSteps.map { it.from }.toSet() }
            val stepsFromSelected = remember(legalSteps, selectedFrom) {
                selectedFrom?.let { src -> legalSteps.filter { it.from == src } }.orEmpty()
            }
            val advisedStep = (ui.advice as? BackgammonAction.Move)?.step

            val myPip = if (view.me == 0) view.pipWhite else view.pipBlack
            val oppPip = if (view.me == 0) view.pipBlack else view.pipWhite

            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 6.dp, vertical = 4.dp).testTag("backgammon-table"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                BoardTopBar(
                    title = if (view.targetPoints > 1) {
                        "${stringResource(R.string.backgammon_title)} · ${view.scores[view.me]}–${view.scores[oppSeat]} / ${view.targetPoints}"
                    } else {
                        stringResource(R.string.backgammon_title)
                    },
                    subtitle = if (diffLabel.isNotEmpty()) "$diffLabel · $styleTitle" else styleTitle,
                    theme = theme,
                    onMenu = openMenu,
                    onSwitchStyle = { showStyleDialog = true },
                )

                // Opponent info + Pip count
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SeatLabel(
                        name = seatName(oppSeat, 2),
                        active = view.gameEnd == null && view.activeSeat == oppSeat,
                        theme = theme,
                    )
                    Text(
                        stringResource(R.string.backgammon_pips, oppPip),
                        style = MaterialTheme.typography.labelMedium,
                        color = theme.onTable.copy(alpha = 0.85f),
                    )
                }

                // Realistic Backgammon Board with 3D stacked checkers & 3D dice!
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BackgammonBoardCanvas(
                        view = view,
                        style = activeStyle,
                        flipped = flipped,
                        selectedFrom = selectedFrom,
                        movableSources = movableSources,
                        stepsFromSelected = stepsFromSelected,
                        advisedStep = advisedStep,
                        onTapPoint = { pt ->
                            if (!ui.myTurn || view.gameEnd != null) return@BackgammonBoardCanvas
                            val destMatch = stepsFromSelected.firstOrNull { it.to == pt }
                            if (destMatch != null) {
                                feedback.play(Cue.PLACE)
                                selectedFrom = null
                                model.play(BackgammonAction.Move(destMatch))
                            } else if (pt in movableSources) {
                                feedback.play(Cue.SELECT)
                                selectedFrom = if (selectedFrom == pt) null else pt
                            } else {
                                selectedFrom = null
                            }
                        },
                    )
                }

                // Player info + Pip count
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SeatLabel(
                        name = seatName(view.me, 2),
                        active = view.gameEnd == null && view.activeSeat == view.me,
                        theme = theme,
                    )
                    Text(
                        stringResource(R.string.backgammon_pips, myPip),
                        style = MaterialTheme.typography.labelMedium,
                        color = theme.onTable.copy(alpha = 0.85f),
                    )
                }

                // Finish / between-game banner OR status + controls
                val end = view.gameEnd
                if (end != null) {
                    val winKindText = when (end.kind) {
                        BackgammonWinKind.SINGLE -> stringResource(R.string.backgammon_win_single)
                        BackgammonWinKind.GAMMON -> stringResource(R.string.backgammon_win_gammon)
                        BackgammonWinKind.BACKGAMMON -> stringResource(R.string.backgammon_win_backgammon)
                    }
                    if (end.matchOver) {
                        val headline = if (end.winnerSeat == view.me) {
                            stringResource(TableR.string.table_match_won)
                        } else {
                            stringResource(TableR.string.table_match_lost)
                        }
                        BoardFinishCard(
                            headline = headline,
                            detail = winKindText,
                            theme = theme,
                            onRematch = {
                                val current = ui.setup ?: return@BoardFinishCard
                                onRematch(current.copy(config = BackgammonGame.encode(BackgammonGame.decode(current.config).copy(boardStyle = activeStyle))))
                            },
                            onExit = onExit,
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xEE1D1916),
                            border = BorderStroke(1.5.dp, theme.accent),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Row(
                                Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (end.winnerSeat == view.me) stringResource(R.string.backgammon_game_won) else stringResource(R.string.backgammon_game_lost),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color(0xFFFAF3E3),
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(winKindText, style = MaterialTheme.typography.bodySmall, color = Color(0xFFD8CEBC))
                                }
                                TableButton(
                                    stringResource(TableR.string.table_round_continue),
                                    theme,
                                    onClick = { model.play(BackgammonAction.NextGame) },
                                )
                            }
                        }
                    }
                } else {
                    val statusText = when {
                        ui.thinking != null -> stringResource(TableR.string.table_thinking, seatName(oppSeat, 2))
                        ui.myTurn && view.mustPass -> stringResource(R.string.backgammon_status_blocked)
                        ui.myTurn -> stringResource(R.string.backgammon_status_move, view.remainingDice.joinToString(" · "))
                        else -> stringResource(TableR.string.table_turn_other, seatName(oppSeat, 2))
                    }
                    StatusLine(statusText, theme, mine = ui.myTurn)
                    ActionRow {
                        if (ui.myTurn && view.mustPass) {
                            TableButton(
                                text = stringResource(R.string.backgammon_pass),
                                theme = theme,
                                onClick = { model.play(BackgammonAction.Pass) },
                                modifier = Modifier.testTag("backgammon-pass"),
                            )
                        }
                        if (assistant && LocalTableSeats.current.role == null && !view.mustPass) {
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
            backgammon = true,
            onSelect = { activeStyle = it },
            onDismiss = { showStyleDialog = false },
        )
    }
}

@Composable
private fun BackgammonBoardCanvas(
    view: BackgammonView,
    style: BoardStyle,
    flipped: Boolean,
    selectedFrom: Int?,
    movableSources: Set<Int>,
    stepsFromSelected: List<BackgammonStep>,
    advisedStep: BackgammonStep?,
    onTapPoint: (Int) -> Unit,
) {
    // Map point number (1..24) -> (isTop, colInBoard 0..11 where 0..5 = left well, 6..11 = right well)
    fun pointSlot(pt: Int): Pair<Boolean, Int> {
        // Default (White at bottom):
        // Top row left->right: 13..18 (cols 0..5), 19..24 (cols 6..11)
        // Bottom row left->right: 12..7 (cols 0..5), 6..1 (cols 6..11)
        val rawTop = pt >= 13
        val rawCol = if (rawTop) pt - 13 else 12 - pt
        return if (!flipped) rawTop to rawCol else (!rawTop) to rawCol
    }

    val destSet = remember(stepsFromSelected) { stepsFromSelected.map { it.to }.toSet() }
    val myBarCode = if (view.whiteTurn) BG_WHITE_BAR else BG_BLACK_BAR
    val myOffCode = if (view.whiteTurn) BG_WHITE_OFF else BG_BLACK_OFF

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .aspectRatio(BoardGeometry.BG_ASPECT, matchHeightConstraintsFirst = false),
        contentAlignment = Alignment.Center,
    ) {
        val w = minOf(maxWidth, maxHeight * BoardGeometry.BG_ASPECT)
        val h = w / BoardGeometry.BG_ASPECT

        val leftX0 = w * BoardGeometry.BG_LEFT_X0_FRAC
        val rightX0 = w * BoardGeometry.BG_RIGHT_X0_FRAC
        val barX0 = w * BoardGeometry.BG_BAR_X0_FRAC
        val barW = w * (BoardGeometry.BG_BAR_X1_FRAC - BoardGeometry.BG_BAR_X0_FRAC)
        val trayX0 = w * BoardGeometry.BG_TRAY_X0_FRAC
        val trayW = w * (BoardGeometry.BG_TRAY_X1_FRAC - BoardGeometry.BG_TRAY_X0_FRAC)
        val ptW = w * BoardGeometry.BG_POINT_W_FRAC
        val ptH = h * BoardGeometry.BG_POINT_H_FRAC
        val frameY = h * BoardGeometry.BG_FRAME_Y_FRAC
        val innerH = h * BoardGeometry.BG_INNER_H_FRAC
        val checkerSize = minOf(ptW * 0.90f, ptH / 5.15f)

        fun pointX(col: Int): Dp = if (col < 6) leftX0 + ptW * col else rightX0 + ptW * (col - 6)

        Box(Modifier.size(w, h)) {
            // Realistic JS-rendered Backgammon board texture
            Image(
                painter = painterResource(style.backgammonDrawable),
                contentDescription = stringResource(style.titleRes),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
            )

            // Canvas overlay for selected highlights, legal destination markers, and advice line
            Canvas(Modifier.fillMaxSize()) {
                fun centerForCode(code: Int, isOrigin: Boolean): Offset {
                    val pxW = size.width
                    val pxH = size.height
                    if (isOrigin && code == BG_WHITE_BAR) {
                        return Offset(pxW * (BoardGeometry.BG_BAR_X0_FRAC + BoardGeometry.BG_BAR_X1_FRAC) * 0.5f, pxH * (if (!flipped) 0.62f else 0.38f))
                    }
                    if (isOrigin && code == BG_BLACK_BAR) {
                        return Offset(pxW * (BoardGeometry.BG_BAR_X0_FRAC + BoardGeometry.BG_BAR_X1_FRAC) * 0.5f, pxH * (if (!flipped) 0.38f else 0.62f))
                    }
                    if (!isOrigin && code == BG_WHITE_OFF) {
                        return Offset(pxW * (BoardGeometry.BG_TRAY_X0_FRAC + BoardGeometry.BG_TRAY_X1_FRAC) * 0.5f, pxH * (if (!flipped) 0.74f else 0.26f))
                    }
                    if (!isOrigin && code == BG_BLACK_OFF) {
                        return Offset(pxW * (BoardGeometry.BG_TRAY_X0_FRAC + BoardGeometry.BG_TRAY_X1_FRAC) * 0.5f, pxH * (if (!flipped) 0.26f else 0.74f))
                    }
                    val (top, col) = pointSlot(code)
                    val fx = if (col < 6) BoardGeometry.BG_LEFT_X0_FRAC + (col + 0.5f) * BoardGeometry.BG_POINT_W_FRAC
                    else BoardGeometry.BG_RIGHT_X0_FRAC + (col - 6 + 0.5f) * BoardGeometry.BG_POINT_W_FRAC
                    val fy = if (top) BoardGeometry.BG_FRAME_Y_FRAC + BoardGeometry.BG_POINT_H_FRAC * 0.45f
                    else 1f - BoardGeometry.BG_FRAME_Y_FRAC - BoardGeometry.BG_POINT_H_FRAC * 0.45f
                    return Offset(pxW * fx, pxH * fy)
                }

                // Legal destination rings
                for (dest in destSet) {
                    val c = centerForCode(dest, isOrigin = false)
                    drawCircle(
                        color = Color(0x55F4C44E),
                        radius = size.width * 0.032f,
                        center = c,
                    )
                    drawCircle(
                        color = Color(0xEEF4C44E),
                        radius = size.width * 0.032f,
                        center = c,
                        style = Stroke(width = size.width * 0.005f),
                    )
                }

                // Advice arrow
                advisedStep?.let { adv ->
                    val s = centerForCode(adv.from, isOrigin = true)
                    val e = centerForCode(adv.to, isOrigin = false)
                    drawLine(
                        color = Color(0xDD48C78E),
                        start = s,
                        end = e,
                        strokeWidth = size.width * 0.010f,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = Color(0xDD48C78E),
                        radius = size.width * 0.018f,
                        center = e,
                    )
                }
            }

            // 24 interactive point columns with stacked 3D checkers
            for (pt in 1..24) {
                val (isTop, col) = pointSlot(pt)
                val x = pointX(col)
                val y = if (isTop) frameY else (h - frameY - ptH)
                val count = view.points[pt]
                val isWhite = count > 0
                val absCount = abs(count)
                val isSelected = selectedFrom == pt
                val isMovable = pt in movableSources && selectedFrom == null
                val isDest = pt in destSet

                Box(
                    Modifier
                        .offset(x, y)
                        .size(ptW, ptH)
                        .semantics { contentDescription = "Point $pt, ${if (absCount == 0) "empty" else "$absCount ${if (isWhite) "white" else "black"}"}" }
                        .clickable { onTapPoint(pt) }
                        .testTag("bg-pt-$pt"),
                ) {
                    if (isSelected || isDest) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = 2.dp)
                                .border(
                                    width = if (isSelected) 2.dp else 1.5.dp,
                                    color = if (isSelected) Color(0xEEF4C44E) else Color(0xAA48C78E),
                                    shape = RoundedCornerShape(6.dp),
                                ),
                        )
                    }
                    if (absCount > 0) {
                        val shown = absCount.coerceAtMost(5)
                        val stepY = if (shown <= 1) 0.dp else ((ptH - checkerSize) / 4.2f).coerceAtMost(checkerSize * 0.88f)
                        for (i in 0 until shown) {
                            val cy = if (isTop) stepY * i else (ptH - checkerSize - stepY * i)
                            Box(
                                Modifier
                                    .offset(x = (ptW - checkerSize) / 2, y = cy)
                                    .size(checkerSize),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(BoardPieceArt.backgammonChecker(isWhite)),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                // Subtle golden halo on the top movable checker
                                if (i == shown - 1 && (isSelected || isMovable)) {
                                    Box(
                                        Modifier
                                            .fillMaxSize(0.88f)
                                            .border(
                                                if (isSelected) 2.2.dp else 1.2.dp,
                                                Color(0xDDF4C44E),
                                                CircleShape,
                                            ),
                                    )
                                }
                                // Stack count badge when > 5 checkers sit on one point
                                if (i == shown - 1 && absCount > 5) {
                                    Box(
                                        Modifier
                                            .size(checkerSize * 0.56f)
                                            .clip(CircleShape)
                                            .background(Color(0xCC181512)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            absCount.toString(),
                                            color = Color(0xFFFAF2DF),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Central Bar (White & Black hit checkers)
            val barCheckerSize = minOf(barW * 0.86f, checkerSize * 0.92f)
            if (view.barWhite > 0) {
                val barY = if (!flipped) h * 0.56f else h * 0.28f
                val activeWhiteBar = myBarCode == BG_WHITE_BAR
                BarStack(
                    count = view.barWhite,
                    white = true,
                    size = barCheckerSize,
                    highlighted = activeWhiteBar && (selectedFrom == BG_WHITE_BAR || (BG_WHITE_BAR in movableSources && selectedFrom == null)),
                    modifier = Modifier.offset(barX0 + (barW - barCheckerSize) / 2, barY),
                    onClick = { if (activeWhiteBar) onTapPoint(BG_WHITE_BAR) },
                )
            }
            if (view.barBlack > 0) {
                val barY = if (!flipped) h * 0.28f else h * 0.56f
                val activeBlackBar = myBarCode == BG_BLACK_BAR
                BarStack(
                    count = view.barBlack,
                    white = false,
                    size = barCheckerSize,
                    highlighted = activeBlackBar && (selectedFrom == BG_BLACK_BAR || (BG_BLACK_BAR in movableSources && selectedFrom == null)),
                    modifier = Modifier.offset(barX0 + (barW - barCheckerSize) / 2, barY),
                    onClick = { if (activeBlackBar) onTapPoint(BG_BLACK_BAR) },
                )
            }

            // Bear-Off Tray pockets on the right (top = Black / opp, bottom = White / player)
            val pocketH = innerH * 0.46f
            val whiteTrayY = if (!flipped) (h - frameY - pocketH) else frameY
            val blackTrayY = if (!flipped) frameY else (h - frameY - pocketH)

            BearOffPocket(
                count = view.offWhite,
                white = true,
                highlighted = myOffCode == BG_WHITE_OFF && BG_WHITE_OFF in destSet,
                modifier = Modifier.offset(trayX0, whiteTrayY).size(trayW, pocketH),
                onClick = { if (myOffCode == BG_WHITE_OFF) onTapPoint(BG_WHITE_OFF) },
            )
            BearOffPocket(
                count = view.offBlack,
                white = false,
                highlighted = myOffCode == BG_BLACK_OFF && BG_BLACK_OFF in destSet,
                modifier = Modifier.offset(trayX0, blackTrayY).size(trayW, pocketH),
                onClick = { if (myOffCode == BG_BLACK_OFF) onTapPoint(BG_BLACK_OFF) },
            )

            // 3D Rolled Dice sitting right in the center lane of the active side!
            if (view.rolledDice.isNotEmpty() && view.gameEnd == null) {
                val dieSize = (h * 0.115f).coerceIn(28.dp, 48.dp)
                val isDouble = view.rolledDice.size == 2 && view.rolledDice[0] == view.rolledDice[1]
                val displayDice = if (isDouble) List(4) { view.rolledDice[0] } else view.rolledDice
                val remaining = view.remainingDice.toMutableList()
                val usedFlags = displayDice.map { face ->
                    val idx = remaining.indexOf(face)
                    if (idx >= 0) {
                        remaining.removeAt(idx)
                        false
                    } else {
                        true
                    }
                }
                // Place dice in right well center lane for White, left well center lane for Black
                val diceCenterX = if (view.whiteTurn) (rightX0 + ptW * 3f) else (leftX0 + ptW * 3f)
                val rowW = dieSize * displayDice.size + 4.dp * (displayDice.size - 1)
                Row(
                    Modifier
                        .offset(x = diceCenterX - rowW / 2, y = h * 0.5f - dieSize / 2)
                        .testTag("bg-dice"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    displayDice.forEachIndexed { idx, face ->
                        Image(
                            painter = painterResource(BoardPieceArt.die(face)),
                            contentDescription = "Die $face",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(dieSize)
                                .alpha(if (usedFlags[idx]) 0.34f else 1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BarStack(
    count: Int,
    white: Boolean,
    size: Dp,
    highlighted: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Bar ${if (white) "white" else "black"}: $count" },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(BoardPieceArt.backgammonChecker(white)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        if (highlighted) {
            Box(Modifier.fillMaxSize(0.92f).border(2.2.dp, Color(0xEEF4C44E), CircleShape))
        }
        if (count > 1) {
            Box(
                Modifier.size(size * 0.55f).clip(CircleShape).background(Color(0xCC181512)),
                contentAlignment = Alignment.Center,
            ) {
                Text(count.toString(), color = Color(0xFFFAF2DF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BearOffPocket(
    count: Int,
    white: Boolean,
    highlighted: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .then(
                if (highlighted) Modifier.background(Color(0x44F4C44E)).border(2.dp, Color(0xEEF4C44E), RoundedCornerShape(4.dp))
                else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val chips = count.coerceAtMost(15)
            for (i in 0 until chips) {
                Box(
                    Modifier
                        .fillMaxWidth(0.78f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (white) Color(0xFFEBDCBE) else Color(0xFF282321))
                        .border(0.5.dp, if (white) Color(0xFF9C8660) else Color(0xFF70655B), RoundedCornerShape(2.dp)),
                )
            }
            if (count > 0) {
                Text(
                    count.toString(),
                    color = Color(0xFFF5EBD6),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
