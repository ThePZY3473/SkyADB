package com.CutePZY.SkyADB.ui.device

import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class FastbootPanel { Flash, Boot, Archive, Slot }
internal data class ArchiveEntry(val name: String, val size: Long)
internal data class FastbootActionsState(
    val panel: FastbootPanel? = null,
    val session: String? = null,
    val image: Uri? = null,
    val name: String = "",
    val size: Long = -1,
    val partition: String = "",
    val slot: String = "",
    val entries: List<ArchiveEntry> = emptyList(),
    val busy: Boolean = false,
    val progress: Float? = null,
    val bytesPerSecond: Long = 0,
    val status: String = "",
    val failed: Boolean = false,
    val completed: Boolean = false,
)

internal class FastbootActionsViewModel : ViewModel() {
    private val state = MutableStateFlow(FastbootActionsState())
    val uiState = state.asStateFlow()
    private var job: Job? = null
    private var archive: File? = null
    private var extracted: File? = null
    private val results = mutableMapOf<Pair<FastbootPanel, String>, Pair<String, Boolean>>()

    fun open(panel: FastbootPanel) {
        if (state.value.busy) return
        clearFiles()
        val session = AppServices.fastbootOtgManager.currentSessionId()
        val previous = session?.let { results[panel to it] }
        state.value = FastbootActionsState(panel = panel, session = session, status = previous?.first.orEmpty(), failed = previous?.second ?: false)
    }
    fun close() {
        if (state.value.busy) return
        clearFiles()
        state.value = FastbootActionsState()
    }
    fun partition(value: String) { state.update { it.copy(partition = value, status = "", failed = false, completed = false) } }
    fun slot(value: String) { state.update { it.copy(slot = value, status = "", failed = false, completed = false) } }
    fun cancel() { job?.cancel() }

