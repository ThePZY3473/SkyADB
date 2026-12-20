package com.CutePZY.SkyADB.download

import android.content.Context
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.operationCatching
import com.CutePZY.SkyADB.validation.DownloadInputValidator
import com.CutePZY.SkyADB.validation.FileNamePolicy
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

class NetworkDownloadManager(
    private val context: Context? = null,
    /** 持久下载目录（AI 助手下载用）；为空时使用应用缓存目录并自动清理旧任务。 */
    private val persistentDirectory: File? = null,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
) {
    private val activeCall = AtomicReference<Call?>(null)

    fun validateUrl(url: String): Boolean {
        return DownloadInputValidator.isHttpUrl(url)
    }

    fun cancelCurrentDownload() {
        activeCall.getAndSet(null)?.cancel()
    }

    /** 返回该 URL 已有的非空断点续传文件（.part），没有可续传内容时返回 null。 */
    fun partialDownloadFile(url: String, preferredFileName: String? = null): File? {
        val partFile = File(downloadDir(), "${baseFileName(url, preferredFileName)}.part")
        return partFile.takeIf { it.isFile() && it.length() > 0L }
    }

    fun deletePartialDownload(url: String, preferredFileName: String? = null) {
        val partFile = File(downloadDir(), "${baseFileName(url, preferredFileName)}.part")
        runCatching { partFile.delete() }
    }

    suspend fun download(
        url: String,
        preferredFileName: String? = null,
        resume: Boolean = false,
        onProgress: (DownloadTask) -> Unit,
    ): DownloadResult =
        withContext(Dispatchers.IO) {
            if (!validateUrl(url)) {
                return@withContext DownloadResult.Failure(
                    message = appString(R.string.download_invalid_url),
                    suggestion = appString(R.string.download_invalid_url_suggestion),
                )
            }

            val requestBuilder = Request.Builder().url(url)
            val downloadDir = downloadDir()
            if (persistentDirectory == null) cleanupDownloadDir(downloadDir)
            val baseName = baseFileName(url, preferredFileName)
            val partFile = File(downloadDir, "$baseName.part")
            val existingBytes = if (resume) partFile.length().takeIf { it > 0L } else null
            if (existingBytes != null) {
                requestBuilder.header("Range", "bytes=$existingBytes-")
            }
            val call: Call = client.newCall(requestBuilder.get().build())
            check(activeCall.compareAndSet(null, call)) { "A download is already running" }
            val cancellationWatcher =
                CoroutineScope(currentCoroutineContext() + Dispatchers.Default).launch(
                    start = CoroutineStart.UNDISPATCHED
                ) {
                    try {
                        awaitCancellation()
                    } finally {
                        call.cancel()
                    }
                }
            try {
                operationCatching {
                    call.awaitResponse().use { response ->
                        if (!response.isSuccessful) {
                            return@withContext DownloadResult.Failure(
                                message = appString(R.string.download_failed),
                                suggestion = appString(
                                    R.string.download_failed_server_code_suggestion,
                                    response.code,
                                ),
                            )
                        }

                        val append = existingBytes != null && response.code == 206
                        if (existingBytes != null && !append) {
                            // 服务端不支持 Range，从头下载。
                            partFile.delete()
                        }

                        val fileName = FileNamePolicy.sanitize(
                            preferredFileName?.takeIf { it.isNotBlank() }
                                ?: response.header("Content-Disposition")
                                    ?.let(::fileNameFromContentDisposition)
                                ?: fileNameFromUrl(url)
                                ?: "download-${System.currentTimeMillis()}"
                        )
                        val taskDir = File(downloadDir, java.util.UUID.randomUUID().toString()).apply {
                            mkdirs()
                        }
                        val targetFile = File(taskDir, fileName)
                        targetFile.parentFile?.mkdirs()
                        partFile.parentFile?.mkdirs()

                        val body = response.body
                        val startBytes = if (append) existingBytes ?: 0L else 0L
                        val totalBytes = body.contentLength()
                            .takeIf { it > 0L }
                            ?.let { it + startBytes } ?: -1L
                        var downloadedBytes = startBytes
                        var lastProgressAt = 0L

                        try {
                            body.byteStream().use { input ->
                                FileOutputStream(partFile, append).use { output ->
                                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                    while (true) {
                                        ensureActive()
                                        if (call.isCanceled()) {
                                            // 保留 .part 文件，稍后可继续断点续传。
                                            return@withContext DownloadResult.Canceled
                                        }
                                        val read = input.read(buffer)
                                        if (read == -1) break
                                        output.write(buffer, 0, read)
                                        downloadedBytes += read

                                        val progress = if (totalBytes > 0L) {
                                            (downloadedBytes.toFloat() / totalBytes)
                                                .coerceIn(0f, 1f)
                                        } else {
                                            0f
                                        }
                                        val now = System.currentTimeMillis()
                                        if (now - lastProgressAt >= ProgressUpdateIntervalMillis) {
                                            lastProgressAt = now
                                            onProgress(
                                                DownloadTask(
                                                    url = url,
                                                    fileName = fileName,
                                                    targetPath = "",
                                                    localPath = partFile.absolutePath,
                                                    progress = progress,
                                                    state = DownloadState.Downloading,
                                                    message = if (totalBytes > 0L) {
                                                        appString(
                                                            R.string.download_progress_percent,
                                                            (progress * 100).toInt(),
                                                        )
                                                    } else {
                                                        appString(
                                                            R.string.download_progress_bytes,
                                                            formatBytes(downloadedBytes),
                                                        )
                                                    },
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        } catch (error: Throwable) {
                            // 保留已下载的 .part 文件以支持续传。
                            throw error
                        }

                        if (!partFile.renameTo(targetFile)) {
                            partFile.copyTo(targetFile, overwrite = true)
                            partFile.delete()
                        }
                        onProgress(
                            DownloadTask(
                                url = url,
                                fileName = fileName,
                                targetPath = "",
                                localPath = targetFile.absolutePath,
                                progress = 1f,
                                state = DownloadState.Downloading,
                                message = appString(R.string.download_complete),
                            ),
                        )

                        DownloadResult.Success(
                            fileName = fileName,
                            localPath = targetFile.absolutePath,
                        )
                    }
                }
                    .getOrElse { error ->
                        if (error is CancellationException) throw error
                        currentCoroutineContext().ensureActive()
                        if (call.isCanceled()) return@withContext DownloadResult.Canceled
                        DownloadResult.Failure(
                            message = appString(R.string.download_failed),
                            suggestion = appString(R.string.download_failed_generic_suggestion),
                            cause = error,
                        )
                    }
            } finally {
                activeCall.compareAndSet(call, null)
                cancellationWatcher.cancel()
                call.cancel()
            }
        }

    private suspend fun Call.awaitResponse(): Response =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { cancel() }
            enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        continuation.resume(response) { _, value, _ -> value.close() }
                    }
                },
            )
        }

    private fun baseFileName(url: String, preferredFileName: String?): String {
        return FileNamePolicy.sanitize(
            preferredFileName?.takeIf { it.isNotBlank() } ?: fileNameFromUrl(url) ?: "download",
        )
    }

    private fun downloadDir(): File {
        persistentDirectory?.let { return it.also(File::mkdirs) }
        val baseDir = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        return File(baseDir, "downloads")
    }

    private fun fileNameFromUrl(url: String): String? {
        return url.substringBefore("?")
            .substringAfterLast('/')
            .takeIf { it.isNotBlank() }
            ?.let { URLDecoder.decode(it, Charsets.UTF_8.name()) }
    }

    private fun fileNameFromContentDisposition(value: String): String? {
        return value
            .split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("filename=", ignoreCase = true) }
            ?.substringAfter("=")
            ?.trim('"')
            ?.takeIf { it.isNotBlank() }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    private fun cleanupDownloadDir(directory: File) {
        directory.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MaxCachedDownloads)
            ?.forEach { file -> runCatching { file.deleteRecursively() } }
    }

    private companion object {
        const val ProgressUpdateIntervalMillis = 150L
        const val MaxCachedDownloads = 3
    }
}
