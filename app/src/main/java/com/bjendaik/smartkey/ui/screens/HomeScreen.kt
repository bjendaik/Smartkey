package com.bjendaik.smartkey.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bjendaik.smartkey.bluetooth.BleConnectionState
import com.bjendaik.smartkey.data.AppSettings
import com.bjendaik.smartkey.device.RegisteredDevice
import com.bjendaik.smartkey.device.VehicleProtectionState
import com.bjendaik.smartkey.security.AuthSessionState
import com.bjendaik.smartkey.service.RuntimeSnapshot
import com.bjendaik.smartkey.testing.SimulationScenario
import com.bjendaik.smartkey.ui.components.SectionCard
import com.bjendaik.smartkey.ui.components.SettingToggleRow
import com.bjendaik.smartkey.ui.components.StatusPill
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    settings: AppSettings,
    runtime: RuntimeSnapshot,
    registeredDevice: RegisteredDevice?,
    simulatedRssi: Int?,
    simulatedScreenOff: Boolean,
    onToggleAutoUnlock: (Boolean) -> Unit,
    onSnooze: (Int) -> Unit,
    onManualUnlock: () -> Unit,
    onManualLock: () -> Unit,
    onToggleService: (Boolean) -> Unit,
    onSimulatedRssiChange: (Int?) -> Unit,
    onToggleSimScreenOff: (Boolean) -> Unit,
    onToggleSimAuthFail: (Boolean) -> Unit,
    onToggleSimVehicleRunning: (Boolean) -> Unit,
    onRunScenario: (SimulationScenario) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isUnlocked = runtime.protectionState == VehicleProtectionState.UNLOCKED_READY
    val accent by animateColorAsState(
        targetValue = when {
            runtime.authState == AuthSessionState.NOT_CONFIGURED -> colors.tertiary
            runtime.authState == AuthSessionState.FAILED -> colors.error
            runtime.protectionState == VehicleProtectionState.RUNNING -> colors.tertiary
            isUnlocked -> colors.primary
            runtime.connectionState == BleConnectionState.CONNECTED -> colors.secondary
            else -> colors.onSurfaceVariant
        },
        label = "statusAccent"
    )
    val cfg = settings.autoUnlockConfig
    val isSnoozed = cfg.isSnoozed()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!runtime.adapterAuthorized) {
            SectionCard(borderColor = colors.tertiary.copy(alpha = 0.7f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = colors.tertiary)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Chưa tích hợp giao thức hãng", color = colors.tertiary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Chế độ BLE thật chỉ đọc RSSI & dịch vụ GATT chẩn đoán. Mọi lệnh mở khóa đều bị chặn an toàn cho tới khi có SDK/giao thức chính thức.",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // Hero vehicle card
        SectionCard(borderColor = accent.copy(alpha = 0.45f)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = runtime.connectionState.displayName,
                        color = if (runtime.connectionState == BleConnectionState.CONNECTED) colors.secondary else colors.onSurfaceVariant,
                        icon = if (runtime.connectionState == BleConnectionState.CONNECTED) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth
                    )
                    StatusPill(
                        label = runtime.authState.displayName,
                        color = when (runtime.authState) {
                            AuthSessionState.AUTHENTICATED -> colors.primary
                            AuthSessionState.FAILED -> colors.error
                            AuthSessionState.NOT_CONFIGURED -> colors.tertiary
                            else -> colors.onSurfaceVariant
                        },
                        icon = Icons.Rounded.VerifiedUser
                    )
                }

                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.24f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = runtime.protectionState.displayName,
                            tint = accent,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Text(
                    text = registeredDevice?.vehicleName ?: "Chưa đăng ký xe",
                    color = colors.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                )
                Text(
                    text = runtime.protectionState.displayName,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceVariant)
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricCol("RSSI lọc", runtime.smoothedRssi?.let { "$it dBm" } ?: "--")
                    MetricCol("Vùng", runtime.proximityZone.displayName)
                    MetricCol("Chờ an toàn", if (runtime.cooldownRemainingSec > 0) "${runtime.cooldownRemainingSec}s" else "Sẵn sàng")
                }

                if (runtime.dwellProgress > 0f && runtime.dwellProgress < 1f) {
                    LinearProgressIndicator(
                        progress = { runtime.dwellProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = colors.primary,
                        trackColor = colors.outline
                    )
                }

                Text(runtime.statusMessage, color = colors.onSurfaceVariant, fontSize = 12.sp)
            }
        }

        // One-handed quick actions
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onManualUnlock,
                enabled = registeredDevice != null && runtime.adapterAuthorized,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.LockOpen, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (settings.simulationMode) "Mở (Mô phỏng)" else "Mở khóa", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onManualLock,
                enabled = registeredDevice != null && runtime.adapterAuthorized,
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Khóa bảo vệ", fontWeight = FontWeight.Bold)
            }
        }

        // Auto Unlock + Background Service controls
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto Unlock", fontWeight = FontWeight.Bold, color = colors.onSurface)
                    Text(
                        if (isSnoozed) "Đang tạm dừng (Snooze)"
                        else "Mở: ${cfg.unlockRssiThreshold} dBm • Khóa: ${cfg.lockRssiThreshold} dBm",
                        color = if (isSnoozed) colors.tertiary else colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Switch(checked = cfg.enabled, onCheckedChange = onToggleAutoUnlock)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = colors.outline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dịch vụ chạy nền (màn hình tắt)", fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                    Text(
                        if (runtime.serviceRunning) "connectedDevice Foreground Service đang chạy"
                        else "Đang dừng — bật để giám sát nền trên S24 Ultra",
                        color = if (runtime.serviceRunning) colors.primary else colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Switch(checked = runtime.serviceRunning, onCheckedChange = onToggleService)
            }

            Spacer(Modifier.height(10.dp))
            if (isSnoozed) {
                OutlinedButton(onClick = { onSnooze(0) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tiếp tục Auto Unlock")
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onSnooze(30) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.PauseCircleOutline, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tạm dừng 30p", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { onSnooze(120) }, modifier = Modifier.weight(1f)) {
                        Text("Tạm dừng 2h", fontSize = 12.sp)
                    }
                }
            }
        }

        // Simulation lab
        if (settings.simulationMode) {
            SectionCard(borderColor = colors.secondary.copy(alpha = 0.55f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Science, null, tint = colors.secondary)
                    Text("Chế độ Mô phỏng (Không tác động xe thật)", fontWeight = FontWeight.Bold, color = colors.secondary)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "RSSI giả lập: ${simulatedRssi?.let { "$it dBm" } ?: "Mất sóng"}",
                    color = colors.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = (simulatedRssi ?: -102).toFloat(),
                    onValueChange = { onSimulatedRssiChange(it.roundToInt()) },
                    valueRange = -102f..-38f
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SimulationScenario.entries.forEach { sc ->
                        AssistChip(onClick = { onRunScenario(sc) }, label = { Text(sc.displayName) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                SettingToggleRow(
                    title = "Giả lập màn hình tắt/khóa",
                    subtitle = "Kiểm tra điều kiện an toàn khi điện thoại trong túi",
                    checked = simulatedScreenOff,
                    onCheckedChange = onToggleSimScreenOff
                )
                Spacer(Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Giả lập xe đang vận hành",
                    subtitle = "Engine phải chặn tuyệt đối lệnh Auto Unlock",
                    checked = settings.simulateVehicleRunning,
                    onCheckedChange = onToggleSimVehicleRunning
                )
                Spacer(Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Giả lập xác thực thất bại",
                    subtitle = "Đảm bảo giữ trạng thái khóa an toàn khi lỗi xác thực",
                    checked = settings.simulateAuthFailure,
                    onCheckedChange = onToggleSimAuthFail
                )
            }
        }
    }
}

@Composable
private fun MetricCol(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}
