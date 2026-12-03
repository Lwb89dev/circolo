package io.github.lwb89dev.circolo.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.PageScaffold

/** A game whose guided game can be opened, already described in words. */
data class LearnGame(val id: String, val title: String, val description: String, val done: Boolean)

/** All the guided games, one for each game. */
@Composable
fun LearnScreen(games: List<LearnGame>, onOpen: (String) -> Unit, onBack: () -> Unit) {
    PageScaffold(stringResource(R.string.home_learn), onBack) {
        Text(stringResource(R.string.home_learn_intro), style = MaterialTheme.typography.bodyLarge)
        games.forEach { game ->
            OutlinedCard({ onOpen(game.id) }, Modifier.fillMaxWidth().padding(top = 12.dp).testTag("learn-${game.id}")) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(game.title, style = MaterialTheme.typography.headlineSmall)
                    Text(game.description, style = MaterialTheme.typography.bodyMedium)
                    if (game.done) {
                        Text(
                            stringResource(R.string.home_learn_done),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}
