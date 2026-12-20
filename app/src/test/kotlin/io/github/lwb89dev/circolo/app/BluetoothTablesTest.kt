@file:OptIn(ExperimentalCoroutinesApi::class)

package io.github.lwb89dev.circolo.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class BluetoothTablesTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun deviceClassificationKeepsPhonesAndHidesAccessories() {
        assertTrue(isLikelyHostClass(BluetoothClass.Device.Major.PHONE))
        assertTrue(isLikelyHostClass(BluetoothClass.Device.Major.COMPUTER))
        assertTrue(isLikelyHostClass(BluetoothClass.Device.Major.UNCATEGORIZED))
        assertTrue(isLikelyHostClass(null))
        assertFalse(isLikelyHostClass(BluetoothClass.Device.Major.AUDIO_VIDEO))
        assertFalse(isLikelyHostClass(BluetoothClass.Device.Major.WEARABLE))
        assertFalse(isLikelyHostClass(BluetoothClass.Device.Major.PERIPHERAL))
        assertFalse(isLikelyHostClass(BluetoothClass.Device.Major.IMAGING))
    }

    @Test
    fun observeDevicesDiscoversNearbyPhonesAndUpdatesNames() = runTest {
        val app = context as android.app.Application
        shadowOf(app).grantPermissions(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        )
        val adapter = checkNotNull(context.getSystemService(BluetoothManager::class.java)?.adapter)
        val shadowAdapter = shadowOf(adapter)
        shadowAdapter.setEnabled(true)

        val paired = adapter.getRemoteDevice("AA:BB:CC:DD:EE:01")
        shadowOf(paired).setName("Pixel Anna")
        shadowOf(paired).setBondState(BluetoothDevice.BOND_BONDED)
        shadowAdapter.setBondedDevices(setOf(paired))

        val nearby = adapter.getRemoteDevice("AA:BB:CC:DD:EE:02")
        shadowOf(nearby).setType(BluetoothDevice.DEVICE_TYPE_CLASSIC)
        shadowOf(nearby).setBondState(BluetoothDevice.BOND_NONE)

        val bleBeacon = adapter.getRemoteDevice("AA:BB:CC:DD:EE:03")
        shadowOf(bleBeacon).setName("Tracker")
        shadowOf(bleBeacon).setType(BluetoothDevice.DEVICE_TYPE_LE)

        val bluetooth = BluetoothTables(context)
        val states = mutableListOf<BluetoothScanState>()
        val collector = backgroundScope.launch { bluetooth.observeDevices().collect(states::add) }
        runCurrent()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(states.last().enabled)
        assertEquals(listOf("AA:BB:CC:DD:EE:01"), states.last().devices.map { it.address })

        // Classic discovery finds a phone initially without a name, then resolves it, and ignores BLE-only beacons.
        context.sendBroadcast(Intent(BluetoothAdapter.ACTION_DISCOVERY_STARTED))
        context.sendBroadcast(Intent(BluetoothDevice.ACTION_FOUND).putExtra(BluetoothDevice.EXTRA_DEVICE, bleBeacon))
        context.sendBroadcast(Intent(BluetoothDevice.ACTION_FOUND).putExtra(BluetoothDevice.EXTRA_DEVICE, nearby))
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()

        assertTrue(states.last().scanning)
        assertEquals(listOf("AA:BB:CC:DD:EE:01"), states.last().devices.map { it.address })

        shadowOf(nearby).setName("Galaxy Bruno")
        context.sendBroadcast(
            Intent(BluetoothDevice.ACTION_NAME_CHANGED)
                .putExtra(BluetoothDevice.EXTRA_DEVICE, nearby)
                .putExtra(BluetoothDevice.EXTRA_NAME, "Galaxy Bruno"),
        )
        context.sendBroadcast(Intent(BluetoothAdapter.ACTION_DISCOVERY_FINISHED))
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()

        assertFalse(states.last().scanning)
        assertEquals(listOf("AA:BB:CC:DD:EE:02", "AA:BB:CC:DD:EE:01"), states.last().devices.map { it.address })
        assertEquals("Galaxy Bruno", states.last().devices.first().name)
        assertTrue(states.last().devices.first().discovered)
        assertFalse(states.last().devices.first().paired)

        collector.cancel()
    }

    @Test
    fun observeDiscoverableTracksScanModeChanges() = runTest {
        val app = context as android.app.Application
        shadowOf(app).grantPermissions(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        )
        val adapter = checkNotNull(context.getSystemService(BluetoothManager::class.java)?.adapter)
        val shadowAdapter = shadowOf(adapter)
        shadowAdapter.setEnabled(true)
        shadowAdapter.setScanMode(BluetoothAdapter.SCAN_MODE_CONNECTABLE)

        val bluetooth = BluetoothTables(context)
        assertFalse(bluetooth.observeDiscoverable().first())

        shadowAdapter.setScanMode(BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE)
        assertTrue(bluetooth.observeDiscoverable().first())
    }
}
