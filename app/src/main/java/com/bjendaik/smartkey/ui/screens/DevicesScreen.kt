package com.bjendaik.smartkey.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bjendaik.smartkey.bluetooth.BleConnectionState
import com.bjendaik.smartkey.bluetooth.BleScanDevice
import com.bjendaik.smartkey.bluetooth.SmartkeyBleProfile
import com.bjendaik.smartkey.device.RegisteredDevice
import com.bjendaik.smartkey.security.AuthSessionState
import com.bjendaik.smartkey.security.AuthUiSnapshot
import com.bjendaik.smartkey.service.RuntimeSnapshot
import com.bjendaik.smartkey.ui.components.SectionCard
import com.bjendaik.smartkey.ui.components.StatusPill

@Composable
fun DevicesScreen(
    runtime: RuntimeSnapshot,
    authSnapshot: AuthUiSnapshot,
    registeredDevice: RegisteredDevice?,
    scanDevices: List<BleScanDevice>,
    simulationMode: Boolean,
    missingPermissions: List<String>,
    onRequestPermissions: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onToggleServiceFilter: (Boolean) -> Unit,
    onSubscribeTxNotify: () -> Unit,
    onRegisterDevice: (BleScanDevice) -> Unit,
    onRemoveDevice: () -> Unit,
    onReconnect: () -> Unit,
    onAssociateCompanion: () -> Unit,
    onSaveCredentials: (String, String) -> Result<Unit>,
    onClearCredentials: () -> Unit,
    onAuthenticateNow: () -> Unit,
    onResetAuthLockout: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var showCredentialDialog by remember { mutableStateOf(false) }

    if (showCredentialDialog) {
        OwnerCredentialsDialog(
            onDismiss = { showCredentialDialog = false },
            onSave = { acc, pin ->
                val res = onSaveCredentials(acc, pin)
                if (res.isSuccess) showCredentialDialog = false
                res
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Owner authentication card (Android Keystore AES-GCM)
        SectionCard(
            borderColor = when (authSnapshot.state) {
                AuthSessionState.AUTHENTICATED -> colors.primary.copy(alpha = 0.6f)
                AuthSessionState.LOCKED_OUT, AuthSessionState.FAILED -> colors.error.copy(alpha = 0.7f)
                AuthSessionState.NOT_CONFIGURED, AuthSessionState.SESSION_EXPIRED -> colors.tertiary.copy(alpha = 0.7f)
                else -> colors.outline
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Key, null, tint = colors.primary)
                    Text("Xác thực chủ xe", fontWeight = FontWeight.Bold, color = colors.onSurface, fontSize = 15.sp)
                }
                StatusPill(
                    label = authSnapshot.state.displayName,
                    color = when (authSnapshot.state) {
                        AuthSessionState.AUTHENTICATED -> colors.primary
                        AuthSessionState.LOCKED_OUT, AuthSessionState.FAILED -> colors.error
                        AuthSessionState.NOT_CONFIGURED, AuthSessionState.SESSION_EXPIRED -> colors.tertiary
                        else -> colors.onSurfaceVariant
                    }
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (authSnapshot.hasStoredCredentials) {
                    "Đã lưu tài khoản ${authSnapshot.maskedAccount ?: "***"} & PIN mã hóa trong Android Keystore (AES-GCM)."
                } else {
                    "Chưa lưu tài khoản và mã PIN. Mọi dữ liệu chỉ lưu mã hóa cục bộ, không ghi log."
                },
                color = colors.onSurfaceVariant,
                fontSize = 12.sp
            )
            if (authSnapshot.failedAttempts > 0) {
                val lockSec = authSnapshot.lockoutRemainingSec()
                Text(
                    if (lockSec > 0) "Tạm khóa thử lại: ${lockSec}s (sai ${authSnapshot.failedAttempts} lần)"
                    else "Số lần xác thực sai liên tiếp: ${authSnapshot.failedAttempts}/${authSnapshot.maxAttemptsBeforeLockout}",
                    color = colors.error,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Text(authSnapshot.lastMessage, color = colors.onSurfaceVariant, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showCredentialDialog = true }, modifier = Modifier.weight(1f)) {
                    Text(if (authSnapshot.hasStoredCredentials) "Cập nhật PIN" else "Nhập tài khoản/PIN", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onAuthenticateNow,
                    enabled = registeredDevice != null && authSnapshot.lockoutRemainingSec() == 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Xác thực ngay", fontSize = 12.sp)
                }
            }
            if (authSnapshot.hasStoredCredentials || (simulationMode && authSnapshot.failedAttempts > 0)) {
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (authSnapshot.hasStoredCredentials) {
                        TextButton(onClick = onClearCredentials) {
                            Text("Xóa thông tin xác thực", color = colors.error, fontSize = 11.sp)
                        }
                    }
                    if (simulationMode && authSnapshot.failedAttempts > 0) {
                        TextButton(onClick = onResetAuthLockout) {
                            Text("Đặt lại bộ đếm (mô phỏng)", fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Permissions & S24 Ultra Battery card
        SectionCard(borderColor = if (missingPermissions.isEmpty()) colors.primary.copy(alpha = 0.45f) else colors.tertiary.copy(alpha = 0.7f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (missingPermissions.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    null,
                    tint = if (missingPermissions.isEmpty()) colors.primary else colors.tertiary
                )
                Text(
                    if (missingPermissions.isEmpty()) "Quyền Bluetooth & Thông báo đã sẵn sàng"
                    else "Còn thiếu ${missingPermissions.size} quyền bắt buộc",
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    fontSize = 14.sp
                )
            }
            if (missingPermissions.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(missingPermissions.joinToString("\n") { "• ${it.substringAfterLast('.')}" }, color = colors.onSurfaceVariant, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                    Text("Cấp quyền ngay")
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.BatteryChargingFull, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Cấu hình pin Không hạn chế (Samsung One UI)", fontSize = 12.sp)
            }
        }

        // Registered device, live RSSI, CDM, & GATT Profile validation card
        SectionCard {
            Text("Thiết bị đã đăng ký", fontWeight = FontWeight.Bold, color = colors.onSurface, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            if (registeredDevice != null) {
                Text(registeredDevice.vehicleName, color = colors.primary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "${registeredDevice.displayName} • ${registeredDevice.address}",
                    color = colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        label = if (registeredDevice.companionAssociated) "Đã gắn CDM" else "Chưa gắn CDM",
                        color = if (registeredDevice.companionAssociated) colors.primary else colors.onSurfaceVariant
                    )
                    StatusPill(
                        label = runtime.smoothedRssi?.let { "RSSI $it dBm (lọc)" }
                            ?: runtime.rawRssi?.let { "RSSI $it dBm" }
                            ?: "RSSI --",
                        color = if (runtime.rawRssi != null) colors.secondary else colors.onSurfaceVariant
                    )
                }
                if (runtime.rawRssi != null) {
                    val ageSec = if (runtime.lastRssiTimestampMs > 0L) {
                        ((System.currentTimeMillis() - runtime.lastRssiTimestampMs) / 1000L).coerceAtLeast(0L)
                    } else 0L
                    Text(
                        "RSSI thô: ${runtime.rawRssi} dBm • Lọc: ${runtime.smoothedRssi ?: runtime.rawRssi} dBm • Cập nhật ${ageSec}s trước",
                        color = colors.onSurfaceVariant,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Text(
                    "CDM: ${runtime.cdmStatusMessage}",
                    color = colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )

                // Verified GATT Profile check results
                val validation = runtime.profileValidation
                if (validation != null) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = colors.outline)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            if (validation.isCompleteMatch) Icons.Rounded.Verified else Icons.Rounded.WarningAmber,
                            null,
                            tint = if (validation.isCompleteMatch) colors.primary else colors.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            if (validation.isCompleteMatch) "Đã khớp đầy đủ GATT profile Smartkey"
                            else "GATT profile chưa khớp đầy đủ",
                            color = if (validation.isCompleteMatch) colors.primary else colors.tertiary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    ProfileCheckLine("Service (${SmartkeyBleProfile.SERVICE_UUID_STRING.take(8)}…)", validation.hasService)
                    ProfileCheckLine("RX Write (${SmartkeyBleProfile.RX_CHAR_UUID_STRING.take(8)}…)", validation.rxWritable)
                    ProfileCheckLine("TX Notify (${SmartkeyBleProfile.TX_CHAR_UUID_STRING.take(8)}…)", validation.txNotifiable)
                    ProfileCheckLine("CCCD Descriptor (0x2902)", validation.hasTxCccd)

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onSubscribeTxNotify,
                        enabled = validation.txNotifiable && validation.hasTxCccd,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (runtime.txNotifySubscribed) "Đang lắng nghe TX (${runtime.txNotificationCount} gói • chỉ đọc)"
                            else "Đăng ký TX Notify (chẩn đoán, không ghi RX)",
                            fontSize = 11.sp
                        )
                    }
                } else if (runtime.gattServices.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Đã khám phá ${runtime.gattServices.size} GATT Service.", color = colors.secondary, fontSize = 12.sp)
                }

                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onReconnect, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Kết nối lại", fontSize = 12.sp)
                    }
                    if (!simulationMode) {
                        OutlinedButton(onClick = onAssociateCompanion, modifier = Modifier.weight(1f)) {
                            Text(if (registeredDevice.companionAssociated) "Bật lại CDM" else "Gắn CDM", fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(
                        onClick = onRemoveDevice,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                Text("Chưa có thiết bị nào được đăng ký. Quét BLE và tự chọn thiết bị của bạn.", color = colors.onSurfaceVariant, fontSize = 13.sp)
            }
        }

        // BLE scanner card with Service UUID filter toggle
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Quét thiết bị BLE", fontWeight = FontWeight.Bold, color = colors.onSurface, fontSize = 15.sp)
                if (runtime.connectionState == BleConnectionState.SCANNING) {
                    OutlinedButton(onClick = onStopScan) {
                        Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Dừng")
                    }
                } else {
                    Button(onClick = onStartScan) {
                        Icon(Icons.AutoMirrored.Rounded.BluetoothSearching, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Quét BLE")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !runtime.filterBySmartkeyService,
                    onClick = { onToggleServiceFilter(false) },
                    label = { Text("Tất cả (ưu tiên SA-BLE-)", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = runtime.filterBySmartkeyService,
                    onClick = { onToggleServiceFilter(true) },
                    label = { Text("Lọc Service UUID", fontSize = 11.sp) }
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Service UUID: ${SmartkeyBleProfile.SERVICE_UUID_STRING}",
                color = colors.onSurfaceVariant,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.height(10.dp))
            if (scanDevices.isEmpty()) {
                Text("Nhấn Quét BLE để tìm thiết bị quảng bá.", color = colors.onSurfaceVariant, fontSize = 12.sp)
            } else {
                scanDevices.forEachIndexed { idx, device ->
                    if (idx > 0) HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(device.name, color = colors.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                if (device.matchesServiceUuid) {
                                    StatusPill("Khớp UUID", colors.primary)
                                } else if (device.matchesNamePrefix) {
                                    StatusPill("SA-BLE", colors.secondary)
                                }
                            }
                            Text(
                                "${device.address} • ${device.rssi} dBm",
                                color = colors.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (device.isRegistered) {
                            StatusPill("Đã chọn", colors.primary)
                        } else {
                            TextButton(onClick = { onRegisterDevice(device) }) {
                                Text("Chọn")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerCredentialsDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Result<Unit>
) {
    var account by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thông tin xác thực chủ xe") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Tài khoản & mã PIN được mã hóa ngay trên thiết bị bằng Android Keystore (AES-GCM). Không gửi ra Internet, không ghi vào nhật ký.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = account,
                    onValueChange = { account = it; errorMsg = null },
                    label = { Text("Tài khoản") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it; errorMsg = null },
                    label = { Text("Mã PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val res = onSave(account, pin)
                if (res.isFailure) {
                    errorMsg = res.exceptionOrNull()?.message ?: "Không thể lưu thông tin xác thực."
                }
            }) {
                Text("Lưu mã hóa")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun ProfileCheckLine(label: String, ok: Boolean) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = "${if (ok) "✓" else "✗"} $label",
        color = if (ok) colors.primary else colors.error,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace
    )
}
