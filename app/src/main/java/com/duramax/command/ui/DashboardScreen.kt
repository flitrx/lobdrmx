package com.duramax.command.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duramax.command.obd.ALL_PIDS
import com.duramax.command.obd.ConnectionState
import com.duramax.command.obd.PidDef
import com.duramax.command.obd.ScannerState
import com.duramax.command.obd.isWarning
import com.duramax.command.obd.transferCaseRangeLabel
import com.duramax.command.ui.theme.DuramaxColors

private fun pid(id: String): PidDef = ALL_PIDS.first { it.id == id }

@Composable
fun DashboardScreen(
    state: ScannerState,
    onEditVehicle: () -> Unit,
    onToggleRecord: () -> Unit,
    onCaptureFreezeFrame: () -> Unit,
    onOpenRecordings: () -> Unit,
    onInquirePid: (PidDef, Float?) -> Unit
) {
    val speed = state.values["010D"] ?: 0f
    val rpm = state.values["010C"] ?: 0f
    val gear = state.values["2202"]?.toInt() ?: 0
    val slip = state.values["2204"] ?: 0f
    val load = state.values["0104"] ?: 0f
    val online = state.connection == ConnectionState.CONNECTED
    val tccLocked = online && slip < 50f
    val soot = state.values["012F"]
    val tcaseRange = transferCaseRangeLabel(state.values["2262"])
    val tcaseSpeed = state.values["2260"]
    val vp = state.vehicleProfile

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            // Vehicle Profile & Live Telemetry Recorder Strip
            item {
                Panel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onEditVehicle)
                                .testTag("dashboard_vehicle_edit")
                                .padding(vertical = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Eyebrow("${vp.engine.shortName} · ALLISON ${vp.transmissionSpeeds}-SPD")
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit vehicle",
                                    tint = DuramaxColors.CyanSoft,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = "${vp.year} ${vp.make} ${vp.model}",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onCaptureFreezeFrame,
                                enabled = online,
                                shape = RoundedCornerShape(7.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (online) DuramaxColors.Amber.copy(alpha = 0.5f) else DuramaxColors.Line
                                ),
                                modifier = Modifier.testTag("capture_freeze_frame_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = "Capture freeze frame",
                                    tint = if (online) DuramaxColors.Amber else DuramaxColors.Dim,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "FREEZE",
                                    color = if (online) DuramaxColors.Amber else DuramaxColors.Dim,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Button(
                                onClick = onToggleRecord,
                                enabled = online,
                                shape = RoundedCornerShape(7.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (state.isRecording) DuramaxColors.Red else DuramaxColors.Cyan,
                                    contentColor = if (state.isRecording) DuramaxColors.Text else DuramaxColors.OnCyan
                                ),
                                modifier = Modifier.testTag("record_telemetry_button")
                            ) {
                                Icon(
                                    imageVector = if (state.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                                    contentDescription = if (state.isRecording) "Stop recording" else "Start recording",
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (state.isRecording) "STOP (${state.recordingFrameCount})" else "REC",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (state.isRecording) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(DuramaxColors.RedWash)
                                .border(1.dp, DuramaxColors.RedBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "RECORDING LIVE TELEMETRY · ${state.recordingFrameCount} frames",
                                color = DuramaxColors.Red,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${state.recordingFreezeFrames.size} Freeze Frame(s)",
                                color = DuramaxColors.Amber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else if (state.lastSavedSessionId != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(DuramaxColors.GreenWash)
                                .border(1.dp, DuramaxColors.GreenBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Session saved (${state.lastSavedSessionId})",
                                color = DuramaxColors.Green,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = onOpenRecordings,
                                modifier = Modifier.testTag("view_saved_session_button")
                            ) {
                                Text(
                                    text = "OPEN REPORT",
                                    color = DuramaxColors.Cyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Primary Hero Speed + RPM + Gear/TCC Card
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DuramaxColors.Panel),
                    border = BorderStroke(1.dp, DuramaxColors.Line),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            DuramaxColors.Cyan.copy(alpha = 0.08f),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width * 0.5f, size.height * 1.15f),
                                        radius = size.maxDimension * 0.55f
                                    )
                                )
                            }
                    ) {
                        if (isWide) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Gauge(
                                    label = "Vehicle speed",
                                    value = speed,
                                    unit = "MPH",
                                    max = 120f,
                                    accent = DuramaxColors.Cyan,
                                    modifier = Modifier.weight(1f)
                                )
                                DriveStatusBlock(
                                    gear = gear,
                                    tccLocked = tccLocked,
                                    slip = slip,
                                    load = load,
                                    vertical = true,
                                    modifier = Modifier
                                        .width(196.dp)
                                        .padding(horizontal = 12.dp)
                                )
                                Gauge(
                                    label = "Engine speed",
                                    value = rpm,
                                    unit = "RPM",
                                    max = 4000f,
                                    accent = DuramaxColors.Amber,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Gauge(
                                        label = "Vehicle speed",
                                        value = speed,
                                        unit = "MPH",
                                        max = 120f,
                                        accent = DuramaxColors.Cyan,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Gauge(
                                        label = "Engine speed",
                                        value = rpm,
                                        unit = "RPM",
                                        max = 4000f,
                                        accent = DuramaxColors.Amber,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                HorizontalDivider(
                                    color = DuramaxColors.Line,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                                DriveStatusBlock(
                                    gear = gear,
                                    tccLocked = tccLocked,
                                    slip = slip,
                                    load = load,
                                    vertical = false,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // Key Motor & Transmission Sensors Grid
            item {
                val metricIds = listOf("0105", "2201", "015E", "2214", "0110", "2221", "2219", "2204")
                    .filter { id -> vp.engine in pid(id).supportedGens }
                val cols = if (isWide) 4 else 2
                val rows = metricIds.chunked(cols)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { rowIds ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            rowIds.forEach { id ->
                                val p = pid(id)
                                val v = state.values[id]
                                MetricCard(
                                    pid = p,
                                    value = v,
                                    onClick = if (v != null && p.isWarning(v)) {
                                        { onInquirePid(p, v) }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(cols - rowIds.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            item {
                if (isWide) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SystemHealthPanel(
                            online = online,
                            soot = soot,
                            tcaseRange = tcaseRange,
                            tcaseSpeed = tcaseSpeed,
                            transmissionSpeeds = vp.transmissionSpeeds,
                            dtcCount = state.dtcs.size,
                            modifier = Modifier.weight(0.85f)
                        )
                        TempTrendPanel(
                            history = state.tempHistory,
                            modifier = Modifier.weight(1.15f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SystemHealthPanel(
                            online = online,
                            soot = soot,
                            tcaseRange = tcaseRange,
                            tcaseSpeed = tcaseSpeed,
                            transmissionSpeeds = vp.transmissionSpeeds,
                            dtcCount = state.dtcs.size
                        )
                        TempTrendPanel(history = state.tempHistory)
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun DriveStatusBlock(
    gear: Int,
    tccLocked: Boolean,
    slip: Float,
    load: Float,
    vertical: Boolean,
    modifier: Modifier = Modifier
) {
    if (vertical) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GearCircle(gear)
            TccBadge(tccLocked, slip)
            HorizontalDivider(color = DuramaxColors.Line)
            EngineLoadBar(load, Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GearCircle(gear)
            TccBadge(tccLocked, slip)
            EngineLoadBar(load, Modifier.width(106.dp))
        }
    }
}

@Composable
private fun GearCircle(gear: Int) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(Color(0xFF081017))
            .border(1.dp, DuramaxColors.LineBright, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "GEAR",
                color = DuramaxColors.Muted,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
            Text(
                text = if (gear > 0) gear.toString() else "–",
                style = MaterialTheme.typography.displayMedium,
                fontSize = 36.sp,
                color = DuramaxColors.Cyan
            )
        }
    }
}

@Composable
private fun TccBadge(tccLocked: Boolean, slip: Float) {
    val color = if (tccLocked) DuramaxColors.Green else DuramaxColors.Amber
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.1f))
                .border(1.dp, color.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (tccLocked) Icons.Rounded.Check else Icons.Rounded.Warning,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
        }
        Column {
            Text(
                text = if (tccLocked) "TCC LOCKED" else "TCC UNLOCKED",
                color = color,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Slip ${slip.format(0)} RPM",
                color = DuramaxColors.Muted,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun EngineLoadBar(load: Float, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = "ENGINE LOAD",
                color = DuramaxColors.Muted,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                text = "${load.format(0)}%",
                style = MaterialTheme.typography.titleMedium,
                color = DuramaxColors.Text
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(DuramaxColors.TrackDark)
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

@Composable
private fun SystemHealthPanel(
    online: Boolean,
    soot: Float?,
    tcaseRange: String,
    tcaseSpeed: Float?,
    transmissionSpeeds: Int,
    dtcCount: Int,
    modifier: Modifier = Modifier
) {
    Panel(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column {
                Eyebrow("Powertrain")
                Text(
                    text = "System health",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            StatusPill(
                text = when {
                    dtcCount > 0 -> "$dtcCount fault${if (dtcCount == 1) "" else "s"}"
                    online -> "All systems normal"
                    else -> "Offline"
                },
                isWarning = dtcCount > 0 || !online
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        HealthRow("ECM · Engine control", online)
        HorizontalDivider(color = DuramaxColors.Line, modifier = Modifier.padding(vertical = 8.dp))
        HealthRow("TCM · Allison 1000 ($transmissionSpeeds-Spd)", online)
        HorizontalDivider(color = DuramaxColors.Line, modifier = Modifier.padding(vertical = 8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "T-Case · Range / Speed", color = DuramaxColors.Muted, fontSize = 12.sp)
            Text(
                text = if (tcaseSpeed != null) "$tcaseRange · ${tcaseSpeed.format(0)} RPM" else tcaseRange,
                color = DuramaxColors.Text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (soot != null) {
            HorizontalDivider(color = DuramaxColors.Line, modifier = Modifier.padding(vertical = 8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "DPF soot load", color = DuramaxColors.Muted, fontSize = 12.sp)
                Text(
                    text = "${soot.format(0)}%",
                    color = if (soot >= 85f) DuramaxColors.Amber else DuramaxColors.Text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun HealthRow(label: String, online: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = DuramaxColors.Muted, fontSize = 12.sp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (online) "ONLINE" else "OFFLINE",
                color = if (online) DuramaxColors.Green else DuramaxColors.Red,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (online) DuramaxColors.Green else DuramaxColors.Red)
            )
        }
    }
}

@Composable
private fun TempTrendPanel(
    history: List<Pair<Float, Float>>,
    modifier: Modifier = Modifier
) {
    Panel(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column {
                Eyebrow("Last 60 seconds")
                Text(
                    text = "Temperature trend",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LegendSwatch("Coolant", DuramaxColors.Cyan)
                LegendSwatch("Trans", DuramaxColors.Amber)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        TempTrendChart(history = history)
    }
}

@Composable
private fun LegendSwatch(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .width(10.dp)
                .height(2.dp)
                .background(color)
        )
        Text(text = label, color = DuramaxColors.Muted, fontSize = 10.sp)
    }
}

@Composable
private fun TempTrendChart(history: List<Pair<Float, Float>>) {
    if (history.size < 2) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .background(DuramaxColors.PanelHigh, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Collecting temperature samples…",
                color = DuramaxColors.Dim,
                fontSize = 11.sp
            )
        }
        return
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        val min = 100f
        val max = 250f
        fun y(v: Float): Float {
            val f = ((v - min) / (max - min)).coerceIn(0f, 1f)
            return size.height - f * size.height
        }
        for (g in 0..2) {
            val gy = size.height * g / 2f
            drawLine(
                color = DuramaxColors.Line,
                start = Offset(0f, gy),
                end = Offset(size.width, gy),
                strokeWidth = 1f
            )
        }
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
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = pathFor { it.second },
            color = DuramaxColors.Amber,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
