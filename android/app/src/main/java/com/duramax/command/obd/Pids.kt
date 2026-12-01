package com.duramax.command.obd

/**
 * PID definitions for the 2008 LMM Duramax / Allison 1000, taken exactly from
 * the web app's All Data table (src/App.tsx `allData`): same mode, same PID,
 * same label, same unit, same module.
 *
 * The web app shows values but defines no formulas, so decoding follows the
 * standard OBD-II (SAE J1979) formulas for Mode 01, and the documented GM
 * Mode 22 DID conventions for the LMM for Mode 22. Where the web app's
 * mapping is non-standard, that is called out in the comment on the PID.
 *
 * Mode 22 wire format: GM Mode 22 uses 2-byte DIDs, so a PID listed as
 * "2221" is requested as "22" + "2221" = "222221" and answered as
 * "62 22 21 <data...>" (the Torque/GM convention: mode 22 + 2-byte PID).
 * `PidDef.pid` therefore holds the full 16-bit DID for Mode 22 rows.
 *
 * Ranges (min/max/warning) match the web app's dashboard and transmission
 * gauges and metric cards.
 */

enum class Module { ECM, TCM }

enum class ObdMode { MODE_01, MODE_22 }

/** One live parameter. `decode` receives the data bytes after the mode+PID
 *  echo (e.g. for "41 0C 1C 20" the bytes are [0x1C, 0x20]). */
data class PidDef(
    val id: String, // e.g. "010C" / "2221"
    val mode: ObdMode,
    val pid: Int, // Mode 01 PID byte, or Mode 22 DID (16-bit)
    val label: String,
    val unit: String,
    val module: Module,
    val min: Float,
    val max: Float,
    val warning: Float? = null,
    val decimals: Int = 0,
    val decode: (ByteArray) -> Float
)

private fun cToF(celsius: Float): Float = celsius * 9f / 5f + 32f

private fun u16(b: ByteArray, i: Int = 0): Int =
    ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

private fun u8(b: ByteArray, i: Int = 0): Int = b[i].toInt() and 0xFF

/** kPa -> psi. */
private const val KPA_TO_PSI = 0.145038f