    fun select(uri: Uri?) {
        if (uri == null || state.value.busy) return
        val panel = state.value.panel
        job = viewModelScope.launch {
            state.update { it.copy(busy = true, progress = null, status = "", failed = false, completed = false, image = null, name = "", entries = emptyList()) }
            var pendingArchive: File? = null
            try {
                val (name, size) = withContext(Dispatchers.IO) {
                    val name = runCatching { AppServices.localFileManager.displayName(uri) }.getOrElse { uri.lastPathSegment.orEmpty() }
                    val size = runCatching {
                        AppServices.context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
                        } ?: -1L
                    }.getOrDefault(-1L)
                    name to size
                }
                if (panel == FastbootPanel.Archive) {
                    val temp = withContext(Dispatchers.IO) {
                        File.createTempFile("fastboot-zip-", ".zip", AppServices.context.cacheDir).also { pendingArchive = it }
                    }
                    archive?.delete(); archive = null
                    val entries = withContext(Dispatchers.IO) {
                        requireNotNull(AppServices.context.contentResolver.openInputStream(uri)).use { input ->
                            temp.outputStream().use { output -> copyFirmwareData(input, output) }
                        }
                        ZipFile(temp).use { zip -> zip.entries().asSequence().filterNot { it.isDirectory }.map { ArchiveEntry(it.name, it.size) }.toList() }
                    }
                    archive = temp
                    pendingArchive = null
                    state.update { it.copy(name = name, size = size, entries = entries, busy = false) }
                } else {
                    extracted?.delete(); extracted = null
                    state.update { it.copy(image = uri, name = name, size = size, busy = false) }
                }
            } catch (e: CancellationException) { state.update { it.copy(busy = false, status = appString(R.string.fb_action_cancelled)) }; throw e }
            catch (e: Exception) { state.update { it.copy(busy = false, status = appString(R.string.fb_read_file_failed), failed = true) } }
            finally { pendingArchive?.delete() }
        }
    }

    fun selectEntry(entry: ArchiveEntry, panel: FastbootPanel) {
        val source = archive ?: return
        if (state.value.busy) return
        job = viewModelScope.launch {
            state.update { it.copy(busy = true, status = "", failed = false) }
            var temp: File? = null
            try {
                val image = withContext(Dispatchers.IO) {
                    File.createTempFile("fastboot-image-", ".img", AppServices.context.cacheDir).also { temp = it }
                }
                withContext(Dispatchers.IO) {
                    ZipFile(source).use { zip ->
                        val item = requireNotNull(zip.getEntry(entry.name))
                        zip.getInputStream(item).use { input -> image.outputStream().use { output -> copyFirmwareData(input, output) } }
                    }
                }
                extracted?.delete(); extracted = image
                state.update { it.copy(panel = panel, image = Uri.fromFile(image), name = entry.name.substringAfterLast('/'), size = image.length(), busy = false, entries = emptyList()) }
                archive?.delete(); archive = null
            } catch (e: CancellationException) { temp?.delete(); state.update { it.copy(busy = false, status = appString(R.string.fb_action_cancelled)) }; throw e }
            catch (e: Exception) { temp?.delete(); state.update { it.copy(busy = false, status = appString(R.string.fb_read_file_failed), failed = true) } }
        }
    }

    fun exportEntry(entry: ArchiveEntry, destination: Uri?) {
        val source = archive ?: return
        if (destination == null || state.value.busy) return
        job = viewModelScope.launch {
            state.update { it.copy(busy = true, status = "", failed = false) }
            try {
                withContext(Dispatchers.IO) {
                    ZipFile(source).use { zip ->
                        val item = requireNotNull(zip.getEntry(entry.name))
                        zip.getInputStream(item).use { input ->
                            requireNotNull(AppServices.context.contentResolver.openOutputStream(destination, "wt")).use { output -> copyFirmwareData(input, output) }
                        }
                    }
                }
                state.update { it.copy(busy = false, status = appString(R.string.fb_exported)) }
            } catch (e: CancellationException) { state.update { it.copy(busy = false, status = appString(R.string.fb_export_incomplete), failed = true) }; throw e }
            catch (e: Exception) { state.update { it.copy(busy = false, status = appString(R.string.fb_export_incomplete), failed = true) } }
        }
    }

    fun start() {
        val snapshot = state.value
        val session = snapshot.session ?: run {
            state.update { it.copy(status = appString(R.string.fastboot_not_connected), failed = true) }
            return
        }
        if (snapshot.busy || snapshot.image == null) return
        val target = if (snapshot.panel == FastbootPanel.Flash) fastbootPartitionTarget(snapshot.partition, snapshot.slot) ?: return else ""
        job = viewModelScope.launch {
            state.update { it.copy(busy = true, progress = null, status = "", failed = false, completed = false) }
            try {
                var last = 0L
                val started = SystemClock.elapsedRealtime()
                val result = flashSelectedImage(
                    action = if (snapshot.panel == FastbootPanel.Flash) "flash" else "boot",
                    partition = target,
                    uri = snapshot.image,
                    session = session,
                ) { current, total ->
                    val now = SystemClock.elapsedRealtime()
                    if (now - last >= 200 || current == total) {
                        last = now
                        state.update { it.copy(progress = if (total > 0) current.toFloat() / total else null, bytesPerSecond = current * 1000 / (now - started).coerceAtLeast(1)) }
                    }
                }
                results[requireNotNull(snapshot.panel) to session] = result to false
                state.update { it.copy(busy = false, progress = null, status = result, completed = true) }
            } catch (e: CancellationException) {
                val message = appString(if (snapshot.panel == FastbootPanel.Flash) R.string.fb_cancelled_partial else R.string.fb_action_cancelled)
                results[requireNotNull(snapshot.panel) to session] = message to true
                state.update { it.copy(busy = false, progress = null, status = message, failed = true) }
                throw e
            }
            catch (e: FastbootActionException) {
                val message = e.message.orEmpty()
                results[requireNotNull(snapshot.panel) to session] = message to true
                state.update { it.copy(busy = false, progress = null, status = message, failed = true) }
            }
            catch (e: Exception) {
                val message = appString(R.string.fb_action_failed)
                results[requireNotNull(snapshot.panel) to session] = message to true
                state.update { it.copy(busy = false, progress = null, status = message, failed = true) }
            }
        }
    }

    fun switchSlot(slot: String) {
        val session = state.value.session ?: run {
            state.update { it.copy(status = appString(R.string.fastboot_not_connected), failed = true) }
            return
        }
        if (state.value.busy) return
        job = viewModelScope.launch {
            state.update { it.copy(busy = true, status = "", failed = false) }
            try {
                when (val result = AppServices.adbRepository.fastbootCommand("set_active:$slot", session)) {
                    is AdbOperationResult.Success -> { results[FastbootPanel.Slot to session] = result.data to false; state.update { it.copy(busy = false, status = result.data, completed = true) } }
                    is AdbOperationResult.Failure -> {
                        val message = listOfNotNull(
                            result.output?.takeIf { it.isNotBlank() },
                            result.message,
                            result.suggestion.takeIf { it.isNotBlank() },
                        ).joinToString("\n")
                        results[FastbootPanel.Slot to session] = message to true
                        state.update { it.copy(busy = false, status = message, failed = true) }
                    }
                }
            } catch (e: CancellationException) { state.update { it.copy(busy = false, status = appString(R.string.fb_action_cancelled)) }; throw e }
            catch (e: Exception) { state.update { it.copy(busy = false, status = appString(R.string.fb_action_failed), failed = true) } }
        }
    }
    private fun clearFiles() { archive?.delete(); archive = null; extracted?.delete(); extracted = null }
    override fun onCleared() { job?.cancel(); clearFiles() }
}

