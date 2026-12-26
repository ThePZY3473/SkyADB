package com.CutePZY.SkyADB.scrcpy

import android.content.Context
import android.view.KeyEvent
import android.view.Surface
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.adb.KadbManager
import com.CutePZY.SkyADB.diagnostics.DiagnosticLogger
import com.CutePZY.SkyADB.diagnostics.DiagnosticModule
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.operationCatching
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ScrcpyRepository(
    private val context: Context,
    private val kadbManager: KadbManager,
) {
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleMutex = Mutex()
    private val generation = AtomicLong()
    @Volatile private var session: ScrcpySession? = null

    fun requestStop() {
        val token = generation.incrementAndGet()
        cleanupScope.launch {
            lifecycleMutex.withLock {
                // 延迟执行的清理不能误伤之后发起的新镜像会话。
                if (generation.get() == token) stopLocked()
            }
        }
    }

    suspend fun start(
        surface: Surface,
        qualityPreset: MirrorQualityPreset = MirrorQualityPreset.Balanced,
        /** 是否接管设备音频输出；可关闭以避免设备无声音。仍需设备 SDK >= [MinAudioSdkInt] 才实际启用。 */
        audioEnabled: Boolean = true,
        /** 自定义画质参数；非 null 时优先于 [qualityPreset.options] 使用。 */
        customOptions: ScrcpyOptions? = null,
        onVideoSize: (Int, Int) -> Unit,
        onStreamError: (Throwable) -> Unit = {},
        onAudioError: (Throwable) -> Unit = {},
    ): AdbOperationResult<Unit> =
        withContext(Dispatchers.IO) {
            val token = generation.incrementAndGet()
            lifecycleMutex.withLock {
                stopLocked()
                currentCoroutineContext().ensureActive()
                val options = customOptions ?: qualityPreset.options
                val optionsText = options.diagnosticText()
                val effectiveAudioEnabled =
                    audioEnabled && (kadbManager.currentDeviceSdkInt() ?: 0) >= MinAudioSdkInt
                val kadb =
                    when (val acquired = kadbManager.mirrorClient()) {
                        is AdbOperationResult.Failure -> return@withContext acquired
                        is AdbOperationResult.Success -> acquired.data
                    }
                try {
                    operationCatching {
                        val created =
                            ScrcpySession.start(
                                context = context,
                                transport = kadb,
                                surface = surface,
                                options = options,
                                audioEnabled = effectiveAudioEnabled,
                                onVideoSize = onVideoSize,
                                onError = { error, serverLog ->
                                    DiagnosticLogger.record(
                                        module = DiagnosticModule.Mirror,
                                        operation = appString(R.string.diag_op_mirror_stream),
                                        target = kadbManager.currentEndpoint(),
                                        message = appString(R.string.scrcpy_video_stream_error),
                                        suggestion =
                                            mirrorDiagnosticSuggestion(
                                                qualityPreset,
                                                optionsText,
                                                serverLog,
                                            ),
                                        cause = error,
                                    )
                                    requestStop()
                                    onStreamError(error)
                                },
                                onAudioError = { error ->
                                    DiagnosticLogger.record(
                                        module = DiagnosticModule.Mirror,
                                        operation = appString(R.string.diag_op_audio_stream),
                                        target = kadbManager.currentEndpoint(),
                                        message = appString(R.string.scrcpy_audio_stream_error),
                                        suggestion =
                                            appString(R.string.scrcpy_start_failed_fallback_suggestion),
                                        cause = error,
                                    )
                                    onAudioError(error)
                                },
                            )
                        session = created
                        currentCoroutineContext().ensureActive()
                        check(generation.get() == token) { "Mirror start cancelled" }
                        created.start()
                        AdbOperationResult.Success(Unit)
                    }
                        .getOrElse { error ->
                            stopLocked()
                            DiagnosticLogger.record(
                                module = DiagnosticModule.Mirror,
                                operation = appString(R.string.diag_op_start_mirror),
                                target = kadbManager.currentEndpoint(),
                                message = appString(R.string.scrcpy_start_failed),
                                suggestion = mirrorDiagnosticSuggestion(qualityPreset, optionsText),
                                cause = error,
                            )
                            AdbOperationResult.Failure(
                                message = appString(R.string.scrcpy_start_failed),
                                suggestion =
                                    error.message
                                        ?: appString(
                                            R.string.scrcpy_start_failed_fallback_suggestion
                                        ),
                                cause = error,
                            )
                        }
                } finally {
                    if (!currentCoroutineContext().isActive || generation.get() != token) {
                        withContext(NonCancellable) { stopLocked() }
                    }
                }
            }
        }

    fun sendTouch(event: MirrorTouchEvent) {
        runCatching {
            session?.controlClient?.sendTouch(event)
        }
            .onFailure { error ->
                recordControlFailure(
                    appString(R.string.diag_op_send_touch),
                    appString(R.string.scrcpy_send_touch_failed),
                    error,
                )
            }
    }

    fun sendKey(keyCode: Int) {
        runCatching {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                session?.controlClient?.sendBackOrScreenOn()
            } else {
                session?.controlClient?.sendKey(keyCode)
            }
        }
            .onFailure { error ->
                recordControlFailure(
                    appString(R.string.diag_op_send_key),
                    appString(R.string.scrcpy_send_key_failed),
                    error,
                )
            }
    }

    fun sendText(text: String) {
        runCatching { session?.controlClient?.sendText(text) }
            .onFailure { error ->
                recordControlFailure(
                    appString(R.string.diag_op_send_text),
                    appString(R.string.scrcpy_send_text_failed),
                    error,
                )
            }
    }

    fun setScreenPower(on: Boolean) {
        runCatching { session?.controlClient?.setDisplayPower(on) }
            .onFailure { error ->
                recordControlFailure(
                    appString(R.string.diag_op_set_screen_power),
                    appString(R.string.scrcpy_set_screen_power_failed),
                    error,
                )
            }
    }

    fun setSurface(surface: Surface) {
        session?.setSurface(surface)
    }

    fun clearSurface() {
        session?.clearSurface()
    }

    fun isRunning(): Boolean = session != null

    suspend fun stop() =
        withContext(Dispatchers.IO + NonCancellable) {
            lifecycleMutex.withLock { stopLocked() }
        }

    private suspend fun stopLocked() {
        val current = session
        session = null
        if (current != null) {
            operationCatching { current.stop() }
                .onFailure { error ->
                    DiagnosticLogger.record(
                        module = DiagnosticModule.Mirror,
                        operation = appString(R.string.diag_op_stop_mirror),
                        message = appString(R.string.scrcpy_stop_release_failed),
                        suggestion = appString(R.string.scrcpy_stop_release_failed_suggestion),
                        cause = error,
                    )
                }
        }
    }

    private fun recordControlFailure(operation: String, message: String, error: Throwable) {
        DiagnosticLogger.record(
            module = DiagnosticModule.Mirror,
            operation = operation,
            message = message,
            suggestion = appString(R.string.scrcpy_control_disconnected_suggestion),
            cause = error,
        )
    }

    private fun mirrorDiagnosticSuggestion(
        qualityPreset: MirrorQualityPreset,
        optionsText: String,
        serverLog: String = "",
    ): String {
        val base =
            appString(
                R.string.scrcpy_mirror_diagnostic_template,
                appString(qualityPreset.labelRes),
                optionsText,
            )
        return if (serverLog.isBlank()) {
            base
        } else {
            appString(
                R.string.scrcpy_mirror_diagnostic_with_log,
                base,
                serverLog.take(ServerLogDiagnosticMaxChars),
            )
        }
    }

    private companion object {
        const val ServerLogDiagnosticMaxChars = 300
        const val MinAudioSdkInt = 30
    }
}
