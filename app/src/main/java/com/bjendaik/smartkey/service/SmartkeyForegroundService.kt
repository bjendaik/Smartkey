package com.bjendaik.smartkey.service

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.bjendaik.smartkey.MainActivity
import com.bjendaik.smartkey.MySmartkeyApplication
import com.bjendaik.smartkey.R
import com.bjendaik.smartkey.bluetooth.BlePermissionManager
import com.bjendaik.smartkey.data.LogCategory
import com.bjendaik.smartkey.data.LogLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SmartkeyForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var receiverRegistered = false
    private val coordinator by lazy { (application as MySmartkeyApplication).coordinator }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                        BluetoothAdapter.STATE_ON -> coordinator.onBluetoothStateChanged(true)
                        BluetoothAdapter.STATE_OFF -> coordinator.onBluetoothStateChanged(false)
                    }
                }
                Intent.ACTION_SCREEN_OFF -> coordinator.onScreenStateChanged(screenOn = false, deviceLocked = true)
                Intent.ACTION_SCREEN_ON -> {
                    val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                    val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                    coordinator.onScreenStateChanged(pm?.isInteractive ?: true, km?.isKeyguardLocked ?: true)
                }
                Intent.ACTION_USER_PRESENT -> coordinator.onScreenStateChanged(screenOn = true, deviceLocked = false)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        registerReceivers()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                coordinator.setServiceRunning(false)
                coordinator.logStore.record(LogLevel.INFO, LogCategory.SYSTEM, "Dừng dịch vụ nền", "Người dùng đã tạm dừng dịch vụ.")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE_30M -> {
                coordinator.snoozeAutoUnlock(30)
                refreshNotification()
                return START_STICKY
            }
            ACTION_MANUAL_LOCK -> {
                coordinator.manualLock()
                refreshNotification()
                return START_STICKY
            }
            else -> {
                startForegroundSafely()
                startMonitorLoop()
                return START_STICKY
            }
        }
    }

    private fun startForegroundSafely() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasBt = BlePermissionManager.hasConnectPermission(this) || BlePermissionManager.hasScanPermission(this)
            if (!hasBt) {
                coordinator.logStore.record(
                    LogLevel.WARNING,
                    LogCategory.SAFETY,
                    "Thiếu quyền Bluetooth cho FGS",
                    "Android 14+ yêu cầu cấp BLUETOOTH_CONNECT/SCAN trước khi chạy connectedDevice."
                )
                stopSelf()
                return
            }
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        coordinator.setServiceRunning(true)
        coordinator.logStore.record(
            LogLevel.SUCCESS,
            LogCategory.SYSTEM,
            "Dịch vụ nền đã khởi chạy",
            "Foreground Service (type=connectedDevice) đang hoạt động."
        )
    }

    private fun startMonitorLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            var count = 0
            while (isActive) {
                coordinator.onMonitorTick()
                count++
                if (count % 3 == 0) refreshNotification()
                delay(700L) // Balanced battery-conscious cadence
            }
        }
    }

    private fun buildNotification(): Notification {
        val r = coordinator.runtime.value
        val s = coordinator.settingsRepo.current()
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pauseServiceIntent = PendingIntent.getService(
            this, 1, Intent(this, SmartkeyForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozeIntent = PendingIntent.getService(
            this, 2, Intent(this, SmartkeyForegroundService::class.java).apply { action = ACTION_SNOOZE_30M },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val modeLabel = if (s.simulationMode) "[Mô phỏng]" else "[BLE thật]"
        val rssiText = r.smoothedRssi?.let { "$it dBm" } ?: "--"
        val summary = "$modeLabel ${r.connectionState.displayName} • RSSI $rssiText"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("My Smartkey đang chạy nền")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$summary\n${r.statusMessage}"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "Tạm tắt 30p", snoozeIntent)
            .addAction(0, "Tạm dừng DV", pauseServiceIntent)
            .build()
    }

    private fun refreshNotification() {
        if (!BlePermissionManager.hasNotificationPermission(this)) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun registerReceivers() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        receiverRegistered = true
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(receiver) }
            receiverRegistered = false
        }
        coordinator.setServiceRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "smartkey_ble_monitor_v1"
        const val NOTIFICATION_ID = 2027
        const val ACTION_START = "com.bjendaik.smartkey.action.START"
        const val ACTION_STOP = "com.bjendaik.smartkey.action.STOP"
        const val ACTION_SNOOZE_30M = "com.bjendaik.smartkey.action.SNOOZE_30M"
        const val ACTION_MANUAL_LOCK = "com.bjendaik.smartkey.action.MANUAL_LOCK"
    }
}
