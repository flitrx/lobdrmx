package com.duramax.command.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duramax.command.obd.ConnectionState
import com.duramax.command.obd.ScannerState
import com.duramax.command.ui.theme.DuramaxColors

@SuppressLint("MissingPermission")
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
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        item {
            Eyebrow("Adapter setup")
            Text(
                text = "Connect to your truck",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Ignition should be on and the ELM327 adapter plugged into the OBD-II port.",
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
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(DuramaxColors.AmberWash)
                                .border(
                                    1.dp,
                                    DuramaxColors.Amber.copy(alpha = 0.25f),
                                    RoundedCornerShape(8.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Demo stream",
                                tint = DuramaxColors.Amber
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Demo mode",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Simulated LMM data for exploring the app. Clearly labeled DEMO everywhere.",
                                color = DuramaxColors.Muted,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = state.demoMode,
                        onCheckedChange = onDemoToggle,
                        modifier = Modifier.testTag("demo_mode_switch"),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
                            contentDescription = "Bluetooth",
                            tint = DuramaxColors.Cyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Eyebrow("Bluetooth adapter")
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Classic Bluetooth (SPP)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    when {
                        !hasBtPermissions -> {
                            Text(
                                text = "Bluetooth permission is needed to see paired ELM327 adapters.",
                                color = DuramaxColors.Muted,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onRequestPermissions,
                                shape = RoundedCornerShape(7.dp),
                                border = BorderStroke(1.dp, DuramaxColors.CyanSoft),
                                modifier = Modifier.testTag("request_bt_permission_button")
                            ) {
                                Text("GRANT BLUETOOTH PERMISSION", color = DuramaxColors.Cyan)
                            }
                        }
                        !bluetoothEnabled -> {
                            Text(
                                text = "Bluetooth is turned off.",
                                color = DuramaxColors.Muted,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onEnableBluetooth,
                                shape = RoundedCornerShape(7.dp),
                                border = BorderStroke(1.dp, DuramaxColors.CyanSoft),
                                modifier = Modifier.testTag("enable_bt_button")
                            ) {
                                Text("TURN BLUETOOTH ON", color = DuramaxColors.Cyan)
                            }
                        }
                        else -> {
                            OutlinedButton(
                                onClick = onRefreshPaired,
                                shape = RoundedCornerShape(7.dp),
                                border = BorderStroke(1.dp, DuramaxColors.LineBright),
                                modifier = Modifier.testTag("refresh_bt_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = DuramaxColors.Cyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("REFRESH PAIRED DEVICES", color = DuramaxColors.Cyan)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            if (pairedDevices.isEmpty()) {
                                Text(
                                    text = "No paired adapters found. Pair your ELM327 in Android Settings → Bluetooth first, then refresh.",
                                    color = DuramaxColors.Muted,
                                    fontSize = 12.sp
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(DuramaxColors.PanelHigh)
                                        .border(1.dp, DuramaxColors.Line, RoundedCornerShape(8.dp))
                                ) {
                                    pairedDevices.forEachIndexed { index, device ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .clickable(
                                                    enabled = state.connection != ConnectionState.CONNECTING
                                                ) { onConnectBluetooth(device) }
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = device.name ?: "Unknown adapter",
                                                color = DuramaxColors.Text,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = device.address,
                                                color = DuramaxColors.Dim,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        if (index < pairedDevices.lastIndex) {
                                            HorizontalDivider(color = DuramaxColors.Line)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Panel {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = "Wi-Fi",
                            tint = DuramaxColors.Cyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Eyebrow("Wi-Fi adapter")
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "TCP socket",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = wifiHost,
                        onValueChange = { wifiHost = it },
                        label = { Text("Adapter IP address", color = DuramaxColors.Dim) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wifi_host_input"),
                        colors = wifiFieldColors()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = wifiPort,
                        onValueChange = { wifiPort = it.filter { c -> c.isDigit() } },
                        label = { Text("Port", color = DuramaxColors.Dim) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wifi_port_input"),
                        colors = wifiFieldColors()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            onConnectWifi(
                                wifiHost.trim(),
                                wifiPort.toIntOrNull() ?: 35000
                            )
                        },
                        enabled = state.connection != ConnectionState.CONNECTING,
                        shape = RoundedCornerShape(7.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DuramaxColors.Cyan,
                            contentColor = DuramaxColors.OnCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("connect_wifi_button")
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
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = statusText, color = statusColor, fontWeight = FontWeight.Bold)
                if (state.error.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = state.error, color = DuramaxColors.Red, fontSize = 12.sp)
                }
                if (state.connection == ConnectionState.CONNECTED) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onDisconnect,
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(1.dp, DuramaxColors.LineBright),
                        modifier = Modifier.testTag("disconnect_button")
                    ) {
                        Text("DISCONNECT", color = DuramaxColors.Text)
                    }
                }
                if (state.log.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Adapter log",
                        color = DuramaxColors.Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DuramaxColors.Bg, RoundedCornerShape(6.dp))
                            .border(1.dp, DuramaxColors.Line, RoundedCornerShape(6.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        state.log.takeLast(30).forEach { line ->
                            Text(
                                text = line,
                                color = DuramaxColors.Muted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun wifiFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = DuramaxColors.CyanSoft,
    unfocusedBorderColor = DuramaxColors.Line,
    focusedTextColor = DuramaxColors.Text,
    unfocusedTextColor = DuramaxColors.Text,
    cursorColor = DuramaxColors.Cyan
)
