package com.CutePZY.SkyADB.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 当前使用的 ADB/Fastboot 实现模式。 */
enum class AdbImplementation {
    /** 内置 kadb + 自研 Fastboot（原行为）。 */
    Kadb,

    /** 原版 adb + 原版 fastboot 外部二进制。 */
    OriginalAdb,
}

data class AdbRuntimeState(
    val implementation: AdbImplementation = AdbImplementation.Kadb,
    val serverPort: Int = DefaultAdbServerPort,
)

/** adb server 端口范围。 */
const val DefaultAdbServerPort = 5037
const val AdbServerPortMin = 1024
const val AdbServerPortMax = 65535

/**
 * 全局运行模式快照。
 *
 * 设置以异步方式从 DataStore 读取，这里保存最新值供 KadbManager / AdbRepository 等
 * 非 Composable 调用点同步读取；界面通过 [state] 订阅变化。
 */
object AdbRuntime {
    private val _state = MutableStateFlow(AdbRuntimeState())
    val state: StateFlow<AdbRuntimeState> = _state.asStateFlow()

    val isOriginal: Boolean
        get() = _state.value.implementation == AdbImplementation.OriginalAdb

    val serverPort: Int
        get() = _state.value.serverPort

    fun update(settings: AppSettings) {
        update(settings.adbImplementation, settings.adbServerPort)
    }

    fun update(implementation: AdbImplementation, serverPort: Int) {
        val normalizedPort = serverPort.takeIf { it in AdbServerPortMin..AdbServerPortMax } ?: DefaultAdbServerPort
        val next = AdbRuntimeState(implementation, normalizedPort)
        if (_state.value != next) _state.value = next
    }

    /** 测试或预览用：重置为默认内置模式。 */
    fun reset() {
        _state.value = AdbRuntimeState()
    }
}
