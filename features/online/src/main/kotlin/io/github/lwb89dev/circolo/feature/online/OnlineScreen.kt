package io.github.lwb89dev.circolo.feature.online

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.SectionTitle

/** A game a table can be opened for. */
data class OnlineGameChoice(val id: String, val title: String)

data class OnlineUi(
    val signedIn: Boolean,
    val name: String,
    val link: String,
    val games: List<OnlineGameChoice>,
    /** The title of the game of a table left open, if there is one. */
    val saved: String? = null,
    /** The title of the game of the table the app is at right now. */
    val current: String? = null,
    val busy: Boolean = false,
    val error: TableError? = null,
)

class OnlineActions(
    val signIn: () -> Unit,
    val rename: (String) -> Unit,
    val editLink: (String) -> Unit,
    val paste: () -> Unit,
    val join: () -> Unit,
    val create: (gameId: String) -> Unit,
    val back: () -> Unit,
    val resume: () -> Unit,
    val forget: () -> Unit,
)

@Composable
fun OnlineScreen(ui: OnlineUi, actions: OnlineActions, onBack: () -> Unit) {
    PageScaffold(stringResource(R.string.online_title), onBack) {
        Text(stringResource(R.string.online_intro), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.online_trust),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        ui.error?.let {
            Text(
                errorText(it),
                Modifier.padding(top = 12.dp).testTag("online-error"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (!ui.signedIn) {
            Text(stringResource(R.string.online_sign_in_why), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyMedium)
            CircoloButton(
                stringResource(R.string.online_sign_in),
                actions.signIn,
                Modifier.fillMaxWidth().padding(top = 8.dp).testTag("online-sign-in"),
            )
            Spacer(Modifier.height(32.dp))
            return@PageScaffold
        }

        if (ui.busy) {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                Text(stringResource(R.string.online_working), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (ui.current != null) {
            TableCard(ui.current, stringResource(R.string.online_current)) {
                CircoloButton(stringResource(R.string.online_back), actions.back, Modifier.fillMaxWidth().testTag("online-back"))
            }
        } else if (ui.saved != null) {
            TableCard(ui.saved, stringResource(R.string.online_saved)) {
                CircoloButton(
                    stringResource(R.string.online_resume),
                    actions.resume,
                    Modifier.fillMaxWidth().testTag("online-resume"),
                    enabled = !ui.busy,
                )
                TextButton(actions.forget, Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.online_forget), color = MaterialTheme.colorScheme.error)
                }
            }
        }

        SectionTitle(stringResource(R.string.online_name_title))
        OutlinedTextField(
            ui.name,
            actions.rename,
            Modifier.fillMaxWidth().testTag("online-name"),
            label = { Text(stringResource(R.string.online_name)) },
            singleLine = true,
        )

        // One table at a time: the one in progress is left from its own screen before another is taken.
        val free = ui.current == null
        if (!free) {
            Text(
                stringResource(R.string.online_one_at_a_time),
                Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionTitle(stringResource(R.string.online_join_title))
        OutlinedTextField(
            ui.link,
            actions.editLink,
            Modifier.fillMaxWidth().testTag("online-link"),
            label = { Text(stringResource(R.string.online_link)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { if (free && !ui.busy && ui.link.isNotBlank()) actions.join() }),
        )
        Row(Modifier.fillMaxWidth()) {
            TextButton(actions.paste) { Text(stringResource(R.string.online_paste)) }
        }
        CircoloButton(
            stringResource(R.string.online_join),
            actions.join,
            Modifier.fillMaxWidth().testTag("online-join"),
            enabled = free && !ui.busy && ui.link.isNotBlank(),
        )

        SectionTitle(stringResource(R.string.online_create_title))
        Text(stringResource(R.string.online_create_detail), style = MaterialTheme.typography.bodyMedium)
        ui.games.forEach { game ->
            CircoloOutlinedButton(
                game.title,
                { actions.create(game.id) },
                Modifier.fillMaxWidth().padding(top = 8.dp).testTag("online-create-${game.id}"),
                enabled = free && !ui.busy,
            )
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun TableCard(title: String, detail: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(detail, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium)
            content()
        }
    }
}

@Composable
fun errorText(error: TableError): String = stringResource(
    when (error) {
        TableError.NOT_SIGNED_IN -> R.string.online_error_not_signed_in
        TableError.NOT_SIGNED -> R.string.online_error_not_signed
        TableError.BAD_INVITE -> R.string.online_error_invite
        TableError.UNKNOWN_GAME -> R.string.online_error_game
        TableError.OLD_TABLE -> R.string.online_error_old_table
        TableError.NEARBY_CONNECTION -> R.string.online_error_nearby
    },
)
