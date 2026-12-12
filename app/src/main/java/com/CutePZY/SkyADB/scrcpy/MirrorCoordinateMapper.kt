package com.CutePZY.SkyADB.scrcpy

import kotlin.math.roundToInt

data class RemotePoint(
    val x: Int,
    val y: Int,
    val screenWidth: Int,
    val screenHeight: Int,
)

object MirrorCoordinateMapper {
    fun map(
        x: Float,
        y: Float,
        surfaceWidth: Int,
        surfaceHeight: Int,
        videoWidth: Int,
        videoHeight: Int,
    ): RemotePoint? {
        val viewport = viewport(surfaceWidth, surfaceHeight, videoWidth, videoHeight) ?: return null

        // 手指从画面内拖到画面外再松开时，坐标会越界。这里不能丢弃事件，否则远端
        // 收不到这次的 MOVE/UP，指针会一直停在按下状态；夹到可视区域边缘后照常发送。
        val clampedX = x.coerceIn(viewport.left, viewport.right)
        val clampedY = y.coerceIn(viewport.top, viewport.bottom)

        val remoteX = ((clampedX - viewport.left) / viewport.width * videoWidth)
            .roundToInt()
            .coerceIn(0, videoWidth - 1)
        val remoteY = ((clampedY - viewport.top) / viewport.height * videoHeight)
            .roundToInt()
            .coerceIn(0, videoHeight - 1)

        return RemotePoint(
            x = remoteX,
            y = remoteY,
            screenWidth = videoWidth,
            screenHeight = videoHeight,
        )
    }

    private fun viewport(
        surfaceWidth: Int,
        surfaceHeight: Int,
        videoWidth: Int,
        videoHeight: Int,
    ): Viewport? {
        if (surfaceWidth <= 0 || surfaceHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) {
            return null
        }
        val scale = minOf(
            surfaceWidth.toFloat() / videoWidth.toFloat(),
            surfaceHeight.toFloat() / videoHeight.toFloat(),
        )
        val width = videoWidth * scale
        val height = videoHeight * scale
        return Viewport(
            left = (surfaceWidth - width) / 2f,
            top = (surfaceHeight - height) / 2f,
            width = width,
            height = height,
        )
    }

    private data class Viewport(
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float,
    ) {
        val right: Float get() = left + width
        val bottom: Float get() = top + height
    }
}
