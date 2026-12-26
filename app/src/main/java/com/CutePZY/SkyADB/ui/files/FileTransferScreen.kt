package com.CutePZY.SkyADB.ui.files

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.model.RemoteFileEntry
import com.CutePZY.SkyADB.ui.components.AppTopBar
import com.CutePZY.SkyADB.ui.theme.AdbManagerTheme
import com.CutePZY.SkyADB.ui.theme.AppDimens
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.launch
private val FileMotion = tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)
private val FileMotionDp = tween<androidx.compose.ui.unit.Dp>(durationMillis = 180, easing = FastOutSlowInEasing)
private val RowHeight = 44.dp
private val BottomBarHeight = 48.dp
private val IconSize = 22.dp
private val PullRefreshThreshold = 64.dp
private val SwipeSelectThreshold = 40.dp
private val RowSwipeMaxShift = 48.dp

@Composable
fun FileTransferScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    viewModel: FileTransferViewModel = viewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.onStoragePermissionResult()
    }

    fun openAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            permissionLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                ),
            )
        }
    }

    // 快捷操作入口（上传/拉取）指定的默认激活侧栏，仅首次进入时生效一次。
    val initialPane = remember { FilesLaunchIntent.consume() }
    LaunchedEffect(Unit) {
        if (initialPane != null) {
            viewModel.setActivePane(initialPane)
        }
        viewModel.onStoragePermissionResult()
        viewModel.refreshAll()
        // Android 11+ 进入文件管理且尚未获得“所有文件访问权限”时，自动打开系统授权页。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            viewModel.uiState.value.needsStoragePermission
        ) {
            openAllFilesAccessSettings()
        }
    }

    FileManagerContent(
        uiState = uiState,
        bottomPadding = bottomPadding,
        onBackClick = onBackClick,
        onRefreshPane = viewModel::refreshPane,
        onGoUpClick = { viewModel.goUp() },
        onGoUpPane = viewModel::goUp,
        onJumpToRoot = viewModel::jumpToStorageRoot,
        onTransferClick = viewModel::transferSelected,
        onToggleSelectAll = viewModel::toggleSelectAll,
        onClearSelection = viewModel::clearSelection,
        onHideProgress = viewModel::hideProgressDialog,
        onDismissFailed = viewModel::dismissFailedDialog,
        onRetryTask = viewModel::retryTask,
        onCancelTask = viewModel::cancelTask,
        onShowTaskProgress = viewModel::showTaskProgress,
        onOpenTaskList = viewModel::openTaskList,
        onDismissTaskList = viewModel::dismissTaskList,
        onClearFinishedTasks = viewModel::clearFinishedTasks,
        onDismissOpenWith = viewModel::dismissOpenWith,
        onChooseOpenWithApp = viewModel::chooseOpenWithApp,
        onDismissRemoteOpen = viewModel::dismissRemoteOpen,
        onConfirmRemoteOpen = viewModel::confirmRemoteOpen,
        onNewFolderClick = viewModel::showNewFolderDialog,
        onRenameClick = viewModel::showRenameDialog,
        onPathClick = viewModel::showJumpDialog,
        onActivatePane = viewModel::setActivePane,
        onEntryClick = viewModel::handleEntryClick,
        onSwipeSelect = viewModel::swipeSelect,
        onDeleteEntry = viewModel::requestDelete,
        onCancelDelete = viewModel::cancelDelete,
        onConfirmDelete = viewModel::confirmDelete,
        onDismissNewFolder = viewModel::dismissNewFolderDialog,
        onCreateFolder = viewModel::createFolder,
        onDismissRename = viewModel::dismissRenameDialog,
        onRenameInputChanged = viewModel::onRenameInputChanged,
        onConfirmRename = viewModel::confirmRename,
        onDismissJump = viewModel::dismissJumpDialog,
        onJumpInputChanged = viewModel::onJumpInputChanged,
        onConfirmJump = viewModel::confirmJump,
        onRequestStoragePermission = { openAllFilesAccessSettings() },
        onGoBack = viewModel::goBack,
        onGoForward = viewModel::goForward,
        onPasteClick = viewModel::pasteButtonClick,
        onDisarmPaste = viewModel::disarmPaste,
        onOpenContextMenu = viewModel::openContextMenu,
        onOpenBlankContextMenu = viewModel::openBlankContextMenu,
        onDismissContextMenu = viewModel::dismissContextMenu,
        onMenuOpen = viewModel::menuOpen,
        onMenuTransfer = viewModel::menuTransfer,
        onMenuDelete = viewModel::menuDelete,
        onMenuRename = viewModel::menuRename,
        onMenuAttribute = viewModel::menuAttribute,
        onMenuNewFolder = viewModel::menuNewFolder,
        onMenuCopy = viewModel::menuCopy,
        onMenuMove = viewModel::menuMove,
        onMenuShare = viewModel::menuShare,
        onDismissAttribute = viewModel::dismissAttributeDialog,
        onCopyAttributeText = viewModel::copyAttributeText,
        onEditAttributeField = viewModel::startEditAttribute,
        onOpenPermissionEditor = viewModel::openPermissionEditor,
        onAttributeEditInputChanged = viewModel::onAttributeEditInputChanged,
        onDismissAttributeEdit = viewModel::dismissAttributeEdit,
        onConfirmAttributeEdit = viewModel::confirmAttributeEdit,
        onDismissPermissionEditor = viewModel::dismissPermissionEditor,
        onConfirmPermissionEdit = viewModel::confirmPermissionEdit,
        onConflictChoice = viewModel::setConflictChoice,
        onConflictApplyAll = viewModel::setConflictApplyToAll,
        onDismissConflict = viewModel::dismissConflict,
        onConfirmConflict = viewModel::confirmConflict,
        onDismissBatchRename = viewModel::dismissBatchRenameDialog,
        onBatchTemplateChanged = viewModel::onBatchTemplateChanged,
        onBatchFindChanged = viewModel::onBatchFindChanged,
        onBatchReplaceChanged = viewModel::onBatchReplaceChanged,
        onBatchRegexChanged = viewModel::onBatchRegexChanged,
        onOpenBatchTime = viewModel::openBatchTimeDialog,
        onDismissBatchTime = viewModel::dismissBatchTimeDialog,
        onOpenTimeDoc = viewModel::openTimeDoc,
        onDismissTimeDoc = viewModel::dismissTimeDoc,
        onConfirmBatchTime = viewModel::confirmBatchTimePattern,
        onPreviewBatchRename = viewModel::previewBatchRename,
        onDismissBatchPreview = viewModel::dismissBatchRenamePreview,
        onConfirmBatchRename = viewModel::confirmBatchRename,
        onDismissShareCache = viewModel::dismissShareCacheRequest,
        onConfirmShareCache = viewModel::confirmShareCache,
        onOpenCurrentWithSystem = viewModel::openCurrentWithSystem,
    )
}

