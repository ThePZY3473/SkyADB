package com.CutePZY.SkyADB.adb

import org.junit.Assert.assertEquals
import org.junit.Test

class OriginalAdbCommandTest {
    @Test fun allowsOmittingOrIncludingAdbExecutable() {
        assertEquals(listOf("devices"), OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("devices")))
        assertEquals(listOf("devices"), OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("adb devices")))
        assertEquals(listOf("devices"), OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("ADB devices")))
        assertEquals(
            listOf("install", "-r", "a.apk"),
            OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("adb install -r a.apk")),
        )
        assertEquals(
            listOf("-s", "serial", "shell", "echo", "hi"),
            OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("/data/app/adb -s serial shell echo hi")),
        )
        // 路径文件名不是 adb 时按省略 adb 的普通命令处理
        assertEquals(
            listOf("devices"),
            OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("devices")),
        )
    }

    @Test fun tokenizesQuotesAndEscapesForAdbShell() {
        // `adb shell "echo hi && ls"` 中整段作为单个 shell 参数
        assertEquals(
            listOf("shell", "echo hi && ls"),
            OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("adb shell \"echo hi && ls\"")),
        )
        assertEquals(
            listOf("shell", "echo", "hello world"),
            OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("shell echo 'hello world'")),
        )
        assertEquals(
            listOf("shell", "echo", "\"hi\""),
            OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("adb shell echo \\\"hi\\\"")),
        )
        assertEquals(
            listOf("push", "a b.txt", "/sdcard/a b.txt"),
            OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("push \"a b.txt\" '/sdcard/a b.txt'")),
        )
        // 空引号参数保留；空命令无参数
        assertEquals(listOf("shell", "echo", ""), OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("adb shell echo \"\"")))
        assertEquals(emptyList<String>(), OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("adb")))
        assertEquals(emptyList<String>(), OriginalAdbCommandLine.normalize(OriginalAdbCommandLine.tokenize("   ")))
    }

    @Test fun connectSuccessAdoptsTarget() {
        assertEquals(
            AdbConnectionSync.AdoptWifi("192.168.1.20", 5555),
            OriginalAdbConnectionSync.plan(listOf("connect", "192.168.1.20"), 0, "connected to 192.168.1.20:5555", null),
        )
        assertEquals(
            AdbConnectionSync.AdoptWifi("192.168.1.20", 5556),
            OriginalAdbConnectionSync.plan(listOf("connect", "192.168.1.20:5556"), 0, "already connected to 192.168.1.20:5556", "10.0.0.2:5555"),
        )
        // 失败输出即使退出码为 0 也不接管
        assertEquals(
            AdbConnectionSync.None,
            OriginalAdbConnectionSync.plan(listOf("connect", "192.168.1.20:5555"), 0, "failed to connect to '192.168.1.20:5555'", null),
        )
        assertEquals(
            AdbConnectionSync.None,
            OriginalAdbConnectionSync.plan(listOf("connect", "192.168.1.20:5555"), 1, "connected to 192.168.1.20:5555", null),
        )
        assertEquals(
            AdbConnectionSync.None,
            OriginalAdbConnectionSync.plan(listOf("connect"), 0, "connected to 192.168.1.20:5555", null),
        )
        // 不是子命令时不触发同步
        assertEquals(
            AdbConnectionSync.None,
            OriginalAdbConnectionSync.plan(listOf("shell", "connect", "192.168.1.20:5555"), 0, "connected to 192.168.1.20:5555", null),
        )
    }

    @Test fun disconnectSuccessIsScopedToCurrentEndpoint() {
        assertEquals(
            AdbConnectionSync.DisconnectAll,
            OriginalAdbConnectionSync.plan(listOf("disconnect"), 0, "disconnected everything", "192.168.1.20:5555"),
        )
        assertEquals(
            AdbConnectionSync.DisconnectAll,
            OriginalAdbConnectionSync.plan(listOf("disconnect"), 0, "", null),
        )
        assertEquals(
            AdbConnectionSync.DisconnectCurrent,
            OriginalAdbConnectionSync.plan(listOf("disconnect", "192.168.1.20:5555"), 0, "disconnected 192.168.1.20:5555", "192.168.1.20:5555"),
        )
        // 省略端口时与当前 host:port 匹配
        assertEquals(
            AdbConnectionSync.DisconnectCurrent,
            OriginalAdbConnectionSync.plan(listOf("disconnect", "192.168.1.20"), 0, "disconnected 192.168.1.20:5555", "192.168.1.20:5555"),
        )
        // 断开的是其他设备：不改变当前连接
        assertEquals(
            AdbConnectionSync.None,
            OriginalAdbConnectionSync.plan(listOf("disconnect", "10.0.0.2:5555"), 0, "disconnected 10.0.0.2:5555", "192.168.1.20:5555"),
        )
        assertEquals(
            AdbConnectionSync.None,
            OriginalAdbConnectionSync.plan(listOf("disconnect", "192.168.1.20:5555"), 0, "error: no such device '192.168.1.20:5555'", "192.168.1.20:5555"),
        )
        assertEquals(
            AdbConnectionSync.None,
            OriginalAdbConnectionSync.plan(listOf("disconnect", "192.168.1.20:5555"), 1, "disconnected 192.168.1.20:5555", "192.168.1.20:5555"),
        )
    }

    @Test fun tcpipSuccessRequiresZeroExitWithoutErrorOutput() {
        assertEquals(
            AdbConnectionSync.TcpipDisconnected,
            OriginalAdbConnectionSync.plan(listOf("tcpip", "5555"), 0, "restarting in TCP mode port: 5555", "usb:1-1"),
        )
        assertEquals(
            AdbConnectionSync.None,
            OriginalAdbConnectionSync.plan(listOf("tcpip", "5555"), 1, "error: no devices/emulators found", "usb:1-1"),
        )
        assertEquals(
            AdbConnectionSync.None,
            OriginalAdbConnectionSync.plan(listOf("tcpip", "5555"), 0, "error: device offline", "usb:1-1"),
        )
    }
}
