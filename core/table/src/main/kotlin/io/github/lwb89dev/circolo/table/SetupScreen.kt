package io.github.lwb89dev.circolo.table

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.ChoiceGroup
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.SectionTitle

/** Opens the guided game of the game being set up; absent where there is none to offer. */
val LocalTutorialLink = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Settings of a game. Game-specific choices go in [options]; opponent, deck and start are the same for all.
 *
 * @param levelDetails description of each opponent offered, from the weakest
 */
@Composable
fun GameSetupScreen(
    title: String,
    tagline: String,
    difficulty: Int,
    onDifficulty: (Int) -> Unit,
    levelDetails: List<String>,
    deckName: String,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (openCards: Boolean) -> Unit,
    options: @Composable ColumnScope.() -> Unit,
) {
    // Setting up a table for other people: the same choices, the computer only fills what they leave.
    val shared = LocalTableSeats.current.role != null
    PageScaffold(title, onBack) {
        Text(tagline, style = MaterialTheme.typography.bodyLarge)
        if (canResume) {
            CircoloButton(
                stringResource(R.string.table_setup_resume),
                onResume,
                Modifier.fillMaxWidth().padding(top = 16.dp).testTag("resume"),
            )
            Text(
                stringResource(R.string.table_setup_replaces),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onRules, Modifier.testTag("setup-rules")) { Text(stringResource(R.string.table_setup_rules)) }
        val tutorial = LocalTutorialLink.current
        if (tutorial != null && !shared) {
            TextButton(tutorial, Modifier.testTag("open-tutorial")) { Text(stringResource(R.string.table_setup_tutorial)) }
        }

        options()

        SectionTitle(stringResource(if (shared) R.string.table_setup_difficulty_shared else R.string.table_setup_difficulty))
        ChoiceGroup(
            (1..levelDetails.size).toList(),
            difficulty.coerceAtMost(levelDetails.size),
            { difficultyName(it) },
            onDifficulty,
            detail = { levelDetails[it - 1] },
        )
        SectionTitle(stringResource(R.string.table_setup_deck))
        Text(stringResource(R.string.table_setup_deck_note, deckName), style = MaterialTheme.typography.bodyMedium)

        CircoloButton(
            stringResource(if (shared) R.string.table_setup_open_table else R.string.table_setup_start),
            { onStart(false) },
            Modifier.fillMaxWidth().padding(top = 24.dp).testTag("start"),
        )
        if (!shared) {
            CircoloOutlinedButton(
                stringResource(R.string.table_setup_open_cards),
                { onStart(true) },
                Modifier.fillMaxWidth().padding(top = 8.dp).testTag("start-open"),
            )
        }
        Spacer(Modifier.height(32.dp))
    }
}
