package io.github.lwb89dev.circolo.app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import io.github.lwb89dev.circolo.scopa.ui.SCOPA_GAME_ID
import kotlinx.serialization.json.JsonElement

private enum class NearbyTab { JOIN, CREATE }

@SuppressLint("MissingPermission") // Access is guarded by the permission checks on BluetoothTables.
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
    var tab by rememberSaveable { mutableStateOf(NearbyTab.JOIN) }
    var showOtherDevices by rememberSaveable { mutableStateOf(false) }
    var connectingTarget by remember { mutableStateOf<String?>(null) }
    var connectingPhase by remember { mutableStateOf(BluetoothConnectPhase.CONNECTING) }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }

    val canConnect = remember(refresh) { bluetooth.canConnect() }
    val canScan = remember(refresh) { bluetooth.canScan() }
    val scanState by remember(bluetooth, canConnect, canScan) { bluetooth.observeDevices() }
        .collectAsStateWithLifecycle(BluetoothScanState(enabled = canConnect && bluetooth.enabled))

    LaunchedEffect(page.busy) {
        if (!page.busy) connectingTarget = null
    }

    LaunchedEffect(tab, canConnect, canScan, scanState.enabled, current) {
        if (current == null && tab == NearbyTab.JOIN && canConnect && canScan && scanState.enabled) {
            bluetooth.startDiscovery()
        } else {
            bluetooth.stopDiscovery()
        }
    }

    DisposableEffect(bluetooth) {
        onDispose { bluetooth.stopDiscovery() }
    }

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
            !canConnect -> {
                Text(stringResource(R.string.nearby_permission_detail), Modifier.padding(top = 12.dp))
                CircoloButton(
                    stringResource(R.string.nearby_permission),
                    { permissions.launch(bluetooth.requiredPermissions()) },
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                TextButton({
                    runCatching {
                        settings.launch(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    }
                }) { Text(stringResource(R.string.nearby_app_settings)) }
            }
            !scanState.enabled -> CircoloButton(
                stringResource(R.string.nearby_enable),
                { runCatching { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } },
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

                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    SegmentedButton(
                        selected = tab == NearbyTab.JOIN,
                        onClick = { tab = NearbyTab.JOIN },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        enabled = !page.busy,
                        modifier = Modifier.testTag("nearby-tab-join"),
                    ) { Text(stringResource(R.string.nearby_tab_join)) }
                    SegmentedButton(
                        selected = tab == NearbyTab.CREATE,
                        onClick = { tab = NearbyTab.CREATE },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        enabled = !page.busy,
                        modifier = Modifier.testTag("nearby-tab-create"),
                    ) { Text(stringResource(R.string.nearby_tab_create)) }
                }

                when (tab) {
                    NearbyTab.JOIN -> JoinNearbySection(
                        scanState = scanState,
                        canScan = canScan,
                        busy = page.busy,
                        connectingTarget = connectingTarget,
                        connectingPhase = connectingPhase,
                        showOtherDevices = showOtherDevices,
                        onToggleOtherDevices = { showOtherDevices = !showOtherDevices },
                        onAllowScan = { permissions.launch(bluetooth.requiredPermissions()) },
                        onScanAgain = { bluetooth.startDiscovery() },
                        onCancel = model::cancelOpening,
                        onOpenSettings = { runCatching { settings.launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } },
                        onSelect = { item ->
                            connectingTarget = item.name ?: item.addressSuffix
                            connectingPhase = if (item.paired) {
                                BluetoothConnectPhase.CONNECTING
                            } else {
                                BluetoothConnectPhase.PAIRING
                            }
                            model.joinNearby(
                                connect = { scope ->
                                    bluetooth.connect(item.device, scope) { phase -> connectingPhase = phase }
                                },
                                deckFor = deckFor,
                                then = onTable,
                            )
                        },
                    )
                    NearbyTab.CREATE -> CreateNearbySection(
                        busy = page.busy,
                        onCreate = { id ->
                            model.clearError()
                            onCreate(id)
                        },
                    )
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun JoinNearbySection(
    scanState: BluetoothScanState,
    canScan: Boolean,
    busy: Boolean,
    connectingTarget: String?,
    connectingPhase: BluetoothConnectPhase,
    showOtherDevices: Boolean,
    onToggleOtherDevices: () -> Unit,
    onAllowScan: () -> Unit,
    onScanAgain: () -> Unit,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelect: (NearbyDevice) -> Unit,
) {
    if (!canScan) {
        OutlinedCard(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.nearby_scan_permission_detail), style = MaterialTheme.typography.bodyMedium)
                CircoloButton(stringResource(R.string.nearby_scan_permission), onAllowScan, Modifier.fillMaxWidth())
            }
        }
    }

    if (busy) {
        val target = connectingTarget.orEmpty()
        val message = when (connectingPhase) {
            BluetoothConnectPhase.PAIRING -> stringResource(R.string.nearby_pairing, target)
            BluetoothConnectPhase.CONNECTING ->
                if (target.isNotEmpty()) stringResource(R.string.nearby_waiting_device, target)
                else stringResource(R.string.nearby_waiting)
        }
        OutlinedCard(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                Text(message, Modifier.padding(start = 12.dp).weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onCancel) { Text(stringResource(android.R.string.cancel)) }
            }
        }
    }

    val allDevices = scanState.devices
    val primaryDevices = remember(allDevices, showOtherDevices) {
        allDevices.filter { it.likelyHost || showOtherDevices }
    }
    val hiddenOtherCount = remember(allDevices) { allDevices.count { !it.likelyHost } }
    val discoveredNow = remember(primaryDevices) { primaryDevices.filter { it.discovered } }
    val pairedSaved = remember(primaryDevices) { primaryDevices.filter { it.paired && !it.discovered } }
    val duplicateNames = remember(primaryDevices) {
        primaryDevices.mapNotNull { it.name }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    }

    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.nearby_devices_title),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.secondary,
        )
        if (scanState.scanning) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    stringResource(R.string.nearby_scanning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (canScan) {
            TextButton(onScanAgain, enabled = !busy, modifier = Modifier.testTag("nearby-scan")) {
                Text(stringResource(R.string.nearby_scan_again))
            }
        }
    }

    if (discoveredNow.isNotEmpty()) {
        discoveredNow.forEach { item ->
            DeviceRow(
                item = item,
                showSuffix = item.name == null || item.name in duplicateNames,
                status = stringResource(if (item.paired) R.string.nearby_status_paired else R.string.nearby_status_nearby),
                enabled = !busy,
                onClick = { onSelect(item) },
            )
        }
    }

    if (pairedSaved.isNotEmpty()) {
        Text(
            stringResource(R.string.nearby_paired_title),
            Modifier.padding(top = 16.dp, bottom = 4.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        pairedSaved.forEach { item ->
            DeviceRow(
                item = item,
                showSuffix = item.name == null || item.name in duplicateNames,
                status = stringResource(R.string.nearby_status_paired),
                enabled = !busy,
                onClick = { onSelect(item) },
            )
        }
    }

    if (discoveredNow.isEmpty() && pairedSaved.isEmpty()) {
        Text(
            stringResource(if (scanState.scanning) R.string.nearby_empty_scanning else R.string.nearby_empty),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hiddenOtherCount > 0) {
            TextButton(onToggleOtherDevices, enabled = !busy) {
                Text(
                    stringResource(
                        if (showOtherDevices) R.string.nearby_hide_other else R.string.nearby_show_other,
                        hiddenOtherCount,
                    ),
                )
            }
        } else {
            Spacer(Modifier.size(1.dp))
        }
        TextButton(onOpenSettings, enabled = !busy) {
            Text(stringResource(R.string.nearby_pair))
        }
    }
}

@Composable
private fun DeviceRow(
    item: NearbyDevice,
    showSuffix: Boolean,
    status: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val label = when {
        item.name == null -> item.addressSuffix
        showSuffix -> stringResource(R.string.nearby_device, item.name, item.addressSuffix)
        else -> item.name
    }
    OutlinedCard(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("nearby-device"),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CreateNearbySection(
    busy: Boolean,
    onCreate: (String) -> Unit,
) {
    Text(
        stringResource(R.string.nearby_create_detail),
        Modifier.padding(top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    (listOf(SCOPA_GAME_ID) + GAME_CATALOG.map { it.id }).forEach { id ->
        CircoloOutlinedButton(
            onlineTitle(id),
            { onCreate(id) },
            Modifier.fillMaxWidth().padding(top = 8.dp).testTag("nearby-create-$id"),
            enabled = !busy,
        )
    }
}

@Composable
internal fun BluetoothAdmissions(bluetooth: BluetoothTables) {
    val requests by bluetooth.requests.collectAsStateWithLifecycle()
    val discoverable by remember(bluetooth) { bluetooth.observeDiscoverable() }
        .collectAsStateWithLifecycle(bluetooth.discoverable)
    var askedVisible by rememberSaveable { mutableStateOf(false) }
    val makeVisible = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    val requestVisible: () -> Unit = {
        runCatching { makeVisible.launch(bluetooth.discoverableIntent()) }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (bluetooth.canAdvertise()) requestVisible()
    }

    LaunchedEffect(bluetooth, discoverable) {
        if (!askedVisible && !discoverable && bluetooth.enabled && bluetooth.canAdvertise()) {
            askedVisible = true
            requestVisible()
        }
    }

    SectionTitle(stringResource(R.string.nearby_title))
    Text(stringResource(R.string.nearby_host_detail), style = MaterialTheme.typography.bodyMedium)

    OutlinedCard(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(if (discoverable) R.string.nearby_visible_on else R.string.nearby_visible_off),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = if (discoverable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!discoverable) {
                TextButton(
                    {
                        if (bluetooth.canAdvertise()) {
                            requestVisible()
                        } else {
                            permissions.launch(bluetooth.requiredPermissions())
                        }
                    },
                    modifier = Modifier.testTag("nearby-make-visible"),
                ) { Text(stringResource(R.string.nearby_make_visible)) }
            }
        }
    }

    requests.forEach { request ->
        OutlinedCard(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    request.name?.let { stringResource(R.string.nearby_device, it, request.addressSuffix) }
                        ?: request.addressSuffix,
                    style = MaterialTheme.typography.titleSmall,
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
    }
}
