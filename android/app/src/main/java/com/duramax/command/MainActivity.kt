package com.duramax.command

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.duramax.command.obd.ConnectionState
import com.duramax.command.obd.ScannerViewModel
import com.duramax.command.ui.AllDataScreen
import com.duramax.command.ui.ConnectionScreen
import com.duramax.command.ui.DashboardScreen
import com.duramax.command.ui.DiagnosticsScreen
import com.duramax.command.ui.TransmissionScreen
import java.util.Locale

/**
 * Duramax Command — native Android OBD-II scanner for the 2008 LMM Duramax.
 *
 * Bottom navigation mirrors the web app's four pages: Dashboard, Transmission,
 * Diagnostics, All data. Connection management lives on its own screen.
 *
 * Demo mode is OFF by default. When the user turns it on, an amber DEMO
 * banner sits under the top bar on every screen, and the connection state
 * reads "DEMO" — simulated values are never shown as live adapter data.
 */
class MainActivity : ComponentActivity() {

    private val scannerViewModel: ScannerViewModel by viewModels()

    private var hasBtPermissions by mutableStateOf(false)
    private var bluetoothEnabled by mutableStateOf(false)
    private var pairedDevices by mutableStateOf<List<BluetoothDevice>>(emptyList())

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasBtPermissions = results.values.all { it }
        refreshBluetoothState()
    }

    private val enableBtLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshBluetoothState() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshPermissionState()
        setContent {
            DuramaxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DuramaxColors.Bg
                ) {
                    DuramaxApp(
                        viewModel = scannerViewModel,
                        hasBtPermissions = hasBtPermissions,
                        bluetoothEnabled = bluetoothEnabled,
                        pairedDevices = pairedDevices,
                        onRequestPermissions = ::requestBtPermissions,
                        onEnableBluetooth = ::requestEnableBluetooth,
                        onRefreshPaired = ::refreshBluetoothState
                    )
                }
            }
        }
    }

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        return manager.adapter
    }

    private fun refreshPermissionState() {
        val perms = btPermissions()
        hasBtPermissions = perms.all { p ->
            ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
        }
        refreshBluetoothState()
    }

    private fun btPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private fun requestBtPermissions() {
        permissionLauncher.launch(btPermissions())
    }

    private fun requestEnableBluetooth() {
        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    }

    @Suppress("MissingPermission")
    private fun refreshBluetoothState() {
        val adapter = bluetoothAdapter()
        bluetoothEnabled = adapter?.isEnabled == true
        pairedDevices = if (hasBtPermissions) {
            adapter?.bondedDevices
                ?.sortedBy { it.name ?: it.address }
                ?.toList()
                ?: emptyList()
        } else {
            emptyList()
        }
    }
}

@Composable
private fun DuramaxApp(
    viewModel: ScannerViewModel,
    hasBtPermissions: Boolean,
    bluetoothEnabled: Boolean,
    pairedDevices: List<BluetoothDevice>,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onRefreshPaired: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Bottom-nav glyphs mirror the web app's sidebar icons (grid, gear,
    // pulse, list). They are plain text glyphs, not emoji.
    val tabs = listOf(
        Triple("dashboard", "Dashboard", "▦"),
        Triple("transmission", "Transmission", "⚙"),
        Triple("diagnostics", "Diagnostics", "∿"),
        Triple("data", "All data", "☰")
    )

    Scaffold(
        topBar = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DuramaxColors.Bg)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LIVE VEHICLE MONITOR",
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = when (currentRoute) {
                                "transmission" -> "Transmission"
                                "diagnostics" -> "Diagnostics"
                                "data" -> "All data"
                                "connect" -> "Connect"
                                else -> "Dashboard"
                            },
                            style = androidx.compose.material3.MaterialTheme.typography.displayLarge,
                            fontSize = 26.sp
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (state.paused) "PAUSED"
                            else if (state.connection == ConnectionState.CONNECTED)
                                String.format(Locale.US, "%.1f Hz", state.sampleRateHz)
                            else "OFFLINE",
                            color = DuramaxColors.Text,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "SAMPLE RATE",
                            color = DuramaxColors.Dim,
                            fontSize = 8.sp,
                            letterSpacing = 1.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    TextButton(
                        onClick = { viewModel.setPaused(!state.paused) },
                        enabled = state.connection == ConnectionState.CONNECTED
                    ) {
                        Text(
                            text = if (state.paused) "RESUME" else "PAUSE",
                            color = DuramaxColors.Cyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                // Unmissable DEMO banner: shown on every screen while demo mode is on.
                if (state.demoMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DuramaxColors.Amber)
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "DEMO — SIMULATED DATA, NOT LIVE FROM YOUR TRUCK",
                            color = Color(0xFF001014),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.5.sp
                        )
                    }
                }
                // Offline banner, like the web app's .offline-banner.
                if (state.connection == ConnectionState.DISCONNECTED && !state.demoMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DuramaxColors.AmberWash)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Adapter disconnected — live values are frozen.",
                            color = DuramaxColors.Amber,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { navController.navigate("connect") }) {
                            Text(
                                "RECONNECT",
                                color = DuramaxColors.Amber,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = DuramaxColors.Sidebar) {
                tabs.forEach { (route, label, glyph) ->
                    val selected = currentRoute == route ||
                        (currentRoute == null && route == "dashboard")
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Text(
                                text = glyph,
                                fontSize = 18.sp,
                                color = if (selected) DuramaxColors.Cyan else DuramaxColors.Dim
                            )
                        },
                        label = {
                            Text(
                                text = label,
                                fontSize = 9.sp,
                                color = if (selected) DuramaxColors.Cyan else DuramaxColors.Dim
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = DuramaxColors.CyanWash
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(navController = navController, startDestination = "dashboard") {
                composable("dashboard") { DashboardScreen(state) }
                composable("transmission") { TransmissionScreen(state) }
                composable("diagnostics") {
                    DiagnosticsScreen(
                        state = state,
                        onScan = { viewModel.scanDtcs() },
                        onClear = { viewModel.clearDtcs() }
                    )
                }
                composable("data") { AllDataScreen(state) }
                composable("connect") {
                    ConnectionScreen(
                        state = state,
                        bluetoothEnabled = bluetoothEnabled,
                        hasBtPermissions = hasBtPermissions,
                        pairedDevices = pairedDevices,
                        onRequestPermissions = onRequestPermissions,
                        onEnableBluetooth = onEnableBluetooth,
                        onRefreshPaired = onRefreshPaired,
                        onConnectBluetooth = { device ->
                            viewModel.connectBluetooth(device)
                            navController.navigate("dashboard") {
                                popUpTo("dashboard") { inclusive = true }
                            }
                        },
                        onConnectWifi = { host, port ->
                            viewModel.connectWifi(host, port)
                            navController.navigate("dashboard") {
                                popUpTo("dashboard") { inclusive = true }
                            }
                        },
                        onDemoToggle = { viewModel.setDemoMode(it) },
                        onDisconnect = { viewModel.disconnect() }
                    )
                }
            }
            // Floating connect button when disconnected and not on the
            // connection screen already.
            if (state.connection == ConnectionState.DISCONNECTED &&
                !state.demoMode && currentRoute != "connect"
            ) {
                TextButton(
                    onClick = { navController.navigate("connect") },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                        .background(DuramaxColors.Cyan, RoundedCornerShape(7.dp))
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                ) {
                    Text(
                        "CONNECT ADAPTER",
                        color = Color(0xFF001014),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
