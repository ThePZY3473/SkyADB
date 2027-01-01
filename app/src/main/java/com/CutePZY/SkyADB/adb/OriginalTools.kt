package com.CutePZY.SkyADB.adb

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.i18n.appString
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * 等待子进程结束，兼容 Android 7（API 24/25）。
 *
 * 带超时的 `Process.waitFor(long, TimeUnit)` 从 Android 8.0（API 26）才提供，
 * 在 Android 7 上直接调用会抛 `NoSuchMethodError` 导致崩溃；
 * 旧系统改为轮询 `exitValue()` 实现超时等待。
 */
internal fun Process.waitForCompat(timeoutMillis: Long, timeUnit: TimeUnit): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        return waitForApi26(timeoutMillis, timeUnit)
    }
    val deadline = System.nanoTime() + timeUnit.toNanos(timeoutMillis.coerceAtLeast(0L))
    while (true) {
        if (!isAliveCompat()) return true
        if (System.nanoTime() - deadline >= 0L) return false
        try {
            Thread.sleep(25L)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return !isAliveCompat()
        }
    }
}

/** 判断子进程是否仍在运行，兼容 Android 7（API 24/25，没有 `Process.isAlive()`）。 */
internal fun Process.isAliveCompat(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        return isAliveApi26()
    }
    return try {
        exitValue()
        false
    } catch (_: IllegalThreadStateException) {
        true
    }
}

