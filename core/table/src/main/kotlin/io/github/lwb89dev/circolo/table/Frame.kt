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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.design.CardMotionLayer
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.Cue
import io.github.lwb89dev.circolo.design.LocalTableFeedback
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.ProvideDeckStyle
import io.github.lwb89dev.circolo.design.TableSurface
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.R as DesignR

/**
 * La cornice di ogni tavolo: superficie, tasto indietro, menu di pausa, regole,
 * ingrandimento delle carte e partita illeggibile.
 *
 * @param onExit esce lasciando la partita salvata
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
    content: @Composable (menu: () -> Unit, zoom: (Card) -> Unit) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf<Card?>(null) }

    BackHandler(enabled = !menu && !ui.corrupted && !ui.finished) { menu = true }
    TableSounds(deals = ui.deals, violation = ui.violation)

    ProvideDeckStyle(deckId) {
    TableSurface(theme, Modifier.fillMaxSize()) {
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
            onResume = { menu = false },
            onRules = { showRules = true },
            onExit = onExit,
            onAbandon = onAbandon,
        )
    }
    }
}

/** I suoni che non vengono da una carta in volo: il mazzo e la mossa rifiutata. */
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

@Composable
private fun PauseDialog(onResume: () -> Unit, onRules: () -> Unit, onExit: () -> Unit, onAbandon: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onResume,
        title = { Text(stringResource(R.string.table_menu_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirming) {
                    Text(stringResource(R.string.table_abandon_confirm))
                    CircoloButton(stringResource(R.string.table_menu_abandon), onAbandon, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(R.string.table_menu_resume), onResume, Modifier.fillMaxWidth())
                } else {
                    CircoloButton(stringResource(R.string.table_menu_resume), onResume, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(R.string.table_menu_rules), onRules, Modifier.fillMaxWidth())
                    CircoloOutlinedButton(stringResource(R.string.table_menu_exit), onExit, Modifier.fillMaxWidth())
                    TextButton({ confirming = true }, Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.table_menu_abandon), color = MaterialTheme.colorScheme.error)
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
        // Lasciandola salvata si può riprovare con un'altra versione; altrimenti si elimina.
        TextButton(onDelete) { Text(stringResource(R.string.table_corrupted_delete)) }
    }
}

/** Una riga del riepilogo: etichetta e un valore per colonna. */
data class SummaryRow(val label: String, val values: List<String>, val bold: Boolean = false)

/**
 * Riepilogo di fine mano o di partita. Si chiude solo con un pulsante, per non
 * perderlo con un tocco distratto.
 *
 * @param finished la partita è conclusa: si offrono rivincita e uscita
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
) {
    AlertDialog(
        onDismissRequest = {},
        modifier = Modifier.testTag("round-dialog"),
        title = { Text(title, Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                @Composable
                fun row(label: String, values: List<String>, bold: Boolean) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                        val weight = if (bold) FontWeight.Bold else FontWeight.Normal
                        Text(label, Modifier.weight(1.3f), fontWeight = weight)
                        values.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = weight) }
                    }
                }
                row("", columns, bold = true)
                HorizontalDivider()
                rows.forEach { row(it.label, it.values, it.bold) }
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
            } else {
                CircoloButton(stringResource(R.string.table_match_rematch), onRematch)
            }
        },
        dismissButton = {
            if (finished) CircoloOutlinedButton(stringResource(R.string.table_match_leave), onLeave)
        },
    )
}

/** Il titolo di fine partita dal punto di vista del giocatore. */
@Composable
fun matchTitle(result: String): String = stringResource(
    when (result) {
        "win" -> R.string.table_match_won
        "loss" -> R.string.table_match_lost
        else -> R.string.table_match_drawn
    },
)

/** Regole in breve: titoli e paragrafi. */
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
