package com.duramax.command.obd

import kotlinx.serialization.Serializable

enum class Module { ECM, TCM, TCASE }

enum class ObdMode { MODE_01, MODE_22 }

@Serializable
enum class EngineGen(
    val shortName: String,
    val label: String,
    val years: String,
    val defaultAllisonSpeeds: Int
) {
    LB7("LB7", "LB7 6.6L Duramax", "2001–2004", 5),
    LLY("LLY", "LLY 6.6L Duramax", "2004.5–2005", 5),
    LBZ("LBZ", "LBZ 6.6L Duramax", "2006–2007", 6),
    LMM("LMM", "LMM 6.6L Duramax", "2007.5–2010", 6)
}

@Serializable
data class VehicleProfile(
    val year: Int = 2008,
    val make: String = "Chevrolet",
    val model: String = "Silverado 2500HD",
    val engine: EngineGen = EngineGen.LMM,
    val transmissionSpeeds: Int = 6,
    val transferCase: String = "NV263XHD / MP1625 (4WD)"
) {
    val summary: String
        get() = "$year $make $model · ${engine.shortName} · Allison 1000 ${transmissionSpeeds}-Spd"
}

data class PidDef(
    val id: String,
    val displayPid: String,
    val mode: ObdMode,
    val pid: Int,
    val label: String,
    val unit: String,
    val module: Module,
    val min: Float,
    val max: Float,
    val warning: Float? = null,
    val warningLow: Float? = null,
    val decimals: Int = 0,
    val supportedGens: Set<EngineGen> = EngineGen.entries.toSet(),
    val isPriority: Boolean = false,
    val decode: (ByteArray) -> Float
)

private fun cToF(celsius: Float): Float = celsius * 9f / 5f + 32f

private fun u16(b: ByteArray, i: Int = 0): Int =
    ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

private fun u8(b: ByteArray, i: Int = 0): Int = b[i].toInt() and 0xFF

private const val KPA_TO_PSI = 0.145038f

