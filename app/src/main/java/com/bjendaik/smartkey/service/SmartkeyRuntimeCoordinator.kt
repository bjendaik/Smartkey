package com.bjendaik.smartkey.service

import android.app.KeyguardManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.bjendaik.smartkey.BuildConfig
import com.bjendaik.smartkey.autounlock.AutoUnlockConfig
import com.bjendaik.smartkey.autounlock.AutoUnlockDecision
import com.bjendaik.smartkey.autounlock.AutoUnlockEngine
import com.bjendaik.smartkey.autounlock.ProximityZone
import com.bjendaik.smartkey.autounlock.RssiFilter
import com.bjendaik.smartkey.bluetooth.BleConnectionState
import com.bjendaik.smartkey.bluetooth.BleGattClient
import com.bjendaik.smartkey.bluetooth.BlePermissionManager
import com.bjendaik.smartkey.bluetooth.BleScanDevice
import com.bjendaik.smartkey.bluetooth.BleScannerEngine
import com.bjendaik.smartkey.bluetooth.BleServiceSummary
import com.bjendaik.smartkey.bluetooth.ProfileValidationResult
import com.bjendaik.smartkey.bluetooth.SmartkeyBleProfile
import com.bjendaik.smartkey.data.ActivityLogStore
import com.bjendaik.smartkey.data.AppLanguage
import com.bjendaik.smartkey.data.AppSettings
import com.bjendaik.smartkey.data.LogCategory
import com.bjendaik.smartkey.data.LogLevel
import com.bjendaik.smartkey.data.SettingsRepository
import com.bjendaik.smartkey.data.ThemePreference
import com.bjendaik.smartkey.device.DeviceManager
import com.bjendaik.smartkey.device.HardwareStatusSnapshot
import com.bjendaik.smartkey.device.RegisteredDevice
import com.bjendaik.smartkey.device.VehicleProtectionState
import com.bjendaik.smartkey.integration.HardwareResult
import com.bjendaik.smartkey.integration.ProtocolHardwareAdapter
import com.bjendaik.smartkey.integration.ProtocolTransportCoordinator
import com.bjendaik.smartkey.integration.SmartkeyHardwareAdapter
import com.bjendaik.smartkey.security.AuthResult
import com.bjendaik.smartkey.security.AuthSessionState
import com.bjendaik.smartkey.security.AuthUiSnapshot
import com.bjendaik.smartkey.security.AuthenticationManager
import com.bjendaik.smartkey.security.KeystoreCredentialStore
import com.bjendaik.smartkey.testing.SimulatedSmartkeyAdapter
import com.bjendaik.smartkey.testing.SimulationScenario
import com.bjendaik.smartkey.testing.SimulationScenarioRunner
import com.bjendaik.smartkey.update.ApkUpdateDownloader
import com.bjendaik.smartkey.update.DownloadState
import com.bjendaik.smartkey.update.GitHubUpdateChecker
import com.bjendaik.smartkey.update.ReleaseInfo
import com.bjendaik.smartkey.update.UpdateChannel
import com.bjendaik.smartkey.update.UpdateCheckResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RuntimeSnapshot(
    val connectionState: BleConnectionState = BleConnectionState.DISCONNECTED,
    val authState: AuthSessionState = AuthSessionState.UNAUTHENTICATED,
    val protectionState: VehicleProtectionState = VehicleProtectionState.UNKNOWN,
    val proximityZone: ProximityZone = ProximityZone.OUT_OF_RANGE,
    val rawRssi: Int? = null,
    val smoothedRssi: Int? = null,
    val dwellProgress: Float = 0f,
    val cooldownRemainingSec: Int = 0,
    val serviceRunning: Boolean = false,
    val bluetoothEnabled: Boolean = true,
    val isScreenOn: Boolean = true,
    val isDeviceLocked: Boolean = false,
    val adapterAuthorized: Boolean = false,
    val adapterSummary: String = "",
    val statusSnapshot: HardwareStatusSnapshot? = null,
    val gattServices: List<BleServiceSummary> = emptyList(),
    val profileValidation: ProfileValidationResult? = null,
    val txNotifySubscribed: Boolean = false,
    val txNotificationCount: Int = 0,
    val lastTxByteCount: Int? = null,
    val lastRssiTimestampMs: Long = 0L,
    val cdmStatusMessage: String = "Chưa gắn CompanionDeviceManager",
    val filterBySmartkeyService: Boolean = false,
    val statusMessage: String = "Sẵn sàng"
)

