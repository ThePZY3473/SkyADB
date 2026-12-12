package com.CutePZY.SkyADB.scrcpy

import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorTouchEventTest {
    private fun pointers(vararg ids: Int): List<TouchPointer> = ids.mapIndexed { index, id ->
        TouchPointer(
            id = id,
            x = 10f * (index + 1),
            y = 20f * (index + 1),
            pressure = 0.5f + index * 0.1f,
        )
    }

    private fun expand(actionMasked: Int, actionIndex: Int = 0, pointers: List<TouchPointer>) =
        expandTouchEvents(
            actionMasked = actionMasked,
            actionIndex = actionIndex,
            pointers = pointers,
            actionButton = 0,
            buttons = 0,
            surfaceWidth = 1080,
            surfaceHeight = 1920,
        )

    @Test
    fun move_expandsEveryPointer() {
        val events = expand(MotionEvent.ACTION_MOVE, pointers = pointers(0, 1, 2))

        assertEquals(3, events.size)
        assertEquals(listOf(0, 1, 2), events.map { it.pointerId })
        assertEquals(10f, events[0].x, 0f)
        assertEquals(20f, events[1].x, 0f)
        assertEquals(30f, events[2].x, 0f)
        assertEquals(20f, events[0].y, 0f)
        assertEquals(40f, events[1].y, 0f)
        assertEquals(60f, events[2].y, 0f)
        assertTrue(events.all { it.isMove })
    }

    @Test
    fun pointerDown_onlySendsActionIndexPointer() {
        val events = expand(
            MotionEvent.ACTION_POINTER_DOWN,
            actionIndex = 2,
            pointers = pointers(0, 1, 2),
        )

        assertEquals(1, events.size)
        assertEquals(2, events.single().pointerId)
        assertEquals(30f, events.single().x, 0f)
        assertEquals(MotionEvent.ACTION_POINTER_DOWN, events.single().actionMasked)
    }

    @Test
    fun pointerUp_onlySendsActionIndexPointer() {
        val events = expand(
            MotionEvent.ACTION_POINTER_UP,
            actionIndex = 1,
            pointers = pointers(0, 1, 2),
        )

        assertEquals(1, events.size)
        assertEquals(1, events.single().pointerId)
    }

    @Test
    fun cancel_turnsEveryPointerIntoUp() {
        val events = expand(MotionEvent.ACTION_CANCEL, pointers = pointers(0, 1))

        assertEquals(2, events.size)
        assertTrue(events.all { it.actionMasked == MotionEvent.ACTION_UP })
        assertEquals(listOf(0, 1), events.map { it.pointerId })
    }

    @Test
    fun outOfRangeActionIndex_isClamped() {
        val events = expand(
            MotionEvent.ACTION_POINTER_DOWN,
            actionIndex = 5,
            pointers = pointers(0, 1),
        )

        assertEquals(1, events.size)
        assertEquals(1, events.single().pointerId)
    }

    @Test
    fun invalidSurfaceSize_returnsEmpty() {
        val events = expandTouchEvents(
            actionMasked = MotionEvent.ACTION_DOWN,
            actionIndex = 0,
            pointers = pointers(0),
            actionButton = 0,
            buttons = 0,
            surfaceWidth = 0,
            surfaceHeight = 1920,
        )

        assertTrue(events.isEmpty())
    }

    @Test
    fun unsupportedAction_returnsEmpty() {
        val events = expand(MotionEvent.ACTION_HOVER_MOVE, pointers = pointers(0))

        assertTrue(events.isEmpty())
    }
}
