package com.chad.pianokit

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiInputPort
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.Closeable
import java.io.IOException

internal class PianoMidi(
    context: Context,
    private val onNote: (Boolean) -> Unit,
    private val onDevicesChanged: () -> Unit,
) : Closeable {
    private val manager = context.getSystemService(MidiManager::class.java)
    private val preferences = context.getSharedPreferences("midi_playback", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val devices = mutableMapOf<Int, Connection>()
    private val pending = mutableMapOf<Int, Any>()
    private var active = false
    private val pressListeners = mutableSetOf<(Int) -> Unit>()

    private val voicing = MidiVoicing()
    var held by mutableStateOf(emptySet<Int>())
        private set
    var latched by mutableStateOf(emptySet<Int>())
        private set
    var deviceNames by mutableStateOf(emptyList<String>())
        private set
    var playbackAvailable by mutableStateOf(false)
        private set
    var outputDeviceIds by mutableStateOf(emptyList<Int>())
        private set
    var inputChoices by mutableStateOf(emptyList<MidiDeviceChoice>())
        private set
    var outputChoices by mutableStateOf(emptyList<MidiDeviceChoice>())
        private set
    var playbackRequested by mutableStateOf(false)
    var listenRepeat by mutableStateOf(ListenRepeat.Off)
    var listenShuffle by mutableStateOf(false)
    var expandedMidiFolders by mutableStateOf(emptySet<String>())
    var options by mutableStateOf(PianoPreferences(
        preferences.getInt("tablet_volume", 100),
        preferences.getBoolean("roll_names", false),
        NoteSpelling.entries.find { it.name == preferences.getString("spelling", null) } ?: NoteSpelling.Mixed,
        preferences.getInt("goal_minutes", 0),
        preferences.getString("midi_input", null),
        preferences.getString("midi_output", null),
    ))
        private set

    fun updateOptions(value: PianoPreferences) {
        if (options == value) return
        val inputChanged = options.midiInput != value.midiInput
        val outputChanged = options.midiOutput != value.midiOutput
        options = value
        preferences.edit().putInt("tablet_volume", value.tabletVolume)
            .putBoolean("roll_names", value.rollNames).putString("spelling", value.spelling.name)
            .putInt("goal_minutes", value.goalMinutes).putString("midi_input", value.midiInput)
            .putString("midi_output", value.midiOutput).apply()
        if (inputChanged) {
            clearLatch()
            updateDevices()
        } else if (outputChanged) updateDevices()
    }
    var playbackVolume by mutableIntStateOf(
        preferences.getInt("volume", DEFAULT_MIDI_OUT_VOLUME).coerceIn(MIDI_OUT_VOLUME_RANGE),
    )
        private set
    var lastPressTime by mutableLongStateOf(0L)
        private set

    val supported: Boolean get() = manager != null

    fun changePlaybackVolume(percent: Int) {
        if (percent == playbackVolume) return
        require(percent in MIDI_OUT_VOLUME_RANGE)
        playbackVolume = percent
        preferences.edit().putInt("volume", percent).apply()
    }

    fun openPlaybackPort(): MidiInputPort? = outputDeviceIds.firstNotNullOfOrNull { id ->
        val device = devices[id]?.device ?: return@firstNotNullOfOrNull null
        (0 until device.info.inputPortCount).firstNotNullOfOrNull(device::openInputPort)
    }

    fun listenForPresses(listener: (Int) -> Unit): () -> Unit {
        pressListeners.add(listener)
        return { pressListeners.remove(listener) }
    }

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(info: MidiDeviceInfo) = openAvailable(info)

        override fun onDeviceRemoved(info: MidiDeviceInfo) {
            pending.remove(info.id)
            val connection = devices.remove(info.id) ?: return
            connection.close()
            updateDevices()
            if (devices.isEmpty()) clearLatch()
            onDevicesChanged()
        }
    }

    @Suppress("DEPRECATION")
    fun start() {
        val midi = manager ?: return
        if (active) return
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
        if (!active || info.type == MidiDeviceInfo.TYPE_BLUETOOTH ||
            (info.outputPortCount == 0 && (info.type != MidiDeviceInfo.TYPE_USB || info.inputPortCount == 0)) ||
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
        if (connection.sources.isEmpty() && !connection.canSend) {
            connection.close()
            return false
        }
        devices[info.id] = connection
        updateDevices()
        onDevicesChanged()
        return true
    }

    private inner class PortSource(val port: MidiOutputPort, val deviceId: Int) : MidiReceiver() {
        var notes: Set<Int> = emptySet()
        private val parser = MidiNotes(onNote = { note, press ->
            if (deviceId in inputDeviceIds) {
                onNote(press)
                if (press) pressListeners.forEach { it(note) }
            }
        }) { keys, press ->
            notes = keys
            if (deviceId in inputDeviceIds) updateVoicing(press)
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
        val usb = device.info.type == MidiDeviceInfo.TYPE_USB
        val canSend = usb && device.info.inputPortCount > 0
        val key = listOf(name, device.info.properties.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER),
            device.info.properties.getString(MidiDeviceInfo.PROPERTY_PRODUCT),
            device.info.properties.getString(MidiDeviceInfo.PROPERTY_SERIAL_NUMBER)).joinToString("|")

        override fun close() {
            sources.forEach { it.port.closeQuietly() }
            device.closeQuietly()
        }
    }

    private fun updateVoicing(press: Boolean) {
        val allNotes = inputDeviceIds.flatMap { id -> devices[id]?.sources.orEmpty().flatMap { it.notes } }.toSet()
        voicing.update(allNotes, press)
        held = voicing.held
        latched = voicing.selection(hold = true)
        if (press) lastPressTime = SystemClock.elapsedRealtimeNanos()
    }

    private var inputDeviceIds = emptySet<Int>()

    private fun updateDevices() {
        val sources = devices.values.filter { it.sources.isNotEmpty() }
        val destinations = devices.values.filter { it.canSend }
        val selectedInputs = preferredDevices(sources, options.midiInput, Connection::key)
        val selectedOutputs = preferredDevices(destinations, options.midiOutput, Connection::key)
        inputDeviceIds = selectedInputs.map { it.device.info.id }.toSet()
        outputDeviceIds = selectedOutputs.map { it.device.info.id }
        playbackAvailable = outputDeviceIds.isNotEmpty()
        deviceNames = selectedInputs.map { it.name }
        inputChoices = sources.filter { it.usb }.map { MidiDeviceChoice(it.key, it.name) }.distinctBy { it.key }
        outputChoices = destinations.map { MidiDeviceChoice(it.key, it.name) }.distinctBy { it.key }
        updateVoicing(press = false)
    }

    fun clearLatch() {
        voicing.clearLatch()
        latched = voicing.selection(hold = true)
    }

    override fun close() {
        if (!active) return
        active = false
        manager?.unregisterDeviceCallback(deviceCallback)
        pending.clear()
        devices.values.forEach(Connection::close)
        devices.clear()
        updateDevices()
        clearLatch()
    }
}

private fun Closeable.closeQuietly() {
    try {
        close()
    } catch (_: IOException) {
    }
}
