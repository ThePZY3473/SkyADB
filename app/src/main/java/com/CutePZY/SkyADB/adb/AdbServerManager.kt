package com.CutePZY.SkyADB.adb

import android.content.Context
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 管理内置原版 adb 的 server 进程（启动、终止、重启与状态探测）。
 *
 * adb client 通过环境变量 ANDROID_ADB_SERVER_PORT 使用指定端口；
 * server 运行时会在本机回环地址监听该端口，因此可以直接用 TCP 连接探测状态，
 * 无需启动另一个 adb client 进程。
 */
object AdbServerManager {
    private val mutex = Mutex()
    private const val ConnectTimeoutMillis = 400

    /** 探测指定端口上是否已有 adb server 运行。 */
    fun isRunning(port: Int = AdbRuntime.serverPort): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", port), ConnectTimeoutMillis)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun start(
        context: Context,
        port: Int = AdbRuntime.serverPort,
    ): AdbOperationResult<Unit> = mutex.withLock {
        if (!OriginalTools.isAvailable(context)) return@withLock missingTools()
        startLocked(context, port)
    }

    suspend fun kill(
        context: Context,
        port: Int = AdbRuntime.serverPort,
    ): AdbOperationResult<Unit> = mutex.withLock {
        if (!OriginalTools.isAvailable(context)) return@withLock missingTools()
        killLocked(context, port)
    }

    suspend fun restart(
        context: Context,
        port: Int = AdbRuntime.serverPort,
    ): AdbOperationResult<Unit> = mutex.withLock {
        if (!OriginalTools.isAvailable(context)) return@withLock missingTools()
        killLocked(context, port)
        startLocked(context, port)
    }

    /** 切换端口时终止旧端口 server 并在新端口启动。 */
    suspend fun restartOnPortChange(
        context: Context,
        newPort: Int,
        oldPort: Int,
    ): AdbOperationResult<Unit> = mutex.withLock {
        if (!OriginalTools.isAvailable(context)) return@withLock missingTools()
        if (oldPort != newPort) killLocked(context, oldPort)
        startLocked(context, newPort)
    }

    private suspend fun startLocked(context: Context, port: Int): AdbOperationResult<Unit> {
        val output = OriginalTools.runAdb(context, port, listOf("start-server"), timeoutMillis = 30_000)
        val combined = output.combined
        if (output.exitCode == 0) {
            // adb 返回后 server 可能尚未开始监听，短暂重试端口探测。
            repeat(AdbServerStartPolicy.ProbeAttempts) { attempt ->
                if (AdbServerStartPolicy.isSuccessful(output.exitCode, combined, isRunning(port))) {
                    return AdbOperationResult.Success(Unit)
                }
                if (attempt < AdbServerStartPolicy.ProbeAttempts - 1) {
                    delay(AdbServerStartPolicy.ProbeIntervalMillis)
                }
            }
        }
        return if (AdbServerStartPolicy.isSuccessful(output.exitCode, combined, portRunning = false)) {
            AdbOperationResult.Success(Unit)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.adb_server_start_failed),
                suggestion = combined.ifBlank { appString(R.string.adb_server_start_failed_suggestion) },
            )
        }
    }

    private suspend fun killLocked(context: Context, port: Int): AdbOperationResult<Unit> {
        val output = OriginalTools.runAdb(context, port, listOf("kill-server"), timeoutMillis = 15_000)
        return if (output.exitCode == 0 || !isRunning(port)) {
            AdbOperationResult.Success(Unit)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.adb_server_stop_failed),
                suggestion = output.combined.ifBlank { appString(R.string.adb_server_stop_failed_suggestion) },
            )
        }
    }

    private fun missingTools(): AdbOperationResult.Failure = AdbOperationResult.Failure(
        message = appString(R.string.adb_external_tools_missing),
        suggestion = appString(R.string.adb_external_tools_missing_suggestion),
    )
}

/**
 * `adb start-server` 的成功判定规则（纯逻辑，便于 JVM 单测）。
 *
 * adb 输出通常走 stderr；在部分设备上 client 返回后 server 端口尚未就绪，
 * 因此退出码为 0 时端口可连接或输出包含启动成功标志均视为成功。
 */
internal object AdbServerStartPolicy {
    const val ProbeAttempts = 10
    const val ProbeIntervalMillis = 200L

    fun reportsStartedSuccessfully(combinedOutput: String): Boolean {
        val normalized = combinedOutput.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
        return normalized.contains("daemon started successfully")
    }

    fun isSuccessful(exitCode: Int, combinedOutput: String, portRunning: Boolean): Boolean {
        return exitCode == 0 && (portRunning || reportsStartedSuccessfully(combinedOutput))
    }
}
