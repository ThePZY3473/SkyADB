package com.CutePZY.SkyADB.ui.ai

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ai.AiConversationSummary
import com.CutePZY.SkyADB.ai.AiDownload
import com.CutePZY.SkyADB.ai.AiViewModel
import com.CutePZY.SkyADB.ui.components.AppTopBar
import com.CutePZY.SkyADB.ui.theme.AppDimens
import kotlinx.coroutines.launch

/**
 * Material3 版 AI 对话页。
 *
 * 消息列表使用正序 LazyColumn；是否跟随底部由 [followState] 与列表能否继续向前滚动共同决定。
 * 处于底部时，新消息与流式文本更新会自动滚到最后一项；用户上滚后停止跟随，
 * 点击“回到底部”、发送消息、处理审批、切换或清空会话时重新跟随最后一项。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiScreen(
    viewModel: AiViewModel = viewModel(),
    onSettingsClick: () -> Unit = {},
    listState: LazyListState? = null,
    followState: MutableState<Boolean>? = null,
    visible: Boolean = true,
    bottomPadding: Dp = 0.dp,
) {
    val state by if (visible) {
        viewModel.uiState.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(viewModel.uiState.value) }
    }
    val ai = rememberAiColors()
    val messagesListState = listState ?: rememberLazyListState()
    var showHistory by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }
    var downloadToDelete by remember { mutableStateOf<AiDownload?>(null) }
    var downloadToExport by remember { mutableStateOf<AiDownload?>(null) }
    var pendingDeletion by remember { mutableStateOf<AiConversationSummary?>(null) }
    var composerHeight by remember { mutableIntStateOf(0) }
    var latestSignal by remember { mutableIntStateOf(0) }
    val composerPadding = with(LocalDensity.current) { composerHeight.toDp() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.addAttachments(uris)
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val download = downloadToExport
        downloadToExport = null
        if (uri != null && download != null) viewModel.exportDownload(download, uri)
    }
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val dragging by messagesListState.interactionSource.collectIsDraggedAsState()
    val localFollowState = remember { mutableStateOf(true) }
    var followsBottom by (followState ?: localFollowState)
    val timeline = remember(state.messages) { state.messages.toTimeline() }
    val lastMessage = state.messages.lastOrNull()
    val lastMessageId = lastMessage?.id
    val lastMessageLength = lastMessage?.text?.length ?: 0
    val lastToolStatus = lastMessage?.toolStatus
    val lastTimelineIndex = timeline.lastIndex

    // 只发出一次“重新跟随底部”的信号，由下方的 LaunchedEffect 使用最新时间线完成滚动。
    fun jumpToLatest() {
        followsBottom = true
        latestSignal++
    }

    // 用户主动拖动列表即暂停自动跟随。
    LaunchedEffect(dragging) {
        if (dragging) followsBottom = false
    }
    // 列表回到底部（不能再向前滚动）时恢复自动跟随。
    // 不等待惯性滚动结束：流式内容可能在 fling 结束前继续增长，若等 isScrollInProgress 结束再判断，
    // 此时 canScrollForward 已经变成 true，会错过恢复跟随的时机，导致新回复停在视口下方。
    // 以 dragging 作为 key，确保 snapshotFlow 始终使用最新的拖动状态。
    LaunchedEffect(messagesListState, dragging) {
        snapshotFlow {
            !dragging && messagesListState.layoutInfo.totalItemsCount > 0 && !messagesListState.canScrollForward
        }.collect { atBottom -> if (atBottom) followsBottom = true }
    }
    // 位于底部时，新消息或流式文本更新自动贴到最后一项；展开/折叠工作过程不会改动这些信号。
    LaunchedEffect(
        timeline.size,
        lastTimelineIndex,
        lastMessageId,
        lastMessageLength,
        lastToolStatus,
        followsBottom,
        visible,
        latestSignal,
        composerPadding,
    ) {
        if (visible && followsBottom && lastTimelineIndex >= 0) {
            messagesListState.scrollToLatest(lastTimelineIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ai.screenBackground)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets(bottom = bottomPadding))),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            AppTopBar(
                title = {
                    Text(
                        stringResource(if (maxWidth < 360.dp) R.string.ai_title_compact else R.string.ai_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            viewModel.refreshDownloads()
                            showDownloads = true
                        },
                        modifier = Modifier.size(44.dp),
                        enabled = !state.busy && !state.managingDownload,
                    ) {
                        Icon(Icons.Outlined.Download, stringResource(R.string.ai_downloads))
                    }
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            showHistory = true
                        },
                        modifier = Modifier.size(44.dp),
                        enabled = !state.busy && !state.historyLoading && !state.attachmentsLoading,
                    ) {
                        Icon(Icons.Outlined.History, stringResource(R.string.ai_history))
                    }
                    IconButton(
                        onClick = {
                            followsBottom = true
                            viewModel.clear()
                        },
                        modifier = Modifier.size(44.dp),
                        enabled = !state.busy && !state.historyLoading && !state.attachmentsLoading,
                    ) {
                        Icon(Icons.Outlined.Add, stringResource(R.string.ai_new))
                    }
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            onSettingsClick()
                        },
                        modifier = Modifier.size(44.dp),
                        enabled = !state.busy,
                    ) {
                        Icon(Icons.Outlined.Settings, stringResource(R.string.ai_config))
                    }
                },
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.historyLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ai.accentText)
                }
                state.messages.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.ai_empty), color = ai.secondaryText)
                }
                else -> MaterialAiMessageList(
                    timeline = timeline,
                    listState = messagesListState,
                    visible = visible,
                    phase = state.phase,
                    lastMessageId = lastMessageId,
                    bottomContentPadding = composerPadding,
                    onLinkClick = { link -> runCatching { uriHandler.openUri(link) } },
                    onStreamingTextGrow = {
                        // 平滑流式展示会让最后一项继续变高：等本帧布局完成后再贴到底部，
                        // 期间若用户上滚则放弃本次滚动。
                        if (visible && followsBottom) {
                            scope.launch {
                                withFrameNanos { }
                                if (followsBottom) messagesListState.scrollBy(1_000_000f)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!followsBottom && messagesListState.canScrollForward && state.messages.isNotEmpty()) {
                IconButton(
                    onClick = { jumpToLatest() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = AppDimens.ScreenPadding, bottom = composerPadding + 8.dp)
                        .size(44.dp)
                        .shadow(2.dp, CircleShape)
                        .background(ai.floatingButtonBackground, CircleShape),
                ) {
                    Icon(
                        Icons.Outlined.ArrowDownward,
                        stringResource(R.string.ai_back_to_latest),
                        modifier = Modifier.size(20.dp),
                        tint = ai.floatingButtonContent,
                    )
                }
            }
            MaterialAiComposer(
                state = state,
                ai = ai,
                onDraftChange = viewModel::updateDraft,
                onPickAttachments = { picker.launch(arrayOf("*/*")) },
                onRemoveAttachment = viewModel::removeAttachment,
                onSend = { if (viewModel.send(state.draft)) jumpToLatest() },
                onStop = viewModel::stop,
                onHeightChanged = { composerHeight = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    MaterialAiOverlays(
        state = state,
        ai = ai,
        showDownloads = showDownloads,
        onShowDownloadsChange = { showDownloads = it },
        showHistory = showHistory,
        onShowHistoryChange = { showHistory = it },
        downloadToDelete = downloadToDelete,
        onDownloadToDeleteChange = { downloadToDelete = it },
        pendingDeletion = pendingDeletion,
        onPendingDeletionChange = { pendingDeletion = it },
        onExportDownload = { download ->
            downloadToExport = download
            exportPicker.launch(download.name)
        },
        onSelectConversation = { id ->
            jumpToLatest()
            viewModel.selectConversation(id)
        },
        onDeleteDownload = viewModel::deleteDownload,
        onDeleteConversation = viewModel::deleteConversation,
        onRespond = { allow ->
            jumpToLatest()
            viewModel.respond(allow)
        },
        onDismissError = viewModel::dismissError,
    )
}

/**
 * 立即滚动到最后一项并贴到列表底部（含底部内容留白）。
 * 最后一项当前不可见时先定位该项；随后若仍可向前滚动，则滚到列表最大滚动位置，
 * 这样即使最后一条消息高于视口，也能看到流式追加的最新内容而不是停在消息开头。
 */
private suspend fun LazyListState.scrollToLatest(index: Int) {
    // 等待当前帧布局完成，确保输入栏高度或消息内容变化后的最新布局已经生效。
    withFrameNanos { }
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) {
        scrollToItem(index)
    }
    if (canScrollForward) scrollBy(1_000_000f)
}
