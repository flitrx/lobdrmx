package com.duramax.command.obd

import android.bluetooth.BluetoothDevice
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.system.measureTimeMillis

enum class ConnectionState {
    DISCONNECTED, CONNECTING, CONNECTED, ERROR
}

/** One snapshot of everything the UI shows. */
data class ScannerState(
    val connection: ConnectionState = ConnectionState.DISCONNECTED,
    val adapterName: String = "",
    val demoMode: Boolean = false,
    val paused: Boolean = false,
    val values: Map<String, Float> = emptyMap(),
    val sampleRateHz: Float = 0f,
    val log: List<String> = emptyList(),
    val error: String = "",
    val dtcs: List<Dtc> = emptyList(),
    val ecmDtcCount: Int = 0,
    val tcmDtcCount: Int = 0,
    val dtcScanState: String = "", // "", "SCANNING", "DONE", "CLEARED"
    val readiness: List<ReadinessMonitor> = emptyList(),
    /** Last 60 seconds of (coolant °F, trans fluid °F) for the trend chart. */
    val tempHistory: List<Pair<Float, Float>> = emptyList()
)

/**
 * Owns the adapter connection and the live polling loop.
 *
 * Real data path: an Elm327Client over a Bluetooth SPP or Wi-Fi transport,
 * polling every PID from [ALL_PIDS] in sequence on Dispatchers.IO.
 *
 * Demo path: [DemoDataSource] generates the same sine-wobble values the web
 * app's demo stream shows (base values from its All Data table). Demo is
 * OFF by default, is only entered from an explicit toggle on the connection
 * screen, and the UI shows an unmissable DEMO badge while it is on. No
 * simulated value is ever presented as live adapter data.
 */
class ScannerViewModel : ViewModel() {

    private val _state = MutableStateFlow(ScannerState())
    val state: StateFlow<ScannerState> = _state.asStateFlow()

    private var client: Elm327Client? = null
    private var transport: ObdTransport? = null
    private var pollJob: Job? = null
    private var demoJob: Job? = null

    // ---- connection ----

    fun connectBluetooth(device: BluetoothDevice) {
        if (_state.value.demoMode) return
        connect(BluetoothTransport(device))
    }

    fun connectWifi(host: String, port: Int) {
        if (_state.value.demoMode) return
        connect(WifiTransport(host, port))
    }

    private fun connect(newTransport: ObdTransport) {
        if (_state.value.connection == ConnectionState.CONNECTING) return
        disconnectInternal()
        _state.update {
            it.copy(
                connection = ConnectionState.CONNECTING,
                adapterName = newTransport.displayName,
                error = "",
                log = listOf("Connecting to ${newTransport.displayName} …")
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val c = Elm327Client(newTransport) { line ->
                    _state.update { s -> s.copy(log = (s.log + line).takeLast(200)) }
                }
                c.initialize()
                client = c
                transport = newTransport
                _state.update {
                    it.copy(
                        connection = ConnectionState.CONNECTED,
                        adapterName = c.adapterName,
                        error = ""
                    )
                }
                startPolling()
            } catch (e: Exception) {
                try { newTransport.close() } catch (_: Exception) { }
                _state.update {
                    it.copy(
                        connection = ConnectionState.ERROR,
                        error = e.message ?: "Connection failed"
                    )
                }
            }
        }
    }

    fun disconnect() {
        disconnectInternal()
        _state.update {
            it.copy(
                connection = ConnectionState.DISCONNECTED,
                adapterName = "",
                error = "",
                sampleRateHz = 0f
            )
        }
    }

    private fun disconnectInternal() {
        pollJob?.cancel()
        pollJob = null
        demoJob?.cancel()
        demoJob = null
        try { transport?.close() } catch (_: Exception) { }
        transport = null
        client = null
    }

    // ---- demo mode ----

    /**
     * Explicit demo toggle. Turning demo ON disconnects any real adapter and
     * starts the simulated feed; turning it OFF stops the feed and leaves the
     * app disconnected (never silently connected to anything).
     */
    fun setDemoMode(on: Boolean) {
        if (on == _state.value.demoMode) return
        disconnectInternal()
        if (on) {
            _state.update {
                it.copy(
                    demoMode = true,
                    connection = ConnectionState.CONNECTED,
                    adapterName = "DEMO",
                    error = "",
                    values = DemoDataSource.baseValues(),
                    log = listOf("Demo mode on — simulated values, NOT live data.")
                )
            }
            startDemo()
        } else {
            _state.update {
                it.copy(
                    demoMode = false,
                    connection = ConnectionState.DISCONNECTED,
                    adapterName = "",
                    values = emptyMap(),
                    sampleRateHz = 0f,
                    tempHistory = emptyList()
                )
            }
        }
    }

    private fun startDemo() {
        demoJob?.cancel()
        demoJob = viewModelScope.launch {
            var tick = 0
            while (isActive) {
                if (!_state.value.paused) {
                    tick++
                    val values = DemoDataSource.valuesAt(tick)
                    _state.update { s ->
                        s.copy(
                            values = values,
                            sampleRateHz = 1.1f,
                            tempHistory = pushHistory(s.tempHistory, values)
                        )
                    }
                }
                delay(900) // same 900 ms tick as the web app's demo stream
            }
        }
    }

