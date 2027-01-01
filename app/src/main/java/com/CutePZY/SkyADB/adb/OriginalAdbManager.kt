package com.CutePZY.SkyADB.adb

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.AppInfo
import com.CutePZY.SkyADB.model.DeviceInfo
import com.CutePZY.SkyADB.model.RemoteFileEntry
import com.CutePZY.SkyADB.model.ShellCommandResult
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 原版 adb 外部二进制的执行层。
 *
 * 所有操作都通过 APK 内置的 adb client（nativeLibraryDir/libskyadb_adb.so）完成，
 * 使用独立的 HOME / TMPDIR 与可配置的 ANDROID_ADB_SERVER_PORT。
 * 原版模式只维护一个当前设备（[serial]），多设备路由仅在内置 kadb 模式提供。
 */
internal object OriginalAdbManager {
    private val sessionMutex = Mutex()

    /** 原版会话代际标识：同一设备重连后旧令牌也会失效。 */
    private data class SessionToken(val serial: String, val generation: Long)

    @Volatile private var serial: String? = null
    @Volatile private var endpoint: String? = null
    @Volatile private var kind: AdbSessionKind = AdbSessionKind.None
    @Volatile private var connectedFlag: Boolean = false
    @Volatile private var sessionGeneration: Long = 0L

    fun sessionKind(): AdbSessionKind = kind
    fun currentEndpoint(): String? = endpoint
    fun sessionToken(): Any? = serial?.takeIf { connectedFlag && kind != AdbSessionKind.UsbFastboot }
        ?.let { SessionToken(it, sessionGeneration) }
    fun isConnected(): Boolean = connectedFlag && serial != null
    fun activeSerial(): String? = serial

    fun isActiveUsbDevice(deviceName: String): Boolean = when (kind) {
        AdbSessionKind.UsbAdb -> endpoint == "usb-otg:$deviceName"
        AdbSessionKind.UsbFastboot -> endpoint == "fastboot:$deviceName"
        AdbSessionKind.None, AdbSessionKind.Wifi -> false
    }

    suspend fun <T> withSession(token: Any, action: suspend () -> T): T = sessionMutex.withLock {
        check(token == sessionToken()) { "ADB session changed" }
        action()
    }

    private suspend fun adb(args: List<String>, timeoutMillis: Long? = 30_000, extraEnv: Map<String, String> = emptyMap()): ProcessOutput =
        OriginalTools.runAdb(AppServices.context, AdbRuntime.serverPort, args, timeoutMillis, extraEnv)

    private suspend fun deviceAdb(args: List<String>, timeoutMillis: Long? = 30_000, extraEnv: Map<String, String> = emptyMap()): ProcessOutput {
        val target = serial ?: return ProcessOutput(1, "", appString(R.string.kadb_not_connected))
        return adb(listOf("-s", target) + args, timeoutMillis, extraEnv)
    }

    private fun notConnected(): AdbOperationResult.Failure = AdbOperationResult.Failure(
        message = appString(R.string.kadb_not_connected),
        suggestion = appString(R.string.kadb_connect_before_shell_suggestion),
    )

    private fun missingTools(): AdbOperationResult.Failure = AdbOperationResult.Failure(
        message = appString(R.string.adb_external_tools_missing),
        suggestion = appString(R.string.adb_external_tools_missing_suggestion),
    )

    private suspend fun resetSessionLocked() {
        val oldSerial = serial
        val oldKind = kind
        if (oldSerial != null && oldKind == AdbSessionKind.Wifi) {
            runCatching { adb(listOf("disconnect", oldSerial), timeoutMillis = 8_000) }
        }
        UsbFdBroker.stop()
        serial = null
        endpoint = null
        kind = AdbSessionKind.None
        connectedFlag = false
        sessionGeneration++
    }

