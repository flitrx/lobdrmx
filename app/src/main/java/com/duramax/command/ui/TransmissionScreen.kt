package com.duramax.command.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duramax.command.obd.ALL_PIDS
import com.duramax.command.obd.ConnectionState
import com.duramax.command.obd.PidDef
import com.duramax.command.obd.ScannerState
import com.duramax.command.obd.isWarning
import com.duramax.command.obd.transferCaseRangeLabel
import com.duramax.command.ui.theme.BarlowCondensed
import com.duramax.command.ui.theme.DuramaxColors

private fun pid(id: String): PidDef = ALL_PIDS.first { it.id == id }

@Composable
fun TransmissionScreen(
    state: ScannerState,
    onInquirePid: (PidDef, Float?) -> Unit = { _, _ -> }
) {
    val gear = state.values["2202"]?.toInt() ?: 0
    val requested = state.values["2203"]?.toInt() ?: 0
    val slip = state.values["2204"] ?: 0f
    val tccDuty = state.values["2205"]
    val input = state.values["2240"]
    val output = state.values["2250"]
    val tcaseSpeed = state.values["2260"]
    val frontProp = state.values["2261"]
    val tcaseRangeCode = state.values["2262"]
    val shiftAngle = state.values["2263"]
    val online = state.connection == ConnectionState.CONNECTED
    val tccLocked = online && (slip < 50f || (tccDuty != null && tccDuty >= 75f && slip < 80f))
    val speeds = state.vehicleProfile.transmissionSpeeds

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            item {
                Panel(glowAccent = DuramaxColors.Cyan) {
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TransHeroTitle(speeds = speeds)
                            GearSelectorStrip(gear)
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TransHeroTitle(speeds = speeds)
                            GearSelectorStrip(
                                gear = gear,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }

            // Allison 1000 Pressure, Fluid Temp & TCC Lockup / Slip Metrics
            item {
                val transPids = listOf("2201", "2204", "2205", "2251", "2253")
                if (isWide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        transPids.take(4).forEach { id ->
                            val p = pid(id)
                            val v = state.values[id]
                            MetricCard(
                                pid = p,
                                value = v,
                                onClick = if (v != null && p.isWarning(v)) {
                                    { onInquirePid(p, v) }
                                } else null,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            val p1 = pid("2201")
                            val v1 = state.values["2201"]
                            val p2 = pid("2204")
                            val v2 = state.values["2204"]
                            MetricCard(
                                p1, v1, Modifier.weight(1f),
                                onClick = if (v1 != null && p1.isWarning(v1)) { { onInquirePid(p1, v1) } } else null
                            )
                            MetricCard(
                                p2, v2, Modifier.weight(1f),
                                onClick = if (v2 != null && p2.isWarning(v2)) { { onInquirePid(p2, v2) } } else null
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MetricCard(pid("2205"), state.values["2205"], Modifier.weight(1f))
                            MetricCard(pid("2251"), state.values["2251"], Modifier.weight(1f))
                        }
                        MetricCard(pid("2253"), state.values["2253"])
                    }
                }
            }

            // Driveline & TCC Lockup Status
            item {
                Panel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Eyebrow("Rotational speed & TCC lockup")
                            Text(
                                text = "Driveline & Torque Converter",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        StatusPill(
                            text = if (tccLocked) "TCC locked" else "TCC unlocked",
                            isWarning = !tccLocked
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ShaftReading(
                            label = "INPUT SHAFT",
                            value = input,
                            modifier = Modifier.weight(1f)
                        )
                        DrivelineTrack(modifier = Modifier.weight(1.1f))
                        ShaftReading(
                            label = "OUTPUT SHAFT",
                            value = output,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = DuramaxColors.Line, modifier = Modifier.padding(vertical = 14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ShiftField(
                            label = "TCC Slip",
                            value = if (online) "${slip.format(0)} RPM" else "—",
                            valueColor = if (slip >= 150f) DuramaxColors.Amber else DuramaxColors.Text
                        )
                        ShiftField(
                            label = "TCC Lockup Duty",
                            value = tccDuty?.let { "${it.format(0)}%" } ?: "—",
                            valueColor = DuramaxColors.Cyan
                        )
                        ShiftField(
                            label = "PCS Duty",
                            value = state.values["2253"]?.let { "${it.format(0)}%" } ?: "—"
                        )
                    }
                }
            }

            // Shift State Panel
            item {
                Panel {
                    Eyebrow("Gear command · $speeds-Speed Allison 1000")
                    Text(
                        text = "Shift state",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShiftField(
                            label = "Requested gear",
                            value = if (requested > 0) "${requested}th" else "—"
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = DuramaxColors.Dim
                        )
                        ShiftField(
                            label = "Actual gear",
                            value = if (gear > 0) "${gear}th" else "—"
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = DuramaxColors.Dim
                        )
                        ShiftField(
                            label = "Torque converter",
                            value = if (tccLocked) "Locked" else "Unlocked",
                            valueColor = if (tccLocked) DuramaxColors.Green else DuramaxColors.Amber
                        )
                    }
                }
            }

            // Transfer Case & Speed Sensors Panel
            item {
                val activeRange = transferCaseRangeLabel(tcaseRangeCode)
                Panel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Eyebrow("Transfer Case · TCCM 7E4")
                            Text(
                                text = state.vehicleProfile.transferCase,
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(DuramaxColors.CyanWash)
                                .border(1.dp, DuramaxColors.CyanSoft, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = activeRange,
                                color = DuramaxColors.Cyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("2HI", "4HI", "NEUTRAL", "4LO").forEach { range ->
                            val selected = activeRange == range
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) DuramaxColors.CyanWash else DuramaxColors.PanelHigh)
                                    .border(
                                        1.dp,
                                        if (selected) DuramaxColors.Cyan else DuramaxColors.Line,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = range,
                                    color = if (selected) DuramaxColors.Cyan else DuramaxColors.Dim,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ShiftField(
                            label = "T-Case Speed Sensor",
                            value = tcaseSpeed?.let { "${it.format(0)} RPM" } ?: "—",
                            valueColor = DuramaxColors.Cyan
                        )
                        ShiftField(
                            label = "Front Propshaft",
                            value = frontProp?.let { "${it.format(0)} RPM" } ?: "—"
                        )
                        ShiftField(
                            label = "Encoder Angle",
                            value = shiftAngle?.let { "${it.format(0)}°" } ?: "—"
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun TransHeroTitle(speeds: Int) {
    Column {
        Eyebrow("Allison 1000 · TCM 7E2")
        Text(
            text = "Transmission & Transfer Case",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${speeds}-speed automatic · TCC lockup & TCCM speed monitoring",
            color = DuramaxColors.Muted,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun GearSelectorStrip(gear: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        listOf("P", "R", "N", "D").forEach { g ->
            val active = g == "D" && gear > 0
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (active) DuramaxColors.CyanWash else Color.Transparent)
                    .border(
                        1.dp,
                        if (active) DuramaxColors.CyanSoft else DuramaxColors.Line,
                        RoundedCornerShape(5.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = g,
                    fontFamily = BarlowCondensed,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = if (active) DuramaxColors.Cyan else DuramaxColors.Dim
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Color(0xFF071016))
                .border(1.dp, DuramaxColors.LineBright, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (gear > 0) gear.toString() else "–",
                style = MaterialTheme.typography.displayMedium,
                fontSize = 30.sp,
                color = DuramaxColors.Cyan
            )
        }
    }
}

@Composable
private fun ShaftReading(label: String, value: Float?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = DuramaxColors.Muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Text(
            text = value?.format(0) ?: "—",
            style = MaterialTheme.typography.displayMedium,
            fontSize = 32.sp
        )
        Text(
            text = "RPM",
            color = DuramaxColors.Dim,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DrivelineTrack(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.height(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(DuramaxColors.LineBright)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .align(Alignment.Center)
                    .background(DuramaxColors.CyanSoft)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(DuramaxColors.Panel)
                        .border(2.dp, DuramaxColors.Cyan, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun ShiftField(
    label: String,
    value: String,
    valueColor: Color = DuramaxColors.Text
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(text = label, color = DuramaxColors.Muted, fontSize = 11.sp)
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = valueColor
        )
    }
}
