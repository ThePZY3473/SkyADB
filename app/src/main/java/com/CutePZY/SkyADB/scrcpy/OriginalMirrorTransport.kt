package com.CutePZY.SkyADB.scrcpy

import android.content.Context
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.adb.OriginalAdbManager
import com.CutePZY.SkyADB.adb.OriginalTools
import com.CutePZY.SkyADB.adb.destroyForciblyCompat
import com.CutePZY.SkyADB.adb.isAliveCompat
import com.CutePZY.SkyADB.adb.waitForCompat
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.i18n.appString
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import okio.BufferedSink
import okio.BufferedSource
import okio.Source
import okio.buffer
import okio.sink
import okio.source

/**
 * 原版 adb 二进制的镜像传输实现。
 *
 * - `shell:` 流直接启动 `adb -s <serial> shell <command>` 子进程；
 * - `localabstract:` 流通过 `adb forward tcp:0 localabstract:<name>` 获取 server
 *   分配的本地端口，再连接 127.0.0.1 得到双向字节流；
 * - 推送 scrcpy-server 时先写入缓存临时文件，再调用 `adb push`。
 *
 * 仅负责当前已连接的单台设备，其他设备路由由调用方保证。
 */
internal class OriginalMirrorTransport(
    private val context: Context,
) : MirrorTransport {
    private val serial: String
        get() = OriginalAdbManager.activeSerial()
            ?: error(appString(R.string.kadb_not_connected))

    private fun startProcess(args: List<String>, mergeError: Boolean): Process {
        val executable = OriginalTools.adbExecutable(context)
            ?: error(appString(R.string.adb_external_tools_missing))
        val builder = ProcessBuilder(listOf(executable.absolutePath, "-s", serial) + args)
        builder.environment().apply {
            putAll(OriginalTools.environment(context, AdbRuntime.serverPort))
        }
        builder.redirectErrorStream(mergeError)
        return builder.start()
    }

    private fun runAdbSync(args: List<String>, timeoutSeconds: Long): Pair<Int, String> {
        val process = startProcess(args, mergeError = true)
        return try {
            val output = process.inputStream.bufferedReader().use { it.readText() }
            if (!process.waitForCompat(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForciblyCompat()
                return 124 to output.trim()
            }
            process.exitValue() to output.trim()
        } finally {
            if (process.isAliveCompat()) process.destroy()
        }
    }

    override fun pushServer(input: Source, remotePath: String, mode: Int, mtime: Long) {
        val temp = File.createTempFile("scrcpy-server-", ".jar", context.cacheDir)
        try {
            temp.outputStream().use { output ->
                input.use { source ->
                    val buffer = okio.Buffer()
                    while (true) {
                        val count = source.read(buffer, 1024 * 1024)
                        if (count < 0) break
                        output.write(buffer.readByteArray())
                    }
                }
            }
            val (exitCode, output) = runAdbSync(listOf("push", temp.absolutePath, remotePath), 60)
            if (exitCode != 0) {
                error(output.ifBlank { "adb push failed ($exitCode)" })
            }
        } finally {
            temp.delete()
        }
    }

    override fun open(service: String): MirrorStream {
        return when {
            service.startsWith("shell:") -> {
                val command = service.removePrefix("shell:")
                val process = startProcess(listOf("shell", command), mergeError = true)
                ProcessMirrorStream(process)
            }
            service.startsWith("localabstract:") -> {
                val name = service.removePrefix("localabstract:")
                val (exitCode, output) = runAdbSync(listOf("forward", "tcp:0", "localabstract:$name"), 15)
                val port = Regex("(\\d+)\\s*$").find(output)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (exitCode != 0 || port == null) {
                    error(output.ifBlank { "adb forward failed ($exitCode)" })
                }
                val socket = Socket()
                try {
                    socket.connect(InetSocketAddress("127.0.0.1", port), 10_000)
                } catch (error: Throwable) {
                    runCatching { socket.close() }
                    runAdbSync(listOf("forward", "--remove", "tcp:$port"), 5)
                    throw error
                }
                SocketMirrorStream(socket) {
                    // 关闭流后清理对应的 forward 规则，避免 server 中残留端口映射。
                    runCatching { runAdbSync(listOf("forward", "--remove", "tcp:$port"), 5) }
                }
            }
            else -> error("Unsupported ADB service: $service")
        }
    }

    private class ProcessMirrorStream(private val process: Process) : MirrorStream {
        override val source: BufferedSource = process.inputStream.source().buffer()
        override val sink: BufferedSink = process.outputStream.sink().buffer()

        override fun close() {
            runCatching { sink.close() }
            runCatching { source.close() }
            runCatching { process.destroy() }
        }
    }

    private class SocketMirrorStream(
        private val socket: Socket,
        private val onClose: () -> Unit,
    ) : MirrorStream {
        override val source: BufferedSource = socket.getInputStream().source().buffer()
        override val sink: BufferedSink = socket.getOutputStream().sink().buffer()

        override fun close() {
            runCatching { sink.close() }
            runCatching { source.close() }
            runCatching { socket.close() }
            runCatching { onClose() }
        }
    }
}
