package com.CutePZY.SkyADB.ui.ai

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ai.AI_INPUT_LIMIT
import com.CutePZY.SkyADB.ai.AiConfig
import com.CutePZY.SkyADB.ai.AiConversationSummary
import com.CutePZY.SkyADB.ai.AiDownload
import com.CutePZY.SkyADB.ai.AiMessage
import com.CutePZY.SkyADB.ai.AiRunPhase
import com.CutePZY.SkyADB.ai.AiToolStatus
import com.CutePZY.SkyADB.ai.AiViewModel
import com.CutePZY.SkyADB.ai.McpServerConfig
import com.CutePZY.SkyADB.ai.imageMime
import com.CutePZY.SkyADB.ai.inputLength
import com.CutePZY.SkyADB.ui.components.AppTopBar
import com.CutePZY.SkyADB.ui.theme.AppDimens
import com.swmansion.enriched.markdown.compose.EnrichedMarkdownText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val AiBottomKey = "ai-bottom"

/** Material3 版 AI 对话页，功能与 Miuix 版保持一致。 */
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
    val aiFieldColors = aiTextFieldColors()
    val textButtonColors = aiTextButtonColors(ai)
    val messagesListState = listState ?: rememberLazyListState()
    var showHistory by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }
    var downloadToDelete by remember { mutableStateOf<AiDownload?>(null) }
    var downloadToExport by remember { mutableStateOf<AiDownload?>(null) }
    var pendingDeletion by remember { mutableStateOf<AiConversationSummary?>(null) }
    var composerHeight by remember { mutableIntStateOf(0) }
    val composerPadding = with(LocalDensity.current) { composerHeight.toDp() }
    val input = state.draft
    val inputSize = remember(input) { inputLength(input) }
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
    val dragging by messagesListState.interactionSource.collectIsDraggedAsState()
    val localFollowState = remember { mutableStateOf(true) }
    var followsBottom by (followState ?: localFollowState)
    val timeline = remember(state.messages) { state.messages.toTimeline().asReversed() }
    val lastMessageId = state.messages.lastOrNull()?.id

    LaunchedEffect(dragging) {
        if (dragging) followsBottom = false
    }
    LaunchedEffect(messagesListState) {
        snapshotFlow {
            !dragging && !messagesListState.isScrollInProgress &&
                messagesListState.layoutInfo.totalItemsCount > 0 && !messagesListState.canScrollBackward
        }.collect { if (it) followsBottom = true }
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
                        onClick = { focusManager.clearFocus(); keyboard?.hide(); viewModel.refreshDownloads(); showDownloads = true },
                        modifier = Modifier.size(44.dp),
                        enabled = !state.busy && !state.managingDownload,
                    ) {
                        Icon(Icons.Outlined.Download, stringResource(R.string.ai_downloads))
                    }
                    IconButton(
                        onClick = { focusManager.clearFocus(); keyboard?.hide(); showHistory = true },
                        modifier = Modifier.size(44.dp),
                        enabled = !state.busy && !state.historyLoading && !state.attachmentsLoading,
                    ) {
                        Icon(Icons.Outlined.History, stringResource(R.string.ai_history))
                    }
                    IconButton(
                        onClick = { followsBottom = true; messagesListState.requestScrollToItem(0); viewModel.clear() },
                        modifier = Modifier.size(44.dp),
                        enabled = !state.busy && !state.historyLoading && !state.attachmentsLoading,
                    ) {
                        Icon(Icons.Outlined.Add, stringResource(R.string.ai_new))
                    }
                    IconButton(
                        onClick = { focusManager.clearFocus(); keyboard?.hide(); onSettingsClick() },
                        modifier = Modifier.size(44.dp),
                        enabled = !state.busy,
                    ) {
                        Icon(Icons.Outlined.Settings, stringResource(R.string.ai_config))
                    }
                },
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.historyLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ai.accentText)
                }
            } else if (state.messages.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.ai_empty), color = ai.secondaryText)
                }
            } else {
                LazyColumn(
                    state = messagesListState,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = AppDimens.ScreenPadding,
                        end = AppDimens.ScreenPadding,
                        top = AppDimens.ScreenPadding,
                        bottom = composerPadding + AppDimens.ScreenPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Top),
                ) {
                    item(key = AiBottomKey) { Spacer(Modifier.height(1.dp)) }
                    items(
                        timeline,
                        key = { it.key },
                        contentType = { if (it is AiTimelineEntry.Work) "work" else "message" },
                    ) { entry ->
                        if (entry is AiTimelineEntry.Work) {
                            MaterialWorkProcess(entry.messages)
                        } else {
                            val message = (entry as AiTimelineEntry.Message).message
                            MaterialMessage(
                                message = message,
                                visible = visible,
                                phase = state.phase,
                                lastMessageId = lastMessageId,
                                onLinkClick = { link -> runCatching { uriHandler.openUri(link) } },
                            )
                        }
                    }
                }
            }
            if (!followsBottom && state.messages.isNotEmpty()) {
                IconButton(
                    onClick = { followsBottom = true; messagesListState.requestScrollToItem(0) },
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
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { composerHeight = it.height }
                    .animateContentSize(),
            ) {
                if (state.busy) {
                    Row(
                        Modifier.padding(horizontal = AppDimens.ScreenPadding, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ai.accentText)
                        Text(
                            state.downloadProgress ?: stringResource(
                                when {
                                    state.approval != null -> R.string.ai_waiting_approval
                                    state.phase == AiRunPhase.Preparing -> R.string.ai_preparing
                                    state.phase == AiRunPhase.Waiting -> R.string.ai_waiting_response
                                    state.phase == AiRunPhase.Answering -> R.string.ai_answering
                                    else -> R.string.ai_running
                                }
                            ),
                            color = ai.secondaryText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (state.attachmentsLoading) {
                    Row(
                        Modifier.padding(horizontal = AppDimens.ScreenPadding, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ai.accentText)
                        Text(
                            stringResource(R.string.ai_attachments_loading),
                            color = ai.secondaryText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (state.attachments.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = AppDimens.ScreenPadding),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.CompactGap),
                    ) {
                        items(state.attachments, key = { it.id }) { attachment ->
                            Row(
                                modifier = Modifier
                                    .animateItem()
                                    .widthIn(max = 220.dp)
                                    .clip(RoundedCornerShape(AppDimens.ControlRadius))
                                    .background(ai.attachmentChipBackground)
                                    .padding(start = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AttachmentThumbnail(Uri.parse(attachment.uri), attachment.name)
                                Text(
                                    attachment.name,
                                    modifier = Modifier.weight(1f, fill = false),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                IconButton(
                                    onClick = { viewModel.removeAttachment(attachment.id) },
                                    enabled = !state.busy && !state.attachmentsLoading,
                                ) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        stringResource(R.string.ai_remove_attachment_named, attachment.name),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (inputSize >= AI_INPUT_LIMIT - 2000) {
                    Text(
                        text = stringResource(
                            if (inputSize > AI_INPUT_LIMIT) R.string.ai_input_over_limit else R.string.ai_input_count,
                            inputSize,
                            AI_INPUT_LIMIT,
                        ),
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(horizontal = 20.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (inputSize > AI_INPUT_LIMIT) MaterialTheme.colorScheme.error else ai.secondaryText,
                    )
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = viewModel::updateDraft,
                    enabled = !state.historyLoading,
                    colors = aiFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = AppDimens.ScreenPadding, end = AppDimens.ScreenPadding, top = 8.dp, bottom = 12.dp),
                    placeholder = { Text(stringResource(R.string.ai_prompt)) },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    leadingIcon = {
                        IconButton(
                            onClick = { picker.launch(arrayOf("*/*")) },
                            modifier = Modifier.size(48.dp),
                            enabled = !state.busy && !state.attachmentsLoading && !state.historyLoading,
                        ) {
                            Icon(Icons.Outlined.Add, stringResource(R.string.ai_attach))
                        }
                    },
                    trailingIcon = {
                        val canSend = (input.isNotBlank() || state.attachments.isNotEmpty()) &&
                            inputSize <= AI_INPUT_LIMIT && !state.historyLoading && !state.attachmentsLoading
                        IconButton(
                            onClick = {
                                if (state.busy) viewModel.stop()
                                else if (viewModel.send(input)) {
                                    followsBottom = true
                                    messagesListState.requestScrollToItem(0)
                                }
                            },
                            modifier = Modifier.size(48.dp),
                            enabled = state.busy || canSend,
                        ) {
                            if (state.busy) {
                                val stopDescription = stringResource(R.string.ai_stop)
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .semantics { contentDescription = stopDescription },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Outlined.Stop,
                                        contentDescription = null,
                                        tint = ai.stopControlContent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            } else {
                                Icon(
                                    Icons.Outlined.ArrowUpward,
                                    stringResource(R.string.ai_send),
                                    tint = if (canSend) ai.sendEnabledTint else ai.sendDisabledTint,
                                )
                            }
                        }
                    },
                )
            }
        }
    }

    if (showDownloads) {
        AlertDialog(
            onDismissRequest = { showDownloads = false },
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_downloads)) },
            text = {
                if (state.downloads.isEmpty()) {
                    Text(stringResource(R.string.ai_downloads_empty), color = ai.secondaryText)
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(state.downloads, key = { it.file.absolutePath }) { download ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(download.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        android.text.format.Formatter.formatFileSize(LocalContext.current, download.size),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ai.secondaryText,
                                    )
                                }
                                TextButton(
                                    onClick = { downloadToExport = download; exportPicker.launch(download.name) },
                                    enabled = !state.managingDownload,
                                    colors = textButtonColors,
                                ) {
                                    Text(stringResource(R.string.ai_download_export))
                                }
                                IconButton(
                                    onClick = { downloadToDelete = download; showDownloads = false },
                                    enabled = !state.managingDownload,
                                ) {
                                    Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDownloads = false }, colors = textButtonColors) { Text(stringResource(R.string.action_confirm)) }
            },
        )
    }

    downloadToDelete?.let { download ->
        AlertDialog(
            onDismissRequest = { downloadToDelete = null },
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_download_delete)) },
            text = { Text(download.name) },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteDownload(download); downloadToDelete = null }, colors = textButtonColors) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { downloadToDelete = null }, colors = textButtonColors) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_history)) },
            text = {
                if (state.conversations.isEmpty()) {
                    Text(stringResource(R.string.ai_history_empty), color = ai.secondaryText)
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(state.conversations, key = { it.id }) { conversation ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    conversation.title,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            followsBottom = true
                                            messagesListState.requestScrollToItem(0)
                                            viewModel.selectConversation(conversation.id)
                                            showHistory = false
                                        }
                                        .padding(vertical = 12.dp),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(onClick = { showHistory = false; pendingDeletion = conversation }) {
                                    Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }, colors = textButtonColors) { Text(stringResource(R.string.action_confirm)) }
            },
        )
    }

    pendingDeletion?.let { conversation ->
        AlertDialog(
            onDismissRequest = { pendingDeletion = null },
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_history_delete)) },
            text = { Text(conversation.title) },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteConversation(conversation.id); pendingDeletion = null }, colors = textButtonColors) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletion = null }, colors = textButtonColors) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    state.approval?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.respond(false) },
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_approval)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(pending.title, style = MaterialTheme.typography.titleSmall, color = ai.dialogTitle)
                    Text(pending.detail, style = MaterialTheme.typography.bodySmall, color = ai.dialogSummary)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.respond(true) }, colors = textButtonColors) { Text(stringResource(R.string.ai_allow)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.respond(false) }, colors = textButtonColors) { Text(stringResource(R.string.ai_deny)) }
            },
        )
    }

    state.error?.let { error ->
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_error)) },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissError, colors = textButtonColors) { Text(stringResource(R.string.action_confirm)) }
            },
        )
    }
}

