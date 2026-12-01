package com.duramax.command.ui

import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duramax.command.DuramaxColors
import com.duramax.command.obd.ALL_PIDS
import com.duramax.command.obd.ConnectionState
import com.duramax.command.obd.Dtc
import com.duramax.command.obd.Module
import com.duramax.command.obd.PidDef
import com.duramax.command.obd.ReadinessMonitor
import com.duramax.command.obd.ScannerState
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------------------
// Shared components (styled after the web app's gauge / metric-card CSS)
// ---------------------------------------------------------------------------

fun Float.format(decimals: Int): String =
    if (decimals > 0) String.format(Locale.US, "%,.${decimals}f", this)
    else String.format(Locale.US, "%,.0f", this)

@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(Locale.US),
        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
        modifier = modifier
    )
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = DuramaxColors.Panel),
        border = androidx.compose.foundation.BorderStroke(1.dp, DuramaxColors.Line)
    ) {
        Column(modifier = Modifier.padding(16.dp)) { content() }
    }
}

/** Arc gauge matching the web app's .gauge (270° sweep, ticks, big readout). */
@Composable
fun Gauge(
    label: String,
    value: Float,
    unit: String,
    max: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val pct = (value / max).coerceIn(0f, 1f)
    Box(
        modifier = modifier.height(190.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 10f
            val radius = (size.minDimension / 2f) - stroke
            val center = Offset(size.width / 2f, size.height / 2f + 8f)
            drawArc(
                color = Color(0xFF1C2B35),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent,
                startAngle = 135f,
                sweepAngle = 270f * pct,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            // 9 tick marks, like the web gauge's SVG ticks.
            for (i in 0..8) {
                val angle = (135f + i * (270f / 8f)) * PI / 180.0
                val rOuter = radius + stroke
                val rInner = radius - 6f
                drawLine(
                    color = DuramaxColors.Dim,
                    start = Offset(
                        (center.x + cos(angle) * rOuter).toFloat(),
                        (center.y + sin(angle) * rOuter).toFloat()
                    ),
                    end = Offset(
                        (center.x + cos(angle) * rInner).toFloat(),
                        (center.y + sin(angle) * rInner).toFloat()
                    ),
                    strokeWidth = 2f
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = value.format(0),
                style = androidx.compose.material3.MaterialTheme.typography.displayMedium
            )
            Text(
                text = unit.uppercase(Locale.US),
                color = DuramaxColors.Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp
            )
        }
        Text(
            text = label.uppercase(Locale.US),
            color = DuramaxColors.Muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/** Metric card matching the web app's .metric-card (label, LIVE dot, value,
 *  bar, min/max range, amber when at/over the warning threshold). */
@Composable
fun MetricCard(pid: PidDef, value: Float?) {
    val v = value ?: 0f
    val warn = pid.warning != null && v >= pid.warning
    val pct = ((v - pid.min) / (pid.max - pid.min)).coerceIn(0f, 1f)
    Card(
        shape = RoundedCornerShape(9.dp),
        colors = CardDefaults.cardColors(containerColor = DuramaxColors.Panel),
        border = androidx.compose.foundation.BorderStroke(1.dp, DuramaxColors.Line),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = pid.label.uppercase(Locale.US),
                    color = DuramaxColors.Muted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(DuramaxColors.Green)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "LIVE", color = DuramaxColors.Dim, fontSize = 8.sp)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = v.format(pid.decimals),
                    style = androidx.compose.material3.MaterialTheme.typography.displayMedium,
                    fontSize = 34.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = pid.unit,
                    color = DuramaxColors.Muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color(0xFF182630))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(pct)
                        .height(3.dp)
                        .background(if (warn) DuramaxColors.Amber else DuramaxColors.Cyan)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = pid.min.format(0), color = DuramaxColors.Dim, fontSize = 8.sp)
                Text(text = pid.max.format(0), color = DuramaxColors.Dim, fontSize = 8.sp)
            }
        }
    }
}

private fun valueOf(state: ScannerState, pidId: String): Float? = state.values[pidId]

// ---------------------------------------------------------------------------
// Dashboard
// ---------------------------------------------------------------------------

