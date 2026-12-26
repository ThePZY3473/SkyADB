package com.CutePZY.SkyADB.adb

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbServerStartPolicyTest {
    private val normalOutput = "* daemon not running; starting now at tcp:5037\n* daemon started successfully"

    @Test fun recognizesDaemonStartedOutputAcrossWhitespaceAndCase() {
        assertTrue(AdbServerStartPolicy.reportsStartedSuccessfully(normalOutput))
        assertTrue(AdbServerStartPolicy.reportsStartedSuccessfully("DAEMON   STARTED   SUCCESSFULLY"))
        assertTrue(AdbServerStartPolicy.reportsStartedSuccessfully("\n* daemon started\nsuccessfully\n"))
        assertFalse(AdbServerStartPolicy.reportsStartedSuccessfully("* daemon not running; starting now at tcp:5037"))
        assertFalse(AdbServerStartPolicy.reportsStartedSuccessfully(""))
    }

    @Test fun succeedsWhenExitZeroAndPortRunningOrOutputReportedSuccess() {
        assertTrue(AdbServerStartPolicy.isSuccessful(0, "", portRunning = true))
        assertTrue(AdbServerStartPolicy.isSuccessful(0, normalOutput, portRunning = false))
        assertTrue(AdbServerStartPolicy.isSuccessful(0, normalOutput, portRunning = true))
        // 退出码非 0 时即使端口可连或输出含成功字样也不算本次启动成功
        assertFalse(AdbServerStartPolicy.isSuccessful(1, normalOutput, portRunning = true))
        assertFalse(AdbServerStartPolicy.isSuccessful(127, "", portRunning = true))
    }

    @Test fun failsWhenExitZeroButNeitherPortRunningNorOutputMarker() {
        assertFalse(AdbServerStartPolicy.isSuccessful(0, "* daemon not running; starting now at tcp:5037", portRunning = false))
        assertFalse(AdbServerStartPolicy.isSuccessful(0, "error: could not install *smartsocket* listener", portRunning = false))
    }
}
