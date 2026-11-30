package io.github.lwb89dev.circolo.feature.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.persistence.ResultEntity
import io.github.lwb89dev.circolo.scopa.ui.difficultyName

@Composable
private fun Line(label: String, value: String) {
    // Etichetta e valore sono letti insieme da TalkBack.
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun tallyText(tally: Tally): String =
    stringResource(R.string.stats_tally, tally.played, tally.won, tally.winRate ?: 0)

@Composable
private fun duration(millis: Long): String {
    val minutes = (millis / 60_000).toInt()
    return if (minutes < 60) {
        stringResource(R.string.stats_minutes, minutes)
    } else {
        stringResource(R.string.stats_hours, minutes / 60, minutes % 60)
    }
}

/** Statistiche personali: restano sul dispositivo, senza classifiche. */
@Composable
fun StatisticsScreen(results: List<ResultEntity>, deckName: (String) -> String, onBack: () -> Unit) {
    val scopa = GameStatistics.of(results.filter { it.gameId == "scopa" })
    PageScaffold(stringResource(R.string.stats_title), onBack) {
        SectionTitle(stringResource(io.github.lwb89dev.circolo.scopa.ui.R.string.scopa_name))
        if (scopa == null) {
            Text(stringResource(R.string.stats_empty), Modifier.testTag("stats-empty"))
        } else {
            Line(stringResource(R.string.stats_played), scopa.overall.played.toString())
            Line(stringResource(R.string.stats_won), scopa.overall.won.toString())
            Line(stringResource(R.string.stats_lost), scopa.overall.lost.toString())
            Line(stringResource(R.string.stats_rate), "${scopa.overall.winRate}%")
            Line(stringResource(R.string.stats_average_score), "%.1f".format(scopa.averageScore))
            Line(stringResource(R.string.stats_best_score), scopa.bestScore.toString())
            Line(stringResource(R.string.stats_average_time), duration(scopa.averageMillis))
            Line(stringResource(R.string.stats_total_time), duration(scopa.totalMillis))

            SectionTitle(stringResource(R.string.stats_scopa_specific))
            Line(stringResource(R.string.stats_sweeps), scopa.scopa.sweeps.toString())
            Line(stringResource(R.string.stats_settebelli), scopa.scopa.settebelli.toString())
            Line(stringResource(R.string.stats_primiere), scopa.scopa.primiere.toString())
            Line(stringResource(R.string.stats_rounds), scopa.scopa.rounds.toString())

            SectionTitle(stringResource(R.string.stats_by_difficulty))
            scopa.byDifficulty.forEach { (level, tally) -> Line(difficultyName(level), tallyText(tally)) }
            SectionTitle(stringResource(R.string.stats_by_deck))
            scopa.byDeck.forEach { (deck, tally) -> Line(deckName(deck), tallyText(tally)) }
            SectionTitle(stringResource(R.string.stats_by_mode))
            Line(stringResource(R.string.stats_offline), tallyText(scopa.offline))
            Text(stringResource(R.string.stats_online_missing), style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(32.dp))
    }
}
