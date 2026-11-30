package io.github.lwb89dev.circolo.scopa.ui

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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.scopa.RoundScore
import io.github.lwb89dev.circolo.design.R as DesignR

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
    AlertDialog(
        onDismissRequest = onResume,
        title = { Text(stringResource(R.string.menu_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirming) {
                    Text(stringResource(R.string.abandon_confirm))
                    CircoloButton(stringResource(R.string.menu_abandon), onAbandon, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(R.string.menu_resume), onResume, Modifier.fillMaxWidth())
                } else {
                    CircoloButton(stringResource(R.string.menu_resume), onResume, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(R.string.menu_rules), onRules, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(R.string.menu_exit), onExit, Modifier.fillMaxWidth())
                    TextButton({ confirming = true }, Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.menu_abandon), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {},
    )
}

/** Le regole in breve; la stessa pagina è usata dalla sezione «Impara». */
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
    onContinue: () -> Unit,
    onRematch: () -> Unit,
    onLeave: () -> Unit,
) {
    val players = if (pairs) 4 else 2
    val title = when (winner) {
        null -> R.string.round_title
        0 -> R.string.match_won
        else -> R.string.match_lost
    }
    AlertDialog(
        // Il conteggio si chiude solo con un pulsante, per non perderlo con un tocco distratto.
        onDismissRequest = {},
        modifier = Modifier.testTag("round-dialog"),
        title = { Text(stringResource(title)) },
        text = { ScoreTable(score, totals, players) },
        confirmButton = {
            if (winner == null) {
                CircoloButton(stringResource(R.string.round_continue), onContinue)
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
internal fun ScoreTable(score: RoundScore, totals: List<Int>, players: Int) {
    @Composable
    fun row(label: String, first: String, second: String, bold: Boolean = false) {
        Row(Modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
            val weight = if (bold) FontWeight.Bold else FontWeight.Normal
            Text(label, Modifier.weight(1.3f), fontWeight = weight)
            Text(first, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = weight)
            Text(second, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = weight)
        }
    }

    val mark = stringResource(R.string.point_mark)
    val none = stringResource(R.string.score_none)
    val missing = stringResource(R.string.primiera_missing)
    fun marked(text: String, won: Boolean) = if (won) "$text $mark" else text

    Column(Modifier.verticalScroll(rememberScrollState())) {
        row("", teamName(0, players), teamName(1, players), bold = true)
        HorizontalDivider()
        row(
            stringResource(R.string.score_cards),
            marked(score.teams[0].cards.toString(), score.cardsWinner == 0),
            marked(score.teams[1].cards.toString(), score.cardsWinner == 1),
        )
        row(
            stringResource(R.string.score_coins),
            marked(score.teams[0].coins.toString(), score.coinsWinner == 0),
            marked(score.teams[1].coins.toString(), score.coinsWinner == 1),
        )
        row(
            stringResource(R.string.score_settebello),
            if (score.settebelloWinner == 0) "7 $mark" else none,
            if (score.settebelloWinner == 1) "7 $mark" else none,
        )
        row(
            stringResource(R.string.score_primiera),
            marked(score.teams[0].primiera?.toString() ?: missing, score.primieraWinner == 0),
            marked(score.teams[1].primiera?.toString() ?: missing, score.primieraWinner == 1),
        )
        row(stringResource(R.string.score_sweeps), score.teams[0].sweeps.toString(), score.teams[1].sweeps.toString())
        HorizontalDivider()
        row(stringResource(R.string.score_round), score.teams[0].points.toString(), score.teams[1].points.toString())
        row(stringResource(R.string.score_total), totals[0].toString(), totals[1].toString(), bold = true)
        // Con quali carte si è fatta la primiera: aiuta a capire il conto.
        score.teams.forEachIndexed { team, result ->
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
        // Lasciandola salvata si può riprovare con un'altra versione; altrimenti si elimina.
        TextButton(onDelete) { Text(stringResource(R.string.corrupted_delete)) }
    }
}
