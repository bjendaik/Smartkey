package com.bjendaik.smartkey.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bjendaik.smartkey.BuildConfig
import com.bjendaik.smartkey.autounlock.AutoUnlockConfig
import com.bjendaik.smartkey.data.AppLanguage
import com.bjendaik.smartkey.data.AppSettings
import com.bjendaik.smartkey.data.ThemePreference
import com.bjendaik.smartkey.integration.HardwareIntegrationRequirements
import com.bjendaik.smartkey.ui.components.SectionCard
import com.bjendaik.smartkey.ui.components.SettingToggleRow
import com.bjendaik.smartkey.update.DownloadState
import com.bjendaik.smartkey.update.ReleaseInfo
import com.bjendaik.smartkey.update.UpdateChannel
import com.bjendaik.smartkey.update.UpdateCheckResult
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    updateResult: UpdateCheckResult,
    downloadState: DownloadState,
    onSetSimulationMode: (Boolean) -> Unit,
    onUpdateAutoUnlockConfig: ((AutoUnlockConfig) -> AutoUnlockConfig) -> Unit,
    onSetTheme: (ThemePreference) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetUpdateChannel: (UpdateChannel) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (ReleaseInfo) -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val cfg = settings.autoUnlockConfig

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Simulation toggle
        SectionCard {
            SettingToggleRow(
                title = "Chế độ Mô phỏng (Simulation)",
                subtitle = if (settings.simulationMode) "Đang chạy giả lập an toàn, không tác động xe thật"
                else "Chế độ BLE thật (fail-closed do thiếu SDK hãng)",
                checked = settings.simulationMode,
                onCheckedChange = onSetSimulationMode
            )
        }

        // Sensitivity & Auto Unlock settings
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Tune, null, tint = colors.secondary)
                Text("Độ nhạy Auto Unlock & Chống nhầm", fontWeight = FontWeight.Bold, color = colors.onSurface)
            }
            Spacer(Modifier.height(10.dp))
            Text("Ngưỡng mở khóa: ${cfg.unlockRssiThreshold} dBm", color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Slider(
                value = cfg.unlockRssiThreshold.toFloat(),
                onValueChange = { v -> onUpdateAutoUnlockConfig { it.copy(unlockRssiThreshold = v.roundToInt()) } },
                valueRange = -87f..-40f
            )
            Text("Ngưỡng tự khóa: ${cfg.lockRssiThreshold} dBm (chênh tối thiểu ${AutoUnlockConfig.MIN_HYSTERESIS_GAP_DB} dBm)", color = colors.error, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Slider(
                value = cfg.lockRssiThreshold.toFloat(),
                onValueChange = { v -> onUpdateAutoUnlockConfig { it.copy(lockRssiThreshold = v.roundToInt()) } },
                valueRange = -95f..-48f
            )
            Text("Dwell time mở khóa: ${"%.1f".format(cfg.unlockDwellMs / 1000.0)} giây", color = colors.onSurface, fontSize = 13.sp)
            Slider(
                value = cfg.unlockDwellMs.toFloat(),
                onValueChange = { v -> onUpdateAutoUnlockConfig { it.copy(unlockDwellMs = (v / 500f).roundToInt() * 500L) } },
                valueRange = 500f..6000f
            )
            Text("Cửa sổ lọc RSSI (Moving Average): ${cfg.rssiWindowSize} mẫu", color = colors.onSurface, fontSize = 13.sp)
            Slider(
                value = cfg.rssiWindowSize.toFloat(),
                onValueChange = { v -> onUpdateAutoUnlockConfig { it.copy(rssiWindowSize = v.roundToInt()) } },
                valueRange = 1f..10f,
                steps = 8
            )
            Text("Cooldown chống lặp lại: ${cfg.cooldownMs / 1000L} giây", color = colors.onSurface, fontSize = 13.sp)
            Slider(
                value = (cfg.cooldownMs / 1000L).toFloat(),
                onValueChange = { v -> onUpdateAutoUnlockConfig { it.copy(cooldownMs = v.roundToInt() * 1000L) } },
                valueRange = 0f..60f
            )
            Spacer(Modifier.height(6.dp))
            SettingToggleRow(
                title = "Yêu cầu mở khóa màn hình",
                subtitle = "Chặn mở khóa khi điện thoại đang khóa bảo mật",
                checked = cfg.requireScreenUnlocked,
                onCheckedChange = { c -> onUpdateAutoUnlockConfig { it.copy(requireScreenUnlocked = c) } }
            )
            HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 8.dp))
            SettingToggleRow(
                title = "Tự khóa khi rời xa / mất sóng",
                subtitle = "Khóa bảo vệ sau ${cfg.lockDwellMs / 1000.0} giây ngoài ngưỡng",
                checked = cfg.autoLockEnabled,
                onCheckedChange = { c -> onUpdateAutoUnlockConfig { it.copy(autoLockEnabled = c) } }
            )
            HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 8.dp))
            SettingToggleRow(
                title = "Tự khôi phục sau khi khởi động lại máy",
                subtitle = "Khởi chạy lại dịch vụ nền khi S24 Ultra reboot",
                checked = cfg.resumeOnBoot,
                onCheckedChange = { c -> onUpdateAutoUnlockConfig { it.copy(resumeOnBoot = c) } }
            )
        }

        // Theme, Language & Samsung battery guidance
        SectionCard {
            Text("Giao diện & Ngôn ngữ", fontWeight = FontWeight.Bold, color = colors.onSurface)
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemePreference.entries.forEach { t ->
                    FilterChip(
                        selected = settings.themePreference == t,
                        onClick = { onSetTheme(t) },
                        label = { Text(t.displayName) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.language == lang,
                        onClick = { onSetLanguage(lang) },
                        label = { Text(lang.displayName) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Hướng dẫn Samsung One UI: Đặt Pin = Không hạn chế và thêm My Smartkey vào mục 'Ứng dụng không bao giờ ngủ' trong Chăm sóc thiết bị.",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.BatteryChargingFull, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Mở cài đặt pin & quyền ứng dụng")
            }
        }

        // GitHub Releases Update Checker
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.SystemUpdate, null, tint = colors.primary)
                Text("Cập nhật ứng dụng (GitHub Releases)", fontWeight = FontWeight.Bold, color = colors.onSurface)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Phiên bản hiện tại: v${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE})",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UpdateChannel.entries.forEach { ch ->
                    FilterChip(
                        selected = settings.updateChannel == ch,
                        onClick = { onSetUpdateChannel(ch) },
                        label = { Text(ch.displayName) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onCheckUpdates,
                enabled = updateResult !is UpdateCheckResult.Checking,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (updateResult is UpdateCheckResult.Checking) "Đang kiểm tra..." else "Kiểm tra cập nhật ngay")
            }

            Spacer(Modifier.height(8.dp))
            when (updateResult) {
                is UpdateCheckResult.UpToDate -> Text("Bạn đang dùng phiên bản mới nhất trên kênh ${updateResult.channel.displayName}.", color = colors.primary, fontSize = 12.sp)
                is UpdateCheckResult.Error -> Text(updateResult.message, color = colors.error, fontSize = 12.sp)
                is UpdateCheckResult.UpdateAvailable -> {
                    val rel = updateResult.release
                    Text("Đã có bản mới: ${rel.tagName} (${rel.title})", color = colors.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(rel.changelog.take(300), color = colors.onSurfaceVariant, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))
                    when (downloadState) {
                        is DownloadState.Downloading -> {
                            LinearProgressIndicator(progress = { downloadState.percent / 100f }, modifier = Modifier.fillMaxWidth())
                            Text("Đang tải APK: ${downloadState.percent}%", fontSize = 11.sp, color = colors.onSurfaceVariant)
                        }
                        is DownloadState.Verifying -> Text(downloadState.message, fontSize = 12.sp, color = colors.secondary)
                        is DownloadState.ReadyToInstall -> {
                            Text(
                                "Sẵn sàng cài đặt • SHA-256: ${if (downloadState.sha256Verified) "Hợp lệ" else "Không có file checksum"} • Chữ ký: ${if (downloadState.signatureMatched) "Khớp" else "Khác khóa ký"}",
                                fontSize = 11.sp,
                                color = if (downloadState.signatureMatched) colors.primary else colors.tertiary
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(onClick = onInstallUpdate, modifier = Modifier.fillMaxWidth()) {
                                Text("Mở xác nhận cài đặt Android")
                            }
                        }
                        is DownloadState.Failed -> Text(downloadState.reason, fontSize = 12.sp, color = colors.error)
                        DownloadState.Idle -> OutlinedButton(onClick = { onDownloadUpdate(rel) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Tải & kiểm tra APK (${rel.apkFileName ?: rel.tagName})")
                        }
                    }
                }
                else -> Unit
            }
        }

        // Verified BLE profile & missing manufacturer integration checklist
        SectionCard(borderColor = colors.primary.copy(alpha = 0.45f)) {
            Text("GATT Profile BLE đã xác minh (chỉ đọc / theo dõi)", fontWeight = FontWeight.Bold, color = colors.primary)
            Spacer(Modifier.height(6.dp))
            HardwareIntegrationRequirements.verifiedItems.forEach { item ->
                Text("✓ $item", color = colors.onSurfaceVariant, fontSize = 11.sp, modifier = Modifier.padding(vertical = 1.dp))
            }
        }

        SectionCard(borderColor = colors.tertiary.copy(alpha = 0.65f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.WarningAmber, null, tint = colors.tertiary)
                Text("Phần tích hợp phần cứng thật còn thiếu", fontWeight = FontWeight.Bold, color = colors.tertiary)
            }
            Spacer(Modifier.height(6.dp))
            HardwareIntegrationRequirements.missingItems.forEach { item ->
                Text("• $item", color = colors.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(vertical = 2.dp))
            }
        }
    }
}