    // ---- live polling ----

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch(Dispatchers.IO) {
            var queries = 0
            var windowStart = System.currentTimeMillis()
            while (isActive) {
                val c = client ?: break
                if (_state.value.paused) {
                    delay(200)
                    continue
                }
                val elapsed = measureTimeMillis {
                    val next = HashMap<String, Float>()
                    for (pid in ALL_PIDS) {
                        if (!isActive) break
                        try {
                            val bytes = when (pid.mode) {
                                ObdMode.MODE_01 -> c.readMode01(pid.pid)
                                ObdMode.MODE_22 -> c.readMode22(pid.pid)
                            }
                            if (bytes != null) {
                                runCatching { pid.decode(bytes) }.onSuccess { v ->
                                    next[pid.id] = v
                                }
                            }
                        } catch (_: Exception) {
                            // One bad PID must not kill the loop; keep the
                            // last good value and try again next cycle.
                        }
                    }
                    if (next.isNotEmpty()) {
                        _state.update { s ->
                            s.copy(
                                values = s.values + next,
                                tempHistory = pushHistory(s.tempHistory, s.values + next)
                            )
                        }
                    }
                    queries += ALL_PIDS.size
                }
                val now = System.currentTimeMillis()
                if (now - windowStart >= 2000) {
                    val hz = queries * 1000f / (now - windowStart)
                    queries = 0
                    windowStart = now
                    _state.update { it.copy(sampleRateHz = hz) }
                }
                // Small breather so a slow adapter cannot wedge the loop.
                if (elapsed < 50) delay(50 - elapsed)
            }
        }
    }

    private fun pushHistory(
        history: List<Pair<Float, Float>>,
        values: Map<String, Float>
    ): List<Pair<Float, Float>> {
        val coolant = values["0105"] ?: return history
        val trans = values["2201"] ?: return history
        return (history + (coolant to trans)).takeLast(60)
    }

    // ---- diagnostics (Mode 03 / 04 / 0101) ----

    /** Read DTCs. In demo mode this returns the web app's demo result: none. */
    fun scanDtcs() {
        if (_state.value.demoMode) {
            _state.update {
                it.copy(
                    dtcs = emptyList(), ecmDtcCount = 0, tcmDtcCount = 0,
                    dtcScanState = "DONE"
                )
            }
            return
        }
        val c = client ?: return
        _state.update { it.copy(dtcScanState = "SCANNING") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val modules = c.readDtcsByModule()
                val readinessBytes = c.readReadinessBytes()
                _state.update {
                    it.copy(
                        dtcs = modules.ecm + modules.tcm,
                        ecmDtcCount = modules.ecm.size,
                        tcmDtcCount = modules.tcm.size,
                        dtcScanState = "DONE",
                        readiness = readinessBytes?.let(::decodeReadiness) ?: emptyList()
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(dtcScanState = "", error = e.message ?: "Scan failed") }
            }
        }
    }

    /** Clear DTCs (Mode 04). In demo mode this only flips the demo UI state. */
    fun clearDtcs() {
        if (_state.value.demoMode) {
            _state.update {
                it.copy(
                    dtcs = emptyList(), ecmDtcCount = 0, tcmDtcCount = 0,
                    dtcScanState = "CLEARED"
                )
            }
            return
        }
        val c = client ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (c.clearDtcs()) {
                    _state.update {
                        it.copy(
                            dtcs = emptyList(),
                            ecmDtcCount = 0,
                            tcmDtcCount = 0,
                            dtcScanState = "CLEARED",
                            readiness = emptyList()
                        )
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Clear failed") }
            }
        }
    }

    fun setPaused(paused: Boolean) {
        _state.update { it.copy(paused = paused) }
    }

    fun appendLog(line: String) {
        _state.update { it.copy(log = (it.log + line).takeLast(200)) }
    }

    override fun onCleared() {
        disconnectInternal()
        super.onCleared()
    }
}

/**
 * Simulated feed, mirroring the web app's demo stream: the same base values
 * from its All Data table with a sine wobble on a 900 ms tick. Used ONLY
 * when the user explicitly turns Demo mode on.
 */
object DemoDataSource {
    // Base values are the web app's sample values (src/App.tsx allData).
    private val base = mapOf(
        "010C" to 1842f, "010D" to 47f, "0104" to 38f, "0105" to 187f,
        "2221" to 8412f, "015E" to 12.6f, "015C" to 194f, "010F" to 86f,
        "2219" to 684f, "012F" to 34f, "2234" to 0.8f, "2201" to 173f,
        "2202" to 5f, "2203" to 5f, "2204" to 14f, "2240" to 1806f,
        "2250" to 1101f, "2251" to 168f
    )
    private val wobble = mapOf(
        "010C" to 85f, "010D" to 2f, "0105" to 1f, "015E" to 1.1f,
        "2201" to 2f, "2204" to 7f, "2219" to 24f, "2240" to 30f,
        "2250" to 20f, "2251" to 4f
    )

    fun baseValues(): Map<String, Float> = base

    fun valuesAt(tick: Int): Map<String, Float> {
        val t = tick.toFloat()
        return base.mapValues { (id, v) ->
            val amp = wobble[id] ?: 0f
            val divisor = when (id) {
                "010C", "2219", "2240", "2250" -> 3f
                "010D" -> 4f
                "2204" -> 2f
                "0105" -> 8f
                "015E" -> 2f
                "2201" -> 10f
                "2251" -> 3f
                else -> 6f
            }
            val w = if (id == "2204") {
                // TCC slip never drops below 5 in the web demo.
                maxOf(5f, v + sin(t / divisor) * amp)
            } else {
                v + sin(t / divisor) * amp
            }
            w
        }
    }
}
