package com.CutePZY.SkyADB.scrcpy

import android.view.KeyEvent
import com.flyfishxu.kadb.stream.AdbStream

class ScrcpyControlClient(
    private val stream: AdbStream,
) {
    private val lock = Any()

    @Volatile
    var videoWidth: Int = 0
        private set

    @Volatile
    var videoHeight: Int = 0
        private set

    fun updateVideoSize(width: Int, height: Int) {
        videoWidth = width
        videoHeight = height
    }

    fun sendTouch(event: MirrorTouchEvent) {
        val width = videoWidth
        val height = videoHeight
        val action = ScrcpyProtocol.motionAction(event.actionMasked) ?: return
        val point = MirrorCoordinateMapper.map(
            x = event.x,
            y = event.y,
            surfaceWidth = event.surfaceWidth,
            surfaceHeight = event.surfaceHeight,
            videoWidth = width,
            videoHeight = height,
        ) ?: return

        // 统一使用真实 pointerId（0、1、2…）：多指手势中若第一指用鼠标指针 -1、
        // 其余用触摸 id，服务端会把它们识别为不同输入源，导致缩放/多指操作错乱。
        send(
            ScrcpyProtocol.touch(
                action = action,
                pointerId = event.pointerId.toLong(),
                x = point.x,
                y = point.y,
                screenWidth = point.screenWidth,
                screenHeight = point.screenHeight,
                pressure = event.pressure,
                actionButton = event.actionButton,
                buttons = event.buttons,
            ),
        )
    }

    fun sendKey(keyCode: Int) {
        synchronized(lock) {
            stream.sink.write(ScrcpyProtocol.keyEvent(KeyEvent.ACTION_DOWN, keyCode))
            stream.sink.write(ScrcpyProtocol.keyEvent(KeyEvent.ACTION_UP, keyCode))
            stream.sink.flush()
        }
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        send(ScrcpyProtocol.setClipboard(text = text, paste = true))
    }

    fun resetVideo() {
        send(ScrcpyProtocol.resetVideo())
    }

    fun sendBackOrScreenOn() {
        synchronized(lock) {
            stream.sink.write(ScrcpyProtocol.backOrScreenOn())
            stream.sink.write(ScrcpyProtocol.backOrScreenOn(KeyEvent.ACTION_UP))
            stream.sink.flush()
        }
    }

    fun setDisplayPower(on: Boolean) {
        send(ScrcpyProtocol.setDisplayPower(on))
    }

    /** 摄像头手电筒（后置闪光灯）开关。 */
    fun setTorch(enabled: Boolean) {
        send(ScrcpyProtocol.setCameraTorch(enabled))
    }

    private fun send(bytes: ByteArray) {
        synchronized(lock) {
            stream.sink.write(bytes)
            stream.sink.flush()
        }
    }
}
