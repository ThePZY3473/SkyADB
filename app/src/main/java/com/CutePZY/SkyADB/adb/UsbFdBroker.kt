package com.CutePZY.SkyADB.adb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.net.LocalServerSocket
import android.net.LocalSocket
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import java.io.File
import java.io.FileDescriptor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * 把应用通过 UsbManager 获得的 USB 设备 fd 通过 Unix 域套接字交给外部 adb/fastboot。
 *
 * 原理参考 Termux API（termux-usb）：应用拥有 USB 权限并打开 UsbDeviceConnection，
 * 子进程中的 LD_PRELOAD shim（libskyadb_usb_shim.so）在启动时连接本 broker，通过
 * SCM_RIGHTS 接收该 fd 的副本并写入 TERMUX_USB_FD，供 Termux android-tools 内置的
 * libusb 包装逻辑直接使用，从而在非 root 设备上使用外部 adb/fastboot。
 */
internal object UsbFdBroker {
    private const val ShimLibraryName = "libskyadb_usb_shim.so"

    @Volatile private var server: LocalServerSocket? = null
    @Volatile private var connection: UsbDeviceConnection? = null
    @Volatile private var socketFile: File? = null
    private val running = AtomicBoolean(false)
    private var acceptThread: Thread? = null

    fun isShimAvailable(context: Context): Boolean =
        File(context.applicationInfo.nativeLibraryDir, ShimLibraryName).isFile

    fun isRunning(): Boolean = running.get() && server != null

    fun socketPath(context: Context): File = File(context.filesDir, "original-adb/usb-fd.sock")

    fun shimEnv(context: Context): Map<String, String> {
        val shim = File(context.applicationInfo.nativeLibraryDir, ShimLibraryName)
        val current = System.getenv("LD_PRELOAD").orEmpty()
        val preload = if (current.isBlank()) shim.absolutePath else "${shim.absolutePath}:$current"
        return mapOf(
            "LD_PRELOAD" to preload,
            "SKYADB_USB_FD_SOCKET" to socketPath(context).absolutePath,
        )
    }

    fun start(context: Context, usbManager: UsbManager, device: UsbDevice): AdbOperationResult<Unit> {
        stop()
        val opened = try {
            usbManager.openDevice(device)
        } catch (_: Exception) {
            null
        } ?: return AdbOperationResult.Failure(
            message = appString(R.string.usb_cannot_open_device),
            suggestion = appString(R.string.usb_replug_allow_access_suggestion),
        )
        val path = socketPath(context).apply {
            parentFile?.mkdirs()
            delete()
        }
        val localServer = try {
            // LocalServerSocket(String) 使用抽象命名空间的 Unix 域套接字；
            // 以 "@" 开头明确指定抽象名称，C shim 会去掉 "@" 后按抽象命名空间连接。
            LocalServerSocket("@${path.absolutePath}")
        } catch (error: Exception) {
            opened.close()
            return AdbOperationResult.Failure(
                message = appString(R.string.usb_cannot_open_device),
                suggestion = error.message ?: appString(R.string.usb_replug_allow_access_suggestion),
                cause = error,
            )
        }
        connection = opened
        server = localServer
        socketFile = path
        running.set(true)
        val worker = thread(name = "skyadb-usb-fd-broker", isDaemon = true) {
            while (running.get()) {
                val client: LocalSocket = try {
                    localServer.accept()
                } catch (_: Exception) {
                    break
                }
                sendFd(client, opened)
            }
        }
        acceptThread = worker
        return AdbOperationResult.Success(Unit)
    }

    private fun sendFd(client: LocalSocket, connection: UsbDeviceConnection) {
        try {
            // LocalSocket#setFileDescriptorsForSend 是 Android 框架隐藏 API，
            // 发送端在 close/flush 时通过 SCM_RIGHTS 把 fd 传给对端。
            // UsbDeviceConnection#getFileDescriptor 返回原始 int fd，需包装成 FileDescriptor。
            val rawFd = connection.fileDescriptor
            if (rawFd < 0) return
            val descriptor = FileDescriptor()
            val fdField = FileDescriptor::class.java.getDeclaredField("descriptor").apply { isAccessible = true }
            fdField.setInt(descriptor, rawFd)
            val method = LocalSocket::class.java.getMethod(
                "setFileDescriptorsForSend",
                Array<FileDescriptor>::class.java,
            )
            method.invoke(client, arrayOf(descriptor))
            client.outputStream.write(1)
            client.outputStream.flush()
        } catch (_: Throwable) {
            // 单个客户端传递失败不影响后续 adb client 进程重试。
        } finally {
            runCatching { client.close() }
        }
    }

    fun stop() {
        running.set(false)
        runCatching { server?.close() }
        server = null
        runCatching { acceptThread?.interrupt() }
        acceptThread = null
        runCatching { connection?.close() }
        connection = null
        runCatching { socketFile?.delete() }
        socketFile = null
    }
}
