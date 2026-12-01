package io.github.lwb89dev.circolo.table

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.design.CardBackStyle
import io.github.lwb89dev.circolo.design.CardMotionLayer
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.Cue
import io.github.lwb89dev.circolo.design.LocalCardBackStyle
import io.github.lwb89dev.circolo.design.LocalTableFeedback
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.ProvideDeckStyle
import io.github.lwb89dev.circolo.design.ScoreLine
import io.github.lwb89dev.circolo.design.ScoreSheet
import io.github.lwb89dev.circolo.design.TableSurface
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.R as DesignR

/**
 * The frame of every table: surface, back button, pause menu, rules, card zoom and unreadable saved game.
 *
 * @param onExit leaves, keeping the game saved
 */
@Composable
fun TableFrame(
    theme: TableTheme,
    ui: TableUi<*, *, *>,
    deckId: String,
    rulesTitle: String,
    rules: @Composable () -> Unit,
    onExit: () -> Unit,
    onAbandon: () -> Unit,
    cardBack: CardBackStyle = CardBackStyle.DECK,
    content: @Composable (menu: () -> Unit, zoom: (Card) -> Unit) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf<Card?>(null) }

    BackHandler(enabled = !menu && !ui.corrupted && !ui.finished) { menu = true }
    TableSounds(deals = ui.deals, violation = ui.violation)

    ProvideDeckStyle(deckId) {
    CompositionLocalProvider(LocalCardBackStyle provides cardBack) {
    TableSurface(theme, Modifier.fillMaxSize(), followDisplay = true) {
        when {
            ui.corrupted -> CorruptedNotice(onExit, onAbandon)
            ui.view != null -> CardMotionLayer(Modifier.fillMaxSize()) { content({ menu = true }, { zoomed = it }) }
        }
    }

    zoomed?.let { card -> ZoomDialog(deckId, card) { zoomed = null } }
    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            title = { Text(rulesTitle) },
            text = { Box(Modifier.verticalScroll(rememberScrollState())) { rules() } },
            confirmButton = { TextButton({ showRules = false }) { Text(stringResource(DesignR.string.action_close)) } },
        )
    }
    if (menu) {
        PauseDialog(
            role = LocalTableSeats.current.role,
            onResume = { menu = false },
            onRules = { showRules = true },
            onExit = onExit,
            onAbandon = onAbandon,
        )
    }
    }
    }
}

/** Sounds that do not come from a flying card: the deck and the rejected move. */
@Composable
private fun TableSounds(deals: Int, violation: String?) {
    val feedback = LocalTableFeedback.current
    LaunchedEffect(deals) { if (deals > 0) feedback.play(Cue.SHUFFLE) }
    LaunchedEffect(violation) { if (violation != null) feedback.play(Cue.REJECT) }
}

@Composable
fun ZoomDialog(deck: String, card: Card, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().clickable(onClickLabel = stringResource(DesignR.string.action_close), onClick = onClose)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.weight(1f, fill = false)) { PlayingCard(deck, card.face) }
            Text(
                cardName(card.face),
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
            )
            TextButton(onClose) { Text(stringResource(DesignR.string.action_close), color = Color.White) }
        }
    }
}

/** At a shared table leaving the screen keeps the table going; abandoning leaves it, and for the host closes it. */
@Composable
private fun PauseDialog(role: SharedRole?, onResume: () -> Unit, onRules: () -> Unit, onExit: () -> Unit, onAbandon: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    val exit = if (role == null) R.string.table_menu_exit else R.string.table_menu_exit_shared
    val abandon = when (role) {
        null -> R.string.table_menu_abandon
        SharedRole.HOST -> R.string.table_menu_close
        SharedRole.GUEST -> R.string.table_menu_leave
    }
    val warning = when (role) {
        null -> R.string.table_abandon_confirm
        SharedRole.HOST -> R.string.table_close_confirm
        SharedRole.GUEST -> R.string.table_leave_confirm
    }
    AlertDialog(
        onDismissRequest = onResume,
        title = { Text(stringResource(R.string.table_menu_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirming) {
                    Text(stringResource(warning))
                    CircoloButton(stringResource(abandon), onAbandon, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(R.string.table_menu_resume), onResume, Modifier.fillMaxWidth())
                } else {
                    CircoloButton(stringResource(R.string.table_menu_resume), onResume, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(R.string.table_menu_rules), onRules, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(exit), onExit, Modifier.fillMaxWidth())
                    TextButton({ confirming = true }, Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(abandon), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun CorruptedNotice(onExit: () -> Unit, onDelete: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.table_corrupted_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(stringResource(R.string.table_corrupted_body), Modifier.padding(vertical = 12.dp), textAlign = TextAlign.Center)
        CircoloButton(stringResource(R.string.table_match_leave), onExit)
        // By keeping it saved one can retry with another version; otherwise it is deleted.
        TextButton(onDelete) { Text(stringResource(R.string.table_corrupted_delete)) }
    }
}

/** A summary row: label and one value per column. */
typealias SummaryRow = ScoreLine

/**
 * End-of-hand or end-of-game summary: points are counted before your eyes. It closes only with a button, so as not to
 * lose it to a careless tap.
 *
 * @param finished the game is over: rematch and exit are offered
 * @param won game won: once the count is done the fanfare plays
 */
@Composable
fun SummaryDialog(
    title: String,
    columns: List<String>,
    rows: List<SummaryRow>,
    finished: Boolean,
    onContinue: () -> Unit,
    onRematch: () -> Unit,
    onLeave: () -> Unit,
    note: String? = null,
    won: Boolean = false,
) {
    val feedback = LocalTableFeedback.current
    val role = LocalTableSeats.current.role
    AlertDialog(
        onDismissRequest = {},
        modifier = Modifier.testTag("round-dialog"),
        title = { Text(title, Modifier.semantics { heading() }) },
        text = {
            ScoreSheet(
                columns,
                rows,
                Modifier.verticalScroll(rememberScrollState()),
                onCounted = { if (finished && won) feedback.play(Cue.WIN) },
            ) {
                note?.let {
                    Text(
                        it,
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (!finished) {
                CircoloButton(stringResource(R.string.table_round_continue), onContinue)
            } else if (role == SharedRole.GUEST) {
                // Only the host can deal another game.
                Text(stringResource(R.string.table_match_wait_host), style = MaterialTheme.typography.bodyMedium)
            } else {
                CircoloButton(stringResource(R.string.table_match_rematch), onRematch)
            }
        },
        dismissButton = {
            if (finished) CircoloOutlinedButton(stringResource(R.string.table_match_leave), onLeave)
        },
    )
}

/** The end-of-game title from the player's point of view. */
@Composable
fun matchTitle(result: String): String = stringResource(
    when (result) {
        "win" -> R.string.table_match_won
        "loss" -> R.string.table_match_lost
        else -> R.string.table_match_drawn
    },
)

/** Rules in short: titles and paragraphs. */
@Composable
fun RulesSections(sections: List<Pair<Int, Int>>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        sections.forEach { (title, body) ->
            Column {
                Text(
                    stringResource(title),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
