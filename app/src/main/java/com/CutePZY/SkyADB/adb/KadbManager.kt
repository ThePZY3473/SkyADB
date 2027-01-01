package com.CutePZY.SkyADB.adb

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import com.flyfishxu.kadb.Kadb
import com.flyfishxu.kadb.usb.KadbUsb
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.AppInfo
import com.CutePZY.SkyADB.model.DeviceInfo
import com.CutePZY.SkyADB.model.RemoteFileEntry
import com.CutePZY.SkyADB.model.ShellCommandResult
import com.CutePZY.SkyADB.model.operationCatching
import com.CutePZY.SkyADB.scrcpy.KadbMirrorTransport
import com.CutePZY.SkyADB.scrcpy.MirrorTransport
import com.CutePZY.SkyADB.scrcpy.OriginalMirrorTransport
import java.io.File
import java.net.SocketTimeoutException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okio.sink
import okio.source

enum class AdbSessionKind {
    None,
    Wifi,
    UsbAdb,
    UsbFastboot,
}

internal fun parseDeviceProperties(output: String): Map<String, String> =
    output.lineSequence().mapNotNull { line ->
        val separator = line.indexOf("]: [")
        if (!line.startsWith('[') || separator < 1 || !line.endsWith(']')) return@mapNotNull null
        line.substring(1, separator) to line.substring(separator + 4, line.lastIndex).trim()
    }.toMap()

class KadbManager {
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionMutex = Mutex()
    @Volatile private var activeKadb: Kadb? = null
    @Volatile private var activeEndpoint: String? = null

    @Volatile private var sessionKind: AdbSessionKind = AdbSessionKind.None

    /** AI 工具侧持有的当前会话标识，避免主会话切换后误操作旧连接。 */
    internal fun sessionToken(): Any? =
        if (AdbRuntime.isOriginal) OriginalAdbManager.sessionToken() else activeKadb

    internal fun isConnected(): Boolean =
        if (AdbRuntime.isOriginal) OriginalAdbManager.isConnected() else activeKadb?.connectionCheck() == true

    /** 在同一主会话锁内执行操作，sessionMutex 防止中途被其他连接/断开替换。 */
    internal suspend fun <T> withSession(token: Any, action: suspend () -> T): T {
        if (AdbRuntime.isOriginal) return OriginalAdbManager.withSession(token, action)
        return sessionMutex.withLock {
            check(activeKadb === token) { "ADB session changed" }
            action()
        }
    }

