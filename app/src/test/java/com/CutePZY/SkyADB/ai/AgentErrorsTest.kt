package com.CutePZY.SkyADB.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentErrorsTest {
    @Test fun sessionChangeIsTranslatedToReadableMessage() {
        val readable = "连接已变化，请重试"
        assertEquals(readable, AgentErrors.humanize("ADB session changed", readable))
        assertEquals(readable, AgentErrors.humanize("IllegalStateException: ADB session changed", readable))
    }

    @Test fun otherErrorsArePreserved() {
        assertEquals("Unknown device: tv", AgentErrors.humanize("Unknown device: tv", "连接已变化"))
        assertEquals("ADB device is not connected: active", AgentErrors.humanize("ADB device is not connected: active", "连接已变化"))
    }
}
