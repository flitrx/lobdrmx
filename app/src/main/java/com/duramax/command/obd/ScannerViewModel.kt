package com.duramax.command.obd

import android.app.Application
import android.bluetooth.BluetoothDevice
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.duramax.command.data.FreezeFrameEvent
import com.duramax.command.data.RecordingSession
import com.duramax.command.data.SessionRepository
import com.duramax.command.data.TelemetryFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin
import kotlin.system.measureTimeMillis

enum class ConnectionState {
    DISCONNECTED, CONNECTING, CONNECTED, ERROR
}

data class ScannerState(
    val connection: ConnectionState = ConnectionState.DISCONNECTED,
    val adapterName: String = "",
    val demoMode: Boolean = false,
    val paused: Boolean = false,
    val vehicleProfile: VehicleProfile = VehicleProfile(),
    val values: Map<String, Float> = emptyMap(),
    val sampleRateHz: Float = 0f,
    val log: List<String> = emptyList(),
    val error: String = "",
    val dtcs: List<Dtc> = emptyList(),
    val ecmDtcCount: Int = 0,
    val tcmDtcCount: Int = 0,
    val tcaseDtcCount: Int = 0,
    val dtcScanState: String = "", // "", "SCANNING", "DONE", "CLEARED"
    val readiness: List<ReadinessMonitor> = emptyList(),
    val tempHistory: List<Pair<Float, Float>> = emptyList(),
    val mode02FreezeFrames: List<Mode02FreezeFrame> = emptyList(),
    val isRecording: Boolean = false,
    val recordingStartedAtMs: Long = 0L,
    val recordingFrameCount: Int = 0,
    val recordingFreezeFrames: List<FreezeFrameEvent> = emptyList(),
    val lastSavedSessionId: String? = null
)

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionRepository = SessionRepository(application.applicationContext)
    val savedSessions: StateFlow<List<RecordingSession>> = sessionRepository.sessions

    private val _state = MutableStateFlow(ScannerState())
    val state: StateFlow<ScannerState> = _state.asStateFlow()

    private var client: Elm327Client? = null
    private var transport: ObdTransport? = null
    private var pollJob: Job? = null
    private var demoJob: Job? = null

    private val recordedFrames = mutableListOf<TelemetryFrame>()
    private val recordedFreezeFrames = mutableListOf<FreezeFrameEvent>()
    private val lastAutoTriggerByPidMs = mutableMapOf<String, Long>()
    private val pidMissCount = mutableMapOf<String, Int>()
    private var demoFaultInjected = false

    fun updateVehicleProfile(profile: VehicleProfile) {
        _state.update { it.copy(vehicleProfile = profile) }
    }

    fun connectBluetooth(device: BluetoothDevice) {
        if (_state.value.demoMode) return
        connect(BluetoothTransport(device))
    }

    fun connectWifi(host: String, port: Int) {
        if (_state.value.demoMode) return
        val cleanHost = host.trim().ifEmpty { "192.168.0.10" }
        connect(WifiTransport(cleanHost, port))
    }

    private fun connect(newTransport: ObdTransport) {
        if (_state.value.connection == ConnectionState.CONNECTING) return
        disconnectInternal()
        pidMissCount.clear()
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
        if (_state.value.isRecording) {
            stopRecording()
        }
        disconnectInternal()
        _state.update {
            it.copy(
                connection = ConnectionState.DISCONNECTED,
                demoMode = false,
                paused = false,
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

    fun setDemoMode(on: Boolean) {
        if (on == _state.value.demoMode) return
        if (_state.value.isRecording) {
            stopRecording()
        }
        disconnectInternal()
        demoFaultInjected = false
        if (on) {
            val initialValues = DemoDataSource.valuesAt(12, _state.value.vehicleProfile, faultMode = false)
            val initialHistory = (0 until 12).map { tick ->
                val v = DemoDataSource.valuesAt(tick, _state.value.vehicleProfile, faultMode = false)
                (v["0105"] ?: 187f) to (v["2201"] ?: 173f)
            }
            _state.update {
                it.copy(
                    demoMode = true,
                    paused = false,
                    connection = ConnectionState.CONNECTED,
                    adapterName = "DEMO STREAM",
                    error = "",
                    values = initialValues,
                    sampleRateHz = 4.0f,
                    tempHistory = initialHistory,
                    readiness = DemoDataSource.readinessMonitors(),
                    dtcScanState = "DONE",
                    dtcs = emptyList(),
                    ecmDtcCount = 0,
                    tcmDtcCount = 0,
                    tcaseDtcCount = 0,
                    mode02FreezeFrames = emptyList(),
                    log = listOf("Demo mode on — simulated values, NOT live data.")
                )
            }
            startDemo()
        } else {
            _state.update {
                it.copy(
                    demoMode = false,
                    paused = false,
                    connection = ConnectionState.DISCONNECTED,
                    adapterName = "",
                    values = emptyMap(),
                    sampleRateHz = 0f,
                    tempHistory = emptyList(),
                    readiness = emptyList(),
                    dtcScanState = "",
                    dtcs = emptyList(),
                    ecmDtcCount = 0,
                    tcmDtcCount = 0,
                    tcaseDtcCount = 0,
                    mode02FreezeFrames = emptyList()
                )
            }
        }
    }

    private fun startDemo() {
        demoJob?.cancel()
        demoJob = viewModelScope.launch {
            var tick = 12
            while (isActive) {
                if (!_state.value.paused) {
                    tick++
                    val values = DemoDataSource.valuesAt(
                        tick = tick,
                        profile = _state.value.vehicleProfile,
                        faultMode = demoFaultInjected
                    )
                    handleNewSample(values, hz = 4.0f)
                }
                delay(850)
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch(Dispatchers.IO) {
            var queries = 0
            var cycle = 0
            var windowStart = System.currentTimeMillis()
            while (isActive) {
                val c = client ?: break
                if (_state.value.paused) {
                    delay(200)
                    continue
                }
                val profile = _state.value.vehicleProfile
                val compatiblePids = ALL_PIDS.filter { profile.engine in it.supportedGens }
                val priorityPids = compatiblePids.filter { it.isPriority }
                val extendedPids = compatiblePids.filter { !it.isPriority }

                // Poll all priority PIDs plus a rotating slice of extended PIDs each cycle
                val extSliceSize = 6
                val sliceStart = if (extendedPids.isEmpty()) 0 else (cycle * extSliceSize) % extendedPids.size
                val extBatch = if (extendedPids.isEmpty()) {
                    emptyList()
                } else {
                    (0 until minOf(extSliceSize, extendedPids.size)).map { offset ->
                        extendedPids[(sliceStart + offset) % extendedPids.size]
                    }
                }
                val batch = (priorityPids + extBatch).filter { pid ->
                    val misses = pidMissCount[pid.id] ?: 0
                    misses < 4 || cycle % 20 == 0
                }

                var queriedThisCycle = 0
                val elapsed = measureTimeMillis {
                    val next = HashMap<String, Float>()
                    var currentHeaderModule: Module? = null

                    for (pid in batch) {
                        if (!isActive) break
                        try {
                            val targetHeader = when (pid.module) {
                                Module.TCASE -> Module.TCASE
                                else -> Module.ECM // Functional/ECM header responds for Mode 01 & Mode 22 ECM/TCM
                            }
                            if (currentHeaderModule != targetHeader) {
                                c.setHeader(if (targetHeader == Module.TCASE) "7E4" else "7E0")
                                currentHeaderModule = targetHeader
                            }

                            val bytes = when (pid.mode) {
                                ObdMode.MODE_01 -> c.readMode01(pid.pid)
                                ObdMode.MODE_22 -> c.readMode22(pid.pid)
                            }
                            queriedThisCycle++
                            if (bytes != null) {
                                pidMissCount[pid.id] = 0
                                runCatching { pid.decode(bytes) }.onSuccess { v ->
                                    next[pid.id] = v
                                }
                            } else {
                                pidMissCount[pid.id] = (pidMissCount[pid.id] ?: 0) + 1
                            }
                        } catch (_: Exception) {
                            pidMissCount[pid.id] = (pidMissCount[pid.id] ?: 0) + 1
                        }
                    }

                    if (currentHeaderModule == Module.TCASE) {
                        try { c.setHeader("7E0") } catch (_: Exception) { }
                    }

                    if (next.isNotEmpty()) {
                        handleNewSample(next)
                    }
                    queries += queriedThisCycle
                }
                cycle++

                val now = System.currentTimeMillis()
                if (now - windowStart >= 2000) {
                    val hz = queries * 1000f / (now - windowStart)
                    queries = 0
                    windowStart = now
                    _state.update { it.copy(sampleRateHz = hz) }
                }
                if (elapsed < 50) delay(50 - elapsed)
            }
        }
    }

    private fun handleNewSample(incoming: Map<String, Float>, hz: Float? = null) {
        val now = System.currentTimeMillis()
        val mergedValues: Map<String, Float>
        synchronized(this) {
            mergedValues = _state.value.values + incoming
            if (_state.value.isRecording) {
                val startMs = _state.value.recordingStartedAtMs
                val elapsedSec = ((now - startMs).coerceAtLeast(0L)) / 1000f
                recordedFrames.add(
                    TelemetryFrame(
                        timestampMs = now,
                        elapsedSec = elapsedSec,
                        values = mergedValues
                    )
                )
                detectAutoFreezeFramesLocked(now, elapsedSec, mergedValues)
            }
        }

        _state.update { s ->
            s.copy(
                values = mergedValues,
                sampleRateHz = hz ?: s.sampleRateHz,
                tempHistory = pushHistory(s.tempHistory, mergedValues),
                recordingFrameCount = if (s.isRecording) recordedFrames.size else s.recordingFrameCount,
                recordingFreezeFrames = if (s.isRecording) recordedFreezeFrames.toList() else s.recordingFreezeFrames
            )
        }
    }

    private fun detectAutoFreezeFramesLocked(
        nowMs: Long,
        elapsedSec: Float,
        values: Map<String, Float>
    ) {
        val triggeredPids = ALL_PIDS.filter { pid ->
            val v = values[pid.id] ?: return@filter false
            if (!pid.isWarning(v)) return@filter false
            val lastMs = lastAutoTriggerByPidMs[pid.id] ?: 0L
            nowMs - lastMs >= 12_000L
        }
        if (triggeredPids.isEmpty()) return

        triggeredPids.forEach { lastAutoTriggerByPidMs[it.id] = nowMs }
        val primary = triggeredPids.first()
        val summaryText = triggeredPids.joinToString("; ") { pid ->
            val v = values[pid.id] ?: 0f
            "${pid.label} = ${String.format(Locale.US, "%.${pid.decimals}f", v)} ${pid.unit}".trim()
        }
        recordedFreezeFrames.add(
            FreezeFrameEvent(
                id = "ff_${nowMs}_${recordedFreezeFrames.size + 1}",
                timestampMs = nowMs,
                elapsedSec = elapsedSec,
                triggerSource = "AUTO_THRESHOLD",
                reason = "Threshold exceeded: $summaryText",
                triggeredPidIds = triggeredPids.map { it.id },
                module = primary.module,
                values = values
            )
        )
    }

    private fun pushHistory(
        history: List<Pair<Float, Float>>,
        values: Map<String, Float>
    ): List<Pair<Float, Float>> {
        val coolant = values["0105"] ?: return history
        val trans = values["2201"] ?: return history
        return (history + (coolant to trans)).takeLast(60)
    }

    fun startRecording() {
        val current = _state.value
        if (current.isRecording || current.connection != ConnectionState.CONNECTED) return
        val now = System.currentTimeMillis()
        synchronized(this) {
            recordedFrames.clear()
            recordedFreezeFrames.clear()
            lastAutoTriggerByPidMs.clear()

            if (current.values.isNotEmpty()) {
                recordedFrames.add(TelemetryFrame(timestampMs = now, elapsedSec = 0f, values = current.values))
            }
            // Carry over any Mode 02 Freeze Frames read from ECU/TCM into the session log
            current.mode02FreezeFrames.forEachIndexed { idx, ff ->
                recordedFreezeFrames.add(
                    FreezeFrameEvent(
                        id = "ff_mode02_${now}_$idx",
                        timestampMs = now,
                        elapsedSec = 0f,
                        triggerSource = "MODE_02",
                        reason = ff.triggeringDtc?.let {
                            "Stored ${ff.module.name} Mode 02 freeze frame for ${it.code} (${it.description})"
                        } ?: "Stored ${ff.module.name} Mode 02 freeze frame",
                        triggeringDtc = ff.triggeringDtc,
                        triggeredPidIds = ff.values.entries.filter { (pidId, v) ->
                            ALL_PIDS.firstOrNull { it.id == pidId }?.isWarning(v) == true
                        }.map { it.key },
                        module = ff.module,
                        values = ff.values
                    )
                )
            }
        }
        _state.update {
            it.copy(
                isRecording = true,
                recordingStartedAtMs = now,
                recordingFrameCount = recordedFrames.size,
                recordingFreezeFrames = recordedFreezeFrames.toList(),
                lastSavedSessionId = null
            )
        }
    }

    fun captureManualFreezeFrame(note: String = "Technician manual freeze frame snapshot") {
        val current = _state.value
        if (current.connection != ConnectionState.CONNECTED) return
        val now = System.currentTimeMillis()
        val elapsedSec = if (current.isRecording) {
            ((now - current.recordingStartedAtMs).coerceAtLeast(0L)) / 1000f
        } else {
            0f
        }
        val triggeredIds = ALL_PIDS.filter { pid ->
            val v = current.values[pid.id] ?: return@filter false
            pid.isWarning(v)
        }.map { it.id }

        val event = FreezeFrameEvent(
            id = "ff_manual_$now",
            timestampMs = now,
            elapsedSec = elapsedSec,
            triggerSource = "MANUAL",
            reason = note,
            triggeredPidIds = triggeredIds,
            module = Module.ECM,
            values = current.values
        )

        if (current.isRecording) {
            synchronized(this) {
                recordedFreezeFrames.add(event)
            }
            _state.update {
                it.copy(recordingFreezeFrames = recordedFreezeFrames.toList())
            }
        } else {
            // Start a single-snapshot recording or add to Mode 02 view? Better: if not recording, save an instant snapshot session!
            val session = RecordingSession(
                id = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now)),
                startedAtMs = now,
                endedAtMs = now,
                vehicleProfile = current.vehicleProfile,
                adapterName = current.adapterName,
                demoMode = current.demoMode,
                activeDtcs = current.dtcs,
                freezeFrames = listOf(event),
                frames = listOf(TelemetryFrame(timestampMs = now, elapsedSec = 0f, values = current.values))
            )
            viewModelScope.launch {
                sessionRepository.saveSession(session)
                _state.update { it.copy(lastSavedSessionId = session.id) }
            }
        }
    }

    fun stopRecording() {
        val current = _state.value
        if (!current.isRecording) return
        val endMs = System.currentTimeMillis()
        val framesCopy: List<TelemetryFrame>
        val ffCopy: List<FreezeFrameEvent>
        synchronized(this) {
            framesCopy = recordedFrames.toList()
            ffCopy = recordedFreezeFrames.toList()
            recordedFrames.clear()
            recordedFreezeFrames.clear()
        }

        val sessionId = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(current.recordingStartedAtMs))
        val session = RecordingSession(
            id = sessionId,
            startedAtMs = current.recordingStartedAtMs,
            endedAtMs = endMs,
            vehicleProfile = current.vehicleProfile,
            adapterName = current.adapterName,
            demoMode = current.demoMode,
            activeDtcs = current.dtcs,
            freezeFrames = ffCopy,
            frames = framesCopy
        )

        _state.update {
            it.copy(
                isRecording = false,
                recordingStartedAtMs = 0L,
                recordingFrameCount = 0,
                recordingFreezeFrames = emptyList(),
                lastSavedSessionId = sessionId
            )
        }
        viewModelScope.launch {
            sessionRepository.saveSession(session)
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            sessionRepository.deleteSession(sessionId)
        }
    }

    suspend fun writeShareableReport(session: RecordingSession, content: String) =
        sessionRepository.writeReportFile(session, content)

    fun clearLastSavedNotice() {
        _state.update { it.copy(lastSavedSessionId = null) }
    }

    fun scanDtcs() {
        if (_state.value.demoMode) {
            _state.update { it.copy(dtcScanState = "SCANNING") }
            viewModelScope.launch {
                delay(1000)
                val dtcs = if (demoFaultInjected) DemoDataSource.sampleDtcs() else emptyList()
                val ffs = if (demoFaultInjected) DemoDataSource.sampleFreezeFrames() else emptyList()
                _state.update {
                    it.copy(
                        dtcs = dtcs,
                        ecmDtcCount = dtcs.count { d -> d.module == Module.ECM },
                        tcmDtcCount = dtcs.count { d -> d.module == Module.TCM },
                        tcaseDtcCount = dtcs.count { d -> d.module == Module.TCASE },
                        dtcScanState = "DONE",
                        mode02FreezeFrames = ffs,
                        readiness = DemoDataSource.readinessMonitors()
                    )
                }
            }
            return
        }
        val c = client ?: return
        _state.update { it.copy(dtcScanState = "SCANNING") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val modules = c.readDtcsByModule()
                val mode02Ffs = c.readFreezeFrames()
                val readinessBytes = c.readReadinessBytes()
                val allDtcs = modules.ecm + modules.tcm + modules.tcase

                if (_state.value.isRecording && (allDtcs.isNotEmpty() || mode02Ffs.isNotEmpty())) {
                    val now = System.currentTimeMillis()
                    val elapsedSec = ((now - _state.value.recordingStartedAtMs).coerceAtLeast(0L)) / 1000f
                    synchronized(this@ScannerViewModel) {
                        mode02Ffs.forEachIndexed { idx, ff ->
                            recordedFreezeFrames.add(
                                FreezeFrameEvent(
                                    id = "ff_m02_${now}_$idx",
                                    timestampMs = now,
                                    elapsedSec = elapsedSec,
                                    triggerSource = "MODE_02",
                                    reason = ff.triggeringDtc?.let {
                                        "Mode 02 ECU freeze frame triggered by ${it.code}: ${it.description}"
                                    } ?: "Mode 02 ${ff.module.name} freeze frame",
                                    triggeringDtc = ff.triggeringDtc,
                                    module = ff.module,
                                    values = ff.values
                                )
                            )
                        }
                        if (mode02Ffs.isEmpty() && allDtcs.isNotEmpty()) {
                            recordedFreezeFrames.add(
                                FreezeFrameEvent(
                                    id = "ff_dtc_$now",
                                    timestampMs = now,
                                    elapsedSec = elapsedSec,
                                    triggerSource = "DTC_DETECTED",
                                    reason = "Diagnostic scan detected ${allDtcs.joinToString { it.code }}",
                                    triggeringDtc = allDtcs.first(),
                                    module = allDtcs.first().module,
                                    values = _state.value.values
                                )
                            )
                        }
                    }
                }

                _state.update {
                    it.copy(
                        dtcs = allDtcs,
                        ecmDtcCount = modules.ecm.size,
                        tcmDtcCount = modules.tcm.size,
                        tcaseDtcCount = modules.tcase.size,
                        dtcScanState = "DONE",
                        mode02FreezeFrames = mode02Ffs,
                        recordingFreezeFrames = if (it.isRecording) recordedFreezeFrames.toList() else it.recordingFreezeFrames,
                        readiness = readinessBytes?.let(::decodeReadiness) ?: emptyList()
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(dtcScanState = "", error = e.message ?: "Scan failed") }
            }
        }
    }

    fun triggerDemoFaultScenario() {
        if (!_state.value.demoMode) return
        demoFaultInjected = true
        val faultValues = DemoDataSource.valuesAt(25, _state.value.vehicleProfile, faultMode = true)
        val dtcs = DemoDataSource.sampleDtcs()
        val ffs = DemoDataSource.sampleFreezeFrames()
        handleNewSample(faultValues, hz = 4.0f)
        _state.update {
            it.copy(
                dtcs = dtcs,
                ecmDtcCount = dtcs.count { d -> d.module == Module.ECM },
                tcmDtcCount = dtcs.count { d -> d.module == Module.TCM },
                tcaseDtcCount = dtcs.count { d -> d.module == Module.TCASE },
                dtcScanState = "DONE",
                mode02FreezeFrames = ffs
            )
        }
    }

    fun clearDtcs() {
        if (_state.value.demoMode) {
            demoFaultInjected = false
            _state.update {
                it.copy(
                    dtcs = emptyList(),
                    ecmDtcCount = 0,
                    tcmDtcCount = 0,
                    tcaseDtcCount = 0,
                    dtcScanState = "CLEARED",
                    mode02FreezeFrames = emptyList(),
                    readiness = DemoDataSource.readinessMonitors().map { m ->
                        m.copy(complete = false)
                    }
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
                            tcaseDtcCount = 0,
                            dtcScanState = "CLEARED",
                            mode02FreezeFrames = emptyList(),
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

    override fun onCleared() {
        disconnectInternal()
        super.onCleared()
    }
}

object DemoDataSource {
    private val base = mapOf(
        "010C" to 1842f,
        "010D" to 47f,
        "0104" to 38f,
        "0105" to 187f,
        "015E" to 12.6f,
        "2219" to 684f,
        "0110" to 142.4f,
        "010B" to 27.3f,
        "2214" to 52f,
        "015C" to 194f,
        "2221" to 8412f,
        "2222" to 8450f,
        "0123" to 8405f,
        "010F" to 86f,
        "0133" to 14.5f,
        "0111" to 24f,
        "0142" to 14.1f,
        "0146" to 72f,
        "221B" to 64f,
        "012C" to 18f,
        "2229" to 28.5f,
        "012F" to 34f,
        "2234" to 0.8f,
        "221A" to 620f,
        "2235" to 0f,
        "2201" to 173f,
        "2202" to 5f,
        "2203" to 5f,
        "2204" to 14f,
        "2205" to 92f,
        "2240" to 1806f,
        "2250" to 1101f,
        "2251" to 168f,
        "2253" to 42f,
        "2260" to 1100f,
        "2261" to 0f,
        "2262" to 0f,
        "2263" to 45f
    )
    private val wobble = mapOf(
        "010C" to 85f, "010D" to 2f, "0105" to 1f, "015E" to 1.1f,
        "0110" to 8.5f, "2214" to 3f, "2221" to 210f, "2222" to 190f,
        "2201" to 2f, "2204" to 7f, "2205" to 3f, "2219" to 24f,
        "2240" to 30f, "2250" to 20f, "2251" to 4f, "2260" to 20f
    )

    fun valuesAt(tick: Int, profile: VehicleProfile, faultMode: Boolean): Map<String, Float> {
        val t = tick.toFloat()
        val allowed = ALL_PIDS.filter { profile.engine in it.supportedGens }.map { it.id }.toSet()
        return base.filterKeys { it in allowed }.mapValues { (id, v) ->
            val amp = wobble[id] ?: 0f
            val divisor = when (id) {
                "010C", "2219", "2240", "2250", "2260" -> 3f
                "010D" -> 4f
                "2204" -> 2f
                "0105" -> 8f
                "015E", "0110" -> 2f
                "2201" -> 10f
                "2251" -> 3f
                else -> 6f
            }
            val raw = v + sin(t / divisor) * amp
            val adjusted = if (faultMode) {
                when (id) {
                    "2204" -> 188f + abs(sin(t)) * 32f // Excessive TCC slip
                    "2205" -> 18f // Low TCC lockup duty
                    "2219" -> 1295f + sin(t) * 20f // High EGT
                    "2221" -> 4150f // Low rail pressure vs desired (18500)
                    "2222" -> 18500f
                    "012F" -> 89f // High DPF soot
                    else -> raw
                }
            } else {
                raw
            }
            when (id) {
                "2204" -> maxOf(5f, adjusted)
                "2202", "2203" -> if (profile.transmissionSpeeds == 6 && !faultMode) 6f else 5f
                "2261" -> if ((base["2262"] ?: 0f) == 0f) 0f else adjusted
                else -> adjusted
            }
        }
    }

    fun sampleDtcs(): List<Dtc> = listOf(
        Dtc("P0087", dtcDescription("P0087"), Module.ECM),
        Dtc("P0741", dtcDescription("P0741"), Module.TCM),
        Dtc("C0327", dtcDescription("C0327"), Module.TCASE)
    )

    fun sampleFreezeFrames(): List<Mode02FreezeFrame> = listOf(
        Mode02FreezeFrame(
            triggeringDtc = Dtc("P0087", dtcDescription("P0087"), Module.ECM),
            module = Module.ECM,
            values = mapOf(
                "010C" to 2410f,
                "010D" to 62f,
                "0104" to 84f,
                "0105" to 198f,
                "010B" to 38.4f,
                "0110" to 248.2f,
                "0111" to 79f,
                "0123" to 4150f,
                "0142" to 13.9f
            )
        ),
        Mode02FreezeFrame(
            triggeringDtc = Dtc("P0741", dtcDescription("P0741"), Module.TCM),
            module = Module.TCM,
            values = mapOf(
                "010C" to 2190f,
                "010D" to 58f,
                "0105" to 194f,
                "0104" to 68f
            )
        )
    )

    fun readinessMonitors(): List<ReadinessMonitor> = listOf(
        ReadinessMonitor("Misfire", supported = true, complete = true),
        ReadinessMonitor("Fuel system", supported = true, complete = true),
        ReadinessMonitor("Components", supported = true, complete = true),
        ReadinessMonitor("EGR system", supported = true, complete = true),
        ReadinessMonitor("DPF", supported = true, complete = true),
        ReadinessMonitor("Boost pressure", supported = true, complete = true)
    )
}