val ALL_PIDS: List<PidDef> = listOf(
    // ---- Core Engine & Speed (Priority) ----
    PidDef(
        id = "010C", displayPid = "01 0C", mode = ObdMode.MODE_01, pid = 0x0C,
        label = "Engine RPM", unit = "rpm", module = Module.ECM,
        min = 0f, max = 4000f, warning = 3500f, isPriority = true,
        decode = { b -> u16(b) / 4f }
    ),
    PidDef(
        id = "010D", displayPid = "01 0D", mode = ObdMode.MODE_01, pid = 0x0D,
        label = "Vehicle speed", unit = "mph", module = Module.ECM,
        min = 0f, max = 120f, isPriority = true,
        decode = { b -> u8(b) * 0.621371f }
    ),
    PidDef(
        id = "0104", displayPid = "01 04", mode = ObdMode.MODE_01, pid = 0x04,
        label = "Engine load", unit = "%", module = Module.ECM,
        min = 0f, max = 100f, isPriority = true,
        decode = { b -> u8(b) * 100f / 255f }
    ),
    PidDef(
        id = "0105", displayPid = "01 05", mode = ObdMode.MODE_01, pid = 0x05,
        label = "Coolant temperature", unit = "°F", module = Module.ECM,
        min = 100f, max = 250f, warning = 225f, isPriority = true,
        decode = { b -> cToF((u8(b) - 40).toFloat()) }
    ),
    PidDef(
        id = "015E", displayPid = "01 5E", mode = ObdMode.MODE_01, pid = 0x5E,
        label = "Boost pressure", unit = "psi", module = Module.ECM,
        min = 0f, max = 35f, warning = 32f, decimals = 1, isPriority = true,
        decode = { b -> u16(b) * 0.05f }
    ),
    PidDef(
        id = "2219", displayPid = "22 19", mode = ObdMode.MODE_22, pid = 0x2219,
        label = "EGT bank 1", unit = "°F", module = Module.ECM,
        min = 200f, max = 1400f, warning = 1250f, isPriority = true,
        supportedGens = setOf(EngineGen.LBZ, EngineGen.LMM),
        decode = { b -> cToF(u16(b) * 0.25f - 40f) }
    ),
    // ---- Extended Duramax Motor Sensors (LB7–LMM) ----
    PidDef(
        id = "0110", displayPid = "01 10", mode = ObdMode.MODE_01, pid = 0x10,
        label = "MAF air flow rate", unit = "g/s", module = Module.ECM,
        min = 0f, max = 450f, decimals = 1, isPriority = true,
        decode = { b -> u16(b) / 100f }
    ),
    PidDef(
        id = "010B", displayPid = "01 0B", mode = ObdMode.MODE_01, pid = 0x0B,
        label = "Manifold pressure (MAP)", unit = "psi", module = Module.ECM,
        min = 0f, max = 50f, warning = 46f, decimals = 1,
        decode = { b -> u8(b) * KPA_TO_PSI }
    ),
    PidDef(
        id = "2214", displayPid = "22 14", mode = ObdMode.MODE_22, pid = 0x2214,
        label = "Engine oil pressure", unit = "psi", module = Module.ECM,
        min = 0f, max = 100f, warning = 85f, warningLow = 15f, isPriority = true,
        decode = { b -> u8(b) * 4f * KPA_TO_PSI }
    ),
    PidDef(
        id = "015C", displayPid = "01 5C", mode = ObdMode.MODE_01, pid = 0x5C,
        label = "Engine oil temperature", unit = "°F", module = Module.ECM,
        min = 100f, max = 260f, warning = 245f,
        decode = { b -> cToF((u8(b) - 40).toFloat()) }
    ),
    PidDef(
        id = "2221", displayPid = "22 21", mode = ObdMode.MODE_22, pid = 0x2221,
        label = "Fuel rail pressure", unit = "psi", module = Module.ECM,
        min = 0f, max = 26000f, warning = 25000f, isPriority = true,
        decode = { b -> u16(b) * 10f * KPA_TO_PSI }
    ),
    PidDef(
        id = "2222", displayPid = "22 22", mode = ObdMode.MODE_22, pid = 0x2222,
        label = "Desired rail pressure", unit = "psi", module = Module.ECM,
        min = 0f, max = 26000f,
        decode = { b -> u16(b) * 10f * KPA_TO_PSI }
    ),
    PidDef(
        id = "0123", displayPid = "01 23", mode = ObdMode.MODE_01, pid = 0x23,
        label = "FRP gauge (J1979)", unit = "psi", module = Module.ECM,
        min = 0f, max = 26000f,
        decode = { b -> u16(b) * 10f * KPA_TO_PSI }
    ),
    PidDef(
        id = "010F", displayPid = "01 0F", mode = ObdMode.MODE_01, pid = 0x0F,
        label = "Intake air temperature", unit = "°F", module = Module.ECM,
        min = 0f, max = 160f, warning = 140f,
        decode = { b -> cToF((u8(b) - 40).toFloat()) }
    ),
    PidDef(
        id = "0133", displayPid = "01 33", mode = ObdMode.MODE_01, pid = 0x33,
        label = "Barometric pressure", unit = "psi", module = Module.ECM,
        min = 10f, max = 16f, decimals = 1,
        decode = { b -> u8(b) * KPA_TO_PSI }
    ),
    PidDef(
        id = "0111", displayPid = "01 11", mode = ObdMode.MODE_01, pid = 0x11,
        label = "Accelerator pedal / TP", unit = "%", module = Module.ECM,
        min = 0f, max = 100f,
        decode = { b -> u8(b) * 100f / 255f }
    ),
    PidDef(
        id = "0142", displayPid = "01 42", mode = ObdMode.MODE_01, pid = 0x42,
        label = "Control module voltage", unit = "V", module = Module.ECM,
        min = 10f, max = 16f, warning = 15.2f, warningLow = 11.8f, decimals = 1,
        decode = { b -> u16(b) / 1000f }
    ),
    PidDef(
        id = "0146", displayPid = "01 46", mode = ObdMode.MODE_01, pid = 0x46,
        label = "Ambient air temperature", unit = "°F", module = Module.ECM,
        min = -20f, max = 130f,
        decode = { b -> cToF((u8(b) - 40).toFloat()) }
    ),
    PidDef(
        id = "221B", displayPid = "22 1B", mode = ObdMode.MODE_22, pid = 0x221B,
        label = "VGT turbo vane position", unit = "%", module = Module.ECM,
        min = 0f, max = 100f,
        supportedGens = setOf(EngineGen.LLY, EngineGen.LBZ, EngineGen.LMM),
        decode = { b -> u8(b) * 100f / 255f }
    ),
    PidDef(
        id = "012C", displayPid = "01 2C", mode = ObdMode.MODE_01, pid = 0x2C,
        label = "Commanded EGR", unit = "%", module = Module.ECM,
        min = 0f, max = 100f,
        supportedGens = setOf(EngineGen.LLY, EngineGen.LBZ, EngineGen.LMM),
        decode = { b -> u8(b) * 100f / 255f }
    ),
    PidDef(
        id = "2229", displayPid = "22 29", mode = ObdMode.MODE_22, pid = 0x2229,
        label = "Main injection rate", unit = "mm³", module = Module.ECM,
        min = 0f, max = 120f, decimals = 1,
        decode = { b -> u16(b) * 0.01f }
    ),
    // ---- LMM Emissions / DPF ----
    PidDef(
        id = "012F", displayPid = "01 2F", mode = ObdMode.MODE_01, pid = 0x2F,
        label = "DPF soot load", unit = "%", module = Module.ECM,
        min = 0f, max = 100f, warning = 85f,
        supportedGens = setOf(EngineGen.LMM),
        decode = { b -> u8(b) * 100f / 255f }
    ),
    PidDef(
        id = "2234", displayPid = "22 34", mode = ObdMode.MODE_22, pid = 0x2234,
        label = "DPF differential pressure", unit = "psi", module = Module.ECM,
        min = 0f, max = 5f, warning = 3.5f, decimals = 1,
        supportedGens = setOf(EngineGen.LMM),
        decode = { b -> u16(b) * 0.1f * KPA_TO_PSI }
    ),
    PidDef(
        id = "221A", displayPid = "22 1A", mode = ObdMode.MODE_22, pid = 0x221A,
        label = "EGT bank 1 post-DPF", unit = "°F", module = Module.ECM,
        min = 200f, max = 1400f, warning = 1250f,
        supportedGens = setOf(EngineGen.LMM),
        decode = { b -> cToF(u16(b) * 0.25f - 40f) }
    ),
    PidDef(
        id = "2235", displayPid = "22 35", mode = ObdMode.MODE_22, pid = 0x2235,
        label = "DPF regen duty", unit = "%", module = Module.ECM,
        min = 0f, max = 100f,
        supportedGens = setOf(EngineGen.LMM),
        decode = { b -> u8(b) * 100f / 255f }
    ),
    // ---- Allison 1000 5-Speed (LB7/LLY) & 6-Speed (LBZ/LMM) ----
    PidDef(
        id = "2201", displayPid = "22 01", mode = ObdMode.MODE_22, pid = 0x2201,
        label = "Transmission fluid", unit = "°F", module = Module.TCM,
        min = 100f, max = 250f, warning = 220f, isPriority = true,
        decode = { b -> cToF((u8(b) - 40).toFloat()) }
    ),
    PidDef(
        id = "2202", displayPid = "22 02", mode = ObdMode.MODE_22, pid = 0x2202,
        label = "Actual gear", unit = "", module = Module.TCM,
        min = 0f, max = 6f, isPriority = true,
        decode = { b -> u8(b).toFloat() }
    ),
    PidDef(
        id = "2203", displayPid = "22 03", mode = ObdMode.MODE_22, pid = 0x2203,
        label = "Requested gear", unit = "", module = Module.TCM,
        min = 0f, max = 6f,
        decode = { b -> u8(b).toFloat() }
    ),
    PidDef(
        id = "2204", displayPid = "22 04", mode = ObdMode.MODE_22, pid = 0x2204,
        label = "TCC slip speed", unit = "rpm", module = Module.TCM,
        min = 0f, max = 400f, warning = 150f, isPriority = true,
        decode = { b -> u16(b) / 4f }
    ),
    PidDef(
        id = "2205", displayPid = "22 05", mode = ObdMode.MODE_22, pid = 0x2205,
        label = "TCC lockup duty", unit = "%", module = Module.TCM,
        min = 0f, max = 100f, isPriority = true,
        decode = { b -> u8(b) * 100f / 255f }
    ),
    PidDef(
        id = "2240", displayPid = "22 40", mode = ObdMode.MODE_22, pid = 0x2240,
        label = "Input shaft speed", unit = "rpm", module = Module.TCM,
        min = 0f, max = 4000f, isPriority = true,
        decode = { b -> u16(b) / 4f }
    ),
    PidDef(
        id = "2250", displayPid = "22 50", mode = ObdMode.MODE_22, pid = 0x2250,
        label = "Output shaft speed", unit = "rpm", module = Module.TCM,
        min = 0f, max = 4000f, isPriority = true,
        decode = { b -> u16(b) / 4f }
    ),
    PidDef(
        id = "2251", displayPid = "22 51", mode = ObdMode.MODE_22, pid = 0x2251,
        label = "Line pressure", unit = "psi", module = Module.TCM,
        min = 0f, max = 300f, warning = 265f,
        decode = { b -> u16(b) * KPA_TO_PSI }
    ),
    PidDef(
        id = "2253", displayPid = "22 53", mode = ObdMode.MODE_22, pid = 0x2253,
        label = "PCS pressure duty", unit = "%", module = Module.TCM,
        min = 0f, max = 100f,
        decode = { b -> u8(b) * 100f / 255f }
    ),
    // ---- Transfer Case & Speed Sensor (TCCM) ----
    PidDef(
        id = "2260", displayPid = "22 60", mode = ObdMode.MODE_22, pid = 0x2260,
        label = "Transfer case speed sensor", unit = "rpm", module = Module.TCASE,
        min = 0f, max = 4000f, isPriority = true,
        decode = { b -> u16(b) / 4f }
    ),
    PidDef(
        id = "2261", displayPid = "22 61", mode = ObdMode.MODE_22, pid = 0x2261,
        label = "Front propshaft speed", unit = "rpm", module = Module.TCASE,
        min = 0f, max = 4000f,
        decode = { b -> u16(b) / 4f }
    ),
    PidDef(
        id = "2262", displayPid = "22 62", mode = ObdMode.MODE_22, pid = 0x2262,
        label = "Transfer case range", unit = "", module = Module.TCASE,
        min = 0f, max = 3f,
        decode = { b -> u8(b).toFloat() }
    ),
    PidDef(
        id = "2263", displayPid = "22 63", mode = ObdMode.MODE_22, pid = 0x2263,
        label = "Shift motor encoder", unit = "°", module = Module.TCASE,
        min = 0f, max = 360f,
        decode = { b -> u8(b) * 360f / 255f }
    )
)