@Composable
private fun MaterialMessage(
    message: AiMessage,
    visible: Boolean,
    phase: AiRunPhase?,
    lastMessageId: String?,
    onLinkClick: (String) -> Unit,
) {
    val ai = rememberAiColors()
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.role == "user") Alignment.End else Alignment.Start,
    ) {
        when (message.role) {
            "assistant" -> {
                val streaming = visible && phase == AiRunPhase.Answering && message.id == lastMessageId
                val displayed = smoothStreamingText(message.id, message.text, streaming)
                val renderText = remember(displayed) { separateMarkdownTables(displayed) }
                val messageMarkdownStyle = rememberAiMarkdownStyle(ai)
                EnrichedMarkdownText(
                    markdown = renderText,
                    style = messageMarkdownStyle,
                    onLinkClick = onLinkClick,
                )
            }
            "user" -> {
                Column(
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(ai.userBubbleBackground)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (message.attachments.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.widthIn(max = 292.dp),
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.CompactGap),
                        ) {
                            items(message.attachments, key = { it.id }) { attachment ->
                                Row(
                                    modifier = Modifier.widthIn(max = 200.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AttachmentThumbnail(Uri.parse(attachment.uri), attachment.name)
                                    Text(
                                        attachment.name,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = ai.secondaryText,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    } else if (message.attachmentName.isNotBlank()) {
                        Text(
                            message.attachmentName,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = ai.secondaryText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (message.text.isNotBlank()) Text(message.text, color = ai.userBubbleContent)
                }
            }
            else -> Text(message.text, color = ai.content)
        }
    }
}

@Composable
private fun MaterialWorkProcess(messages: List<AiMessage>) {
    val running = messages.any { it.toolStatus == AiToolStatus.Running }
    val hasIssue = messages.any {
        it.toolStatus == AiToolStatus.Failed || it.toolStatus == AiToolStatus.Interrupted || it.toolStatus == AiToolStatus.Declined
    }
    val ai = rememberAiColors()
    var manualExpanded by rememberSaveable(messages.first().id) { mutableStateOf<Boolean?>(null) }
    val expanded = manualExpanded ?: (running || hasIssue)
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppDimens.ControlRadius))
                .clickable { manualExpanded = !expanded }
                .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                if (running) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ai.accentText)
                } else {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(
                                if (hasIssue) MaterialTheme.colorScheme.error else ai.secondaryText,
                                CircleShape,
                            ),
                    )
                }
            }
            Text(
                stringResource(R.string.ai_work_process),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = ai.content,
            )
            Text(
                stringResource(R.string.ai_work_steps, messages.size),
                style = MaterialTheme.typography.bodySmall,
                color = ai.secondaryText,
            )
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
                modifier = Modifier.size(18.dp),
                tint = ai.secondaryText,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                messages.forEach { message -> ToolStep(message) }
            }
        }
    }
}

