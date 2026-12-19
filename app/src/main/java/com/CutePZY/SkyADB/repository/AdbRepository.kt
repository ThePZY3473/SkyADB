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
import com.CutePZY.SkyADB.model.RemoteFileEntry
import com.CutePZY.SkyADB.model.ShellCommandResult
import com.CutePZY.SkyADB.usb.UsbOtgHost
import com.CutePZY.SkyADB.usb.UsbOtgMode
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

interface AdbRepository {
    val recentDevices: Flow<List<AdbDevice>>
    val selectedDeviceInfo: Flow<DeviceInfo>
    suspend fun connect(host: String, port: Int): AdbOperationResult<String>
    suspend fun connectUsbOtg(deviceName: String): AdbOperationResult<String>
    /** 让设备 adbd 切换到 TCP 模式监听指定端口（等价于 `adb tcpip <port>`）。 */
    suspend fun enableTcpIp(port: Int): AdbOperationResult<String>
    suspend fun runFastbootCommand(command: String): AdbOperationResult<String>
    suspend fun pair(host: String, port: Int, pairingCode: String): AdbOperationResult<Unit>
    suspend fun refreshDeviceInfo(): AdbOperationResult<DeviceInfo>
    suspend fun runShell(command: String): AdbOperationResult<ShellCommandResult>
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
    suspend fun pull(remotePath: String, localFile: File): AdbOperationResult<Unit>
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

    private val recentDeviceState = MutableStateFlow(emptyList<AdbDevice>())
    private val deviceInfoState = MutableStateFlow(DeviceInfo())

    override val recentDevices: Flow<List<AdbDevice>> = recentDeviceState.asStateFlow()
    override val selectedDeviceInfo: Flow<DeviceInfo> = deviceInfoState.asStateFlow()

