package com.CutePZY.SkyADB.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.adb.AdbServerManager
import com.CutePZY.SkyADB.adb.AdbSessionKind
import com.CutePZY.SkyADB.data.AdbImplementation
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.data.AppSettingsStore
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbDevice
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.ConnectionState
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.repository.AdbRepository
import com.CutePZY.SkyADB.usb.UsbOtgAttachment
import com.CutePZY.SkyADB.usb.UsbOtgMode
import com.CutePZY.SkyADB.usb.UsbPermissionEvent
import com.CutePZY.SkyADB.validation.NetworkInputValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 设备首页 adb server 状态栏的状态。 */
enum class AdbServerStatus {
    Running,
    Stopped,
    Checking,
}

data class HomeUiState(
    val ip: String = "",
    val port: String = "5555",
    val recentDevices: List<AdbDevice> = emptyList(),
    val usbAttachments: List<UsbOtgAttachment> = emptyList(),
    val ipError: String? = null,
    val portError: String? = null,
    val connectEnabled: Boolean = false,
    val canDisconnect: Boolean = false,
    val operationStatus: OperationStatus = OperationStatus.Idle,
    val connectingUsbDeviceName: String? = null,
    val adbImplementation: AdbImplementation = AdbRuntime.state.value.implementation,
    val adbServerStatus: AdbServerStatus = if (AdbRuntime.isOriginal) AdbServerStatus.Checking else AdbServerStatus.Running,
    val adbServerBusy: Boolean = false,
    val adbServerMessage: OperationStatus = OperationStatus.Idle,
)

