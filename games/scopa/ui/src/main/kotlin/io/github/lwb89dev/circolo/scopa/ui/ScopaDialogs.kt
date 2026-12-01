package io.github.lwb89dev.circolo.scopa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.Cue
import io.github.lwb89dev.circolo.design.LocalTableFeedback
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.ScoreLine
import io.github.lwb89dev.circolo.design.ScoreSheet
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.scopa.RoundScore
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.SharedRole
import io.github.lwb89dev.circolo.table.teamName
import io.github.lwb89dev.circolo.design.R as DesignR
import io.github.lwb89dev.circolo.table.R as TableR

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
                color = androidx.compose.ui.graphics.Color.White,
            )
            TextButton(onClose) {
                Text(stringResource(DesignR.string.action_close), color = androidx.compose.ui.graphics.Color.White)
            }
        }
    }
}

@Composable
internal fun PauseDialog(onResume: () -> Unit, onRules: () -> Unit, onExit: () -> Unit, onAbandon: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    // At a shared table leaving the screen keeps the table going; abandoning leaves it, and for the host closes it.
    val role = LocalTableSeats.current.role
    val exit = if (role == null) R.string.menu_exit else TableR.string.table_menu_exit_shared
    val abandon = when (role) {
        null -> R.string.menu_abandon
        SharedRole.HOST -> TableR.string.table_menu_close
        SharedRole.GUEST -> TableR.string.table_menu_leave
    }
    val warning = when (role) {
        null -> R.string.abandon_confirm
        SharedRole.HOST -> TableR.string.table_close_confirm
        SharedRole.GUEST -> TableR.string.table_leave_confirm
    }
    AlertDialog(
        onDismissRequest = onResume,
        title = { Text(stringResource(R.string.menu_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirming) {
                    Text(stringResource(warning))
                    CircoloButton(stringResource(abandon), onAbandon, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(R.string.menu_resume), onResume, Modifier.fillMaxWidth())
                } else {
                    CircoloButton(stringResource(R.string.menu_resume), onResume, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(R.string.menu_rules), onRules, Modifier.fillMaxWidth())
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

/** The rules in short; the same page is used by the "Learn" section. */
@Composable
fun ScopaRulesText(modifier: Modifier = Modifier) {
    val sections = listOf(
        R.string.rules_goal_title to R.string.rules_goal,
        R.string.rules_values_title to R.string.rules_values,
        R.string.rules_turn_title to R.string.rules_turn,
        R.string.rules_deal_title to R.string.rules_deal,
        R.string.rules_scoring_title to R.string.rules_scoring,
        R.string.rules_primiera_title to R.string.rules_primiera,
    )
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

@Composable
internal fun RulesDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.rules_title)) },
        text = { ScopaRulesText(Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClose) { Text(stringResource(DesignR.string.action_close)) } },
    )
}

@Composable
internal fun RoundDialog(
    score: RoundScore,
    totals: List<Int>,
    pairs: Boolean,
    winner: Int?,
    myTeam: Int,
    onContinue: () -> Unit,
    onRematch: () -> Unit,
    onLeave: () -> Unit,
) {
    val players = if (pairs) 4 else 2
    val feedback = LocalTableFeedback.current
    val role = LocalTableSeats.current.role
    val title = when (winner) {
        null -> R.string.round_title
        myTeam -> R.string.match_won
        else -> R.string.match_lost
    }
    AlertDialog(
        // The count closes only with a button, so as not to lose it to a careless tap.
        onDismissRequest = {},
        modifier = Modifier.testTag("round-dialog"),
        title = { Text(stringResource(title)) },
        text = { ScoreTable(score, totals, players) { if (winner == myTeam) feedback.play(Cue.WIN) } },
        confirmButton = {
            if (winner == null) {
                CircoloButton(stringResource(R.string.round_continue), onContinue)
            } else if (role == SharedRole.GUEST) {
                // Only the host can deal another game.
                Text(stringResource(TableR.string.table_match_wait_host), style = MaterialTheme.typography.bodyMedium)
            } else {
                CircoloButton(stringResource(R.string.match_rematch), onRematch)
            }
        },
        dismissButton = {
            if (winner != null) CircoloOutlinedButton(stringResource(R.string.match_leave), onLeave)
        },
    )
}

@Composable
internal fun ScoreTable(score: RoundScore, totals: List<Int>, players: Int, onCounted: () -> Unit = {}) {
    val mark = stringResource(R.string.point_mark)
    val none = stringResource(R.string.score_none)
    val missing = stringResource(R.string.primiera_missing)
    fun marked(text: String, won: Boolean) = if (won) "$text $mark" else text

    val teams = score.teams
    val lines = listOf(
        ScoreLine(
            stringResource(R.string.score_cards),
            teams.indices.map { marked(teams[it].cards.toString(), score.cardsWinner == it) },
        ),
        ScoreLine(
            stringResource(R.string.score_coins),
            teams.indices.map { marked(teams[it].coins.toString(), score.coinsWinner == it) },
        ),
        ScoreLine(
            stringResource(R.string.score_settebello),
            teams.indices.map { if (score.settebelloWinner == it) "7 $mark" else none },
        ),
        ScoreLine(
            stringResource(R.string.score_primiera),
            teams.indices.map { marked(teams[it].primiera?.toString() ?: missing, score.primieraWinner == it) },
        ),
        ScoreLine(stringResource(R.string.score_sweeps), teams.map { it.sweeps.toString() }),
        // The points of the hand go up one by one, then are added to the total.
        ScoreLine(stringResource(R.string.score_round), teams.map { it.points.toString() }, separated = true),
        ScoreLine(
            stringResource(R.string.score_total),
            totals.map(Int::toString),
            bold = true,
            from = totals.mapIndexed { team, total -> total - teams[team].points },
        ),
    )
    ScoreSheet(
        listOf(teamName(0, players), teamName(1, players)),
        lines,
        Modifier.verticalScroll(rememberScrollState()),
        onCounted,
    ) {
        // Which cards made the primiera: it helps to follow the count.
        teams.forEachIndexed { team, result ->
            if (result.primiera != null) {
                val names = result.primieraCards.map { cardName(it.face) }.joinToString(", ")
                Text(
                    "${teamName(team, players)}: $names",
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun CorruptedNotice(onExit: () -> Unit, onDelete: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.corrupted_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(stringResource(R.string.corrupted_body), Modifier.padding(vertical = 12.dp), textAlign = TextAlign.Center)
        CircoloButton(stringResource(R.string.match_leave), onExit)
        // By keeping it saved one can retry with another version; otherwise it is deleted.
        TextButton(onDelete) { Text(stringResource(R.string.corrupted_delete)) }
    }
}
