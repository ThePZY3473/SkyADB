package com.CutePZY.SkyADB.ui.files

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.system.Os
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import android.webkit.MimeTypeMap
import com.CutePZY.SkyADB.adb.adbTransferRunning
import com.CutePZY.SkyADB.files.LocalFileManager
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.model.RemoteFileEntry
import com.CutePZY.SkyADB.repository.AdbRepository
import com.CutePZY.SkyADB.validation.DevicePathValidator
import com.CutePZY.SkyADB.validation.FileNamePolicy
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FilePaneId { Local, Remote }

enum class FileTransferDirection { Upload, Download }

enum class FileTransferTaskStatus { Queued, Running, Completed, Failed, Canceled }

data class FileTransferTask(
    val id: Long,
    val direction: FileTransferDirection,
    val title: String,
    val sourceEntries: List<RemoteFileEntry>,
    val targetPath: String,
    val sourcePane: FilePaneId,
    val targetPane: FilePaneId?,
    val status: FileTransferTaskStatus = FileTransferTaskStatus.Queued,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSecond: Long = 0L,
    val filesDone: Int = 0,
    val filesTotal: Int = 0,
    val currentFileName: String = "",
    val errorMessage: String? = null,
    val errorSuggestion: String? = null,
    val openAfterDownload: Boolean = false,
) {
    val progress: Float
        get() = when {
            status == FileTransferTaskStatus.Completed -> 1f
            totalBytes > 0L -> (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            filesTotal > 0 -> (filesDone.toFloat() / filesTotal.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val isActive: Boolean
        get() = status == FileTransferTaskStatus.Queued || status == FileTransferTaskStatus.Running

    val isFinished: Boolean
        get() = status == FileTransferTaskStatus.Completed ||
            status == FileTransferTaskStatus.Failed ||
            status == FileTransferTaskStatus.Canceled
}

data class OpenWithApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val appName: String,
    val icon: Drawable,
)

data class OpenWithRequest(
    val filePath: String,
    val mimeType: String,
    val apps: List<OpenWithApp>,
)

data class RemoteOpenRequest(
    val entry: RemoteFileEntry,
)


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
    val tasks: List<FileTransferTask> = emptyList(),
    val progressDialogTaskId: Long? = null,
    val failedDialogTaskId: Long? = null,
    val taskListVisible: Boolean = false,
    val remoteOpenRequest: RemoteOpenRequest? = null,
    val openWithRequest: OpenWithRequest? = null,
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
    private var statusClearJob: Job? = null
    private var taskCounter: Long = 0L
    private var queueJob: Job? = null
    private var currentTaskJob: Job? = null
    private var currentTaskId: Long? = null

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

    /**
     * 点击条目：
     * - 有选中项时：点击任意条目（含文件夹）切换选中；
     * - 没有选中项时：文件夹进入目录；文件则打开（本地文件直接弹出打开方式，远程文件先确认下载到缓存）。
     */
    fun handleEntryClick(pane: FilePaneId, entry: RemoteFileEntry) {
        setActivePane(pane)
        val hasSelection = state.value.selectedPaths(pane).isNotEmpty()
        when {
            hasSelection -> selectEntry(pane, entry)
            entry.isDirectory -> {
                resetSwipeAnchor()
                loadPane(pane, entry.path)
            }
            pane == FilePaneId.Local -> {
                resetSwipeAnchor()
                showOpenWith(File(entry.path))
            }
            else -> {
                resetSwipeAnchor()
                state.update { it.copy(remoteOpenRequest = RemoteOpenRequest(entry)) }
            }
        }
    }

    fun dismissRemoteOpen() {
        state.update { it.copy(remoteOpenRequest = null) }
    }

    /** 用户确认下载远程文件到缓存目录并打开：缓存命中直接打开，否则入队下载任务。 */
    fun confirmRemoteOpen() {
        val request = state.value.remoteOpenRequest ?: return
        state.update { it.copy(remoteOpenRequest = null) }
        val entry = request.entry
        val cacheDir = File(AppServices.context.cacheDir, "downloads")
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) {
                runCatching {
                    cacheDir.mkdirs()
                    val dest = File(cacheDir, entry.name)
                    if (dest.isFile && dest.length() == entry.sizeBytes.coerceAtLeast(0L)) dest else null
                }.getOrNull()
            }
            if (cached != null) {
                showOpenWith(cached)
            } else {
                enqueueTask(
                    direction = FileTransferDirection.Download,
                    title = entry.name,
                    entries = listOf(entry),
                    targetPath = cacheDir.absolutePath,
                    sourcePane = FilePaneId.Remote,
                    targetPane = null,
                    openAfterDownload = true,
                )
            }
        }
    }

    fun dismissOpenWith() {
        state.update { it.copy(openWithRequest = null) }
    }

    /** 用用户选择的应用打开缓存/本地文件。 */
    fun chooseOpenWithApp(app: OpenWithApp) {
        val request = state.value.openWithRequest ?: return
        val context = AppServices.context
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(request.filePath),
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, request.mimeType)
                setClassName(app.packageName, app.activityName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { error ->
            publishStatus(
                OperationStatus.Failed(
                    appString(R.string.files_open_failed),
                    error.message ?: appString(R.string.files_open_no_app_hint),
                ),
            )
        }
        state.update { it.copy(openWithRequest = null) }
    }

    /** 通过系统 API 查询可打开该文件的应用并弹出应用内“打开方式”弹窗。 */
    private fun showOpenWith(file: File) {
        val context = AppServices.context
        if (!file.isFile) {
            publishStatus(
                OperationStatus.Failed(
                    appString(R.string.files_open_failed),
                    appString(R.string.files_local_file_missing, file.name),
                ),
            )
            return
        }
        val mimeType = guessMimeType(file)
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
        if (uri == null) {
            publishStatus(
                OperationStatus.Failed(
                    appString(R.string.files_open_failed),
                    appString(R.string.files_open_no_app_hint),
                ),
            )
            return
        }
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val packageManager = context.packageManager
        val resolveInfos = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    viewIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(viewIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrDefault(emptyList())
        val apps = resolveInfos.mapNotNull { info ->
            val activityInfo = info.activityInfo ?: return@mapNotNull null
            val label = runCatching { info.loadLabel(packageManager).toString() }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: activityInfo.packageName
            val appName = runCatching {
                packageManager.getApplicationLabel(activityInfo.applicationInfo).toString()
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: label
            val icon = runCatching { info.loadIcon(packageManager) }.getOrNull() ?: return@mapNotNull null
            OpenWithApp(
                packageName = activityInfo.packageName,
                activityName = activityInfo.name,
                label = label,
                appName = appName,
                icon = icon,
            )
        }.distinctBy { it.packageName to it.activityName }
        state.update {
            it.copy(
                openWithRequest = OpenWithRequest(
                    filePath = file.absolutePath,
                    mimeType = mimeType,
                    apps = apps,
                ),
            )
        }
    }

    private fun guessMimeType(file: File): String {
        val extension = file.extension.lowercase()
        if (extension.isEmpty()) return "*/*"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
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
        if (!FileNamePolicy.isValid(safeName)) {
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
        if (!FileNamePolicy.isValid(newName)) {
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
        // 长按只发起删除确认，不改变当前选中状态；若长按项已在选中集合中则删除全部选中项。
        val targets = if (selected.isNotEmpty() && entry.path in selected) selected else setOf(entry.path)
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
        // 只移除被删除项，长按未选中项删除时不影响之前已选中的其他条目。
        updateSelection(pane, state.value.selectedPaths(pane) - paths)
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
        val direction = if (pane == FilePaneId.Local) FileTransferDirection.Upload else FileTransferDirection.Download
        val targetPath = if (pane == FilePaneId.Local) current.remote.path else current.local.path
        val title = if (entries.size == 1) {
            entries.first().name
        } else {
            appString(R.string.files_items_count, entries.size)
        }
        enqueueTask(
            direction = direction,
            title = title,
            entries = entries,
            targetPath = targetPath,
            sourcePane = pane,
            targetPane = if (direction == FileTransferDirection.Upload) FilePaneId.Remote else FilePaneId.Local,
        )
    }

    private fun enqueueTask(
        direction: FileTransferDirection,
        title: String,
        entries: List<RemoteFileEntry>,
        targetPath: String,
        sourcePane: FilePaneId,
        targetPane: FilePaneId?,
        openAfterDownload: Boolean = false,
    ): Long {
        val id = ++taskCounter
        val task = FileTransferTask(
            id = id,
            direction = direction,
            title = title,
            sourceEntries = entries,
            targetPath = targetPath,
            sourcePane = sourcePane,
            targetPane = targetPane,
            openAfterDownload = openAfterDownload,
        )
        state.update { current ->
            current.copy(
                tasks = current.tasks + task,
                progressDialogTaskId = id,
                failedDialogTaskId = null,
                taskListVisible = false,
                operationStatus = OperationStatus.Idle,
            )
        }
        ensureQueueRunning()
        return id
    }

    fun hideProgressDialog() {
        state.update { it.copy(progressDialogTaskId = null) }
    }

    fun dismissFailedDialog() {
        state.update { it.copy(failedDialogTaskId = null) }
    }

    fun openTaskList() {
        state.update { it.copy(taskListVisible = true) }
    }

    fun dismissTaskList() {
        state.update { it.copy(taskListVisible = false) }
    }

    /** 从任务列表点进行中/排队任务，重新显示该任务的进度弹窗。 */
    fun showTaskProgress(taskId: Long) {
        val task = state.value.tasks.firstOrNull { it.id == taskId } ?: return
        if (!task.isActive) return
        state.update {
            it.copy(
                progressDialogTaskId = taskId,
                failedDialogTaskId = null,
                taskListVisible = false,
            )
        }
    }

    /** 取消任务：排队中的直接取消，运行中的取消协程；已传输的文件保留不删除。 */
    fun cancelTask(taskId: Long) {
        val task = state.value.tasks.firstOrNull { it.id == taskId } ?: return
        when (task.status) {
            FileTransferTaskStatus.Queued -> updateTask(taskId) {
                it.copy(status = FileTransferTaskStatus.Canceled, speedBytesPerSecond = 0L)
            }
            FileTransferTaskStatus.Running -> {
                updateTask(taskId) {
                    it.copy(status = FileTransferTaskStatus.Canceled, speedBytesPerSecond = 0L, currentFileName = "")
                }
                if (currentTaskId == taskId) currentTaskJob?.cancel()
            }
            else -> return
        }
        state.update { current ->
            current.copy(
                progressDialogTaskId = current.progressDialogTaskId.takeIf { it != taskId },
                failedDialogTaskId = current.failedDialogTaskId.takeIf { it != taskId },
            )
        }
    }

    /** 重试失败任务：进度与状态重置，从头开始传输。 */
    fun retryTask(taskId: Long) {
        val task = state.value.tasks.firstOrNull { it.id == taskId } ?: return
        if (task.status != FileTransferTaskStatus.Failed) return
        updateTask(taskId) {
            it.copy(
                status = FileTransferTaskStatus.Queued,
                bytesTransferred = 0L,
                totalBytes = 0L,
                speedBytesPerSecond = 0L,
                filesDone = 0,
                filesTotal = 0,
                currentFileName = "",
                errorMessage = null,
                errorSuggestion = null,
            )
        }
        state.update { current ->
            current.copy(
                progressDialogTaskId = taskId,
                failedDialogTaskId = null,
                taskListVisible = false,
            )
        }
        ensureQueueRunning()
    }

    fun clearFinishedTasks() {
        val removedIds = state.value.tasks.filter { it.isFinished }.map { it.id }.toSet()
        if (removedIds.isEmpty()) return
        state.update { current ->
            current.copy(
                tasks = current.tasks.filterNot { it.id in removedIds },
                progressDialogTaskId = current.progressDialogTaskId?.takeIf { it !in removedIds },
                failedDialogTaskId = current.failedDialogTaskId?.takeIf { it !in removedIds },
            )
        }
    }

    private fun ensureQueueRunning() {
        if (queueJob?.isActive == true) return
        queueJob = viewModelScope.launch {
            while (true) {
                val nextId = state.value.tasks
                    .firstOrNull { it.status == FileTransferTaskStatus.Queued }
                    ?.id ?: break
                val job = viewModelScope.launch { executeTask(nextId) }
                currentTaskJob = job
                currentTaskId = nextId
                job.join()
                currentTaskJob = null
                currentTaskId = null
            }
            queueJob = null
        }
    }

    private fun updateTask(taskId: Long, transform: (FileTransferTask) -> FileTransferTask) {
        state.update { current ->
            current.copy(
                tasks = current.tasks.map { task ->
                    if (task.id == taskId) transform(task) else task
                },
            )
        }
    }

    /** 传输任务的串行执行体；每个任务独立 Job，取消单个任务不会终止队列。 */
    private suspend fun executeTask(taskId: Long) {
        val task = state.value.tasks.firstOrNull { it.id == taskId } ?: return
        updateTask(taskId) {
            it.copy(
                status = FileTransferTaskStatus.Running,
                bytesTransferred = 0L,
                speedBytesPerSecond = 0L,
                filesDone = 0,
                filesTotal = 0,
                currentFileName = "",
                errorMessage = null,
                errorSuggestion = null,
            )
        }
        var lastTimeMs = SystemClock.elapsedRealtime()
        var lastBytes = 0L
        var speed = 0L
        val onProgress: (Long, String, Boolean) -> Unit = { doneBytes, fileName, force ->
            val now = SystemClock.elapsedRealtime()
            val elapsed = now - lastTimeMs
            if (force || elapsed >= 400L) {
                if (elapsed > 0L) {
                    val instant = ((doneBytes - lastBytes).coerceAtLeast(0L) * 1000L) / elapsed
                    speed = if (force) {
                        instant
                    } else {
                        (speed * 0.6f + instant * 0.4f).toLong()
                    }
                    lastTimeMs = now
                    lastBytes = doneBytes
                }
            }
            updateTask(taskId) {
                it.copy(
                    bytesTransferred = doneBytes,
                    speedBytesPerSecond = speed,
                    currentFileName = fileName,
                )
            }
        }
        try {
            val stats = withContext(Dispatchers.IO) { collectTaskStats(task) }
            updateTask(taskId) { it.copy(filesTotal = stats.files, totalBytes = stats.bytes) }
            val counter = TaskFileCounter()
            when (task.direction) {
                FileTransferDirection.Upload -> {
                    for (entry in task.sourceEntries) {
                        coroutineContext.ensureActive()
                        pushLocalEntry(File(entry.path), task.targetPath, counter, onProgress)
                    }
                }
                FileTransferDirection.Download -> {
                    for (entry in task.sourceEntries) {
                        coroutineContext.ensureActive()
                        pullRemoteEntry(entry, task.targetPath, counter, onProgress)
                    }
                }
            }
            val finalBytes = maxOf(stats.bytes, counter.bytesDone)
            updateTask(taskId) {
                it.copy(
                    status = FileTransferTaskStatus.Completed,
                    bytesTransferred = finalBytes,
                    totalBytes = maxOf(it.totalBytes, finalBytes),
                    speedBytesPerSecond = 0L,
                    filesDone = it.filesTotal,
                    currentFileName = "",
                )
            }
            updateSelection(task.sourcePane, emptySet())
            resetSwipeAnchor()
            task.targetPane?.let { targetPane ->
                val path = if (targetPane == FilePaneId.Remote) {
                    normalizeRemotePath(task.targetPath)
                } else {
                    task.targetPath
                }
                loadPane(targetPane, path)
            }
            state.update { current ->
                current.copy(progressDialogTaskId = current.progressDialogTaskId.takeIf { it != taskId })
            }
            if (task.openAfterDownload) {
                val entry = task.sourceEntries.singleOrNull()
                if (entry != null && !entry.isDirectory) {
                    val file = File(task.targetPath, entry.name)
                    if (file.isFile) showOpenWith(file)
                }
            }
        } catch (cancel: CancellationException) {
            updateTask(taskId) {
                it.copy(
                    status = FileTransferTaskStatus.Canceled,
                    speedBytesPerSecond = 0L,
                    currentFileName = "",
                )
            }
            state.update { current ->
                current.copy(progressDialogTaskId = current.progressDialogTaskId.takeIf { it != taskId })
            }
        } catch (error: Throwable) {
            val message = error.message?.takeIf { it.isNotBlank() }
                ?: appString(R.string.files_transfer_interrupted)
            val suggestion = (error as? TaskFailure)?.suggestion
                ?: appString(R.string.files_check_connection_hint)
            updateTask(taskId) {
                it.copy(
                    status = FileTransferTaskStatus.Failed,
                    speedBytesPerSecond = 0L,
                    currentFileName = "",
                    errorMessage = message,
                    errorSuggestion = suggestion,
                )
            }
            state.update { current ->
                current.copy(
                    progressDialogTaskId = current.progressDialogTaskId.takeIf { it != taskId },
                    failedDialogTaskId = taskId,
                    taskListVisible = false,
                )
            }
        }
    }

    private class TaskFailure(message: String, val suggestion: String? = null) : Exception(message)

    private data class TaskStats(val files: Int, val bytes: Long)

    private class TaskFileCounter {
        var doneFiles: Int = 0
        var bytesDone: Long = 0L
    }

    private suspend fun collectTaskStats(task: FileTransferTask): TaskStats {
        var files = 0
        var bytes = 0L
        when (task.direction) {
            FileTransferDirection.Upload -> {
                for (entry in task.sourceEntries) {
                    val file = File(entry.path)
                    when {
                        file.isDirectory -> file.walkTopDown().forEach { child ->
                            if (child.isFile) {
                                files += 1
                                bytes += child.length()
                            }
                        }
                        file.isFile -> {
                            files += 1
                            bytes += file.length()
                        }
                    }
                }
            }
            FileTransferDirection.Download -> {
                for (entry in task.sourceEntries) {
                    val stat = remoteStats(entry)
                    files += stat.first
                    bytes += stat.second
                }
            }
        }
        return TaskStats(files, bytes)
    }

    private suspend fun remoteStats(entry: RemoteFileEntry): Pair<Int, Long> {
        if (!entry.isDirectory) return 1 to entry.sizeBytes.coerceAtLeast(0L)
        val children = when (val result = adbRepository.listFiles(entry.path)) {
            is AdbOperationResult.Success -> result.data
            is AdbOperationResult.Failure -> throw TaskFailure(result.message, result.suggestion)
        }
        var files = 0
        var bytes = 0L
        for (child in children) {
            val stat = remoteStats(child)
            files += stat.first
            bytes += stat.second
        }
        return files to bytes
    }

    /** 本地选中项可能是文件夹：递归建远程目录并逐个上传文件。 */
    private suspend fun pushLocalEntry(
        localFile: File,
        remoteDir: String,
        counter: TaskFileCounter,
        onProgress: (doneBytes: Long, fileName: String, force: Boolean) -> Unit,
    ) {
        coroutineContext.ensureActive()
        if (localFile.isDirectory) {
            val remotePath = buildRemotePath(remoteDir, localFile.name)
            ensureRemoteDirectory(remotePath)
            val children = withContext(Dispatchers.IO) {
                localFile.listFiles()?.sortedBy { it.name }
            }.orEmpty()
            for (child in children) pushLocalEntry(child, remotePath, counter, onProgress)
            return
        }
        if (!localFile.isFile) error(appString(R.string.files_local_file_missing, localFile.name))
        val fileSize = localFile.length()
        val remotePath = buildRemotePath(remoteDir, localFile.name)
        val startBytes = counter.bytesDone
        when (
            val result = adbRepository.push(localFile, remotePath) { transferred, _ ->
                onProgress(startBytes + transferred, localFile.name, false)
            }
        ) {
            is AdbOperationResult.Success -> Unit
            is AdbOperationResult.Failure -> throw TaskFailure(result.message, result.suggestion)
        }
        counter.doneFiles += 1
        counter.bytesDone = startBytes + fileSize
        onProgress(counter.bytesDone, localFile.name, true)
    }

    /** 远程选中项可能是文件夹：递归在本地建目录并逐个下载文件。 */
    private suspend fun pullRemoteEntry(
        entry: RemoteFileEntry,
        localDir: String,
        counter: TaskFileCounter,
        onProgress: (doneBytes: Long, fileName: String, force: Boolean) -> Unit,
    ) {
        coroutineContext.ensureActive()
        if (!FileNamePolicy.isValid(entry.name)) {
            throw TaskFailure(appString(R.string.files_name_no_separator))
        }
        if (entry.isDirectory) {
            val destDir = File(localDir, entry.name)
            withContext(Dispatchers.IO) { destDir.mkdirs() }
            val children = when (val result = adbRepository.listFiles(entry.path)) {
                is AdbOperationResult.Success -> result.data
                is AdbOperationResult.Failure -> throw TaskFailure(result.message, result.suggestion)
            }
            for (child in children.sortedBy { it.name }) {
                pullRemoteEntry(child, destDir.absolutePath, counter, onProgress)
            }
            return
        }
        val localRoot = File(localDir)
        val dest = File(localRoot, entry.name)
        withContext(Dispatchers.IO) { localRoot.mkdirs() }
        onProgress(counter.bytesDone, entry.name, false)
        // 先写入同目录临时文件，再原子替换目标；失败不会留下半成品或破坏已有文件。
        val staging = withContext(Dispatchers.IO) {
            File.createTempFile(".skyadb-", ".part", localRoot)
        }
        try {
            when (val result = adbRepository.pull(entry.path, staging)) {
                is AdbOperationResult.Success -> {
                    coroutineContext.ensureActive()
                    withContext(Dispatchers.IO) {
                        Os.rename(staging.absolutePath, dest.absolutePath)
                    }
                }
                is AdbOperationResult.Failure ->
                    throw TaskFailure(result.message, result.suggestion)
            }
        } finally {
            withContext(Dispatchers.IO + NonCancellable) { staging.delete() }
        }
        counter.doneFiles += 1
        counter.bytesDone += entry.sizeBytes.coerceAtLeast(0L)
        onProgress(counter.bytesDone, entry.name, true)
    }

    private suspend fun ensureRemoteDirectory(remotePath: String) {
        when (val result = adbRepository.makeDirectories(remotePath)) {
            is AdbOperationResult.Success -> Unit
            is AdbOperationResult.Failure -> throw TaskFailure(result.message, result.suggestion)
        }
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
