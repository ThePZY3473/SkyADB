package com.CutePZY.SkyADB.adb

import android.content.Context
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import java.net.InetSocketAddress
import java.net.Socket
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
        return if (output.exitCode == 0 && isRunning(port)) {
            AdbOperationResult.Success(Unit)
        } else {
            AdbOperationResult.Failure(
                message = appString(R.string.adb_server_start_failed),
                suggestion = output.combined.ifBlank { appString(R.string.adb_server_start_failed_suggestion) },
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