class SmartkeyRuntimeCoordinator(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsRepo = SettingsRepository(appContext, BuildConfig.SIMULATION_DEFAULT)
    val deviceManager = DeviceManager(settingsRepo)
    val logStore = ActivityLogStore(appContext)
    val credentialStore = KeystoreCredentialStore(appContext)
    val authManager = AuthenticationManager(credentialStore)
    val authSnapshot: StateFlow<AuthUiSnapshot> = authManager.snapshot
    val updateChecker = GitHubUpdateChecker(BuildConfig.RELEASES_API_URL)
    val updateDownloader = ApkUpdateDownloader(appContext)

    private val simulatedAdapter = SimulatedSmartkeyAdapter()
    private val protocolTransport = ProtocolTransportCoordinator(
        writeRxFrame = {
            // SAFETY: No unverified or unauthorized bytes are ever written to BLE RX (66400002).
            false
        }
    )
    private val realProtocolAdapter = ProtocolHardwareAdapter(
        protocolSpec = null,
        authManager = authManager,
        transport = protocolTransport,
        allowSimulationSpec = false
    )
    private val autoUnlockEngine = AutoUnlockEngine()
    private val liveRssiFilter = RssiFilter()

    private val _runtime = MutableStateFlow(RuntimeSnapshot())
    val runtime: StateFlow<RuntimeSnapshot> = _runtime.asStateFlow()

    private val _scanDevices = MutableStateFlow<List<BleScanDevice>>(emptyList())
    val scanDevices: StateFlow<List<BleScanDevice>> = _scanDevices.asStateFlow()

    private val _simulatedRssi = MutableStateFlow<Int?>(-88)
    val simulatedRssi: StateFlow<Int?> = _simulatedRssi.asStateFlow()

    private val _simulatedScreenOff = MutableStateFlow(false)
    val simulatedScreenOff: StateFlow<Boolean> = _simulatedScreenOff.asStateFlow()

    private val _updateResult = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val updateResult: StateFlow<UpdateCheckResult> = _updateResult.asStateFlow()

    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    private var scenarioJob: Job? = null
    private var simLoopJob: Job? = null
    private var isExecutingCommand = false
    private var reconnectBackoffMs = 2_000L
    private var nextReconnectAtMs = 0L
    private var lastBlockedLogAtMs = 0L
    private var lastRealRssi: Int? = null
    private var lastRealRssiAtMs: Long = 0L

    private val scanner = BleScannerEngine(
        context = appContext,
        onDeviceDiscovered = { d -> onDeviceFound(d) },
        onError = { err ->
            logStore.record(LogLevel.ERROR, LogCategory.BLUETOOTH, "Lỗi quét BLE", err)
            _runtime.update {
                it.copy(
                    connectionState = if (it.connectionState == BleConnectionState.SCANNING) BleConnectionState.DISCONNECTED else it.connectionState,
                    statusMessage = err
                )
            }
        }
    )

    private val gattClient = BleGattClient(
        context = appContext,
        onStateChanged = { state, address -> onGattStateChanged(state, address) },
        onRssiRead = { rssi ->
            val now = System.currentTimeMillis()
            lastRealRssi = rssi
            lastRealRssiAtMs = now
            liveRssiFilter.setWindowSize(settingsRepo.current().autoUnlockConfig.rssiWindowSize)
            val smoothed = liveRssiFilter.push(rssi)
            _runtime.update {
                it.copy(
                    rawRssi = rssi,
                    smoothedRssi = smoothed,
                    lastRssiTimestampMs = now
                )
            }
        },
        onServicesDiscovered = { services, validation ->
            _runtime.update {
                it.copy(
                    gattServices = services,
                    profileValidation = validation,
                    statusMessage = validation.summary
                )
            }
            logStore.record(
                if (validation.isCompleteMatch) LogLevel.SUCCESS else LogLevel.WARNING,
                LogCategory.BLUETOOTH,
                if (validation.isCompleteMatch) "Khớp GATT profile Smartkey" else "GATT profile chưa đầy đủ",
                validation.summary
            )
        },
        onNotificationReceived = { uuid, bytes ->
            if (uuid.toString().equals(SmartkeyBleProfile.TX_CHAR_UUID_STRING, ignoreCase = true)) {
                protocolTransport.onTxBytesReceived(bytes)
            }
            _runtime.update {
                it.copy(
                    txNotificationCount = it.txNotificationCount + 1,
                    lastTxByteCount = bytes.size
                )
            }
            logStore.record(
                LogLevel.INFO,
                LogCategory.BLUETOOTH,
                "Nhận TX notification (chẩn đoán)",
                "Characteristic ${uuid.toString().take(8)}… (${bytes.size} bytes, không ghi log nội dung)"
            )
        },
        onTxSubscriptionChanged = { subscribed ->
            _runtime.update { it.copy(txNotifySubscribed = subscribed) }
            logStore.record(
                if (subscribed) LogLevel.SUCCESS else LogLevel.INFO,
                LogCategory.BLUETOOTH,
                if (subscribed) "Đã đăng ký TX Notify (CCCD 0x2902)" else "TX Notify đã tắt",
                if (subscribed) "Chế độ lắng nghe thụ động — không gửi lệnh RX." else "Đã ngắt đăng ký notification."
            )
        },
        onError = { msg ->
            logStore.record(LogLevel.WARNING, LogCategory.BLUETOOTH, "Cảnh báo GATT", msg)
        }
    )

    init {
        val current = settingsRepo.current()
        simulatedAdapter.simulateAuthFailure = current.simulateAuthFailure
        simulatedAdapter.simulateVehicleRunning = current.simulateVehicleRunning
        if (current.simulationMode && current.registeredDevice == null) {
            deviceManager.register(
                RegisteredDevice(
                    address = SimulatedSmartkeyAdapter.SIM_DEVICE_ADDRESS,
                    displayName = SimulatedSmartkeyAdapter.SIM_DEVICE_NAME,
                    vehicleName = "Honda Smartkey (Mô phỏng)"
                )
            )
        }
        refreshAdapterSummary()
        refreshHardwareFlags()
        logStore.record(
            LogLevel.INFO,
            LogCategory.SYSTEM,
            "Khởi chạy My Smartkey v${BuildConfig.VERSION_NAME}",
            "Chế độ: ${if (current.simulationMode) "Mô phỏng" else "BLE thật (Fail-closed)"}."
        )
        startInAppSimulationTicker()
    }

    fun activeAdapter(): SmartkeyHardwareAdapter =
        if (settingsRepo.current().simulationMode) simulatedAdapter else realProtocolAdapter

    fun saveOwnerCredentials(account: String, pin: String): Result<Unit> {
        val result = authManager.saveCredentials(account, pin)
        if (result.isSuccess) {
            logStore.record(
                LogLevel.SUCCESS,
                LogCategory.AUTH,
                "Đã lưu thông tin xác thực",
                "Tài khoản & PIN đã được mã hóa trong Android Keystore (AES-GCM)."
            )
            _runtime.update { it.copy(authState = authManager.snapshot.value.state) }
        }
        return result
    }

    fun clearOwnerCredentials() {
        authManager.clearCredentials()
        simulatedAdapter.clearSession()
        logStore.record(LogLevel.INFO, LogCategory.AUTH, "Xóa thông tin xác thực", "Đã xóa tài khoản & PIN khỏi Android Keystore.")
        _runtime.update {
            it.copy(authState = if (settingsRepo.current().simulationMode) AuthSessionState.UNAUTHENTICATED else AuthSessionState.NOT_CONFIGURED)
        }
    }

    fun authenticateNow() {
        val dev = deviceManager.registeredDevice.value ?: run {
            logStore.record(LogLevel.WARNING, LogCategory.AUTH, "Chưa chọn thiết bị", "Vui lòng chọn thiết bị Smartkey trước khi xác thực.")
            return
        }
        scope.launch {
            if (settingsRepo.current().simulationMode) {
                val res = authManager.authenticate(dev.address, requireStoredCredentials = false) {
                    simulatedAdapter.authenticate(dev.address, forceRefresh = true)
                }
                val next = authManager.snapshot.value.state
                _runtime.update { it.copy(authState = next, statusMessage = authManager.snapshot.value.lastMessage) }
                logStore.record(
                    if (res is AuthResult.Authenticated) LogLevel.SUCCESS else LogLevel.WARNING,
                    LogCategory.AUTH,
                    "Kết quả xác thực mô phỏng",
                    authManager.snapshot.value.lastMessage
                )
            } else {
                val res = realProtocolAdapter.authenticate(dev.address, forceRefresh = true)
                _runtime.update {
                    it.copy(
                        authState = authManager.snapshot.value.state,
                        statusMessage = authManager.snapshot.value.lastMessage
                    )
                }
                if (res is AuthResult.ProtocolNotConfigured) {
                    logStore.record(
                        LogLevel.WARNING,
                        LogCategory.AUTH,
                        "Chưa thể xác thực phần cứng thật",
                        "Đã lưu thông tin an toàn, nhưng thiếu đặc tả khung byte/opcode/CRC chính thức."
                    )
                }
            }
        }
    }

    fun resetAuthLockoutForSimulation() {
        if (!settingsRepo.current().simulationMode) return
        authManager.resetLockoutForSimulation()
        _runtime.update { it.copy(authState = authManager.snapshot.value.state, statusMessage = authManager.snapshot.value.lastMessage) }
    }

    fun setSimulationMode(enabled: Boolean) {
        if (settingsRepo.current().simulationMode == enabled) return
        stopScenario()
        autoUnlockEngine.reset()
        liveRssiFilter.reset()
        protocolTransport.cancelPending("Đổi chế độ hoạt động")
        simulatedAdapter.clearSession()
        realProtocolAdapter.clearSession()
        scanner.stopScan()
        gattClient.close()
        lastRealRssi = null
        lastRealRssiAtMs = 0L

        val prevDevice = deviceManager.registeredDevice.value
        settingsRepo.update { it.copy(simulationMode = enabled) }
        if (enabled && prevDevice == null) {
            deviceManager.register(
                RegisteredDevice(
                    address = SimulatedSmartkeyAdapter.SIM_DEVICE_ADDRESS,
                    displayName = SimulatedSmartkeyAdapter.SIM_DEVICE_NAME,
                    vehicleName = "Honda Smartkey (Mô phỏng)"
                )
            )
        } else if (!enabled && prevDevice?.address == SimulatedSmartkeyAdapter.SIM_DEVICE_ADDRESS) {
            deviceManager.remove()
        }

        _runtime.update {
            it.copy(
                connectionState = BleConnectionState.DISCONNECTED,
                authState = if (enabled) AuthSessionState.UNAUTHENTICATED else AuthSessionState.NOT_CONFIGURED,
                protectionState = if (enabled) VehicleProtectionState.ARMED_LOCKED else VehicleProtectionState.UNKNOWN,
                proximityZone = ProximityZone.OUT_OF_RANGE,
                rawRssi = null,
                smoothedRssi = null,
                lastRssiTimestampMs = 0L,
                dwellProgress = 0f,
                gattServices = emptyList(),
                profileValidation = null,
                txNotifySubscribed = false,
                txNotificationCount = 0,
                lastTxByteCount = null,
                statusMessage = if (enabled) "Đã bật chế độ Mô phỏng" else "Chế độ BLE thật — chờ đặc tả giao thức chính thức"
            )
        }
        refreshAdapterSummary()
        logStore.record(
            if (enabled) LogLevel.INFO else LogLevel.WARNING,
            LogCategory.SYSTEM,
            "Chuyển chế độ",
            if (enabled) "Đang chạy bộ mô phỏng an toàn." else "Đang chạy BLE thật (chặn mở khóa do thiếu SDK hãng)."
        )
        startInAppSimulationTicker()
    }

    fun updateAutoUnlockConfig(transform: (AutoUnlockConfig) -> AutoUnlockConfig) {
        settingsRepo.update { it.copy(autoUnlockConfig = transform(it.autoUnlockConfig)) }
    }

    fun setTheme(theme: ThemePreference) {
        settingsRepo.update { it.copy(themePreference = theme) }
    }

    fun setLanguage(language: AppLanguage) {
        settingsRepo.update { it.copy(language = language) }
    }

    fun setUpdateChannel(channel: UpdateChannel) {
        settingsRepo.update { it.copy(updateChannel = channel) }
    }

    fun toggleAutoUnlock(enabled: Boolean) {
        updateAutoUnlockConfig { it.copy(enabled = enabled) }
        logStore.record(
            LogLevel.INFO,
            LogCategory.AUTO_UNLOCK,
            if (enabled) "Bật Auto Unlock" else "Tắt Auto Unlock",
            if (enabled) "Theo dõi khoảng cách để kích hoạt xác thực hợp lệ." else "Chặn tự động mở khóa."
        )
    }

    fun snoozeAutoUnlock(minutes: Int) {
        val until = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L
        updateAutoUnlockConfig { it.copy(snoozeUntilMs = until) }
        val msg = if (minutes <= 0) "Đã tiếp tục Auto Unlock" else "Tạm dừng Auto Unlock trong $minutes phút"
        _runtime.update { it.copy(statusMessage = msg) }
        logStore.record(LogLevel.INFO, LogCategory.SAFETY, "Tạm dừng Auto Unlock", msg)
    }

    fun setSimulatedRssi(rssi: Int?) {
        _simulatedRssi.value = rssi?.coerceIn(-105, -35)
        simulatedAdapter.simulateDisconnected = (rssi == null || rssi < -96)
    }

    fun setSimulatedScreenOff(off: Boolean) {
        _simulatedScreenOff.value = off
        _runtime.update { it.copy(isScreenOn = !off, isDeviceLocked = off) }
        logStore.record(LogLevel.INFO, LogCategory.SIMULATION, "Trạng thái màn hình mô phỏng", if (off) "Tắt/Khóa" else "Đang mở")
    }

    fun setSimulatedAuthFailure(fail: Boolean) {
        simulatedAdapter.simulateAuthFailure = fail
        if (fail) simulatedAdapter.clearSession()
        settingsRepo.update { it.copy(simulateAuthFailure = fail) }
        logStore.record(LogLevel.WARNING, LogCategory.SIMULATION, "Giả lập lỗi xác thực", if (fail) "Bật" else "Tắt")
    }

    fun setSimulatedVehicleRunning(running: Boolean) {
        simulatedAdapter.simulateVehicleRunning = running
        settingsRepo.update { it.copy(simulateVehicleRunning = running) }
        logStore.record(
            LogLevel.WARNING,
            LogCategory.SAFETY,
            "Trạng thái vận hành xe mô phỏng",
            if (running) "Xe đang chạy (phải chặn Auto Unlock)" else "Xe đang dừng"
        )
    }

    fun runScenario(scenario: SimulationScenario) {
        if (!settingsRepo.current().simulationMode) setSimulationMode(true)
        stopScenario()
        val cfg = settingsRepo.current().autoUnlockConfig
        logStore.record(LogLevel.INFO, LogCategory.SIMULATION, "Chạy kịch bản", scenario.displayName)
        scenarioJob = scope.launch {
            SimulationScenarioRunner.run(scenario, cfg.unlockRssiThreshold, cfg.lockRssiThreshold) { step ->
                setSimulatedRssi(step)
            }
        }
    }

    fun stopScenario() {
        scenarioJob?.cancel()
        scenarioJob = null
    }

    fun startForegroundService() {
        val intent = Intent(appContext, SmartkeyForegroundService::class.java).apply {
            action = SmartkeyForegroundService.ACTION_START
        }
        runCatching { ContextCompat.startForegroundService(appContext, intent) }
            .onFailure {
                logStore.record(LogLevel.ERROR, LogCategory.SYSTEM, "Lỗi bật dịch vụ nền", it.message ?: "Không rõ")
            }
    }

    fun stopForegroundService() {
        val intent = Intent(appContext, SmartkeyForegroundService::class.java).apply {
            action = SmartkeyForegroundService.ACTION_STOP
        }
        runCatching { appContext.startService(intent) }
        scanner.stopScan()
        gattClient.close()
        _runtime.update { it.copy(serviceRunning = false, connectionState = BleConnectionState.DISCONNECTED, statusMessage = "Đã dừng dịch vụ nền") }
    }

    fun setServiceRunning(running: Boolean) {
        _runtime.update { it.copy(serviceRunning = running) }
    }

    fun setFilterBySmartkeyService(filter: Boolean) {
        _runtime.update { it.copy(filterBySmartkeyService = filter) }
    }

    fun subscribeTxNotifications() {
        if (settingsRepo.current().simulationMode) {
            _runtime.update { it.copy(txNotifySubscribed = true) }
            logStore.record(LogLevel.INFO, LogCategory.SIMULATION, "Đăng ký TX Notify (mô phỏng)", "CCCD 0x2902 ở chế độ mô phỏng.")
            return
        }
        val ok = gattClient.subscribeSmartkeyTxNotifications()
        if (!ok) {
            logStore.record(
                LogLevel.WARNING,
                LogCategory.BLUETOOTH,
                "Không đăng ký được TX Notify",
                "Đảm bảo đã kết nối GATT và tìm thấy TX UUID (${SmartkeyBleProfile.TX_CHAR_UUID_STRING}) kèm CCCD 0x2902."
            )
        }
    }

    fun startBleScan() {
        refreshHardwareFlags()
        val filterByUuid = _runtime.value.filterBySmartkeyService
        if (settingsRepo.current().simulationMode) {
            _scanDevices.value = listOf(
                BleScanDevice(
                    address = SimulatedSmartkeyAdapter.SIM_DEVICE_ADDRESS,
                    name = SimulatedSmartkeyAdapter.SIM_DEVICE_NAME,
                    rssi = _simulatedRssi.value ?: -90,
                    isRegistered = deviceManager.registeredDevice.value?.address == SimulatedSmartkeyAdapter.SIM_DEVICE_ADDRESS,
                    advertisedServiceUuids = listOf(SmartkeyBleProfile.SERVICE_UUID_STRING),
                    matchesServiceUuid = true,
                    matchesNamePrefix = false
                ),
                BleScanDevice("02:00:00:5A:4D:99", "Beacon thử nghiệm (Mô phỏng)", -79, isRegistered = false)
            ).filter { !filterByUuid || it.matchesServiceUuid }
            logStore.record(LogLevel.INFO, LogCategory.SIMULATION, "Quét BLE mô phỏng", "Đã hiển thị thiết bị mẫu.")
            return
        }
        _scanDevices.value = emptyList()
        if (scanner.startScan(filterBySmartkeyService = filterByUuid, lowPower = false)) {
            _runtime.update {
                it.copy(
                    connectionState = BleConnectionState.SCANNING,
                    statusMessage = if (filterByUuid) "Đang quét lọc theo Smartkey Service UUID..." else "Đang quét toàn bộ thiết bị BLE..."
                )
            }
            logStore.record(
                LogLevel.INFO,
                LogCategory.BLUETOOTH,
                "Bắt đầu quét BLE",
                if (filterByUuid) "Lọc theo Service UUID ${SmartkeyBleProfile.SERVICE_UUID_STRING}."
                else "Quét tất cả và ưu tiên hiển thị thiết bị khớp UUID / tiền tố SA-BLE-."
            )
            scope.launch {
                delay(12_000L)
                if (scanner.isScanning()) stopBleScan()
            }
        }
    }

    fun stopBleScan() {
        scanner.stopScan()
        _runtime.update {
            if (it.connectionState == BleConnectionState.SCANNING) {
                it.copy(connectionState = BleConnectionState.DISCONNECTED, statusMessage = "Đã dừng quét BLE")
            } else it
        }
    }

    fun registerDevice(device: BleScanDevice) {
        val registered = RegisteredDevice(
            address = device.address,
            displayName = device.name,
            vehicleName = device.name,
            companionAssociated = CompanionDeviceBridge.isAssociated(appContext, device.address)
        )
        deviceManager.register(registered)
        _scanDevices.update { list -> list.map { it.copy(isRegistered = it.address.equals(device.address, ignoreCase = true)) } }
        logStore.record(LogLevel.SUCCESS, LogCategory.BLUETOOTH, "Đã chọn thiết bị", "${device.name} (${device.address})")
        if (!settingsRepo.current().simulationMode) {
            gattClient.connect(device.address, autoConnect = true)
            if (registered.companionAssociated) {
                when (val cdmRes = CompanionDeviceBridge.startObserving(appContext, device.address)) {
                    is CompanionDeviceBridge.CdmResult.Success -> {
                        _runtime.update { it.copy(cdmStatusMessage = cdmRes.message) }
                        logStore.record(LogLevel.SUCCESS, LogCategory.BLUETOOTH, "CDM hoạt động", cdmRes.message)
                    }
                    is CompanionDeviceBridge.CdmResult.Failed -> {
                        _runtime.update { it.copy(cdmStatusMessage = cdmRes.reason) }
                        logStore.record(LogLevel.WARNING, LogCategory.BLUETOOTH, "Lỗi bật CDM", cdmRes.reason)
                    }
                    else -> Unit
                }
            } else {
                val msg = "Chưa gắn CompanionDeviceManager — nhấn 'Gắn CDM' để tối ưu chạy nền."
                _runtime.update { it.copy(cdmStatusMessage = msg) }
                logStore.record(LogLevel.INFO, LogCategory.BLUETOOTH, "Gợi ý CDM", msg)
            }
        }
    }

    fun onCompanionAssociationCompleted(address: String) {
        deviceManager.markCompanionAssociated(true)
        when (val res = CompanionDeviceBridge.startObserving(appContext, address)) {
            is CompanionDeviceBridge.CdmResult.Success -> {
                _runtime.update { it.copy(cdmStatusMessage = res.message) }
                logStore.record(LogLevel.SUCCESS, LogCategory.BLUETOOTH, "Đã gắn & bật CDM", res.message)
            }
            is CompanionDeviceBridge.CdmResult.Failed -> {
                _runtime.update { it.copy(cdmStatusMessage = res.reason) }
                logStore.record(LogLevel.WARNING, LogCategory.BLUETOOTH, "Đã gắn nhưng chưa bật theo dõi CDM", res.reason)
            }
            CompanionDeviceBridge.CdmResult.NotAssociated -> {
                val msg = "Hệ thống chưa ghi nhận liên kết CDM cho thiết bị này."
                _runtime.update { it.copy(cdmStatusMessage = msg) }
                logStore.record(LogLevel.WARNING, LogCategory.BLUETOOTH, "CDM chưa sẵn sàng", msg)
            }
            CompanionDeviceBridge.CdmResult.Unsupported -> {
                _runtime.update { it.copy(cdmStatusMessage = "Thiết bị không hỗ trợ CompanionDeviceManager.") }
            }
        }
    }

    fun removeRegisteredDevice() {
        val old = deviceManager.registeredDevice.value
        if (old != null && !settingsRepo.current().simulationMode) {
            CompanionDeviceBridge.stopObserving(appContext, old.address)
            CompanionDeviceBridge.disassociate(appContext, old.address)
        }
        gattClient.close()
        protocolTransport.cancelPending("Hủy đăng ký thiết bị")
        simulatedAdapter.clearSession()
        realProtocolAdapter.clearSession()
        autoUnlockEngine.reset()
        liveRssiFilter.reset()
        lastRealRssi = null
        lastRealRssiAtMs = 0L
        deviceManager.remove()
        _scanDevices.update { list -> list.map { it.copy(isRegistered = false) } }
        _runtime.update {
            it.copy(
                connectionState = BleConnectionState.DISCONNECTED,
                authState = if (settingsRepo.current().simulationMode) AuthSessionState.UNAUTHENTICATED else AuthSessionState.NOT_CONFIGURED,
                protectionState = VehicleProtectionState.UNKNOWN,
                rawRssi = null,
                smoothedRssi = null,
                lastRssiTimestampMs = 0L,
                proximityZone = ProximityZone.OUT_OF_RANGE,
                dwellProgress = 0f,
                cdmStatusMessage = "Chưa gắn CompanionDeviceManager",
                gattServices = emptyList(),
                profileValidation = null,
                txNotifySubscribed = false,
                txNotificationCount = 0,
                lastTxByteCount = null,
                statusMessage = "Đã xóa thiết bị đã đăng ký"
            )
        }
        logStore.record(LogLevel.INFO, LogCategory.BLUETOOTH, "Xóa thiết bị", "Đã hủy đăng ký và dọn liên kết CDM.")
    }

    fun reconnectRegisteredDevice() {
        val dev = deviceManager.registeredDevice.value ?: return
        if (settingsRepo.current().simulationMode) {
            setSimulatedRssi(-68)
            logStore.record(LogLevel.INFO, LogCategory.SIMULATION, "Kết nối lại mô phỏng", dev.displayName)
        } else {
            logStore.record(LogLevel.INFO, LogCategory.BLUETOOTH, "Kết nối lại GATT", dev.displayName)
            gattClient.connect(dev.address, autoConnect = false)
        }
    }

    fun manualUnlock() {
        val dev = deviceManager.registeredDevice.value ?: return
        scope.launch { executeAuthenticatedCommand(dev.address, unlock = true, reason = "Thủ công") }
    }

    fun manualLock() {
        val dev = deviceManager.registeredDevice.value ?: return
        scope.launch { executeAuthenticatedCommand(dev.address, unlock = false, reason = "Thủ công") }
    }

    fun checkForUpdates() {
        val channel = settingsRepo.current().updateChannel
        _updateResult.value = UpdateCheckResult.Checking
        scope.launch {
            val result = updateChecker.checkForUpdates(BuildConfig.VERSION_NAME, channel)
            _updateResult.value = result
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> logStore.record(
                    LogLevel.SUCCESS, LogCategory.UPDATE, "Có bản cập nhật mới", "${result.release.tagName} (${channel.displayName})"
                )
                is UpdateCheckResult.UpToDate -> logStore.record(
                    LogLevel.INFO, LogCategory.UPDATE, "Đang ở bản mới nhất", "v${BuildConfig.VERSION_NAME}"
                )
                is UpdateCheckResult.Error -> logStore.record(
                    LogLevel.WARNING, LogCategory.UPDATE, "Kiểm tra cập nhật lỗi", result.message
                )
                else -> Unit
            }
        }
    }

    fun downloadUpdate(release: ReleaseInfo) {
        scope.launch {
            updateDownloader.downloadAndVerify(release) { state ->
                _downloadState.value = state
            }
        }
    }

    fun installReadyUpdate(): Boolean {
        val ready = _downloadState.value as? DownloadState.ReadyToInstall ?: return false
        return updateDownloader.launchSystemInstaller(ready.apkPath)
    }

    fun onBluetoothStateChanged(enabled: Boolean) {
        _runtime.update { it.copy(bluetoothEnabled = enabled) }
        logStore.record(
            if (enabled) LogLevel.INFO else LogLevel.WARNING,
            LogCategory.BLUETOOTH,
            if (enabled) "Bluetooth bật" else "Bluetooth tắt",
            if (enabled) "Sẵn sàng theo dõi BLE." else "Tạm dừng quét và kết nối."
        )
        if (!enabled) {
            scanner.stopScan()
            gattClient.close()
            _runtime.update { it.copy(connectionState = BleConnectionState.DISCONNECTED) }
        }
    }

    fun onScreenStateChanged(screenOn: Boolean, deviceLocked: Boolean) {
        if (settingsRepo.current().simulationMode && _simulatedScreenOff.value) return
        _runtime.update { it.copy(isScreenOn = screenOn, isDeviceLocked = deviceLocked) }
    }

    fun onCompanionPresence(address: String, appeared: Boolean) {
        logStore.record(
            LogLevel.INFO,
            LogCategory.BLUETOOTH,
            if (appeared) "CDM: Phát hiện thiết bị" else "CDM: Thiết bị rời vùng phủ sóng",
            address
        )
        if (appeared && !settingsRepo.current().simulationMode) {
            gattClient.connect(address, autoConnect = true)
        }
    }

    fun onMonitorTick() {
        val settings = settingsRepo.current()
        val cfg = settings.autoUnlockConfig
        val adapter = activeAdapter()
        val now = System.currentTimeMillis()
        val btOn = isBluetoothEnabledNow()

        if (settings.simulationMode) {
            val rssi = _simulatedRssi.value
            val inRange = rssi != null && rssi >= -96
            val connState = if (inRange) BleConnectionState.CONNECTED else BleConnectionState.RECONNECTING
            val protection = when {
                !inRange -> VehicleProtectionState.UNKNOWN
                simulatedAdapter.simulateVehicleRunning -> VehicleProtectionState.RUNNING
                else -> _runtime.value.protectionState.takeIf { it != VehicleProtectionState.UNKNOWN && it != VehicleProtectionState.RUNNING }
                    ?: VehicleProtectionState.ARMED_LOCKED
            }
            val decision = autoUnlockEngine.evaluate(
                rawRssi = if (inRange) rssi else null,
                configInput = cfg,
                protectionState = protection,
                isDeviceLocked = _simulatedScreenOff.value || isRealDeviceLocked(),
                adapterAuthorized = adapter.isAuthorizedForCommands
            )
            applyDecision(
                decision = decision,
                rawRssi = if (inRange) rssi else null,
                connState = connState,
                protection = protection,
                btOn = btOn,
                address = deviceManager.registeredDevice.value?.address ?: SimulatedSmartkeyAdapter.SIM_DEVICE_ADDRESS,
                now = now
            )
            return
        }

        // REAL_BLE mode: preserve pending autoConnect, poll RSSI cleanly, expire stale samples
        val registered = deviceManager.registeredDevice.value
        val curConn = _runtime.value.connectionState
        if (!btOn) {
            lastRealRssi = null
            lastRealRssiAtMs = 0L
            liveRssiFilter.reset()
            _runtime.update { it.copy(bluetoothEnabled = false, connectionState = BleConnectionState.DISCONNECTED, rawRssi = null, smoothedRssi = null, lastRssiTimestampMs = 0L) }
            return
        }
        if (registered != null && curConn != BleConnectionState.CONNECTED && curConn != BleConnectionState.CONNECTING && curConn != BleConnectionState.DISCOVERING_SERVICES) {
            if (!gattClient.isAutoConnectPending() && now >= nextReconnectAtMs) {
                _runtime.update { it.copy(connectionState = BleConnectionState.RECONNECTING) }
                gattClient.connect(registered.address, autoConnect = true)
                nextReconnectAtMs = now + reconnectBackoffMs
                reconnectBackoffMs = (reconnectBackoffMs * 2).coerceAtMost(30_000L)
            }
        } else if (curConn == BleConnectionState.CONNECTED) {
            gattClient.readRemoteRssi(now)
        }

        val isStale = lastRealRssiAtMs > 0L && (now - lastRealRssiAtMs) > STALE_RSSI_TIMEOUT_MS
        val rssi = if (curConn == BleConnectionState.CONNECTED && !isStale) lastRealRssi else null
        if (isStale) {
            lastRealRssi = null
            liveRssiFilter.reset()
        }
        val decision = autoUnlockEngine.evaluate(
            rawRssi = rssi,
            configInput = cfg,
            protectionState = VehicleProtectionState.UNKNOWN,
            isDeviceLocked = isRealDeviceLocked(),
            adapterAuthorized = adapter.isAuthorizedForCommands
        )
        applyDecision(
            decision = decision,
            rawRssi = rssi,
            connState = _runtime.value.connectionState,
            protection = VehicleProtectionState.UNKNOWN,
            btOn = btOn,
            address = registered?.address ?: "",
            now = now
        )
    }

    private fun applyDecision(
        decision: AutoUnlockDecision,
        rawRssi: Int?,
        connState: BleConnectionState,
        protection: VehicleProtectionState,
        btOn: Boolean,
        address: String,
        now: Long
    ) {
        val cooldownSec = autoUnlockEngine.remainingCooldownSec(settingsRepo.current().autoUnlockConfig, now)
        val effectiveSmoothed = if (rawRssi == null) null else (autoUnlockEngine.smoothedRssi() ?: liveRssiFilter.average())
        when (decision) {
            is AutoUnlockDecision.Hold -> _runtime.update {
                it.copy(
                    connectionState = connState,
                    protectionState = protection,
                    bluetoothEnabled = btOn,
                    rawRssi = rawRssi,
                    smoothedRssi = effectiveSmoothed,
                    proximityZone = decision.zone,
                    dwellProgress = decision.dwellProgress,
                    cooldownRemainingSec = cooldownSec,
                    statusMessage = decision.reason
                )
            }
            is AutoUnlockDecision.Blocked -> {
                if (now - lastBlockedLogAtMs > 12_000L) {
                    lastBlockedLogAtMs = now
                    logStore.record(LogLevel.WARNING, LogCategory.SAFETY, "Đã chặn Auto Unlock", decision.reason)
                }
                _runtime.update {
                    it.copy(
                        connectionState = connState,
                        protectionState = protection,
                        bluetoothEnabled = btOn,
                        rawRssi = rawRssi,
                        smoothedRssi = effectiveSmoothed,
                        proximityZone = decision.zone,
                        dwellProgress = 0f,
                        cooldownRemainingSec = cooldownSec,
                        statusMessage = decision.reason
                    )
                }
            }
            is AutoUnlockDecision.TriggerUnlock -> {
                if (address.isNotBlank() && !isExecutingCommand) {
                    scope.launch { executeAuthenticatedCommand(address, unlock = true, reason = "Auto Unlock (${decision.reason})") }
                }
            }
            is AutoUnlockDecision.TriggerLock -> {
                if (address.isNotBlank() && !isExecutingCommand) {
                    scope.launch { executeAuthenticatedCommand(address, unlock = false, reason = "Auto Lock (${decision.reason})") }
                }
            }
        }
    }

    private suspend fun executeAuthenticatedCommand(address: String, unlock: Boolean, reason: String) {
        if (isExecutingCommand) return
        isExecutingCommand = true
        val adapter = activeAdapter()
        try {
            if (!authManager.canAttemptAuthentication()) {
                val msg = "Đang tạm khóa xác thực (${authManager.snapshot.value.lockoutRemainingSec()}s) — không thử lại liên tục."
                _runtime.update { it.copy(authState = AuthSessionState.LOCKED_OUT, statusMessage = msg) }
                return
            }
            if (!adapter.hasValidSession(address)) {
                _runtime.update { it.copy(authState = AuthSessionState.AUTHENTICATING, statusMessage = "Đang xác thực hợp lệ...") }
                val auth = if (adapter.isSimulation) {
                    authManager.authenticate(address, requireStoredCredentials = false) {
                        adapter.authenticate(address)
                    }
                } else {
                    adapter.authenticate(address)
                }
                when (auth) {
                    is AuthResult.Authenticated -> {
                        _runtime.update { it.copy(authState = AuthSessionState.AUTHENTICATED) }
                        logStore.record(LogLevel.SUCCESS, LogCategory.AUTH, "Xác thực thành công", "Phiên ${auth.sessionRefMasked}")
                    }
                    is AuthResult.Failed -> {
                        autoUnlockEngine.recordActionExecuted()
                        _runtime.update { it.copy(authState = authManager.snapshot.value.state, statusMessage = auth.reason) }
                        logStore.record(LogLevel.ERROR, LogCategory.AUTH, "Xác thực thất bại", auth.reason)
                        return
                    }
                    is AuthResult.ProtocolNotConfigured -> {
                        autoUnlockEngine.recordActionExecuted()
                        _runtime.update { it.copy(authState = AuthSessionState.NOT_CONFIGURED, statusMessage = "Thiếu đặc tả giao thức hãng") }
                        logStore.record(
                            LogLevel.WARNING,
                            LogCategory.SAFETY,
                            "Chặn lệnh thật (thiếu đặc tả)",
                            auth.missingItems.firstOrNull() ?: "Chưa có tài liệu chính thức"
                        )
                        return
                    }
                }
            }

            val result = if (unlock) adapter.requestUnlock(address) else adapter.requestLock(address)
            when (result) {
                is HardwareResult.Success -> {
                    autoUnlockEngine.recordActionExecuted()
                    val statusRes = adapter.readStatus(address)
                    val snap = (statusRes as? HardwareResult.Success)?.value
                    _runtime.update {
                        it.copy(
                            protectionState = snap?.protectionState
                                ?: if (unlock) VehicleProtectionState.UNLOCKED_READY else VehicleProtectionState.ARMED_LOCKED,
                            statusSnapshot = snap,
                            dwellProgress = 0f,
                            cooldownRemainingSec = (settingsRepo.current().autoUnlockConfig.cooldownMs / 1000L).toInt(),
                            statusMessage = result.message.ifBlank { if (unlock) "Đã mở khóa" else "Đã khóa bảo vệ" }
                        )
                    }
                    logStore.record(
                        LogLevel.SUCCESS,
                        LogCategory.AUTO_UNLOCK,
                        if (unlock) "Mở khóa xe" else "Khóa bảo vệ",
                        "$reason — ${result.message}"
                    )
                }
                is HardwareResult.Failure -> {
                    autoUnlockEngine.recordActionExecuted()
                    logStore.record(LogLevel.ERROR, LogCategory.SAFETY, "Lệnh bị từ chối/lỗi", result.reason)
                    _runtime.update { it.copy(statusMessage = result.reason) }
                }
                is HardwareResult.Unsupported -> {
                    autoUnlockEngine.recordActionExecuted()
                    logStore.record(LogLevel.WARNING, LogCategory.SAFETY, "Chưa hỗ trợ phần cứng thật", result.reason)
                    _runtime.update { it.copy(statusMessage = result.reason) }
                }
            }
        } finally {
            isExecutingCommand = false
        }
    }

    private fun onDeviceFound(device: BleScanDevice) {
        val regAddr = deviceManager.registeredDevice.value?.address
        val item = device.copy(isRegistered = device.address.equals(regAddr, ignoreCase = true))
        _scanDevices.update { current ->
            (current.filterNot { it.address == item.address } + item)
                .sortedWith(
                    compareByDescending<BleScanDevice> { it.isRegistered }
                        .thenByDescending { it.matchesServiceUuid }
                        .thenByDescending { it.matchesNamePrefix }
                        .thenByDescending { it.rssi }
                )
        }
        if (item.isRegistered) {
            val now = System.currentTimeMillis()
            lastRealRssi = item.rssi
            lastRealRssiAtMs = now
            liveRssiFilter.setWindowSize(settingsRepo.current().autoUnlockConfig.rssiWindowSize)
            val smoothed = liveRssiFilter.push(item.rssi)
            _runtime.update {
                it.copy(rawRssi = item.rssi, smoothedRssi = smoothed, lastRssiTimestampMs = now)
            }
        }
    }

    private fun onGattStateChanged(state: BleConnectionState, address: String?) {
        if (state == BleConnectionState.CONNECTED) {
            reconnectBackoffMs = 2_000L
            logStore.record(LogLevel.SUCCESS, LogCategory.BLUETOOTH, "Kết nối GATT thành công", address ?: "")
            _runtime.update { it.copy(connectionState = state) }
        } else if (state == BleConnectionState.DISCONNECTED) {
            lastRealRssi = null
            lastRealRssiAtMs = 0L
            autoUnlockEngine.reset()
            liveRssiFilter.reset()
            protocolTransport.cancelPending("Mất kết nối GATT")
            realProtocolAdapter.clearSession()
            logStore.record(LogLevel.WARNING, LogCategory.BLUETOOTH, "Mất kết nối GATT", address ?: "")
            _runtime.update {
                it.copy(
                    connectionState = state,
                    rawRssi = null,
                    smoothedRssi = null,
                    lastRssiTimestampMs = 0L,
                    proximityZone = ProximityZone.OUT_OF_RANGE,
                    dwellProgress = 0f,
                    txNotifySubscribed = false
                )
            }
        } else {
            _runtime.update { it.copy(connectionState = state) }
        }
    }

    private companion object {
        const val STALE_RSSI_TIMEOUT_MS = 12_000L
    }

    private fun startInAppSimulationTicker() {
        simLoopJob?.cancel()
        if (!settingsRepo.current().simulationMode) return
        simLoopJob = scope.launch {
            while (true) {
                if (!_runtime.value.serviceRunning && settingsRepo.current().simulationMode) {
                    onMonitorTick()
                }
                delay(500L)
            }
        }
    }

    private fun refreshAdapterSummary() {
        val adapter = activeAdapter()
        _runtime.update {
            it.copy(
                adapterAuthorized = adapter.isAuthorizedForCommands,
                adapterSummary = adapter.displayName,
                authState = if (!adapter.isAuthorizedForCommands) AuthSessionState.NOT_CONFIGURED else it.authState
            )
        }
    }

    private fun refreshHardwareFlags() {
        _runtime.update {
            it.copy(
                bluetoothEnabled = isBluetoothEnabledNow(),
                isScreenOn = isRealScreenOn(),
                isDeviceLocked = isRealDeviceLocked()
            )
        }
    }

    private fun isBluetoothEnabledNow(): Boolean =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true

    private fun isRealScreenOn(): Boolean =
        (appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true

    private fun isRealDeviceLocked(): Boolean =
        (appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked ?: false
}