val ALL_PIDS: List<PidDef> = listOf(
    PidDef(
        id = "010C", mode = ObdMode.MODE_01, pid = 0x0C,
        label = "Engine RPM", unit = "rpm", module = Module.ECM,
        min = 0f, max = 4000f,
        decode = { b -> u16(b) / 4f } // J1979: (A*256+B)/4
    ),
    PidDef(
        id = "010D", mode = ObdMode.MODE_01, pid = 0x0D,
        label = "Vehicle speed", unit = "mph", module = Module.ECM,
        min = 0f, max = 120f,
        decode = { b -> u8(b) * 0.621371f } // J1979: A km/h -> mph
    ),
    PidDef(
        id = "0104", mode = ObdMode.MODE_01, pid = 0x04,
        label = "Engine load", unit = "%", module = Module.ECM,
        min = 0f, max = 100f,
        decode = { b -> u8(b) * 100f / 255f } // J1979: A*100/255
    ),
    PidDef(
        id = "0105", mode = ObdMode.MODE_01, pid = 0x05,
        label = "Coolant temperature", unit = "°F", module = Module.ECM,
        min = 100f, max = 250f, warning = 225f,
        decode = { b -> cToF((u8(b) - 40).toFloat()) } // J1979: A-40 °C
    ),
    PidDef(
        id = "2221", mode = ObdMode.MODE_22, pid = 0x2221,
        label = "Fuel rail pressure", unit = "psi", module = Module.ECM,
        min = 0f, max = 26000f,
        // GM DID 0x2221: (A*256+B) * 10 kPa -> psi. LMM rail runs ~5,000 psi
        // at idle, ~8,000-12,000 cruising, up to ~26,000 at full load.
        decode = { b -> u16(b) * 10f * KPA_TO_PSI }
    ),
    PidDef(
        id = "015E", mode = ObdMode.MODE_01, pid = 0x5E,
        label = "Boost pressure", unit = "psi", module = Module.ECM,
        min = 0f, max = 35f, warning = 32f, decimals = 1,
        // NOTE: the web app maps PID 015E to "Boost pressure". Standard
        // J1979 says 015E is engine fuel rate in L/h: (A*256+B)*0.05.
        // That standard formula is used here, so the number lands in the
        // same range as the web app's sample (12.6) and the PID is unchanged.
        decode = { b -> u16(b) * 0.05f }
    ),
    PidDef(
        id = "015C", mode = ObdMode.MODE_01, pid = 0x5C,
        label = "Engine oil temperature", unit = "°F", module = Module.ECM,
        min = 100f, max = 250f,
        decode = { b -> cToF((u8(b) - 40).toFloat()) } // J1979: A-40 °C
    ),
    PidDef(
        id = "010F", mode = ObdMode.MODE_01, pid = 0x0F,
        label = "Intake air temperature", unit = "°F", module = Module.ECM,
        min = 0f, max = 150f,
        decode = { b -> cToF((u8(b) - 40).toFloat()) } // J1979: A-40 °C
    ),
    PidDef(
        id = "2219", mode = ObdMode.MODE_22, pid = 0x2219,
        label = "EGT bank 1", unit = "°F", module = Module.ECM,
        min = 200f, max = 1400f, warning = 1250f,
        // GM DID 0x2219 (exhaust gas temp): (A*256+B)*0.25 - 40 °C.
        decode = { b -> cToF(u16(b) * 0.25f - 40f) }
    ),
    PidDef(
        id = "012F", mode = ObdMode.MODE_01, pid = 0x2F,
        label = "DPF soot load", unit = "%", module = Module.ECM,
        min = 0f, max = 100f,
        // NOTE: the web app maps PID 012F to "DPF soot load". Standard
        // J1979 says 012F is fuel level input: A*100/255. That same numeric
        // formula is used here and the web app's label is kept.
        decode = { b -> u8(b) * 100f / 255f }
    ),
    PidDef(
        id = "2234", mode = ObdMode.MODE_22, pid = 0x2234,
        label = "DPF differential pressure", unit = "psi", module = Module.ECM,
        min = 0f, max = 5f, decimals = 1,
        // GM DID 0x2234: (A*256+B) * 0.1 kPa -> psi.
        decode = { b -> u16(b) * 0.1f * KPA_TO_PSI }
    ),
    PidDef(
        id = "2201", mode = ObdMode.MODE_22, pid = 0x2201,
        label = "Transmission fluid", unit = "°F", module = Module.TCM,
        min = 100f, max = 250f, warning = 220f,
        // Allison TCM DID 0x2201: A-40 °C.
        decode = { b -> cToF((u8(b) - 40).toFloat()) }
    ),
    PidDef(
        id = "2202", mode = ObdMode.MODE_22, pid = 0x2202,
        label = "Actual gear", unit = "", module = Module.TCM,
        min = 0f, max = 6f,
        decode = { b -> u8(b).toFloat() }
    ),
    PidDef(
        id = "2203", mode = ObdMode.MODE_22, pid = 0x2203,
        label = "Requested gear", unit = "", module = Module.TCM,
        min = 0f, max = 6f,
        decode = { b -> u8(b).toFloat() }
    ),
    PidDef(
        id = "2204", mode = ObdMode.MODE_22, pid = 0x2204,
        label = "TCC slip speed", unit = "rpm", module = Module.TCM,
        min = 0f, max = 400f, warning = 150f,
        // Allison TCM DID 0x2204: (A*256+B)/4 rpm.
        decode = { b -> u16(b) / 4f }
    ),
    PidDef(
        id = "2240", mode = ObdMode.MODE_22, pid = 0x2240,
        label = "Input shaft speed", unit = "rpm", module = Module.TCM,
        min = 0f, max = 4000f,
        // Allison TCM DID 0x2240: (A*256+B)/4 rpm.
        decode = { b -> u16(b) / 4f }
    ),
    PidDef(
        id = "2250", mode = ObdMode.MODE_22, pid = 0x2250,
        label = "Output shaft speed", unit = "rpm", module = Module.TCM,
        min = 0f, max = 4000f,
        // Allison TCM DID 0x2250: (A*256+B)/4 rpm.
        decode = { b -> u16(b) / 4f }
    ),
    PidDef(
        id = "2251", mode = ObdMode.MODE_22, pid = 0x2251,
        label = "Line pressure", unit = "psi", module = Module.TCM,
        min = 0f, max = 300f,
        // Allison TCM DID 0x2251: (A*256+B) kPa -> psi.
        decode = { b -> u16(b) * KPA_TO_PSI }
    )
)

