package com.duramax.command.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duramax.command.obd.ConnectionState
import com.duramax.command.obd.PidDef
import com.duramax.command.obd.ScannerState
import com.duramax.command.obd.isWarning
import com.duramax.command.ui.theme.BarlowCondensed
import com.duramax.command.ui.theme.DuramaxColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun Float.format(decimals: Int): String =
    if (decimals > 0) String.format(Locale.US, "%,.${decimals}f", this)
    else String.format(Locale.US, "%,.0f", this)

fun Modifier.cockpitGridBackground(): Modifier = this.drawBehind {
    drawRect(DuramaxColors.Bg)
    val stepPx = 28.dp.toPx()
    val gridColor = Color(0x0510D8EB)
    var x = 0f
    while (x <= size.width) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += stepPx
    }
    var y = 0f
    while (y <= size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += stepPx
    }
}

@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(Locale.US),
        style = MaterialTheme.typography.labelSmall,
        modifier = modifier
    )
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    glowAccent: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = DuramaxColors.Panel),
        border = BorderStroke(1.dp, DuramaxColors.Line)
    ) {
        val innerModifier = if (glowAccent != null) {
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glowAccent.copy(alpha = 0.09f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 1.1f),
                            radius = size.maxDimension * 0.65f
                        )
                    )
                }
                .padding(16.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(16.dp)
        }
        Column(modifier = innerModifier, content = content)
    }
}

