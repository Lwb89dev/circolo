package io.github.lwb89dev.circolo.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.design.ChoiceGroup
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.design.SwitchRow
import io.github.lwb89dev.circolo.design.TableSurface
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.persistence.AnimationSpeed
import io.github.lwb89dev.circolo.persistence.UserSettings

/** Outcome of export or import, to show to the user. */
sealed interface DataMessage {
    data object Exported : DataMessage
    data class Imported(val results: Int, val matches: Int) : DataMessage
    data object Failed : DataMessage
}

/** A deck that can be on the table: it has artwork. */
data class DeckOption(val id: String, val name: String)

data class SettingsActions(
    val update: ((UserSettings) -> UserSettings) -> Unit,
    /** Writes the export into the document chosen by the user. */
    val export: (android.net.Uri) -> Unit,
    val import: (android.net.Uri) -> Unit,
    val clearStatistics: () -> Unit,
    val dismissMessage: () -> Unit,
    val openAccount: () -> Unit,
    /** Opens a Lightning wallet on [SUPPORT_ADDRESS]; `false` when there is none. */
    val donate: () -> Boolean,
    val copySupportAddress: () -> Unit,
)

/** Where tips go: the author's Lightning address. */
const val SUPPORT_ADDRESS = "lwb89@blink.sv"

/** Enough of an `npub` to recognise it. */
private fun shortKey(npub: String): String = if (npub.length > 20) "${npub.take(12)}…${npub.takeLast(6)}" else npub