class HomeViewModel(
    private val adbRepository: AdbRepository = AppServices.adbRepository,
    private val settingsStore: AppSettingsStore = AppServices.settingsStore,
) : ViewModel() {
    private val state = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = state.asStateFlow()

    /** 当前连接尝试；新的连接或断开操作会取消旧任务，避免 UI 状态乱序。 */
    private var connectionJob: Job? = null

    init {
        // 轮询 adb server 状态，模式/端口变化后也会在一个轮询周期内反映。
        viewModelScope.launch {
            while (true) {
                refreshAdbServerStatus()
                delay(AdbServerPollIntervalMillis)
            }
        }
        viewModelScope.launch {
            adbRepository.recentDevices.collect { devices ->
                state.value = state.value.copy(
                    recentDevices = devices,
                    canDisconnect = devices.any { it.connectionState == ConnectionState.Connected } ||
                        adbRepository.sessionKind() != AdbSessionKind.None,
                )
            }
        }
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                val current = state.value
                if (current.port == HomeUiState().port) {
                    updateForm(ip = current.ip, port = settings.defaultPort.toString())
                }
            }
        }
        viewModelScope.launch {
            AppServices.usbOtgHost.attachments.collect { attachments ->
                state.value = state.value.copy(usbAttachments = attachments)
            }
        }
        viewModelScope.launch {
            AppServices.usbOtgActions.events.collect { event ->
                when (event) {
                    is UsbPermissionEvent.Granted -> {
                        if (state.value.connectingUsbDeviceName == event.deviceName) {
                            connectUsbOtg(event.deviceName)
                        }
                    }
                    is UsbPermissionEvent.Denied -> {
                        if (state.value.connectingUsbDeviceName == event.deviceName) {
                            state.value = state.value.copy(
                                connectingUsbDeviceName = null,
                                connectEnabled = true,
                                operationStatus = OperationStatus.Failed(
                                    text = appString(R.string.home_usb_permission_denied),
                                    suggestion = appString(R.string.home_usb_permission_hint),
                                ),
                            )
                        }
                    }
                    is UsbPermissionEvent.Detached -> onUsbDeviceDetached(event.deviceName)
                }
            }
        }
        refreshUsbDevices()
    }

    fun refreshUsbDevices() {
        AppServices.usbOtgActions.refresh()
    }

    fun onIpChanged(value: String) {
        updateForm(ip = value.trim(), port = state.value.port)
    }

    fun onPortChanged(value: String) {
        updateForm(ip = state.value.ip, port = value.filter { it.isDigit() }.take(5))
    }

    fun onRecentDeviceSelected(device: AdbDevice) {
        updateForm(ip = device.host, port = device.port.toString())
    }

    fun onDiscoveredEndpointSelected(host: String, port: Int) {
        val portText = port.toString()
        val validation = validateForm(host, portText)
        state.value = state.value.copy(
            ip = host,
            port = portText,
            ipError = validation.ipError,
            portError = validation.portError,
            connectEnabled = validation.isValid,
            operationStatus = OperationStatus.Success(appString(R.string.home_autofill_discovered)),
        )
    }

    fun onPairedHostPrepared(host: String) {
        val port = state.value.port
        val validation = validateForm(host, port)
        state.value = state.value.copy(
            ip = host,
            port = port,
            ipError = validation.ipError,
            portError = validation.portError,
            connectEnabled = validation.isValid,
            operationStatus = OperationStatus.Success(appString(R.string.home_pairing_success_ip_filled)),
        )
    }

    fun onDisconnectClicked() {
        connectionJob?.cancel()
        viewModelScope.launch {
            adbRepository.disconnect()
            state.value = state.value.copy(
                canDisconnect = false,
                connectingUsbDeviceName = null,
                operationStatus = OperationStatus.Success(appString(R.string.home_disconnected)),
            )
        }
    }

    fun onConnectClicked() {
        val current = state.value
        val validation = validateForm(current.ip, current.port)
        if (!validation.isValid) {
            state.value = current.copy(
                ipError = validation.ipError,
                portError = validation.portError,
                connectEnabled = false,
                operationStatus = OperationStatus.Failed(
                    text = appString(R.string.home_cannot_connect),
                    suggestion = appString(R.string.home_check_ip_port),
                ),
            )
            return
        }

        state.value = current.copy(
            ipError = validation.ipError,
            portError = validation.portError,
            connectEnabled = false,
            operationStatus = OperationStatus.Running(appString(R.string.home_connecting, current.ip, current.port)),
        )

        connectionJob?.cancel()
        connectionJob = viewModelScope.launch {
            when (val result = adbRepository.connect(current.ip, current.port.toInt())) {
                is AdbOperationResult.Success -> {
                    state.value = state.value.copy(
                        connectEnabled = true,
                        canDisconnect = true,
                        operationStatus = OperationStatus.Success(appString(R.string.home_connect_success, result.data)),
                    )
                }
                is AdbOperationResult.Failure -> {
                    state.value = state.value.copy(
                        connectEnabled = true,
                        operationStatus = OperationStatus.Failed(result.message, result.suggestion),
                    )
                }
            }
        }
    }

    fun onUsbConnectClicked(deviceName: String) {
        val attachment = state.value.usbAttachments.firstOrNull { it.deviceName == deviceName } ?: return
        if (!attachment.hasPermission) {
            state.value = state.value.copy(
                connectingUsbDeviceName = deviceName,
                operationStatus = OperationStatus.Running(appString(R.string.home_waiting_usb_permission)),
            )
            AppServices.usbOtgActions.askPermission(deviceName)
            return
        }
        connectUsbOtg(deviceName)
    }

    /**
     * 官方 USB Host 文档：Detached 仅应清理与该 [UsbDevice] 的通信。
     * 根因：此前对任意拔出都 disconnect，会误杀 Wi‑Fi ADB 会话。
     */
    private suspend fun onUsbDeviceDetached(deviceName: String) {
        val connecting = state.value.connectingUsbDeviceName == deviceName
        if (adbRepository.isActiveUsbDevice(deviceName)) {
            adbRepository.disconnect()
            state.value = state.value.copy(
                connectingUsbDeviceName = null,
                canDisconnect = false,
                operationStatus = OperationStatus.Success(appString(R.string.repo_usb_device_disconnected)),
            )
            return
        }
        if (connecting) {
            connectionJob?.cancel()
            state.value = state.value.copy(
                connectingUsbDeviceName = null,
                connectEnabled = validateForm(state.value.ip, state.value.port).isValid,
                operationStatus = OperationStatus.Failed(
                    appString(R.string.repo_usb_device_disconnected),
                    appString(R.string.usb_connection_hint),
                ),
            )
        }
    }

    private fun connectUsbOtg(deviceName: String) {
        val attachment = state.value.usbAttachments.firstOrNull { it.deviceName == deviceName }
        val modeLabel = when (attachment?.mode) {
            UsbOtgMode.Adb -> "ADB"
            UsbOtgMode.Fastboot -> "Fastboot"
            null -> "USB"
        }
        state.value = state.value.copy(
            connectingUsbDeviceName = deviceName,
            connectEnabled = false,
            operationStatus = OperationStatus.Running(appString(R.string.home_usb_otg_connecting, modeLabel)),
        )
        connectionJob?.cancel()
        connectionJob = viewModelScope.launch {
            when (val result = adbRepository.connectUsbOtg(deviceName)) {
                is AdbOperationResult.Success -> {
                    state.value = state.value.copy(
                        connectingUsbDeviceName = null,
                        connectEnabled = true,
                        canDisconnect = true,
                        operationStatus = OperationStatus.Success(appString(R.string.home_usb_connect_success, result.data)),
                    )
                }
                is AdbOperationResult.Failure -> {
                    state.value = state.value.copy(
                        connectingUsbDeviceName = null,
                        connectEnabled = true,
                        operationStatus = OperationStatus.Failed(result.message, result.suggestion),
                    )
                }
            }
        }
    }

    private suspend fun refreshAdbServerStatus() {
        val runtime = AdbRuntime.state.value
        val status = if (runtime.implementation == AdbImplementation.OriginalAdb) {
            val running = withContext(Dispatchers.IO) { AdbServerManager.isRunning(runtime.serverPort) }
            if (running) AdbServerStatus.Running else AdbServerStatus.Stopped
        } else {
            AdbServerStatus.Running
        }
        val current = state.value
        if (current.adbImplementation != runtime.implementation || current.adbServerStatus != status) {
            state.value = current.copy(
                adbImplementation = runtime.implementation,
                adbServerStatus = status,
                adbServerMessage = if (runtime.implementation == AdbImplementation.Kadb) {
                    OperationStatus.Idle
                } else {
                    current.adbServerMessage
                },
            )
        }
    }

    private fun runAdbServerAction(
        successText: Int,
        action: suspend (Int) -> AdbOperationResult<Unit>,
    ) {
        if (state.value.adbServerBusy) return
        if (AdbRuntime.state.value.implementation != AdbImplementation.OriginalAdb) return
        val port = AdbRuntime.serverPort
        state.value = state.value.copy(
            adbServerBusy = true,
            adbServerMessage = OperationStatus.Running(appString(R.string.adb_server_status_checking)),
        )
        viewModelScope.launch {
            val result = action(port)
            state.value = when (result) {
                is AdbOperationResult.Success -> state.value.copy(
                    adbServerBusy = false,
                    adbServerMessage = OperationStatus.Success(appString(successText)),
                )
                is AdbOperationResult.Failure -> state.value.copy(
                    adbServerBusy = false,
                    adbServerMessage = OperationStatus.Failed(result.message, result.suggestion),
                )
            }
            refreshAdbServerStatus()
        }
    }

    /** 启动当前端口的 adb server。 */
    fun startAdbServer() = runAdbServerAction(R.string.adb_server_started) { port ->
        AdbServerManager.start(AppServices.context, port)
    }

    /** 终止 adb server，并断开全部外部连接（由用户重新连接设备）。 */
    fun stopAdbServer() = runAdbServerAction(R.string.adb_server_stopped) { port ->
        stopMirrorSessionsForDisconnect()
        try {
            adbRepository.disconnect()
        } catch (_: Exception) {
        }
        AdbServerManager.kill(AppServices.context, port)
    }

    /** 重新启动 adb server：终止 + 启动，同时断开全部外部连接。 */
    fun restartAdbServer() = runAdbServerAction(R.string.adb_server_restarted) { port ->
        stopMirrorSessionsForDisconnect()
        try {
            adbRepository.disconnect()
        } catch (_: Exception) {
        }
        AdbServerManager.restart(AppServices.context, port)
    }

    private suspend fun stopMirrorSessionsForDisconnect() {
        runCatching { AppServices.scrcpyRepository.requestStop() }
        runCatching { AppServices.cameraRepository.stopAll() }
    }

    private fun updateForm(ip: String, port: String) {
        val validation = validateForm(ip, port)
        val connecting = connectionJob?.isActive == true
        state.value = state.value.copy(
            ip = ip,
            port = port,
            ipError = validation.ipError,
            portError = validation.portError,
            connectEnabled = validation.isValid && !connecting,
            // 连接期间保留当前状态提示，避免编辑表单把“正在连接”重置为 Idle。
            operationStatus = if (connecting) state.value.operationStatus else OperationStatus.Idle,
        )
    }

    private fun validateForm(ip: String, port: String): ValidationResult {
        val ipError = NetworkInputValidator.ipv4Error(ip)?.let(::appString)
        val portError = NetworkInputValidator.portError(port)?.resolve(AppServices.context)

        return ValidationResult(
            ipError = ipError,
            portError = portError,
            isValid = ip.isNotBlank() && port.isNotBlank() && ipError == null && portError == null,
        )
    }
}

private const val AdbServerPollIntervalMillis = 1_200L

private data class ValidationResult(
    val ipError: String?,
    val portError: String?,
    val isValid: Boolean,
)
