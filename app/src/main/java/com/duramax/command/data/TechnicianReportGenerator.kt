package com.duramax.command.data

import com.duramax.command.obd.ALL_PIDS
import com.duramax.command.obd.Module
import com.duramax.command.obd.PidDef
import com.duramax.command.obd.isWarning
import com.duramax.command.obd.transferCaseRangeLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TechnicianReportGenerator {

    private val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
    private val timeOnlyFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun suggestedFilename(session: RecordingSession): String {
        val safeModel = session.vehicleProfile.model
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "Duramax" }
        return "Duramax_Tech_Report_${session.vehicleProfile.year}_${safeModel}_${session.id}.txt"
    }

    fun buildReport(session: RecordingSession): String = buildString {
        val vp = session.vehicleProfile
        val line = "=".repeat(88)
        val subLine = "-".repeat(88)

        appendLine(line)
        appendLine("DURAMAX COMMAND — TECHNICIAN DIAGNOSTIC & TELEMETRY REPORT")
        appendLine(line)
        appendLine("Session ID       : ${session.id}")
        appendLine("Recorded Start   : ${dateTimeFormat.format(Date(session.startedAtMs))}")
        appendLine("Recorded End     : ${dateTimeFormat.format(Date(session.endedAtMs))}")
        appendLine("Duration         : ${String.format(Locale.US, "%.1f sec", session.durationSec)}")
        appendLine("Telemetry Frames : ${session.frames.size}")
        appendLine("Freeze Frames    : ${session.freezeFrames.size}")
        appendLine("OBD Adapter      : ${session.adapterName.ifBlank { "Unknown" }}")
        appendLine(
            "Data Source      : ${
                if (session.demoMode) "SIMULATED DEMO STREAM (NOT LIVE VEHICLE DATA)"
                else "LIVE VEHICLE OBD-II / GMLAN BUS"
            }"
        )
        appendLine()

        appendLine("1. VEHICLE & POWERTRAIN CONFIGURATION")
        appendLine(subLine)
        appendLine("Vehicle          : ${vp.year} ${vp.make} ${vp.model}")
        appendLine("Engine Platform  : ${vp.engine.label} (${vp.engine.years})")
        appendLine("Transmission     : Allison 1000 ${vp.transmissionSpeeds}-Speed Automatic")
        appendLine("Transfer Case    : ${vp.transferCase}")
        appendLine()

        appendLine("2. DIAGNOSTIC TROUBLE CODES (DTCs) & MODULE STATUS")
        appendLine(subLine)
        if (session.activeDtcs.isEmpty()) {
            appendLine("No stored or pending DTCs were recorded during this session.")
        } else {
            appendLine("Total Triggered Codes: ${session.activeDtcs.size}")
            session.activeDtcs.forEachIndexed { idx, dtc ->
                appendLine(
                    "  [${idx + 1}] ${dtc.module.name.padEnd(6)} | ${dtc.code.padEnd(6)} | ${dtc.description}"
                )
            }
        }
        appendLine()

        appendLine("3. FREEZE FRAME EVENTS & TRIGGER ANALYSIS")
        appendLine(subLine)
        if (session.freezeFrames.isEmpty()) {
            appendLine("No freeze frames were triggered during this recording session.")
        } else {
            appendLine(
                "Detected ${session.freezeFrames.size} freeze frame trigger point(s) below. " +
                    "Use the elapsed timestamp to correlate surrounding telemetry frames in Section 5."
            )
            appendLine()
            session.freezeFrames.forEachIndexed { idx, ff ->
                appendLine(
                    "  FREEZE FRAME #${idx + 1} [${ff.triggerSource}] @ +${
                        String.format(Locale.US, "%.1fs", ff.elapsedSec)
                    } (${timeOnlyFormat.format(Date(ff.timestampMs))})"
                )
                appendLine("    Module          : ${ff.module.name}")
                appendLine("    Trigger Reason  : ${ff.reason}")
                if (ff.triggeringDtc != null) {
                    appendLine(
                        "    Associated DTC  : ${ff.triggeringDtc.code} — ${ff.triggeringDtc.description}"
                    )
                }
                if (ff.triggeredPidIds.isNotEmpty()) {
                    val pidLabels = ff.triggeredPidIds.mapNotNull { id ->
                        ALL_PIDS.firstOrNull { it.id == id }?.let { "${it.label} (${it.displayPid})" }
                    }
                    appendLine("    Triggered PIDs  : ${pidLabels.joinToString(", ")}")
                }
                appendLine("    Snapshot Values :")
                ff.values.entries.forEach { (pidId, rawVal) ->
                    val def = ALL_PIDS.firstOrNull { it.id == pidId }
                    if (def != null) {
                        val flag = if (def.isWarning(rawVal)) " [OUT OF RANGE]" else ""
                        appendLine(
                            "      - ${def.label.padEnd(28)} (${def.displayPid}) : ${
                                formatPidValue(def, rawVal)
                            }$flag"
                        )
                    }
                }
                appendLine()
            }
        }

        appendLine("4. SENSOR SUMMARY STATISTICS (MIN / AVG / MAX / WARNINGS)")
        appendLine(subLine)
        val recordedPidIds = session.frames.flatMap { it.values.keys }.toSet()
        if (recordedPidIds.isEmpty()) {
            appendLine("No telemetry frame samples captured.")
        } else {
            listOf(
                Module.ECM to "ENGINE & EMISSIONS SENSORS (ECM 7E0)",
                Module.TCM to "ALLISON 1000 TRANSMISSION & TCC (TCM 7E2)",
                Module.TCASE to "TRANSFER CASE & SPEED SENSORS (TCCM 7E4)"
            ).forEach { (mod, title) ->
                val modPids = ALL_PIDS.filter { it.module == mod && it.id in recordedPidIds }
                if (modPids.isNotEmpty()) {
                    appendLine("  $title")
                    appendLine(
                        "  " + "Parameter".padEnd(29) +
                            "PID".padEnd(8) +
                            "Min".padStart(10) +
                            "Avg".padStart(10) +
                            "Max".padStart(10) +
                            "  Status"
                    )
                    modPids.forEach { pid ->
                        val samples = session.frames.mapNotNull { it.values[pid.id] }
                        if (samples.isNotEmpty()) {
                            val minVal = samples.min()
                            val maxVal = samples.max()
                            val avgVal = samples.average().toFloat()
                            val warnCount = samples.count { pid.isWarning(it) }
                            val status = if (warnCount > 0) "ALERT ($warnCount frames)" else "NOMINAL"
                            appendLine(
                                "  " + pid.label.take(28).padEnd(29) +
                                    pid.displayPid.padEnd(8) +
                                    formatNum(minVal, pid.decimals).padStart(10) +
                                    formatNum(avgVal, pid.decimals).padStart(10) +
                                    formatNum(maxVal, pid.decimals).padStart(10) +
                                    "  $status"
                            )
                        }
                    }
                    appendLine()
                }
            }
        }

        appendLine("5. CHRONOLOGICAL TELEMETRY LOG (${session.frames.size} FRAMES)")
        appendLine(subLine)
        if (session.frames.isEmpty()) {
            appendLine("No frames recorded.")
        } else {
            val summaryCols = listOf(
                "010D" to "MPH",
                "010C" to "RPM",
                "2202" to "GEAR",
                "2204" to "TCC_SLIP",
                "2205" to "TCC_%",
                "2262" to "TCASE",
                "2260" to "TC_SPD",
                "015E" to "BOOST",
                "0110" to "MAF",
                "2214" to "OIL_PSI",
                "2221" to "RAIL_PSI",
                "0105" to "ECT_F",
                "2201" to "TFT_F",
                "2219" to "EGT_F"
            )
            append("Elapsed  | Event      | ")
            appendLine(summaryCols.joinToString(" | ") { it.second.padStart(8) })
            appendLine("-".repeat(175))

            val ffTimes = session.freezeFrames.map { it.elapsedSec to it.triggerSource }
            session.frames.forEach { frame ->
                val matchedFf = ffTimes.firstOrNull { (t, _) ->
                    kotlin.math.abs(t - frame.elapsedSec) < 0.6f
                }
                val marker = matchedFf?.second?.take(10) ?: "-"
                append(String.format(Locale.US, "+%6.1fs | %-10s | ", frame.elapsedSec, marker))
                val colText = summaryCols.joinToString(" | ") { (pidId, _) ->
                    val v = frame.values[pidId]
                    val str = when {
                        v == null -> "-"
                        pidId == "2262" -> transferCaseRangeLabel(v)
                        else -> {
                            val dec = ALL_PIDS.firstOrNull { it.id == pidId }?.decimals ?: 0
                            formatNum(v, dec)
                        }
                    }
                    str.padStart(8)
                }
                appendLine(colText)
            }
            appendLine()
            appendLine("EXTENDED CHANNELS CAPTURED PER FRAME:")
            val summaryIds = summaryCols.map { it.first }.toSet()
            val extraPids = ALL_PIDS.filter { pid ->
                pid.id !in summaryIds && session.frames.any { it.values.containsKey(pid.id) }
            }
            if (extraPids.isEmpty()) {
                appendLine("  (All captured channels are included in the primary table above.)")
            } else {
                session.frames.forEach { frame ->
                    val extras = extraPids.mapNotNull { pid ->
                        frame.values[pid.id]?.let { v -> "${pid.label}=${formatPidValue(pid, v)}" }
                    }
                    if (extras.isNotEmpty()) {
                        appendLine(
                            "  +${String.format(Locale.US, "%.1fs", frame.elapsedSec)}: ${extras.joinToString(", ")}"
                        )
                    }
                }
            }
        }

        appendLine()
        appendLine(line)
        appendLine("END OF DURAMAX COMMAND TECHNICIAN REPORT")
        appendLine(line)
    }

    private fun formatPidValue(pid: PidDef, value: Float): String {
        if (pid.id == "2262") {
            return "${transferCaseRangeLabel(value)} (${value.toInt()})"
        }
        val num = formatNum(value, pid.decimals)
        return if (pid.unit.isNotBlank()) "$num ${pid.unit}" else num
    }

    private fun formatNum(value: Float, decimals: Int): String =
        if (decimals > 0) String.format(Locale.US, "%.${decimals}f", value)
        else String.format(Locale.US, "%.0f", value)
}
