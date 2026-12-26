package com.CutePZY.SkyADB.adb

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.FastbootDeviceSummary
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 原版 fastboot 外部二进制执行层。
 *
 * 原版模式只支持单设备：不带 -s 参数，由 UsbFdBroker 把 USB 设备 fd 交给 fastboot。
 * 固件 ZIP 的本地浏览/导出仍由界面层处理，刷写、临时启动、擦除、getvar、槽位切换等
 * 全部映射为 fastboot 命令。
 */
internal object OriginalFastbootManager {
    @Volatile private var deviceName: String? = null
    @Volatile private var sessionId: String? = null

    fun currentDeviceName(): String? = deviceName
    fun currentSessionId(): String? = sessionId

    private suspend fun runFastboot(args: List<String>, timeoutMillis: Long): ProcessOutput =
        OriginalTools.runFastboot(AppServices.context, AdbRuntime.serverPort, args, timeoutMillis)

    private fun missingTools(): AdbOperationResult.Failure = AdbOperationResult.Failure(
        message = appString(R.string.adb_external_tools_missing),
        suggestion = appString(R.string.adb_external_tools_missing_suggestion),
    )

    private fun notConnected(): AdbOperationResult.Failure = AdbOperationResult.Failure(
        message = appString(R.string.fastboot_not_connected),
        suggestion = appString(R.string.fastboot_connect_via_usb_otg_suggestion),
    )

    private fun commandFailed(output: ProcessOutput, fallback: String = appString(R.string.fastboot_command_failed_suggestion)): AdbOperationResult.Failure =
        AdbOperationResult.Failure(
            message = appString(R.string.fastboot_command_failed),
            suggestion = if (output.timedOut) appString(R.string.fastboot_connect_failed_suggestion) else output.combined.ifBlank { fallback },
            output = output.combined.takeIf { it.isNotBlank() },
        )

    private fun outputLooksFailed(output: ProcessOutput): Boolean {
        if (output.timedOut || output.exitCode != 0) return true
        val text = output.combined
        // fastboot 在部分失败场景仍返回 0，需要检查 FAILED/error 标记。
        return Regex("(?im)^(FAILED|error:|fastboot: error)").containsMatchIn(text) ||
            Regex("(?i)FAILED \\(remote:").containsMatchIn(text)
    }

    suspend fun connect(usbManager: UsbManager, device: UsbDevice): AdbOperationResult<String> = withContext(Dispatchers.IO) {
        disconnect()
        if (!OriginalTools.isAvailable(AppServices.context)) return@withContext missingTools()
        if (!usbManager.hasPermission(device)) {
            return@withContext AdbOperationResult.Failure(
                message = appString(R.string.repo_usb_permission_missing),
                suggestion = appString(R.string.repo_usb_permission_missing_suggestion),
            )
        }
        if (!UsbFdBroker.isShimAvailable(AppServices.context)) {
            return@withContext AdbOperationResult.Failure(
                message = appString(R.string.adb_external_usb_unavailable),
                suggestion = appString(R.string.adb_external_usb_unavailable_suggestion),
            )
        }
        val started = UsbFdBroker.start(AppServices.context, usbManager, device)
        if (started !is AdbOperationResult.Success) return@withContext started as AdbOperationResult.Failure
        try {
            // 直接以 getvar product 探测设备；无设备时 fastboot 会一直等待，依赖超时结束。
            val probe = runFastboot(listOf("getvar", "product"), timeoutMillis = 20_000)
            val text = probe.combined
            val found = !probe.timedOut && (probe.exitCode == 0 || text.contains("product:", ignoreCase = true) || text.contains("FAILED", ignoreCase = true))
            if (!found) {
                UsbFdBroker.stop()
                return@withContext AdbOperationResult.Failure(
                    message = appString(R.string.fastboot_connect_failed),
                    suggestion = text.ifBlank { appString(R.string.fastboot_connect_failed_suggestion) },
                )
            }
            deviceName = device.deviceName
            sessionId = UUID.randomUUID().toString()
            AdbOperationResult.Success("fastboot:${device.deviceName}")
        } catch (error: CancellationException) {
            UsbFdBroker.stop()
            throw error
        } catch (error: Exception) {
            UsbFdBroker.stop()
            AdbOperationResult.Failure(
                message = appString(R.string.fastboot_connect_failed),
                suggestion = error.message ?: appString(R.string.fastboot_connect_failed_suggestion),
                cause = error,
            )
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        UsbFdBroker.stop()
        deviceName = null
        sessionId = null
    }

    private fun checkSession(expectedSession: String?): AdbOperationResult.Failure? {
        if (deviceName == null || sessionId == null) return notConnected()
        if (expectedSession != null && expectedSession != sessionId) {
            return AdbOperationResult.Failure(
                appString(R.string.fastboot_not_connected),
                appString(R.string.fastboot_connect_via_usb_otg_suggestion),
            )
        }
        return null
    }

    suspend fun sendCommand(command: String, expectedSession: String? = null): AdbOperationResult<String> = withContext(Dispatchers.IO) {
        checkSession(expectedSession)?.let { return@withContext it }
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            return@withContext AdbOperationResult.Failure(
                appString(R.string.fastboot_command_failed),
                appString(R.string.fastboot_command_failed_suggestion),
            )
        }
        val args = trimmed.split(Regex("\\s+"))
        val output = runFastboot(args, timeoutMillis = 120_000)
        if (outputLooksFailed(output) && args.firstOrNull() != "getvar") {
            return@withContext commandFailed(output)
        }
        if (output.timedOut) return@withContext commandFailed(output)
        val result = AdbOperationResult.Success(output.combined.ifBlank { "OKAY" })
        if (trimmed == "reboot" || trimmed.startsWith("reboot-") || trimmed == "continue" || trimmed == "shutdown") {
            disconnect()
        }
        result
    }

