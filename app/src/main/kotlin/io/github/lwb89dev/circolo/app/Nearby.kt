package io.github.lwb89dev.circolo.app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lwb89dev.circolo.R
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.feature.online.TableSessions
import io.github.lwb89dev.circolo.feature.online.errorText
import io.github.lwb89dev.circolo.multiplayer.cleanName
import io.github.lwb89dev.circolo.scopa.ui.SCOPA_GAME_ID
import kotlinx.serialization.json.JsonElement

@SuppressLint("MissingPermission") // Access is guarded by the permission check below.
@Composable
internal fun NearbyRouteScreen(
    tables: TableSessions,
    bluetooth: BluetoothTables,
    deckFor: (String, JsonElement) -> String,
    onCreate: (String) -> Unit,
    onTable: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val model = onlineViewModel(tables)
    val page by model.page.collectAsStateWithLifecycle()
    val current by tables.current.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }

    val granted = remember(refresh) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }
    val enabled = remember(refresh, granted) { granted && bluetooth.enabled }
    val devices = remember(refresh, enabled) { if (enabled) bluetooth.pairedDevices() else emptyList() }

    BackHandler(enabled = page.busy) { model.cancelOpening() }
    PageScaffold(stringResource(R.string.nearby_title), { if (page.busy) model.cancelOpening() else onBack() }) {
        Text(stringResource(R.string.nearby_intro), style = MaterialTheme.typography.bodyLarge)
        page.error?.let { Text(errorText(it), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
        current?.let {
            SectionTitle(onlineTitle(it.spec.gameId))
            CircoloButton(stringResource(R.string.nearby_back_to_table), onTable, Modifier.fillMaxWidth())
            return@PageScaffold
        }
        when {
            !bluetooth.available -> Text(stringResource(R.string.nearby_unavailable), Modifier.padding(top = 12.dp))
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !granted -> {
                Text(stringResource(R.string.nearby_permission_detail), Modifier.padding(top = 12.dp))
                CircoloButton(
                    stringResource(R.string.nearby_permission),
                    { permission.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                TextButton({
                    settings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)))
                }) { Text(stringResource(R.string.nearby_app_settings)) }
            }
            !enabled -> CircoloButton(
                stringResource(R.string.nearby_enable),
                { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            else -> {
                OutlinedTextField(
                    page.name, model::rename,
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    label = { Text(stringResource(R.string.nearby_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    enabled = !page.busy,
                )
                SectionTitle(stringResource(R.string.nearby_join))
                Text(stringResource(R.string.nearby_pair_detail), style = MaterialTheme.typography.bodyMedium)
                TextButton({ settings.launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }, enabled = !page.busy) {
                    Text(stringResource(R.string.nearby_pair))
                }
                if (page.busy) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                        Text(stringResource(R.string.nearby_waiting), Modifier.padding(start = 12.dp).weight(1f))
                        TextButton(model::cancelOpening) { Text(stringResource(android.R.string.cancel)) }
                    }
                }
                devices.forEach { device ->
                    val address = device.address.takeLast(5)
                    CircoloOutlinedButton(
                        cleanName(device.name)?.let { stringResource(R.string.nearby_device, it, address) } ?: address,
                        { model.joinNearby({ bluetooth.connect(device, it) }, deckFor, onTable) },
                        Modifier.fillMaxWidth().padding(top = 8.dp).testTag("nearby-device"),
                        enabled = !page.busy,
                    )
                }
                SectionTitle(stringResource(R.string.nearby_create))
                (listOf(SCOPA_GAME_ID) + GAME_CATALOG.map { it.id }).forEach { id ->
                    CircoloOutlinedButton(
                        onlineTitle(id),
                        {
                            model.clearError()
                            onCreate(id)
                        },
                        Modifier.fillMaxWidth().padding(top = 8.dp).testTag("nearby-create-$id"),
                        enabled = !page.busy,
                    )
                }
            }
        }
    }
}

@Composable
internal fun BluetoothAdmissions(bluetooth: BluetoothTables) {
    val requests by bluetooth.requests.collectAsStateWithLifecycle()
    SectionTitle(stringResource(R.string.nearby_title))
    Text(stringResource(R.string.nearby_host_detail), style = MaterialTheme.typography.bodyMedium)
    requests.forEach { request ->
        Text(
            request.name?.let { stringResource(R.string.nearby_device, it, request.addressSuffix) } ?: request.addressSuffix,
            Modifier.padding(top = 8.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircoloButton(
                stringResource(R.string.nearby_allow), { request.answer(true) },
                Modifier.weight(1f).testTag("nearby-allow"),
            )
            CircoloOutlinedButton(
                stringResource(R.string.nearby_deny), { request.answer(false) },
                Modifier.weight(1f).testTag("nearby-deny"),
            )
        }
    }
}
