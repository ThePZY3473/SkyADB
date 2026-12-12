package com.CutePZY.SkyADB.scrcpy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MirrorCoordinateMapperTest {
    @Test
    fun pointInsideViewport_mapsProportionally() {
        val point = MirrorCoordinateMapper.map(
            x = 540f,
            y = 1200f,
            surfaceWidth = 1080,
            surfaceHeight = 2400,
            videoWidth = 1080,
            videoHeight = 2400,
        )

        assertEquals(540, point?.x)
        assertEquals(1200, point?.y)
        assertEquals(1080, point?.screenWidth)
        assertEquals(2400, point?.screenHeight)
    }

    @Test
    fun pointBeyondRightEdge_isClampedInsteadOfDropped() {
        val point = MirrorCoordinateMapper.map(
            x = 1600f,
            y = 1200f,
            surfaceWidth = 1080,
            surfaceHeight = 2400,
            videoWidth = 1080,
            videoHeight = 2400,
        )

        assertEquals(1079, point?.x)
        assertEquals(1200, point?.y)
    }

    @Test
    fun pointBeyondTopEdge_isClampedIntoLetterboxedVideo() {
        // 画面 1080x1920 居中在 1080x2400 的容器里，上下各留 240 的黑边。
        val point = MirrorCoordinateMapper.map(
            x = 100f,
            y = 10f,
            surfaceWidth = 1080,
            surfaceHeight = 2400,
            videoWidth = 1080,
            videoHeight = 1920,
        )

        assertEquals(100, point?.x)
        assertEquals(0, point?.y)
    }

    @Test
    fun pointBeyondBottomEdge_isClampedToLastVideoRow() {
        val point = MirrorCoordinateMapper.map(
            x = 100f,
            y = 3000f,
            surfaceWidth = 1080,
            surfaceHeight = 2400,
            videoWidth = 1080,
            videoHeight = 1920,
        )

        assertEquals(1919, point?.y)
    }

    @Test
    fun negativeCoordinates_areClamped() {
        val point = MirrorCoordinateMapper.map(
            x = -50f,
            y = -50f,
            surfaceWidth = 1080,
            surfaceHeight = 2400,
            videoWidth = 1080,
            videoHeight = 2400,
        )

        assertEquals(0, point?.x)
        assertEquals(0, point?.y)
    }

    @Test
    fun invalidSizes_returnNull() {
        assertNull(
            MirrorCoordinateMapper.map(
                x = 10f,
                y = 10f,
                surfaceWidth = 0,
                surfaceHeight = 2400,
                videoWidth = 1080,
                videoHeight = 2400,
            ),
        )
        assertNull(
            MirrorCoordinateMapper.map(
                x = 10f,
                y = 10f,
                surfaceWidth = 1080,
                surfaceHeight = 2400,
                videoWidth = 0,
                videoHeight = 2400,
            ),
        )
    }
}
