package com.CutePZY.SkyADB.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentAdbHostTest {
    @Test fun originalResultKeepsExitAndStreams() {
        val text = AgentAdbHost.formatOriginalResult(
            exitCode = 0,
            stdout = "List of devices attached\nemulator-5554\tdevice\n",
            stderr = "",
            truncated = false,
            syncNote = null,
        )
        assertTrue(text.startsWith("exit=0\n"))
        assertTrue(text.contains("stdout=List of devices attached\nemulator-5554\tdevice"))
        assertTrue(text.contains("\nstderr="))
        assertFalse(text.contains("[output truncated]"))
        assertFalse(text.contains("sync="))
    }

    @Test fun originalResultMarksTruncationAndSyncNote() {
        val text = AgentAdbHost.formatOriginalResult(
            exitCode = 1,
            stdout = "output",
            stderr = "error: no devices/emulators found",
            truncated = true,
            syncNote = "sync failed",
        )
        assertTrue(text.contains("[output truncated]"))
        assertTrue(text.contains("stderr=error: no devices/emulators found"))
        assertTrue(text.endsWith("sync=sync failed"))
    }

    @Test fun truncateOutputKeepsShortText() {
        assertEquals("adb devices", AgentAdbHost.truncateOutput("adb devices", 20))
        assertEquals("adb devices", AgentAdbHost.truncateOutput("adb devices", 11))
    }

    @Test fun truncateOutputCutsAtLimitWithoutSplittingSurrogatePair() {
        val text = "a😀bcdef"
        val truncated = AgentAdbHost.truncateOutput(text, 2)
        assertEquals("a\n[output truncated]", truncated)
        val exactLimit = AgentAdbHost.truncateOutput(text, 3)
        assertEquals("a😀\n[output truncated]", exactLimit)
    }

    @Test fun truncateOutputHandlesZeroLimit() {
        assertEquals("[output truncated]", AgentAdbHost.truncateOutput("anything", 0))
    }
}