fun pidById(id: String): PidDef = ALL_PIDS.first { it.id == id }

fun PidDef.isWarning(value: Float): Boolean =
    (warning != null && value >= warning) || (warningLow != null && value <= warningLow)

fun transferCaseRangeLabel(code: Float?): String = when (code?.toInt()) {
    0 -> "2HI"
    1 -> "4HI"
    2 -> "NEUTRAL"
    3 -> "4LO"
    else -> "—"
}

@Serializable
data class Dtc(
    val code: String,
    val description: String,
    val module: Module = Module.ECM
)

fun decodeDtc(bytes: ByteArray, offset: Int, module: Module = Module.ECM): Dtc {
    val b0 = bytes[offset].toInt() and 0xFF
    val b1 = bytes[offset + 1].toInt() and 0xFF
    val prefix = when (b0 shr 6) {
        0 -> "P"
        1 -> "C"
        2 -> "B"
        else -> "U"
    }
    val d1 = (b0 shr 4) and 0x3
    val d2 = b0 and 0xF
    val d3 = (b1 shr 4) and 0xF
    val d4 = b1 and 0xF
    val code = ("$prefix${d1.toString(16)}${d2.toString(16)}" +
        "${d3.toString(16)}${d4.toString(16)}").uppercase()
    return Dtc(code, dtcDescription(code), module)
}

