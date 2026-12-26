package com.CutePZY.SkyADB.scrcpy

import com.flyfishxu.kadb.Kadb
import com.flyfishxu.kadb.stream.AdbStream
import okio.BufferedSink
import okio.BufferedSource
import okio.Source

/**
 * 与 kadb `AdbStream` 等价的镜像流抽象。
 *
 * 内置 kadb 与外部原版 adb 都能提供 source/sink 双向流，从而共用 scrcpy 协议、
 * 解码器与控制客户端，而不用复制整套镜像实现。
 */
interface MirrorStream : AutoCloseable {
    val source: BufferedSource
    val sink: BufferedSink
    override fun close()
}

/** 镜像所需的 ADB 能力：推送 scrcpy-server 与打开 shell/localabstract 服务流。 */
interface MirrorTransport {
    fun pushServer(input: Source, remotePath: String, mode: Int, mtime: Long)

    /** 打开 `shell:<命令>` 或 `localabstract:<名称>` 服务流。 */
    fun open(service: String): MirrorStream
}

/** 内置 kadb 的镜像传输实现，直接包装 kadb 的 AdbStream。 */
class KadbMirrorTransport(private val kadb: Kadb) : MirrorTransport {
    override fun pushServer(input: Source, remotePath: String, mode: Int, mtime: Long) {
        kadb.push(input, remotePath, mode, mtime)
    }

    override fun open(service: String): MirrorStream = KadbMirrorStream(kadb.open(service))

    private class KadbMirrorStream(private val stream: AdbStream) : MirrorStream {
        override val source: BufferedSource get() = stream.source
        override val sink: BufferedSink get() = stream.sink

        override fun close() {
            stream.close()
        }
    }
}
