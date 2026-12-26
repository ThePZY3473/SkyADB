package com.CutePZY.SkyADB.ui.ai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ai.AiConversationSummary
import com.CutePZY.SkyADB.ai.AiDownload
import com.CutePZY.SkyADB.ai.AiState

/**
 * Material3 版 AI 对话页弹窗集合：下载列表、下载删除确认、历史会话、会话删除确认、
 * 工具审批与错误提示。弹窗开关状态由外层保存，避免切换配置项时丢失。
 */
@Composable
internal fun MaterialAiOverlays(
    state: AiState,
    ai: AiColors,
    showDownloads: Boolean,
    onShowDownloadsChange: (Boolean) -> Unit,
    showHistory: Boolean,
    onShowHistoryChange: (Boolean) -> Unit,
    downloadToDelete: AiDownload?,
    onDownloadToDeleteChange: (AiDownload?) -> Unit,
    pendingDeletion: AiConversationSummary?,
    onPendingDeletionChange: (AiConversationSummary?) -> Unit,
    onExportDownload: (AiDownload) -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteDownload: (AiDownload) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onRespond: (Boolean) -> Unit,
    onDismissError: () -> Unit,
) {
    val textButtonColors = aiTextButtonColors(ai)
    val context = LocalContext.current

    if (showDownloads) {
        AlertDialog(
            onDismissRequest = { onShowDownloadsChange(false) },
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_downloads)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.downloadNotice?.let { notice ->
                        Text(notice, style = MaterialTheme.typography.bodySmall, color = ai.secondaryText)
                    }
                    if (state.downloads.isEmpty()) {
                        Text(stringResource(R.string.ai_downloads_empty), color = ai.secondaryText)
                    } else {
                        LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(state.downloads, key = { it.file.absolutePath }) { download ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            download.name,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = ai.content,
                                        )
                                        Text(
                                            android.text.format.Formatter.formatFileSize(context, download.size),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ai.secondaryText,
                                        )
                                    }
                                    TextButton(
                                        onClick = { onExportDownload(download) },
                                        enabled = !state.managingDownload,
                                        colors = textButtonColors,
                                    ) {
                                        Text(stringResource(R.string.ai_download_export))
                                    }
                                    IconButton(
                                        onClick = {
                                            onShowDownloadsChange(false)
                                            onDownloadToDeleteChange(download)
                                        },
                                        enabled = !state.managingDownload,
                                    ) {
                                        Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onShowDownloadsChange(false) }, colors = textButtonColors) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
        )
    }

    downloadToDelete?.let { download ->
        AlertDialog(
            onDismissRequest = {
                onDownloadToDeleteChange(null)
                onShowDownloadsChange(true)
            },
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_download_delete)) },
            text = { Text(download.name) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteDownload(download)
                        onDownloadToDeleteChange(null)
                        onShowDownloadsChange(true)
                    },
                    colors = textButtonColors,
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDownloadToDeleteChange(null)
                        onShowDownloadsChange(true)
                    },
                    colors = textButtonColors,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { onShowHistoryChange(false) },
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
                                            onSelectConversation(conversation.id)
                                            onShowHistoryChange(false)
                                        }
                                        .padding(vertical = 12.dp),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = ai.content,
                                )
                                IconButton(
                                    onClick = {
                                        onShowHistoryChange(false)
                                        onPendingDeletionChange(conversation)
                                    },
                                ) {
                                    Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onShowHistoryChange(false) }, colors = textButtonColors) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
        )
    }

    pendingDeletion?.let { conversation ->
        AlertDialog(
            onDismissRequest = {
                onPendingDeletionChange(null)
                onShowHistoryChange(true)
            },
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_history_delete)) },
            text = { Text(conversation.title) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteConversation(conversation.id)
                        onPendingDeletionChange(null)
                        onShowHistoryChange(true)
                    },
                    colors = textButtonColors,
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onPendingDeletionChange(null)
                        onShowHistoryChange(true)
                    },
                    colors = textButtonColors,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    state.approval?.let { pending ->
        AlertDialog(
            onDismissRequest = { onRespond(false) },
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_approval)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(pending.title, style = MaterialTheme.typography.titleSmall, color = ai.dialogTitle)
                    Text(
                        pending.detail,
                        modifier = Modifier
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall,
                        color = ai.dialogSummary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onRespond(true) }, colors = textButtonColors) {
                    Text(stringResource(R.string.ai_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { onRespond(false) }, colors = textButtonColors) {
                    Text(stringResource(R.string.ai_deny))
                }
            },
        )
    }

    state.error?.let { error ->
        AlertDialog(
            onDismissRequest = onDismissError,
            containerColor = ai.dialogBackground,
            titleContentColor = ai.dialogTitle,
            textContentColor = ai.dialogSummary,
            title = { Text(stringResource(R.string.ai_error)) },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = onDismissError, colors = textButtonColors) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
        )
    }
}
