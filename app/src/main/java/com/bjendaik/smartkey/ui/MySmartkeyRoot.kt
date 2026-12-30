package com.bjendaik.smartkey.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bjendaik.smartkey.ui.components.StatusPill
import com.bjendaik.smartkey.ui.screens.DevicesScreen
import com.bjendaik.smartkey.ui.screens.HomeScreen
import com.bjendaik.smartkey.ui.screens.LogsScreen
import com.bjendaik.smartkey.ui.screens.SettingsScreen

private enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Trang chủ", Icons.Rounded.Home),
    DEVICES("Thiết bị", Icons.Rounded.Bluetooth),
    SETTINGS("Cài đặt", Icons.Rounded.Tune),
    LOGS("Nhật ký", Icons.Rounded.History)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MySmartkeyRoot(
    viewModel: SmartkeyViewModel,
    missingPermissions: List<String>,
    onRequestPermissions: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onAssociateCompanion: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val runtime by viewModel.runtime.collectAsStateWithLifecycle()
    val authSnapshot by viewModel.authSnapshot.collectAsStateWithLifecycle()
    val registeredDevice by viewModel.registeredDevice.collectAsStateWithLifecycle()
    val scanDevices by viewModel.scanDevices.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val simRssi by viewModel.simulatedRssi.collectAsStateWithLifecycle()
    val simScreenOff by viewModel.simulatedScreenOff.collectAsStateWithLifecycle()
    val updateResult by viewModel.updateResult.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    val colors = MaterialTheme.colorScheme

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = { Text("My Smartkey", fontWeight = FontWeight.Bold) },
                actions = {
                    Box(modifier = Modifier.padding(end = 12.dp)) {
                        StatusPill(
                            label = if (settings.simulationMode) "MÔ PHỎNG" else "BLE THẬT",
                            color = if (settings.simulationMode) colors.secondary else colors.tertiary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = colors.surface) {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (currentTab) {
                MainTab.HOME -> HomeScreen(
                    settings = settings,
                    runtime = runtime,
                    registeredDevice = registeredDevice,
                    simulatedRssi = simRssi,
                    simulatedScreenOff = simScreenOff,
                    onToggleAutoUnlock = viewModel::toggleAutoUnlock,
                    onSnooze = viewModel::snoozeAutoUnlock,
                    onManualUnlock = viewModel::manualUnlock,
                    onManualLock = viewModel::manualLock,
                    onToggleService = viewModel::toggleForegroundService,
                    onSimulatedRssiChange = viewModel::setSimulatedRssi,
                    onToggleSimScreenOff = viewModel::setSimulatedScreenOff,
                    onToggleSimAuthFail = viewModel::setSimulatedAuthFailure,
                    onToggleSimVehicleRunning = viewModel::setSimulatedVehicleRunning,
                    onRunScenario = viewModel::runScenario
                )
                MainTab.DEVICES -> DevicesScreen(
                    runtime = runtime,
                    authSnapshot = authSnapshot,
                    registeredDevice = registeredDevice,
                    scanDevices = scanDevices,
                    simulationMode = settings.simulationMode,
                    missingPermissions = missingPermissions,
                    onRequestPermissions = onRequestPermissions,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onStartScan = viewModel::startBleScan,
                    onStopScan = viewModel::stopBleScan,
                    onToggleServiceFilter = viewModel::setFilterBySmartkeyService,
                    onSubscribeTxNotify = viewModel::subscribeTxNotifications,
                    onRegisterDevice = viewModel::registerDevice,
                    onRemoveDevice = viewModel::removeRegisteredDevice,
                    onReconnect = viewModel::reconnectRegisteredDevice,
                    onAssociateCompanion = onAssociateCompanion,
                    onSaveCredentials = viewModel::saveOwnerCredentials,
                    onClearCredentials = viewModel::clearOwnerCredentials,
                    onAuthenticateNow = viewModel::authenticateNow,
                    onResetAuthLockout = viewModel::resetAuthLockoutForSimulation
                )
                MainTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    updateResult = updateResult,
                    downloadState = downloadState,
                    onSetSimulationMode = viewModel::setSimulationMode,
                    onUpdateAutoUnlockConfig = viewModel::updateAutoUnlockConfig,
                    onSetTheme = viewModel::setTheme,
                    onSetLanguage = viewModel::setLanguage,
                    onSetUpdateChannel = viewModel::setUpdateChannel,
                    onCheckUpdates = viewModel::checkForUpdates,
                    onDownloadUpdate = viewModel::downloadUpdate,
                    onInstallUpdate = { viewModel.installReadyUpdate() },
                    onOpenBatterySettings = onOpenBatterySettings
                )
                MainTab.LOGS -> LogsScreen(
                    logs = logs,
                    onExportText = viewModel::exportLogsText,
                    onClearLogs = viewModel::clearLogs
                )
            }
        }
    }
}