@Composable
fun DashboardScreen(state: ScannerState) {
    val speed = valueOf(state, "010D") ?: 0f
    val rpm = valueOf(state, "010C") ?: 0f
    val gear = valueOf(state, "2202")?.toInt() ?: 0
    val slip = valueOf(state, "2204") ?: 0f
    val load = valueOf(state, "0104") ?: 0f
    val tccLocked = state.connection == ConnectionState.CONNECTED && slip < 50f
    val soot = valueOf(state, "012F") ?: 0f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            // Hero panel: speed gauge, drive status, RPM gauge.
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DuramaxColors.Panel),
                border = androidx.compose.foundation.BorderStroke(1.dp, DuramaxColors.Line)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Gauge(
                            label = "Vehicle speed", value = speed, unit = "MPH",
                            max = 120f, accent = DuramaxColors.Cyan,
                            modifier = Modifier.weight(1f)
                        )
                        Gauge(
                            label = "Engine speed", value = rpm, unit = "RPM",
                            max = 4000f, accent = DuramaxColors.Amber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Gear badge.
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "GEAR", color = DuramaxColors.Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(DuramaxColors.PanelHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (gear > 0) gear.toString() else "–",
                                    style = androidx.compose.material3.MaterialTheme.typography.displayMedium,
                                    fontSize = 34.sp,
                                    color = DuramaxColors.Cyan
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (tccLocked) "TCC LOCKED" else "TCC UNLOCKED",
                                color = if (tccLocked) DuramaxColors.Green else DuramaxColors.Amber,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Slip ${slip.format(0)} RPM",
                                color = DuramaxColors.Muted,
                                fontSize = 10.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "ENGINE LOAD", color = DuramaxColors.Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${load.format(0)}%",
                                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                                color = DuramaxColors.Text
                            )
                            Box(
                                modifier = Modifier
                                    .width(110.dp)
                                    .height(3.dp)
                                    .background(Color(0xFF182630))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((load / 100f).coerceIn(0f, 1f))
                                        .height(3.dp)
                                        .background(DuramaxColors.Cyan)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            // Four metric cards, same set as the web dashboard.
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MetricCard(pidByIdLocal("0105"), valueOf(state, "0105"))
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MetricCard(pidByIdLocal("2201"), valueOf(state, "2201"))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MetricCard(pidByIdLocal("015E"), valueOf(state, "015E"))
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MetricCard(pidByIdLocal("2219"), valueOf(state, "2219"))
                    }
                }
            }
        }

        item {
            Panel {
                Eyebrow("Powertrain")
                Text(
                    text = "System health",
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                HealthRow("ECM · Engine control", online = state.connection == ConnectionState.CONNECTED)
                HealthRow("TCM · Allison 1000", online = state.connection == ConnectionState.CONNECTED)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "DPF soot load", color = DuramaxColors.Muted, fontSize = 12.sp)
                    Text(text = "${soot.format(0)}%", color = DuramaxColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            Panel {
                Eyebrow("Last 60 seconds")
                Text(
                    text = "Temperature trend",
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    Text(text = "— Coolant", color = DuramaxColors.Cyan, fontSize = 10.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(text = "— Trans", color = DuramaxColors.Amber, fontSize = 10.sp)
                }
                Spacer(modifier = Modifier.height(8.dp))
                TempTrendChart(history = state.tempHistory)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private fun pidByIdLocal(id: String): PidDef = ALL_PIDS.first { it.id == id }

@Composable
private fun HealthRow(label: String, online: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = DuramaxColors.Muted, fontSize = 12.sp)
        Text(
            text = if (online) "ONLINE" else "OFFLINE",
            color = if (online) DuramaxColors.Green else DuramaxColors.Red,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Last-60-seconds coolant (cyan) and trans-fluid (amber) trend, 100–250 °F. */
@Composable
private fun TempTrendChart(history: List<Pair<Float, Float>>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(90.dp)
    ) {
        val min = 100f
        val max = 250f
        fun y(v: Float): Float {
            val f = ((v - min) / (max - min)).coerceIn(0f, 1f)
            return size.height - f * size.height
        }
        // Grid lines.
        for (g in 0..2) {
            val gy = size.height * g / 2f
            drawLine(
                color = DuramaxColors.Line,
                start = Offset(0f, gy),
                end = Offset(size.width, gy),
                strokeWidth = 1f
            )
        }
        if (history.size < 2) return@Canvas
        fun pathFor(pick: (Pair<Float, Float>) -> Float): Path {
            val p = Path()
            history.forEachIndexed { i, point ->
                val x = size.width * i / (history.size - 1).toFloat()
                val py = y(pick(point))
                if (i == 0) p.moveTo(x, py) else p.lineTo(x, py)
            }
            return p
        }
        drawPath(
            path = pathFor { it.first },
            color = DuramaxColors.Cyan,
            style = Stroke(width = 4f, cap = StrokeCap.Round)
        )
        drawPath(
            path = pathFor { it.second },
            color = DuramaxColors.Amber,
            style = Stroke(width = 4f, cap = StrokeCap.Round)
        )
    }
}

// ---------------------------------------------------------------------------
// Transmission
// ---------------------------------------------------------------------------

@Composable
fun TransmissionScreen(state: ScannerState) {
    val gear = valueOf(state, "2202")?.toInt() ?: 0
    val requested = valueOf(state, "2203")?.toInt() ?: 0
    val slip = valueOf(state, "2204") ?: 0f
    val input = valueOf(state, "2240") ?: 0f
    val output = valueOf(state, "2250") ?: 0f
    val tccLocked = state.connection == ConnectionState.CONNECTED && slip < 50f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Panel {
                Eyebrow("Allison 1000 · TCM 7E2")
                Text(
                    text = "Transmission live status",
                    style = androidx.compose.material3.MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "6-speed automatic · Normal operating range",
                    color = DuramaxColors.Muted,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("P", "R", "N", "D").forEach { g ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    if (g == "D") DuramaxColors.CyanWash else Color.Transparent
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = g,
                                color = if (g == "D") DuramaxColors.Cyan else DuramaxColors.Dim,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(DuramaxColors.PanelHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (gear > 0) gear.toString() else "–",
                            style = androidx.compose.material3.MaterialTheme.typography.displayMedium,
                            fontSize = 30.sp,
                            color = DuramaxColors.Cyan
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard(pidByIdLocal("2201"), valueOf(state, "2201"))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        MetricCard(pidByIdLocal("2204"), valueOf(state, "2204"))
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        MetricCard(pidByIdLocal("2251"), valueOf(state, "2251"))
                    }
                }
            }
        }

        item {
            Panel {
                Eyebrow("Rotational speed")
                Text(
                    text = "Driveline",
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "INPUT SHAFT", color = DuramaxColors.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = input.format(0),
                            style = androidx.compose.material3.MaterialTheme.typography.displayMedium,
                            fontSize = 32.sp
                        )
                        Text(text = "RPM", color = DuramaxColors.Dim, fontSize = 9.sp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "OUTPUT SHAFT", color = DuramaxColors.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = output.format(0),
                            style = androidx.compose.material3.MaterialTheme.typography.displayMedium,
                            fontSize = 32.sp
                        )
                        Text(text = "RPM", color = DuramaxColors.Dim, fontSize = 9.sp)
                    }
                }
            }
        }

        item {
            Panel {
                Eyebrow("Gear command")
                Text(
                    text = "Shift state",
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(text = "Requested gear", color = DuramaxColors.Muted, fontSize = 11.sp)
                        Text(
                            text = if (requested > 0) "${requested}th" else "–",
                            style = androidx.compose.material3.MaterialTheme.typography.titleLarge
                        )
                    }
                    Column {
                        Text(text = "Actual gear", color = DuramaxColors.Muted, fontSize = 11.sp)
                        Text(
                            text = if (gear > 0) "${gear}th" else "–",
                            style = androidx.compose.material3.MaterialTheme.typography.titleLarge
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(text = "Torque converter", color = DuramaxColors.Muted, fontSize = 11.sp)
                        Text(
                            text = if (tccLocked) "Locked" else "Unlocked",
                            style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                            color = if (tccLocked) DuramaxColors.Green else DuramaxColors.Amber
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Diagnostics
// ---------------------------------------------------------------------------

@Composable
fun DiagnosticsScreen(
    state: ScannerState,
    onScan: () -> Unit,
    onClear: () -> Unit
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    val scanning = state.dtcScanState == "SCANNING"

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear diagnostic codes?") },
            text = {
                Text(
                    "This sends Mode 04 to the truck and clears stored codes. " +
                        "It also resets the emissions readiness monitors."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClear()
                }) { Text("CLEAR CODES", color = DuramaxColors.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Eyebrow("OBD-II Diagnostics")
                    Text(
                        text = "Diagnostic trouble codes",
                        style = androidx.compose.material3.MaterialTheme.typography.headlineMedium
                    )
                }
                Button(
                    onClick = onScan,
                    enabled = !scanning && state.connection == ConnectionState.CONNECTED,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DuramaxColors.Cyan,
                        contentColor = Color(0xFF001014)
                    )
                ) {
                    if (scanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF001014)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(if (scanning) "SCANNING…" else "SCAN ALL MODULES", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    ModuleCard(
                        title = "Engine control module",
                        subtitle = "ECM · 7E0",
                        count = state.ecmDtcCount,
                        scanning = scanning,
                        cleared = state.dtcScanState == "CLEARED"
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    ModuleCard(
                        title = "Allison transmission",
                        subtitle = "TCM · 7E2",
                        count = state.tcmDtcCount,
                        scanning = scanning,
                        cleared = state.dtcScanState == "CLEARED"
                    )
                }
            }
        }

        if (state.dtcs.isNotEmpty()) {
            item {
                Panel {
                    Eyebrow("Stored codes")
                    Spacer(modifier = Modifier.height(8.dp))
                    state.dtcs.forEach { dtc -> DtcRow(dtc) }
                }
            }
        } else if (state.dtcScanState == "DONE") {
            item {
                Panel {
                    Text(
                        text = "No stored or pending codes",
                        color = DuramaxColors.Green,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item {
            Panel {
                Eyebrow("Emissions")
                Text(
                    text = "I/M readiness monitors",
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (state.readiness.isEmpty()) {
                    Text(
                        text = "Run a scan to read readiness monitors from the truck.",
                        color = DuramaxColors.Muted,
                        fontSize = 12.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.readiness.forEach { monitor ->
                            ReadinessRow(monitor)
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0x0DFB6D67)
                ),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x2EFB6D67)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Clear diagnostic codes",
                        color = DuramaxColors.Red,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "This also resets emissions readiness monitors.",
                        color = DuramaxColors.Muted,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        enabled = state.connection == ConnectionState.CONNECTED,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DuramaxColors.Red)
                    ) {
                        Text("CLEAR CODES", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ModuleCard(
    title: String,
    subtitle: String,
    count: Int,
    scanning: Boolean,
    cleared: Boolean
) {
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = DuramaxColors.Panel),
        border = androidx.compose.foundation.BorderStroke(1.dp, DuramaxColors.Line),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = subtitle, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
            Text(
                text = title,
                style = androidx.compose.material3.MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when {
                    scanning -> "Reading stored and pending DTCs…"
                    cleared -> "Codes cleared · Rescan recommended"
                    else -> "No stored or pending codes"
                },
                color = DuramaxColors.Muted,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (scanning) "READING" else "$count CODES",
                color = if (scanning) DuramaxColors.Amber else DuramaxColors.Green,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun DtcRow(dtc: Dtc) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = dtc.code,
            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
            color = DuramaxColors.Red
        )
        Text(
            text = dtc.description,
            color = DuramaxColors.Muted,
            fontSize = 12.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun ReadinessRow(monitor: ReadinessMonitor) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = monitor.name, color = DuramaxColors.Text, fontSize = 13.sp)
        Text(
            text = when {
                !monitor.supported -> "NOT SUPPORTED"
                monitor.complete -> "COMPLETE"
                else -> "INCOMPLETE"
            },
            color = when {
                !monitor.supported -> DuramaxColors.Dim
                monitor.complete -> DuramaxColors.Green
                else -> DuramaxColors.Amber
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// ---------------------------------------------------------------------------
// All data
// ---------------------------------------------------------------------------

@Composable
fun AllDataScreen(state: ScannerState) {
    var query by remember { mutableStateOf("") }
    var module by remember { mutableStateOf<Module?>(null) }
    val rows = ALL_PIDS.filter { pid ->
        (module == null || pid.module == module) &&
            pid.label.contains(query, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        Eyebrow("Live parameter stream")
        Text(
            text = "All data",
            style = androidx.compose.material3.MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "${rows.size} active parameters · Live from adapter",
            color = DuramaxColors.Muted,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Find a parameter", color = DuramaxColors.Dim) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = DuramaxColors.CyanSoft,
                unfocusedBorderColor = DuramaxColors.Line,
                focusedTextColor = DuramaxColors.Text,
                unfocusedTextColor = DuramaxColors.Text,
                cursorColor = DuramaxColors.Cyan
            )
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = module == null,
                onClick = { module = null },
                label = { Text("ALL") },
                colors = chipColors(module == null)
            )
            FilterChip(
                selected = module == Module.ECM,
                onClick = { module = Module.ECM },
                label = { Text("ECM") },
                colors = chipColors(module == Module.ECM)
            )
            FilterChip(
                selected = module == Module.TCM,
                onClick = { module = Module.TCM },
                label = { Text("TCM") },
                colors = chipColors(module == Module.TCM)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            items(rows, key = { it.id }) { pid ->
                val value = state.values[pid.id]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DuramaxColors.Panel)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = pid.label, color = DuramaxColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${pid.module} · ${pid.id}",
                            color = DuramaxColors.Dim,
                            fontSize = 10.sp
                        )
                    }
                    Text(
                        text = if (value != null) "${value.format(pid.decimals)} ${pid.unit}" else "—",
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                        color = DuramaxColors.Text
                    )
                }
            }
        }
    }
}

@Composable
private fun chipColors(selected: Boolean) = FilterChipDefaults.filterChipColors(
    selectedContainerColor = DuramaxColors.CyanWash,
    selectedLabelColor = DuramaxColors.Cyan,
    containerColor = DuramaxColors.Panel,
    labelColor = DuramaxColors.Dim
)

// ---------------------------------------------------------------------------
// Connection screen
// ---------------------------------------------------------------------------

@Composable
fun ConnectionScreen(
    state: ScannerState,
    bluetoothEnabled: Boolean,
    hasBtPermissions: Boolean,
    pairedDevices: List<BluetoothDevice>,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onRefreshPaired: () -> Unit,
    onConnectBluetooth: (BluetoothDevice) -> Unit,
    onConnectWifi: (String, Int) -> Unit,
    onDemoToggle: (Boolean) -> Unit,
    onDisconnect: () -> Unit
) {
    var wifiHost by remember { mutableStateOf("192.168.0.10") }
    var wifiPort by remember { mutableStateOf("35000") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Eyebrow("Adapter setup")
            Text(
                text = "Connect to your truck",
                style = androidx.compose.material3.MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Ignition should be on and the adapter plugged into the OBD-II port.",
                color = DuramaxColors.Muted,
                fontSize = 12.sp
            )
        }

        item {
            Panel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Demo mode",
                            style = androidx.compose.material3.MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Simulated LMM data for exploring the app. Clearly " +
                                "labeled DEMO everywhere — never live data.",
                            color = DuramaxColors.Muted,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = state.demoMode,
                        onCheckedChange = onDemoToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = DuramaxColors.Amber,
                            checkedTrackColor = DuramaxColors.AmberWash,
                            uncheckedThumbColor = DuramaxColors.Dim,
                            uncheckedTrackColor = DuramaxColors.PanelHigh
                        )
                    )
                }
            }
        }

        if (!state.demoMode) {
            item {
                Panel {
                    Eyebrow("Bluetooth adapter")
                    Text(
                        text = "Classic Bluetooth (SPP)",
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    when {
                        !hasBtPermissions -> {
                            Text(
                                text = "Bluetooth permission is needed to see paired adapters.",
                                color = DuramaxColors.Muted,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onRequestPermissions) {
                                Text("GRANT BLUETOOTH PERMISSION")
                            }
                        }
                        !bluetoothEnabled -> {
                            Text(
                                text = "Bluetooth is off.",
                                color = DuramaxColors.Muted,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onEnableBluetooth) {
                                Text("TURN BLUETOOTH ON")
                            }
                        }
                        else -> {
                            OutlinedButton(onClick = onRefreshPaired) {
                                Text("REFRESH PAIRED DEVICES")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            if (pairedDevices.isEmpty()) {
                                Text(
                                    text = "No paired adapters found. Pair your ELM327 in " +
                                        "Android Settings → Bluetooth first, then refresh.",
                                    color = DuramaxColors.Muted,
                                    fontSize = 12.sp
                                )
                            } else {
                                pairedDevices.forEach { device ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(
                                                enabled = state.connection != ConnectionState.CONNECTING
                                            ) { onConnectBluetooth(device) }
                                            .padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = device.name ?: "Unknown adapter",
                                            color = DuramaxColors.Text,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = device.address,
                                            color = DuramaxColors.Dim,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Panel {
                    Eyebrow("Wi-Fi adapter")
                    Text(
                        text = "TCP socket",
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = wifiHost,
                        onValueChange = { wifiHost = it },
                        label = { Text("Adapter IP address", color = DuramaxColors.Dim) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = DuramaxColors.CyanSoft,
                            unfocusedBorderColor = DuramaxColors.Line,
                            focusedTextColor = DuramaxColors.Text,
                            unfocusedTextColor = DuramaxColors.Text,
                            cursorColor = DuramaxColors.Cyan
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = wifiPort,
                        onValueChange = { wifiPort = it.filter { c -> c.isDigit() } },
                        label = { Text("Port", color = DuramaxColors.Dim) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = DuramaxColors.CyanSoft,
                            unfocusedBorderColor = DuramaxColors.Line,
                            focusedTextColor = DuramaxColors.Text,
                            unfocusedTextColor = DuramaxColors.Text,
                            cursorColor = DuramaxColors.Cyan
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onConnectWifi(
                                wifiHost.trim(),
                                wifiPort.toIntOrNull() ?: 35000
                            )
                        },
                        enabled = state.connection != ConnectionState.CONNECTING,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DuramaxColors.Cyan,
                            contentColor = Color(0xFF001014)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("CONNECT WI-FI ADAPTER", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Panel {
                Eyebrow("Connection")
                val statusText = when (state.connection) {
                    ConnectionState.CONNECTED ->
                        if (state.demoMode) "CONNECTED · DEMO" else "CONNECTED · ${state.adapterName}"
                    ConnectionState.CONNECTING -> "CONNECTING…"
                    ConnectionState.ERROR -> "ERROR"
                    ConnectionState.DISCONNECTED -> "DISCONNECTED"
                }
                val statusColor = when (state.connection) {
                    ConnectionState.CONNECTED ->
                        if (state.demoMode) DuramaxColors.Amber else DuramaxColors.Green
                    ConnectionState.CONNECTING -> DuramaxColors.Amber
                    ConnectionState.ERROR -> DuramaxColors.Red
                    ConnectionState.DISCONNECTED -> DuramaxColors.Dim
                }
                Text(text = statusText, color = statusColor, fontWeight = FontWeight.Bold)
                if (state.error.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = state.error, color = DuramaxColors.Red, fontSize = 12.sp)
                }
                if (state.connection == ConnectionState.CONNECTED) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = onDisconnect) { Text("DISCONNECT") }
                }
                if (state.log.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Adapter log",
                        color = DuramaxColors.Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DuramaxColors.Bg, RoundedCornerShape(6.dp))
                            .padding(10.dp)
                    ) {
                        state.log.takeLast(30).forEach { line ->
                            Text(
                                text = line,
                                color = DuramaxColors.Muted,
                                fontSize = 10.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
