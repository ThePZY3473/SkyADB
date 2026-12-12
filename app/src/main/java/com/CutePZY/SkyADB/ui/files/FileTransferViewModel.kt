package com.CutePZY.SkyADB.ui.files

import android.os.Build
import android.os.Environment
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.adb.adbTransferRunning
import com.CutePZY.SkyADB.files.LocalFileManager
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.model.RemoteFileEntry
import com.CutePZY.SkyADB.repository.AdbRepository
import com.CutePZY.SkyADB.validation.DevicePathValidator
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FilePaneId { Local, Remote }

data class FilePaneState(
    val path: String,
    val entries: List<RemoteFileEntry> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
) {
    val canGoUp: Boolean
        get() {
            val normalized = path.trimEnd('\\', '/')
            return normalized.isNotEmpty() && normalized != "/" && File(normalized).parent != null
        }
}

data class FileTransferUiState(
    val local: FilePaneState = FilePaneState(path = ""),
    val remote: FilePaneState = FilePaneState(path = DefaultRemotePath),
    val activePane: FilePaneId = FilePaneId.Local,
    /** 选择按栏独立保存：两侧路径可能相同（默认都是 /sdcard），共用一份会串选。 */
    val localSelectedPaths: Set<String> = emptySet(),
    val remoteSelectedPaths: Set<String> = emptySet(),
    val jumpDialogVisible: Boolean = false,
    val jumpInput: String = "",
    val jumpError: String? = null,
    val pendingDeletePaths: Set<String> = emptySet(),
    val newFolderDialogVisible: Boolean = false,
    val renameDialogVisible: Boolean = false,
    val renameInput: String = "",
    val renameError: String? = null,
    val operationStatus: OperationStatus = OperationStatus.Idle,
    val transferTotal: Int = 0,
    val needsStoragePermission: Boolean = false,
) {
    fun pane(id: FilePaneId): FilePaneState = if (id == FilePaneId.Local) local else remote

    fun selectedPaths(pane: FilePaneId): Set<String> =
        if (pane == FilePaneId.Local) localSelectedPaths else remoteSelectedPaths

    val activeSelectedPaths: Set<String> get() = selectedPaths(activePane)

    val active: FilePaneState get() = pane(activePane)

    val selectedEntries: List<RemoteFileEntry>
        get() = active.entries.filter { it.path in activeSelectedPaths }

    val pendingDeleteLabel: String?
        get() {
            if (pendingDeletePaths.isEmpty()) return null
            if (pendingDeletePaths.size == 1) {
                return active.entries.firstOrNull { it.path in pendingDeletePaths }?.name
                    ?: pendingDeletePaths.first().substringAfterLast('/').substringAfterLast('\\')
            }
            return appString(R.string.files_items_count, pendingDeletePaths.size)
        }
}

private const val StorageRoot = "/sdcard"
private const val DefaultRemotePath = StorageRoot