    suspend fun readSummary(): AdbOperationResult<FastbootDeviceSummary> = withContext(Dispatchers.IO) {
        checkSession(null)?.let { return@withContext it }
        val values = linkedMapOf<String, String?>()
        var anyResponded = false
        for (variable in FastbootDeviceSummary.Variables) {
            val output = runFastboot(listOf("getvar", variable), timeoutMillis = 10_000)
            if (!output.timedOut) anyResponded = true
            val pattern = Regex("(?m)^${Regex.escape(variable)}:\\s*(.+)$")
            values[variable] = pattern.find(output.combined)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }
        if (!anyResponded) {
            AdbOperationResult.Failure(
                message = appString(R.string.fastboot_summary_failed),
                suggestion = appString(R.string.fastboot_connect_failed_suggestion),
            )
        } else {
            AdbOperationResult.Success(FastbootDeviceSummary(values))
        }
    }

    suspend fun image(
        action: String,
        partition: String,
        stream: FileInputStream,
        size: Long,
        maxChunkSize: Long?,
        expectedSession: String,
        onProgress: (Long, Long) -> Unit,
    ): AdbOperationResult<String> = withContext(Dispatchers.IO) {
        checkSession(expectedSession)?.let { return@withContext it }
        if (action !in setOf("flash", "boot", "stage") ||
            (action == "flash" && !partition.matches(Regex("[A-Za-z0-9_.-]+")))
        ) {
            return@withContext AdbOperationResult.Failure(
                appString(R.string.fastboot_command_failed),
                appString(R.string.fastboot_command_failed_suggestion),
            )
        }
        val temp = File.createTempFile("fastboot-image-", ".img", AppServices.context.cacheDir)
        try {
            var copied = 0L
            temp.outputStream().use { output ->
                val buffer = ByteArray(1024 * 1024)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    copied += count
                }
            }
            val total = temp.length().takeIf { it > 0 } ?: size
            onProgress(0, total)
            val args = when (action) {
                "flash" -> listOf("flash", partition, temp.absolutePath)
                "boot" -> listOf("boot", temp.absolutePath)
                else -> listOf("stage", temp.absolutePath)
            }
            val output = runFastboot(args, timeoutMillis = 1_800_000)
            onProgress(total, total)
            if (outputLooksFailed(output)) return@withContext commandFailed(output)
            if (action == "boot") disconnect()
            AdbOperationResult.Success(output.combined.ifBlank { "OKAY" })
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AdbOperationResult.Failure(
                message = appString(R.string.fastboot_command_failed),
                suggestion = error.message ?: appString(R.string.fastboot_command_failed_suggestion),
                cause = error,
            )
        } finally {
            temp.delete()
        }
    }

    suspend fun pull(
        action: String,
        partition: String,
        file: File,
        expectedSession: String,
        onProgress: (Long, Long) -> Unit,
    ): AdbOperationResult<String> = withContext(Dispatchers.IO) {
        checkSession(expectedSession)?.let { return@withContext it }
        if (action == "upload") {
            return@withContext AdbOperationResult.Failure(
                message = appString(R.string.fastboot_command_failed),
                suggestion = appString(R.string.fastboot_external_upload_unsupported),
            )
        }
        if (action != "fetch" || !partition.matches(Regex("[A-Za-z0-9_.-]+"))) {
            return@withContext AdbOperationResult.Failure(
                appString(R.string.fastboot_command_failed),
                appString(R.string.fastboot_command_failed_suggestion),
            )
        }
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()
        onProgress(0, 0)
        val output = runFastboot(listOf("fetch", partition, file.absolutePath), timeoutMillis = 1_800_000)
        if (outputLooksFailed(output) || !file.exists()) {
            return@withContext commandFailed(output)
        }
        onProgress(file.length(), file.length())
        AdbOperationResult.Success(file.absolutePath)
    }
}