fun dtcDescription(code: String): String = when (code) {
    "P0087" -> "Fuel rail pressure too low"
    "P0088" -> "Fuel rail pressure too high"
    "P0090" -> "Fuel pressure regulator control circuit"
    "P0101" -> "Mass airflow sensor performance"
    "P0102" -> "Mass airflow sensor circuit low"
    "P0103" -> "Mass airflow sensor circuit high"
    "P0113" -> "Intake air temperature circuit high"
    "P0118" -> "Coolant temperature circuit high"
    "P0191" -> "Fuel rail pressure sensor performance"
    "P0193" -> "Fuel rail pressure sensor circuit high"
    "P0234" -> "Turbocharger overboost"
    "P0299" -> "Turbocharger underboost"
    "P0401" -> "EGR flow insufficient"
    "P0404" -> "EGR position performance"
    "P0405" -> "EGR position sensor circuit low"
    "P042E" -> "EGR control stuck open"
    "P0522" -> "Engine oil pressure sensor circuit low"
    "P0523" -> "Engine oil pressure sensor circuit high"
    "P0670" -> "Glow plug control module circuit"
    "P0671", "P0672", "P0673", "P0674", "P0675", "P0676", "P0677", "P0678" ->
        "Glow plug circuit, cylinder ${code.last() - '0'}"
    "P0700" -> "Transmission control system malfunction (TCM requested MIL)"
    "P0716" -> "Input speed sensor circuit range/performance"
    "P0717" -> "Input speed sensor circuit no signal"
    "P0722" -> "Output speed sensor circuit no signal"
    "P0730" -> "Incorrect gear ratio"
    "P0741" -> "Torque converter clutch stuck off"
    "P0742" -> "Torque converter clutch stuck on"
    "P0776" -> "Pressure control solenoid B performance"
    "P0847" -> "Transmission fluid pressure switch circuit low"
    "P0872" -> "Transmission fluid pressure switch circuit low"
    "P0894" -> "Transmission slipping"
    "P2002" -> "DPF efficiency below threshold"
    "P2463" -> "DPF soot accumulation"
    "P246C" -> "DPF restriction"
    "P2599" -> "Turbocharger position performance"
    "P2714" -> "Pressure control solenoid D performance"
    "P2723" -> "Pressure control solenoid E performance"
    "P2761" -> "Torque converter clutch pressure control solenoid"
    "C0306" -> "Transfer case motor A/B circuit"
    "C0321" -> "Transfer case lock circuit"
    "C0327" -> "Transfer case encoder circuit"
    "C0379" -> "Front axle engagement circuit"
    "U0100" -> "Lost communication with ECM"
    "U0101" -> "Lost communication with TCM"
    "U0102" -> "Lost communication with transfer case control module"
    "U0073" -> "Control module communication bus off"
    else -> "See service manual for this code"
}