    suspend fun connect(
        host: String,
        port: Int,
        connectTimeoutMillis: Int = 10_000,
        socketTimeoutMillis: Int = 30_000,
    ): AdbOperationResult<String> = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            resetSessionLocked()
            if (!OriginalTools.isAvailable(AppServices.context)) return@withLock missingTools()
            val target = "$host:$port"
            val output = adb(listOf("connect", target), timeoutMillis = connectTimeoutMillis.toLong().coerceAtLeast(20_000))
            val text = output.combined
            val looksConnected = Regex("(?i)(connected to|already connected to)").containsMatchIn(text) &&
                !Regex("(?i)(failed to connect|unable to connect|cannot connect|refused)").containsMatchIn(text)
            if (output.exitCode != 0 || !looksConnected) {
                return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.kadb_cannot_connect_device),
                    suggestion = text.ifBlank { appString(R.string.kadb_cannot_connect_suggestion) },
                )
            }
            val state = adb(listOf("-s", target, "get-state"), timeoutMillis = socketTimeoutMillis.toLong().coerceAtLeast(10_000))
            if (state.exitCode != 0 || state.stdout.trim() != "device") {
                return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.kadb_cannot_connect_device),
                    suggestion = state.combined.ifBlank { appString(R.string.kadb_cannot_connect_suggestion) },
                )
            }
            serial = target
            endpoint = target
            kind = AdbSessionKind.Wifi
            connectedFlag = true
            AdbOperationResult.Success(target)
        }
    }

    /**
     * 原版模式连接 USB ADB：通过 UsbFdBroker 把 UsbDeviceConnection 的 fd 交给
     * LD_PRELOAD 的 USB shim，再让 adb server 发现并连接该 USB 设备。
     */
    suspend fun connectUsb(
        usbManager: UsbManager,
        device: UsbDevice,
        connectTimeoutMillis: Int = 10_000,
        socketTimeoutMillis: Int = 30_000,
    ): AdbOperationResult<String> = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            resetSessionLocked()
            if (!OriginalTools.isAvailable(AppServices.context)) return@withLock missingTools()
            if (!usbManager.hasPermission(device)) {
                return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.repo_usb_permission_missing),
                    suggestion = appString(R.string.repo_usb_permission_missing_suggestion),
                )
            }
            if (!UsbFdBroker.isShimAvailable(AppServices.context)) {
                return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.adb_external_usb_unavailable),
                    suggestion = appString(R.string.adb_external_usb_unavailable_suggestion),
                )
            }
            val started = UsbFdBroker.start(AppServices.context, usbManager, device)
            if (started !is AdbOperationResult.Success) {
                return@withLock started as AdbOperationResult.Failure
            }
            try {
                // 先确保旧 server 已退出，再用带 shim 的环境启动新 server；否则新 client 会复用
                // 没有继承 USB fd 的旧 server，导致 USB 设备始终无法被发现。
                val shimEnv = UsbFdBroker.shimEnv(AppServices.context)
                stopAdbServerForUsb(shimEnv)
                val deadline = System.currentTimeMillis() + maxOf(connectTimeoutMillis, 15_000).toLong() + 30_000
                var found: String? = null
                while (System.currentTimeMillis() < deadline) {
                    val devices = adb(listOf("devices"), timeoutMillis = 15_000, extraEnv = shimEnv)
                    val candidate = parseUsbSerial(devices.stdout)
                    if (candidate != null) {
                        found = candidate
                        break
                    }
                    Thread.sleep(700)
                }
                if (found == null) {
                    UsbFdBroker.stop()
                    return@withLock AdbOperationResult.Failure(
                        message = appString(R.string.kadb_usb_otg_connect_failed),
                        suggestion = appString(R.string.usb_connection_hint),
                    )
                }
                val state = adb(listOf("-s", found, "get-state"), timeoutMillis = socketTimeoutMillis.toLong().coerceAtLeast(10_000))
                if (state.exitCode != 0 || state.stdout.trim() != "device") {
                    UsbFdBroker.stop()
                    return@withLock AdbOperationResult.Failure(
                        message = appString(R.string.kadb_usb_otg_connect_failed),
                        suggestion = state.combined.ifBlank { appString(R.string.usb_connection_hint) },
                    )
                }
                serial = found
                endpoint = "usb-otg:${device.deviceName}"
                kind = AdbSessionKind.UsbAdb
                connectedFlag = true
                AdbOperationResult.Success(endpoint!!)
            } catch (error: Throwable) {
                UsbFdBroker.stop()
                AdbOperationResult.Failure(
                    message = appString(R.string.kadb_usb_otg_connect_failed),
                    suggestion = error.message ?: appString(R.string.usb_connection_hint),
                    cause = error,
                )
            }
        }
    }

    /** 确保旧的 adb server 已退出；仅 kill-server 返回 0 时端口仍可能短暂占用。 */
    private suspend fun stopAdbServerForUsb(shimEnv: Map<String, String>) {
        repeat(3) {
            runCatching { adb(listOf("kill-server"), timeoutMillis = 8_000, extraEnv = shimEnv) }
            val deadline = System.currentTimeMillis() + 2_500
            while (System.currentTimeMillis() < deadline && isAdbServerPortOpen()) {
                Thread.sleep(100)
            }
            if (!isAdbServerPortOpen()) return
        }
    }

    private fun isAdbServerPortOpen(): Boolean = try {
        java.net.Socket().use { socket ->
            socket.connect(java.net.InetSocketAddress("127.0.0.1", AdbRuntime.serverPort), 200)
            true
        }
    } catch (_: Exception) {
        false
    }

    private fun parseUsbSerial(output: String): String? {
        val rows = output.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("List of devices") && !it.startsWith("*") }
            .map { it.split(Regex("\\s+")) }
            .filter { parts -> parts.size >= 2 && parts[1] == "device" }
        return rows.firstOrNull { it[0].startsWith("usb:") }?.get(0)
            ?: rows.firstOrNull { !it[0].startsWith("emulator-") && !it[0].contains(":") }?.get(0)
    }

    suspend fun enableTcpIp(port: Int): AdbOperationResult<String> {
        if (serial == null) return AdbOperationResult.Failure(appString(R.string.kadb_not_connected), appString(R.string.adb_5555_connect_first))
        val output = deviceAdb(listOf("tcpip", port.toString()), timeoutMillis = 20_000)
        return if (output.exitCode == 0) {
            AdbOperationResult.Success(output.combined)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.adb_5555_switch_failed),
                suggestion = output.combined.ifBlank { appString(R.string.kadb_command_failed_suggestion) },
            )
        }
    }

    suspend fun hostService(service: String): AdbOperationResult<String> {
        if (serial == null) return notConnected()
        val args: List<String> = when {
            service == "reboot:" || service.startsWith("reboot:") ->
                listOf("reboot") + service.substringAfter("reboot:").takeIf { it.isNotBlank() }?.let { listOf(it) }.orEmpty()
            service == "root:" -> listOf("root")
            service == "unroot:" -> listOf("unroot")
            service == "remount:" -> listOf("remount")
            service.startsWith("tcpip:") -> listOf("tcpip", service.substringAfter("tcpip:"))
            service.startsWith("shell:") -> listOf("shell", service.substringAfter("shell:"))
            else -> return AdbOperationResult.Failure(
                message = appString(R.string.kadb_command_failed),
                suggestion = appString(R.string.kadb_command_failed_suggestion),
            )
        }
        val output = deviceAdb(args, timeoutMillis = 30_000)
        return if (output.exitCode == 0) {
            AdbOperationResult.Success(output.combined)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_command_failed),
                suggestion = output.combined.ifBlank { appString(R.string.kadb_command_failed_suggestion) },
            )
        }
    }

    suspend fun reboot(mode: String = ""): AdbOperationResult<String> {
        val suffix = mode.trim().lowercase()
        val allowed = setOf("", "bootloader", "recovery", "fastboot", "sideload", "sideload-auto-reboot")
        if (suffix !in allowed) {
            return AdbOperationResult.Failure(
                message = appString(R.string.adb_shell_invalid_reboot_mode, mode),
                suggestion = appString(R.string.adb_shell_reboot_usage),
            )
        }
        if (serial == null) return notConnected()
        val args = listOf("reboot") + if (suffix.isEmpty()) emptyList() else listOf(suffix)
        val output = deviceAdb(args, timeoutMillis = 15_000)
        return if (output.exitCode == 0) {
            AdbOperationResult.Success(output.combined)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_command_failed),
                suggestion = output.combined.ifBlank { appString(R.string.kadb_command_failed_suggestion) },
            )
        }
    }

    suspend fun pair(
        host: String,
        port: Int,
        pairingCode: String,
        name: String = "sky adb",
    ): AdbOperationResult<Unit> {
        if (!OriginalTools.isAvailable(AppServices.context)) return missingTools()
        val output = adb(listOf("pair", "$host:$port", pairingCode), timeoutMillis = 30_000)
        val text = output.combined
        return if (output.exitCode == 0 && !Regex("(?i)(failed|error|unable)").containsMatchIn(text)) {
            AdbOperationResult.Success(Unit)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_pair_failed),
                suggestion = text.ifBlank { appString(R.string.kadb_pair_failed_suggestion) },
            )
        }
    }

    suspend fun shell(
        command: String,
        maxOutputBytes: Int = 1_000_000,
        timeoutMillis: Long? = 30_000,
        onOutput: ((String) -> Unit)? = null,
    ): AdbOperationResult<ShellCommandResult> {
        val target = serial ?: return notConnected()
        val output = OriginalTools.streamAdb(
            context = AppServices.context,
            serverPort = AdbRuntime.serverPort,
            args = listOf("-s", target, "shell", command),
            workingDir = OriginalTools.shellWorkDir(AppServices.context),
            timeoutMillis = timeoutMillis,
            maxOutputBytes = maxOutputBytes,
            onOutput = onOutput,
        )
        if (output.timedOut) {
            return AdbOperationResult.Failure(
                message = appString(R.string.shell_execute_timeout),
                suggestion = appString(R.string.shell_execute_timeout_hint),
            )
        }
        return AdbOperationResult.Success(
            ShellCommandResult(
                command = command,
                output = output.stdout + if (output.truncated) "\n[output truncated]" else "",
                errorOutput = output.stderr,
                exitCode = output.exitCode,
            )
        )
    }

    /**
     * 接管外部 `adb connect` 已建立的 WiFi 连接，不重复执行 connect。
     *
     * 先验证 `-s target get-state` 为 device，再按单设备规则释放旧会话，
     * 避免旧连接与新接管连接并存。
     */
    suspend fun adoptWifiConnection(target: String): AdbOperationResult<String> = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            if (serial == target && kind == AdbSessionKind.Wifi && connectedFlag) {
                return@withLock AdbOperationResult.Success(target)
            }
            if (!OriginalTools.isAvailable(AppServices.context)) return@withLock missingTools()
            val state = adb(listOf("-s", target, "get-state"), timeoutMillis = 15_000)
            if (state.exitCode != 0 || state.stdout.trim() != "device") {
                return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.kadb_cannot_connect_device),
                    suggestion = state.combined.ifBlank { appString(R.string.kadb_cannot_connect_suggestion) },
                )
            }
            resetSessionLocked()
            serial = target
            endpoint = target
            kind = AdbSessionKind.Wifi
            connectedFlag = true
            AdbOperationResult.Success(target)
        }
    }

    suspend fun fetchDeviceInfo(): AdbOperationResult<DeviceInfo> {
        if (serial == null) {
            return AdbOperationResult.Failure(
                message = appString(R.string.kadb_not_connected),
                suggestion = appString(R.string.kadb_connect_before_device_info_suggestion),
            )
        }
        return try {
            val unknown = appString(R.string.unknown)
            val properties = parseDeviceProperties(shell("getprop").successText())
            fun property(key: String) = properties[key]?.takeIf { it.isNotBlank() } ?: unknown
            val resolution = parseResolution(shell("wm size").successText())
            val battery = parseBatteryLevel(shell("dumpsys battery").successText())
            AdbOperationResult.Success(
                DeviceInfo(
                    brand = property("ro.product.brand"),
                    manufacturer = property("ro.product.manufacturer"),
                    model = property("ro.product.model"),
                    device = property("ro.product.device"),
                    androidVersion = property("ro.build.version.release"),
                    sdk = property("ro.build.version.sdk"),
                    abi = property("ro.product.cpu.abi"),
                    buildId = property("ro.build.id"),
                    securityPatch = property("ro.build.version.security_patch"),
                    resolution = resolution,
                    battery = battery,
                )
            )
        } catch (error: Exception) {
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_read_device_info_failed),
                suggestion = appString(R.string.kadb_read_device_info_suggestion),
                cause = error,
            )
        }
    }

    suspend fun install(
        apkFile: File,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null,
    ): AdbOperationResult<Unit> {
        if (serial == null) {
            return AdbOperationResult.Failure(
                message = appString(R.string.kadb_not_connected),
                suggestion = appString(R.string.kadb_connect_before_install_suggestion),
            )
        }
        val total = apkFile.length()
        onProgress?.invoke(0, total)
        val output = deviceAdb(listOf("install", "-r", apkFile.absolutePath), timeoutMillis = 600_000)
        onProgress?.invoke(total, total)
        val text = output.combined
        return if (output.exitCode == 0 && text.contains("Success", ignoreCase = true)) {
            AdbOperationResult.Success(Unit)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_apk_install_failed),
                suggestion = text.ifBlank { appString(R.string.kadb_apk_install_fallback_suggestion) },
            )
        }
    }

    suspend fun uninstall(packageName: String): AdbOperationResult<Unit> {
        if (serial == null) {
            return AdbOperationResult.Failure(
                message = appString(R.string.kadb_not_connected),
                suggestion = appString(R.string.kadb_connect_before_uninstall_suggestion),
            )
        }
        val output = deviceAdb(listOf("uninstall", packageName), timeoutMillis = 60_000)
        val text = output.combined
        return if (output.exitCode == 0 && text.contains("Success", ignoreCase = true)) {
            AdbOperationResult.Success(Unit)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_app_uninstall_failed),
                suggestion = text.ifBlank { appString(R.string.kadb_app_uninstall_suggestion) },
            )
        }
    }

    suspend fun forceStopApp(packageName: String): AdbOperationResult<Unit> =
        appShellAction(
            command = "am force-stop ${shellQuote(packageName)}",
            failureMessage = appString(R.string.kadb_app_stop_failed),
            failureSuggestion = appString(R.string.kadb_app_stop_suggestion),
        )

    suspend fun launchApp(packageName: String): AdbOperationResult<Unit> =
        appShellAction(
            command = "monkey -p ${shellQuote(packageName)} 1",
            failureMessage = appString(R.string.kadb_app_launch_failed),
            failureSuggestion = appString(R.string.kadb_app_launch_suggestion),
        )

    private suspend fun appShellAction(command: String, failureMessage: String, failureSuggestion: String): AdbOperationResult<Unit> {
        return when (val result = shell(command)) {
            is AdbOperationResult.Failure -> result
            is AdbOperationResult.Success -> if (result.data.exitCode == 0) {
                AdbOperationResult.Success(Unit)
            } else {
                AdbOperationResult.Failure(
                    message = failureMessage,
                    suggestion = result.data.errorOutput.ifBlank { result.data.output }.ifBlank { failureSuggestion },
                )
            }
        }
    }

    suspend fun setAppEnabled(packageName: String, enabled: Boolean): AdbOperationResult<Unit> {
        val command = if (enabled) "pm enable ${shellQuote(packageName)}" else "pm disable-user --user 0 ${shellQuote(packageName)}"
        return when (val result = shell(command)) {
            is AdbOperationResult.Failure -> result
            is AdbOperationResult.Success -> {
                if (result.data.exitCode != 0) {
                    return AdbOperationResult.Failure(
                        message = appString(if (enabled) R.string.kadb_app_enable_failed else R.string.kadb_app_disable_failed),
                        suggestion = result.data.errorOutput.ifBlank { appString(R.string.kadb_app_toggle_suggestion) },
                    )
                }
                when (val verified = verifyAppEnabled(packageName, enabled)) {
                    is AdbOperationResult.Failure -> verified
                    is AdbOperationResult.Success -> if (verified.data) {
                        AdbOperationResult.Success(Unit)
                    } else {
                        AdbOperationResult.Failure(
                            message = appString(R.string.kadb_app_toggle_not_effective),
                            suggestion = appString(R.string.kadb_app_toggle_not_effective_suggestion),
                        )
                    }
                }
            }
        }
    }

    private suspend fun verifyAppEnabled(packageName: String, wantEnabled: Boolean): AdbOperationResult<Boolean> {
        val result = shell("pm list packages -d")
        if (result !is AdbOperationResult.Success) return AdbOperationResult.Success(true)
        val disabled = parsePackageNames(result.data.output).toSet()
        return AdbOperationResult.Success((packageName !in disabled) == wantEnabled)
    }

    suspend fun exportAppApk(packageName: String, localFile: File): AdbOperationResult<File> {
        val pathResult = when (val result = shell("pm path ${shellQuote(packageName)}")) {
            is AdbOperationResult.Failure -> return result
            is AdbOperationResult.Success -> result.data
        }
        if (pathResult.exitCode != 0) {
            return AdbOperationResult.Failure(
                message = appString(R.string.kadb_apk_export_failed),
                suggestion = pathResult.errorOutput.ifBlank { appString(R.string.kadb_apk_export_check_exist_suggestion) },
            )
        }
        val apkPath = parseApkPaths(pathResult.output).singleOrNull()
            ?: return AdbOperationResult.Failure(
                message = appString(R.string.kadb_apk_export_failed),
                suggestion = appString(R.string.kadb_apk_export_single_only_suggestion),
            )
        localFile.parentFile?.mkdirs()
        return when (val pullResult = pull(apkPath, localFile)) {
            is AdbOperationResult.Success -> AdbOperationResult.Success(localFile)
            is AdbOperationResult.Failure -> AdbOperationResult.Failure(
                message = appString(R.string.kadb_apk_export_failed),
                suggestion = pullResult.suggestion,
                cause = pullResult.cause,
            )
        }
    }

    suspend fun listPackages(): AdbOperationResult<List<AppInfo>> {
        if (serial == null) {
            return AdbOperationResult.Failure(
                message = appString(R.string.kadb_not_connected),
                suggestion = appString(R.string.kadb_connect_before_list_apps_suggestion),
            )
        }
        return try {
            suspend fun names(command: String): List<String> {
                val result = shell(command)
                check(result is AdbOperationResult.Success && result.data.exitCode == 0) { "Package listing failed" }
                return parsePackageNames((result as AdbOperationResult.Success).data.output)
            }
            val disabled = names("pm list packages -d").toSet()
            val users = names("pm list packages -3").map { AppInfo(it, it, isSystem = false, enabled = it !in disabled) }
            val system = names("pm list packages -s").map { AppInfo(it, it, isSystem = true, enabled = it !in disabled) }
            AdbOperationResult.Success((users + system).sortedBy { it.packageName })
        } catch (error: Exception) {
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_list_apps_failed),
                suggestion = error.message ?: appString(R.string.kadb_list_apps_suggestion),
                cause = error,
            )
        }
    }

    suspend fun listFiles(remotePath: String): AdbOperationResult<List<RemoteFileEntry>> {
        if (serial == null) {
            return AdbOperationResult.Failure(
                message = appString(R.string.kadb_not_connected),
                suggestion = appString(R.string.kadb_connect_before_list_apps_suggestion),
            )
        }
        val parent = remotePath.trimEnd('/').ifBlank { "/" }
        val command = "cd ${shellQuote(parent)} 2>/dev/null || exit 1; " +
            "for f in * .[!.]* ..?*; do [ -e \"\$f\" ] || continue; stat -c '%f|%s|%Y|%n' -- \"\$f\"; done"
        return when (val result = shell(command, maxOutputBytes = 4_000_000, timeoutMillis = 30_000)) {
            is AdbOperationResult.Failure -> result
            is AdbOperationResult.Success -> {
                if (result.data.exitCode != 0) {
                    AdbOperationResult.Failure(
                        message = appString(R.string.kadb_list_dir_failed),
                        suggestion = result.data.errorOutput.ifBlank { result.data.output }.ifBlank { appString(R.string.kadb_list_dir_suggestion) },
                    )
                } else {
                    try {
                        val entries = result.data.output.lineSequence()
                            .filter { it.isNotBlank() }
                            .mapNotNull { line ->
                                val parts = line.split('|', limit = 4)
                                if (parts.size < 4) return@mapNotNull null
                                val mode = parts[0].trim().toLongOrNull(16) ?: return@mapNotNull null
                                val size = parts[1].trim().toLongOrNull() ?: 0L
                                val modified = parts[2].trim().toLongOrNull()?.times(1000L) ?: 0L
                                val name = parts[3]
                                if (name == "." || name == "..") return@mapNotNull null
                                val path = if (parent == "/") "/$name" else "$parent/$name"
                                RemoteFileEntry(
                                    name = name,
                                    path = path,
                                    isDirectory = (mode and 0xF000L) == 0x4000L,
                                    sizeBytes = size,
                                    modifiedMillis = modified,
                                )
                            }
                            .sortedWith(compareBy<RemoteFileEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
                            .toList()
                        AdbOperationResult.Success(entries)
                    } catch (error: Exception) {
                        AdbOperationResult.Failure(
                            message = appString(R.string.kadb_list_dir_failed),
                            suggestion = error.message ?: appString(R.string.kadb_list_dir_suggestion),
                            cause = error,
                        )
                    }
                }
            }
        }
    }

    suspend fun makeDirectory(remotePath: String): AdbOperationResult<Unit> =
        mkdirCommand("mkdir ${shellQuote(remotePath)}")

    suspend fun makeDirectories(remotePath: String): AdbOperationResult<Unit> =
        mkdirCommand("mkdir -p ${shellQuote(remotePath)}")

    private suspend fun mkdirCommand(command: String): AdbOperationResult<Unit> =
        when (val result = shell(command)) {
            is AdbOperationResult.Failure -> result
            is AdbOperationResult.Success -> if (result.data.exitCode == 0) {
                AdbOperationResult.Success(Unit)
            } else {
                AdbOperationResult.Failure(
                    message = appString(R.string.kadb_mkdir_failed),
                    suggestion = result.data.errorOutput.ifBlank { appString(R.string.kadb_mkdir_suggestion) },
                )
            }
        }

    suspend fun deleteFile(remotePath: String, isDirectory: Boolean): AdbOperationResult<Unit> {
        val target = remotePath.trim()
        if (target.isEmpty() || target.trimEnd('/').isEmpty()) {
            return AdbOperationResult.Failure(
                message = appString(R.string.error_delete_failed),
                suggestion = appString(R.string.kadb_delete_suggestion),
            )
        }
        val command = if (isDirectory) "rm -rf ${shellQuote(target)}" else "rm -f ${shellQuote(target)}"
        return when (val result = shell(command)) {
            is AdbOperationResult.Failure -> result
            is AdbOperationResult.Success -> if (result.data.exitCode == 0) {
                AdbOperationResult.Success(Unit)
            } else {
                AdbOperationResult.Failure(
                    message = appString(R.string.error_delete_failed),
                    suggestion = result.data.errorOutput.ifBlank { appString(R.string.kadb_delete_suggestion) },
                )
            }
        }
    }

    suspend fun renameFile(remotePath: String, newName: String): AdbOperationResult<Unit> {
        val parent = remotePath.trimEnd('/').substringBeforeLast('/', missingDelimiterValue = "/")
        val target = if (parent == "/") "/$newName" else "$parent/$newName"
        return when (val result = shell("mv ${shellQuote(remotePath)} ${shellQuote(target)}")) {
            is AdbOperationResult.Failure -> result
            is AdbOperationResult.Success -> if (result.data.exitCode == 0) {
                AdbOperationResult.Success(Unit)
            } else {
                AdbOperationResult.Failure(
                    message = appString(R.string.error_rename_failed),
                    suggestion = result.data.errorOutput.ifBlank { appString(R.string.kadb_rename_suggestion) },
                )
            }
        }
    }

    suspend fun push(
        localFile: File,
        remotePath: String,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null,
    ): AdbOperationResult<Unit> {
        if (serial == null) {
            return AdbOperationResult.Failure(
                message = appString(R.string.kadb_not_connected),
                suggestion = appString(R.string.kadb_connect_before_push_suggestion),
            )
        }
        val total = localFile.length()
        onProgress?.invoke(0, total)
        val output = deviceAdb(listOf("push", localFile.absolutePath, remotePath), timeoutMillis = 1_800_000)
        onProgress?.invoke(total, total)
        val text = output.combined
        return if (output.exitCode == 0 && !Regex("(?i)(error:|failed to copy|no such file|remote doesn't exist)").containsMatchIn(text)) {
            AdbOperationResult.Success(Unit)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_push_failed),
                suggestion = text.ifBlank { appString(R.string.kadb_push_fallback_suggestion) },
            )
        }
    }

    suspend fun pull(
        remotePath: String,
        localFile: File,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null,
    ): AdbOperationResult<Unit> {
        val target = serial
        if (target == null) {
            return AdbOperationResult.Failure(
                message = appString(R.string.kadb_not_connected),
                suggestion = appString(R.string.kadb_connect_before_pull_suggestion),
            )
        }
        localFile.parentFile?.mkdirs()
        onProgress?.invoke(0L, 0L)
        // 优先使用 exec-out cat 流式写入本地文件，以便按真实字节数回报进度。
        val streaming = OriginalTools.streamAdbToFile(
            context = AppServices.context,
            serverPort = AdbRuntime.serverPort,
            args = listOf("-s", target, "exec-out", "cat ${shellQuote(remotePath)}"),
            outputFile = localFile,
            timeoutMillis = 1_800_000,
            onBytes = { transferred -> onProgress?.invoke(transferred, 0L) },
        )
        val streamingErrorText = streaming.stderr
        val streamingFailed = streaming.timedOut || streaming.exitCode != 0 ||
            Regex("(?i)(no such file|permission denied|is a directory|not a regular file)")
                .containsMatchIn(streamingErrorText)
        if (!streamingFailed && localFile.exists()) {
            val size = localFile.length()
            onProgress?.invoke(size, size)
            return AdbOperationResult.Success(Unit)
        }
        // 部分旧设备不支持 exec-out 时回退到传统 adb pull。
        localFile.delete()
        val output = deviceAdb(listOf("pull", remotePath, localFile.absolutePath), timeoutMillis = 1_800_000)
        val text = output.combined.ifBlank { streamingErrorText }
        return if (output.exitCode == 0 && !Regex("(?i)(error:|failed to pull|no such file|remote object).*").containsMatchIn(text) && localFile.exists()) {
            val size = localFile.length()
            onProgress?.invoke(size, size)
            AdbOperationResult.Success(Unit)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_pull_failed),
                suggestion = text.ifBlank { appString(R.string.kadb_pull_suggestion) },
            )
        }
    }

    suspend fun captureScreenshot(localFile: File): AdbOperationResult<File> {
        val remotePath = "/sdcard/Download/adb-manager-screenshot-${System.currentTimeMillis()}.png"
        when (val captureResult = shell("screencap -p $remotePath")) {
            is AdbOperationResult.Failure -> return captureResult
            is AdbOperationResult.Success -> {
                if (captureResult.data.exitCode != 0) {
                    return AdbOperationResult.Failure(
                        message = appString(R.string.kadb_screenshot_failed),
                        suggestion = captureResult.data.errorOutput.ifBlank { appString(R.string.kadb_screenshot_suggestion) },
                    )
                }
                localFile.parentFile?.mkdirs()
                val pullResult = pull(remotePath, localFile)
                shell("rm ${shellQuote(remotePath)}")
                return when (pullResult) {
                    is AdbOperationResult.Success -> AdbOperationResult.Success(localFile)
                    is AdbOperationResult.Failure -> pullResult
                }
            }
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        sessionMutex.withLock { resetSessionLocked() }
    }

    suspend fun markUsbFastbootSession(deviceName: String) = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            resetSessionLocked()
            endpoint = "fastboot:$deviceName"
            kind = AdbSessionKind.UsbFastboot
            connectedFlag = true
        }
    }

    suspend fun clearUsbFastbootSession() = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            if (kind == AdbSessionKind.UsbFastboot) {
                endpoint = null
                kind = AdbSessionKind.None
                connectedFlag = false
            }
        }
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\"'\"'") + "'"

    private fun parseResolution(output: String): String =
        output.lineSequence()
            .firstOrNull { it.contains("Physical size") || it.contains("Override size") }
            ?.substringAfter(":")?.trim()?.ifBlank { null } ?: appString(R.string.unknown)

    private fun parseBatteryLevel(output: String): String {
        val level = output.lineSequence().firstOrNull { it.trim().startsWith("level:") }?.substringAfter(":")?.trim()
        return if (level.isNullOrBlank()) appString(R.string.unknown) else "$level%"
    }

    private fun parsePackageNames(output: String): List<String> =
        output.lineSequence().map { it.trim() }.filter { it.startsWith("package:") }
            .map { it.removePrefix("package:") }.filter { it.isNotBlank() }.toList()

    private fun parseApkPaths(output: String): List<String> =
        output.lineSequence().map { it.trim() }.filter { it.startsWith("package:") }
            .map { it.removePrefix("package:") }.filter { it.endsWith(".apk", ignoreCase = true) }.toList()

    private fun AdbOperationResult<ShellCommandResult>.successText(): String =
        (this as? AdbOperationResult.Success)?.data?.output.orEmpty()
}