    init {
        scope.launch {
            recentDeviceStore.devices.collect { devices ->
                val connectedIds = recentDeviceState.value
                    .filter { it.connectionState == ConnectionState.Connected }
                    .map { it.id }
                    .toSet()
                recentDeviceState.value = devices.map { device ->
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

    override suspend fun connect(host: String, port: Int): AdbOperationResult<String> {
        disconnect()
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
        return result.logFailure(DiagnosticModule.WifiAdb, appString(R.string.diag_op_connect_device), "$host:$port")
    }

    override suspend fun enableTcpIp(port: Int): AdbOperationResult<String> {
        return kadbManager.enableTcpIp(port)
            .logFailure(DiagnosticModule.WifiAdb, appString(R.string.diag_op_enable_tcp_port), port.toString())
    }

    override suspend fun connectUsbOtg(deviceName: String): AdbOperationResult<String> {
        val device = usbOtgHost.getDevice(deviceName)
            ?: return AdbOperationResult.Failure(
                message = appString(R.string.repo_usb_device_disconnected),
                suggestion = appString(R.string.repo_usb_device_disconnected_suggestion),
            )
        if (!usbOtgHost.hasPermission(device)) {
            return AdbOperationResult.Failure(
                message = appString(R.string.repo_usb_permission_missing),
                suggestion = appString(R.string.repo_usb_permission_missing_suggestion),
            )
        }

        disconnect()
        val settings = settingsStore.settings.first()
        val mode = usbOtgHost.attachments.value.firstOrNull { it.deviceName == deviceName }?.mode
            ?: return AdbOperationResult.Failure(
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
            UsbOtgMode.Fastboot -> fastbootOtgManager.connect(
                usbManager = usbOtgHost.usbManager(),
                device = device,
            )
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

        return result.logFailure(DiagnosticModule.UsbOtg, appString(R.string.diag_op_usb_otg_connect), deviceName)
    }

    override suspend fun runFastbootCommand(command: String): AdbOperationResult<String> {
        if (kadbManager.sessionKind() != AdbSessionKind.UsbFastboot) {
            return AdbOperationResult.Failure(
                message = appString(R.string.repo_not_fastboot),
                suggestion = appString(R.string.fastboot_connect_via_usb_otg_suggestion),
            )
        }
        return fastbootOtgManager.sendCommand(command)
            .logFailure(DiagnosticModule.Fastboot, appString(R.string.diag_op_fastboot_command), command.take(80))
    }

    override suspend fun pair(host: String, port: Int, pairingCode: String): AdbOperationResult<Unit> {
        return kadbManager.pair(host, port, pairingCode)
            .logFailure(DiagnosticModule.Pairing, appString(R.string.diag_op_wireless_pair), "$host:$port")
    }

    override suspend fun refreshDeviceInfo(): AdbOperationResult<DeviceInfo> {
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

    override suspend fun runShell(command: String): AdbOperationResult<ShellCommandResult> {
        if (kadbManager.sessionKind() == AdbSessionKind.UsbFastboot) {
            return AdbOperationResult.Failure(
                message = appString(R.string.repo_fastboot_no_shell),
                suggestion = appString(R.string.repo_fastboot_no_shell_suggestion),
            )
        }
        return kadbManager.shell(command)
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

    override suspend fun pull(remotePath: String, localFile: File): AdbOperationResult<Unit> {
        return kadbManager.pull(remotePath, localFile)
            .logFailure(DiagnosticModule.Files, appString(R.string.diag_op_pull_file), remotePath)
    }

    override suspend fun captureScreenshot(localFile: File): AdbOperationResult<File> {
        return kadbManager.captureScreenshot(localFile)
            .logFailure(DiagnosticModule.Screenshot, appString(R.string.diag_op_screenshot))
    }

    override suspend fun disconnect() {
        kadbManager.disconnect()
        fastbootOtgManager.disconnect()
        kadbManager.clearUsbFastbootSession()
        val next = recentDeviceState.value.map {
            it.copy(connectionState = ConnectionState.Disconnected)
        }
        recentDeviceState.value = next
        deviceInfoState.value = DeviceInfo()
        scope.launch {
            recentDeviceStore.saveDevices(next)
        }
    }

    override fun sessionKind(): AdbSessionKind = kadbManager.sessionKind()

    override fun isActiveUsbDevice(deviceName: String): Boolean {
        return kadbManager.isActiveUsbDevice(deviceName) ||
            fastbootOtgManager.currentDeviceName() == deviceName
    }
    private suspend fun persistConnectedDevice(connectedDevice: AdbDevice) {
        recentDeviceState.value = upsertRecentDevice(connectedDevice)
        recentDeviceStore.upsert(connectedDevice.copy(connectionState = ConnectionState.Disconnected))

        val unknown = appString(R.string.unknown)
        if (connectedDevice.linkKind == AdbLinkKind.Wifi) {
            val infoResult = refreshDeviceInfo()
            if (infoResult is AdbOperationResult.Success) {
                val deviceName = listOf(infoResult.data.brand, infoResult.data.model)
                    .filter { it != unknown }
                    .joinToString(" ")
                    .ifBlank { appString(R.string.repo_device_name_android) }
                val namedDevice = connectedDevice.copy(name = deviceName)
                recentDeviceState.value = upsertRecentDevice(namedDevice)
                recentDeviceStore.upsert(namedDevice.copy(connectionState = ConnectionState.Disconnected))
            }
        } else if (connectedDevice.host == "usb-otg") {
            val infoResult = refreshDeviceInfo()
            if (infoResult is AdbOperationResult.Success) {
                val deviceName = listOf(infoResult.data.brand, infoResult.data.model)
                    .filter { it != unknown }
                    .joinToString(" ")
                    .ifBlank { appString(R.string.repo_device_name_usb) }
                val namedDevice = connectedDevice.copy(name = deviceName)
                recentDeviceState.value = upsertRecentDevice(namedDevice)
                recentDeviceStore.upsert(namedDevice.copy(connectionState = ConnectionState.Disconnected))
            }
        }
    }

    private fun upsertRecentDevice(device: AdbDevice): List<AdbDevice> {
        val others = recentDeviceState.value.filterNot { it.id == device.id }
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