/** 携带已本地化提示文案的操作失败，避免把底层英文异常直接显示给中文界面。 */
private class FastbootActionException(message: String) : Exception(message)

internal fun fastbootPartitionTarget(partition: String, slot: String): String? {
    if (!partition.matches(Regex("[A-Za-z0-9_.-]+")) || slot !in setOf("", "a", "b")) return null
    if (slot.isNotEmpty() && Regex("_[ab]$").containsMatchIn(partition)) return null
    return partition + if (slot.isEmpty()) "" else "_$slot"
}

/** 导出 ZIP 条目时只保留安全的文件名，避免路径分隔符或保留名进入存储访问框架。 */
internal fun sanitizeArchiveFileName(entryName: String): String {
    val base = entryName.substringAfterLast('/').substringAfterLast('\\')
    val cleaned = base.replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_").trim().trimEnd('.')
    return cleaned.takeIf { it.isNotEmpty() && it != "." && it != ".." } ?: "firmware.img"
}

/** 从存储访问框架选中的镜像 URI 读取数据并刷写或临时启动。 */
private suspend fun flashSelectedImage(
    action: String,
    partition: String,
    uri: Uri,
    session: String,
    onProgress: (Long, Long) -> Unit,
): String = withContext(Dispatchers.IO) {
    if (action !in setOf("flash", "boot")) throw FastbootActionException(appString(R.string.fb_action_failed))
    if (action == "flash" && !partition.matches(Regex("[A-Za-z0-9_.-]+"))) {
        throw FastbootActionException(appString(R.string.fb_action_failed))
    }
    val descriptor = AppServices.context.contentResolver.openFileDescriptor(uri, "r")
        ?: throw FastbootActionException(appString(R.string.fb_open_image_failed))
    val declaredSize = descriptor.statSize
    ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { stream ->
        val seekable = runCatching { stream.channel.position(); true }.getOrDefault(false)
        if (declaredSize > 0 && seekable) {
            runSelectedImage(action, partition, stream, declaredSize, session, onProgress)
        } else {
            // 部分文档提供方返回管道或未知长度，先复制到可随机读取的临时文件。
            val temp = File.createTempFile("fastboot-image-", ".tmp", AppServices.context.cacheDir)
            try {
                temp.outputStream().use { output -> copyFirmwareData(stream, output) }
                FileInputStream(temp).use { input ->
                    runSelectedImage(action, partition, input, temp.length(), session, onProgress)
                }
            } finally {
                temp.delete()
            }
        }
    }
}

private suspend fun runSelectedImage(
    action: String,
    partition: String,
    stream: FileInputStream,
    size: Long,
    session: String,
    onProgress: (Long, Long) -> Unit,
): String {
    if (size <= 0) throw FastbootActionException(appString(R.string.fb_image_empty))
    return requireFastbootSuccess(
        AppServices.adbRepository.fastbootImage(action, partition, stream, size, null, session, onProgress),
    )
}

private fun requireFastbootSuccess(result: AdbOperationResult<String>): String = when (result) {
    is AdbOperationResult.Success -> result.data
    is AdbOperationResult.Failure -> throw FastbootActionException(
        listOfNotNull(
            result.output?.takeLast(350)?.takeIf { it.isNotBlank() },
            "${result.message}: ${result.suggestion}",
        ).joinToString("\n"),
    )
}

private suspend fun copyFirmwareData(input: InputStream, output: OutputStream) {
    val buffer = ByteArray(1024 * 1024)
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = input.read(buffer)
        if (count < 0) return
        output.write(buffer, 0, count)
    }
}