/** Three cards of the deck and its name; the chosen one is framed and ticked. */
@Composable
private fun DeckTile(deck: DeckOption, chosen: Boolean, onChoose: () -> Unit) {
    val frame = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier.width(150.dp)
            .selectable(chosen, role = Role.RadioButton, onClick = onChoose)
            .border(if (chosen) 2.dp else 1.dp, frame, MaterialTheme.shapes.medium)
            .padding(8.dp)
            .testTag("deck-choice-${deck.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
            listOf(Suit.COINS to Rank.ACE, Suit.CUPS to Rank.JACK, Suit.SWORDS to Rank.SEVEN).forEach { (suit, rank) ->
                PlayingCard(deck.id, CardFace.Suited(suit, rank), Modifier.width(48.dp), thumbnail = true, describe = false)
            }
        }
        Text(
            if (chosen) "✓ ${deck.name}" else deck.name,
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun themeName(theme: TableTheme): String = stringResource(
    when (theme) {
        TableTheme.CIRCOLO -> R.string.theme_circolo
        TableTheme.OSTERIA -> R.string.theme_osteria
        TableTheme.CAFFE -> R.string.theme_caffe
        TableTheme.TERRAZZA -> R.string.theme_terrazza
    },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    version: String,
    message: DataMessage?,
    decks: List<DeckOption>,
    /** The signed-in account's public key, or `null`. */
    account: String?,
    actions: SettingsActions,
    onBack: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    var noWallet by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(actions.export)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(actions.import)
    }
    val update = actions.update

    PageScaffold(stringResource(R.string.settings_title), onBack) {
        SectionTitle(stringResource(R.string.settings_table))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TableTheme.entries.forEach { theme ->
                val chosen = settings.tableTheme == theme.key
                Column(
                    Modifier.width(120.dp)
                        .selectable(chosen, role = Role.RadioButton) { update { it.copy(tableTheme = theme.key) } }
                        .testTag("theme-${theme.key}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TableSurface(theme, Modifier.size(120.dp, 80.dp).clip(MaterialTheme.shapes.medium)) {
                        if (chosen) Text("✓", Modifier.align(Alignment.Center), style = MaterialTheme.typography.displaySmall)
                    }
                    Text(themeName(theme), style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        SectionTitle(stringResource(R.string.settings_cards))
        Text(stringResource(R.string.settings_cards_detail), style = MaterialTheme.typography.bodyMedium)
        FlowRow(
            Modifier.padding(top = 8.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            decks.forEach { deck ->
                DeckTile(deck, chosen = settings.favoriteDeck == deck.id) { update { it.copy(favoriteDeck = deck.id) } }
            }
        }

        SectionTitle(stringResource(R.string.settings_animations))
        ChoiceGroup(
            AnimationSpeed.entries,
            settings.animationSpeed,
            {
                stringResource(
                    when (it) {
                        AnimationSpeed.FAST -> R.string.speed_fast
                        AnimationSpeed.NORMAL -> R.string.speed_normal
                        AnimationSpeed.RELAXED -> R.string.speed_relaxed
                    },
                )
            },
            { speed -> update { it.copy(animationSpeed = speed) } },
        )
        SwitchRow(
            stringResource(R.string.settings_double_speed),
            settings.doubleSpeed,
            { value -> update { it.copy(doubleSpeed = value) } },
            detail = stringResource(R.string.settings_double_speed_detail),
        )
        SwitchRow(
            stringResource(R.string.settings_reduced_motion),
            settings.reducedMotion,
            { value -> update { it.copy(reducedMotion = value) } },
        )

        SectionTitle(stringResource(R.string.settings_sound_section))
        SwitchRow(
            stringResource(R.string.settings_sound),
            settings.sound,
            { value -> update { it.copy(sound = value) } },
            detail = stringResource(R.string.settings_sound_detail),
        )
        SwitchRow(
            stringResource(R.string.settings_haptics),
            settings.haptics,
            { value -> update { it.copy(haptics = value) } },
            detail = stringResource(R.string.settings_haptics_detail),
        )

        SectionTitle(stringResource(R.string.settings_accessibility))
        SwitchRow(
            stringResource(R.string.settings_high_contrast),
            settings.highContrast,
            { value -> update { it.copy(highContrast = value) } },
        )
        SwitchRow(
            stringResource(R.string.settings_card_labels),
            settings.cardLabels,
            { value -> update { it.copy(cardLabels = value) } },
            detail = stringResource(R.string.settings_card_labels_detail),
        )

        SectionTitle(stringResource(R.string.settings_game))
        SwitchRow(
            stringResource(R.string.settings_captures),
            settings.showLegalCaptures,
            { value -> update { it.copy(showLegalCaptures = value) } },
            detail = stringResource(R.string.settings_captures_detail),
        )
        SwitchRow(
            stringResource(R.string.settings_assistant),
            settings.assistant,
            { value -> update { it.copy(assistant = value) } },
            detail = stringResource(R.string.settings_assistant_detail),
        )

        SectionTitle(stringResource(R.string.settings_online))
        Text(
            account?.let(::shortKey) ?: stringResource(R.string.settings_account_none),
            style = MaterialTheme.typography.bodyMedium,
        )
        CircoloOutlinedButton(
            stringResource(R.string.settings_account),
            actions.openAccount,
            Modifier.fillMaxWidth().padding(top = 8.dp).testTag("settings-account"),
        )

        SectionTitle(stringResource(R.string.settings_data))
        Text(stringResource(R.string.settings_data_detail), style = MaterialTheme.typography.bodyMedium)
        CircoloOutlinedButton(
            stringResource(R.string.settings_export),
            { export.launch("circolo-esportazione.json") },
            Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        CircoloOutlinedButton(
            stringResource(R.string.settings_import),
            { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        TextButton({ confirmClear = true }) {
            Text(stringResource(R.string.settings_clear), color = MaterialTheme.colorScheme.error)
        }

        SectionTitle(stringResource(R.string.settings_support))
        Text(stringResource(R.string.settings_support_detail), style = MaterialTheme.typography.bodyMedium)
        CircoloOutlinedButton(
            stringResource(R.string.settings_support_button),
            { noWallet = !actions.donate() },
            Modifier.fillMaxWidth().padding(top = 8.dp).testTag("settings-donate"),
        )

        SectionTitle(stringResource(R.string.settings_about))
        Text(stringResource(R.string.settings_version, version), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.settings_privacy), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.settings_licenses), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(32.dp))
    }

    if (noWallet) {
        AlertDialog(
            onDismissRequest = { noWallet = false },
            text = { SelectionContainer { Text(stringResource(R.string.settings_support_no_wallet, SUPPORT_ADDRESS)) } },
            confirmButton = {
                TextButton({
                    actions.copySupportAddress()
                    noWallet = false
                }) { Text(stringResource(R.string.settings_support_copy)) }
            },
            dismissButton = {
                TextButton({ noWallet = false }) { Text(stringResource(io.github.lwb89dev.circolo.design.R.string.action_close)) }
            },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.settings_clear)) },
            text = { Text(stringResource(R.string.settings_clear_confirm)) },
            confirmButton = {
                TextButton({
                    actions.clearStatistics()
                    confirmClear = false
                }) { Text(stringResource(R.string.settings_clear_yes)) }
            },
            dismissButton = {
                TextButton({ confirmClear = false }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }
    if (message != null) {
        AlertDialog(
            onDismissRequest = actions.dismissMessage,
            text = {
                Text(
                    when (message) {
                        DataMessage.Exported -> stringResource(R.string.data_exported)
                        is DataMessage.Imported -> stringResource(R.string.data_imported, message.results, message.matches)
                        DataMessage.Failed -> stringResource(R.string.data_failed)
                    },
                )
            },
            confirmButton = {
                TextButton(actions.dismissMessage) { Text(stringResource(io.github.lwb89dev.circolo.design.R.string.action_close)) }
            },
        )
    }
}