@Composable
fun StatusPill(
    text: String,
    isWarning: Boolean = false,
    modifier: Modifier = Modifier
) {
    val fg = if (isWarning) DuramaxColors.Amber else DuramaxColors.Green
    val bg = if (isWarning) DuramaxColors.AmberWash else DuramaxColors.GreenWash
    val border = if (isWarning) DuramaxColors.Amber.copy(alpha = 0.3f) else DuramaxColors.GreenBorder
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(20.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = if (isWarning) Icons.Rounded.Warning else Icons.Rounded.Check,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun Gauge(
    label: String,
    value: Float,
    unit: String,
    max: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val targetPct = (value / max).coerceIn(0f, 1f)
    val animatedPct by animateFloatAsState(
        targetValue = targetPct,
        animationSpec = tween(durationMillis = 320),
        label = "gauge_pct"
    )
    Box(
        modifier = modifier.height(196.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            val radius = (size.minDimension / 2f) - stroke - 8.dp.toPx()
            val center = Offset(size.width / 2f, size.height / 2f + 10.dp.toPx())
            val arcSize = Size(radius * 2f, radius * 2f)
            val topLeft = Offset(center.x - radius, center.y - radius)

            drawArc(
                color = DuramaxColors.GaugeTrack,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            if (animatedPct > 0.002f) {
                drawArc(
                    color = accent.copy(alpha = 0.24f),
                    startAngle = 135f,
                    sweepAngle = 270f * animatedPct,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke + 6.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent,
                    startAngle = 135f,
                    sweepAngle = 270f * animatedPct,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
            for (i in 0..8) {
                val angle = (135f + i * (270f / 8f)) * PI / 180.0
                val rOuter = radius + stroke * 0.9f
                val rInner = radius - 6.dp.toPx()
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
                    strokeWidth = 1.5.dp.toPx()
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Text(
                text = value.format(0),
                style = MaterialTheme.typography.displayMedium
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
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
        )
    }
}

@Composable
fun MetricCard(
    pid: PidDef,
    value: Float?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val hasValue = value != null
    val v = value ?: 0f
    val warn = hasValue && pid.isWarning(v)
    val targetPct = if (hasValue) ((v - pid.min) / (pid.max - pid.min)).coerceIn(0f, 1f) else 0f
    val animatedPct by animateFloatAsState(
        targetValue = targetPct,
        animationSpec = tween(durationMillis = 350),
        label = "metric_pct"
    )
    val accent = if (warn) DuramaxColors.Amber else DuramaxColors.Cyan

    Card(
        shape = RoundedCornerShape(9.dp),
        colors = CardDefaults.cardColors(containerColor = DuramaxColors.Panel),
        border = BorderStroke(
            width = 1.dp,
            color = if (warn) DuramaxColors.Amber.copy(alpha = 0.45f) else DuramaxColors.Line
        ),
        modifier = modifier
            .fillMaxWidth()
            .let { m ->
                if (onClick != null) {
                    m.clickable(onClick = onClick).testTag("metric_card_${pid.id}")
                } else {
                    m
                }
            }
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .fillMaxHeight()
                    .background(if (warn) DuramaxColors.Amber else DuramaxColors.CyanSoft.copy(alpha = 0.7f))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 13.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pid.label.uppercase(Locale.US),
                        color = DuramaxColors.Muted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    if (warn && onClick != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(DuramaxColors.AmberWash)
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Ask Gemini AI",
                                tint = DuramaxColors.Amber,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "ASK AI",
                                color = DuramaxColors.Amber,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (hasValue) DuramaxColors.Green else DuramaxColors.Dim)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (hasValue) "LIVE" else "WAIT",
                                color = DuramaxColors.Dim,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = if (hasValue) v.format(pid.decimals) else "—",
                        style = MaterialTheme.typography.displayMedium,
                        fontSize = 34.sp,
                        color = if (warn) DuramaxColors.Amber else DuramaxColors.Text
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = pid.unit,
                        color = DuramaxColors.Muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(DuramaxColors.TrackDark)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedPct)
                            .height(3.dp)
                            .background(accent)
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
}

enum class NavTab(
    val routeKey: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    DASHBOARD("dashboard", "Dash", Icons.Rounded.Dashboard, "nav_dashboard"),
    TRANSMISSION("transmission", "Trans", Icons.Rounded.Settings, "nav_transmission"),
    DIAGNOSTICS("diagnostics", "Diag", Icons.Rounded.MonitorHeart, "nav_diagnostics"),
    ALL_DATA("data", "All data", Icons.Rounded.FormatListBulleted, "nav_all_data"),
    RECORDINGS("recordings", "Sessions", Icons.Rounded.Description, "nav_recordings")
}

@Composable
fun SidebarNavigation(
    currentTab: NavTab?,
    isConnectScreen: Boolean,
    state: ScannerState,
    onSelectTab: (NavTab) -> Unit,
    onOpenConnect: () -> Unit,
    onEditVehicle: () -> Unit,
    onDisconnect: () -> Unit
) {
    val vp = state.vehicleProfile
    Column(
        modifier = Modifier
            .width(226.dp)
            .fillMaxHeight()
            .background(DuramaxColors.Sidebar)
            .border(BorderStroke(1.dp, DuramaxColors.Line))
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp, vertical = 18.dp)
    ) {
        // Brand Mark
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(37.dp)
                    .border(1.dp, DuramaxColors.CyanSoft, RoundedCornerShape(4.dp))
                    .background(DuramaxColors.PanelHigh, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "D",
                    fontFamily = BarlowCondensed,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp,
                    color = DuramaxColors.Cyan
                )
            }
            Column {
                Text(
                    text = "DURAMAX",
                    fontFamily = BarlowCondensed,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp,
                    letterSpacing = 1.2.sp,
                    color = DuramaxColors.Text
                )
                Text(
                    text = "COMMAND",
                    color = DuramaxColors.Cyan,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.6.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Vehicle Card (clickable to configure Year/Make/Model/LB7-LMM)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(DuramaxColors.Panel)
                .border(1.dp, DuramaxColors.Line, RoundedCornerShape(8.dp))
                .clickable(onClick = onEditVehicle)
                .testTag("sidebar_vehicle_card")
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(DuramaxColors.CyanWash),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalShipping,
                    contentDescription = "Edit vehicle profile",
                    tint = DuramaxColors.Cyan,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${vp.year} ${vp.engine.shortName}",
                    color = DuramaxColors.Text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${vp.make} ${vp.model}",
                    color = DuramaxColors.Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Allison ${vp.transmissionSpeeds}-Spd",
                    color = DuramaxColors.Muted,
                    fontSize = 10.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "MONITOR",
            color = DuramaxColors.Dim,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.8.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NavTab.entries.forEach { tab ->
                val selected = !isConnectScreen && currentTab == tab
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) DuramaxColors.CyanWash else Color.Transparent)
                        .clickable { onSelectTab(tab) }
                        .testTag(tab.testTag)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) DuramaxColors.Cyan else DuramaxColors.Muted,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tab.label,
                        color = if (selected) DuramaxColors.Cyan else DuramaxColors.Muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (tab == NavTab.DIAGNOSTICS) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (state.dtcs.isEmpty()) DuramaxColors.Green else DuramaxColors.Red)
                        )
                    } else if (tab == NavTab.RECORDINGS && state.isRecording) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(DuramaxColors.Red)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Adapter Setup shortcut
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(7.dp))
                .background(if (isConnectScreen) DuramaxColors.CyanWash else Color.Transparent)
                .clickable(onClick = onOpenConnect)
                .testTag("sidebar_adapter_button")
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bluetooth,
                contentDescription = "Adapter setup",
                tint = if (isConnectScreen) DuramaxColors.Cyan else DuramaxColors.Muted,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Adapter setup",
                color = if (isConnectScreen) DuramaxColors.Cyan else DuramaxColors.Muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Connection status card
        val connected = state.connection == ConnectionState.CONNECTED
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(DuramaxColors.Panel)
                .border(1.dp, DuramaxColors.Line, RoundedCornerShape(8.dp))
                .padding(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                connected && state.demoMode -> DuramaxColors.Amber
                                connected -> DuramaxColors.Green
                                else -> DuramaxColors.Red
                            }
                        )
                )
                Column {
                    Text(
                        text = if (connected) "CONNECTED" else "DISCONNECTED",
                        color = DuramaxColors.Text,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = if (connected) state.adapterName else "No adapter",
                        color = DuramaxColors.Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { if (connected) onDisconnect() else onOpenConnect() },
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, DuramaxColors.LineBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sidebar_connection_action")
            ) {
                Text(
                    text = if (connected) "DISCONNECT" else "CONNECT",
                    color = if (connected) DuramaxColors.Muted else DuramaxColors.Cyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${vp.engine.shortName} PROFILE",
                color = DuramaxColors.Dim,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                text = "v1.0.0",
                color = DuramaxColors.Muted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
