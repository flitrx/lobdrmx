package com.duramax.command

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.duramax.command.ai.AiDiagnosticViewModel
import com.duramax.command.obd.ConnectionState
import com.duramax.command.obd.ScannerViewModel
import com.duramax.command.ui.AiDiagnosticSheet
import com.duramax.command.ui.AllDataScreen
import com.duramax.command.ui.ConnectionScreen
import com.duramax.command.ui.DashboardScreen
import com.duramax.command.ui.DiagnosticsScreen
import com.duramax.command.ui.Eyebrow
import com.duramax.command.ui.NavTab
import com.duramax.command.ui.RecordingsScreen
import com.duramax.command.ui.SidebarNavigation
import com.duramax.command.ui.TransmissionScreen
import com.duramax.command.ui.VehicleProfileDialog
import com.duramax.command.ui.cockpitGridBackground
import com.duramax.command.ui.theme.DuramaxColors
import com.duramax.command.ui.theme.DuramaxTheme
import kotlinx.serialization.Serializable
import java.util.Locale

sealed interface AppRoute {
    @Serializable data object Dashboard : AppRoute
    @Serializable data object Transmission : AppRoute
    @Serializable data object Diagnostics : AppRoute
    @Serializable data object AllData : AppRoute
    @Serializable data object Recordings : AppRoute
    @Serializable data object Connect : AppRoute
}

class MainActivity : ComponentActivity() {