@Composable
private fun FileManagerContent(
    uiState: FileTransferUiState,
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    onRefreshPane: (FilePaneId) -> Unit,
    onGoUpClick: () -> Unit,
    onGoUpPane: (FilePaneId) -> Unit,
    onJumpToRoot: () -> Unit,
    onTransferClick: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onNewFolderClick: () -> Unit,
    onRenameClick: () -> Unit,
    onPathClick: () -> Unit,
    onActivatePane: (FilePaneId) -> Unit,
    onEntryClick: (FilePaneId, RemoteFileEntry) -> Unit,
    onSwipeSelect: (FilePaneId, RemoteFileEntry) -> Unit,
    onDeleteEntry: (FilePaneId, RemoteFileEntry) -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissNewFolder: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onDismissRename: () -> Unit,
    onRenameInputChanged: (String) -> Unit,
    onConfirmRename: () -> Unit,
    onDismissJump: () -> Unit,
    onJumpInputChanged: (String) -> Unit,
    onConfirmJump: () -> Unit,
    onRequestStoragePermission: () -> Unit,
    onHideProgress: () -> Unit = {},
    onDismissFailed: () -> Unit = {},
    onRetryTask: (Long) -> Unit = {},
    onCancelTask: (Long) -> Unit = {},
    onShowTaskProgress: (Long) -> Unit = {},
    onOpenTaskList: () -> Unit = {},
    onDismissTaskList: () -> Unit = {},
    onClearFinishedTasks: () -> Unit = {},
    onDismissOpenWith: () -> Unit = {},
    onChooseOpenWithApp: (OpenWithApp) -> Unit = {},
    onDismissRemoteOpen: () -> Unit = {},
    onConfirmRemoteOpen: () -> Unit = {},
    onGoBack: (FilePaneId) -> Unit = {},
    onGoForward: (FilePaneId) -> Unit = {},
    onPasteClick: () -> Unit = {},
    onDisarmPaste: () -> Unit = {},
    onOpenContextMenu: (FilePaneId, RemoteFileEntry) -> Unit = { _, _ -> },
    onOpenBlankContextMenu: (FilePaneId) -> Unit = {},
    onDismissContextMenu: () -> Unit = {},
    onMenuOpen: () -> Unit = {},
    onMenuTransfer: () -> Unit = {},
    onMenuDelete: () -> Unit = {},
    onMenuRename: () -> Unit = {},
    onMenuAttribute: () -> Unit = {},
    onMenuNewFolder: () -> Unit = {},
    onMenuCopy: () -> Unit = {},
    onMenuMove: () -> Unit = {},
    onMenuShare: () -> Unit = {},
    onDismissAttribute: () -> Unit = {},
    onCopyAttributeText: () -> Unit = {},
    onEditAttributeField: (AttributeEditField) -> Unit = {},
    onOpenPermissionEditor: () -> Unit = {},
    onAttributeEditInputChanged: (String) -> Unit = {},
    onDismissAttributeEdit: () -> Unit = {},
    onConfirmAttributeEdit: () -> Unit = {},
    onDismissPermissionEditor: () -> Unit = {},
    onConfirmPermissionEdit: (String) -> Unit = {},
    onConflictChoice: (ConflictChoice) -> Unit = {},
    onConflictApplyAll: (Boolean) -> Unit = {},
    onDismissConflict: () -> Unit = {},
    onConfirmConflict: () -> Unit = {},
    onDismissBatchRename: () -> Unit = {},
    onBatchTemplateChanged: (String) -> Unit = {},
    onBatchFindChanged: (String) -> Unit = {},
    onBatchReplaceChanged: (String) -> Unit = {},
    onBatchRegexChanged: (Boolean) -> Unit = {},
    onOpenBatchTime: () -> Unit = {},
    onDismissBatchTime: () -> Unit = {},
    onOpenTimeDoc: () -> Unit = {},
    onDismissTimeDoc: () -> Unit = {},
    onConfirmBatchTime: (String) -> Unit = {},
    onPreviewBatchRename: () -> Unit = {},
    onDismissBatchPreview: () -> Unit = {},
    onConfirmBatchRename: () -> Unit = {},
    onDismissShareCache: () -> Unit = {},
    onConfirmShareCache: () -> Unit = {},
    onOpenCurrentWithSystem: () -> Unit = {},
) {
    val transferring = uiState.operationStatus is OperationStatus.Running
    val active = uiState.active
    val sideLabel = stringResource(
        if (uiState.activePane == FilePaneId.Local) R.string.files_side_local else R.string.files_side_remote,
    )
    val selectedCount = uiState.activeSelectedPaths.size
    val titleKey = remember(uiState.activePane, active.path, active.entries.size, selectedCount) {
        listOf(sideLabel, active.path, active.entries.size.toString(), selectedCount.toString())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(bottom = bottomPadding),
    ) {
        AppTopBar(
            title = {
                AnimatedContent(
                    targetState = titleKey,
                    transitionSpec = {
                        fadeIn(FileMotion) togetherWith fadeOut(tween(100))
                    },
                    label = "file-title",
                ) { key ->
                    val side = key[0]
                    val path = key[1]
                    val count = key[2]
                    val selected = key[3].toInt()
                    Column(
                        modifier = Modifier.combinedClickable(
                            indication = ripple(bounded = true),
                            interactionSource = null,
                            onClick = onPathClick,
                        ),
                    ) {
                        Text(
                            text = if (selected > 0) {
                                stringResource(R.string.files_title_selected_format, side, selected)
                            } else {
                                stringResource(R.string.files_title_count_format, side, count.toInt())
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = shortPath(path),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            },
            actions = {
                if (uiState.tasks.isNotEmpty()) {
                    val activeTaskCount = uiState.tasks.count { it.isActive }
                    IconButton(onClick = onOpenTaskList) {
                        BadgedBox(
                            badge = {
                                if (activeTaskCount > 0) {
                                    Badge { Text(activeTaskCount.toString()) }
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SwapVert,
                                contentDescription = stringResource(R.string.files_transfer_list_desc),
                            )
                        }
                    }
                }
                if (selectedCount > 0) {
                    IconButton(onClick = onClearSelection) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.files_clear_selection_desc))
                    }
                }
                IconButton(onClick = onJumpToRoot) {
                    Icon(Icons.Outlined.Home, contentDescription = stringResource(R.string.files_jump_root_desc))
                }
                if (uiState.clipboard != null) {
                    IconButton(
                        onClick = onPasteClick,
                        enabled = !transferring,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentPaste,
                            contentDescription = stringResource(R.string.files_paste_desc),
                            tint = if (uiState.pasteArmed) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            },
        )

        if (uiState.pasteArmed) {
            Text(
                text = stringResource(R.string.files_paste_armed_hint) + " · " + shortPath(active.path),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        AnimatedVisibility(
            visible = uiState.needsStoragePermission,
            enter = fadeIn(FileMotion),
            exit = fadeOut(tween(100)),
        ) {
            PermissionBanner(onRequestStoragePermission = onRequestStoragePermission)
        }

        AnimatedVisibility(
            visible = uiState.operationStatus is OperationStatus.Running,
            enter = fadeIn(FileMotion),
            exit = fadeOut(tween(100)),
        ) {
            TransferProgress(status = uiState.operationStatus)
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            FilePane(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                paneId = FilePaneId.Local,
                pane = uiState.local,
                selectedPaths = uiState.selectedPaths(FilePaneId.Local),
                enabled = !transferring,
                onActivate = onActivatePane,
                onRefresh = { onRefreshPane(FilePaneId.Local) },
                onEntryClick = onEntryClick,
                onSwipeSelect = onSwipeSelect,
                onOpenContextMenu = onOpenContextMenu,
                onOpenBlankContextMenu = onOpenBlankContextMenu,
                onNavigateUp = { onGoUpPane(FilePaneId.Local) },
            )
            FilePane(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                paneId = FilePaneId.Remote,
                pane = uiState.remote,
                selectedPaths = uiState.selectedPaths(FilePaneId.Remote),
                enabled = !transferring,
                onActivate = onActivatePane,
                onRefresh = { onRefreshPane(FilePaneId.Remote) },
                onEntryClick = onEntryClick,
                onSwipeSelect = onSwipeSelect,
                onOpenContextMenu = onOpenContextMenu,
                onOpenBlankContextMenu = onOpenBlankContextMenu,
                onNavigateUp = { onGoUpPane(FilePaneId.Remote) },
            )
        }

        ActivePaneIndicator(activePane = uiState.activePane)

        FileBottomBar(
            canGoBack = active.canGoBack,
            canGoForward = active.canGoForward,
            canGoUp = active.canGoUp,
            enabled = !transferring,
            onBackClick = { onGoBack(uiState.activePane) },
            onForwardClick = { onGoForward(uiState.activePane) },
            onSelectAllClick = onToggleSelectAll,
            onRefreshClick = { onRefreshPane(uiState.activePane) },
            onGoUpClick = onGoUpClick,
        )

        StatusFooter(status = uiState.operationStatus, batchTotal = uiState.transferTotal)
    }

    DeleteConfirmDialog(
        label = uiState.pendingDeleteLabel,
        onDismiss = onCancelDelete,
        onConfirm = onConfirmDelete,
    )
    NewFolderDialog(
        visible = uiState.newFolderDialogVisible,
        onDismiss = onDismissNewFolder,
        onCreate = onCreateFolder,
    )
    RenameDialog(
        visible = uiState.renameDialogVisible,
        value = uiState.renameInput,
        error = uiState.renameError,
        onDismiss = onDismissRename,
        onValueChange = onRenameInputChanged,
        onConfirm = onConfirmRename,
    )
    JumpPathDialog(
        visible = uiState.jumpDialogVisible,
        value = uiState.jumpInput,
        error = uiState.jumpError,
        isRemote = uiState.activePane == FilePaneId.Remote,
        onDismiss = onDismissJump,
        onValueChange = onJumpInputChanged,
        onConfirm = onConfirmJump,
    )

    val failedTask = uiState.failedDialogTaskId?.let { id -> uiState.tasks.firstOrNull { it.id == id } }
    val progressTask = uiState.progressDialogTaskId?.let { id -> uiState.tasks.firstOrNull { it.id == id } }
    if (failedTask != null) {
        TransferFailedDialog(
            task = failedTask,
            onDismiss = onDismissFailed,
            onRetry = { onRetryTask(failedTask.id) },
        )
    } else if (progressTask != null && progressTask.isActive) {
        TransferTaskProgressDialog(
            task = progressTask,
            onHide = onHideProgress,
            onCancel = { onCancelTask(progressTask.id) },
        )
    }
    if (uiState.taskListVisible) {
        TransferTaskListDialog(
            tasks = uiState.tasks,
            onDismiss = onDismissTaskList,
            onShowTask = onShowTaskProgress,
            onCancelTask = onCancelTask,
            onRetryTask = onRetryTask,
            onClearFinished = onClearFinishedTasks,
        )
    }
    uiState.remoteOpenRequest?.let { request ->
        RemoteOpenConfirmDialog(
            request = request,
            onDismiss = onDismissRemoteOpen,
            onConfirm = onConfirmRemoteOpen,
        )
    }
    uiState.openWithRequest?.let { request ->
        OpenWithDialog(
            request = request,
            onDismiss = onDismissOpenWith,
            onSelectApp = onChooseOpenWithApp,
            onOpenWithSystem = onOpenCurrentWithSystem,
        )
    }

    FileContextMenuDialog(
        menu = uiState.contextMenu,
        transferring = transferring,
        onDismiss = onDismissContextMenu,
        onOpen = onMenuOpen,
        onTransfer = onMenuTransfer,
        onDelete = onMenuDelete,
        onRename = onMenuRename,
        onAttribute = onMenuAttribute,
        onNewFolder = onMenuNewFolder,
        onCopy = onMenuCopy,
        onMove = onMenuMove,
        onShare = onMenuShare,
    )
    FileAttributeDialog(
        dialog = uiState.attributeDialog,
        onDismiss = onDismissAttribute,
        onCopyAll = onCopyAttributeText,
        onEditField = onEditAttributeField,
        onOpenPermission = onOpenPermissionEditor,
        onEditInputChange = onAttributeEditInputChanged,
        onDismissEdit = onDismissAttributeEdit,
        onConfirmEdit = onConfirmAttributeEdit,
        onDismissPermission = onDismissPermissionEditor,
        onConfirmPermission = onConfirmPermissionEdit,
    )
    FileConflictDialog(
        dialog = uiState.conflictDialog,
        onDismiss = onDismissConflict,
        onChoice = onConflictChoice,
        onApplyAll = onConflictApplyAll,
        onConfirm = onConfirmConflict,
    )
    BatchRenameDialog(
        batch = uiState.batchRename,
        onDismiss = onDismissBatchRename,
        onTemplateChange = onBatchTemplateChanged,
        onFindChange = onBatchFindChanged,
        onReplaceChange = onBatchReplaceChanged,
        onRegexChange = onBatchRegexChanged,
        onOpenTime = onOpenBatchTime,
        onPreview = onPreviewBatchRename,
    )
    BatchRenamePreviewDialog(
        batch = uiState.batchRename,
        onDismiss = onDismissBatchPreview,
        onConfirm = onConfirmBatchRename,
    )
    BatchTimePatternDialog(
        batch = uiState.batchRename,
        onDismiss = onDismissBatchTime,
        onOpenDoc = onOpenTimeDoc,
        onConfirm = onConfirmBatchTime,
    )
    TimePatternDocDialog(
        batch = uiState.batchRename,
        onDismiss = onDismissTimeDoc,
    )
    ShareCacheConfirmDialog(
        entries = uiState.shareCacheRequest,
        onDismiss = onDismissShareCache,
        onConfirm = onConfirmShareCache,
    )
}

@Composable
private fun TransferProgress(status: OperationStatus) {
    if (status !is OperationStatus.Running) return
    if (status.progress == null) {
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            trackColor = Color.Transparent,
        )
    } else {
        LinearProgressIndicator(
            progress = { status.progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            trackColor = Color.Transparent,
        )
    }
}

@Composable
private fun StatusFooter(status: OperationStatus, batchTotal: Int) {
    val visible = status is OperationStatus.Running ||
        status is OperationStatus.Failed ||
        status is OperationStatus.Success
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(FileMotion),
        exit = fadeOut(tween(120)),
    ) {
        val batchLabel = if (batchTotal > 1) stringResource(R.string.files_transfering, batchTotal) else null
        val text = when (status) {
            is OperationStatus.Running ->
                if (batchLabel != null) "$batchLabel \u00b7 ${status.text}" else status.text
            is OperationStatus.Failed -> stringResource(R.string.device_status_error_format, status.text, status.suggestion)
            is OperationStatus.Success -> status.text
            OperationStatus.Idle -> ""
        }
        val color = when (status) {
            is OperationStatus.Failed -> MaterialTheme.colorScheme.error
            is OperationStatus.Success -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Text(
            text = text,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PermissionBanner(onRequestStoragePermission: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.files_permission_required),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
        TextButton(onClick = onRequestStoragePermission) {
            Text(stringResource(R.string.action_authorize))
        }
    }
}

@Composable
private fun ActivePaneIndicator(activePane: FilePaneId) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp),
    ) {
        val targetX = if (activePane == FilePaneId.Local) 0.dp else maxWidth / 2
        val x by animateDpAsState(targetValue = targetX, animationSpec = FileMotionDp, label = "pane-indicator")
        Box(
            modifier = Modifier
                .offset { IntOffset(x.roundToPx(), 0) }
                .width(maxWidth / 2)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun FileBottomBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    canGoUp: Boolean,
    enabled: Boolean,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onSelectAllClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onGoUpClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(BottomBarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BottomBarIcon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.files_back_desc), enabled && canGoBack, onBackClick)
        BottomBarIcon(Icons.AutoMirrored.Outlined.ArrowForward, stringResource(R.string.files_forward_desc), enabled && canGoForward, onForwardClick)
        BottomBarIcon(Icons.Outlined.SelectAll, stringResource(R.string.files_select_all_desc), enabled, onSelectAllClick)
        BottomBarIcon(Icons.Outlined.Refresh, stringResource(R.string.files_refresh_desc), enabled, onRefreshClick)
        BottomBarIcon(Icons.Outlined.ArrowUpward, stringResource(R.string.files_parent_desc), enabled && canGoUp, onGoUpClick)
    }
}

@Composable
private fun RowScope.BottomBarIcon(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .combinedClickable(
                enabled = enabled,
                indication = ripple(bounded = true),
                interactionSource = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(IconSize),
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
        )
    }
}

@Composable
private fun RowScope.BottomBarImageIcon(
    painter: Painter,
    flipVertical: Boolean,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val tint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .combinedClickable(
                enabled = enabled,
                indication = ripple(bounded = true),
                interactionSource = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(IconSize)
                .graphicsLayer {
                    // 传输图标是朝上的箭头：上传时保持向上，下载时垂直翻转成向下。
                    scaleY = if (flipVertical) -1f else 1f
                },
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

@Composable
private fun FilePane(
    modifier: Modifier = Modifier,
    paneId: FilePaneId,
    pane: FilePaneState,
    selectedPaths: Set<String>,
    enabled: Boolean,
    onActivate: (FilePaneId) -> Unit,
    onRefresh: () -> Unit,
    onEntryClick: (FilePaneId, RemoteFileEntry) -> Unit,
    onSwipeSelect: (FilePaneId, RemoteFileEntry) -> Unit,
    onOpenContextMenu: (FilePaneId, RemoteFileEntry) -> Unit,
    onOpenBlankContextMenu: (FilePaneId) -> Unit,
    onNavigateUp: () -> Unit,
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val thresholdPx = with(density) { PullRefreshThreshold.toPx() }
    val maxPullPx = with(density) { (PullRefreshThreshold * 1.5f).toPx() }
    var pullOffset by remember { mutableFloatStateOf(0f) }
    val currentRefresh by rememberUpdatedState(onRefresh)
    val currentActivate by rememberUpdatedState(onActivate)
    val currentPaneId by rememberUpdatedState(paneId)
    val currentOpenBlankContextMenu by rememberUpdatedState(onOpenBlankContextMenu)

    // 拖动列表即把焦点切到该栏（滑动切换焦点）。
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) currentActivate(currentPaneId)
        }
    }

    val nestedScroll = remember(thresholdPx, maxPullPx, enabled) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 手指上滑时优先收回已经产生的下拉量。
                if (available.y < 0f && pullOffset > 0f) {
                    val consumed = minOf(-available.y, pullOffset)
                    pullOffset -= consumed
                    return Offset(0f, -consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!enabled || available.y <= 0f) return Offset.Zero
                if (listState.canScrollBackward) return Offset.Zero
                val applied = minOf(available.y * 0.5f, maxPullPx - pullOffset)
                if (applied <= 0f) return Offset.Zero
                pullOffset += applied
                currentActivate(currentPaneId)
                return Offset(0f, applied)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullOffset <= 0f) return Velocity.Zero
                val shouldRefresh = pullOffset >= thresholdPx
                pullOffset = 0f
                if (shouldRefresh && enabled) currentRefresh()
                return Velocity.Zero
            }
        }
    }

    Box(modifier = modifier) {
        when {
            pane.loading && pane.entries.isEmpty() -> {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(26.dp)
                        .align(Alignment.Center),
                    strokeWidth = 2.dp,
                )
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(enabled, paneId, listState) {
                            detectTapGestures(
                                onLongPress = { position ->
                                    if (!enabled) return@detectTapGestures
                                    val hitItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                        position.y >= item.offset.toFloat() &&
                                            position.y < (item.offset + item.size).toFloat()
                                    }
                                    // 只有落点不在任何条目上时才视为空白；空目录占位项由自身长按处理。
                                    if (hitItem == null) currentOpenBlankContextMenu(paneId)
                                },
                            )
                        }
                        .graphicsLayer {
                            translationY = pullOffset
                            scaleY = 1f + (pullOffset / maxPullPx) * 0.05f
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        }
                        .nestedScroll(nestedScroll),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    if (pane.canGoUp) {
                        item(key = "$paneId-up", contentType = "up") {
                            NavigateUpRow(enabled = enabled, onClick = onNavigateUp)
                        }
                    }
                    if (pane.entries.isEmpty()) {
                        item(key = "$paneId-empty", contentType = "empty") {
                            Text(
                                text = pane.error ?: stringResource(R.string.files_empty_dir),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        enabled = enabled,
                                        indication = null,
                                        interactionSource = null,
                                        onLongClick = { currentOpenBlankContextMenu(paneId) },
                                        onClick = { onActivate(paneId) },
                                    )
                                    .padding(horizontal = 12.dp, vertical = AppDimens.CompactGap),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(
                            items = pane.entries,
                            key = { it.path },
                            contentType = { if (it.isDirectory) "dir" else "file" },
                        ) { entry ->
                            FileRow(
                                entry = entry,
                                selected = entry.path in selectedPaths,
                                enabled = enabled,
                                onClick = { onEntryClick(paneId, entry) },
                                onLongClick = { onOpenContextMenu(paneId, entry) },
                                onSwipe = { onSwipeSelect(paneId, entry) },
                            )
                        }
                    }
                }
            }
        }
        if (pane.loading && pane.entries.isNotEmpty()) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .align(Alignment.TopCenter),
                trackColor = Color.Transparent,
            )
        }
    }
}

