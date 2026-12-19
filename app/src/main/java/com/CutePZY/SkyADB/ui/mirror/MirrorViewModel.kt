package com.CutePZY.SkyADB.ui.mirror

import android.view.MotionEvent
import android.view.Surface
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.data.AppSettingsStore
import com.CutePZY.SkyADB.data.BitrateMbpsToBps
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.scrcpy.MirrorQualityPreset
import com.CutePZY.SkyADB.scrcpy.MirrorTouchEvent
import com.CutePZY.SkyADB.scrcpy.ScrcpyOptions
import com.CutePZY.SkyADB.scrcpy.ScrcpyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class MirrorUiState(
    val status: OperationStatus = OperationStatus.Idle,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val screenPowerOn: Boolean = true,
    /** 是否接管设备音频输出；与观看模式共用同一持久化设置。 */
    val audioEnabled: Boolean = true,
    /** 音频不可用提示；不打断视频镜像。 */
    val audioError: String? = null,
)

class MirrorViewModel(
    private val repository: ScrcpyRepository = AppServices.scrcpyRepository,
    private val settingsStore: AppSettingsStore = AppServices.settingsStore,
) : ViewModel() {
    private val state = MutableStateFlow(MirrorUiState())
    val uiState: StateFlow<MirrorUiState> = state.asStateFlow()

    /** 控制指令串行发送；与 stop 解耦，避免 onCleared 取消正在释放的会话。 */
    private val controlScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val controlCommands = Channel<ControlCommand>(Channel.UNLIMITED)
    private var started = false
    private var latestSurface: Surface? = null

    /** 用户是否希望保持镜像；意外断开后用于回到前台时自动重连。 */
    private var mirroring = false

    private var reconnectAttempts = 0

    init {
        controlScope.launch { processControlCommands() }
    }

    fun onSurfaceCreated(surface: Surface) {
        latestSurface = surface
        if (repository.isRunning() && state.value.status !is OperationStatus.Failed) {
            repository.setSurface(surface)
            return
        }
        if (started) return
        // 断线后 Surface 重建：按“重新连接”提示，而不是首次启动文案。
        start(surface, reconnecting = mirroring)
    }

    fun onSurfaceDestroyed() {
        latestSurface = null
        repository.clearSurface()
    }

    /** 回到前台时自动恢复控制模式：后台期间被系统断开的连接无需用户重新进入。 */
    fun onAppForeground() {
        if (!mirroring) return
        reconnectAttempts = 0
        if (started) return
        val surface = latestSurface?.takeIf { it.isValid } ?: return
        start(surface, reconnecting = true)
    }

    /** 流意外断开后自动重试；连续失败达到上限后保留错误提示，避免无限重连。 */
    private fun scheduleReconnect() {
        if (!mirroring || reconnectAttempts >= MaxReconnectAttempts) return
        reconnectAttempts++
        viewModelScope.launch {
            delay(ReconnectDelayMillis)
            if (!mirroring || started) return@launch
            val surface = latestSurface?.takeIf { it.isValid } ?: return@launch
            start(surface, reconnecting = true)
        }
    }

    private fun start(surface: Surface, reconnecting: Boolean = false) {
        if (started) return
        started = true
        mirroring = true
        state.value = state.value.copy(
            status = OperationStatus.Running(
                appString(if (reconnecting) R.string.mirror_reconnecting else R.string.mirror_starting),
            ),
            audioError = null,
        )
        viewModelScope.launch {
            val settings = settingsStore.settings.first()
            val audioEnabled = settings.mirrorAudioEnabled
            state.value = state.value.copy(audioEnabled = audioEnabled)
            val qualityPreset = settings.mirrorQualityPreset
            // 内存提示：高画质（MirrorQualityPreset.High = 1920p/60fps/8Mbps）下解码缓冲与
            // Surface 渲染内存占用较高，若设备内存紧张可考虑降级 maxFps（如 30）或降低
            // videoBitRate（如 4Mbps）以减小解码压力；解码器本身为流式直通 MediaCodec，
            // 无用户空间帧队列累积。
            val customOptions = if (qualityPreset == MirrorQualityPreset.Custom) {
                ScrcpyOptions(
                    maxSize = settings.mirrorCustomMaxSize,
                    maxFps = settings.mirrorCustomFps,
                    videoBitRate = settings.mirrorCustomBitrateMbps * BitrateMbpsToBps,
                )
            } else {
                null
            }
            if (!started) return@launch
            val launchSurface = latestSurface?.takeIf { it.isValid } ?: surface
            if (!launchSurface.isValid) {
                started = false
                state.value = state.value.copy(
                    status = OperationStatus.Failed(
                        appString(R.string.scrcpy_start_failed),
                        appString(R.string.mirror_invalid_surface),
                    ),
                )
                return@launch
            }
            when (
                val result = repository.start(
                    surface = launchSurface,
                    qualityPreset = qualityPreset,
                    customOptions = customOptions,
                    audioEnabled = audioEnabled,
                    onVideoSize = { width, height ->
                        state.value = state.value.copy(videoWidth = width, videoHeight = height)
                    },
                    onStreamError = { error ->
                        started = false
                        state.value = state.value.copy(
                            status = OperationStatus.Failed(
                                text = appString(R.string.mirror_disconnected),
                                suggestion = error.message ?: appString(R.string.mirror_reenter_hint),
                            ),
                        )
                        scheduleReconnect()
                    },
                    onAudioError = {
                        state.value = state.value.copy(
                            audioError = appString(R.string.scrcpy_audio_stream_error),
                        )
                    },
                )
            ) {
                is AdbOperationResult.Success -> {
                    reconnectAttempts = 0
                    latestSurface?.takeIf { it.isValid }?.let { repository.setSurface(it) }
                    state.value = state.value.copy(status = OperationStatus.Success(appString(R.string.mirror_active)))
                }
                is AdbOperationResult.Failure -> {
                    started = false
                    state.value = state.value.copy(
                        status = OperationStatus.Failed(result.message, result.suggestion),
                    )
                }
            }
        }
    }

    fun sendTouch(event: MotionEvent, width: Int, height: Int) {
        val touches = MirrorTouchEvent.fromAll(event, width, height)
        if (touches.isEmpty()) return
        controlCommands.trySend(ControlCommand.Touch(touches))
    }

    fun sendKey(keyCode: Int) {
        controlCommands.trySend(ControlCommand.Key(keyCode))
    }

    /** 隐私屏：切换被控端物理屏幕开关，本地镜像画面保持不变。 */
    fun toggleScreenPower() {
        val next = !state.value.screenPowerOn
        state.value = state.value.copy(screenPowerOn = next)
        controlCommands.trySend(ControlCommand.ScreenPower(next))
    }

    /** 接管音频开关：持久化设置（观看模式复用同一设置）；会话运行中则重启会话立即生效。 */
    fun toggleAudioEnabled() {
        val next = !state.value.audioEnabled
        state.value = state.value.copy(audioEnabled = next)
        viewModelScope.launch {
            settingsStore.updateMirrorAudioEnabled(next)
            val surface = latestSurface?.takeIf { it.isValid }
            if (surface != null && repository.isRunning()) {
                state.value = state.value.copy(
                    status = OperationStatus.Running(appString(R.string.mirror_audio_restarting)),
                    audioError = null,
                )
                started = false
                repository.stop()
                start(surface)
            }
        }
    }

    fun stop() {
        started = false
        mirroring = false
        latestSurface = null
        state.value = MirrorUiState()
        repository.requestStop()
    }

    override fun onCleared() {
        started = false
        mirroring = false
        latestSurface = null
        controlCommands.close()
        controlScope.cancel()
        repository.requestStop()
        super.onCleared()
    }

    /** 待发送的移动事件：同一指针只保留最新坐标，避免多指时互相覆盖或整体丢弃。 */
    private val pendingMoves = LinkedHashMap<Int, MirrorTouchEvent>()

    private suspend fun processControlCommands() {
        for (command in controlCommands) {
            handleControl(command)
            // 批量取出积压指令：MOVE 按指针合并，DOWN/UP 与按键保持顺序。
            while (true) {
                val next = controlCommands.tryReceive().getOrNull() ?: break
                handleControl(next)
            }
            flushPendingMoves()
        }
    }

    private fun handleControl(command: ControlCommand) {
        when (command) {
            is ControlCommand.Touch -> command.events.forEach { event ->
                if (event.isMove) {
                    pendingMoves[event.pointerId] = event
                } else {
                    // DOWN/UP 必须先于或后于 MOVE 发送，保证远端指针状态正确。
                    flushPendingMoves()
                    repository.sendTouch(event)
                }
            }

            is ControlCommand.Key -> {
                flushPendingMoves()
                repository.sendKey(command.keyCode)
            }

            is ControlCommand.ScreenPower -> {
                flushPendingMoves()
                repository.setScreenPower(command.on)
            }
        }
    }

    private fun flushPendingMoves() {
        if (pendingMoves.isEmpty()) return
        pendingMoves.values.forEach(repository::sendTouch)
        pendingMoves.clear()
    }

    private sealed interface ControlCommand {
        data class Touch(val events: List<MirrorTouchEvent>) : ControlCommand
        data class Key(val keyCode: Int) : ControlCommand
        data class ScreenPower(val on: Boolean) : ControlCommand
    }

    private companion object {
        /** 意外断开后的自动重连次数上限，避免设备离线时无限重试。 */
        const val MaxReconnectAttempts = 3

        /** 断开后等待连接彻底释放再重连的间隔。 */
        const val ReconnectDelayMillis = 1_000L
    }
}
