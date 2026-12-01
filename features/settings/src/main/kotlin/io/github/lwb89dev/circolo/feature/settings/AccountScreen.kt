package io.github.lwb89dev.circolo.feature.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.SectionTitle

/** The ways to sign in, from the safest to the least safe. */
enum class AccountMethod { SIGNER_APP, BUNKER, SECRET_KEY }

enum class AccountError { INVALID_BUNKER_LINK, INVALID_SECRET_KEY, REFUSED, NO_ANSWER, NOT_SAVED }

data class AccountUi(
    /** The public key of who is signed in, as `npub1…`; `null` when nobody is. */
    val npub: String? = null,
    val method: AccountMethod? = null,
    val signerAppInstalled: Boolean = false,
    /** The login in progress. */
    val waiting: AccountMethod? = null,
    val error: AccountError? = null,
)

data class AccountActions(
    val signInWithApp: () -> Unit,
    val signInWithBunker: (link: String) -> Unit,
    val signInWithKey: (nsec: String) -> Unit,
    val cancel: () -> Unit,
    val signOut: () -> Unit,
    val copy: (String) -> Unit,
    val dismissError: () -> Unit,
)

@Composable
fun AccountScreen(ui: AccountUi, actions: AccountActions, onBack: () -> Unit) {
    PageScaffold(stringResource(R.string.account_title), onBack) {
        Text(stringResource(R.string.account_intro), style = MaterialTheme.typography.bodyMedium)
        if (ui.npub != null) {
            SignedIn(ui.npub, ui.method, actions)
        } else {
            SignedOut(ui, actions)
        }
        Spacer(Modifier.height(32.dp))
    }

    if (ui.error != null) {
        AlertDialog(
            onDismissRequest = actions.dismissError,
            text = {
                Text(
                    stringResource(
                        when (ui.error) {
                            AccountError.INVALID_BUNKER_LINK -> R.string.account_error_bunker_link
                            AccountError.INVALID_SECRET_KEY -> R.string.account_error_secret_key
                            AccountError.REFUSED -> R.string.account_error_refused
                            AccountError.NO_ANSWER -> R.string.account_error_no_answer
                            AccountError.NOT_SAVED -> R.string.account_error_not_saved
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(actions.dismissError) { Text(stringResource(io.github.lwb89dev.circolo.design.R.string.action_close)) }
            },
        )
    }
}

@Composable
private fun SignedIn(npub: String, method: AccountMethod?, actions: AccountActions) {
    var confirm by remember { mutableStateOf(false) }

    SectionTitle(stringResource(R.string.account_signed_in))
    SelectionContainer {
        Text(npub, Modifier.testTag("account-npub"), style = MaterialTheme.typography.bodyLarge)
    }
    if (method != null) {
        Text(
            stringResource(
                when (method) {
                    AccountMethod.SIGNER_APP -> R.string.account_with_app
                    AccountMethod.BUNKER -> R.string.account_with_bunker
                    AccountMethod.SECRET_KEY -> R.string.account_with_key
                },
            ),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    CircoloOutlinedButton(stringResource(R.string.account_copy), { actions.copy(npub) }, Modifier.fillMaxWidth().padding(top = 16.dp))
    CircoloOutlinedButton(stringResource(R.string.account_sign_out), { confirm = true }, Modifier.fillMaxWidth().padding(top = 8.dp))

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.account_sign_out)) },
            text = { Text(stringResource(R.string.account_sign_out_detail)) },
            confirmButton = {
                TextButton({
                    confirm = false
                    actions.signOut()
                }) { Text(stringResource(R.string.account_sign_out)) }
            },
            dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.settings_cancel)) } },
        )
    }
}

@Composable
private fun SignedOut(ui: AccountUi, actions: AccountActions) {
    // Deliberately not saveable: neither the link's secret nor a private key belongs in the saved state.
    var link by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    val idle = ui.waiting == null
    val connect = {
        if (idle && link.isNotBlank()) actions.signInWithBunker(link)
    }
    val useKey = {
        if (idle && key.isNotBlank()) {
            actions.signInWithKey(key)
            key = ""
        }
    }

    if (!idle) {
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            Text(stringResource(R.string.account_waiting), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
        }
        TextButton(actions.cancel) { Text(stringResource(R.string.settings_cancel)) }
    }

    SectionTitle(stringResource(R.string.account_app_title))
    Text(stringResource(R.string.account_app_detail), style = MaterialTheme.typography.bodyMedium)
    if (!ui.signerAppInstalled) {
        Text(
            stringResource(R.string.account_app_missing),
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    CircoloButton(
        stringResource(R.string.account_app_button),
        actions.signInWithApp,
        Modifier.fillMaxWidth().padding(top = 8.dp),
        enabled = idle && ui.signerAppInstalled,
    )

    SectionTitle(stringResource(R.string.account_bunker_title))
    Text(stringResource(R.string.account_bunker_detail), style = MaterialTheme.typography.bodyMedium)
    SecretField(link, { link = it }, R.string.account_bunker_field, hidden = false, "account-bunker", connect)
    CircoloOutlinedButton(
        stringResource(R.string.account_bunker_button),
        connect,
        Modifier.fillMaxWidth().padding(top = 8.dp),
        enabled = idle && link.isNotBlank(),
    )

    SectionTitle(stringResource(R.string.account_key_title))
    Text(
        stringResource(R.string.account_key_detail),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
    SecretField(key, { key = it }, R.string.account_key_field, hidden = true, "account-key", useKey)
    CircoloOutlinedButton(
        stringResource(R.string.account_key_button),
        useKey,
        Modifier.fillMaxWidth().padding(top = 8.dp).testTag("account-key-button"),
        enabled = idle && key.isNotBlank(),
    )
}

/** A field the keyboard is asked not to learn from; its “done” key does what the button below does. */
@Composable
private fun SecretField(value: String, onChange: (String) -> Unit, label: Int, hidden: Boolean, tag: String, onDone: () -> Unit) {
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth().padding(top = 8.dp).testTag(tag),
        label = { Text(stringResource(label)) },
        singleLine = true,
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}
