package com.CutePZY.SkyADB.ai

import com.CutePZY.SkyADB.model.AdbDevice
import com.CutePZY.SkyADB.model.ConnectionState
import com.CutePZY.SkyADB.model.DeviceType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentEnvironmentsTest {
    @Test fun recentDevicesShowTheirActualConnectionState() {
        val recent = listOf(AdbDevice("tv", "Living room", "192.168.1.10", 5555, DeviceType.Unknown, ConnectionState.Disconnected, ""))
        val offline = AgentTools.formatEnvironments(AiConfig(), listOf(AgentSessions.Device("tv", "192.168.1.10:5555", false)), recent, original = false)
        assertTrue(offline.contains("disconnected; use agent_connect to reconnect"))
        assertTrue(offline.contains("name=\"Living room\", host=\"192.168.1.10\", port=5555, not connected"))
        val online = AgentTools.formatEnvironments(AiConfig(), listOf(AgentSessions.Device("active", "192.168.1.10:5555")), recent, original = false)
        assertTrue(online.contains("connected ID=active"))
        assertTrue(online.contains("call agent_connect with its host and port"))
    }

    @Test fun originalModeDoesNotSuggestAgentConnect() {
        val recent = listOf(AdbDevice("tv", "Living room", "192.168.1.10", 5555, DeviceType.Unknown, ConnectionState.Disconnected, ""))
        val active = AgentTools.formatEnvironments(AiConfig(), listOf(AgentSessions.Device("active", "192.168.1.10:5555")), recent, original = true)
        assertTrue(active.contains("active: ADB 192.168.1.10:5555 (connected)"))
        assertTrue(active.contains("Original adb mode is active"))
        assertTrue(active.contains("agent_connect is disabled"))
        assertFalse(active.contains("use agent_connect to reconnect"))
        assertFalse(active.contains("call agent_connect with its host and port"))

        val offline = AgentTools.formatEnvironments(AiConfig(), listOf(AgentSessions.Device("active", "192.168.1.10:5555", false)), recent, original = true)
        assertTrue(offline.contains("active: ADB 192.168.1.10:5555 (disconnected)"))
        assertFalse(offline.contains("use agent_connect to reconnect"))
        assertFalse(offline.contains("call agent_connect with its host and port"))
    }
}