data class ReadinessMonitor(val name: String, val supported: Boolean, val complete: Boolean)

fun decodeReadiness(bytes: ByteArray): List<ReadinessMonitor> {
    if (bytes.size < 4) return emptyList()
    val b = bytes[1].toInt() and 0xFF
    val c = bytes[2].toInt() and 0xFF
    val d = bytes[3].toInt() and 0xFF
    fun bit(v: Int, n: Int) = (v shr n) and 1 == 1
    val diesel = bit(b, 3)
    val monitors = mutableListOf(
        ReadinessMonitor("Misfire", bit(b, 0), !bit(b, 4)),
        ReadinessMonitor("Fuel system", bit(b, 1), !bit(b, 5)),
        ReadinessMonitor("Components", bit(b, 2), !bit(b, 6))
    )
    val extra = if (diesel) listOf(
        "NMHC catalyst" to 7,
        "NOx/SCR aftertreatment" to 6,
        "Boost pressure" to 4,
        "Exhaust gas sensor" to 3,
        "DPF" to 2,
        "EGR system" to 1
    ) else listOf(
        "Catalyst" to 7,
        "Heated catalyst" to 6,
        "Evaporative system" to 5,
        "Secondary air" to 4,
        "A/C refrigerant" to 3,
        "Oxygen sensor" to 2,
        "Oxygen sensor heater" to 1,
        "EGR system" to 0
    )
    for ((name, bitPos) in extra) {
        monitors += ReadinessMonitor(name, bit(c, bitPos), !bit(d, bitPos))
    }
    return monitors
}
