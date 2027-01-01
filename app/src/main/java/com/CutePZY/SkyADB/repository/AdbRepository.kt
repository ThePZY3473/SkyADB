package com.CutePZY.SkyADB.repository

import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.adb.AdbSessionKind
import com.CutePZY.SkyADB.adb.FastbootOtgManager
import com.CutePZY.SkyADB.adb.KadbManager
import com.CutePZY.SkyADB.data.AppSettingsStore
import com.CutePZY.SkyADB.data.RecentDeviceStore
import com.CutePZY.SkyADB.diagnostics.DiagnosticModule
import com.CutePZY.SkyADB.diagnostics.alsoLog
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbDevice
import com.CutePZY.SkyADB.model.AdbLinkKind
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.AppInfo
import com.CutePZY.SkyADB.model.ConnectionState
import com.CutePZY.SkyADB.model.DeviceInfo
import com.CutePZY.SkyADB.model.DeviceType
import com.CutePZY.SkyADB.model.FastbootDeviceSummary
import com.CutePZY.SkyADB.model.RebootMode
import com.CutePZY.SkyADB.model.RemoteFileEntry
import com.CutePZY.SkyADB.model.ShellCommandResult
import com.CutePZY.SkyADB.usb.UsbOtgHost
import com.CutePZY.SkyADB.usb.UsbOtgMode
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface AdbRepository {
    val recentDevices: Flow<List<AdbDevice>>
    val selectedDeviceInfo: Flow<DeviceInfo>
    suspend fun connect(host: String, port: Int): AdbOperationResult<String>
    /** 接管外部 `adb connect` 已建立的 WiFi 连接，不重复执行 connect。 */
    suspend fun adoptWifiConnection(host: String, port: Int): AdbOperationResult<String>
    suspend fun connectUsbOtg(deviceName: String): AdbOperationResult<String>
    /** 让设备 adbd 切换到 TCP 模式监听指定端口（等价于 `adb tcpip <port>`）。 */
    suspend fun enableTcpIp(port: Int): AdbOperationResult<String>
    suspend fun runFastbootCommand(command: String): AdbOperationResult<String>
    suspend fun fastbootCommand(command: String, expectedSession: String): AdbOperationResult<String>
    suspend fun fastbootImage(
        action: String,
        partition: String,
        stream: FileInputStream,
        size: Long,
        maxChunkSize: Long?,
        expectedSession: String,
        onProgress: (Long, Long) -> Unit,
    ): AdbOperationResult<String>
    suspend fun fastbootPull(
        action: String,
        partition: String,
        file: File,
        expectedSession: String,
        onProgress: (Long, Long) -> Unit,
    ): AdbOperationResult<String>
    suspend fun fastbootSummary(): AdbOperationResult<FastbootDeviceSummary>
    suspend fun reboot(mode: RebootMode, deviceId: String): AdbOperationResult<String>
    suspend fun pair(host: String, port: Int, pairingCode: String): AdbOperationResult<Unit>
    suspend fun refreshDeviceInfo(): AdbOperationResult<DeviceInfo>
    suspend fun runShell(
        command: String,
        timeoutMillis: Long? = 30_000,
        onOutput: ((String) -> Unit)? = null,
    ): AdbOperationResult<ShellCommandResult>
    suspend fun install(
        apkFile: File,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null,
    ): AdbOperationResult<Unit>
    suspend fun listPackages(): AdbOperationResult<List<AppInfo>>
    suspend fun launchApp(packageName: String): AdbOperationResult<Unit>
    suspend fun forceStopApp(packageName: String): AdbOperationResult<Unit>
    suspend fun setAppEnabled(packageName: String, enabled: Boolean): AdbOperationResult<Unit>
    suspend fun exportAppApk(packageName: String, localFile: File): AdbOperationResult<File>
    suspend fun uninstall(packageName: String): AdbOperationResult<Unit>
    suspend fun listFiles(remotePath: String): AdbOperationResult<List<RemoteFileEntry>>
    suspend fun makeDirectory(remotePath: String): AdbOperationResult<Unit>
    suspend fun makeDirectories(remotePath: String): AdbOperationResult<Unit>
    suspend fun deleteFile(remotePath: String, isDirectory: Boolean): AdbOperationResult<Unit>
    suspend fun renameFile(remotePath: String, newName: String): AdbOperationResult<Unit>
    suspend fun push(
        localFile: File,
        remotePath: String,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null,
    ): AdbOperationResult<Unit>
    suspend fun pull(
        remotePath: String,
        localFile: File,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null,
    ): AdbOperationResult<Unit>
    suspend fun captureScreenshot(localFile: File): AdbOperationResult<File>
    suspend fun disconnect()
    fun sessionKind(): AdbSessionKind
    fun isActiveUsbDevice(deviceName: String): Boolean
}