class FileTransferViewModel(
    private val fileManager: LocalFileManager = AppServices.localFileManager,
    private val adbRepository: AdbRepository = AppServices.adbRepository,
) : ViewModel() {
    private val state = MutableStateFlow(
        FileTransferUiState(
            local = FilePaneState(path = fileManager.defaultBrowsePath()),
            needsStoragePermission = !hasAllFilesAccess(),
        ),
    )
    val uiState: StateFlow<FileTransferUiState> = state.asStateFlow()

    private var localLoadJob: Job? = null
    private var remoteLoadJob: Job? = null
    private var transferJob: Job? = null
    private var statusClearJob: Job? = null
    private var lastProgressEmitMs: Long = 0L

    /** 上一次选择动作是否由横向滑动触发，以及滑动锚点，用于连续滑动时的区间选择。 */
    private var lastSelectionWasSwipe = false
    private var lastSwipePane: FilePaneId? = null
    private var lastSwipePath: String? = null

    fun refreshAll() {
        loadPane(FilePaneId.Local, state.value.local.path)
        loadPane(FilePaneId.Remote, state.value.remote.path)
    }

    fun refreshPane(pane: FilePaneId) {
        loadPane(pane, state.value.pane(pane).path)
    }

    fun onStoragePermissionResult() {
        val granted = hasAllFilesAccess()
        state.value = state.value.copy(needsStoragePermission = !granted)
        if (granted) {
            loadPane(FilePaneId.Local, state.value.local.path)
        }
    }

    fun setActivePane(pane: FilePaneId) {
        if (state.value.activePane == pane) return
        // 切换焦点不清空已选文件；选择本身按栏独立保存。
        // 传输进行中保留进度状态，避免滑动列表时进度条被清掉。
        val status = state.value.operationStatus
        state.value = state.value.copy(
            activePane = pane,
            operationStatus = if (status is OperationStatus.Running) status else OperationStatus.Idle,
        )
    }

    private fun updateSelection(pane: FilePaneId, paths: Set<String>) {
        state.value = if (pane == FilePaneId.Local) {
            state.value.copy(localSelectedPaths = paths)
        } else {
            state.value.copy(remoteSelectedPaths = paths)
        }
    }

    private fun resetSwipeAnchor() {
        lastSelectionWasSwipe = false
        lastSwipePane = null
        lastSwipePath = null
    }

    /** 点击条目：没有选中项时文件夹进入目录，否则点击一律切换选中（含文件夹）。 */
    fun handleEntryClick(pane: FilePaneId, entry: RemoteFileEntry) {
        setActivePane(pane)
        val hasSelection = state.value.selectedPaths(pane).isNotEmpty()
        if (entry.isDirectory && !hasSelection) {
            resetSwipeAnchor()
            loadPane(pane, entry.path)
            return
        }
        selectEntry(pane, entry)
    }

    /** 横向滑动条目：选中该项；若上一次选择动作也是滑动，则把两次之间的条目一并选中。 */
    fun swipeSelect(pane: FilePaneId, entry: RemoteFileEntry) {
        setActivePane(pane)
        val paneState = state.value.pane(pane)
        val current = state.value.selectedPaths(pane)
        val anchorPath = lastSwipePath
        val canRange = lastSelectionWasSwipe && lastSwipePane == pane && anchorPath != null
        val updated = if (canRange) {
            val start = paneState.entries.indexOfFirst { it.path == anchorPath }
            val end = paneState.entries.indexOfFirst { it.path == entry.path }
            if (start >= 0 && end >= 0) {
                val from = minOf(start, end)
                val to = maxOf(start, end)
                current + paneState.entries.subList(from, to + 1).map { it.path }
            } else {
                current + entry.path
            }
        } else {
            current + entry.path
        }
        state.value = state.value.copy(operationStatus = OperationStatus.Idle)
        updateSelection(pane, updated)
        lastSelectionWasSwipe = true
        lastSwipePane = pane
        lastSwipePath = entry.path
    }

    fun selectEntry(pane: FilePaneId, entry: RemoteFileEntry) {
        setActivePane(pane)
        val current = state.value.selectedPaths(pane)
        state.value = state.value.copy(operationStatus = OperationStatus.Idle)
        updateSelection(pane, if (entry.path in current) current - entry.path else current + entry.path)
        // 点击属于非滑动选择：下一次滑动不触发区间选择。
        resetSwipeAnchor()
    }

    fun clearSelection() {
        updateSelection(state.value.activePane, emptySet())
        resetSwipeAnchor()
    }

    fun toggleSelectAll() {
        val current = state.value
        val pane = current.activePane
        val entries = current.active.entries
        if (entries.isEmpty()) return
        val selected = current.selectedPaths(pane)
        val allSelected = entries.all { it.path in selected }
        state.value = current.copy(operationStatus = OperationStatus.Idle)
        updateSelection(pane, if (allSelected) emptySet() else entries.map { it.path }.toSet())
        resetSwipeAnchor()
    }

    fun goUp(pane: FilePaneId = state.value.activePane) {
        if (state.value.activePane != pane) {
            state.value = state.value.copy(activePane = pane)
        }
        val current = state.value.pane(pane).path.trimEnd('/', '\\')
        val parent = File(current).parent ?: return
        if (pane == FilePaneId.Remote && (current == "/" || current.isBlank())) return
        updateSelection(pane, emptySet())
        resetSwipeAnchor()
        loadPane(pane, if (pane == FilePaneId.Remote) normalizeRemotePath(parent) else parent)
    }

    /** 让当前焦点栏跳转发存储根目录（/sdcard），不刷新另一栏。 */
    fun jumpToStorageRoot() {
        val pane = state.value.activePane
        updateSelection(pane, emptySet())
        resetSwipeAnchor()
        loadPane(pane, StorageRoot)
    }

    fun showJumpDialog() {
        state.value = state.value.copy(
            jumpDialogVisible = true,
            jumpInput = state.value.active.path,
            jumpError = null,
            operationStatus = OperationStatus.Idle,
        )
    }

    fun dismissJumpDialog() {
        state.value = state.value.copy(jumpDialogVisible = false, jumpError = null)
    }

    fun onJumpInputChanged(value: String) {
        state.value = state.value.copy(jumpInput = value, jumpError = null)
    }

    fun confirmJump() {
        val pane = state.value.activePane
        val raw = state.value.jumpInput.trim()
        if (raw.isBlank()) {
            state.value = state.value.copy(jumpError = appString(R.string.files_path_empty))
            return
        }
        if (pane == FilePaneId.Remote) {
            val error = DevicePathValidator.pathError(raw)?.resolve(AppServices.context)
            if (error != null) {
                state.value = state.value.copy(jumpError = error)
                return
            }
        }
        state.value = state.value.copy(jumpDialogVisible = false)
        updateSelection(pane, emptySet())
        resetSwipeAnchor()
        loadPane(pane, raw)
    }

    fun showNewFolderDialog() {
        state.value = state.value.copy(newFolderDialogVisible = true, operationStatus = OperationStatus.Idle)
    }

    fun dismissNewFolderDialog() {
        state.value = state.value.copy(newFolderDialogVisible = false)
    }

    fun createFolder(name: String) {
        val safeName = name.trim()
        if (safeName.isBlank() || safeName.contains('/') || safeName.contains('\\')) {
            publishStatus(
                OperationStatus.Failed(
                    appString(R.string.files_cannot_create_folder),
                    appString(R.string.files_folder_name_invalid),
                ),
            )
            return
        }
        val pane = state.value.activePane
        val parent = state.value.active.path
        state.value = state.value.copy(
            newFolderDialogVisible = false,
            operationStatus = OperationStatus.Running(appString(R.string.files_creating_folder, safeName)),
        )
        viewModelScope.launch {
            when (pane) {
                FilePaneId.Local -> {
                    val result = withContext(Dispatchers.IO) {
                        fileManager.createDirectory(parent, safeName)
                    }
                    result.fold(
                        onSuccess = {
                            publishStatus(OperationStatus.Success(appString(R.string.files_folder_created)))
                            loadPane(FilePaneId.Local, parent)
                        },
                        onFailure = { error ->
                            publishStatus(
                                OperationStatus.Failed(
                                    appString(R.string.files_create_failed),
                                    error.message ?: appString(R.string.files_confirm_dir_writable),
                                ),
                            )
                        },
                    )
                }
                FilePaneId.Remote -> {
                    when (val result = adbRepository.makeDirectory(buildRemotePath(parent, safeName))) {
                        is AdbOperationResult.Success -> {
                            publishStatus(OperationStatus.Success(appString(R.string.files_folder_created)))
                            loadPane(FilePaneId.Remote, parent)
                        }
                        is AdbOperationResult.Failure -> {
                            publishStatus(OperationStatus.Failed(result.message, result.suggestion))
                        }
                    }
                }
            }
        }
    }

    fun showRenameDialog() {
        val entry = state.value.selectedEntries.singleOrNull() ?: run {
            publishStatus(
                OperationStatus.Failed(
                    appString(R.string.files_cannot_rename),
                    appString(R.string.files_select_exactly_one),
                ),
            )
            return
        }
        state.value = state.value.copy(
            renameDialogVisible = true,
            renameInput = entry.name,
            renameError = null,
            operationStatus = OperationStatus.Idle,
        )
    }

    fun dismissRenameDialog() {
        state.value = state.value.copy(renameDialogVisible = false, renameError = null)
    }

    fun onRenameInputChanged(value: String) {
        state.value = state.value.copy(renameInput = value, renameError = null)
    }

    fun confirmRename() {
        val entry = state.value.selectedEntries.singleOrNull() ?: return
        val newName = state.value.renameInput.trim()
        if (newName.isBlank() || newName.contains('/') || newName.contains('\\')) {
            state.value = state.value.copy(renameError = appString(R.string.files_rename_name_invalid))
            return
        }
        if (newName == entry.name) {
            state.value = state.value.copy(renameDialogVisible = false)
            return
        }
        val pane = state.value.activePane
        val parent = state.value.active.path
        state.value = state.value.copy(
            renameDialogVisible = false,
            operationStatus = OperationStatus.Running(appString(R.string.files_renaming)),
        )
        viewModelScope.launch {
            when (pane) {
                FilePaneId.Local -> {
                    val result = withContext(Dispatchers.IO) {
                        fileManager.rename(entry.path, newName)
                    }
                    result.fold(
                        onSuccess = {
                            publishStatus(OperationStatus.Success(appString(R.string.files_renamed_to, newName)))
                            updateSelection(FilePaneId.Local, emptySet())
                            resetSwipeAnchor()
                            loadPane(FilePaneId.Local, parent)
                        },
                        onFailure = { error ->
                            publishStatus(
                                OperationStatus.Failed(
                                    appString(R.string.error_rename_failed),
                                    error.message ?: appString(R.string.files_confirm_name_available),
                                ),
                            )
                        },
                    )
                }
                FilePaneId.Remote -> {
                    when (val result = adbRepository.renameFile(entry.path, newName)) {
                        is AdbOperationResult.Success -> {
                            publishStatus(OperationStatus.Success(appString(R.string.files_renamed_to, newName)))
                            updateSelection(FilePaneId.Remote, emptySet())
                            resetSwipeAnchor()
                            loadPane(FilePaneId.Remote, parent)
                        }
                        is AdbOperationResult.Failure -> {
                            publishStatus(OperationStatus.Failed(result.message, result.suggestion))
                        }
                    }
                }
            }
        }
    }

    fun requestDelete(pane: FilePaneId, entry: RemoteFileEntry) {
        setActivePane(pane)
        val selected = state.value.selectedPaths(pane)
        val targets = if (selected.isNotEmpty() && entry.path in selected) selected else setOf(entry.path)
        updateSelection(pane, targets)
        state.value = state.value.copy(
            pendingDeletePaths = targets,
            operationStatus = OperationStatus.Idle,
        )
    }

    fun cancelDelete() {
        state.value = state.value.copy(pendingDeletePaths = emptySet())
    }

    fun confirmDelete() {
        val paths = state.value.pendingDeletePaths
        if (paths.isEmpty()) return
        val pane = state.value.activePane
        val parentPath = state.value.active.path
        val entries = state.value.active.entries.filter { it.path in paths }
        state.value = state.value.copy(
            pendingDeletePaths = emptySet(),
            operationStatus = OperationStatus.Running(appString(R.string.files_deleting_count, paths.size)),
        )
        updateSelection(pane, emptySet())
        resetSwipeAnchor()
        viewModelScope.launch {
            var failed: String? = null
            for (entry in entries) {
                ensureActive()
                when (pane) {
                    FilePaneId.Local -> {
                        val result = withContext(Dispatchers.IO) {
                            fileManager.delete(entry.path, entry.isDirectory)
                        }
                        if (result.isFailure) {
                            failed = result.exceptionOrNull()?.message
                            break
                        }
                    }
                    FilePaneId.Remote -> {
                        when (val result = adbRepository.deleteFile(entry.path, entry.isDirectory)) {
                            is AdbOperationResult.Failure -> {
                                failed = result.message
                                break
                            }
                            is AdbOperationResult.Success -> Unit
                        }
                    }
                }
            }
            if (failed == null) {
                publishStatus(OperationStatus.Success(appString(R.string.files_deleted_count, entries.size)))
            } else {
                publishStatus(OperationStatus.Failed(appString(R.string.files_delete_incomplete), failed))
            }
            loadPane(pane, parentPath)
        }
    }

    fun transferSelected() {
        val current = state.value
        val pane = current.activePane
        val entries = current.selectedEntries
        if (entries.isEmpty()) {
            publishStatus(
                OperationStatus.Failed(
                    appString(R.string.files_no_file_selected),
                    appString(R.string.files_select_files_hint),
                ),
            )
            return
        }
        transferJob?.cancel()
        val targetPath = if (pane == FilePaneId.Local) current.remote.path else current.local.path
        transferJob = viewModelScope.launch {
            try {
                val total = withContext(Dispatchers.IO) {
                    var count = 0
                    for (entry in entries) {
                        count += when (pane) {
                            FilePaneId.Local -> countLocalFiles(File(entry.path))
                            FilePaneId.Remote -> countRemoteFiles(entry)
                        }
                    }
                    count
                }
                if (total < 0) throw IllegalStateException(appString(R.string.files_no_file_selected))
                state.value = state.value.copy(transferTotal = total)
                val counter = TransferCounter(total)
                when (pane) {
                    FilePaneId.Local -> {
                        for (entry in entries) {
                            ensureActive()
                            pushLocalEntry(File(entry.path), targetPath, counter)
                        }
                        publishStatus(OperationStatus.Success(appString(R.string.files_uploaded_count, total)))
                        updateSelection(pane, emptySet())
                        resetSwipeAnchor()
                        state.value = state.value.copy(transferTotal = 0)
                        loadPane(FilePaneId.Remote, targetPath)
                    }
                    FilePaneId.Remote -> {
                        for (entry in entries) {
                            ensureActive()
                            pullRemoteEntry(entry, targetPath, counter)
                        }
                        publishStatus(OperationStatus.Success(appString(R.string.files_downloaded_count, total)))
                        updateSelection(pane, emptySet())
                        resetSwipeAnchor()
                        state.value = state.value.copy(transferTotal = 0)
                        loadPane(FilePaneId.Local, targetPath)
                    }
                }
            } catch (_: CancellationException) {
                publishStatus(OperationStatus.Success(appString(R.string.files_transfer_canceled)))
                if (transferJob == coroutineContext[Job]) {
                    state.value = state.value.copy(transferTotal = 0)
                }
            } catch (error: Throwable) {
                publishStatus(
                    OperationStatus.Failed(
                        appString(R.string.files_transfer_interrupted),
                        error.message ?: appString(R.string.files_check_connection_hint),
                    ),
                )
                if (transferJob == coroutineContext[Job]) {
                    state.value = state.value.copy(transferTotal = 0)
                }
            }
        }
    }

    fun cancelTransfer() {
        transferJob?.cancel()
    }

    /** 展开后的文件总数，用于进度显示。 */
    private class TransferCounter(val total: Int) {
        var done: Int = 0
    }

    /** 本地选中项可能是文件夹：递归建远程目录并逐个上传文件。 */
    private suspend fun pushLocalEntry(localFile: File, remoteDir: String, counter: TransferCounter) {
        coroutineContext.ensureActive()
        if (localFile.isDirectory) {
            val remotePath = buildRemotePath(remoteDir, localFile.name)
            ensureRemoteDirectory(remotePath)
            val children = withContext(Dispatchers.IO) {
                localFile.listFiles()?.sortedBy { it.name }
            }.orEmpty()
            for (child in children) pushLocalEntry(child, remotePath, counter)
            return
        }
        if (!localFile.isFile) error(appString(R.string.files_local_file_missing, localFile.name))
        counter.done += 1
        pushLocalFile(localFile, remoteDir, counter.done, counter.total)
    }

    /** 远程选中项可能是文件夹：递归在本地建目录并逐个下载文件。 */
    private suspend fun pullRemoteEntry(entry: RemoteFileEntry, localDir: String, counter: TransferCounter) {
        coroutineContext.ensureActive()
        if (entry.isDirectory) {
            val destDir = File(localDir, entry.name)
            withContext(Dispatchers.IO) { destDir.mkdirs() }
            val children = when (val result = adbRepository.listFiles(entry.path)) {
                is AdbOperationResult.Success -> result.data
                is AdbOperationResult.Failure -> error(result.message)
            }
            for (child in children.sortedBy { it.name }) {
                pullRemoteEntry(child, destDir.absolutePath, counter)
            }
            return
        }
        counter.done += 1
        pullRemoteFile(entry, localDir, counter.done, counter.total)
    }

    private fun countLocalFiles(file: File): Int = when {
        file.isDirectory -> file.walkTopDown().count { it.isFile }
        file.isFile -> 1
        else -> 0
    }

    private suspend fun countRemoteFiles(entry: RemoteFileEntry): Int {
        if (!entry.isDirectory) return 1
        val children = when (val result = adbRepository.listFiles(entry.path)) {
            is AdbOperationResult.Success -> result.data
            is AdbOperationResult.Failure -> return 0
        }
        var count = 0
        for (child in children) count += countRemoteFiles(child)
        return count
    }

    private suspend fun ensureRemoteDirectory(remotePath: String) {
        when (val result = adbRepository.makeDirectories(remotePath)) {
            is AdbOperationResult.Success -> Unit
            is AdbOperationResult.Failure -> error(result.message)
        }
    }

    private suspend fun pushLocalFile(
        localFile: File,
        remoteDir: String,
        index: Int,
        totalCount: Int,
    ) {
        if (!localFile.isFile) error(appString(R.string.files_local_file_missing, localFile.name))
        val remotePath = buildRemotePath(remoteDir, localFile.name)
        state.value = state.value.copy(
            operationStatus = OperationStatus.Running(
                appString(R.string.files_uploading_progress, index, totalCount, localFile.name),
            ),
        )
        when (
            val result = adbRepository.push(localFile, remotePath) { transferred, total ->
                emitTransferProgress(
                    appString(R.string.files_uploading_short, index, totalCount),
                    appString(R.string.files_upload_finishing, index, totalCount),
                    transferred,
                    total,
                )
            }
        ) {
            is AdbOperationResult.Success -> Unit
            is AdbOperationResult.Failure -> error(result.message)
        }
    }

    private suspend fun pullRemoteFile(
        entry: RemoteFileEntry,
        localDir: String,
        index: Int,
        totalCount: Int,
    ) {
        val dest = File(localDir, entry.name)
        state.value = state.value.copy(
            operationStatus = OperationStatus.Running(
                appString(R.string.files_downloading_progress, index, totalCount, entry.name),
            ),
        )
        withContext(Dispatchers.IO) { dest.parentFile?.mkdirs() }
        when (val result = adbRepository.pull(entry.path, dest)) {
            is AdbOperationResult.Success -> Unit
            is AdbOperationResult.Failure -> {
                withContext(Dispatchers.IO) { dest.delete() }
                error(result.message)
            }
        }
    }

    private fun emitTransferProgress(
        transferringLabel: String,
        finishingLabel: String,
        transferred: Long,
        total: Long,
    ) {
        val now = SystemClock.elapsedRealtime()
        val done = total > 0L && transferred >= total
        if (!done && now - lastProgressEmitMs < 50L) return
        lastProgressEmitMs = now
        state.value = state.value.copy(
            operationStatus = adbTransferRunning(
                transferringLabel = transferringLabel,
                finishingLabel = finishingLabel,
                transferred = transferred,
                total = total,
            ),
        )
    }

    private fun publishStatus(status: OperationStatus) {
        statusClearJob?.cancel()
        state.value = state.value.copy(operationStatus = status)
        if (status is OperationStatus.Success) {
            statusClearJob = viewModelScope.launch {
                delay(1_400)
                if (state.value.operationStatus is OperationStatus.Success) {
                    state.value = state.value.copy(operationStatus = OperationStatus.Idle)
                }
            }
        }
    }

    private fun loadPane(pane: FilePaneId, path: String) {
        when (pane) {
            FilePaneId.Local -> {
                val normalized = path.trimEnd('/', '\\').ifBlank { fileManager.defaultBrowsePath() }
                updatePane(FilePaneId.Local) {
                    it.copy(path = normalized, loading = true, error = null)
                }
                localLoadJob?.cancel()
                localLoadJob = viewModelScope.launch {
                    val result = withContext(Dispatchers.IO) { fileManager.listDirectory(normalized) }
                    ensureActive()
                    result.fold(
                        onSuccess = { entries ->
                            updatePane(FilePaneId.Local) {
                                it.copy(entries = entries, loading = false, error = null)
                            }
                            state.value = state.value.copy(needsStoragePermission = false)
                            if (state.value.activePane == FilePaneId.Local &&
                                state.value.operationStatus !is OperationStatus.Running
                            ) {
                                state.value = state.value.copy(operationStatus = OperationStatus.Idle)
                            }
                        },
                        onFailure = { error ->
                            val needsPermission = !hasAllFilesAccess()
                            updatePane(FilePaneId.Local) {
                                it.copy(entries = emptyList(), loading = false, error = error.message)
                            }
                            state.value = state.value.copy(
                                needsStoragePermission = needsPermission,
                                operationStatus = if (state.value.activePane == FilePaneId.Local) {
                                    OperationStatus.Failed(
                                        appString(R.string.files_cannot_read_local_dir),
                                        error.message ?: appString(R.string.files_grant_storage_permission),
                                    )
                                } else {
                                    state.value.operationStatus
                                },
                            )
                        },
                    )
                }
            }
            FilePaneId.Remote -> {
                val normalized = normalizeRemotePath(path)
                updatePane(FilePaneId.Remote) {
                    it.copy(path = normalized, loading = true, error = null)
                }
                remoteLoadJob?.cancel()
                remoteLoadJob = viewModelScope.launch {
                    when (val result = adbRepository.listFiles(normalized)) {
                        is AdbOperationResult.Success -> {
                            ensureActive()
                            updatePane(FilePaneId.Remote) {
                                it.copy(entries = result.data, loading = false, error = null)
                            }
                            if (state.value.activePane == FilePaneId.Remote &&
                                state.value.operationStatus !is OperationStatus.Running
                            ) {
                                state.value = state.value.copy(operationStatus = OperationStatus.Idle)
                            }
                        }
                        is AdbOperationResult.Failure -> {
                            ensureActive()
                            updatePane(FilePaneId.Remote) {
                                it.copy(entries = emptyList(), loading = false, error = result.message)
                            }
                            if (state.value.activePane == FilePaneId.Remote) {
                                publishStatus(OperationStatus.Failed(result.message, result.suggestion))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun updatePane(pane: FilePaneId, transform: (FilePaneState) -> FilePaneState) {
        val current = state.value
        state.value = when (pane) {
            FilePaneId.Local -> current.copy(local = transform(current.local))
            FilePaneId.Remote -> current.copy(remote = transform(current.remote))
        }
    }

    private fun normalizeRemotePath(path: String): String {
        val trimmed = path.trim().ifBlank { "/" }
        return if (trimmed == "/") "/" else trimmed.trimEnd('/')
    }

    private fun buildRemotePath(parentPath: String, fileName: String): String {
        val parent = normalizeRemotePath(parentPath)
        return if (parent == "/") "/$fileName" else "$parent/$fileName"
    }

    private fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
}