    private val scannerViewModel: ScannerViewModel by viewModels()
    private val aiDiagnosticViewModel: AiDiagnosticViewModel by viewModels()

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

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must configure App Check immediately after super.onCreate before UI or ViewModel/Firebase access.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        refreshPermissionState()
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val useSidebar = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            DuramaxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DuramaxColors.Bg
                ) {
                    DuramaxCommandApp(
                        viewModel = scannerViewModel,
                        aiViewModel = aiDiagnosticViewModel,
                        useSidebar = useSidebar,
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
        val manager = getSystemService(BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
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
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            emptyArray()
        }

    private fun requestBtPermissions() {
        val perms = btPermissions()
        if (perms.isEmpty()) {
            refreshPermissionState()
        } else {
            permissionLauncher.launch(perms)
        }
    }

    private fun requestEnableBluetooth() {
        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    }

    @SuppressLint("MissingPermission")
    private fun refreshBluetoothState() {
        val adapter = bluetoothAdapter()
        bluetoothEnabled = adapter?.isEnabled == true
        pairedDevices = if (hasBtPermissions) {
            try {
                adapter?.bondedDevices
                    ?.sortedBy { it.name ?: it.address }
                    ?.toList()
                    ?: emptyList()
            } catch (_: SecurityException) {
                emptyList()
            }
        } else {
            emptyList()
        }
    }
}

@Composable
private fun DuramaxCommandApp(
    viewModel: ScannerViewModel,
    aiViewModel: AiDiagnosticViewModel,
    useSidebar: Boolean,
    hasBtPermissions: Boolean,
    bluetoothEnabled: Boolean,
    pairedDevices: List<BluetoothDevice>,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onRefreshPaired: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sessions by viewModel.savedSessions.collectAsStateWithLifecycle()
    val aiSession by aiViewModel.state.collectAsStateWithLifecycle()
    var showVehicleDialog by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination

    val currentTab = when {
        currentDest?.hasRoute<AppRoute.Transmission>() == true -> NavTab.TRANSMISSION
        currentDest?.hasRoute<AppRoute.Diagnostics>() == true -> NavTab.DIAGNOSTICS
        currentDest?.hasRoute<AppRoute.AllData>() == true -> NavTab.ALL_DATA
        currentDest?.hasRoute<AppRoute.Recordings>() == true -> NavTab.RECORDINGS
        currentDest?.hasRoute<AppRoute.Connect>() == true -> null
        else -> NavTab.DASHBOARD
    }
    val isConnectScreen = currentDest?.hasRoute<AppRoute.Connect>() == true

    fun navigateToTab(tab: NavTab) {
        val route: AppRoute = when (tab) {
            NavTab.DASHBOARD -> AppRoute.Dashboard
            NavTab.TRANSMISSION -> AppRoute.Transmission
            NavTab.DIAGNOSTICS -> AppRoute.Diagnostics
            NavTab.ALL_DATA -> AppRoute.AllData
            NavTab.RECORDINGS -> AppRoute.Recordings
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (showVehicleDialog) {
        VehicleProfileDialog(
            current = state.vehicleProfile,
            onDismiss = { showVehicleDialog = false },
            onSave = { updated ->
                viewModel.updateVehicleProfile(updated)
                showVehicleDialog = false
            }
        )
    }

    AiDiagnosticSheet(
        session = aiSession,
        onDismiss = { aiViewModel.close() },
        onSendFollowUp = { aiViewModel.sendFollowUp(it) }
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .cockpitGridBackground()
    ) {
        if (useSidebar) {
            SidebarNavigation(
                currentTab = currentTab,
                isConnectScreen = isConnectScreen,
                state = state,
                onSelectTab = ::navigateToTab,
                onOpenConnect = {
                    navController.navigate(AppRoute.Connect) {
                        launchSingleTop = true
                    }
                },
                onEditVehicle = { showVehicleDialog = true },
                onDisconnect = { viewModel.disconnect() }
            )
        }

        Scaffold(
            modifier = Modifier.weight(1f),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DuramaxColors.Bg.copy(alpha = 0.94f))
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isConnectScreen) {
                            IconButton(
                                onClick = { navController.popBackStack() },
                                modifier = Modifier.testTag("back_from_connect_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = DuramaxColors.Text
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Eyebrow(stringResource(R.string.eyebrow_live_monitor))
                            Text(
                                text = when {
                                    isConnectScreen -> stringResource(R.string.nav_connect)
                                    currentTab == NavTab.TRANSMISSION -> stringResource(R.string.nav_transmission)
                                    currentTab == NavTab.DIAGNOSTICS -> stringResource(R.string.nav_diagnostics)
                                    currentTab == NavTab.ALL_DATA -> stringResource(R.string.nav_all_data)
                                    currentTab == NavTab.RECORDINGS -> stringResource(R.string.nav_recordings)
                                    else -> stringResource(R.string.nav_dashboard)
                                },
                                style = MaterialTheme.typography.displayLarge,
                                fontSize = 25.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (state.isRecording) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(DuramaxColors.RedWash)
                                    .border(1.dp, DuramaxColors.RedBorder, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FiberManualRecord,
                                    contentDescription = "Recording active",
                                    tint = DuramaxColors.Red,
                                    modifier = Modifier.size(10.dp)
                                )
                                Text(
                                    text = "REC",
                                    color = DuramaxColors.Red,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        // Sample Rate indicator
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            state.paused -> DuramaxColors.Amber
                                            state.connection == ConnectionState.CONNECTED -> DuramaxColors.Green
                                            else -> DuramaxColors.Dim
                                        }
                                    )
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = when {
                                        state.paused -> stringResource(R.string.status_paused)
                                        state.connection == ConnectionState.CONNECTED ->
                                            String.format(Locale.US, "%.1f Hz", state.sampleRateHz)
                                        else -> stringResource(R.string.status_offline)
                                    },
                                    color = DuramaxColors.Text,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = stringResource(R.string.status_sample_rate),
                                    color = DuramaxColors.Dim,
                                    fontSize = 8.sp,
                                    letterSpacing = 1.2.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        if (!useSidebar && !isConnectScreen) {
                            IconButton(
                                onClick = {
                                    navController.navigate(AppRoute.Connect) {
                                        launchSingleTop = true
                                    }
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(DuramaxColors.Panel)
                                    .border(1.dp, DuramaxColors.LineBright, RoundedCornerShape(7.dp))
                                    .testTag("topbar_connect_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bluetooth,
                                    contentDescription = "Adapter setup",
                                    tint = if (state.connection == ConnectionState.CONNECTED) {
                                        if (state.demoMode) DuramaxColors.Amber else DuramaxColors.Cyan
                                    } else {
                                        DuramaxColors.Muted
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }

                        OutlinedButton(
                            onClick = { viewModel.setPaused(!state.paused) },
                            enabled = state.connection == ConnectionState.CONNECTED,
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.dp, DuramaxColors.LineBright),
                            modifier = Modifier.testTag("pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (state.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                tint = if (state.connection == ConnectionState.CONNECTED) DuramaxColors.Cyan else DuramaxColors.Dim,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (state.paused) stringResource(R.string.action_resume)
                                else stringResource(R.string.action_pause),
                                color = if (state.connection == ConnectionState.CONNECTED) DuramaxColors.Cyan else DuramaxColors.Dim,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }

                    HorizontalDivider(color = DuramaxColors.Line)

                    if (state.demoMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DuramaxColors.Amber)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.banner_demo),
                                color = DuramaxColors.OnCyan,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }

                    if (state.connection == ConnectionState.DISCONNECTED && !state.demoMode && !isConnectScreen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DuramaxColors.AmberWash)
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = DuramaxColors.Amber,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.banner_offline),
                                color = DuramaxColors.Amber,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    navController.navigate(AppRoute.Connect) {
                                        launchSingleTop = true
                                    }
                                },
                                modifier = Modifier.testTag("reconnect_banner_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.action_reconnect),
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
                if (!useSidebar) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DuramaxColors.Sidebar)
                    ) {
                        HorizontalDivider(color = DuramaxColors.Line)
                        NavigationBar(
                            containerColor = DuramaxColors.Sidebar,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            NavTab.entries.forEach { tab ->
                                val selected = !isConnectScreen && currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab) },
                                    modifier = Modifier.testTag(tab.testTag),
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label,
                                            tint = if (selected) DuramaxColors.Cyan else DuramaxColors.Dim
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .let { m ->
                        if (useSidebar) m.windowInsetsPadding(WindowInsets.navigationBars) else m
                    }
            ) {
                NavHost(
                    navController = navController,
                    startDestination = AppRoute.Dashboard
                ) {
                    composable<AppRoute.Dashboard> {
                        DashboardScreen(
                            state = state,
                            onEditVehicle = { showVehicleDialog = true },
                            onToggleRecord = {
                                if (state.isRecording) viewModel.stopRecording()
                                else viewModel.startRecording()
                            },
                            onCaptureFreezeFrame = { viewModel.captureManualFreezeFrame() },
                            onOpenRecordings = {
                                navigateToTab(NavTab.RECORDINGS)
                                viewModel.clearLastSavedNotice()
                            },
                            onInquirePid = { pid, value ->
                                aiViewModel.inquireTriggeredPid(
                                    vehicle = state.vehicleProfile,
                                    pid = pid,
                                    value = value,
                                    liveValues = state.values
                                )
                            }
                        )
                    }
                    composable<AppRoute.Transmission> {
                        TransmissionScreen(
                            state = state,
                            onInquirePid = { pid, value ->
                                aiViewModel.inquireTriggeredPid(
                                    vehicle = state.vehicleProfile,
                                    pid = pid,
                                    value = value,
                                    liveValues = state.values
                                )
                            }
                        )
                    }
                    composable<AppRoute.Diagnostics> {
                        DiagnosticsScreen(
                            state = state,
                            onScan = { viewModel.scanDtcs() },
                            onClear = { viewModel.clearDtcs() },
                            onEditVehicle = { showVehicleDialog = true },
                            onSimulateDemoFault = { viewModel.triggerDemoFaultScenario() },
                            onInquireDtc = { dtc, ff ->
                                aiViewModel.inquireTriggeredDtc(
                                    vehicle = state.vehicleProfile,
                                    dtc = dtc,
                                    liveValues = state.values,
                                    freezeFrame = ff
                                )
                            },
                            onInquirePid = { pid, v, ff ->
                                aiViewModel.inquireTriggeredPid(
                                    vehicle = state.vehicleProfile,
                                    pid = pid,
                                    value = v,
                                    liveValues = state.values,
                                    freezeFrame = ff
                                )
                            }
                        )
                    }
                    composable<AppRoute.AllData> {
                        AllDataScreen(
                            state = state,
                            onInquirePid = { pid, value ->
                                aiViewModel.inquireTriggeredPid(
                                    vehicle = state.vehicleProfile,
                                    pid = pid,
                                    value = value,
                                    liveValues = state.values
                                )
                            }
                        )
                    }
                    composable<AppRoute.Recordings> {
                        RecordingsScreen(
                            state = state,
                            sessions = sessions,
                            onToggleRecord = {
                                if (state.isRecording) viewModel.stopRecording()
                                else viewModel.startRecording()
                            },
                            onCaptureFreezeFrame = { viewModel.captureManualFreezeFrame() },
                            onDeleteSession = { viewModel.deleteSession(it) },
                            onPrepareShareFile = { session, content ->
                                viewModel.writeShareableReport(session, content)
                            },
                            onInquireDtc = { dtc, ff, session ->
                                aiViewModel.inquireTriggeredDtc(
                                    vehicle = session.vehicleProfile,
                                    dtc = dtc,
                                    liveValues = ff?.values ?: session.frames.lastOrNull()?.values.orEmpty(),
                                    freezeFrame = ff
                                )
                            },
                            onInquirePid = { pid, value, ff, session ->
                                aiViewModel.inquireTriggeredPid(
                                    vehicle = session.vehicleProfile,
                                    pid = pid,
                                    value = value,
                                    liveValues = ff?.values ?: session.frames.lastOrNull()?.values.orEmpty(),
                                    freezeFrame = ff
                                )
                            }
                        )
                    }
                    composable<AppRoute.Connect> {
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
                                navController.navigate(AppRoute.Dashboard) {
                                    popUpTo(AppRoute.Dashboard) { inclusive = true }
                                }
                            },
                            onConnectWifi = { host, port ->
                                viewModel.connectWifi(host, port)
                                navController.navigate(AppRoute.Dashboard) {
                                    popUpTo(AppRoute.Dashboard) { inclusive = true }
                                }
                            },
                            onDemoToggle = { viewModel.setDemoMode(it) },
                            onDisconnect = { viewModel.disconnect() }
                        )
                    }
                }

                if (state.connection == ConnectionState.DISCONNECTED &&
                    !state.demoMode && !isConnectScreen
                ) {
                    Button(
                        onClick = {
                            navController.navigate(AppRoute.Connect) {
                                launchSingleTop = true
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DuramaxColors.Cyan,
                            contentColor = DuramaxColors.OnCyan
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp)
                            .testTag("connect_adapter_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_connect_adapter),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
