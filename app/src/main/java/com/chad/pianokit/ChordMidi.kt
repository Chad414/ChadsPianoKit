package com.chad.pianokit

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.Closeable
import java.io.IOException

@SuppressLint("MissingPermission")
internal class ChordMidi(context: Context, private val onPress: () -> Unit) : Closeable {
    private val manager = context.getSystemService(MidiManager::class.java)
    private val bluetooth = context.getSystemService(BluetoothManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val devices = mutableMapOf<Int, Connection>()
    private val pending = mutableMapOf<Int, Any>()
    private var active = false

    private val voicing = MidiVoicing()
    var held by mutableStateOf(emptySet<Int>())
        private set
    var latched by mutableStateOf(emptySet<Int>())
        private set
    var deviceNames by mutableStateOf(emptyList<String>())
        private set
    var bluetoothMessage by mutableStateOf<String?>(null)
        private set
    var scanning by mutableStateOf(false)
        private set
    var connecting by mutableStateOf(false)
        private set
    var found by mutableStateOf(emptyList<BluetoothMidiDevice>())
        private set

    val supported: Boolean get() = manager != null

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(info: MidiDeviceInfo) = openAvailable(info)

        override fun onDeviceRemoved(info: MidiDeviceInfo) {
            pending.remove(info.id)
            val connection = devices.remove(info.id) ?: return
            connection.close()
            deviceNames = devices.values.map { it.name }
            updateVoicing(press = false)
            if (devices.isEmpty()) clearLatch()
            if (info.type == MidiDeviceInfo.TYPE_BLUETOOTH) bluetoothMessage = "Bluetooth MIDI disconnected."
        }
    }

    @Suppress("DEPRECATION")
    fun start() {
        val midi = manager ?: return
        active = true
        if (Build.VERSION.SDK_INT >= 33) {
            val transport = MidiManager.TRANSPORT_MIDI_BYTE_STREAM
            midi.registerDeviceCallback(transport, { handler.post(it) }, deviceCallback)
            midi.getDevicesForTransport(transport).forEach(::openAvailable)
        } else {
            midi.registerDeviceCallback(deviceCallback, handler)
            midi.devices.forEach(::openAvailable)
        }
    }

    private fun openAvailable(info: MidiDeviceInfo) {
        if (!active || info.type == MidiDeviceInfo.TYPE_BLUETOOTH || info.outputPortCount == 0 ||
            info.id in devices || info.id in pending
        ) return
        val token = Any()
        pending[info.id] = token
        manager?.openDevice(info, { device ->
            if (!active || pending[info.id] !== token) {
                device?.closeQuietly()
            } else {
                pending.remove(info.id)
                device?.let(::attach)
            }
        }, handler)
    }

    private fun attach(device: MidiDevice): Boolean {
        val info = device.info
        if (info.id in devices) {
            device.closeQuietly()
            return true
        }
        val name = info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI device"
        val connection = Connection(device, name)
        for (index in 0 until info.outputPortCount) {
            val port = device.openOutputPort(index) ?: continue
            val source = PortSource(port, info.id)
            connection.sources.add(source)
            port.connect(source)
        }
        if (connection.sources.isEmpty()) {
            connection.close()
            return false
        }
        devices[info.id] = connection
        deviceNames = devices.values.map { it.name }
        return true
    }

    private inner class PortSource(val port: MidiOutputPort, val deviceId: Int) : MidiReceiver() {
        var notes: Set<Int> = emptySet()
        private val parser = MidiNotes { keys, press ->
            notes = keys
            updateVoicing(press)
        }

        override fun onSend(data: ByteArray, offset: Int, count: Int, timestamp: Long) {
            val bytes = data.copyOfRange(offset, offset + count)
            handler.post {
                if (devices[deviceId]?.sources?.contains(this) == true) parser.receive(bytes)
            }
        }
    }

    private class Connection(val device: MidiDevice, val name: String) : Closeable {
        val sources = mutableListOf<PortSource>()

        override fun close() {
            sources.forEach { it.port.closeQuietly() }
            device.closeQuietly()
        }
    }