    suspend fun connect(
        host: String,
        port: Int,
        connectTimeoutMillis: Int = 10_000,
        socketTimeoutMillis: Int = 30_000,
    ): AdbOperationResult<String> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.connect(host, port, connectTimeoutMillis, socketTimeoutMillis)
            sessionMutex.withLock {
                disconnectAdbOnlyLocked()
                openKadbSessionLocked(
                    host = host,
                    port = port,
                    connectTimeoutMillis = connectTimeoutMillis,
                    socketTimeoutMillis = socketTimeoutMillis,
                    sessionKind = AdbSessionKind.Wifi,
                    endpoint = "$host:$port",
                )
            }
        }

    private suspend fun openKadbSessionLocked(
        host: String,
        port: Int,
        connectTimeoutMillis: Int,
        socketTimeoutMillis: Int,
        sessionKind: AdbSessionKind,
        endpoint: String,
    ): AdbOperationResult<String> {
        activeKadb?.close()
        activeKadb = null
        return operationCatching {
            val kadb = Kadb.create(host, port, connectTimeoutMillis, socketTimeoutMillis)
            try {
                probeConnection(kadb, maxOf(connectTimeoutMillis, socketTimeoutMillis))
                activeKadb = kadb
                activeEndpoint = endpoint
                this.sessionKind = sessionKind
                AdbOperationResult.Success(endpoint)
            } catch (error: Throwable) {
                kadb.close()
                throw error
            }
        }
            .getOrElse { error ->
                AdbOperationResult.Failure(
                    message = appString(R.string.kadb_cannot_connect_device),
                    suggestion = appString(R.string.kadb_cannot_connect_suggestion),
                    cause = error,
                )
            }
    }

    suspend fun connectUsb(
        usbManager: UsbManager,
        device: UsbDevice,
        connectTimeoutMillis: Int = 10_000,
        socketTimeoutMillis: Int = 30_000,
    ): AdbOperationResult<String> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.connectUsb(usbManager, device, connectTimeoutMillis, socketTimeoutMillis)
            sessionMutex.withLock {
                disconnectLocked()
                operationCatching {
                    check(usbManager.hasPermission(device)) {
                        appString(R.string.repo_usb_permission_missing)
                    }
                    val client = KadbUsb.create(AppServices.context, device)
                    try {
                        probeConnection(client, maxOf(connectTimeoutMillis, socketTimeoutMillis))
                        activeKadb = client
                        activeEndpoint = "usb-otg:${device.deviceName}"
                        sessionKind = AdbSessionKind.UsbAdb
                        AdbOperationResult.Success(activeEndpoint!!)
                    } catch (error: Throwable) {
                        client.close()
                        throw error
                    }
                }
                    .getOrElse { error ->
                        AdbOperationResult.Failure(
                            message = appString(R.string.kadb_usb_otg_connect_failed),
                            suggestion = appString(R.string.usb_connection_hint),
                            cause = error,
                        )
                    }
            }
        }

    /** Closing Kadb aborts its pending USB request/socket; cancelling a Job alone cannot. */
    private suspend fun probeConnection(client: Kadb, timeoutMillis: Int) {
        try {
            withTimeout(timeoutMillis.toLong()) {
                suspendCancellableCoroutine<Unit> { continuation ->
                    continuation.invokeOnCancellation { client.close() }
                    bridgeScope.launch {
                        val result = operationCatching {
                            check(client.shell("echo kadb_ready").exitCode == 0) {
                                "ADB probe failed"
                            }
                        }
                        if (continuation.isActive) continuation.resumeWith(result)
                        else client.close()
                    }
                }
            }
        } catch (error: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            throw SocketTimeoutException("ADB authorization timed out after ${timeoutMillis}ms")
                .apply { initCause(error) }
        }
    }

    /**
     * 以主机命令方式让设备 adbd 切换到 TCP 模式并监听指定端口，等价于 `adb tcpip <port>`。
     *
     * 这是开启固定端口的标准做法，适用于所有 Android 版本；
     * 相比 `setprop service.adb.tcp.port`（Android 11+ 常被忽略）更可靠。
     * 切换成功后设备会断开当前会话，调用方需自行等待并重连。
     */
    suspend fun enableTcpIp(port: Int): AdbOperationResult<String> = withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.enableTcpIp(port)
        val kadb = activeKadb
            ?: return@withContext AdbOperationResult.Failure(
                message = appString(R.string.kadb_not_connected),
                suggestion = appString(R.string.adb_5555_connect_first),
            )
        operationCatching {
            val stream = kadb.open("tcpip:$port")
            val reply = try {
                stream.source.readUtf8()
            } catch (_: Throwable) {
                // adbd 切模式后会立即断开，读不到回复属正常
                ""
            } finally {
                runCatching { stream.close() }
            }
            AdbOperationResult.Success(reply)
        }.getOrElse { error ->
            AdbOperationResult.Failure(
                message = appString(R.string.adb_5555_switch_failed),
                suggestion = error.message.orEmpty(),
                cause = error,
            )
        }
    }

    /**
     * 向 adbd 发送主机服务指令（如 `reboot:`、`reboot:bootloader`、`root:`、`unroot:`、`remount:`）。
     *
     * 与 `open("tcpip:$port")` 一样直接走 kadb 的 service 通道，不依赖 adb 二进制。
     * 部分指令（如 reboot）会让设备立即断开，可能读不到回复。
     */
    suspend fun hostService(service: String): AdbOperationResult<String> = withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.hostService(service)
        val kadb = activeKadb
            ?: return@withContext AdbOperationResult.Failure(
                message = appString(R.string.kadb_not_connected),
                suggestion = appString(R.string.kadb_connect_before_shell_suggestion),
            )
        operationCatching {
            val stream = kadb.open(service)
            val reply = try {
                stream.source.readUtf8()
            } catch (_: Throwable) {
                ""
            } finally {
                runCatching { stream.close() }
            }
            AdbOperationResult.Success(reply)
        }.getOrElse { error ->
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_command_failed),
                suggestion = error.message ?: appString(R.string.kadb_command_failed_suggestion),
                cause = error,
            )
        }
    }

    /** 发送 `adb reboot [mode]` 等价指令。 */
    suspend fun reboot(mode: String = ""): AdbOperationResult<String> {
        if (AdbRuntime.isOriginal) return OriginalAdbManager.reboot(mode)
        val suffix = mode.trim().lowercase()
        val allowed = setOf("", "bootloader", "recovery", "fastboot", "sideload", "sideload-auto-reboot")
        if (suffix !in allowed) {
            return AdbOperationResult.Failure(
                message = appString(R.string.adb_shell_invalid_reboot_mode, mode),
                suggestion = appString(R.string.adb_shell_reboot_usage),
            )
        }
        return hostService("reboot:$suffix")
    }

    suspend fun pair(
        host: String,
        port: Int,
        pairingCode: String,
        name: String = "sky adb",
    ): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.pair(host, port, pairingCode, name)
            operationCatching {
                Kadb.pair(host, port, pairingCode, name)
                AdbOperationResult.Success(Unit)
            }
                .getOrElse { error ->
                    AdbOperationResult.Failure(
                        message = appString(R.string.kadb_pair_failed),
                        suggestion = appString(R.string.kadb_pair_failed_suggestion),
                        cause = error,
                    )
                }
        }

    /** 以有界分块方式读取 shell 输出，避免完整缓存设备响应。 */
    suspend fun shell(
        command: String,
        maxOutputBytes: Int = 1_000_000,
        timeoutMillis: Long? = 30_000,
        onOutput: ((String) -> Unit)? = null,
    ): AdbOperationResult<ShellCommandResult> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.shell(command, maxOutputBytes, timeoutMillis, onOutput)
            val client = activeKadb ?: return@withContext AdbOperationResult.Failure(
                appString(R.string.kadb_not_connected), appString(R.string.kadb_connect_before_shell_suggestion),
            )
            operationCatching {
                withTimeoutOrNull(timeoutMillis ?: Long.MAX_VALUE) {
                    val v2 = client.supportsFeature("shell_v2")
                    val exitMarker = "\n__skyadb_exit_${java.util.UUID.randomUUID()}__"
                    val legacyCommand = "sh -c ${shellQuote(command)}; printf '${exitMarker.replace("\n", "\\n")}%d\\n' \$?"
                    val stream = client.open(if (v2) "shell,v2,raw:$command" else "shell:$legacyCommand")
                    coroutineScope {
                        val watcher = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
                            try { awaitCancellation() } finally { runCatching { stream.close() } }
                        }
                        try {
                            val out = java.io.ByteArrayOutputStream()
                            val err = java.io.ByteArrayOutputStream()
                            var truncated = false
                            var exit = -1
                            val buffer = ByteArray(8192)
                            val readContext = currentCoroutineContext()
                            val streamDecoder = onOutput?.let { Utf8ChunkDecoder(it) }
                            fun consume(length: Long, destination: java.io.ByteArrayOutputStream) {
                                var left = length
                                while (left > 0) {
                                    readContext.ensureActive()
                                    val n = stream.source.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                                    if (n < 0) throw java.io.EOFException()
                                    val keep = minOf(n, (maxOutputBytes - destination.size()).coerceAtLeast(0))
                                    if (keep > 0) destination.write(buffer, 0, keep)
                                    if (streamDecoder != null && !truncated) {
                                        if (keep > 0) streamDecoder.decode(buffer, 0, keep)
                                        if (keep < n) streamDecoder.finish()
                                    }
                                    if (keep < n) truncated = true
                                    left -= n
                                }
                            }
                            if (v2) {
                                while (true) {
                                    val id = stream.source.readByte().toInt() and 0xff
                                    val length = stream.source.readIntLe()
                                    require(length >= 0 && (id == 1 || id == 2 || id == 3)) { "Invalid shell packet" }
                                    if (id == 3) {
                                        require(length == 1)
                                        exit = stream.source.readByte().toInt() and 0xff
                                        break
                                    }
                                    consume(length.toLong(), if (id == 1) out else err)
                                }
                            } else {
                                var tail = ByteArray(0)
                                fun keepOutput(bytes: ByteArray, length: Int, markTruncated: Boolean = true) {
                                    val keep = minOf(length, (maxOutputBytes - out.size()).coerceAtLeast(0))
                                    if (keep > 0) out.write(bytes, 0, keep)
                                    if (streamDecoder != null && !truncated) {
                                        if (keep > 0) streamDecoder.decode(bytes, 0, keep)
                                        if (keep < length) streamDecoder.finish()
                                    }
                                    if (markTruncated && keep < length) truncated = true
                                }
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val n = stream.source.read(buffer, 0, buffer.size)
                                    if (n < 0) break
                                    val combined = tail + buffer.copyOf(n)
                                    val emit = (combined.size - 128).coerceAtLeast(0)
                                    keepOutput(combined, emit)
                                    tail = combined.copyOfRange(emit, combined.size)
                                }
                                val text = tail.toString(Charsets.ISO_8859_1)
                                val marker = text.lastIndexOf(exitMarker)
                                val code = if (marker >= 0) text.substring(marker + exitMarker.length).trim().toIntOrNull() else null
                                if (code != null && code in 0..255) {
                                    exit = code
                                    // marker 之后是退出码文本，并非输出被截断
                                    keepOutput(tail, marker, markTruncated = false)
                                } else {
                                    keepOutput(tail, tail.size)
                                }
                            }
                            streamDecoder?.finish()
                            val suffix = if (truncated) "\n[output truncated]" else ""
                            AdbOperationResult.Success(
                                ShellCommandResult(
                                    command = command,
                                    output = out.toString("UTF-8") + suffix,
                                    errorOutput = err.toString("UTF-8"),
                                    exitCode = exit,
                                )
                            )
                        } finally {
                            watcher.cancel()
                            stream.close()
                        }
                    }
                } ?: throw SocketTimeoutException("Shell command timed out")
            }.getOrElse { error ->
                val timedOut = error is SocketTimeoutException
                AdbOperationResult.Failure(
                    message = appString(if (timedOut) R.string.shell_execute_timeout else R.string.kadb_command_failed),
                    suggestion = appString(if (timedOut) R.string.shell_execute_timeout_hint else R.string.kadb_command_failed_suggestion),
                    cause = error,
                )
            }
        }

    suspend fun fetchDeviceInfo(): AdbOperationResult<DeviceInfo> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.fetchDeviceInfo()
            val kadb =
                activeKadb
                    ?: return@withContext AdbOperationResult.Failure(
                        message = appString(R.string.kadb_not_connected),
                        suggestion = appString(R.string.kadb_connect_before_device_info_suggestion),
                    )

            operationCatching {
                val unknown = appString(R.string.unknown)
                val properties = parseDeviceProperties(kadb.shell("getprop").output)
                fun property(key: String) = properties[key]?.takeIf { it.isNotBlank() } ?: unknown
                val resolution = parseResolution(kadb.shell("wm size").output)
                val battery = parseBatteryLevel(kadb.shell("dumpsys battery").output)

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
            }
                .getOrElse { error ->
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
    ): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.install(apkFile, onProgress)
            val kadb =
                activeKadb
                    ?: return@withContext AdbOperationResult.Failure(
                        message = appString(R.string.kadb_not_connected),
                        suggestion = appString(R.string.kadb_connect_before_install_suggestion),
                    )

            operationCatching {
                val total = apkFile.length()
                apkFile.source().use { raw ->
                    val source =
                        if (onProgress == null) {
                            raw
                        } else {
                            CountingSource(raw, total, onProgress)
                        }
                    kadb.install(source, total)
                }
                AdbOperationResult.Success(Unit)
            }
                .getOrElse { error ->
                    AdbOperationResult.Failure(
                        message = appString(R.string.kadb_apk_install_failed),
                        suggestion =
                            adbFailureSuggestion(
                                error = error,
                                fallback = appString(R.string.kadb_apk_install_fallback_suggestion),
                            ),
                        cause = error,
                    )
                }
        }

    suspend fun uninstall(packageName: String): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.uninstall(packageName)
            val kadb =
                activeKadb
                    ?: return@withContext AdbOperationResult.Failure(
                        message = appString(R.string.kadb_not_connected),
                        suggestion = appString(R.string.kadb_connect_before_uninstall_suggestion),
                    )

            operationCatching {
                kadb.uninstall(packageName)
                AdbOperationResult.Success(Unit)
            }
                .getOrElse { error ->
                    AdbOperationResult.Failure(
                        message = appString(R.string.kadb_app_uninstall_failed),
                        suggestion = appString(R.string.kadb_app_uninstall_suggestion),
                        cause = error,
                    )
                }
        }

    suspend fun forceStopApp(packageName: String): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.forceStopApp(packageName)
            val result = shell("am force-stop ${shellQuote(packageName)}")
            when (result) {
                is AdbOperationResult.Success -> {
                    if (result.data.exitCode == 0) {
                        AdbOperationResult.Success(Unit)
                    } else {
                        AdbOperationResult.Failure(
                            message = appString(R.string.kadb_app_stop_failed),
                            suggestion =
                                result.data.errorOutput.ifBlank {
                                    appString(R.string.kadb_app_stop_suggestion)
                                },
                        )
                    }
                }
                is AdbOperationResult.Failure -> result
            }
        }

    suspend fun launchApp(packageName: String): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.launchApp(packageName)
            val result = shell("monkey -p ${shellQuote(packageName)} 1")
            when (result) {
                is AdbOperationResult.Success -> {
                    if (result.data.exitCode == 0) {
                        AdbOperationResult.Success(Unit)
                    } else {
                        AdbOperationResult.Failure(
                            message = appString(R.string.kadb_app_launch_failed),
                            suggestion =
                                result.data.errorOutput.ifBlank {
                                    appString(R.string.kadb_app_launch_suggestion)
                                },
                        )
                    }
                }
                is AdbOperationResult.Failure -> result
            }
        }

    suspend fun setAppEnabled(packageName: String, enabled: Boolean): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.setAppEnabled(packageName, enabled)
            val command =
                if (enabled) {
                    "pm enable ${shellQuote(packageName)}"
                } else {
                    "pm disable-user --user 0 ${shellQuote(packageName)}"
                }
            when (val result = shell(command)) {
                is AdbOperationResult.Failure -> result
                is AdbOperationResult.Success -> {
                    if (result.data.exitCode != 0) {
                        AdbOperationResult.Failure(
                            message =
                                appString(
                                    if (enabled) R.string.kadb_app_enable_failed
                                    else R.string.kadb_app_disable_failed
                                ),
                            suggestion =
                                result.data.errorOutput.ifBlank {
                                    appString(R.string.kadb_app_toggle_suggestion)
                                },
                        )
                    } else {
                        // 命令返回成功，但部分 OEM ROM 会静默忽略 pm disable-user，
                        // 因此回查设备真实状态；若实际状态与预期不符，如实报告而非假装成功。
                        when (val verified = verifyAppEnabled(packageName, enabled)) {
                            is AdbOperationResult.Failure -> verified
                            is AdbOperationResult.Success -> {
                                if (verified.data) {
                                    AdbOperationResult.Success(Unit)
                                } else {
                                    AdbOperationResult.Failure(
                                        message = appString(R.string.kadb_app_toggle_not_effective),
                                        suggestion =
                                            appString(R.string.kadb_app_toggle_not_effective_suggestion),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

    /**
     * 校验单个应用的启用状态是否与预期一致（与 [listPackages] 判定方式保持一致：
     * 包名不在 `pm list packages -d` 结果中即为已启用）。
     * 若校验命令本身执行失败，保守返回一致（true），避免误报成功为失败。
     */
    private suspend fun verifyAppEnabled(packageName: String, wantEnabled: Boolean): AdbOperationResult<Boolean> {
        val result = shell("pm list packages -d")
        if (result !is AdbOperationResult.Success) return AdbOperationResult.Success(true)
        val disabledPackages = parsePackageNames(result.data.output).toSet()
        val isEnabled = packageName !in disabledPackages
        return AdbOperationResult.Success(isEnabled == wantEnabled)
    }

    suspend fun exportAppApk(packageName: String, localFile: File): AdbOperationResult<File> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.exportAppApk(packageName, localFile)
            val pathResult =
                when (val result = shell("pm path ${shellQuote(packageName)}")) {
                    is AdbOperationResult.Failure -> return@withContext result
                    is AdbOperationResult.Success -> result.data
                }
            if (pathResult.exitCode != 0) {
                return@withContext AdbOperationResult.Failure(
                    message = appString(R.string.kadb_apk_export_failed),
                    suggestion =
                        pathResult.errorOutput.ifBlank {
                            appString(R.string.kadb_apk_export_check_exist_suggestion)
                        },
                )
            }

            val apkPath =
                parseApkPaths(pathResult.output).singleOrNull()
                    ?: return@withContext AdbOperationResult.Failure(
                        message = appString(R.string.kadb_apk_export_failed),
                        suggestion = appString(R.string.kadb_apk_export_single_only_suggestion),
                    )

            localFile.parentFile?.mkdirs()
            when (val pullResult = pull(apkPath, localFile)) {
                is AdbOperationResult.Success -> AdbOperationResult.Success(localFile)
                is AdbOperationResult.Failure ->
                    AdbOperationResult.Failure(
                        message = appString(R.string.kadb_apk_export_failed),
                        suggestion = pullResult.suggestion,
                        cause = pullResult.cause,
                    )
            }
        }

    suspend fun listPackages(): AdbOperationResult<List<AppInfo>> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.listPackages()
            val kadb =
                activeKadb
                    ?: return@withContext AdbOperationResult.Failure(
                        message = appString(R.string.kadb_not_connected),
                        suggestion = appString(R.string.kadb_connect_before_list_apps_suggestion),
                    )

            operationCatching {
                fun names(command: String): List<String> {
                    val result = kadb.shell(command)
                    check(result.exitCode == 0) { "Package listing failed" }
                    return parsePackageNames(result.output)
                }
                val disabled = names("pm list packages -d").toSet()
                val users =
                    names("pm list packages -3").map {
                        AppInfo(it, it, isSystem = false, enabled = it !in disabled)
                    }
                val system =
                    names("pm list packages -s").map {
                        AppInfo(it, it, isSystem = true, enabled = it !in disabled)
                    }
                AdbOperationResult.Success((users + system).sortedBy { it.packageName })
            }
                .getOrElse { error ->
                    AdbOperationResult.Failure(
                        message = appString(R.string.kadb_list_apps_failed),
                        suggestion = appString(R.string.kadb_list_apps_suggestion),
                        cause = error,
                    )
                }
        }

    suspend fun listFiles(remotePath: String): AdbOperationResult<List<RemoteFileEntry>> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.listFiles(remotePath)
            val client =
                activeKadb
                    ?: return@withContext AdbOperationResult.Failure(
                        appString(R.string.kadb_not_connected),
                        appString(R.string.kadb_connect_before_list_apps_suggestion),
                    )
            val parent = remotePath.trimEnd('/').ifBlank { "/" }
            operationCatching {
                client.openSync().use { sync ->
                    val entries = sync.list(parent).filter { it.name != "." && it.name != ".." }
                    val result =
                        entries
                            .map { entry ->
                                check(entry.errorCode == null || entry.errorCode == 0) {
                                    "Cannot stat ${entry.name}: ${entry.errorCode}"
                                }
                                val path =
                                    if (parent == "/") "/${entry.name}" else "$parent/${entry.name}"
                                val mode =
                                    if (
                                        entry.mode and 0xF000 == 0xA000 &&
                                            client.supportsFeature("stat_v2")
                                    ) {
                                        sync.statV2(path).mode
                                    } else entry.mode
                                RemoteFileEntry(
                                    entry.name,
                                    path,
                                    mode and 0xF000 == 0x4000,
                                    entry.size,
                                )
                            }
                            .sortedWith(
                                compareBy<RemoteFileEntry> { !it.isDirectory }
                                    .thenBy { it.name.lowercase() }
                            )
                    AdbOperationResult.Success(result)
                }
            }
                .getOrElse { error ->
                    AdbOperationResult.Failure(
                        appString(R.string.kadb_list_dir_failed),
                        error.message ?: appString(R.string.kadb_list_dir_suggestion),
                        error,
                    )
                }
        }

    suspend fun makeDirectory(remotePath: String): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.makeDirectory(remotePath)
            when (val result = shell("mkdir ${shellQuote(remotePath)}")) {
                is AdbOperationResult.Failure -> result
                is AdbOperationResult.Success -> {
                    if (result.data.exitCode == 0) {
                        AdbOperationResult.Success(Unit)
                    } else {
                        AdbOperationResult.Failure(
                            message = appString(R.string.kadb_mkdir_failed),
                            suggestion =
                                result.data.errorOutput.ifBlank {
                                    appString(R.string.kadb_mkdir_suggestion)
                                },
                        )
                    }
                }
            }
        }

    suspend fun makeDirectories(remotePath: String): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.makeDirectories(remotePath)
            when (val result = shell("mkdir -p ${shellQuote(remotePath)}")) {
                is AdbOperationResult.Failure -> result
                is AdbOperationResult.Success -> {
                    if (result.data.exitCode == 0) {
                        AdbOperationResult.Success(Unit)
                    } else {
                        AdbOperationResult.Failure(
                            message = appString(R.string.kadb_mkdir_failed),
                            suggestion =
                                result.data.errorOutput.ifBlank {
                                    appString(R.string.kadb_mkdir_suggestion)
                                },
                        )
                    }
                }
            }
        }

    suspend fun deleteFile(remotePath: String, isDirectory: Boolean): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.deleteFile(remotePath, isDirectory)
            val target = remotePath.trim()
            if (target.isEmpty() || target.trimEnd('/').isEmpty()) {
                return@withContext AdbOperationResult.Failure(
                    message = appString(R.string.error_delete_failed),
                    suggestion = appString(R.string.kadb_delete_suggestion),
                )
            }
            val command =
                if (isDirectory) "rm -rf ${shellQuote(target)}"
                else "rm -f ${shellQuote(target)}"
            when (val result = shell(command)) {
                is AdbOperationResult.Failure -> result
                is AdbOperationResult.Success -> {
                    if (result.data.exitCode == 0) {
                        AdbOperationResult.Success(Unit)
                    } else {
                        AdbOperationResult.Failure(
                            message = appString(R.string.error_delete_failed),
                            suggestion =
                                result.data.errorOutput.ifBlank {
                                    appString(R.string.kadb_delete_suggestion)
                                },
                        )
                    }
                }
            }
        }

    suspend fun renameFile(remotePath: String, newName: String): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.renameFile(remotePath, newName)
            val parent =
                remotePath.trimEnd('/').substringBeforeLast('/', missingDelimiterValue = "/")
            val target = if (parent == "/") "/$newName" else "$parent/$newName"
            when (val result = shell("mv ${shellQuote(remotePath)} ${shellQuote(target)}")) {
                is AdbOperationResult.Failure -> result
                is AdbOperationResult.Success -> {
                    if (result.data.exitCode == 0) {
                        AdbOperationResult.Success(Unit)
                    } else {
                        AdbOperationResult.Failure(
                            message = appString(R.string.error_rename_failed),
                            suggestion =
                                result.data.errorOutput.ifBlank {
                                    appString(R.string.kadb_rename_suggestion)
                                },
                        )
                    }
                }
            }
        }

    suspend fun push(
        localFile: File,
        remotePath: String,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null,
    ): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.push(localFile, remotePath, onProgress)
            val kadb =
                activeKadb
                    ?: return@withContext AdbOperationResult.Failure(
                        message = appString(R.string.kadb_not_connected),
                        suggestion = appString(R.string.kadb_connect_before_push_suggestion),
                    )

            operationCatching {
                val total = localFile.length()
                localFile.source().use { raw ->
                    val source =
                        if (onProgress == null) {
                            raw
                        } else {
                            CountingSource(raw, total, onProgress)
                        }
                    kadb.push(
                        source = source,
                        remotePath = remotePath,
                        mode = DefaultPushMode,
                        lastModifiedMs = localFile.lastModified(),
                    )
                }
                AdbOperationResult.Success(Unit)
            }
                .getOrElse { error ->
                    AdbOperationResult.Failure(
                        message = appString(R.string.kadb_push_failed),
                        suggestion =
                            adbFailureSuggestion(
                                error = error,
                                fallback = appString(R.string.kadb_push_fallback_suggestion),
                            ),
                        cause = error,
                    )
                }
        }

    suspend fun pull(
        remotePath: String,
        localFile: File,
        onProgress: ((transferred: Long, total: Long) -> Unit)? = null,
    ): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.pull(remotePath, localFile, onProgress)
            val kadb =
                activeKadb
                    ?: return@withContext AdbOperationResult.Failure(
                        message = appString(R.string.kadb_not_connected),
                        suggestion = appString(R.string.kadb_connect_before_pull_suggestion),
                    )

            operationCatching {
                localFile.parentFile?.mkdirs()
                if (onProgress == null) {
                    kadb.pull(localFile, remotePath)
                } else {
                    localFile.sink().use { raw ->
                        kadb.pull(CountingSink(raw, 0L, onProgress), remotePath)
                    }
                }
                AdbOperationResult.Success(Unit)
            }
                .getOrElse { error ->
                    AdbOperationResult.Failure(
                        message = appString(R.string.kadb_pull_failed),
                        suggestion = appString(R.string.kadb_pull_suggestion),
                        cause = error,
                    )
                }
        }

    suspend fun captureScreenshot(localFile: File): AdbOperationResult<File> =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.captureScreenshot(localFile)
            val remotePath =
                "/sdcard/Download/adb-manager-screenshot-${System.currentTimeMillis()}.png"
            when (val captureResult = shell("screencap -p $remotePath")) {
                is AdbOperationResult.Failure -> captureResult
                is AdbOperationResult.Success -> {
                    if (captureResult.data.exitCode != 0) {
                        return@withContext AdbOperationResult.Failure(
                            message = appString(R.string.kadb_screenshot_failed),
                            suggestion =
                                captureResult.data.errorOutput.ifBlank {
                                    appString(R.string.kadb_screenshot_suggestion)
                                },
                        )
                    }
                    localFile.parentFile?.mkdirs()
                    val pullResult = pull(remotePath, localFile)
                    shell("rm ${shellQuote(remotePath)}")
                    when (pullResult) {
                        is AdbOperationResult.Success -> AdbOperationResult.Success(localFile)
                        is AdbOperationResult.Failure -> pullResult
                    }
                }
            }
        }

    suspend fun disconnect() =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.disconnect()
            sessionMutex.withLock { disconnectLocked() }
        }

    /** 接管外部 `adb connect` 已建立的连接（仅原版模式支持，kadb 模式无外部 adb）。 */
    suspend fun adoptWifiConnection(target: String): AdbOperationResult<String> = withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.adoptWifiConnection(target)
        AdbOperationResult.Failure(
            message = appString(R.string.kadb_command_failed),
            suggestion = appString(R.string.kadb_command_failed_suggestion),
        )
    }

    private fun disconnectLocked() {
        activeKadb?.close()
        activeKadb = null
        activeEndpoint = null
        sessionKind = AdbSessionKind.None
    }

    private fun disconnectAdbOnlyLocked() {
        activeKadb?.close()
        activeKadb = null
        activeEndpoint = null
        if (sessionKind == AdbSessionKind.Wifi || sessionKind == AdbSessionKind.UsbAdb) {
            sessionKind = AdbSessionKind.None
        }
    }

    fun sessionKind(): AdbSessionKind =
        if (AdbRuntime.isOriginal) OriginalAdbManager.sessionKind() else sessionKind

    fun isActiveUsbDevice(deviceName: String): Boolean {
        if (AdbRuntime.isOriginal) return OriginalAdbManager.isActiveUsbDevice(deviceName)
        return when (sessionKind) {
            AdbSessionKind.UsbAdb -> activeEndpoint == "usb-otg:$deviceName"
            AdbSessionKind.UsbFastboot -> activeEndpoint == "fastboot:$deviceName"
            AdbSessionKind.None,
            AdbSessionKind.Wifi -> false
        }
    }

    suspend fun markUsbFastbootSession(deviceName: String) =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.markUsbFastbootSession(deviceName)
            sessionMutex.withLock {
                disconnectAdbOnlyLocked()
                activeEndpoint = "fastboot:$deviceName"
                sessionKind = AdbSessionKind.UsbFastboot
            }
        }

    suspend fun clearUsbFastbootSession() =
        withContext(Dispatchers.IO) {
        if (AdbRuntime.isOriginal) return@withContext OriginalAdbManager.clearUsbFastbootSession()
            sessionMutex.withLock {
                if (sessionKind == AdbSessionKind.UsbFastboot) {
                    activeEndpoint = null
                    sessionKind = AdbSessionKind.None
                }
            }
        }

    fun currentEndpoint(): String? =
        if (AdbRuntime.isOriginal) OriginalAdbManager.currentEndpoint() else activeEndpoint

    /** Android 11+（API 30）才支持官方音频转发。 */
    suspend fun currentDeviceSdkInt(): Int? =
        withContext(Dispatchers.IO) {
            when (val result = shell("getprop ro.build.version.sdk")) {
                is AdbOperationResult.Failure -> null
                is AdbOperationResult.Success -> {
                    result.data.output
                        .lineSequence()
                        .map { it.trim() }
                        .firstOrNull { it.isNotEmpty() }
                        ?.toIntOrNull()
                }
            }
        }

    /** Kadb 2.1.5 multiplexes video/audio/control on the existing WiFi or USB transport. */
    suspend fun mirrorClient(): AdbOperationResult<MirrorTransport> = sessionMutex.withLock {
        if (AdbRuntime.isOriginal) {
            if (!OriginalAdbManager.isConnected() || OriginalAdbManager.sessionKind() == AdbSessionKind.UsbFastboot) {
                return@withLock AdbOperationResult.Failure(
                    message = appString(R.string.kadb_not_connected),
                    suggestion = appString(R.string.kadb_connect_before_mirror_suggestion),
                )
            }
            return@withLock AdbOperationResult.Success(OriginalMirrorTransport(AppServices.context))
        }
        val client = activeKadb
        if (client == null) {
            AdbOperationResult.Failure(
                message = appString(R.string.kadb_not_connected),
                suggestion = appString(R.string.kadb_connect_before_mirror_suggestion),
            )
        } else {
            AdbOperationResult.Success(KadbMirrorTransport(client))
        }
    }

    private fun parseResolution(output: String): String {
        return output
            .lineSequence()
            .firstOrNull { it.contains("Physical size") || it.contains("Override size") }
            ?.substringAfter(":")
            ?.trim()
            ?.ifBlank { null } ?: appString(R.string.unknown)
    }

    private fun parseBatteryLevel(output: String): String {
        val level =
            output
                .lineSequence()
                .firstOrNull { it.trim().startsWith("level:") }
                ?.substringAfter(":")
                ?.trim()

        return if (level.isNullOrBlank()) appString(R.string.unknown) else "$level%"
    }

    private fun parsePackageNames(output: String): List<String> {
        return output
            .lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:") }
            .filter { it.isNotBlank() }
            .toList()
    }

    private fun parseApkPaths(output: String): List<String> {
        return output
            .lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:") }
            .filter { it.endsWith(".apk", ignoreCase = true) }
            .toList()
    }

    private fun shellQuote(value: String): String {
        return "'" + value.replace("'", "'\"'\"'") + "'"
    }

    private companion object {
        const val DefaultPushMode = 420
    }
}

/** 将分块 UTF-8 字节流增量解码为文本，避免多字节字符跨分块时出现乱码。 */
private class Utf8ChunkDecoder(private val onText: (String) -> Unit) {
    private val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
        .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
    private var finished = false

    fun decode(bytes: ByteArray, offset: Int, length: Int) {
        if (finished || length <= 0) return
        val input = java.nio.ByteBuffer.wrap(bytes, offset, length)
        val output = java.nio.CharBuffer.allocate(length + 4)
        decoder.decode(input, output, false)
        output.flip()
        if (output.hasRemaining()) onText(output.toString())
    }

    fun finish() {
        if (finished) return
        finished = true
        val output = java.nio.CharBuffer.allocate(8)
        runCatching { decoder.decode(java.nio.ByteBuffer.allocate(0), output, true) }
        runCatching { decoder.flush(output) }
        output.flip()
        if (output.hasRemaining()) onText(output.toString())
    }
}
