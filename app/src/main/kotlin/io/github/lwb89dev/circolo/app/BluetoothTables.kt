package io.github.lwb89dev.circolo.app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import io.github.lwb89dev.circolo.feature.online.NearbyInvitation
import io.github.lwb89dev.circolo.multiplayer.NearbyTransportFactory
import io.github.lwb89dev.circolo.multiplayer.SessionKey
import io.github.lwb89dev.circolo.multiplayer.TableInvite
import io.github.lwb89dev.circolo.multiplayer.TableProtocol
import io.github.lwb89dev.circolo.multiplayer.TableTransport
import io.github.lwb89dev.circolo.multiplayer.cleanName
import io.github.lwb89dev.circolo.nostr.NostrEvent
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.SecureRandom
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val SERVICE_ID = UUID.fromString("30665c53-d894-4f9b-97bf-64eab67838a6")
private const val HANDSHAKE = "Circolo40 Bluetooth 1"
private const val MAX_CONNECTIONS = 10
private const val FRAME_BYTES = 96 * 1024
private const val CONTROL_BYTES = 2048
private const val APPROVAL_MILLIS = 45_000L
private const val PAIRING_MILLIS = 60_000L
private const val CONNECT_MILLIS = 15_000L
private const val FRAME_MILLIS = 70_000L
private const val POST_BOND_SETTLE_MILLIS = 500L
private const val POST_BOND_RETRY_MILLIS = 800L
internal const val DISCOVERABLE_SECONDS = 300
private val publicKeyFormat = Regex("[0-9a-f]{64}")
private val random = SecureRandom()

internal enum class BluetoothConnectPhase {
    PAIRING,
    CONNECTING,
}

internal data class NearbyDevice(
    val device: BluetoothDevice,
    val address: String,
    val name: String?,
    val paired: Boolean,
    val discovered: Boolean,
    val likelyHost: Boolean,
) {
    val addressSuffix: String get() = address.takeLast(5)
}

internal data class BluetoothScanState(
    val enabled: Boolean = false,
    val discoverable: Boolean = false,
    val scanning: Boolean = false,
    val devices: List<NearbyDevice> = emptyList(),
)

internal class BluetoothJoinRequest internal constructor(
    val name: String?,
    val addressSuffix: String,
    internal val decision: CompletableDeferred<Boolean>,
) {
    fun answer(allow: Boolean) {
        decision.complete(allow)
    }
}

internal fun isLikelyHostClass(majorClass: Int?): Boolean = when (majorClass) {
    null,
    BluetoothClass.Device.Major.PHONE,
    BluetoothClass.Device.Major.COMPUTER,
    BluetoothClass.Device.Major.UNCATEGORIZED,
    BluetoothClass.Device.Major.MISC,
    -> true
    else -> false
}

internal fun sortNearbyDevices(devices: Collection<NearbyDevice>): List<NearbyDevice> =
    devices.sortedWith(
        compareByDescending<NearbyDevice> { it.discovered }
            .thenByDescending { it.likelyHost }
            .thenByDescending { it.paired }
            .thenBy { (it.name ?: it.address).lowercase() }
            .thenBy { it.address },
    )

/** A table uses Android's authenticated RFCOMM sockets between bonded devices, with in-app discovery and pairing. */
@SuppressLint("MissingPermission") // Access is guarded by the permission checks below.
internal class BluetoothTables(context: Context) {
    private val appContext = context.applicationContext
    private val adapter = appContext.getSystemService(BluetoothManager::class.java)?.adapter
    private val pending = MutableStateFlow<List<BluetoothJoinRequest>>(emptyList())
    val requests = pending.asStateFlow()

    val available: Boolean get() = adapter != null
    val enabled: Boolean get() = adapter?.isEnabled == true

    fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun canConnect(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun canScan(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    fun canAdvertise(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED

    val discoverable: Boolean
        get() = try {
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || canScan()) &&
                adapter?.scanMode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE
        } catch (_: SecurityException) {
            false
        }

    fun discoverableIntent(durationSeconds: Int = DISCOVERABLE_SECONDS): Intent =
        Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
            .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, durationSeconds)

    fun pairedDevices(): List<BluetoothDevice> = try {
        if (!canConnect() || !enabled) emptyList()
        else adapter?.bondedDevices.orEmpty().sortedBy { safeDeviceName(it) ?: it.address }
    } catch (_: SecurityException) {
        emptyList()
    }

    fun startDiscovery(): Boolean {
        val bluetooth = adapter ?: return false
        if (!enabled || !canScan()) return false
        return try {
            if (bluetooth.isDiscovering) bluetooth.cancelDiscovery()
            bluetooth.startDiscovery()
        } catch (_: SecurityException) {
            false
        }
    }

    fun stopDiscovery() {
        val bluetooth = adapter ?: return
        if (!canScan()) return
        try {
            if (bluetooth.isDiscovering) bluetooth.cancelDiscovery()
        } catch (_: SecurityException) {
            // Permission may have been revoked while leaving the screen.
        }
    }

    /** Live Bluetooth radio, discovery and paired/nearby device list for the Nearby screen. */
    fun observeDevices(): Flow<BluetoothScanState> = callbackFlow {
        val discovered = LinkedHashMap<String, NearbyDevice>()
        var isScanning = safeIsDiscovering()

        fun emitState() {
            val isOn = enabled
            if (!isOn) {
                discovered.clear()
                isScanning = false
            }
            val merged = LinkedHashMap<String, NearbyDevice>()
            if (isOn && canConnect()) {
                for (device in pairedDevices()) {
                    val address = device.address ?: continue
                    val seen = discovered[address]
                    val name = cleanName(safeDeviceName(device)) ?: seen?.name
                    merged[address] = NearbyDevice(
                        device = device,
                        address = address,
                        name = name,
                        paired = true,
                        discovered = seen != null,
                        likelyHost = isLikelyHostClass(safeMajorClass(device)),
                    )
                }
            }
            if (isOn) {
                for ((address, found) in discovered) {
                    if (address !in merged) {
                        val isPhone = safeMajorClass(found.device) == BluetoothClass.Device.Major.PHONE
                        if (found.name != null || isPhone) merged[address] = found
                    }
                }
            }
            trySend(
                BluetoothScanState(
                    enabled = isOn,
                    discoverable = isOn && discoverable,
                    scanning = isOn && isScanning,
                    devices = sortNearbyDevices(merged.values),
                ),
            )
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    BluetoothAdapter.ACTION_STATE_CHANGED -> emitState()
                    BluetoothAdapter.ACTION_SCAN_MODE_CHANGED -> emitState()
                    BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                        isScanning = true
                        emitState()
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        isScanning = false
                        emitState()
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> emitState()
                    BluetoothDevice.ACTION_FOUND, BluetoothDevice.ACTION_NAME_CHANGED -> {
                        val device = IntentCompat.getParcelableExtra(
                            intent,
                            BluetoothDevice.EXTRA_DEVICE,
                            BluetoothDevice::class.java,
                        ) ?: return
                        if (safeDeviceType(device) == BluetoothDevice.DEVICE_TYPE_LE) return
                        val address = device.address ?: return
                        val previous = discovered[address]
                        val intentName = cleanName(intent.getStringExtra(BluetoothDevice.EXTRA_NAME))
                        val deviceName = cleanName(safeDeviceName(device))
                        val name = intentName ?: deviceName ?: previous?.name
                        val paired = safeBondState(device) == BluetoothDevice.BOND_BONDED
                        discovered[address] = NearbyDevice(
                            device = device,
                            address = address,
                            name = name,
                            paired = paired,
                            discovered = true,
                            likelyHost = isLikelyHostClass(safeMajorClass(device)),
                        )
                        emitState()
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_SCAN_MODE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        emitState()

        awaitClose {
            stopDiscovery()
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }

    /** Live discoverability state for the host lobby. */
    fun observeDiscoverable(): Flow<Boolean> = callbackFlow {
        fun emit() {
            trySend(enabled && discoverable)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = emit()
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_SCAN_MODE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        emit()
        awaitClose { runCatching { appContext.unregisterReceiver(receiver) } }
    }.distinctUntilChanged()

    fun host(): NearbyTransportFactory = NearbyTransportFactory { invite, key, scope, receive ->
        val bluetooth = adapter ?: throw IOException("Bluetooth unavailable")
        val listen = {
            if (!bluetooth.isEnabled) throw IOException("Bluetooth unavailable")
            bluetooth.listenUsingRfcommWithServiceRecord("Circolo 40", SERVICE_ID)
        }
        withContext(Dispatchers.IO) {
            HostBluetooth(listen(), listen, invite, key.publicKey, scope, receive, pending).also { it.start() }
        }
    }

    suspend fun connect(
        device: BluetoothDevice,
        scope: CoroutineScope,
        onPhase: (BluetoothConnectPhase) -> Unit = {},
    ): NearbyInvitation {
        stopDiscovery()
        val newlyBonded = if (safeBondState(device) != BluetoothDevice.BOND_BONDED) {
            onPhase(BluetoothConnectPhase.PAIRING)
            ensureBonded(device)
            // Give the Android Bluetooth stack and SDP cache a moment after bonding finishes.
            delay(POST_BOND_SETTLE_MILLIS)
            true
        } else {
            false
        }
        onPhase(BluetoothConnectPhase.CONNECTING)
        // The same session key proves ownership when this guest reconnects.
        val key = SessionKey()
        val (invite, first) = try {
            dial(device, scope, key, ::stopDiscovery)
        } catch (error: IOException) {
            if (!newlyBonded) throw error
            delay(POST_BOND_RETRY_MILLIS)
            dial(device, scope, key, ::stopDiscovery)
        }
        scope.closeOnCancel(first::close)
        return NearbyInvitation(invite, NearbyTransportFactory { expected, session, tableScope, receive ->
            check(expected == invite && session === key)
            GuestBluetooth(device, first, invite, key, tableScope, receive, ::stopDiscovery).also { it.start() }
        }, key)
    }

    private suspend fun ensureBonded(device: BluetoothDevice) {
        if (safeBondState(device) == BluetoothDevice.BOND_BONDED) return
        val address = device.address ?: throw IOException("Bluetooth device address unavailable")
        val result = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                val changed = IntentCompat.getParcelableExtra(
                    intent,
                    BluetoothDevice.EXTRA_DEVICE,
                    BluetoothDevice::class.java,
                ) ?: return
                if (changed.address != address) return
                when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)) {
                    BluetoothDevice.BOND_BONDED -> result.complete(true)
                    BluetoothDevice.BOND_NONE -> result.complete(false)
                }
            }
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED,
        )
        try {
            if (safeBondState(device) == BluetoothDevice.BOND_BONDED) return
            if (safeBondState(device) == BluetoothDevice.BOND_NONE && !device.createBond()) {
                throw IOException("Could not start Bluetooth pairing")
            }
            val bonded = withTimeoutOrNull(PAIRING_MILLIS) { result.await() }
            if (bonded != true) throw IOException("Bluetooth pairing was not completed")
        } finally {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }

    private fun safeIsDiscovering(): Boolean = try {
        canScan() && adapter?.isDiscovering == true
    } catch (_: SecurityException) {
        false
    }

    private fun safeDeviceName(device: BluetoothDevice): String? = try {
        if (canConnect()) device.name else null
    } catch (_: SecurityException) {
        null
    }

    private fun safeBondState(device: BluetoothDevice): Int = try {
        if (canConnect()) device.bondState else BluetoothDevice.BOND_NONE
    } catch (_: SecurityException) {
        BluetoothDevice.BOND_NONE
    }

    private fun safeMajorClass(device: BluetoothDevice): Int? = try {
        if (canConnect()) device.bluetoothClass?.majorDeviceClass else null
    } catch (_: SecurityException) {
        null
    }

    private fun safeDeviceType(device: BluetoothDevice): Int = try {
        if (canConnect()) device.type else BluetoothDevice.DEVICE_TYPE_UNKNOWN
    } catch (_: SecurityException) {
        BluetoothDevice.DEVICE_TYPE_UNKNOWN
    }
}

private class HostBluetooth(
    initialServer: BluetoothServerSocket,
    private val listen: () -> BluetoothServerSocket,
    private val invite: TableInvite,
    private val hostKey: String,
    private val scope: CoroutineScope,
    private val receive: (NostrEvent) -> Boolean,
    private val pending: MutableStateFlow<List<BluetoothJoinRequest>>,
) : TableTransport {
    private val lock = Any()
    private val connections = mutableMapOf<String, Wire>()
    private val peers = mutableMapOf<String, Peer>()
    private val approved = LinkedHashMap<String, String>()
    private val admissions = mutableSetOf<BluetoothJoinRequest>()
    private var server: BluetoothServerSocket? = initialServer
    private var admitting = true
    private var closed = false

    fun start() {
        scope.closeOnCancel(::close)
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                var listener: BluetoothServerSocket? = null
                try {
                    listener = synchronized(lock) {
                        if (closed) return@launch
                        server ?: listen().also { server = it }
                    }
                    while (isActive) {
                        val socket = listener.accept()
                        try {
                            accept(socket)
                        } catch (_: SecurityException) {
                            socket.closeQuietly()
                        }
                    }
                } catch (_: IOException) {
                    // Android interrupts accept when the radio goes off. Listen again once it is back.
                } catch (_: SecurityException) {
                    // Access may be revoked from Android settings while the room is open.
                } finally {
                    synchronized(lock) {
                        if (server === listener) server = null
                    }
                    listener?.closeQuietly()
                }
                if (synchronized(lock) { closed }) break
                delay(3_000L)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun accept(socket: BluetoothSocket) {
        val device = socket.remoteDevice
        val address = device.address
        val wire = Wire(socket)
        var replacedWire: Wire? = null
        val accepted = synchronized(lock) {
            val replacing = address in connections
            if (closed || device.bondState != BluetoothDevice.BOND_BONDED ||
                (!replacing && connections.size >= MAX_CONNECTIONS)
            ) false else {
                // If the same bonded phone reconnects before a half-open socket times out, replace the stale one.
                replacedWire = connections.put(address, wire)
                true
            }
        }
        replacedWire?.close()
        if (!accepted) {
            wire.close()
            return
        }
        scope.launch {
            var peer: Peer? = null
            try {
                val guest = wire.timed(scope, CONNECT_MILLIS) { challenge() }
                val known = synchronized(lock) { approved[address] == guest }
                if (!known && !admit(device, guest)) return@launch
                val connected = Peer(wire, guest, hostKey)
                peer = connected
                var replacedPeer: Peer? = null
                val registered = synchronized(lock) {
                    if (closed) false
                    else if (guest in peers && !known) false
                    else {
                        replacedPeer = peers.put(guest, connected)
                        true
                    }
                }
                replacedPeer?.close()
                if (!registered) return@launch
                wire.timed(scope, CONNECT_MILLIS) { write(invite.toNearbyLink(), CONTROL_BYTES) }
                connected.run(scope, receive)
            } catch (_: IOException) {
                // One failed connection never interrupts the other seats.
            } catch (_: SecurityException) {
                // Android permissions can change while the room is open.
            } finally {
                wire.close()
                synchronized(lock) {
                    connections.remove(address, wire)
                    peer?.let { peers.remove(it.sender, it) }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun admit(device: BluetoothDevice, guest: String): Boolean {
        val address = device.address
        val request = BluetoothJoinRequest(cleanName(device.name), address.takeLast(5), CompletableDeferred())
        synchronized(lock) {
            if (closed || !admitting) return false
            admissions.add(request)
            pending.update { it + request }
        }
        try {
            if (withTimeoutOrNull(APPROVAL_MILLIS) { request.decision.await() } != true) return false
            return synchronized(lock) {
                if (closed || !admitting || guest in peers) false else {
                    approved[address] = guest
                    if (approved.size > 32) approved.remove(approved.keys.first())
                    true
                }
            }
        } finally {
            synchronized(lock) {
                admissions.remove(request)
                pending.update { it - request }
            }
        }
    }

    override fun publish(event: NostrEvent) {
        val peer = synchronized(lock) { peers[event.tag("p")] }
        peer?.send(event)
    }

    override suspend fun flush() = flushPeers(synchronized(lock) { peers.values.toList() })

    override fun stopAdmissions() {
        synchronized(lock) {
            admitting = false
            admissions.forEach { it.answer(false) }
            pending.update { it - admissions }
        }
    }

    override fun close() {
        val (listener, wires) = synchronized(lock) {
            if (closed) return
            closed = true
            stopAdmissions()
            approved.clear()
            (server to connections.values.toList()).also {
                server = null
                connections.clear()
                peers.clear()
            }
        }
        listener?.closeQuietly()
        wires.forEach(Wire::close)
    }
}

private class GuestBluetooth(
    private val device: BluetoothDevice,
    private val first: Wire,
    private val invite: TableInvite,
    private val session: SessionKey,
    private val scope: CoroutineScope,
    private val receive: (NostrEvent) -> Boolean,
    private val stopDiscovery: () -> Unit,
) : TableTransport {
    @Volatile private var current: Peer? = Peer(first, invite.host, session.publicKey)
    private val worker = scope.launch(start = CoroutineStart.LAZY) {
        var wire: Wire? = first
        while (isActive) {
            try {
                if (wire == null) {
                    val (offered, connected) = dial(device, scope, session, stopDiscovery)
                    wire = connected
                    // Never follow a different table when reconnecting.
                    if (offered != invite) return@launch
                }
                val peer = current ?: Peer(checkNotNull(wire), invite.host, session.publicKey)
                current = peer
                peer.run(scope, receive)
            } catch (_: IOException) {
                // The same keys keep the seat when the connection is restored.
            } catch (_: SecurityException) {
                // Retry if Android permissions are restored.
            } finally {
                current = null
                wire?.close()
                wire = null
            }
            delay(3_000L)
        }
    }

    fun start() {
        worker.start()
    }

    override fun publish(event: NostrEvent) {
        current?.send(event)
    }

    override suspend fun flush() = flushPeers(listOfNotNull(current))

    override fun close() {
        worker.cancel()
        current?.close()
        first.close()
    }
}

private class Peer(
    private val wire: Wire,
    val sender: String,
    private val recipient: String,
) {
    private val outgoing = Channel<Packet>(32)

    private sealed interface Packet {
        class Event(val text: String) : Packet
        class Barrier(val ready: CompletableDeferred<Unit>) : Packet
    }

    fun send(event: NostrEvent) {
        if (outgoing.trySend(Packet.Event(event.toJson())).isFailure) close()
    }

    fun barrier(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also {
        if (outgoing.trySend(Packet.Barrier(it)).isFailure) it.complete(Unit)
    }

    suspend fun run(scope: CoroutineScope, receive: (NostrEvent) -> Boolean) {
        val writer = scope.launch(Dispatchers.IO) {
            try {
                for (packet in outgoing) when (packet) {
                    is Packet.Event -> wire.write(packet.text, FRAME_BYTES)
                    is Packet.Barrier -> packet.ready.complete(Unit)
                }
            } catch (_: IOException) {
                close()
            }
        }
        try {
            while (scope.isActive) {
                val event = NostrEvent.parse(wire.timed(scope, FRAME_MILLIS) { read(FRAME_BYTES) })
                    ?: throw IOException("Invalid table frame")
                if (event.pubkey != sender || event.kind != TableProtocol.MESSAGE_KIND ||
                    event.tags != listOf(listOf("p", recipient)) || !receive(event)
                ) throw IOException("Unexpected table frame")
                delay(30L)
            }
        } finally {
            close()
            writer.cancel()
        }
    }

    fun close() {
        outgoing.close()
        wire.close()
    }
}

private suspend fun flushPeers(peers: List<Peer>) {
    val written = peers.map(Peer::barrier)
    withTimeoutOrNull(750) { written.forEach { it.await() } }
}

@SuppressLint("MissingPermission")
private suspend fun dial(
    device: BluetoothDevice,
    scope: CoroutineScope,
    key: SessionKey,
    stopDiscovery: () -> Unit,
): Pair<TableInvite, Wire> {
    if (device.bondState != BluetoothDevice.BOND_BONDED) throw IOException("Bluetooth device is not paired")
    stopDiscovery()
    val wire = Wire(device.createRfcommSocketToServiceRecord(SERVICE_ID))
    try {
        wire.timed(scope, CONNECT_MILLIS) {
            connect()
            write(HANDSHAKE, CONTROL_BYTES)
            write(key.publicKey, CONTROL_BYTES)
            val challenge = read(CONTROL_BYTES)
            if (!publicKeyFormat.matches(challenge)) throw IOException("Invalid Bluetooth challenge")
            write(key.proveNearby(challenge), CONTROL_BYTES)
        }
        val offered = wire.timed(scope, APPROVAL_MILLIS + CONNECT_MILLIS) { read(CONTROL_BYTES) }
        val invite = TableInvite.parseNearby(offered) ?: throw IOException("Invalid Bluetooth invitation")
        return invite to wire
    } catch (error: Exception) {
        wire.close()
        throw error
    }
}

private fun Wire.challenge(): String {
    if (read(CONTROL_BYTES) != HANDSHAKE) throw IOException("Invalid Bluetooth protocol")
    val key = read(CONTROL_BYTES)
    if (!publicKeyFormat.matches(key)) throw IOException("Invalid Bluetooth key")
    val nonce = ByteArray(32).also(random::nextBytes).joinToString("") { "%02x".format(it) }
    write(nonce, CONTROL_BYTES)
    val proof = read(CONTROL_BYTES)
    if (!SessionKey.verifyNearby(key, nonce, proof)) throw IOException("Invalid Bluetooth proof")
    return key
}

/** Closing an Android Bluetooth socket is what interrupts a blocked connect, read or write. */
private class Wire(private val socket: BluetoothSocket) : Closeable {
    private val input by lazy { DataInputStream(socket.inputStream) }
    private val output by lazy { DataOutputStream(socket.outputStream) }

    @SuppressLint("MissingPermission")
    fun connect() = socket.connect()

    fun read(limit: Int): String {
        val size = input.readInt()
        if (size !in 1..limit) throw IOException("Invalid Bluetooth frame size")
        return ByteArray(size).also { input.readFully(it) }.toString(Charsets.UTF_8)
    }

    fun write(text: String, limit: Int) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size !in 1..limit) throw IOException("Invalid Bluetooth frame size")
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    suspend fun <T : Any> timed(scope: CoroutineScope, timeout: Long, block: Wire.() -> T): T =
        withTimeoutOrNull(timeout) {
            suspendCancellableCoroutine { result ->
                val task = scope.launch(Dispatchers.IO) {
                    try {
                        result.resume(block())
                    } catch (error: Exception) {
                        result.resumeWithException(error)
                    }
                }
                result.invokeOnCancellation {
                    close()
                    task.cancel()
                }
            }
        } ?: throw IOException("Bluetooth connection timed out")

    override fun close() = socket.closeQuietly()
}

private fun CoroutineScope.closeOnCancel(close: () -> Unit) {
    launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            close()
        }
    }
}

private fun Closeable.closeQuietly() {
    try {
        close()
    } catch (_: IOException) {
        // A disconnect or another table task may have already closed it.
    }
}
