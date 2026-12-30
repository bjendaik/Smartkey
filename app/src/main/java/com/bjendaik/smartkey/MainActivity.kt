package com.bjendaik.smartkey

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bjendaik.smartkey.bluetooth.BlePermissionManager
import com.bjendaik.smartkey.data.LogCategory
import com.bjendaik.smartkey.data.LogLevel
import com.bjendaik.smartkey.service.CompanionDeviceBridge
import com.bjendaik.smartkey.ui.MySmartkeyRoot
import com.bjendaik.smartkey.ui.SmartkeyViewModel
import com.bjendaik.smartkey.ui.theme.MySmartkeyTheme

class MainActivity : ComponentActivity() {

    private val coordinator by lazy { (application as MySmartkeyApplication).coordinator }
    private val viewModel: SmartkeyViewModel by viewModels { SmartkeyViewModel.Factory(coordinator) }
    private val missingPermissionsState = mutableStateOf<List<String>>(emptyList())

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissions()
        val missing = missingPermissionsState.value
        coordinator.logStore.record(
            if (missing.isEmpty()) LogLevel.SUCCESS else LogLevel.WARNING,
            LogCategory.SYSTEM,
            if (missing.isEmpty()) "Đã cấp đủ quyền" else "Chưa cấp đủ quyền",
            if (missing.isEmpty()) "Sẵn sàng quét BLE và chạy nền." else missing.joinToString { it.substringAfterLast('.') }
        )
    }

    private val companionLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val extractedAddress = CompanionDeviceBridge.extractAssociatedAddress(result.data)
                ?: coordinator.deviceManager.registeredDevice.value?.address
            if (!extractedAddress.isNullOrBlank()) {
                coordinator.onCompanionAssociationCompleted(extractedAddress)
            } else {
                coordinator.logStore.record(
                    LogLevel.WARNING,
                    LogCategory.BLUETOOTH,
                    "CDM chưa trả địa chỉ MAC",
                    "Vui lòng chọn thiết bị từ danh sách BLE rồi nhấn Gắn CDM lại."
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshPermissions()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            MySmartkeyTheme(preference = settings.themePreference) {
                MySmartkeyRoot(
                    viewModel = viewModel,
                    missingPermissions = missingPermissionsState.value,
                    onRequestPermissions = {
                        permissionLauncher.launch(BlePermissionManager.requiredRuntimePermissions())
                    },
                    onOpenBatterySettings = { openAppDetails() },
                    onAssociateCompanion = { startCompanionAssociation() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun refreshPermissions() {
        missingPermissionsState.value = BlePermissionManager.missingPermissions(this)
    }

    private fun openAppDetails() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        runCatching { startActivity(intent) }
    }

    private fun startCompanionAssociation() {
        val address = coordinator.deviceManager.registeredDevice.value?.address
        CompanionDeviceBridge.requestAssociation(
            context = this,
            deviceAddress = address,
            matchSmartkeyServiceUuid = address.isNullOrBlank(),
            onIntentSender = { sender ->
                companionLauncher.launch(IntentSenderRequest.Builder(sender).build())
            },
            onAlreadyAssociated = { existing ->
                coordinator.onCompanionAssociationCompleted(existing)
            },
            onError = { msg ->
                coordinator.logStore.record(LogLevel.WARNING, LogCategory.BLUETOOTH, "CompanionDeviceManager", msg)
            }
        )
    }
}
