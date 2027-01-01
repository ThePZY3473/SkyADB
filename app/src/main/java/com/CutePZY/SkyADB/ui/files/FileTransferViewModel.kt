package com.CutePZY.SkyADB.ui.files

import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import android.webkit.MimeTypeMap
import com.CutePZY.SkyADB.adb.adbTransferRunning
import com.CutePZY.SkyADB.files.LocalFileManager
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.model.RemoteFileEntry
import com.CutePZY.SkyADB.repository.AdbRepository
import com.CutePZY.SkyADB.validation.DevicePathValidator
import com.CutePZY.SkyADB.validation.FileNamePolicy
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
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
    val historyBack: List<String> = emptyList(),
    val historyForward: List<String> = emptyList(),
) {
    val canGoBack: Boolean get() = historyBack.isNotEmpty()
    val canGoForward: Boolean get() = historyForward.isNotEmpty()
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
    val contextMenu: FileContextMenuState? = null,
    val clipboard: FileClipboard? = null,
    val pasteArmed: Boolean = false,
    val attributeDialog: AttributeDialogState? = null,
    val conflictDialog: ConflictDialogState? = null,
    val batchRename: BatchRenameUiState? = null,
    val shareCacheRequest: List<RemoteFileEntry>? = null,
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
    /** 长按菜单发起单文件重命名时的目标路径，不依赖选区。 */
    private var renameTargetPath: String? = null

    init {
        // 切换 ADB/Fastboot 实现时取消进行中的传输，避免继续操作旧模式的连接。
        viewModelScope.launch {
            AdbRuntime.state
                .map { it.implementation }
                .distinctUntilChanged()
                .drop(1)
                .collect { cancelActiveTasksForRuntimeSwitch() }
        }
    }

    /** 实现模式切换导致连接失效：取消当前与排队任务并提示用户重新连接。 */
    private fun cancelActiveTasksForRuntimeSwitch() {
        if (state.value.tasks.none { it.isActive }) return
        currentTaskJob?.cancel()
        queueJob?.cancel()
        currentTaskJob = null
        queueJob = null
        currentTaskId = null
        state.update { current ->
            current.copy(
                tasks = current.tasks.map { task ->
                    if (task.isActive) {
                        task.copy(
                            status = FileTransferTaskStatus.Canceled,
                            speedBytesPerSecond = 0L,
                            currentFileName = "",
                        )
                    } else {
                        task
                    }
                },
                progressDialogTaskId = null,
                failedDialogTaskId = null,
                operationStatus = OperationStatus.Failed(
                    text = appString(R.string.files_runtime_switched),
                    suggestion = appString(R.string.files_runtime_switched_suggestion),
                ),
            )
        }
    }

    fun refreshAll() {
        loadPane(FilePaneId.Local, state.value.local.path)
        loadPane(FilePaneId.Remote, state.value.remote.path)
    }

    /** 手动刷新：清空该栏选择与滑动锚点，取消粘贴高亮，保留剪贴板内容。 */
    fun refreshPane(pane: FilePaneId) {
        updateSelection(pane, emptySet())
        resetSwipeAnchor()
        state.update { it.copy(pasteArmed = false, operationStatus = OperationStatus.Idle) }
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
        if (state.value.activePane == pane) {
            // 同一栏内的点击/滚动也算“点其它地方”，需要取消粘贴高亮。
            if (state.value.pasteArmed) state.update { it.copy(pasteArmed = false) }
            return
        }
        // 切换焦点不清空已选文件；选择本身按栏独立保存。
        // 传输进行中保留进度状态，避免滑动列表时进度条被清掉。
        val status = state.value.operationStatus
        state.value = state.value.copy(
            activePane = pane,
            pasteArmed = false,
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
                disarmPaste()
                navigatePane(pane, entry.path)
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
        state.value = state.value.copy(operationStatus = OperationStatus.Idle, pasteArmed = false)
        updateSelection(pane, if (entry.path in current) current - entry.path else current + entry.path)
        // 点击属于非滑动选择：下一次滑动不触发区间选择。
        resetSwipeAnchor()
    }

    fun clearSelection() {
        updateSelection(state.value.activePane, emptySet())
        resetSwipeAnchor()
        disarmPaste()
    }

    fun toggleSelectAll() {
        val current = state.value
        val pane = current.activePane
        val entries = current.active.entries
        if (entries.isEmpty()) return
        val selected = current.selectedPaths(pane)
        val allSelected = entries.all { it.path in selected }
        state.value = current.copy(operationStatus = OperationStatus.Idle, pasteArmed = false)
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
        navigatePane(pane, if (pane == FilePaneId.Remote) normalizeRemotePath(parent) else parent)
    }

    /** 让当前焦点栏跳转发存储根目录（/sdcard），不刷新另一栏。 */
    fun jumpToStorageRoot() {
        val pane = state.value.activePane
        updateSelection(pane, emptySet())
        resetSwipeAnchor()
        navigatePane(pane, StorageRoot)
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
        navigatePane(pane, raw)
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

    fun showRenameDialog(entry: RemoteFileEntry? = null) {
        val target = entry ?: state.value.selectedEntries.singleOrNull() ?: run {
            publishStatus(
                OperationStatus.Failed(
                    appString(R.string.files_cannot_rename),
                    appString(R.string.files_select_exactly_one),
                ),
            )
            return
        }
        renameTargetPath = target.path
        state.value = state.value.copy(
            renameDialogVisible = true,
            renameInput = target.name,
            renameError = null,
            operationStatus = OperationStatus.Idle,
        )
    }

    fun dismissRenameDialog() {
        renameTargetPath = null
        state.value = state.value.copy(renameDialogVisible = false, renameError = null)
    }

    fun onRenameInputChanged(value: String) {
        state.value = state.value.copy(renameInput = value, renameError = null)
    }

    fun confirmRename() {
        val targetPath = renameTargetPath
        val entry = state.value.active.entries.firstOrNull { it.path == targetPath }
            ?: state.value.selectedEntries.singleOrNull()
            ?: return
        val newName = state.value.renameInput.trim()
        if (!FileNamePolicy.isValid(newName)) {
            state.value = state.value.copy(renameError = appString(R.string.files_rename_name_invalid))
            return
        }
        if (newName == entry.name) {
            renameTargetPath = null
            state.value = state.value.copy(renameDialogVisible = false)
            return
        }
        val pane = state.value.activePane
        renameTargetPath = null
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
                            updateSelection(FilePaneId.Local, state.value.selectedPaths(FilePaneId.Local) - entry.path)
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
                            updateSelection(FilePaneId.Remote, state.value.selectedPaths(FilePaneId.Remote) - entry.path)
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
        if (entries.isEmpty()) {
            state.value = state.value.copy(pendingDeletePaths = emptySet())
            return
        }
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
        val startBytes = counter.bytesDone
        onProgress(startBytes, entry.name, false)
        // 先写入同目录临时文件，再原子替换目标；失败不会留下半成品或破坏已有文件。
        val staging = withContext(Dispatchers.IO) {
            File.createTempFile(".skyadb-", ".part", localRoot)
        }
        try {
            when (
                val result = adbRepository.pull(entry.path, staging) { transferred, _ ->
                    onProgress(startBytes + transferred, entry.name, false)
                }
            ) {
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

    // ===================== 任务清单：文件管理扩展（历史、菜单、剪贴板、属性、批量重命名、分享） =====================

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private fun formatDateTime(millis: Long?): String {
        if (millis == null || millis <= 0L) return "-"
        return runCatching {
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
                .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
        }.getOrDefault("-")
    }

    private fun formatSizeText(bytes: Long?): String {
        if (bytes == null) return "-"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = -1
        while (value >= 1024.0 && unit < units.lastIndex) {
            value /= 1024.0
            unit++
        }
        return String.format(Locale.US, "%.2f %s", value, units[unit])
    }

    private fun parentOf(path: String): String {
        val parent = File(path).parent ?: if (path.startsWith("/")) "/" else path
        return if (parent.isBlank()) "/" else parent
    }

    private fun navigatePane(pane: FilePaneId, path: String) {
        disarmPaste()
        val current = state.value.pane(pane)
        val normalized = if (pane == FilePaneId.Remote) normalizeRemotePath(path) else path
        if (normalized == current.path) {
            loadPane(pane, normalized)
            return
        }
        updatePane(pane) {
            it.copy(
                historyBack = it.historyBack + it.path,
                historyForward = emptyList(),
            )
        }
        loadPane(pane, normalized)
    }

    fun goBack(pane: FilePaneId = state.value.activePane) {
        val current = state.value.pane(pane)
        val previous = current.historyBack.lastOrNull() ?: return
        updateSelection(pane, emptySet())
        resetSwipeAnchor()
        disarmPaste()
        updatePane(pane) {
            it.copy(
                historyBack = it.historyBack.dropLast(1),
                historyForward = listOf(it.path) + it.historyForward,
            )
        }
        loadPane(pane, previous)
    }

    fun goForward(pane: FilePaneId = state.value.activePane) {
        val current = state.value.pane(pane)
        val next = current.historyForward.firstOrNull() ?: return
        updateSelection(pane, emptySet())
        resetSwipeAnchor()
        disarmPaste()
        updatePane(pane) {
            it.copy(
                historyForward = it.historyForward.drop(1),
                historyBack = it.historyBack + it.path,
            )
        }
        loadPane(pane, next)
    }

    fun disarmPaste() {
        if (state.value.pasteArmed) state.update { it.copy(pasteArmed = false) }
    }

    // ===================== 长按菜单 =====================

    fun openContextMenu(pane: FilePaneId, entry: RemoteFileEntry) {
        setActivePane(pane)
        disarmPaste()
        val current = state.value.pane(pane)
        val selected = state.value.selectedPaths(pane)
        val targets = if (entry.path in selected && selected.isNotEmpty()) {
            current.entries.filter { it.path in selected }
        } else {
            listOf(entry)
        }
        state.update {
            it.copy(
                contextMenu = FileContextMenuState(pane = pane, entry = entry, entries = targets),
                operationStatus = OperationStatus.Idle,
            )
        }
    }

    /** 长按列表空白处：只提供新建文件夹，目标为对应栏的当前目录。 */
    fun openBlankContextMenu(pane: FilePaneId) {
        setActivePane(pane)
        disarmPaste()
        state.update {
            it.copy(
                contextMenu = FileContextMenuState(pane = pane, entry = null, entries = emptyList()),
                operationStatus = OperationStatus.Idle,
            )
        }
    }

    fun dismissContextMenu() {
        state.update { it.copy(contextMenu = null) }
    }

    private fun consumeMenu(): FileContextMenuState? {
        val menu = state.value.contextMenu ?: return null
        state.update { it.copy(contextMenu = null) }
        return menu
    }

    fun menuOpen() {
        val menu = consumeMenu() ?: return
        val target = menu.entry ?: return
        updateSelection(menu.pane, emptySet())
        resetSwipeAnchor()
        if (target.isDirectory) {
            navigatePane(menu.pane, target.path)
        } else if (menu.pane == FilePaneId.Local) {
            showOpenWith(File(target.path))
        } else {
            state.update { it.copy(remoteOpenRequest = RemoteOpenRequest(target)) }
        }
    }

    fun menuTransfer() {
        val menu = consumeMenu() ?: return
        val current = state.value
        val pane = menu.pane
        val entries = menu.entries
        if (entries.isEmpty()) return
        val direction = if (pane == FilePaneId.Local) FileTransferDirection.Upload else FileTransferDirection.Download
        val targetPath = if (pane == FilePaneId.Local) current.remote.path else current.local.path
        val title = if (entries.size == 1) entries.first().name else appString(R.string.files_items_count, entries.size)
        enqueueTask(
            direction = direction,
            title = title,
            entries = entries,
            targetPath = targetPath,
            sourcePane = pane,
            targetPane = if (direction == FileTransferDirection.Upload) FilePaneId.Remote else FilePaneId.Local,
        )
    }

    fun menuDelete() {
        val menu = consumeMenu() ?: return
        state.update { it.copy(pendingDeletePaths = menu.entries.map { it.path }.toSet()) }
    }

    fun menuRename() {
        val menu = consumeMenu() ?: return
        if (menu.entries.size == 1) {
            showRenameDialog(menu.entries.first())
        } else {
            showBatchRenameDialog(menu.entries)
        }
    }

    fun menuAttribute() {
        val menu = consumeMenu() ?: return
        loadAttributes(menu.pane, menu.entries)
    }

    fun menuNewFolder() {
        consumeMenu()
        showNewFolderDialog()
    }

    fun menuCopy() {
        val menu = consumeMenu() ?: return
        startClipboard(menu, move = false)
    }

    fun menuMove() {
        val menu = consumeMenu() ?: return
        startClipboard(menu, move = true)
    }

    private fun startClipboard(menu: FileContextMenuState, move: Boolean) {
        val dir = state.value.pane(menu.pane).path
        state.update {
            it.copy(
                clipboard = FileClipboard(
                    sourcePane = menu.pane,
                    sourceDir = dir,
                    entries = menu.entries,
                    move = move,
                ),
                pasteArmed = false,
                operationStatus = OperationStatus.Idle,
            )
        }
    }

    fun menuShare() {
        val menu = consumeMenu() ?: return
        if (menu.entries.isEmpty() || menu.entries.any { it.isDirectory }) {
            publishStatus(
                OperationStatus.Failed(
                    appString(R.string.files_share_only_files),
                    appString(R.string.files_share_only_files_hint),
                ),
            )
            return
        }
        if (menu.pane == FilePaneId.Local) {
            shareFiles(menu.entries.map { File(it.path) })
        } else {
            state.update { it.copy(shareCacheRequest = menu.entries) }
        }
    }

    // ===================== 粘贴与冲突 =====================

    fun pasteButtonClick() {
        val current = state.value
        val clipboard = current.clipboard ?: return
        if (clipboard.entries.isEmpty()) return
        if (!current.pasteArmed) {
            state.update { it.copy(pasteArmed = true, operationStatus = OperationStatus.Idle) }
            return
        }
        state.update { it.copy(pasteArmed = false) }
        beginPaste(clipboard, current.activePane, current.active.path)
    }

    private suspend fun existingEntryInfo(pane: FilePaneId, dir: String, name: String): Triple<Boolean, Long?, Long?> {
        if (pane == FilePaneId.Local) {
            val file = File(dir, name)
            return if (file.exists()) {
                Triple(true, file.length().takeIf { file.isFile }, file.lastModified().takeIf { it > 0L })
            } else {
                Triple(false, null, null)
            }
        }
        val remoteDir = normalizeRemotePath(dir)
        val entries = if (state.value.remote.path == remoteDir) {
            state.value.remote.entries
        } else {
            when (val result = adbRepository.listFiles(remoteDir)) {
                is AdbOperationResult.Success -> result.data
                is AdbOperationResult.Failure -> emptyList()
            }
        }
        val existing = entries.firstOrNull { it.name == name }
        return if (existing != null) {
            Triple(true, existing.sizeBytes, existing.modifiedMillis)
        } else {
            Triple(false, null, null)
        }
    }

    private fun beginPaste(clipboard: FileClipboard, targetPane: FilePaneId, targetDir: String) {
        viewModelScope.launch {
            val conflicts = mutableListOf<FileConflictItem>()
            for (entry in clipboard.entries) {
                val (exists, size, modified) = existingEntryInfo(targetPane, targetDir, entry.name)
                // 同目录复制同样触发冲突弹窗（即使目标是源自身）。
                if (exists) {
                    conflicts += FileConflictItem(
                        name = entry.name,
                        key = entry.name,
                        pendingModified = entry.modifiedMillis,
                        pendingSize = entry.sizeBytes.takeIf { !entry.isDirectory },
                        existingModified = modified,
                        existingSize = size,
                        isDirectory = entry.isDirectory,
                    )
                }
            }
            val operation = ConflictOperation.Paste(clipboard, targetPane, targetDir)
            if (conflicts.isEmpty()) {
                performPaste(operation)
            } else {
                state.update {
                    it.copy(conflictDialog = ConflictDialogState(operation = operation, items = conflicts))
                }
            }
        }
    }

    fun setConflictChoice(choice: ConflictChoice) {
        state.update { current ->
            val dialog = current.conflictDialog ?: return@update current
            current.copy(conflictDialog = dialog.copy(selected = choice))
        }
    }

    fun setConflictApplyToAll(apply: Boolean) {
        state.update { current ->
            val dialog = current.conflictDialog ?: return@update current
            current.copy(conflictDialog = dialog.copy(applyToAll = apply))
        }
    }

    fun dismissConflict() {
        state.update { it.copy(conflictDialog = null) }
    }

    private fun ConflictOperation.withChoices(entries: List<Pair<String, ConflictChoice>>): ConflictOperation {
        val additions = entries.toMap()
        return when (this) {
            is ConflictOperation.Paste -> copy(choices = choices + additions)
            is ConflictOperation.RenameBatch -> copy(choices = choices + additions)
        }
    }

    fun confirmConflict() {
        val dialog = state.value.conflictDialog ?: return
        val item = dialog.items.getOrNull(dialog.index) ?: run {
            state.update { it.copy(conflictDialog = null) }
            return
        }
        val additions = if (dialog.applyToAll) {
            dialog.items.drop(dialog.index).map { it.key to dialog.selected }
        } else {
            listOf(item.key to dialog.selected)
        }
        val operation = dialog.operation.withChoices(additions)
        if (dialog.index + 1 < dialog.items.size && !dialog.applyToAll) {
            state.update {
                it.copy(
                    conflictDialog = dialog.copy(
                        operation = operation,
                        index = dialog.index + 1,
                        selected = ConflictChoice.Replace,
                        applyToAll = false,
                    ),
                )
            }
        } else {
            state.update { it.copy(conflictDialog = null) }
            when (operation) {
                is ConflictOperation.Paste -> performPaste(operation)
                is ConflictOperation.RenameBatch -> performBatchRename(operation)
            }
        }
    }

    private fun copyLocalRecursive(src: File, dst: File) {
        if (src.isDirectory) {
            if (!dst.exists()) dst.mkdirs()
            src.listFiles()?.forEach { child -> copyLocalRecursive(child, File(dst, child.name)) }
        } else {
            dst.parentFile?.mkdirs()
            src.inputStream().use { input ->
                dst.outputStream().use { output -> input.copyTo(output) }
            }
            runCatching { dst.setLastModified(src.lastModified()) }
        }
    }

    private suspend fun pushLocalEntryToRemote(src: File, dstRemotePath: String) {
        if (src.isDirectory) {
            when (val mk = adbRepository.makeDirectories(dstRemotePath)) {
                is AdbOperationResult.Success -> Unit
                is AdbOperationResult.Failure -> throw TaskFailure(mk.message, mk.suggestion)
            }
            src.listFiles()?.forEach { child ->
                pushLocalEntryToRemote(child, buildRemotePath(dstRemotePath, child.name))
            }
        } else {
            val parent = parentOf(dstRemotePath)
            when (val mk = adbRepository.makeDirectories(parent)) {
                is AdbOperationResult.Success -> Unit
                is AdbOperationResult.Failure -> throw TaskFailure(mk.message, mk.suggestion)
            }
            when (val pushed = adbRepository.push(src, dstRemotePath)) {
                is AdbOperationResult.Success -> Unit
                is AdbOperationResult.Failure -> throw TaskFailure(pushed.message, pushed.suggestion)
            }
        }
    }

    private suspend fun pullRemoteEntryToLocal(remotePath: String, isDirectory: Boolean, dst: File) {
        if (isDirectory) {
            val listed = when (val result = adbRepository.listFiles(remotePath)) {
                is AdbOperationResult.Success -> result.data
                is AdbOperationResult.Failure -> throw TaskFailure(
                    result.message ?: appString(R.string.files_pull_failed, dst.name),
                    result.suggestion ?: appString(R.string.files_operation_failed_hint),
                )
            }
            if (!withContext(Dispatchers.IO) { dst.exists() || dst.mkdirs() }) {
                throw TaskFailure(appString(R.string.files_pull_failed, dst.name), appString(R.string.files_operation_failed_hint))
            }
            for (child in listed) {
                pullRemoteEntryToLocal(child.path, child.isDirectory, File(dst, child.name))
            }
        } else {
            withContext(Dispatchers.IO) { dst.parentFile?.mkdirs() }
            when (val pulled = adbRepository.pull(remotePath, dst)) {
                is AdbOperationResult.Success -> Unit
                is AdbOperationResult.Failure -> throw TaskFailure(pulled.message, pulled.suggestion)
            }
        }
    }

    private suspend fun runRemoteShellOrThrow(command: String) {
        when (val result = adbRepository.runShell(command)) {
            is AdbOperationResult.Success -> {
                if (result.data.exitCode != 0) {
                    throw TaskFailure(
                        result.data.errorOutput.ifBlank { result.data.output }.ifBlank { command },
                        appString(R.string.files_operation_failed_hint),
                    )
                }
            }
            is AdbOperationResult.Failure -> throw TaskFailure(result.message, result.suggestion)
        }
    }

    private suspend fun remoteCommandSuccess(command: String): Boolean {
        val result = adbRepository.runShell(command)
        return result is AdbOperationResult.Success && result.data.exitCode == 0
    }

    private suspend fun remoteExists(path: String): Boolean =
        remoteCommandSuccess("test -e ${shellQuote(path)}")

    private fun buildTargetPath(pane: FilePaneId, dir: String, name: String): String =
        if (pane == FilePaneId.Remote) buildRemotePath(dir, name) else File(dir, name).absolutePath

    private suspend fun pasteTargetExists(pane: FilePaneId, dir: String, name: String): Boolean = when (pane) {
        FilePaneId.Local -> File(dir, name).exists()
        FilePaneId.Remote -> remoteExists(buildRemotePath(dir, name))
    }

    /** 粘贴“保留两个”时生成“名称 (1)”等不冲突名称（扩展名按最后一个点拆分）。 */
    private suspend fun uniquePasteName(
        desired: String,
        isDirectory: Boolean,
        pane: FilePaneId,
        dir: String,
    ): String {
        if (!pasteTargetExists(pane, dir, desired)) return desired
        val dot = desired.lastIndexOf('.')
        val (prefix, suffix) = if (isDirectory || dot <= 0 || dot == desired.length - 1) {
            desired to ""
        } else {
            desired.substring(0, dot) to desired.substring(dot)
        }
        var counter = 1
        while (true) {
            val candidate = "$prefix ($counter)$suffix"
            if (!pasteTargetExists(pane, dir, candidate)) return candidate
            counter++
        }
    }

    private suspend fun resolvePasteName(
        operation: ConflictOperation.Paste,
        entry: RemoteFileEntry,
        choice: ConflictChoice?,
    ): String? {
        val targetPane = operation.targetPane
        val targetDir = operation.targetDir
        val clipboard = operation.clipboard
        val samePath = clipboard.sourcePane == targetPane &&
            entry.path == buildTargetPath(targetPane, targetDir, entry.name)
        val exists = when (targetPane) {
            FilePaneId.Local -> File(targetDir, entry.name).exists()
            FilePaneId.Remote -> remoteExists(buildTargetPath(targetPane, targetDir, entry.name))
        }
        if (!exists) return entry.name
        return when (choice) {
            ConflictChoice.Skip -> null
            ConflictChoice.KeepBoth -> uniquePasteName(entry.name, entry.isDirectory, targetPane, targetDir)
            ConflictChoice.Replace, null -> if (samePath) null else entry.name
        }
    }

    private fun performPaste(operation: ConflictOperation.Paste) {
        state.update {
            it.copy(
                operationStatus = OperationStatus.Running(
                    text = appString(
                        if (operation.clipboard.move) R.string.files_moving_files else R.string.files_copying_files,
                    ),
                ),
            )
        }
        viewModelScope.launch {
            try {
                val clipboard = operation.clipboard
                val targetPane = operation.targetPane
                val targetDir = operation.targetDir
                val renamed = mutableListOf<Pair<RemoteFileEntry, String?>>()
                for (entry in clipboard.entries) {
                    val choice = operation.choices[entry.name]
                    val finalName = resolvePasteName(operation, entry, choice)
                    renamed += entry to finalName
                }
                for ((entry, finalName) in renamed) {
                    if (finalName == null) continue
                    val dstPath = buildTargetPath(targetPane, targetDir, finalName)
                    if (clipboard.sourcePane == targetPane) {
                        // 防止把文件夹粘贴到自身或其子目录中（会导致无限递归）。
                        if (entry.isDirectory) {
                            val source = entry.path.trimEnd('/')
                            val target = targetDir.trimEnd('/')
                            if (target == source || target.startsWith("$source/")) {
                                throw TaskFailure(
                                    appString(R.string.files_paste_into_self, entry.name),
                                    appString(R.string.files_operation_failed_hint),
                                )
                            }
                        }
                        // 同栏：本地文件 API 或设备端 cp/mv。
                        if (targetPane == FilePaneId.Local) {
                            val src = File(entry.path)
                            val dst = File(dstPath)
                            if (src.absolutePath == dst.absolutePath) continue
                            if (!src.exists()) throw TaskFailure(appString(R.string.files_source_missing, entry.name), "")
                            if (clipboard.move && !dst.exists()) {
                                if (!src.renameTo(dst)) {
                                    withContext(Dispatchers.IO) { copyLocalRecursive(src, dst) }
                                    if (!src.deleteRecursively()) throw TaskFailure(appString(R.string.files_move_failed, entry.name), "")
                                }
                            } else {
                                withContext(Dispatchers.IO) { copyLocalRecursive(src, dst) }
                                if (clipboard.move && !src.deleteRecursively()) {
                                    throw TaskFailure(appString(R.string.files_move_failed, entry.name), "")
                                }
                            }
                        } else {
                            val src = entry.path
                            if (src == dstPath) continue
                            val needReplace = remoteExists(dstPath)
                            val command = buildString {
                                if (clipboard.move) {
                                    if (needReplace) {
                                        if (entry.isDirectory) {
                                            append("mkdir -p -- ${shellQuote(dstPath)} && cp -r -- ${shellQuote(src)}/. ${shellQuote(dstPath)}/ && rm -rf -- ${shellQuote(src)}")
                                        } else {
                                            append("mv -f -- ${shellQuote(src)} ${shellQuote(dstPath)}")
                                        }
                                    } else {
                                        append("mv -- ${shellQuote(src)} ${shellQuote(dstPath)}")
                                    }
                                } else {
                                    if (needReplace && entry.isDirectory) {
                                        append("mkdir -p -- ${shellQuote(dstPath)} && cp -r -- ${shellQuote(src)}/. ${shellQuote(dstPath)}/")
                                    } else {
                                        append("cp -r -- ${shellQuote(src)} ${shellQuote(dstPath)}")
                                    }
                                }
                            }
                            runRemoteShellOrThrow(command)
                        }
                    } else {
                        // 跨栏：上传/下载相当于复制，移动时全部成功后再删源。
                        if (clipboard.sourcePane == FilePaneId.Local && targetPane == FilePaneId.Remote) {
                            val src = File(entry.path)
                            if (!src.exists()) throw TaskFailure(appString(R.string.files_source_missing, entry.name), "")
                            pushLocalEntryToRemote(src, dstPath)
                            if (clipboard.move) {
                                if (!withContext(Dispatchers.IO) { src.deleteRecursively() }) {
                                    throw TaskFailure(appString(R.string.files_move_failed, entry.name), "")
                                }
                            }
                        } else {
                            pullRemoteEntryToLocal(entry.path, entry.isDirectory, File(dstPath))
                            if (clipboard.move) {
                                when (val deleted = adbRepository.deleteFile(entry.path, entry.isDirectory)) {
                                    is AdbOperationResult.Success -> Unit
                                    is AdbOperationResult.Failure -> throw TaskFailure(deleted.message, deleted.suggestion)
                                }
                            }
                        }
                    }
                }
                state.update {
                    it.copy(
                        clipboard = null,
                        pasteArmed = false,
                        operationStatus = OperationStatus.Success(appString(R.string.files_paste_success)),
                    )
                }
                updateSelection(targetPane, emptySet())
                loadPane(targetPane, state.value.pane(targetPane).path)
                if (clipboard.sourcePane != targetPane) {
                    loadPane(clipboard.sourcePane, state.value.pane(clipboard.sourcePane).path)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                val (message, suggestion) = if (error is TaskFailure) {
                    (error.message ?: appString(R.string.files_paste_failed)) to (error.suggestion ?: "")
                } else {
                    (error.message ?: appString(R.string.files_paste_failed)) to ""
                }
                publishStatus(OperationStatus.Failed(message, suggestion))
            }
        }
    }

    // ===================== 属性 =====================

    private fun formatModePermission(mode: Int): String {
        val chars = CharArray(10) { '-' }
        chars[0] = if (OsConstants.S_ISDIR(mode)) 'd' else if (OsConstants.S_ISLNK(mode)) 'l' else '-'
        val triplets = listOf(
            Triple(OsConstants.S_IRUSR, OsConstants.S_IWUSR, OsConstants.S_IXUSR),
            Triple(OsConstants.S_IRGRP, OsConstants.S_IWGRP, OsConstants.S_IXGRP),
            Triple(OsConstants.S_IROTH, OsConstants.S_IWOTH, OsConstants.S_IXOTH),
        )
        triplets.forEachIndexed { index, (read, write, execute) ->
            val offset = 1 + index * 3
            chars[offset] = if (mode and read != 0) 'r' else '-'
            chars[offset + 1] = if (mode and write != 0) 'w' else '-'
            chars[offset + 2] = if (mode and execute != 0) 'x' else '-'
        }
        if (mode and OsConstants.S_ISUID != 0) {
            chars[3] = if (chars[3] == 'x') 's' else 'S'
        }
        if (mode and OsConstants.S_ISGID != 0) {
            chars[6] = if (chars[6] == 'x') 's' else 'S'
        }
        if (mode and OsConstants.S_ISVTX != 0) {
            chars[9] = if (chars[9] == 'x') 't' else 'T'
        }
        return String(chars)
    }

    private fun localDirectorySize(dir: File): Long? = runCatching {
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        total
    }.getOrNull()

    private suspend fun remoteDirectorySize(path: String): Long? {
        val result = adbRepository.runShell("du -sk -- ${shellQuote(path)} 2>/dev/null")
        if (result !is AdbOperationResult.Success || result.data.exitCode != 0) return null
        val kb = result.data.output.trim().lineSequence().firstOrNull()?.trim()
            ?.split(Regex("\\s+"))?.firstOrNull()?.toLongOrNull()
        return kb?.times(1024L)
    }

    fun dismissAttributeDialog() {
        state.update { it.copy(attributeDialog = null) }
    }

    private fun loadAttributes(pane: FilePaneId, entries: List<RemoteFileEntry>, message: String? = null) {
        if (entries.isEmpty()) return
        if (entries.size > 1) {
            loadSummaryAttributes(pane, entries, message)
            return
        }
        val entry = entries.first()
        state.update {
            it.copy(
                attributeDialog = AttributeDialogState(pane = pane, entries = entries, loading = true, message = message),
            )
        }
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                if (pane == FilePaneId.Local) {
                    val file = File(entry.path)
                    var permission = "-"
                    var octal = ""
                    var owner = "-"
                    var group = "-"
                    runCatching {
                        val stat = Os.stat(file.absolutePath)
                        permission = formatModePermission(stat.st_mode)
                        octal = (stat.st_mode and 0xFFF).toString(8).padStart(3, '0')
                        owner = stat.st_uid.toString()
                        group = stat.st_gid.toString()
                    }
                    val size = if (file.isDirectory) localDirectorySize(file) else file.length()
                    AttributeDialogState(
                        pane = pane,
                        entries = entries,
                        loading = false,
                        name = file.name,
                        directory = file.parent ?: "/",
                        type = if (file.isDirectory) appString(R.string.files_attr_type_directory) else appString(R.string.files_attr_type_file),
                        sizeText = formatSizeText(size),
                        modifiedText = formatDateTime(file.lastModified().takeIf { it > 0L }),
                        permission = permission,
                        octalPermission = octal,
                        owner = owner,
                        group = group,
                        message = message,
                    )
                } else {
                    val path = entry.path
                    val statResult = adbRepository.runShell("stat -c '%A|%a|%U|%G|%s|%Y' -- ${shellQuote(path)}")
                    var permission = "-"
                    var octal = ""
                    var owner = "-"
                    var group = "-"
                    var size: Long? = entry.sizeBytes.takeIf { !entry.isDirectory }
                    var modified: Long? = null
                    var type = if (entry.isDirectory) appString(R.string.files_attr_type_directory) else appString(R.string.files_attr_type_file)
                    var error: String? = null
                    if (statResult is AdbOperationResult.Success && statResult.data.exitCode == 0 && statResult.data.output.isNotBlank()) {
                        val parts = statResult.data.output.trim().lineSequence().first().split('|', limit = 6)
                        if (parts.size >= 6) {
                            val modeText = parts[0].trim()
                            permission = modeText
                            octal = parts[1].trim()
                            owner = parts[2].trim()
                            group = parts[3].trim()
                            size = parts[4].trim().toLongOrNull()
                            modified = parts[5].trim().toLongOrNull()?.times(1000L)
                            if (modeText.startsWith("d")) type = appString(R.string.files_attr_type_directory)
                        }
                    } else {
                        val lsResult = adbRepository.runShell("ls -ld -- ${shellQuote(path)}")
                        if (lsResult is AdbOperationResult.Success && lsResult.data.exitCode == 0) {
                            val fields = lsResult.data.output.trim().lineSequence().first().split(Regex("\\s+"))
                            if (fields.size >= 9) {
                                permission = fields[0]
                                owner = fields[2]
                                group = fields[3]
                                size = fields[4].toLongOrNull() ?: size
                                if (fields[0].startsWith("d")) type = appString(R.string.files_attr_type_directory)
                            }
                        } else {
                            error = appString(R.string.files_attr_load_failed)
                        }
                    }
                    if (entry.isDirectory) {
                        size = remoteDirectorySize(path)
                    }
                    AttributeDialogState(
                        pane = pane,
                        entries = entries,
                        loading = false,
                        name = entry.name,
                        directory = parentOf(path),
                        type = type,
                        sizeText = formatSizeText(size),
                        modifiedText = formatDateTime(modified ?: entry.modifiedMillis),
                        permission = permission,
                        octalPermission = octal,
                        owner = owner,
                        group = group,
                        error = error,
                        message = message,
                    )
                }
            }
            state.update { current ->
                val dialog = current.attributeDialog
                if (dialog != null && dialog.entries == entries && dialog.pane == pane) {
                    current.copy(attributeDialog = info.copy(message = info.message ?: dialog.message))
                } else {
                    current
                }
            }
        }
    }

    private fun loadSummaryAttributes(pane: FilePaneId, entries: List<RemoteFileEntry>, message: String?) {
        state.update {
            it.copy(
                attributeDialog = AttributeDialogState(
                    pane = pane,
                    entries = entries,
                    loading = true,
                    summary = true,
                    message = message,
                ),
            )
        }
        viewModelScope.launch {
            val totalSize = withContext(Dispatchers.IO) {
                var total = 0L
                var failed = false
                for (entry in entries) {
                    if (entry.isDirectory) {
                        if (pane == FilePaneId.Local) {
                            localDirectorySize(File(entry.path))?.let { total += it } ?: run { failed = true }
                        } else {
                            remoteDirectorySize(entry.path)?.let { total += it } ?: run { failed = true }
                        }
                    } else {
                        total += entry.sizeBytes.coerceAtLeast(0L)
                    }
                }
                if (failed) null else total
            }
            state.update { current ->
                val dialog = current.attributeDialog
                if (dialog != null && dialog.entries == entries && dialog.pane == pane) {
                    current.copy(
                        attributeDialog = dialog.copy(
                            loading = false,
                            summary = true,
                            totalSizeBytes = totalSize,
                            sizeText = formatSizeText(totalSize),
                            fileCount = entries.count { !it.isDirectory },
                            directoryCount = entries.count { it.isDirectory },
                            message = message ?: dialog.message,
                        ),
                    )
                } else {
                    current
                }
            }
        }
    }

    fun startEditAttribute(field: AttributeEditField) {
        state.update { current ->
            val dialog = current.attributeDialog ?: return@update current
            val currentValue = when (field) {
                AttributeEditField.Owner -> dialog.owner
                AttributeEditField.Group -> dialog.group
                AttributeEditField.Permission -> dialog.octalPermission
            }
            current.copy(
                attributeDialog = dialog.copy(
                    editing = field,
                    editInput = currentValue.takeUnless { it == "-" }.orEmpty(),
                    editError = null,
                    message = null,
                ),
            )
        }
    }

    fun onAttributeEditInputChanged(value: String) {
        state.update { current ->
            val dialog = current.attributeDialog ?: return@update current
            current.copy(attributeDialog = dialog.copy(editInput = value, editError = null))
        }
    }

    fun dismissAttributeEdit() {
        state.update { current ->
            val dialog = current.attributeDialog ?: return@update current
            current.copy(attributeDialog = dialog.copy(editing = null, editInput = "", editError = null))
        }
    }

    fun confirmAttributeEdit() {
        val dialog = state.value.attributeDialog ?: return
        val field = dialog.editing ?: return
        val value = dialog.editInput.trim()
        if (value.isEmpty() || !value.matches(Regex("[A-Za-z0-9_.][A-Za-z0-9_.-]*"))) {
            state.update { current ->
                val d = current.attributeDialog ?: return@update current
                current.copy(attributeDialog = d.copy(editError = appString(R.string.files_attr_edit_invalid)))
            }
            return
        }
        val entry = dialog.entries.firstOrNull() ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                if (dialog.pane == FilePaneId.Local) {
                    Result.failure<Unit>(IllegalStateException(appString(R.string.files_attr_local_chown_unsupported)))
                } else {
                    val command = if (field == AttributeEditField.Owner) {
                        "chown -- ${shellQuote(value)} ${shellQuote(entry.path)}"
                    } else {
                        "chgrp -- ${shellQuote(value)} ${shellQuote(entry.path)}"
                    }
                    runCatching { runRemoteShellOrThrow(command) }
                }
            }
            result.fold(
                onSuccess = {
                    state.update { it.copy(attributeDialog = null) }
                    loadAttributes(dialog.pane, dialog.entries, message = appString(R.string.files_attr_update_success))
                },
                onFailure = { error ->
                    state.update { current ->
                        val d = current.attributeDialog ?: return@update current
                        current.copy(
                            attributeDialog = d.copy(
                                editing = null,
                                editError = null,
                                message = null,
                                error = error.message ?: appString(R.string.files_attr_update_failed),
                            ),
                        )
                    }
                },
            )
        }
    }

    fun openPermissionEditor() {
        state.update { current ->
            val dialog = current.attributeDialog ?: return@update current
            current.copy(attributeDialog = dialog.copy(permissionEditorVisible = true, message = null, editError = null))
        }
    }

    fun dismissPermissionEditor() {
        state.update { current ->
            val dialog = current.attributeDialog ?: return@update current
            current.copy(attributeDialog = dialog.copy(permissionEditorVisible = false))
        }
    }

    fun confirmPermissionEdit(octal: String) {
        val dialog = state.value.attributeDialog ?: return
        val entry = dialog.entries.firstOrNull() ?: return
        val normalized = octal.trim()
        if (!normalized.matches(Regex("[0-7]{3,4}"))) {
            state.update { current ->
                val d = current.attributeDialog ?: return@update current
                current.copy(attributeDialog = d.copy(permissionEditorVisible = false, editError = appString(R.string.files_attr_octal_invalid)))
            }
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    if (dialog.pane == FilePaneId.Local) {
                        Os.chmod(entry.path, normalized.toInt(8))
                    } else {
                        runRemoteShellOrThrow("chmod ${normalized} -- ${shellQuote(entry.path)}")
                    }
                }
            }
            result.fold(
                onSuccess = {
                    state.update { it.copy(attributeDialog = null) }
                    loadAttributes(dialog.pane, dialog.entries, message = appString(R.string.files_attr_update_success))
                },
                onFailure = { error ->
                    state.update { current ->
                        val d = current.attributeDialog ?: return@update current
                        current.copy(
                            attributeDialog = d.copy(
                                permissionEditorVisible = false,
                                editError = null,
                                message = null,
                                error = error.message ?: appString(R.string.files_attr_update_failed),
                            ),
                        )
                    }
                },
            )
        }
    }

    fun copyAttributeText() {
        val dialog = state.value.attributeDialog ?: return
        val text = if (dialog.summary) {
            listOf(
                appString(R.string.files_attr_summary),
                "${appString(R.string.files_attr_count)}: ${dialog.entries.size}",
                "${appString(R.string.files_attr_files_count)}: ${dialog.fileCount}",
                "${appString(R.string.files_attr_dirs_count)}: ${dialog.directoryCount}",
                "${appString(R.string.files_attr_total_size)}: ${formatSizeText(dialog.totalSizeBytes)}",
                "${appString(R.string.files_attr_directory)}: ${state.value.pane(dialog.pane).path}",
            ).joinToString("\n")
        } else {
            listOf(
                "${appString(R.string.files_attr_name)}: ${dialog.name}",
                "${appString(R.string.files_attr_directory)}: ${dialog.directory}",
                "${appString(R.string.files_attr_type)}: ${dialog.type}",
                "${appString(R.string.files_attr_size)}: ${dialog.sizeText}",
                "${appString(R.string.files_attr_modified)}: ${dialog.modifiedText}",
                "${appString(R.string.files_attr_permission)}: ${dialog.permission}",
                "${appString(R.string.files_attr_owner)}: ${dialog.owner}",
                "${appString(R.string.files_attr_group)}: ${dialog.group}",
            ).joinToString("\n")
        }
        runCatching {
            val manager = AppServices.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            manager.setPrimaryClip(ClipData.newPlainText(dialog.name.ifBlank { appString(R.string.files_attr_summary) }, text))
        }
        state.update { current ->
            val d = current.attributeDialog ?: return@update current
            current.copy(attributeDialog = d.copy(message = appString(R.string.files_attr_copied)))
        }
    }

    // ===================== 批量重命名 =====================

    fun dismissBatchRenameDialog() {
        state.update { it.copy(batchRename = null) }
    }

    private fun updateBatchRename(transform: (BatchRenameUiState) -> BatchRenameUiState) {
        state.update { current ->
            val batch = current.batchRename ?: return@update current
            current.copy(batchRename = transform(batch))
        }
    }

    private fun showBatchRenameDialog(entries: List<RemoteFileEntry>) {
        state.update {
            it.copy(batchRename = BatchRenameUiState(entries = entries), operationStatus = OperationStatus.Idle)
        }
    }

    fun onBatchTemplateChanged(value: String) = updateBatchRename { it.copy(options = it.options.copy(template = value), previews = emptyList(), error = null) }

    fun onBatchFindChanged(value: String) = updateBatchRename { it.copy(options = it.options.copy(find = value), previews = emptyList(), error = null) }

    fun onBatchReplaceChanged(value: String) = updateBatchRename { it.copy(options = it.options.copy(replace = value), previews = emptyList(), error = null) }

    fun onBatchRegexChanged(value: Boolean) = updateBatchRename { it.copy(options = it.options.copy(useRegex = value), previews = emptyList(), error = null) }

    fun openBatchTimeDialog() = updateBatchRename { it.copy(timeDialogVisible = true, error = null) }

    fun dismissBatchTimeDialog() = updateBatchRename { it.copy(timeDialogVisible = false) }

    fun confirmBatchTimePattern(pattern: String) {
        val trimmed = pattern.trim()
        if (!BatchRenameRules.validateTimePattern(trimmed)) {
            updateBatchRename { it.copy(error = appString(R.string.files_batch_time_invalid), timeDialogVisible = false) }
            return
        }
        updateBatchRename { it.copy(timePattern = trimmed, timeDialogVisible = false, previews = emptyList(), error = null) }
    }

    fun openTimeDoc() = updateBatchRename { it.copy(timeDocVisible = true) }

    fun dismissTimeDoc() = updateBatchRename { it.copy(timeDocVisible = false) }

    private fun buildBatchItems(): List<Pair<RemoteFileEntry, BatchRenamePreview>> {
        val batch = state.value.batchRename ?: return emptyList()
        val entries = batch.entries.ifEmpty { state.value.selectedEntries }
        return entries.mapIndexed { index, entry ->
            val item = BatchRenameItem(
                originalName = entry.name,
                isDirectory = entry.isDirectory,
                modifiedMillis = entry.modifiedMillis,
            )
            entry to BatchRenameRules.buildNewName(item, index, batch.options, batch.timePattern)
        }
    }

    fun previewBatchRename() {
        val built = buildBatchItems()
        if (built.isEmpty()) return
        val invalid = built.firstOrNull { !it.second.valid }?.second
        if (invalid != null) {
            updateBatchRename {
                it.copy(error = batchPreviewError(invalid), previews = built.map { pair -> pair.second }, previewVisible = false)
            }
            return
        }
        updateBatchRename {
            it.copy(previews = built.map { pair -> pair.second }, previewVisible = true, error = null)
        }
    }

    private fun batchPreviewError(preview: BatchRenamePreview): String = when (preview.error) {
        "empty" -> appString(R.string.files_batch_error_empty, preview.originalName)
        "invalid" -> appString(R.string.files_batch_error_invalid, preview.originalName, preview.newName)
        "regex" -> appString(R.string.files_batch_error_regex)
        "time" -> appString(R.string.files_batch_time_invalid)
        else -> preview.error ?: appString(R.string.files_batch_error_invalid, preview.originalName, preview.newName)
    }

    fun dismissBatchRenamePreview() = updateBatchRename { it.copy(previewVisible = false) }

    fun confirmBatchRename() {
        val built = buildBatchItems()
        val invalid = built.firstOrNull { !it.second.valid }?.second
        if (invalid != null) {
            updateBatchRename { it.copy(previewVisible = false, error = batchPreviewError(invalid)) }
            return
        }
        val pane = state.value.activePane
        val results = built.map { it.first to it.second.newName }.filter { it.first.name != it.second }
        if (results.isEmpty()) {
            updateBatchRename { it.copy(previewVisible = false, error = appString(R.string.files_batch_no_change)) }
            return
        }
        viewModelScope.launch {
            val entries = state.value.pane(pane).entries
            val movingNames = results.map { it.first.name }.toSet()
            // 同批会被改走的名字不算冲突（执行时采用两阶段临时名）。
            val stationaryNames = entries.map { it.name }.filter { it !in movingNames }.toSet()
            val produced = mutableSetOf<String>()
            val conflicts = mutableListOf<FileConflictItem>()
            for ((entry, desired) in results) {
                val conflict = desired in stationaryNames || desired in produced
                if (conflict) {
                    val existing = entries.firstOrNull { it.name == desired }
                    conflicts += FileConflictItem(
                        name = desired,
                        key = entry.path,
                        pendingModified = entry.modifiedMillis,
                        pendingSize = entry.sizeBytes.takeIf { !entry.isDirectory },
                        existingModified = existing?.modifiedMillis,
                        existingSize = existing?.sizeBytes,
                        isDirectory = entry.isDirectory,
                    )
                }
                produced += desired
            }
            val operation = ConflictOperation.RenameBatch(pane = pane, results = results, choices = emptyMap())
            if (conflicts.isEmpty()) {
                performBatchRename(operation)
            } else {
                state.update {
                    it.copy(conflictDialog = ConflictDialogState(operation = operation, items = conflicts))
                }
            }
        }
    }

    private suspend fun renamePathInPane(pane: FilePaneId, path: String, newName: String, displayName: String) {
        if (pane == FilePaneId.Local) {
            withContext(Dispatchers.IO) {
                val src = File(path)
                val dst = File(src.parentFile, newName)
                if (!src.renameTo(dst)) {
                    throw TaskFailure(appString(R.string.files_batch_rename_item_failed, displayName), "")
                }
            }
        } else {
            when (val renamed = adbRepository.renameFile(path, newName)) {
                is AdbOperationResult.Success -> Unit
                is AdbOperationResult.Failure -> throw TaskFailure(
                    renamed.message ?: appString(R.string.files_batch_rename_item_failed, displayName),
                    renamed.suggestion,
                )
            }
        }
    }

    private fun performBatchRename(operation: ConflictOperation.RenameBatch) {
        state.update {
            it.copy(operationStatus = OperationStatus.Running(text = appString(R.string.files_batch_renaming)))
        }
        viewModelScope.launch {
            try {
                val pane = operation.pane
                val dir = state.value.pane(pane).path
                val entries = state.value.pane(pane).entries
                val movingNames = operation.results.map { it.first.name }.toSet()
                val used = entries.map { it.name }.filter { it !in movingNames }.toMutableSet()
                val tempPaths = linkedMapOf<RemoteFileEntry, String>()
                val usedTempNames = entries.map { it.name }.toMutableSet()
                val stamp = SystemClock.elapsedRealtime()

                // 第一阶段：全部改到同目录临时名，避免同批互换名称时相互覆盖。
                try {
                    operation.results.forEachIndexed { index, (entry, _) ->
                        var tempName = ".skyadb_rn_${stamp}_$index"
                        while (tempName in usedTempNames) tempName = "_$tempName"
                        usedTempNames += tempName
                        renamePathInPane(pane, entry.path, tempName, entry.name)
                        tempPaths[entry] = buildTargetPath(pane, dir, tempName)
                    }
                } catch (error: Throwable) {
                    // 回滚已经改名的项。
                    for ((entry, tempPath) in tempPaths) {
                        runCatching { renamePathInPane(pane, tempPath, entry.name, entry.name) }
                    }
                    throw error
                }

                // 第二阶段：写入最终名称并按冲突策略处理；记录仍处于临时名的项以便失败时回滚。
                val pending = tempPaths.entries.associate { it.key to it.value }.toMutableMap()
                try {
                    for ((entry, desired0) in operation.results) {
                        val tempPath = pending[entry] ?: continue
                        var desired = desired0
                        val choice = operation.choices[entry.path]
                        if (desired in used) {
                            when (choice) {
                                ConflictChoice.Skip -> {
                                    renamePathInPane(pane, tempPath, entry.name, entry.name)
                                    pending.remove(entry)
                                    used += entry.name
                                    continue
                                }
                                ConflictChoice.Replace -> {
                                    val targetPath = buildTargetPath(pane, dir, desired)
                                    if (pane == FilePaneId.Local) {
                                        withContext(Dispatchers.IO) { File(targetPath).deleteRecursively() }
                                    } else {
                                        runRemoteShellOrThrow("rm -rf -- ${shellQuote(targetPath)}")
                                    }
                                    used.remove(desired)
                                }
                                ConflictChoice.KeepBoth, null -> {
                                    desired = BatchRenameRules.uniqueName(desired, entry.isDirectory) { it in used }
                                }
                            }
                        }
                        renamePathInPane(pane, tempPath, desired, entry.name)
                        pending.remove(entry)
                        used += desired
                    }
                } catch (error: Throwable) {
                    // 尽量把尚未完成的临时名改回原名，避免留下 .skyadb_rn_ 临时文件。
                    for ((entry, tempPath) in pending) {
                        runCatching { renamePathInPane(pane, tempPath, entry.name, entry.name) }
                    }
                    throw error
                }
                state.update {
                    it.copy(
                        batchRename = null,
                        conflictDialog = null,
                        operationStatus = OperationStatus.Success(appString(R.string.files_batch_rename_success)),
                    )
                }
                val oldPaths = operation.results.map { it.first.path }.toSet()
                updateSelection(pane, state.value.selectedPaths(pane) - oldPaths)
                resetSwipeAnchor()
                loadPane(pane, dir)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                val (message, suggestion) = if (error is TaskFailure) {
                    (error.message ?: appString(R.string.files_batch_rename_failed)) to (error.suggestion ?: "")
                } else {
                    (error.message ?: appString(R.string.files_batch_rename_failed)) to ""
                }
                publishStatus(OperationStatus.Failed(message, suggestion))
            }
        }
    }

    // ===================== 分享 =====================

    fun dismissShareCacheRequest() {
        state.update { it.copy(shareCacheRequest = null) }
    }

    fun confirmShareCache() {
        val request = state.value.shareCacheRequest ?: return
        state.update {
            it.copy(
                shareCacheRequest = null,
                operationStatus = OperationStatus.Running(
                    text = appString(R.string.files_caching_for_share),
                    progress = 0f,
                ),
            )
        }
        viewModelScope.launch {
            try {
                val dir = File(AppServices.context.cacheDir, "shares")
                val files = withContext(Dispatchers.IO) {
                    dir.mkdirs()
                    request.map { entry ->
                        val dest = File(dir, entry.name)
                        dest.delete()
                        dest
                    }
                }
                val total = request.size
                request.forEachIndexed { index, entry ->
                    val progress = index.toFloat() / total.toFloat()
                    state.update {
                        it.copy(
                            operationStatus = OperationStatus.Running(
                                text = appString(R.string.files_caching_for_share_progress, index + 1, total, entry.name),
                                progress = progress,
                            ),
                        )
                    }
                    when (val result = adbRepository.pull(entry.path, files[index])) {
                        is AdbOperationResult.Success -> Unit
                        is AdbOperationResult.Failure -> throw TaskFailure(result.message, result.suggestion)
                    }
                    val doneProgress = (index + 1).toFloat() / total.toFloat()
                    state.update {
                        it.copy(
                            operationStatus = OperationStatus.Running(
                                text = appString(R.string.files_caching_for_share_progress, index + 1, total, entry.name),
                                progress = doneProgress,
                            ),
                        )
                    }
                }
                state.update { it.copy(operationStatus = OperationStatus.Idle) }
                shareFiles(files)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                val message = if (error is TaskFailure) {
                    error.message ?: appString(R.string.files_share_failed)
                } else {
                    error.message ?: appString(R.string.files_share_failed)
                }
                publishStatus(OperationStatus.Failed(message, ""))
            }
        }
    }

    /** 通过系统分享面板分享指定缓存/本地文件。 */
    fun shareFiles(files: List<File>) {
        val existing = files.filter { it.isFile }
        if (existing.isEmpty()) {
            publishStatus(OperationStatus.Failed(appString(R.string.files_share_failed), ""))
            return
        }
        val context = AppServices.context
        runCatching {
            val uris = existing.map { file ->
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = guessMimeType(existing.first())
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    clipData = ClipData.newUri(context.contentResolver, existing.first().name, uris.first())
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                    val clip = ClipData.newUri(context.contentResolver, "files", uris.first())
                    uris.drop(1).forEach { uri -> clip.addItem(ClipData.Item(uri)) }
                    clipData = clip
                }
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { error ->
            publishStatus(OperationStatus.Failed(error.message ?: appString(R.string.files_share_failed), ""))
        }
    }

    /** 打开方式弹窗左下角“调用系统打开”：用系统打开方式选择器打开当前文件，不发送分享。 */
    fun openCurrentWithSystem() {
        val request = state.value.openWithRequest ?: return
        val file = File(request.filePath)
        if (!file.isFile) {
            publishStatus(OperationStatus.Failed(appString(R.string.files_open_failed), appString(R.string.files_local_file_missing, file.name)))
            return
        }
        val context = AppServices.context
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, request.mimeType)
                clipData = ClipData.newUri(context.contentResolver, file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { error ->
            publishStatus(OperationStatus.Failed(appString(R.string.files_open_failed), error.message ?: appString(R.string.files_open_no_app_hint)))
        }
        state.update { it.copy(openWithRequest = null) }
    }

}
