package com.CutePZY.SkyADB.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.adb.AdbConnectionSync
import com.CutePZY.SkyADB.adb.AdbHostCommandRunner
import com.CutePZY.SkyADB.adb.AdbSessionKind
import com.CutePZY.SkyADB.adb.KadbManager
import com.CutePZY.SkyADB.adb.OriginalAdbCommandLine
import com.CutePZY.SkyADB.adb.OriginalAdbConnectionSync
import com.CutePZY.SkyADB.adb.OriginalTools
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.data.AppSettings
import com.CutePZY.SkyADB.data.AppSettingsStore
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.model.ShellCommandResult
import com.CutePZY.SkyADB.repository.AdbRepository
import com.CutePZY.SkyADB.validation.CommandInputParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ShellMode {
    Device,
    AdbHost,
}

data class ShellUiState(
    val command: String = "",
    val output: String = "",
    val history: List<String> = emptyList(),
    val favorites: List<String> = emptyList(),
    val operationStatus: OperationStatus = OperationStatus.Idle,
    val executeEnabled: Boolean = false,
    val fastboot: Boolean = false,
    /** 当前是否有命令正在执行（实时输出中）；执行中始终展示停止按钮。 */
    val running: Boolean = false,
)

class ShellViewModel(
    initialMode: ShellMode = ShellMode.Device,
    private val adbRepository: AdbRepository = AppServices.adbRepository,
    private val settingsStore: AppSettingsStore = AppServices.settingsStore,
    private val hostRunner: AdbHostCommandRunner = AppServices.adbHostCommandRunner,
    private val kadbManager: KadbManager = AppServices.kadbManager,
) : ViewModel() {
    private val state = MutableStateFlow(
        ShellUiState(fastboot = adbRepository.sessionKind() == AdbSessionKind.UsbFastboot),
    )
    val uiState: StateFlow<ShellUiState> = state.asStateFlow()
    private var mode: ShellMode = initialMode
    private var executionJob: Job? = null
    private var activeHostMode: Boolean = false

    /** 每次开始/停止执行都会递增，用于忽略停止后迟到的输出与结果。 */
    @Volatile
    private var executionId: Long = 0L

    fun setMode(value: ShellMode) {
        val changed = mode != value
        mode = value
        state.value = state.value.copy(
            fastboot = adbRepository.sessionKind() == AdbSessionKind.UsbFastboot,
        )
        if (!changed) return
        viewModelScope.launch {
            applyStoredData(settingsStore.settings.first())
        }
    }

    init {
        viewModelScope.launch {
            applyStoredData(settingsStore.settings.first())
        }
    }

    /** 按当前模式载入对应的历史记录与收藏，Shell 与 ADB Shell 互不相通。 */
    private fun applyStoredData(stored: AppSettings) {
        val host = mode == ShellMode.AdbHost
        state.value = state.value.copy(
            history = if (host) stored.adbShellHistory else stored.shellHistory,
            favorites = if (host) stored.adbShellFavorites else stored.shellFavorites,
        )
    }

    fun onCommandChanged(value: String) {
        if (state.value.running) return
        state.value = state.value.copy(
            command = value,
            executeEnabled = value.isNotBlank(),
            operationStatus = OperationStatus.Idle,
        )
    }

    fun onHistoryCommandClick(command: String) {
        onCommandChanged(command)
    }

    fun toggleFavorite(command: String) {
        val trimmed = command.trim()
        if (trimmed.isBlank()) return
        val current = state.value
        val isFavorite = trimmed in current.favorites
        val newFavorites = if (isFavorite) {
            current.favorites - trimmed
        } else {
            (current.favorites + trimmed).distinct().take(20)
        }
        state.value = current.copy(
            favorites = newFavorites,
            operationStatus = OperationStatus.Success(
                appString(if (isFavorite) R.string.shell_favorite_removed else R.string.shell_favorite_added),
            ),
        )
        viewModelScope.launch {
            if (mode == ShellMode.AdbHost) {
                settingsStore.updateAdbShellFavorites(newFavorites)
            } else {
                settingsStore.updateShellFavorites(newFavorites)
            }
        }
    }

    fun onFavoriteClick(command: String) {
        val trimmed = command.trim()
        if (trimmed.isBlank()) return
        if (state.value.running) return
        if (mode == ShellMode.AdbHost) {
            execute(trimmed, fastboot = false)
        } else {
            executeDeviceInput(trimmed)
        }
    }

    fun onExecuteClick() {
        if (state.value.running) return
        if (mode == ShellMode.AdbHost) {
            val command = state.value.command.trim()
            if (command.isBlank()) {
                state.value = state.value.copy(
                    executeEnabled = false,
                    operationStatus = OperationStatus.Failed(
                        text = appString(R.string.shell_cannot_execute),
                        suggestion = appString(R.string.shell_enter_command_hint),
                    ),
                )
                return
            }
            execute(command, fastboot = false)
            return
        }
        executeDeviceInput(state.value.command)
    }

    /** 停止当前执行：终止底层进程/流，保留已输出内容，并记录到历史。 */
    fun stopExecution() {
        val current = state.value
        if (!current.running) return
        executionId++
        executionJob?.cancel()
        executionJob = null
        state.value = current.copy(
            running = false,
            executeEnabled = current.command.isNotBlank(),
            operationStatus = OperationStatus.Success(appString(R.string.shell_execute_stopped)),
        )
        recordHistory(current.command, activeHostMode)
    }

    /** 目标设备模式：先按当前连接是 ADB 还是 Fastboot 归一化命令前缀并校验。 */
    private fun executeDeviceInput(rawCommand: String) {
        val fastboot = adbRepository.sessionKind() == AdbSessionKind.UsbFastboot
        when (val parsed = CommandInputParser.parse(rawCommand, fastboot)) {
            is CommandInputParser.Result.Rejected -> {
                val suggestion = when (parsed.error) {
                    CommandInputParser.Error.Empty -> R.string.shell_enter_command_hint
                    CommandInputParser.Error.WrongMode -> R.string.command_wrong_mode
                    CommandInputParser.Error.Devices -> R.string.command_devices_hint
                    CommandInputParser.Error.HostCommand -> R.string.command_host_only_hint
                    CommandInputParser.Error.ClientOptions -> R.string.command_client_options_hint
                    CommandInputParser.Error.FastbootSyntax -> R.string.command_fastboot_syntax_hint
                    CommandInputParser.Error.FileTransfer -> R.string.command_fastboot_file_hint
                }
                state.value = state.value.copy(
                    fastboot = fastboot,
                    operationStatus = OperationStatus.Failed(
                        text = appString(R.string.shell_cannot_execute),
                        suggestion = appString(suggestion),
                    ),
                )
            }
            is CommandInputParser.Result.Ready -> execute(parsed.command, fastboot)
        }
    }

    private fun execute(command: String, fastboot: Boolean) {
        if (state.value.running) return
        val hostMode = mode == ShellMode.AdbHost
        // 取消之前已停止但尚未结束的旧任务，并让它的迟到回调失效。
        executionJob?.cancel()
        val id = ++executionId
        activeHostMode = hostMode
        state.value = state.value.copy(
            command = command,
            output = "",
            fastboot = fastboot,
            running = true,
            executeEnabled = false,
            operationStatus = OperationStatus.Running(appString(R.string.shell_executing, command)),
        )
        val execution = Execution(id = id, hostMode = hostMode, command = command, fastboot = fastboot)
        executionJob = viewModelScope.launch {
            try {
                execution.run()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                finishFailure(
                    execution,
                    error.message ?: appString(R.string.kadb_command_failed),
                    appString(R.string.kadb_command_failed_suggestion),
                )
            }
        }
    }

    private fun finishSuccess(execution: Execution, output: String, exitCode: Int) {
        if (execution.id != executionId) return
        state.value = state.value.copy(
            output = output.ifBlank { appString(R.string.shell_command_no_output) },
            running = false,
            executeEnabled = state.value.command.isNotBlank(),
            operationStatus = OperationStatus.Success(appString(R.string.shell_execute_success, exitCode)),
        )
        recordHistory(execution.command, execution.hostMode)
    }

    private fun finishFailure(execution: Execution, message: String, suggestion: String) {
        if (execution.id != executionId) return
        // 保留已经实时输出的内容，只更新运行状态与错误提示。
        state.value = state.value.copy(
            running = false,
            executeEnabled = state.value.command.isNotBlank(),
            operationStatus = OperationStatus.Failed(message, suggestion),
        )
    }

    private fun recordHistory(command: String, hostMode: Boolean) {
        val currentHost = mode == ShellMode.AdbHost
        if (currentHost == hostMode) {
            val newHistory = (listOf(command) + state.value.history).distinct().take(20)
            state.value = state.value.copy(history = newHistory)
            viewModelScope.launch { persistHistory(newHistory, hostMode) }
        } else {
            // 执行期间切换了模式：不污染当前模式的历史列表，只把记录写入发起模式对应的存储。
            viewModelScope.launch {
                val stored = settingsStore.settings.first()
                val base = if (hostMode) stored.adbShellHistory else stored.shellHistory
                persistHistory((listOf(command) + base).distinct().take(20), hostMode)
            }
        }
    }

    private suspend fun persistHistory(history: List<String>, hostMode: Boolean) {
        if (hostMode) {
            settingsStore.updateAdbShellHistory(history)
        } else {
            settingsStore.updateShellHistory(history)
        }
    }

    private suspend fun syncConnectionState(args: List<String>, exitCode: Int, combined: String): String? {
        val plan = OriginalAdbConnectionSync.plan(args, exitCode, combined, kadbManager.currentEndpoint())
        return when (plan) {
            AdbConnectionSync.None -> null
            is AdbConnectionSync.AdoptWifi -> when (val result = adbRepository.adoptWifiConnection(plan.host, plan.port)) {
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
                if (kadbManager.sessionKind() == AdbSessionKind.Wifi) disconnectCurrentSession()
                null
            }
            AdbConnectionSync.TcpipDisconnected -> {
                if (kadbManager.sessionKind() != AdbSessionKind.None) disconnectCurrentSession()
                null
            }
        }
    }

    private suspend fun disconnectCurrentSession() {
        runCatching { AppServices.scrcpyRepository.requestStop() }
        runCatching { AppServices.cameraRepository.stopAll() }
        runCatching { adbRepository.disconnect() }
    }

    private fun combinedShellOutput(data: ShellCommandResult): String = buildString {
        if (data.output.isNotBlank()) append(data.output.trim())
        if (data.errorOutput.isNotBlank()) {
            if (isNotEmpty()) appendLine()
            append(data.errorOutput.trim())
        }
    }

    /** 一次执行的上下文：实时输出缓冲、成功/失败收尾与命令模式。 */
    private inner class Execution(
        val id: Long,
        val hostMode: Boolean,
        val command: String,
        val fastboot: Boolean,
    ) {
        private val buffer = ShellOutputBuffer(ShellOutputBuffer.DefaultMaxOutputBytes)
        private val truncatedLabel = appString(R.string.shell_output_truncated)

        private fun renderLocked(): String = buildString {
            append(buffer.text())
            if (buffer.truncated) {
                if (isNotEmpty() && !endsWith("\n")) append('\n')
                append(truncatedLabel)
            }
        }

        fun appendChunk(chunk: String) {
            if (chunk.isEmpty()) return
            val rendered = synchronized(buffer) {
                if (id != executionId) return
                if (buffer.append(chunk)) renderLocked() else null
            } ?: return
            state.update { current ->
                if (id != executionId || !current.running) current else current.copy(output = rendered)
            }
        }

        private fun bufferedOutput(): String = synchronized(buffer) { renderLocked() }

        suspend fun run() {
            when {
                hostMode -> runAdbHost()
                fastboot -> runFastboot()
                else -> runDeviceShell()
            }
        }

        private suspend fun runAdbHost() {
            if (AdbRuntime.isOriginal) {
                runOriginalAdbDirect()
                return
            }
            when (val result = hostRunner.run(command)) {
                is AdbOperationResult.Success -> finishSuccess(this, result.data, exitCode = 0)
                is AdbOperationResult.Failure -> finishFailure(this, result.message, result.suggestion)
            }
        }

        private suspend fun runOriginalAdbDirect() {
            val args = OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize(command))
            if (args.isEmpty()) {
                finishFailure(
                    this,
                    appString(R.string.adb_shell_missing_argument, "adb"),
                    appString(R.string.adb_shell_supported_commands),
                )
                return
            }
            val context = AppServices.context
            if (OriginalTools.adbExecutable(context) == null) {
                finishFailure(
                    this,
                    appString(R.string.adb_external_tools_missing),
                    appString(R.string.adb_external_tools_missing_suggestion),
                )
                return
            }
            val output = OriginalTools.streamAdb(
                context = context,
                serverPort = AdbRuntime.serverPort,
                args = args,
                workingDir = OriginalTools.shellWorkDir(context),
                timeoutMillis = OriginalAdbShellTimeoutMillis,
                maxOutputBytes = ShellOutputBuffer.DefaultMaxOutputBytes,
                onOutput = { chunk -> appendChunk(chunk) },
            )
            if (id != executionId) return
            if (output.timedOut) {
                finishFailure(
                    this,
                    appString(R.string.shell_execute_timeout),
                    appString(R.string.shell_execute_timeout_hint),
                )
                return
            }
            val syncNote = syncConnectionState(args, output.exitCode, output.combined)
            if (id != executionId) return
            val finalOutput = buildString {
                append(bufferedOutput())
                if (!syncNote.isNullOrBlank()) {
                    if (isNotEmpty() && !endsWith("\n")) appendLine()
                    append(syncNote)
                }
            }
            finishSuccess(this, finalOutput, exitCode = output.exitCode)
        }

        private suspend fun runFastboot() {
            when (val result = adbRepository.runFastbootCommand(command)) {
                is AdbOperationResult.Success -> finishSuccess(this, result.data, exitCode = 0)
                is AdbOperationResult.Failure -> finishFailure(this, result.message, result.suggestion)
            }
        }

        private suspend fun runDeviceShell() {
            val result = adbRepository.runShell(
                command = command,
                timeoutMillis = DeviceShellTimeoutMillis,
                onOutput = { chunk -> appendChunk(chunk) },
            )
            if (id != executionId) return
            when (result) {
                is AdbOperationResult.Success -> {
                    val streamed = bufferedOutput()
                    val finalOutput = if (streamed.isNotBlank()) streamed else combinedShellOutput(result.data)
                    finishSuccess(this, finalOutput, result.data.exitCode)
                }
                is AdbOperationResult.Failure -> finishFailure(this, result.message, result.suggestion)
            }
        }
    }

    private companion object {
        const val DeviceShellTimeoutMillis = 30_000L
        /** 原版 ADB Shell 直调的安全超时；用户可在此之前点击停止。 */
        const val OriginalAdbShellTimeoutMillis = 120_000L
    }
}