/** 强制结束子进程，兼容 Android 7（API 24/25）；旧系统没有 `destroyForcibly()`，退回 `destroy()`。 */
internal fun Process.destroyForciblyCompat() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        destroyForciblyApi26()
    } else {
        destroy()
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private fun Process.waitForApi26(timeoutMillis: Long, timeUnit: TimeUnit): Boolean =
    waitFor(timeoutMillis.coerceAtLeast(0L), timeUnit)

@RequiresApi(Build.VERSION_CODES.O)
private fun Process.isAliveApi26(): Boolean = isAlive

@RequiresApi(Build.VERSION_CODES.O)
private fun Process.destroyForciblyApi26() {
    destroyForcibly()
}

/** 外部命令执行结果（合并编码后的标准输出与标准错误）。 */
internal data class ProcessOutput(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean = false,
    /** 输出超过上限时被截断。 */
    val truncated: Boolean = false,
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
    private const val DefaultMaxOutputChars = 1_000_000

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

    /**
     * 原版 ADB Shell 直调的工作目录。
     *
     * 相对路径（如 `adb pull /sdcard/a.txt a.txt` 的本地目标）落在此应用私有可写目录，
     * 既避免工作目录落到只读根目录，也避免依赖共享存储权限；设备路径仍应使用绝对路径。
     */
    fun shellWorkDir(context: Context): File =
        File(context.filesDir, "original-adb/shell").apply { mkdirs() }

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

    /**
     * 流式执行内置 adb：读取线程增量回调 stdout/stderr 文本，同时保留完整输出用于结果解析。
     *
     * 取消协程时会终止子进程（先 destroy，等待超时后 destroyForcibly）；
     * 超过 [timeoutMillis] 同样终止进程并返回 `timedOut = true`。
     */
    suspend fun streamAdb(
        context: Context,
        serverPort: Int,
        args: List<String>,
        workingDir: File? = null,
        timeoutMillis: Long? = null,
        maxOutputBytes: Int = DefaultMaxOutputChars,
        onOutput: ((String) -> Unit)? = null,
        extraEnv: Map<String, String> = emptyMap(),
    ): ProcessOutput {
        val executable = adbExecutable(context)
            ?: return ProcessOutput(127, "", appString(R.string.adb_external_tools_missing))
        return streamProcess(
            executable = executable,
            args = args,
            env = environment(context, serverPort) + extraEnv,
            workingDir = workingDir,
            timeoutMillis = timeoutMillis,
            maxOutputBytes = maxOutputBytes,
            onOutput = onOutput,
        )
    }

    /**
     * 流式执行内置 adb 并把 stdout 原样写入 [outputFile]，用于二进制文件拉取。
     *
     * 与 [streamAdb] 不同，stdout 不做文本解码与长度截断，而是按字节写入文件并通过
     * [onBytes] 回报累计字节数；stderr 仍按文本收集用于错误提示。
     */
    suspend fun streamAdbToFile(
        context: Context,
        serverPort: Int,
        args: List<String>,
        outputFile: File,
        timeoutMillis: Long? = null,
        onBytes: ((transferred: Long) -> Unit)? = null,
    ): ProcessOutput = withContext(Dispatchers.IO) {
        val executable = adbExecutable(context)
            ?: return@withContext ProcessOutput(127, "", appString(R.string.adb_external_tools_missing))
        outputFile.parentFile?.mkdirs()
        val builder = ProcessBuilder(listOf(executable.absolutePath) + args)
        builder.environment().apply { putAll(environment(context, serverPort)) }
        builder.redirectErrorStream(false)
        val process = try {
            builder.start()
        } catch (error: Exception) {
            return@withContext ProcessOutput(126, "", error.message.orEmpty())
        }
        val stderr = StringBuilder()
        val lock = Any()
        val transferred = AtomicLong(0L)
        var copyError: Throwable? = null
        val errThread = Thread {
            runCatching {
                process.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        synchronized(lock) {
                            val room = (DefaultMaxOutputChars - stderr.length).coerceAtLeast(0)
                            if (room > 0) stderr.append(buffer, 0, minOf(room, count))
                        }
                    }
                }
            }
        }.apply {
            isDaemon = true
            start()
        }
        val outThread = Thread {
            runCatching {
                process.inputStream.use { input ->
                    FileOutputStream(outputFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var lastNotifyAt = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            val done = transferred.addAndGet(count.toLong())
                            val now = System.currentTimeMillis()
                            if (onBytes != null && now - lastNotifyAt >= 150L) {
                                lastNotifyAt = now
                                runCatching { onBytes.invoke(done) }
                            }
                        }
                        output.flush()
                        onBytes?.let { callback -> runCatching { callback.invoke(transferred.get()) } }
                    }
                }
            }.onFailure { copyError = it }
        }.apply {
            isDaemon = true
            start()
        }
        var timedOut = false
        try {
            val deadlineNanos = timeoutMillis?.let {
                System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(it.coerceAtLeast(1))
            }
            while (true) {
                if (process.waitForCompat(50, TimeUnit.MILLISECONDS)) break
                currentCoroutineContext().ensureActive()
                if (deadlineNanos != null && System.nanoTime() >= deadlineNanos) {
                    timedOut = true
                    destroyProcess(process)
                    break
                }
            }
            outThread.join(5000)
            if (outThread.isAlive) {
                runCatching { process.inputStream.close() }
                outThread.join(500)
            }
            errThread.join(1000)
            val stderrText = synchronized(lock) { stderr.toString() }
            val error = copyError
            if (error != null || outThread.isAlive) {
                val message = listOf(stderrText.trim(), error?.message.orEmpty())
                    .filter { it.isNotEmpty() }
                    .joinToString("\n")
                    .ifBlank { "output stream did not complete" }
                ProcessOutput(1, "", message)
            } else {
                ProcessOutput(
                    exitCode = if (timedOut) -1 else process.exitValue(),
                    stdout = "",
                    stderr = stderrText,
                    timedOut = timedOut,
                )
            }
        } finally {
            if (process.isAliveCompat()) destroyProcess(process)
            runCatching { process.inputStream.close() }
            runCatching { process.errorStream.close() }
        }
    }

    private suspend fun streamProcess(
        executable: File,
        args: List<String>,
        env: Map<String, String>,
        workingDir: File?,
        timeoutMillis: Long?,
        maxOutputBytes: Int,
        onOutput: ((String) -> Unit)?,
    ): ProcessOutput = withContext(Dispatchers.IO) {
        val builder = ProcessBuilder(listOf(executable.absolutePath) + args)
        builder.environment().apply { putAll(env) }
        builder.redirectErrorStream(false)
        if (workingDir != null) {
            workingDir.mkdirs()
            builder.directory(workingDir)
        }
        val process = try {
            builder.start()
        } catch (error: Exception) {
            return@withContext ProcessOutput(126, "", error.message.orEmpty())
        }
        val stdout = StringBuilder()
        val stderr = StringBuilder()
        val lock = Any()
        var truncated = false

        fun startReader(input: InputStream, target: StringBuilder) = Thread {
            runCatching {
                input.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        val chunk = String(buffer, 0, count)
                        synchronized(lock) {
                            val room = (maxOutputBytes - target.length).coerceAtLeast(0)
                            if (room > 0) {
                                target.append(chunk, 0, minOf(room, chunk.length))
                            }
                            if (chunk.length > room) truncated = true
                            runCatching { onOutput?.invoke(chunk) }
                        }
                    }
                }
            }
        }.apply {
            isDaemon = true
            start()
        }

        val outThread = startReader(process.inputStream, stdout)
        val errThread = startReader(process.errorStream, stderr)
        var timedOut = false
        try {
            val deadlineNanos = timeoutMillis?.let {
                System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(it.coerceAtLeast(1))
            }
            while (true) {
                if (process.waitForCompat(50, TimeUnit.MILLISECONDS)) break
                currentCoroutineContext().ensureActive()
                if (deadlineNanos != null && System.nanoTime() >= deadlineNanos) {
                    timedOut = true
                    destroyProcess(process)
                    break
                }
            }
            outThread.join(1000)
            errThread.join(1000)
            synchronized(lock) {
                ProcessOutput(
                    exitCode = if (timedOut) -1 else process.exitValue(),
                    stdout = stdout.toString(),
                    stderr = stderr.toString(),
                    timedOut = timedOut,
                    truncated = truncated,
                )
            }
        } finally {
            if (process.isAliveCompat()) destroyProcess(process)
            runCatching { process.inputStream.close() }
            runCatching { process.errorStream.close() }
        }
    }

    private fun destroyProcess(process: Process) {
        runCatching { process.destroy() }
        runCatching { process.waitForCompat(500, TimeUnit.MILLISECONDS) }
        if (process.isAliveCompat()) {
            runCatching { process.destroyForciblyCompat() }
            runCatching { process.waitForCompat(200, TimeUnit.MILLISECONDS) }
        }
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
                process.waitForCompat(timeoutMillis.coerceAtLeast(1), TimeUnit.MILLISECONDS)
            }
            if (!finished) {
                process.destroy()
                runCatching { process.waitForCompat(500, TimeUnit.MILLISECONDS) }
                outThread.join(300)
                errThread.join(300)
                ProcessOutput(-1, synchronized(stdout) { stdout.toString() }, synchronized(stderr) { stderr.toString() }, timedOut = true)
            } else {
                outThread.join(1000)
                errThread.join(1000)
                ProcessOutput(process.exitValue(), synchronized(stdout) { stdout.toString() }, synchronized(stderr) { stderr.toString() })
            }
        } finally {
            if (process.isAliveCompat()) destroyProcess(process)
        }
    }
}
