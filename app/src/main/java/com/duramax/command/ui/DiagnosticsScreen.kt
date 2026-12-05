package com.duramax.command.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duramax.command.R
import com.duramax.command.data.FreezeFrameEvent
import com.duramax.command.obd.ALL_PIDS
import com.duramax.command.obd.ConnectionState
import com.duramax.command.obd.Dtc
import com.duramax.command.obd.Mode02FreezeFrame
import com.duramax.command.obd.Module
import com.duramax.command.obd.PidDef
import com.duramax.command.obd.ReadinessMonitor
import com.duramax.command.obd.ScannerState
import com.duramax.command.obd.isWarning
import com.duramax.command.ui.theme.DuramaxColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
    state: ScannerState,
    onScan: () -> Unit,
    onClear: () -> Unit,
    onEditVehicle: () -> Unit,
    onSimulateDemoFault: () -> Unit,
    onInquireDtc: (Dtc, FreezeFrameEvent?) -> Unit,
    onInquirePid: (PidDef, Float?, FreezeFrameEvent?) -> Unit
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    val scanning = state.dtcScanState == "SCANNING"
    val connected = state.connection == ConnectionState.CONNECTED
    val vp = state.vehicleProfile

    val liveTriggeredPids = remember(state.values, vp.engine) {
        ALL_PIDS.mapNotNull { pid ->
            if (vp.engine !in pid.supportedGens) return@mapNotNull null
            val v = state.values[pid.id] ?: return@mapNotNull null
            if (pid.isWarning(v)) pid to v else null
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = DuramaxColors.Panel,
            titleContentColor = DuramaxColors.Text,
            textContentColor = DuramaxColors.Muted,
            title = { Text(stringResource(R.string.diag_clear_title)) },
            text = { Text(stringResource(R.string.diag_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClear()
                    },
                    modifier = Modifier.testTag("confirm_clear_codes_button")
                ) {
                    Text(
                        text = stringResource(R.string.diag_clear_confirm),
                        color = DuramaxColors.Red,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.diag_cancel), color = DuramaxColors.Muted)
                }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            item {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DiagnosticsHeaderText(modifier = Modifier.weight(1f))
                        Spacer(modifier = Modifier.width(12.dp))
                        ScanModulesButton(scanning = scanning, enabled = !scanning && connected, onScan = onScan)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        DiagnosticsHeaderText()
                        ScanModulesButton(
                            scanning = scanning,
                            enabled = !scanning && connected,
                            onScan = onScan,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Active Truck Context Card (used by Gemini AI inquiries)
            item {
                Panel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Eyebrow("Vehicle Context for Scan & Gemini AI")
                            Text(
                                text = "${vp.year} ${vp.make} ${vp.model}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${vp.engine.label} · Allison ${vp.transmissionSpeeds}-Spd · ${vp.transferCase}",
                                color = DuramaxColors.Muted,
                                fontSize = 11.sp
                            )
                        }
                        OutlinedButton(
                            onClick = onEditVehicle,
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.dp, DuramaxColors.LineBright),
                            modifier = Modifier.testTag("diag_edit_vehicle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit vehicle",
                                tint = DuramaxColors.Cyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Edit", color = DuramaxColors.Cyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    if (state.demoMode) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onSimulateDemoFault,
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.dp, DuramaxColors.Amber.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("demo_simulate_fault_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BugReport,
                                contentDescription = null,
                                tint = DuramaxColors.Amber,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "DEMO: SIMULATE FAULT CODES & FREEZE FRAME",
                                color = DuramaxColors.Amber,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // ECM / TCM / T-Case Module Cards
            item {
                if (isWide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ModuleCard(
                            icon = Icons.Rounded.LocalShipping,
                            title = "Engine control module",
                            subtitle = "ECM · 7E0",
                            count = state.ecmDtcCount,
                            scanning = scanning,
                            cleared = state.dtcScanState == "CLEARED",
                            modifier = Modifier.weight(1f)
                        )
                        ModuleCard(
                            icon = Icons.Rounded.Settings,
                            title = "Allison transmission",
                            subtitle = "TCM · 7E2",
                            count = state.tcmDtcCount,
                            scanning = scanning,
                            cleared = state.dtcScanState == "CLEARED",
                            modifier = Modifier.weight(1f)
                        )
                        ModuleCard(
                            icon = Icons.Rounded.Sync,
                            title = "Transfer case",
                            subtitle = "TCCM · 7E4",
                            count = state.tcaseDtcCount,
                            scanning = scanning,
                            cleared = state.dtcScanState == "CLEARED",
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ModuleCard(
                            icon = Icons.Rounded.LocalShipping,
                            title = "Engine control module",
                            subtitle = "ECM · 7E0",
                            count = state.ecmDtcCount,
                            scanning = scanning,
                            cleared = state.dtcScanState == "CLEARED"
                        )
                        ModuleCard(
                            icon = Icons.Rounded.Settings,
                            title = "Allison transmission",
                            subtitle = "TCM · 7E2",
                            count = state.tcmDtcCount,
                            scanning = scanning,
                            cleared = state.dtcScanState == "CLEARED"
                        )
                        ModuleCard(
                            icon = Icons.Rounded.Sync,
                            title = "Transfer case",
                            subtitle = "TCCM · 7E4",
                            count = state.tcaseDtcCount,
                            scanning = scanning,
                            cleared = state.dtcScanState == "CLEARED"
                        )
                    }
                }
            }

            // Triggered / Stored DTCs — Clickable for Gemini AI Analysis
            if (state.dtcs.isNotEmpty()) {
                item {
                    Panel {
                        Eyebrow("Stored & Triggered Codes · Tap code for Gemini AI")
                        Spacer(modifier = Modifier.height(8.dp))
                        state.dtcs.forEachIndexed { index, dtc ->
                            val matchingFf = state.mode02FreezeFrames.firstOrNull {
                                it.triggeringDtc?.code == dtc.code || it.module == dtc.module
                            }?.let { m02 ->
                                FreezeFrameEvent(
                                    id = "m02_${dtc.code}",
                                    timestampMs = System.currentTimeMillis(),
                                    elapsedSec = 0f,
                                    triggerSource = "MODE_02",
                                    reason = "Stored ${m02.module.name} Mode 02 freeze frame for ${dtc.code}",
                                    triggeringDtc = dtc,
                                    module = m02.module,
                                    values = m02.values
                                )
                            }
                            DtcRow(
                                dtc = dtc,
                                onClick = { onInquireDtc(dtc, matchingFf) }
                            )
                            if (index < state.dtcs.lastIndex) {
                                HorizontalDivider(
                                    color = DuramaxColors.Line,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Triggered Live PIDs (out of threshold) — Clickable for Gemini AI
            if (liveTriggeredPids.isNotEmpty()) {
                item {
                    Panel {
                        Eyebrow("Triggered Live Sensor Thresholds · Tap PID for Gemini AI")
                        Text(
                            text = "Out-of-range parameters",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            liveTriggeredPids.forEach { (pid, value) ->
                                TriggeredPidChip(
                                    pid = pid,
                                    value = value,
                                    onClick = { onInquirePid(pid, value, null) }
                                )
                            }
                        }
                    }
                }
            }

            // Mode 02 Freeze Frames (from ECU / TCM) — Clickable PIDs for Gemini AI
            if (state.mode02FreezeFrames.isNotEmpty()) {
                item {
                    Panel {
                        Eyebrow("Mode 02 ECU / TCM Freeze Frames · Tap PID for Gemini AI")
                        Text(
                            text = "Captured fault freeze frames",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        state.mode02FreezeFrames.forEachIndexed { idx, ff ->
                            Mode02FreezeFrameBlock(
                                ff = ff,
                                onInquireDtc = { d ->
                                    val event = FreezeFrameEvent(
                                        id = "m02_$idx",
                                        timestampMs = System.currentTimeMillis(),
                                        elapsedSec = 0f,
                                        triggerSource = "MODE_02",
                                        reason = "Stored ${ff.module.name} Mode 02 freeze frame",
                                        triggeringDtc = d,
                                        module = ff.module,
                                        values = ff.values
                                    )
                                    onInquireDtc(d, event)
                                },
                                onInquirePid = { pid, v ->
                                    val event = FreezeFrameEvent(
                                        id = "m02_$idx",
                                        timestampMs = System.currentTimeMillis(),
                                        elapsedSec = 0f,
                                        triggerSource = "MODE_02",
                                        reason = ff.triggeringDtc?.let { "Mode 02 freeze frame for ${it.code}" }
                                            ?: "Mode 02 freeze frame (${ff.module.name})",
                                        triggeringDtc = ff.triggeringDtc,
                                        module = ff.module,
                                        values = ff.values
                                    )
                                    onInquirePid(pid, v, event)
                                }
                            )
                            if (idx < state.mode02FreezeFrames.lastIndex) {
                                HorizontalDivider(
                                    color = DuramaxColors.Line,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Panel {
                    val allReady = state.readiness.isNotEmpty() &&
                        state.readiness.filter { it.supported }.all { it.complete }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Eyebrow("Emissions")
                            Text(
                                text = "I/M readiness monitors",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        if (state.readiness.isNotEmpty()) {
                            StatusPill(
                                text = if (allReady) "Ready for inspection" else "Incomplete",
                                isWarning = !allReady
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    if (state.readiness.isEmpty()) {
                        Text(
                            text = if (connected) {
                                "Tap Scan all modules to read readiness monitors and freeze frames from the truck."
                            } else {
                                "Connect an adapter or enable Demo mode to inspect readiness monitors."
                            },
                            color = DuramaxColors.Muted,
                            fontSize = 12.sp
                        )
                    } else {
                        val columns = if (isWide) 3 else 2
                        val chunked = state.readiness.chunked(columns)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            chunked.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { monitor ->
                                        ReadinessTile(
                                            monitor = monitor,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(columns - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = DuramaxColors.RedWash),
                    border = BorderStroke(1.dp, DuramaxColors.RedBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = "Warning",
                                tint = DuramaxColors.Red,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "Clear diagnostic codes",
                                    color = DuramaxColors.Red,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "This also resets emissions readiness monitors.",
                                    color = DuramaxColors.Muted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        OutlinedButton(
                            onClick = { showClearConfirm = true },
                            enabled = connected,
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.dp, DuramaxColors.RedBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DuramaxColors.Red),
                            modifier = Modifier.testTag("clear_codes_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun DiagnosticsHeaderText(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Eyebrow("OBD-II & GMLAN diagnostics")
        Text(
            text = "Diagnostic trouble codes",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Scan ECM, Allison TCM, and Transfer Case; tap any triggered code or PID to inquire with Gemini AI.",
            color = DuramaxColors.Muted,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun ScanModulesButton(
    scanning: Boolean,
    enabled: Boolean,
    onScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onScan,
        enabled = enabled,
        shape = RoundedCornerShape(7.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = DuramaxColors.Cyan,
            contentColor = DuramaxColors.OnCyan
        ),
        modifier = modifier.testTag("scan_modules_button")
    ) {
        if (scanning) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = DuramaxColors.OnCyan
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (scanning) "SCANNING MODULES…" else "SCAN ALL MODULES",
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun ModuleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    count: Int,
    scanning: Boolean,
    cleared: Boolean,
    modifier: Modifier = Modifier
) {
    val hasCodes = count > 0
    val badgeColor = when {
        scanning -> DuramaxColors.Amber
        hasCodes -> DuramaxColors.Red
        else -> DuramaxColors.Green
    }
    val badgeBg = when {
        scanning -> DuramaxColors.AmberWash
        hasCodes -> DuramaxColors.RedWash
        else -> DuramaxColors.GreenWash
    }
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = DuramaxColors.Panel),
        border = BorderStroke(1.dp, DuramaxColors.Line),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(DuramaxColors.PanelHigh)
                    .border(1.dp, DuramaxColors.LineBright, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = DuramaxColors.Cyan,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Eyebrow(subtitle)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when {
                        scanning -> "Reading stored and pending DTCs…"
                        cleared -> "Codes cleared · Rescan recommended"
                        hasCodes -> "$count active fault${if (count == 1) "" else "s"} reported"
                        else -> "No stored or pending codes"
                    },
                    color = DuramaxColors.Muted,
                    fontSize = 11.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(badgeBg)
                    .border(1.dp, badgeColor.copy(alpha = 0.25f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (scanning) "READING" else "$count CODES",
                    color = badgeColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}

@Composable
private fun DtcRow(dtc: Dtc, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .testTag("dtc_row_${dtc.code}")
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = dtc.module.name,
                    color = DuramaxColors.CyanSoft,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = dtc.code,
                    style = MaterialTheme.typography.titleMedium,
                    color = DuramaxColors.Red
                )
            }
            Text(
                text = dtc.description,
                color = DuramaxColors.Muted,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(DuramaxColors.CyanWash)
                .border(1.dp, DuramaxColors.CyanSoft, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "Ask Gemini AI",
                tint = DuramaxColors.Cyan,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "ASK AI",
                color = DuramaxColors.Cyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TriggeredPidChip(
    pid: PidDef,
    value: Float,
    onClick: () -> Unit
) {
    val valStr = String.format(Locale.US, "%.${pid.decimals}f %s", value, pid.unit).trim()
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(DuramaxColors.AmberWash)
            .border(1.dp, DuramaxColors.Amber.copy(alpha = 0.4f), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .testTag("triggered_pid_chip_${pid.id}")
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = "Inquire with Gemini AI",
            tint = DuramaxColors.Amber,
            modifier = Modifier.size(14.dp)
        )
        Column {
            Text(
                text = "${pid.label} (${pid.displayPid})",
                color = DuramaxColors.Text,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "$valStr · Tap for AI",
                color = DuramaxColors.Amber,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Mode02FreezeFrameBlock(
    ff: Mode02FreezeFrame,
    onInquireDtc: (Dtc) -> Unit,
    onInquirePid: (PidDef, Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${ff.module.name} Freeze Frame",
                color = DuramaxColors.Cyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            if (ff.triggeringDtc != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(DuramaxColors.RedWash)
                        .border(1.dp, DuramaxColors.RedBorder, RoundedCornerShape(5.dp))
                        .clickable { onInquireDtc(ff.triggeringDtc) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "DTC ${ff.triggeringDtc.code} · Ask AI",
                        color = DuramaxColors.Red,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ff.values.entries.forEach { (pidId, rawVal) ->
                val def = ALL_PIDS.firstOrNull { it.id == pidId } ?: return@forEach
                val valStr = String.format(Locale.US, "%.${def.decimals}f %s", rawVal, def.unit).trim()
                val warn = def.isWarning(rawVal)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (warn) DuramaxColors.AmberWash else DuramaxColors.PanelHigh)
                        .border(
                            1.dp,
                            if (warn) DuramaxColors.Amber.copy(alpha = 0.45f) else DuramaxColors.Line,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable { onInquirePid(def, rawVal) }
                        .testTag("mode02_pid_${ff.module.name.lowercase()}_${def.id}")
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Ask Gemini AI",
                        tint = if (warn) DuramaxColors.Amber else DuramaxColors.CyanSoft,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "${def.label}: $valStr",
                        color = if (warn) DuramaxColors.Amber else DuramaxColors.Text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadinessTile(
    monitor: ReadinessMonitor,
    modifier: Modifier = Modifier
) {
    val color = when {
        !monitor.supported -> DuramaxColors.Dim
        monitor.complete -> DuramaxColors.Green
        else -> DuramaxColors.Amber
    }
    val statusText = when {
        !monitor.supported -> "N/A"
        monitor.complete -> "COMPLETE"
        else -> "INCOMPLETE"
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(DuramaxColors.PanelHigh)
            .border(1.dp, DuramaxColors.Line, RoundedCornerShape(7.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (monitor.complete) Icons.Rounded.Check else Icons.Rounded.HourglassEmpty,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = monitor.name,
            color = DuramaxColors.Text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Text(
            text = statusText,
            color = if (!monitor.supported) DuramaxColors.Dim else color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
    }
}
