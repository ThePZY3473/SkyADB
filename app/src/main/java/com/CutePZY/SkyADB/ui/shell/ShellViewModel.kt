package com.CutePZY.SkyADB.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.adb.AdbHostCommandRunner
import com.CutePZY.SkyADB.adb.AdbSessionKind
import com.CutePZY.SkyADB.data.AppSettings
import com.CutePZY.SkyADB.data.AppSettingsStore
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.repository.AdbRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
)

class ShellViewModel(
    initialMode: ShellMode = ShellMode.Device,
    private val adbRepository: AdbRepository = AppServices.adbRepository,
    private val settingsStore: AppSettingsStore = AppServices.settingsStore,
    private val hostRunner: AdbHostCommandRunner = AppServices.adbHostCommandRunner,
) : ViewModel() {
    private val state = MutableStateFlow(ShellUiState())
    val uiState: StateFlow<ShellUiState> = state.asStateFlow()
    private var mode: ShellMode = initialMode

    fun setMode(value: ShellMode) {
        if (mode == value) return
        mode = value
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
        execute(trimmed)
    }

    fun onExecuteClick() {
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
        execute(command)
    }

    private fun execute(command: String) {
        state.value = state.value.copy(
            executeEnabled = false,
            operationStatus = OperationStatus.Running(appString(R.string.shell_executing, command)),
        )

        viewModelScope.launch {
            if (mode == ShellMode.AdbHost) {
                when (val result = hostRunner.run(command)) {
                    is AdbOperationResult.Success -> {
                        val output = result.data.ifBlank { appString(R.string.shell_command_no_output) }
                        applySuccess(command, output, exitCode = 0)
                    }
                    is AdbOperationResult.Failure -> applyFailure(result)
                }
                return@launch
            }
            if (adbRepository.sessionKind() == AdbSessionKind.UsbFastboot) {
                when (val result = adbRepository.runFastbootCommand(command)) {
                    is AdbOperationResult.Success -> applySuccess(command, result.data, exitCode = 0)
                    is AdbOperationResult.Failure -> applyFailure(result)
                }
                return@launch
            }

            when (val result = adbRepository.runShell(command)) {
                is AdbOperationResult.Success -> {
                    val commandResult = result.data
                    val combinedOutput = buildString {
                        if (commandResult.output.isNotBlank()) append(commandResult.output.trim())
                        if (commandResult.errorOutput.isNotBlank()) {
                            if (isNotEmpty()) appendLine()
                            append(commandResult.errorOutput.trim())
                        }
                        if (isEmpty()) append(appString(R.string.shell_command_no_output))
                    }
                    applySuccess(command, combinedOutput, commandResult.exitCode)
                }
                is AdbOperationResult.Failure -> applyFailure(result)
            }
        }
    }

    private fun applySuccess(command: String, output: String, exitCode: Int) {
        val newHistory = (listOf(command) + state.value.history).distinct().take(20)
        state.value = state.value.copy(
            output = output,
            history = newHistory,
            executeEnabled = true,
            operationStatus = OperationStatus.Success(appString(R.string.shell_execute_success, exitCode)),
        )
        viewModelScope.launch {
            if (mode == ShellMode.AdbHost) {
                settingsStore.updateAdbShellHistory(newHistory)
            } else {
                settingsStore.updateShellHistory(newHistory)
            }
        }
    }

    private fun applyFailure(result: AdbOperationResult.Failure) {
        state.value = state.value.copy(
            executeEnabled = true,
            operationStatus = OperationStatus.Failed(result.message, result.suggestion),
        )
    }
}
