package com.CutePZY.SkyADB.ai

import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.adb.AdbConnectionSync
import com.CutePZY.SkyADB.adb.AdbHostCommandRunner
import com.CutePZY.SkyADB.adb.AdbSessionKind
import com.CutePZY.SkyADB.adb.OriginalAdbCommandLine
import com.CutePZY.SkyADB.adb.OriginalAdbConnectionSync
import com.CutePZY.SkyADB.adb.OriginalTools
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * AI 主机侧 ADB 命令入口，分别适配两种实现：
 * - 原版模式：直调内置 adb 客户端，支持内置 adb 可执行的命令，并同步连接状态；
 * - kadb 模式：复用 ADB Shell 页面的主机命令白名单映射。
 */
internal object AgentAdbHost {
    /** 与原版 ADB Shell 主机模式一致的安全超时；用户可随时停止并终止子进程。 */
    const val TimeoutMillis = 120_000L
    const val MaxOutputChars = 20_000

    suspend fun run(rawCommand: String): String {
        val command = rawCommand.trim()
        require(command.isNotEmpty()) { "Command is empty" }
        return if (AdbRuntime.isOriginal) runOriginal(command) else runKadb(command, AppServices.adbHostCommandRunner)
    }

    /** 原版模式直调内置 adb；非零退出码作为工具错误返回，同时保留完整输出。 */
    private suspend fun runOriginal(command: String): String {
        val args = OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize(command))
        require(args.isNotEmpty()) { "Command is empty" }
        val context = AppServices.context
        if (OriginalTools.adbExecutable(context) == null) {
            error("${appString(R.string.adb_external_tools_missing)}: ${appString(R.string.adb_external_tools_missing_suggestion)}")
        }
        val output = OriginalTools.streamAdb(
            context = context,
            serverPort = AdbRuntime.serverPort,
            args = args,
            workingDir = OriginalTools.shellWorkDir(context),
            timeoutMillis = TimeoutMillis,
            maxOutputBytes = MaxOutputChars,
        )
        if (output.timedOut) {
            error("${appString(R.string.shell_execute_timeout)}: ${appString(R.string.shell_execute_timeout_hint)}")
        }
        val syncNote = syncConnectionState(args, output.exitCode, output.combined)
        val result = formatOriginalResult(output.exitCode, output.stdout, output.stderr, output.truncated, syncNote)
        if (output.exitCode != 0) error(result)
        return result
    }

    /** kadb 模式走既有白名单，错误信息同时保留 message 与 suggestion。 */
    private suspend fun runKadb(command: String, runner: AdbHostCommandRunner): String = withContext(Dispatchers.IO) {
        when (val result = runner.run(command)) {
            is AdbOperationResult.Success -> truncateOutput(result.data)
            is AdbOperationResult.Failure -> error(
                listOf(result.message, result.suggestion).filter { it.isNotBlank() }.joinToString(": "),
            )
        }
    }

    /** 原版直调后的连接同步与 Shell 页 ADB 主机模式保持一致，避免应用内连接状态滞后。 */
    private suspend fun syncConnectionState(args: List<String>, exitCode: Int, combined: String): String? {
        val plan = OriginalAdbConnectionSync.plan(args, exitCode, combined, AppServices.kadbManager.currentEndpoint())
        return when (plan) {
            AdbConnectionSync.None -> null
            is AdbConnectionSync.AdoptWifi -> when (val result = AppServices.adbRepository.adoptWifiConnection(plan.host, plan.port)) {
                is AdbOperationResult.Success -> null
                is AdbOperationResult.Failure -> appString(
                    R.string.adb_shell_connect_sync_failed,
                    listOf(result.message, result.suggestion).filter { it.isNotBlank() }.joinToString(" "),
                )
            }
            AdbConnectionSync.DisconnectAll,
            AdbConnectionSync.DisconnectCurrent,
            -> {
                // adb disconnect 只影响 TCP 连接，USB/Fastboot 会话保持不变。
                if (AppServices.kadbManager.sessionKind() == AdbSessionKind.Wifi) disconnectCurrentSession()
                null
            }
            AdbConnectionSync.TcpipDisconnected -> {
                if (AppServices.kadbManager.sessionKind() != AdbSessionKind.None) disconnectCurrentSession()
                null
            }
        }
    }

    private suspend fun disconnectCurrentSession() {
        runCatching { AppServices.scrcpyRepository.requestStop() }
        runCatching { AppServices.cameraRepository.stopAll() }
        runCatching { AppServices.adbRepository.disconnect() }
    }

    internal fun formatOriginalResult(
        exitCode: Int,
        stdout: String,
        stderr: String,
        truncated: Boolean,
        syncNote: String?,
    ): String = buildString {
        append("exit=").append(exitCode)
        append("\nstdout=").append(stdout.trimEnd())
        append("\nstderr=").append(stderr.trimEnd())
        if (truncated) append("\n[output truncated]")
        if (!syncNote.isNullOrBlank()) append("\nsync=").append(syncNote)
    }

    internal fun truncateOutput(text: String, limit: Int = MaxOutputChars): String {
        if (limit <= 0) return "[output truncated]"
        if (text.length <= limit) return text
        var end = limit
        if (text[end - 1].isHighSurrogate()) end--
        return text.substring(0, end) + "\n[output truncated]"
    }
}