    private fun updateVoicing(press: Boolean) {
        val allNotes = devices.values.flatMap { connection -> connection.sources.flatMap { it.notes } }.toSet()
        voicing.update(allNotes, press)
        held = voicing.held
        latched = voicing.selection(hold = true)
        if (press) onPress()
    }

    fun clearLatch() {
        voicing.clearLatch()
        latched = voicing.selection(hold = true)
    }

    data class BluetoothMidiDevice(val device: BluetoothDevice, val name: String)

    private var scanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null
    private val scanTimeout = Runnable {
        stopScan()
        if (found.isEmpty()) bluetoothMessage = "No Bluetooth MIDI devices found. Check that your instrument is discoverable."
    }
    private var bluetoothAttempt: Any? = null

    fun scanBluetooth() {
        if (!active || scanning || connecting) return
        val leScanner = try {
            bluetooth?.adapter?.bluetoothLeScanner
        } catch (_: SecurityException) {
            bluetoothMessage = "Bluetooth permission is required."
            return
        }
        if (leScanner == null) {
            bluetoothMessage = "Turn on Bluetooth to scan for MIDI devices."
            return
        }
        found = emptyList()
        bluetoothMessage = null
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                handler.post {
                    if (scanCallback !== this) return@post
                    val device = result.device
                    if (found.none { it.device == device }) {
                        val name = result.scanRecord?.deviceName ?: runCatching { device.name }.getOrNull()
                        found = found + BluetoothMidiDevice(device, name ?: device.address)
                    }
                }
            }

            override fun onScanFailed(errorCode: Int) {
                handler.post {
                    if (scanCallback !== this) return@post
                    stopScan()
                    bluetoothMessage = "Bluetooth MIDI scan failed. Try again."
                }
            }
        }
        scanner = leScanner
        scanCallback = callback
        scanning = true
        try {
            val filter = ScanFilter.Builder()
                .setServiceUuid(ParcelUuid.fromString("03B80E5A-EDE8-4B33-A751-6CE34EC4C700"))
                .build()
            leScanner.startScan(listOf(filter), ScanSettings.Builder().build(), callback)
            handler.postDelayed(scanTimeout, 10_000)
        } catch (_: SecurityException) {
            stopScan()
            bluetoothMessage = "Bluetooth permission is required."
        } catch (_: IllegalStateException) {
            stopScan()
            bluetoothMessage = "Turn on Bluetooth to scan for MIDI devices."
        }
    }

    fun stopScan() {
        handler.removeCallbacks(scanTimeout)
        scanCallback?.let { callback -> runCatching { scanner?.stopScan(callback) } }
        scanCallback = null
        scanner = null
        scanning = false
    }

    fun connectBluetooth(candidate: BluetoothMidiDevice) {
        val midi = manager ?: return
        if (!active || connecting) return
        found = emptyList()
        stopScan()
        bluetoothMessage = null
        connecting = true
        val attempt = Any()
        bluetoothAttempt = attempt
        try {
            midi.openBluetoothDevice(candidate.device, { device ->
                if (!active || bluetoothAttempt !== attempt) {
                    device?.closeQuietly()
                } else {
                    bluetoothAttempt = null
                    connecting = false
                    if (device == null || !attach(device)) {
                        bluetoothMessage = "Could not connect to ${candidate.name}."
                    }
                }
            }, handler)
        } catch (_: SecurityException) {
            bluetoothAttempt = null
            connecting = false
            bluetoothMessage = "Bluetooth permission is required."
        }
    }

    override fun close() {
        if (!active) return
        active = false
        stopScan()
        found = emptyList()
        bluetoothAttempt = null
        connecting = false
        manager?.unregisterDeviceCallback(deviceCallback)
        pending.clear()
        devices.values.forEach(Connection::close)
        devices.clear()
        deviceNames = emptyList()
        updateVoicing(press = false)
        clearLatch()
    }
}

private fun Closeable.closeQuietly() {
    try {
        close()
    } catch (_: IOException) {
    }
}