@Composable
private fun NavigateUpRow(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RowHeight)
            .combinedClickable(
                enabled = enabled,
                indication = ripple(bounded = true),
                interactionSource = null,
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Folder,
            contentDescription = null,
            modifier = Modifier
                .padding(horizontal = AppDimens.CompactGap)
                .size(IconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "..",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
        )
    }
}

@Composable
private fun FileRow(
    entry: RemoteFileEntry,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipe: () -> Unit,
) {
    val folderLabel = stringResource(R.string.files_dir_meta)
    val meta = remember(entry.isDirectory, entry.sizeBytes, folderLabel) {
        if (entry.isDirectory) folderLabel else formatBytes(entry.sizeBytes)
    }
    val currentSwipe by rememberUpdatedState(onSwipe)
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val maxShiftPx = with(LocalDensity.current) { RowSwipeMaxShift.toPx() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RowHeight)
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                else Color.Transparent,
            )
            .pointerInput(enabled, entry.path) {
                if (!enabled) return@pointerInput
                val threshold = SwipeSelectThreshold.toPx()
                var total = 0f
                var fired = false
                detectHorizontalDragGestures(
                    onDragStart = { _ ->
                        total = 0f
                        fired = false
                        scope.launch {
                            offsetX.stop()
                            offsetX.snapTo(0f)
                        }
                    },
                    onDragEnd = {
                        total = 0f
                        fired = false
                        scope.launch { offsetX.bounceBack() }
                    },
                    onDragCancel = {
                        total = 0f
                        fired = false
                        scope.launch { offsetX.bounceBack() }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        // 列表随左右手势平移（限制最大位移），松手后弹回原位。
                        total += dragAmount
                        scope.launch {
                            offsetX.snapTo((offsetX.value + dragAmount).coerceIn(-maxShiftPx, maxShiftPx))
                        }
                        if (!fired && abs(total) >= threshold) {
                            fired = true
                            currentSwipe()
                        }
                        change.consume()
                    },
                )
            }
            .graphicsLayer { translationX = offsetX.value }
            .combinedClickable(
                enabled = enabled,
                indication = ripple(bounded = true),
                interactionSource = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (entry.isDirectory) Icons.Outlined.Folder else Icons.AutoMirrored.Outlined.InsertDriveFile,
            contentDescription = null,
            modifier = Modifier
                .padding(horizontal = AppDimens.CompactGap)
                .size(IconSize),
            tint = if (entry.isDirectory) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp),
        ) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private suspend fun Animatable<Float, *>.bounceBack() {
    animateTo(
        targetValue = 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
    )
}