fun pidById(id: String): PidDef = ALL_PIDS.first { it.id == id }

/** DTC (diagnostic trouble code) decoded from a Mode 03 response pair. */
data class Dtc(val code: String, val description: String)

/**
 * Decode one 2-byte DTC per SAE J2012. First byte high nibble: 0=P, 1=C,
 * 2=B, 3=U. Remaining nibbles form the four digits.
 */
fun decodeDtc(bytes: ByteArray, offset: Int): Dtc {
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
    // Each digit is one hex nibble: format as hex, not decimal, so a nibble
    // of 10-15 renders as A-F (e.g. 0x042E -> "P042E", not "P04214").
    val code = ("$prefix${d1.toString(16)}${d2.toString(16)}" +
        "${d3.toString(16)}${d4.toString(16)}").uppercase()
    return Dtc(code, dtcDescription(code))
}

/** Plain-English descriptions for the LMM Duramax / Allison 1000 codes most
 *  likely to appear. Anything else falls back to a generic pointer. */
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
    "U0100" -> "Lost communication with ECM"
    "U0101" -> "Lost communication with TCM"
    "U0073" -> "Control module communication bus off"
    else -> "See service manual for this code"
}

/**
 * One I/M readiness monitor from Mode 01 PID 01, decoded per SAE J1979 by
 * [decodeReadiness]: [supported] is 1 = the truck supports the test,
 * [complete] is true when the test has finished (the raw complete bit is
 * inverted: 0 = complete, 1 = not complete).
 */
data class ReadinessMonitor(val name: String, val supported: Boolean, val complete: Boolean)

/**
 * Decode Mode 01 PID 01 (monitor status since DTCs cleared) into readiness
 * monitors, per SAE J1979. The reply carries four data bytes A, B, C, D:
 *
 * - Byte A: bit 7 = MIL on, bits 6-0 = number of stored DTCs.
 * - Byte B: bits 0/1/2 = Misfire / Fuel system / Components SUPPORTED
 *   (1 = supported); bits 4/5/6 = the same three monitors' COMPLETENESS,
 *   with the sense flipped — 0 = complete, 1 = not complete. Bit 3 is the
 *   engine-type switch: 0 = spark ignition, 1 = compression ignition
 *   (diesel, so this truck).
 * - Byte C: SUPPORTED flags for the remaining monitors, one per bit.
 * - Byte D: COMPLETE flags for those same monitors, paired positionally
 *   with byte C (C0 with D0, C1 with D1, ...), again 0 = complete,
 *   1 = not complete.
 *
 * The monitor names behind byte C/D bit positions depend on the engine
 * type. Diesel (compression ignition): bit 7 NMHC catalyst, bit 6 NOx/SCR,
 * bit 4 boost pressure, bit 3 exhaust gas sensor, bit 2 PM filter (DPF),
 * bit 1 EGR/VVT. Spark ignition: bit 7 catalyst, bit 6 heated catalyst,
 * bit 5 evaporative system, bit 4 secondary air, bit 3 A/C refrigerant,
 * bit 2 oxygen sensor, bit 1 oxygen sensor heater, bit 0 EGR.
 */
fun decodeReadiness(bytes: ByteArray): List<ReadinessMonitor> {
    if (bytes.size < 4) return emptyList()
    val b = bytes[1].toInt() and 0xFF // common monitors + engine type
    val c = bytes[2].toInt() and 0xFF // supported flags (spark or compression)
    val d = bytes[3].toInt() and 0xFF // complete flags, paired with C
    fun bit(v: Int, n: Int) = (v shr n) and 1 == 1
    val diesel = bit(b, 3)
    val monitors = mutableListOf(
        // Common monitors: supported B0/B1/B2, complete B4/B5/B6 (0 = complete).
        ReadinessMonitor("Misfire", bit(b, 0), !bit(b, 4)),
        ReadinessMonitor("Fuel system", bit(b, 1), !bit(b, 5)),
        ReadinessMonitor("Components", bit(b, 2), !bit(b, 6))
    )
    // Remaining monitors: byte C = supported, byte D = complete (1 = not
    // ready), paired by bit position. Bit positions differ by engine type.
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