@Composable
private fun ToolStep(message: AiMessage) {
    var expanded by rememberSaveable(message.id) { mutableStateOf(false) }
    val toolName = message.text.substringBefore('\n')
    val toolLabel = when (toolName) {
        "download_file" -> stringResource(R.string.ai_tool_download)
        "pull_device_file" -> stringResource(R.string.ai_tool_pull)
        "export_device_apk" -> stringResource(R.string.ai_tool_export_apk)
        "list_authorized_files" -> stringResource(R.string.ai_tool_local_list)
        "read_authorized_file" -> stringResource(R.string.ai_tool_local_read)
        "write_authorized_file" -> stringResource(R.string.ai_tool_local_write)
        "open_local_app" -> stringResource(R.string.ai_tool_open_app)
        "usb_devices" -> stringResource(R.string.ai_tool_usb_devices)
        "usb_connect" -> stringResource(R.string.ai_tool_usb_connect)
        "fastboot_command" -> stringResource(R.string.ai_tool_fastboot_command)
        "fastboot_image" -> stringResource(R.string.ai_tool_fastboot_image)
        "fastboot_pull" -> stringResource(R.string.ai_tool_fastboot_pull)
        "fastboot_archive" -> stringResource(R.string.ai_tool_fastboot_archive)
        "agent_environments" -> stringResource(R.string.ai_agent_environments)
        "agent_discover" -> stringResource(R.string.ai_agent_discover)
        "agent_connect" -> stringResource(R.string.ai_agent_connect)
        "agent_disconnect" -> stringResource(R.string.ai_agent_disconnect)
        "agent_shell" -> stringResource(R.string.ai_agent_shell)
        "agent_screen" -> stringResource(R.string.ai_agent_screen)
        "agent_transfer" -> stringResource(R.string.ai_agent_transfer)
        "get_device_info" -> stringResource(R.string.ai_tool_device)
        "list_remote_files" -> stringResource(R.string.ai_tool_files)
        "run_device_shell" -> stringResource(R.string.ai_tool_shell)
        "upload_selected_file" -> stringResource(R.string.ai_tool_upload)
        "read_selected_file" -> stringResource(R.string.ai_tool_read)
        "list_selected_archive" -> stringResource(R.string.ai_tool_archive_list)
        "read_selected_archive_text" -> stringResource(R.string.ai_tool_archive_read)
        "list_local_files" -> stringResource(R.string.ai_tool_local_list)
        "read_local_file" -> stringResource(R.string.ai_tool_local_read)
        "upload_local_file" -> stringResource(R.string.ai_tool_local_upload)
        else -> toolName
    }
    val ai = rememberAiColors()
    val cardShape = RoundedCornerShape(AppDimens.ControlRadius)
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(ai.toolCardBackground)
                .border(1.dp, ai.toolCardBorder, cardShape)
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                toolLabel,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = ai.content,
            )
            message.toolStatus?.let { status ->
                Text(
                    stringResource(
                        when (status) {
                            AiToolStatus.Running -> R.string.ai_running
                            AiToolStatus.Finished -> R.string.ai_tool_finished
                            AiToolStatus.Failed -> R.string.ai_tool_failed
                            AiToolStatus.Interrupted -> R.string.ai_operation_interrupted
                            AiToolStatus.Declined -> R.string.ai_tool_declined
                        }
                    ),
                    maxLines = 1,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status == AiToolStatus.Failed || status == AiToolStatus.Interrupted) {
                        MaterialTheme.colorScheme.error
                    } else {
                        ai.secondaryText
                    },
                )
            }
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
                modifier = Modifier.size(18.dp),
                tint = ai.secondaryText,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                message.text.substringAfter('\n', ""),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                color = ai.secondaryText,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun AttachmentThumbnail(uri: Uri, name: String) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, uri, name) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                if (imageMime(resolver.getType(uri), name)?.startsWith("image/") != true) return@runCatching null
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 96 || bounds.outHeight / sample > 96) sample *= 2
                resolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                }
            }.getOrNull()
        }
    }
    val ai = rememberAiColors()
    Box(
        modifier = Modifier
            .padding(end = 8.dp)
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ai.thumbnailBackground),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                stringResource(R.string.ai_file),
                style = MaterialTheme.typography.bodySmall,
                color = ai.secondaryText,
            )
        }
    }
}