@Composable
private fun DeleteConfirmDialog(
    label: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    if (label == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_delete_title_format, label)) },
        text = { Text(stringResource(R.string.files_delete_confirm_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun RenameDialog(
    visible: Boolean,
    value: String,
    error: String?,
    onDismiss: () -> Unit,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
) {
    if (!visible) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_rename)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(stringResource(R.string.files_new_name_label)) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun NewFolderDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    if (!visible) return
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_new_folder_desc)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.files_folder_name_label)) },
                singleLine = true,
            )
        },
        confirmButton = { TextButton(onClick = { onCreate(name) }) { Text(stringResource(R.string.action_create)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun JumpPathDialog(
    visible: Boolean,
    value: String,
    error: String?,
    isRemote: Boolean,
    onDismiss: () -> Unit,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
) {
    if (!visible) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (isRemote) R.string.files_jump_remote_title else R.string.files_jump_local_title),
            )
        },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(stringResource(R.string.files_path_label)) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private fun shortPath(path: String): String {
    val trimmed = path.trimEnd('/', '\\')
    if (trimmed.length <= 32) return trimmed.ifBlank { "/" }
    return "…" + trimmed.takeLast(31)
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}

@Preview(name = "文件管理沉浸双栏", showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun FileManagerContentPreview() {
    AdbManagerTheme(dynamicColor = false) {
        FileManagerContent(
            uiState = FileTransferUiState(
                local = FilePaneState(
                    path = "/sdcard",
                    entries = listOf(
                        RemoteFileEntry("DCIM", "/sdcard/DCIM", true, 0L),
                        RemoteFileEntry("notes.txt", "/sdcard/notes.txt", false, 2048L),
                    ),
                ),
                remote = FilePaneState(
                    path = "/sdcard",
                    entries = listOf(
                        RemoteFileEntry("demo.apk", "/sdcard/demo.apk", false, 12_400_000L),
                        RemoteFileEntry("Movies", "/sdcard/Movies", true, 0L),
                    ),
                ),
                activePane = FilePaneId.Local,
                localSelectedPaths = setOf("/sdcard/notes.txt"),
            ),
            onBackClick = {},
            onRefreshPane = {},
            onGoUpClick = {},
            onGoUpPane = {},
            onJumpToRoot = {},
            onTransferClick = {},
            onToggleSelectAll = {},
            onClearSelection = {},
            onNewFolderClick = {},
            onRenameClick = {},
            onPathClick = {},
            onActivatePane = {},
            onEntryClick = { _, _ -> },
            onSwipeSelect = { _, _ -> },
            onDeleteEntry = { _, _ -> },
            onCancelDelete = {},
            onConfirmDelete = {},
            onDismissNewFolder = {},
            onCreateFolder = {},
            onDismissRename = {},
            onRenameInputChanged = {},
            onConfirmRename = {},
            onDismissJump = {},
            onJumpInputChanged = {},
            onConfirmJump = {},
            onRequestStoragePermission = {},
        )
    }
}
