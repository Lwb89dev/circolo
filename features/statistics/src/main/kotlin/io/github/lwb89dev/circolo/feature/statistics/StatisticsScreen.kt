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
import io.github.lwb89dev.circolo.table.difficultyName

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

/** Un gioco di cui mostrare le statistiche, con le righe che gli sono proprie. */
class StatsGame(
    val id: String,
    val name: String,
    val extras: @Composable (List<ResultEntity>) -> List<Pair<String, String>>,
)

/** Statistiche personali: restano sul dispositivo, senza classifiche. */
@Composable
fun StatisticsScreen(results: List<ResultEntity>, games: List<StatsGame>, deckName: (String) -> String, onBack: () -> Unit) {
    PageScaffold(stringResource(R.string.stats_title), onBack) {
        if (results.isEmpty()) {
            Text(stringResource(R.string.stats_empty), Modifier.padding(top = 16.dp).testTag("stats-empty"))
        }
        games.forEach { game ->
            val own = results.filter { it.gameId == game.id }
            val statistics = GameStatistics.of(own) ?: return@forEach
            GameSection(game, own, statistics, deckName)
        }
        if (results.isNotEmpty()) {
            Text(
                stringResource(R.string.stats_online_missing),
                Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun GameSection(game: StatsGame, results: List<ResultEntity>, statistics: GameStatistics, deckName: (String) -> String) {
    SectionTitle(game.name, Modifier.testTag("stats-${game.id}"))
    Line(stringResource(R.string.stats_played), statistics.overall.played.toString())
    Line(stringResource(R.string.stats_won), statistics.overall.won.toString())
    Line(stringResource(R.string.stats_lost), statistics.overall.lost.toString())
    if (statistics.overall.drawn > 0) Line(stringResource(R.string.stats_drawn), statistics.overall.drawn.toString())
    Line(stringResource(R.string.stats_rate), "${statistics.overall.winRate}%")
    Line(stringResource(R.string.stats_average_score), "%.1f".format(statistics.averageScore))
    Line(stringResource(R.string.stats_best_score), statistics.bestScore.toString())
    Line(stringResource(R.string.stats_average_time), duration(statistics.averageMillis))
    Line(stringResource(R.string.stats_total_time), duration(statistics.totalMillis))
    game.extras(results).forEach { (label, value) -> Line(label, value) }

    Subtitle(stringResource(R.string.stats_by_difficulty))
    statistics.byDifficulty.forEach { (level, tally) -> Line(difficultyName(level), tallyText(tally)) }
    Subtitle(stringResource(R.string.stats_by_deck))
    statistics.byDeck.forEach { (deck, tally) -> Line(deckName(deck), tallyText(tally)) }
}

@Composable
private fun Subtitle(text: String) {
    Text(text, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
}
