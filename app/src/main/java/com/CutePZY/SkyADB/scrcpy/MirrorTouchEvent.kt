package com.CutePZY.SkyADB.scrcpy

import android.view.MotionEvent

data class MirrorTouchEvent(
    val actionMasked: Int,
    val x: Float,
    val y: Float,
    val pressure: Float,
    val pointerId: Int,
    val actionButton: Int,
    val buttons: Int,
    val surfaceWidth: Int,
    val surfaceHeight: Int,
) {
    val isMove: Boolean
        get() = actionMasked == MotionEvent.ACTION_MOVE

    companion object {
        /** 把一次 MotionEvent 展开成待发送的触摸事件；MOVE 会为每个指针各生成一条。 */
        fun fromAll(event: MotionEvent, surfaceWidth: Int, surfaceHeight: Int): List<MirrorTouchEvent> {
            val pointerCount = event.pointerCount
            if (pointerCount <= 0) return emptyList()
            val pointers = ArrayList<TouchPointer>(pointerCount)
            for (index in 0 until pointerCount) {
                pointers += TouchPointer(
                    id = event.getPointerId(index),
                    x = event.getX(index),
                    y = event.getY(index),
                    pressure = event.getPressure(index),
                )
            }
            return expandTouchEvents(
                actionMasked = event.actionMasked,
                actionIndex = event.actionIndex,
                pointers = pointers,
                actionButton = event.actionButton,
                buttons = event.buttonState,
                surfaceWidth = surfaceWidth,
                surfaceHeight = surfaceHeight,
            )
        }
    }
}

/** 单个指针在某时刻的坐标信息，用于把 MotionEvent 与纯逻辑解耦。 */
internal data class TouchPointer(
    val id: Int,
    val x: Float,
    val y: Float,
    val pressure: Float,
)

/**
 * 将一次触摸动作展开为需要发送的事件列表。
 *
 * - DOWN / POINTER_DOWN / UP / POINTER_UP：只发送 actionIndex 指向的指针；
 * - MOVE：所有按下中的指针各发送一条，保证多指同时移动时每个指针的位置都能更新；
 * - CANCEL：把每个指针转成一条 UP，及时清空服务端指针表，避免残留“按下未抬起”。
 */
internal fun expandTouchEvents(
    actionMasked: Int,
    actionIndex: Int,
    pointers: List<TouchPointer>,
    actionButton: Int,
    buttons: Int,
    surfaceWidth: Int,
    surfaceHeight: Int,
): List<MirrorTouchEvent> {
    if (pointers.isEmpty() || surfaceWidth <= 0 || surfaceHeight <= 0) return emptyList()

    fun event(action: Int, index: Int): MirrorTouchEvent {
        val pointer = pointers[index]
        return MirrorTouchEvent(
            actionMasked = action,
            x = pointer.x,
            y = pointer.y,
            pressure = pointer.pressure,
            pointerId = pointer.id,
            actionButton = actionButton,
            buttons = buttons,
            surfaceWidth = surfaceWidth,
            surfaceHeight = surfaceHeight,
        )
    }

    return when (actionMasked) {
        MotionEvent.ACTION_DOWN,
        MotionEvent.ACTION_POINTER_DOWN,
        MotionEvent.ACTION_UP,
        MotionEvent.ACTION_POINTER_UP -> listOf(event(actionMasked, actionIndex.coerceIn(0, pointers.lastIndex)))

        MotionEvent.ACTION_MOVE -> pointers.indices.map { event(MotionEvent.ACTION_MOVE, it) }

        MotionEvent.ACTION_CANCEL -> pointers.indices.map { event(MotionEvent.ACTION_UP, it) }

        else -> emptyList()
    }
}
