package io.github.lwb89dev.circolo.scopa.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.ChoiceGroup
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.R as TableR

val SCOPA_TARGETS = listOf(11, 16, 21)

@Composable
fun difficultyName(level: Int): String = stringResource(
    listOf(R.string.level_1, R.string.level_2, R.string.level_3, R.string.level_4, R.string.level_5)[level - 1],
)

@Composable
private fun difficultyDetail(level: Int): String = stringResource(
    listOf(
        R.string.level_1_detail, R.string.level_2_detail, R.string.level_3_detail,
        R.string.level_4_detail, R.string.level_5_detail,
    )[level - 1],
)

/**
 * @param deckId deck used in the game
 * @param canResume there is a Scopa game in progress
 */
@Composable
fun ScopaSetupScreen(
    initial: ScopaSetup,
    deckName: String,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onStart: (ScopaSetup) -> Unit,
    onTutorial: () -> Unit,
) {
    var players by rememberSaveable { mutableIntStateOf(initial.players) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty) }
    var target by rememberSaveable { mutableIntStateOf(initial.target) }
    // Setting up a table for other people: the computer only fills the seats they leave.
    val shared = LocalTableSeats.current.role != null

    PageScaffold(stringResource(R.string.scopa_name), onBack) {
        Text(stringResource(R.string.scopa_tagline), style = MaterialTheme.typography.bodyLarge)
        if (canResume) {
            CircoloButton(
                stringResource(R.string.setup_resume),
                onResume,
                Modifier.fillMaxWidth().padding(top = 16.dp).testTag("resume"),
            )
            Text(
                stringResource(R.string.setup_replaces),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!shared) TextButton(onTutorial, Modifier.testTag("open-tutorial")) { Text(stringResource(io.github.lwb89dev.circolo.table.R.string.table_setup_tutorial)) }

        SectionTitle(stringResource(R.string.setup_players))
        ChoiceGroup(
            listOf(2, 4),
            players,
            { stringResource(if (it == 2) R.string.setup_players_2 else R.string.setup_players_4) },
            { players = it },
            detail = { if (it == 4 && !shared) stringResource(R.string.setup_players_4_detail) else null },
        )
        SectionTitle(stringResource(if (shared) TableR.string.table_setup_difficulty_shared else R.string.setup_difficulty))
        ChoiceGroup(
            (1..5).toList(),
            difficulty,
            { difficultyName(it) },
            { difficulty = it },
            detail = { difficultyDetail(it) },
        )
        SectionTitle(stringResource(R.string.setup_target))
        ChoiceGroup(SCOPA_TARGETS, target, { it.toString() }, { target = it })
        SectionTitle(stringResource(R.string.setup_deck))
        Text(stringResource(R.string.setup_deck_only, deckName), style = MaterialTheme.typography.bodyMedium)

        CircoloButton(
            stringResource(if (shared) TableR.string.table_setup_open_table else R.string.setup_start),
            { onStart(initial.copy(players = players, difficulty = difficulty, target = target, openCards = false)) },
            Modifier.fillMaxWidth().padding(top = 24.dp).testTag("start"),
        )
        Spacer(Modifier.height(32.dp))
    }
}
