package com.duramax.command.data

import com.duramax.command.obd.Dtc
import com.duramax.command.obd.Module
import com.duramax.command.obd.VehicleProfile
import kotlinx.serialization.Serializable

@Serializable
data class TelemetryFrame(
    val timestampMs: Long,
    val elapsedSec: Float,
    val values: Map<String, Float>
)

@Serializable
data class FreezeFrameEvent(
    val id: String,
    val timestampMs: Long,
    val elapsedSec: Float,
    val triggerSource: String, // "MODE_02", "AUTO_THRESHOLD", "DTC_DETECTED", "MANUAL"
    val reason: String,
    val triggeringDtc: Dtc? = null,
    val triggeredPidIds: List<String> = emptyList(),
    val module: Module = Module.ECM,
    val values: Map<String, Float>
)

@Serializable
data class RecordingSession(
    val id: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val vehicleProfile: VehicleProfile,
    val adapterName: String,
    val demoMode: Boolean,
    val activeDtcs: List<Dtc> = emptyList(),
    val freezeFrames: List<FreezeFrameEvent> = emptyList(),
    val frames: List<TelemetryFrame> = emptyList()
) {
    val durationSec: Float
        get() = ((endedAtMs - startedAtMs).coerceAtLeast(0L)) / 1000f
}
