package com.CutePZY.SkyADB.adb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.util.Log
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
    private const val Tag = "SkyAdbUsbFd"
    private const val ShimLibraryName = "libskyadb_usb_shim.so"

    @Volatile private var server: LocalServerSocket? = null
    @Volatile private var connection: UsbDeviceConnection? = null
    @Volatile private var socketFile: File? = null
    private val running = AtomicBoolean(false)
    private var acceptThread: Thread? = null

    // JNI 发送 fd 不依赖反射与隐藏 API；加载失败时回退到旧的反射实现。
    private val nativeLoaded: Boolean by lazy {
        runCatching { System.loadLibrary("skyadb_usb_shim") }
            .onFailure { Log.w(Tag, "load usb fd shim for native fd sending failed", it) }
            .isSuccess
    }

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
        } catch (error: Exception) {
            Log.w(Tag, "open usb device failed: ${device.deviceName}", error)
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
            // 使用文件系统命名空间的 Unix 域套接字：套接字文件位于应用私有目录，
            // 由目录权限限制其他应用访问，子进程（同 uid）按路径直接 connect。
            val address = LocalSocketAddress(path.absolutePath, LocalSocketAddress.Namespace.FILESYSTEM)
            LocalServerSocket(address)
        } catch (error: Exception) {
            Log.w(Tag, "create usb fd broker socket failed: ${path.absolutePath}", error)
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
                } catch (error: Exception) {
                    if (running.get()) Log.w(Tag, "accept usb fd client failed", error)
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
            // UsbDeviceConnection#getFileDescriptor 返回原始 int fd。
            val rawFd = connection.fileDescriptor
            if (rawFd < 0) {
                Log.w(Tag, "usb device fd is invalid: $rawFd")
                return
            }
            val sent = sendFdNative(client, rawFd) || sendFdByReflection(client, rawFd)
            if (!sent) {
                Log.w(Tag, "failed to send usb fd to adb/fastboot client")
            }
        } catch (error: Throwable) {
            Log.w(Tag, "send usb fd failed", error)
        } finally {
            runCatching { client.close() }
        }
    }

    private fun sendFdNative(client: LocalSocket, rawFd: Int): Boolean {
        if (!nativeLoaded) return false
        return try {
            // native 实现直接对 LocalSocket 的 fd 调用 sendmsg(SCM_RIGHTS)，
            // 不通过反射调用 setFileDescriptorsForSend 等隐藏 API。
            trySendFdNative(client.fileDescriptor, rawFd)
        } catch (error: Throwable) {
            Log.w(Tag, "native usb fd send failed, falling back to reflection", error)
            false
        }
    }

    private fun sendFdByReflection(client: LocalSocket, rawFd: Int): Boolean {
        return try {
            // 兼容旧实现：LocalSocket#setFileDescriptorsForSend 是 Android 框架隐藏 API，
            // 发送端在 close/flush 时通过 SCM_RIGHTS 把 fd 传给对端。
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
            true
        } catch (error: Throwable) {
            Log.w(Tag, "reflection usb fd send failed", error)
            false
        }
    }

    private external fun trySendFdNative(socketFd: FileDescriptor, usbFd: Int): Boolean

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
