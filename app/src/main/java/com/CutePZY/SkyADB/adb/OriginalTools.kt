package com.CutePZY.SkyADB.adb

import android.content.Context
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.i18n.appString
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** 外部命令执行结果（合并编码后的标准输出与标准错误）。 */
internal data class ProcessOutput(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean = false,
) {
    val combined: String
        get() = listOf(stdout.trim(), stderr.trim()).filter { it.isNotEmpty() }.joinToString("\n")
}

/**
 * 内置原版 adb / fastboot 的定位与执行工具。
 *
 * 二进制以 `libskyadb_*.so` 的形式随 APK 的 nativeLibraryDir 安装，
 * 运行时直接从只读的 nativeLibraryDir 执行，避免 Android 10+ 对可写目录的执行限制。
 */
internal object OriginalTools {
    fun adbExecutable(context: Context): File? = nativeExecutable(context, "libskyadb_adb.so")

    fun fastbootExecutable(context: Context): File? = nativeExecutable(context, "libskyadb_fastboot.so")

    private fun nativeExecutable(context: Context, name: String): File? =
        File(context.applicationInfo.nativeLibraryDir, name).takeIf { it.isFile }

    /** 当前安装包是否打包了适配本机 ABI 的外部二进制。 */
    fun isAvailable(context: Context): Boolean = adbExecutable(context) != null && fastbootExecutable(context) != null

    fun homeDir(context: Context): File =
        File(context.filesDir, "original-adb/home").apply { mkdirs() }

    fun tmpDir(context: Context): File =
        File(context.cacheDir, "original-adb-tmp").apply { mkdirs() }

    /** adb 服务端使用独立 HOME 与 TMPDIR，避免读取或干扰系统/其它应用的 adb 状态。 */
    fun environment(context: Context, serverPort: Int): Map<String, String> {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val base = mapOf(
            "HOME" to homeDir(context).absolutePath,
            "TMPDIR" to tmpDir(context).absolutePath,
            "ANDROID_ADB_SERVER_PORT" to serverPort.toString(),
            "ANDROID_USER_HOME" to File(homeDir(context), ".android").absolutePath,
            "LD_LIBRARY_PATH" to (System.getenv("LD_LIBRARY_PATH")?.takeIf { it.isNotBlank() }?.let { "$nativeDir:$it" } ?: nativeDir),
        )
        // USB 模式激活时让 adb/fastboot 及其 server 加载 fd 转发 shim。
        return if (UsbFdBroker.isRunning() && UsbFdBroker.isShimAvailable(context)) {
            base + UsbFdBroker.shimEnv(context) + ("LD_LIBRARY_PATH" to nativeDir)
        } else {
            base
        }
    }

    suspend fun runAdb(
        context: Context,
        serverPort: Int,
        args: List<String>,
        timeoutMillis: Long? = 30_000,
        extraEnv: Map<String, String> = emptyMap(),
    ): ProcessOutput {
        val executable = adbExecutable(context)
            ?: return ProcessOutput(127, "", appString(R.string.adb_external_tools_missing))
        return runProcess(executable, args, environment(context, serverPort) + extraEnv, timeoutMillis)
    }

    suspend fun runFastboot(
        context: Context,
        serverPort: Int,
        args: List<String>,
        timeoutMillis: Long? = 120_000,
        extraEnv: Map<String, String> = emptyMap(),
    ): ProcessOutput {
        val executable = fastbootExecutable(context)
            ?: return ProcessOutput(127, "", appString(R.string.adb_external_tools_missing))
        return runProcess(executable, args, environment(context, serverPort) + extraEnv, timeoutMillis)
    }

    private suspend fun runProcess(
        executable: File,
        args: List<String>,
        env: Map<String, String>,
        timeoutMillis: Long?,
    ): ProcessOutput = runInterruptible(Dispatchers.IO) {
        val builder = ProcessBuilder(listOf(executable.absolutePath) + args)
        builder.environment().apply {
            putAll(env)
        }
        builder.redirectErrorStream(false)
        val process = try {
            builder.start()
        } catch (error: Exception) {
            return@runInterruptible ProcessOutput(126, "", error.message.orEmpty())
        }
        val stdout = StringBuilder()
        val stderr = StringBuilder()
        val outThread = Thread {
            runCatching {
                process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        synchronized(stdout) { stdout.append(buffer, 0, count) }
                    }
                }
            }
        }.apply { isDaemon = true; start() }
        val errThread = Thread {
            runCatching {
                process.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        synchronized(stderr) { stderr.append(buffer, 0, count) }
                    }
                }
            }
        }.apply { isDaemon = true; start() }
        try {
            val finished = if (timeoutMillis == null) {
                process.waitFor()
                true
            } else {
                process.waitFor(timeoutMillis.coerceAtLeast(1), TimeUnit.MILLISECONDS)
            }
            if (!finished) {
                process.destroy()
                runCatching { process.waitFor(500, TimeUnit.MILLISECONDS) }
                outThread.join(300)
                errThread.join(300)
                ProcessOutput(-1, synchronized(stdout) { stdout.toString() }, synchronized(stderr) { stderr.toString() }, timedOut = true)
            } else {
                outThread.join(1000)
                errThread.join(1000)
                ProcessOutput(process.exitValue(), synchronized(stdout) { stdout.toString() }, synchronized(stderr) { stderr.toString() })
            }
        } finally {
            if (process.isAlive) process.destroy()
        }
    }
}