/** Material3 版 AI 设置页。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSettingsScreen(viewModel: AiViewModel, onDismiss: () -> Unit, bottomPadding: Dp = 0.dp) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    fun close() {
        viewModel.clearModels()
        viewModel.clearMcpTest()
        onDismiss()
    }
    MaterialAiConfigPage(
        initial = state.config,
        models = state.models,
        loading = state.loadingModels,
        saving = state.savingConfig,
        bottomPadding = bottomPadding,
        onDismiss = ::close,
        onFetch = viewModel::loadModels,
        onClearModels = viewModel::clearModels,
        mcpTesting = state.mcpTesting,
        mcpNotice = state.mcpNotice,
        mcpNoticeId = state.mcpNoticeId,
        mcpToolNames = state.mcpToolNames,
        onMcpChanged = viewModel::clearMcpNotice,
        onCloseMcp = viewModel::clearMcpTest,
        onTestMcp = viewModel::testMcp,
        onSave = { viewModel.saveConfig(it) { close() } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialAiConfigPage(
    initial: AiConfig,
    models: List<String>,
    loading: Boolean,
    saving: Boolean,
    bottomPadding: Dp,
    onDismiss: () -> Unit,
    onFetch: (AiConfig) -> Unit,
    onClearModels: () -> Unit,
    mcpTesting: Boolean,
    mcpNotice: String?,
    mcpNoticeId: String?,
    mcpToolNames: List<String>,
    onMcpChanged: () -> Unit,
    onCloseMcp: () -> Unit,
    onTestMcp: (McpServerConfig) -> Unit,
    onSave: (AiConfig) -> Unit,
) {
    val ai = rememberAiColors()
    val fieldColors = aiTextFieldColors()
    val textButtonColors = aiTextButtonColors(ai)
    val outlinedButtonColors = aiOutlinedButtonColors(ai)
    val primaryButtonColors = aiPrimaryButtonColors(ai)
    var config by remember(initial) { mutableStateOf(initial) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    var directoryError by remember { mutableStateOf(false) }
    var editingMcp by remember { mutableStateOf<McpServerConfig?>(null) }
    var modelMenu by remember { mutableStateOf(false) }
    var protocolMenu by remember { mutableStateOf(false) }
    var executionMenu by remember { mutableStateOf(false) }
    fun releaseTemporaryDirectory() {
        if (config.documentTree.isNotEmpty() && config.documentTree != initial.documentTree) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(config.documentTree),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
    }
    val directoryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val result = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            directoryError = result.isFailure
            if (result.isSuccess) {
                if (uri.toString() != config.documentTree) releaseTemporaryDirectory()
                config = config.copy(documentTree = uri.toString())
            }
        }
    }
    LaunchedEffect(models) {
        if (config.model.isBlank() && models.isNotEmpty()) config = config.copy(model = models.first())
    }
    val onBack = {
        if (!saving) {
            releaseTemporaryDirectory()
            onDismiss()
        }
    }
    BackHandler(enabled = !WindowInsets.isImeVisible, onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ai.screenBackground)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets(bottom = bottomPadding))),
    ) {
        AppTopBar(
            title = { Text(stringResource(R.string.ai_config), style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = onBack, enabled = !saving) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.ScreenPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimens.CompactGap),
        ) {
            OutlinedTextField(
                value = config.baseUrl,
                onValueChange = { config = config.copy(baseUrl = it); onClearModels() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.ai_url)) },
                singleLine = true,
                enabled = !saving,
                colors = fieldColors,
            )
            OutlinedTextField(
                value = config.apiKey,
                onValueChange = { config = config.copy(apiKey = it); onClearModels() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.ai_key)) },
                singleLine = true,
                enabled = !saving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(),
                colors = fieldColors,
            )
            OutlinedTextField(
                value = config.model,
                onValueChange = { config = config.copy(model = it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.ai_model)) },
                singleLine = true,
                enabled = !saving,
                colors = fieldColors,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { focusManager.clearFocus(); keyboard?.hide(); onFetch(config) },
                    enabled = !loading && !saving,
                    colors = textButtonColors,
                ) {
                    Text(stringResource(if (loading) R.string.ai_running else R.string.ai_models))
                }
                Spacer(Modifier.weight(1f))
                Box {
                    OutlinedButton(
                        onClick = { focusManager.clearFocus(); keyboard?.hide(); modelMenu = true },
                        enabled = !loading && !saving && models.isNotEmpty(),
                        colors = outlinedButtonColors,
                    ) {
                        Text(stringResource(R.string.ai_model_list))
                    }
                    DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                        models.forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model) },
                                onClick = { config = config.copy(model = model); modelMenu = false },
                            )
                        }
                    }
                }
            }
            if (models.isEmpty()) {
                Text(
                    stringResource(R.string.ai_empty_models),
                    style = MaterialTheme.typography.bodySmall,
                    color = ai.secondaryText,
                )
            }
            Box {
                OutlinedButton(
                    onClick = { focusManager.clearFocus(); keyboard?.hide(); protocolMenu = true },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    colors = outlinedButtonColors,
                ) {
                    Text(
                        "${stringResource(R.string.ai_protocol)}: " + if (config.responses) "Responses" else "Chat Completions",
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Outlined.ExpandMore, contentDescription = null)
                }
                DropdownMenu(expanded = protocolMenu, onDismissRequest = { protocolMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Chat Completions") },
                        onClick = { config = config.copy(responses = false); protocolMenu = false },
                    )
                    DropdownMenuItem(
                        text = { Text("Responses") },
                        onClick = { config = config.copy(responses = true); protocolMenu = false },
                    )
                }
            }
            Box {
                OutlinedButton(
                    onClick = { focusManager.clearFocus(); keyboard?.hide(); executionMenu = true },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    colors = outlinedButtonColors,
                ) {
                    Text(
                        "${stringResource(R.string.ai_execution_mode)}: " + stringResource(
                            if (config.autoExecute) R.string.ai_execution_auto else R.string.ai_execution_confirm
                        ),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Outlined.ExpandMore, contentDescription = null)
                }
                DropdownMenu(expanded = executionMenu, onDismissRequest = { executionMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.ai_execution_confirm)) },
                        onClick = { config = config.copy(autoExecute = false); executionMenu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.ai_execution_auto)) },
                        onClick = { config = config.copy(autoExecute = true); executionMenu = false },
                    )
                }
            }
            OutlinedButton(
                onClick = { focusManager.clearFocus(); keyboard?.hide(); directoryPicker.launch(null) },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
                colors = outlinedButtonColors,
            ) {
                Text(
                    stringResource(if (config.documentTree.isEmpty()) R.string.ai_directory_choose else R.string.ai_directory_change),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (config.documentTree.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Uri.parse(config.documentTree).lastPathSegment.orEmpty(),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = ai.secondaryText,
                    )
                    IconButton(
                        onClick = { releaseTemporaryDirectory(); config = config.copy(documentTree = "") },
                        enabled = !saving,
                    ) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.ai_directory_remove))
                    }
                }
            }
            if (directoryError) {
                Text(
                    stringResource(R.string.ai_directory_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.ai_mcp_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(
                    onClick = { onMcpChanged(); focusManager.clearFocus(); keyboard?.hide(); editingMcp = McpServerConfig() },
                    enabled = !saving,
                    colors = textButtonColors,
                ) {
                    Text(stringResource(R.string.ai_mcp_add))
                }
            }
            config.mcpServers.forEach { server ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !saving) {
                            onMcpChanged()
                            focusManager.clearFocus()
                            keyboard?.hide()
                            editingMcp = server
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(server.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Switch(
                        checked = server.enabled,
                        onCheckedChange = { enabled ->
                            onMcpChanged()
                            config = config.copy(
                                mcpServers = config.mcpServers.map {
                                    if (it.id == server.id) it.copy(enabled = enabled) else it
                                }
                            )
                        },
                        modifier = Modifier.semantics { contentDescription = server.name },
                        enabled = !saving,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onBack,
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                    colors = outlinedButtonColors,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { onSave(config) },
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                    colors = primaryButtonColors,
                ) {
                    Text(stringResource(R.string.ai_save))
                }
            }
            Spacer(Modifier.height(bottomPadding))
        }
    }
    editingMcp?.let { server ->
        val exists = config.mcpServers.any { it.id == server.id }
        McpServerEditor(
            initial = server,
            isNew = !exists,
            testing = mcpTesting,
            notice = mcpNotice.takeIf { mcpNoticeId == server.id },
            toolNames = if (mcpNoticeId == server.id) mcpToolNames else emptyList(),
            onChanged = onMcpChanged,
            onTest = onTestMcp,
            onDismiss = { onCloseMcp(); editingMcp = null },
            onSave = { updated ->
                config = config.copy(
                    mcpServers = if (exists) config.mcpServers.map { if (it.id == updated.id) updated else it }
                    else config.mcpServers + updated
                )
                onCloseMcp()
                editingMcp = null
            },
            onDelete = {
                config = config.copy(mcpServers = config.mcpServers.filterNot { it.id == server.id })
                onCloseMcp()
                editingMcp = null
            },
        )
    }
}

@Composable
private fun McpServerEditor(
    initial: McpServerConfig,
    isNew: Boolean,
    testing: Boolean,
    notice: String?,
    toolNames: List<String>,
    onChanged: () -> Unit,
    onTest: (McpServerConfig) -> Unit,
    onDismiss: () -> Unit,
    onSave: (McpServerConfig) -> Unit,
    onDelete: () -> Unit,
) {
    val ai = rememberAiColors()
    val fieldColors = aiTextFieldColors()
    val textButtonColors = aiTextButtonColors(ai)
    var draft by remember(initial.id) { mutableStateOf(initial) }
    var invalid by remember(initial.id) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun update(value: McpServerConfig) {
        draft = value
        invalid = false
        onChanged()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ai.dialogBackground,
        titleContentColor = ai.dialogTitle,
        textContentColor = ai.dialogSummary,
        title = { Text(stringResource(if (isNew) R.string.ai_mcp_add else R.string.ai_mcp_server)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { update(draft.copy(name = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_mcp_name)) },
                    singleLine = true,
                    enabled = !testing,
                    colors = fieldColors,
                )
                OutlinedTextField(
                    value = draft.url,
                    onValueChange = { update(draft.copy(url = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_mcp_url)) },
                    singleLine = true,
                    enabled = !testing,
                    colors = fieldColors,
                )
                OutlinedTextField(
                    value = draft.token,
                    onValueChange = { update(draft.copy(token = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_mcp_token)) },
                    singleLine = true,
                    enabled = !testing,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(),
                    colors = fieldColors,
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { focusManager.clearFocus(); keyboard?.hide(); onTest(draft.copy(url = draft.url.trim())) },
                        enabled = !testing,
                        colors = textButtonColors,
                    ) {
                        Text(stringResource(if (testing) R.string.ai_running else R.string.ai_mcp_test))
                    }
                    Spacer(Modifier.weight(1f))
                    if (!isNew) {
                        TextButton(onClick = onDelete, enabled = !testing, colors = textButtonColors) {
                            Text(stringResource(R.string.action_delete))
                        }
                    }
                }
                if (invalid) {
                    Text(
                        stringResource(R.string.ai_mcp_invalid),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                notice?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = ai.secondaryText)
                }
                if (toolNames.isNotEmpty()) {
                    Text(
                        toolNames.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = ai.secondaryText,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val updated = draft.copy(name = draft.name.trim(), url = draft.url.trim())
                    if (updated.name.isBlank() || updated.url.toHttpUrlOrNull() == null) invalid = true else onSave(updated)
                },
                enabled = !testing,
                colors = textButtonColors,
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = textButtonColors) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