class DefaultAdbRepository(
    private val kadbManager: KadbManager,
    private val fastbootOtgManager: FastbootOtgManager,
    private val usbOtgHost: UsbOtgHost,
    private val recentDeviceStore: RecentDeviceStore,
    private val settingsStore: AppSettingsStore,
) : AdbRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 串行化 Fastboot 会话操作，避免刷新摘要、传输与断开并发访问同一个 USB 接口。 */
    private val fastbootMutex = Mutex()

    /** 串行化连接、断开与设备信息刷新，避免多指镜像或页面并发操作同一 ADB 会话。 */
    private val connectionMutex = Mutex()
    private val recentDeviceState = MutableStateFlow(emptyList<AdbDevice>())
    private val deviceInfoState = MutableStateFlow(DeviceInfo())

    override val recentDevices: Flow<List<AdbDevice>> = recentDeviceState.asStateFlow()
    override val selectedDeviceInfo: Flow<DeviceInfo> = deviceInfoState.asStateFlow()

    init {
        scope.launch {
            recentDeviceStore.devices.collect { devices ->
                connectionMutex.withLock {
                    val connectedIds = recentDeviceState.value
                        .filter { it.connectionState == ConnectionState.Connected }
                        .map { it.id }
                        .toSet()
                    val activeUsb = recentDeviceState.value.filter {
                        it.linkKind == AdbLinkKind.UsbOtg &&
                            it.connectionState == ConnectionState.Connected
                    }
                    recentDeviceState.value = activeUsb + devices.map { device ->
                        if (device.id in connectedIds) {
                            device.copy(
                                connectionState = ConnectionState.Connected,
                                lastConnectedText = appString(R.string.repo_status_just_connected),
                            )
                        } else {
                            device
                        }
                    }
                }
            }
        }
    }

    override suspend fun connect(host: String, port: Int): AdbOperationResult<String> =
        connectionMutex.withLock {
            fastbootMutex.withLock { disconnectLocked() }
            val settings = settingsStore.settings.first()
            val result = kadbManager.connect(
                host = host,
                port = port,
                connectTimeoutMillis = settings.connectionTimeoutSeconds * 1_000,
                socketTimeoutMillis = settings.commandTimeoutSeconds * 1_000,
            )
            if (result is AdbOperationResult.Success) {
                persistConnectedDevice(
                    AdbDevice(
                        id = "$host:$port",
                        name = appString(R.string.repo_device_name_android),
                        host = host,
                        port = port,
                        type = DeviceType.Unknown,
                        connectionState = ConnectionState.Connected,
                        lastConnectedText = appString(R.string.repo_status_just_connected),
                        linkKind = AdbLinkKind.Wifi,
                    ),
                )
            }
            result.logFailure(DiagnosticModule.WifiAdb, appString(R.string.diag_op_connect_device), "$host:$port")
        }

    override suspend fun adoptWifiConnection(host: String, port: Int): AdbOperationResult<String> =
        connectionMutex.withLock {
            // 释放 Fastboot/OTG 会话；旧 WiFi 会话由 kadbManager 在验证新连接后按单设备规则替换。
            fastbootMutex.withLock { fastbootOtgManager.disconnect() }
            kadbManager.clearUsbFastbootSession()
            val result = kadbManager.adoptWifiConnection("$host:$port")
            if (result is AdbOperationResult.Success) {
                markConnectedDevices(ConnectionState.Disconnected)
                persistConnectedDevice(
                    AdbDevice(
                        id = "$host:$port",
                        name = appString(R.string.repo_device_name_android),
                        host = host,
                        port = port,
                        type = DeviceType.Unknown,
                        connectionState = ConnectionState.Connected,
                        lastConnectedText = appString(R.string.repo_status_just_connected),
                        linkKind = AdbLinkKind.Wifi,
                    ),
                )
            }
            result.logFailure(DiagnosticModule.WifiAdb, appString(R.string.diag_op_connect_device), "$host:$port")
        }

    override suspend fun enableTcpIp(port: Int): AdbOperationResult<String> {
        return kadbManager.enableTcpIp(port)
            .logFailure(DiagnosticModule.WifiAdb, appString(R.string.diag_op_enable_tcp_port), port.toString())
    }

    override suspend fun connectUsbOtg(deviceName: String): AdbOperationResult<String> =
        connectionMutex.withLock {
            val device = usbOtgHost.getDevice(deviceName)
                ?: return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.repo_usb_device_disconnected),
                    suggestion = appString(R.string.repo_usb_device_disconnected_suggestion),
                )
            if (!usbOtgHost.hasPermission(device)) {
                return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.repo_usb_permission_missing),
                    suggestion = appString(R.string.repo_usb_permission_missing_suggestion),
                )
            }

            fastbootMutex.withLock { disconnectLocked() }
            val settings = settingsStore.settings.first()
            val mode = usbOtgHost.attachments.value.firstOrNull { it.deviceName == deviceName }?.mode
                ?: return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.repo_usb_mode_unknown),
                    suggestion = appString(R.string.repo_usb_mode_unknown_suggestion),
                )

            val result = when (mode) {
                UsbOtgMode.Adb -> kadbManager.connectUsb(
                    usbManager = usbOtgHost.usbManager(),
                    device = device,
                    connectTimeoutMillis = settings.connectionTimeoutSeconds * 1_000,
                    socketTimeoutMillis = settings.commandTimeoutSeconds * 1_000,
                )
                UsbOtgMode.Fastboot -> fastbootMutex.withLock {
                    fastbootOtgManager.connect(
                        usbManager = usbOtgHost.usbManager(),
                        device = device,
                    )
                }
            }

            if (result is AdbOperationResult.Success) {
                when (mode) {
                    UsbOtgMode.Adb -> {
                        persistConnectedDevice(
                            AdbDevice(
                                id = "usb-otg:$deviceName",
                                name = appString(R.string.repo_device_name_usb),
                                host = "usb-otg",
                                port = 0,
                                type = DeviceType.Unknown,
                                connectionState = ConnectionState.Connected,
                                lastConnectedText = appString(R.string.repo_status_just_connected),
                                linkKind = AdbLinkKind.UsbOtg,
                            ),
                        )
                    }
                    UsbOtgMode.Fastboot -> {
                        kadbManager.markUsbFastbootSession(deviceName)
                        persistConnectedDevice(
                            AdbDevice(
                                id = "fastboot:$deviceName",
                                name = appString(R.string.repo_device_name_fastboot),
                                host = "fastboot",
                                port = 0,
                                type = DeviceType.Unknown,
                                connectionState = ConnectionState.Connected,
                                lastConnectedText = appString(R.string.repo_status_fastboot_connected),
                                linkKind = AdbLinkKind.UsbOtg,
                            ),
                        )
                    }
                }
            }

            result.logFailure(DiagnosticModule.UsbOtg, appString(R.string.diag_op_usb_otg_connect), deviceName)
        }

    override suspend fun runFastbootCommand(command: String): AdbOperationResult<String> =
        fastbootMutex.withLock {
            if (kadbManager.sessionKind() != AdbSessionKind.UsbFastboot) {
                return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.repo_not_fastboot),
                    suggestion = appString(R.string.fastboot_connect_via_usb_otg_suggestion),
                )
            }
            try {
                fastbootOtgManager.sendCommand(command)
                    .logFailure(DiagnosticModule.Fastboot, appString(R.string.diag_op_fastboot_command), command.take(80))
            } finally {
                clearClosedFastbootSession()
            }
        }

    override suspend fun fastbootCommand(
        command: String,
        expectedSession: String,
    ): AdbOperationResult<String> = fastbootMutex.withLock {
        if (!matchesFastbootSession(expectedSession)) {
            return@withLock notFastbootFailure()
        }
        try {
            fastbootOtgManager.sendCommand(command)
                .logFailure(DiagnosticModule.Fastboot, appString(R.string.diag_op_fastboot_command), command.take(80))
        } finally {
            clearClosedFastbootSession()
        }
    }

    override suspend fun fastbootImage(
        action: String,
        partition: String,
        stream: FileInputStream,
        size: Long,
        maxChunkSize: Long?,
        expectedSession: String,
        onProgress: (Long, Long) -> Unit,
    ): AdbOperationResult<String> = fastbootMutex.withLock {
        if (!matchesFastbootSession(expectedSession)) {
            return@withLock notFastbootFailure()
        }
        try {
            fastbootOtgManager.image(action, partition, stream, size, maxChunkSize, expectedSession, onProgress)
                .logFailure(DiagnosticModule.Fastboot, appString(R.string.diag_op_fastboot_image), action)
        } finally {
            clearClosedFastbootSession()
        }
    }

    override suspend fun fastbootPull(
        action: String,
        partition: String,
        file: File,
        expectedSession: String,
        onProgress: (Long, Long) -> Unit,
    ): AdbOperationResult<String> = fastbootMutex.withLock {
        if (!matchesFastbootSession(expectedSession)) {
            return@withLock notFastbootFailure()
        }
        try {
            fastbootOtgManager.pull(action, partition, file, expectedSession, onProgress)
                .logFailure(DiagnosticModule.Fastboot, appString(R.string.diag_op_fastboot_pull), action)
        } finally {
            clearClosedFastbootSession()
        }
    }

    override suspend fun reboot(mode: RebootMode, deviceId: String): AdbOperationResult<String> =
        fastbootMutex.withLock {
            if (recentDeviceState.value.none { it.id == deviceId && it.connectionState == ConnectionState.Connected }) {
                return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.kadb_not_connected),
                    suggestion = appString(R.string.kadb_connect_before_shell_suggestion),
                )
            }
            val result = when (kadbManager.sessionKind()) {
                AdbSessionKind.UsbFastboot -> fastbootOtgManager.sendCommand(mode.fastbootCommand)
                AdbSessionKind.Wifi, AdbSessionKind.UsbAdb -> kadbManager.reboot(mode.adbTarget)
                AdbSessionKind.None -> return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.kadb_not_connected),
                    suggestion = appString(R.string.kadb_connect_before_shell_suggestion),
                )
            }
            if (result is AdbOperationResult.Success) {
                withContext(NonCancellable) { disconnectLocked() }
            } else {
                clearClosedFastbootSession()
                (result as? AdbOperationResult.Failure)?.let { failure ->
                    failure.alsoLog(DiagnosticModule.Fastboot, appString(R.string.diag_op_fastboot_reboot), mode.name)
                }
            }
            result
        }

    override suspend fun fastbootSummary(): AdbOperationResult<FastbootDeviceSummary> =
        fastbootMutex.withLock {
            try {
                fastbootOtgManager.readSummary()
                    .logFailure(DiagnosticModule.Fastboot, appString(R.string.fastboot_summary_title))
            } finally {
                clearClosedFastbootSession()
            }
        }

    private fun matchesFastbootSession(expectedSession: String): Boolean =
        kadbManager.sessionKind() == AdbSessionKind.UsbFastboot &&
            fastbootOtgManager.currentSessionId() == expectedSession

    private fun notFastbootFailure() = AdbOperationResult.Failure(
        message = appString(R.string.repo_not_fastboot),
        suggestion = appString(R.string.fastboot_connect_via_usb_otg_suggestion),
    )

    private suspend fun clearClosedFastbootSession() {
        if (
            kadbManager.sessionKind() == AdbSessionKind.UsbFastboot &&
            fastbootOtgManager.currentDeviceName() == null
        ) {
            withContext(NonCancellable) { disconnectLocked() }
        }
    }

    override suspend fun pair(host: String, port: Int, pairingCode: String): AdbOperationResult<Unit> {
        return kadbManager.pair(host, port, pairingCode)
            .logFailure(DiagnosticModule.Pairing, appString(R.string.diag_op_wireless_pair), "$host:$port")
    }

    override suspend fun refreshDeviceInfo(): AdbOperationResult<DeviceInfo> =
        connectionMutex.withLock {
            refreshDeviceInfoLocked()
        }

    private suspend fun refreshDeviceInfoLocked(): AdbOperationResult<DeviceInfo> {
        if (kadbManager.sessionKind() == AdbSessionKind.UsbFastboot) {
            return AdbOperationResult.Failure(
                message = appString(R.string.repo_fastboot_no_device_info),
                suggestion = appString(R.string.repo_fastboot_no_device_info_suggestion),
            )
        }
        val result = kadbManager.fetchDeviceInfo()
        if (result is AdbOperationResult.Success) {
            deviceInfoState.value = result.data
        } else {
            deviceInfoState.value = DeviceInfo()
            markConnectedDevices(ConnectionState.Offline)
        }
        return result.logFailure(DiagnosticModule.WifiAdb, appString(R.string.diag_op_refresh_device_info))
    }

    override suspend fun runShell(
        command: String,
        timeoutMillis: Long?,
        onOutput: ((String) -> Unit)?,
    ): AdbOperationResult<ShellCommandResult> {
        if (kadbManager.sessionKind() == AdbSessionKind.UsbFastboot) {
            return AdbOperationResult.Failure(
                message = appString(R.string.repo_fastboot_no_shell),
                suggestion = appString(R.string.repo_fastboot_no_shell_suggestion),
            )
        }
        return kadbManager.shell(command, timeoutMillis = timeoutMillis, onOutput = onOutput)
            .logFailure(DiagnosticModule.Shell, appString(R.string.diag_op_run_shell), command.take(80))
    }

    override suspend fun install(
        apkFile: File,
        onProgress: ((transferred: Long, total: Long) -> Unit)?,
    ): AdbOperationResult<Unit> {
        return kadbManager.install(apkFile, onProgress)
            .logFailure(DiagnosticModule.Install, appString(R.string.diag_op_install_apk), apkFile.name)
    }

    override suspend fun listPackages(): AdbOperationResult<List<AppInfo>> {
        return kadbManager.listPackages()
            .logFailure(DiagnosticModule.Apps, appString(R.string.diag_op_list_apps))
    }

    override suspend fun launchApp(packageName: String): AdbOperationResult<Unit> {
        return kadbManager.launchApp(packageName)
            .logFailure(DiagnosticModule.Apps, appString(R.string.diag_op_launch_app), packageName)
    }

    override suspend fun forceStopApp(packageName: String): AdbOperationResult<Unit> {
        return kadbManager.forceStopApp(packageName)
            .logFailure(DiagnosticModule.Apps, appString(R.string.diag_op_stop_app), packageName)
    }

    override suspend fun setAppEnabled(packageName: String, enabled: Boolean): AdbOperationResult<Unit> {
        return kadbManager.setAppEnabled(packageName, enabled)
            .logFailure(DiagnosticModule.Apps, if (enabled) appString(R.string.diag_op_enable_app) else appString(R.string.diag_op_disable_app), packageName)
    }

    override suspend fun exportAppApk(packageName: String, localFile: File): AdbOperationResult<File> {
        return kadbManager.exportAppApk(packageName, localFile)
            .logFailure(DiagnosticModule.Apps, appString(R.string.diag_op_export_apk), packageName)
    }

    override suspend fun uninstall(packageName: String): AdbOperationResult<Unit> {
        return kadbManager.uninstall(packageName)
            .logFailure(DiagnosticModule.Apps, appString(R.string.diag_op_uninstall_app), packageName)
    }

    override suspend fun listFiles(remotePath: String): AdbOperationResult<List<RemoteFileEntry>> {
        return kadbManager.listFiles(remotePath)
            .logFailure(DiagnosticModule.Files, appString(R.string.diag_op_list_directory), remotePath)
    }

    override suspend fun makeDirectory(remotePath: String): AdbOperationResult<Unit> {
        return kadbManager.makeDirectory(remotePath)
            .logFailure(DiagnosticModule.Files, appString(R.string.diag_op_create_folder), remotePath)
    }

    override suspend fun makeDirectories(remotePath: String): AdbOperationResult<Unit> {
        return kadbManager.makeDirectories(remotePath)
            .logFailure(DiagnosticModule.Files, appString(R.string.diag_op_create_folders), remotePath)
    }

    override suspend fun deleteFile(remotePath: String, isDirectory: Boolean): AdbOperationResult<Unit> {
        return kadbManager.deleteFile(remotePath, isDirectory)
            .logFailure(DiagnosticModule.Files, if (isDirectory) appString(R.string.diag_op_delete_directory) else appString(R.string.diag_op_delete_file), remotePath)
    }

    override suspend fun renameFile(remotePath: String, newName: String): AdbOperationResult<Unit> {
        return kadbManager.renameFile(remotePath, newName)
            .logFailure(DiagnosticModule.Files, appString(R.string.diag_op_rename), remotePath)
    }

    override suspend fun push(
        localFile: File,
        remotePath: String,
        onProgress: ((transferred: Long, total: Long) -> Unit)?,
    ): AdbOperationResult<Unit> {
        return kadbManager.push(localFile, remotePath, onProgress)
            .logFailure(DiagnosticModule.Files, appString(R.string.diag_op_push_file), remotePath)
    }

    override suspend fun pull(
        remotePath: String,
        localFile: File,
        onProgress: ((transferred: Long, total: Long) -> Unit)?,
    ): AdbOperationResult<Unit> {
        return kadbManager.pull(remotePath, localFile, onProgress)
            .logFailure(DiagnosticModule.Files, appString(R.string.diag_op_pull_file), remotePath)
    }

    override suspend fun captureScreenshot(localFile: File): AdbOperationResult<File> {
        return kadbManager.captureScreenshot(localFile)
            .logFailure(DiagnosticModule.Screenshot, appString(R.string.diag_op_screenshot))
    }

    override suspend fun disconnect() =
        connectionMutex.withLock {
            fastbootMutex.withLock { disconnectLocked() }
        }

    private suspend fun disconnectLocked() {
        kadbManager.disconnect()
        fastbootOtgManager.disconnect()
        kadbManager.clearUsbFastbootSession()
        val next = recentDeviceState.value.map {
            it.copy(connectionState = ConnectionState.Disconnected)
        }
        recentDeviceState.value = next
        deviceInfoState.value = DeviceInfo()
    }

    override fun sessionKind(): AdbSessionKind = kadbManager.sessionKind()

    override fun isActiveUsbDevice(deviceName: String): Boolean {
        return kadbManager.isActiveUsbDevice(deviceName) ||
            fastbootOtgManager.currentDeviceName() == deviceName
    }
    private suspend fun persistConnectedDevice(connectedDevice: AdbDevice) {
        recentDeviceState.value = upsertRecentDevice(connectedDevice)
        if (connectedDevice.linkKind == AdbLinkKind.Wifi) {
            recentDeviceStore.upsert(connectedDevice.copy(connectionState = ConnectionState.Disconnected))
        }

        val unknown = appString(R.string.unknown)
        if (connectedDevice.linkKind == AdbLinkKind.Wifi || connectedDevice.host == "usb-otg") {
            val infoResult = refreshDeviceInfoLocked()
            if (infoResult is AdbOperationResult.Success) {
                val deviceName = listOf(infoResult.data.brand, infoResult.data.model)
                    .filter { it != unknown }
                    .joinToString(" ")
                    .ifBlank { appString(R.string.repo_device_name_android) }
                val namedDevice = connectedDevice.copy(name = deviceName)
                recentDeviceState.value = upsertRecentDevice(namedDevice)
                if (namedDevice.linkKind == AdbLinkKind.Wifi) {
                    recentDeviceStore.upsert(namedDevice.copy(connectionState = ConnectionState.Disconnected))
                }
            }
        }
    }

    private fun upsertRecentDevice(device: AdbDevice): List<AdbDevice> {
        val others = recentDeviceState.value.filter {
            it.id != device.id && it.linkKind == AdbLinkKind.Wifi
        }
        return (listOf(device) + others).take(MaxRecentDevices)
    }

    private fun markConnectedDevices(connectionState: ConnectionState) {
        val next = recentDeviceState.value.map { device ->
            if (device.connectionState == ConnectionState.Connected) {
                device.copy(connectionState = connectionState)
            } else {
                device
            }
        }
        recentDeviceState.value = next
    }

    private companion object {
        const val MaxRecentDevices = 8
    }
}

private fun <T> AdbOperationResult<T>.logFailure(
    module: DiagnosticModule,
    operation: String,
    target: String? = null,
): AdbOperationResult<T> {
    if (this is AdbOperationResult.Failure) {
        alsoLog(module, operation, target)
    }
    return this
}
