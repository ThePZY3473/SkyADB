package com.CutePZY.SkyADB.ui.miuix.ai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.FlatButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * Miuix 版 AI 对话页弹窗集合：下载列表、下载删除确认、历史会话、会话删除确认、
 * 工具审批与错误提示。弹窗开关状态由外层保存，交互与 Material3 版保持一致。
 */
@Composable
internal fun MiuixAiOverlays(
    state: AiState,
    ai: MiuixAiColors,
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
    val actionColors = miuixAiButtonColors(ai)
    val context = LocalContext.current

    if (showDownloads) {
        WindowDialog(
            show = true,
            onDismissRequest = { onShowDownloadsChange(false) },
            title = stringResource(R.string.ai_downloads),
            backgroundColor = ai.dialogBackground,
            titleColor = ai.dialogTitle,
            summaryColor = ai.dialogSummary,
        ) {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                state.downloadNotice?.let { notice ->
                    Text(notice, style = MiuixTheme.textStyles.footnote1, color = ai.secondaryText)
                }
                if (state.downloads.isEmpty()) {
                    Text(stringResource(R.string.ai_downloads_empty), color = ai.secondaryText)
                }
                state.downloads.forEach { download ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                download.name,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = ai.content,
                            )
                            Text(
                                android.text.format.Formatter.formatFileSize(context, download.size),
                                style = MiuixTheme.textStyles.footnote1,
                                color = ai.secondaryText,
                            )
                        }
                        FlatButton(
                            onClick = { onExportDownload(download) },
                            enabled = !state.managingDownload,
                            contentColor = ai.textButtonContent,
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
                            Icon(MiuixIcons.Delete, stringResource(R.string.action_delete))
                        }
                    }
                }
            }
        }
    }

    downloadToDelete?.let { download ->
        WindowDialog(
            show = true,
            onDismissRequest = {
                onDownloadToDeleteChange(null)
                onShowDownloadsChange(true)
            },
            title = stringResource(R.string.ai_download_delete),
            summary = download.name,
            backgroundColor = ai.dialogBackground,
            titleColor = ai.dialogTitle,
            summaryColor = ai.dialogSummary,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onDownloadToDeleteChange(null)
                        onShowDownloadsChange(true)
                    },
                    modifier = Modifier.weight(1f),
                    colors = actionColors,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        onDeleteDownload(download)
                        onDownloadToDeleteChange(null)
                        onShowDownloadsChange(true)
                    },
                    modifier = Modifier.weight(1f),
                    colors = actionColors,
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            }
        }
    }

    if (showHistory) {
        WindowDialog(
            show = true,
            onDismissRequest = { onShowHistoryChange(false) },
            title = stringResource(R.string.ai_history),
            backgroundColor = ai.dialogBackground,
            titleColor = ai.dialogTitle,
            summaryColor = ai.dialogSummary,
        ) {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                if (state.conversations.isEmpty()) {
                    Text(stringResource(R.string.ai_history_empty), color = ai.secondaryText)
                }
                state.conversations.forEach { conversation ->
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
                            Icon(MiuixIcons.Delete, stringResource(R.string.action_delete))
                        }
                    }
                }
            }
        }
    }

    pendingDeletion?.let { conversation ->
        WindowDialog(
            show = true,
            onDismissRequest = {
                onPendingDeletionChange(null)
                onShowHistoryChange(true)
            },
            title = stringResource(R.string.ai_history_delete),
            summary = conversation.title,
            backgroundColor = ai.dialogBackground,
            titleColor = ai.dialogTitle,
            summaryColor = ai.dialogSummary,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onPendingDeletionChange(null)
                        onShowHistoryChange(true)
                    },
                    modifier = Modifier.weight(1f),
                    colors = actionColors,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        onDeleteConversation(conversation.id)
                        onPendingDeletionChange(null)
                        onShowHistoryChange(true)
                    },
                    modifier = Modifier.weight(1f),
                    colors = actionColors,
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            }
        }
    }

    state.approval?.let { pending ->
        WindowDialog(
            show = true,
            onDismissRequest = { onRespond(false) },
            title = stringResource(R.string.ai_approval),
            summary = pending.title,
            backgroundColor = ai.dialogBackground,
            titleColor = ai.dialogTitle,
            summaryColor = ai.dialogSummary,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    pending.detail,
                    modifier = Modifier
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                    color = ai.content,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onRespond(false) },
                        modifier = Modifier.weight(1f),
                        colors = actionColors,
                    ) {
                        Text(stringResource(R.string.ai_deny))
                    }
                    Button(
                        onClick = { onRespond(true) },
                        modifier = Modifier.weight(1f),
                        colors = actionColors,
                    ) {
                        Text(stringResource(R.string.ai_allow))
                    }
                }
            }
        }
    }

    state.error?.let { error ->
        WindowDialog(
            show = true,
            onDismissRequest = onDismissError,
            title = stringResource(R.string.ai_error),
            summary = error,
            backgroundColor = ai.dialogBackground,
            titleColor = ai.dialogTitle,
            summaryColor = ai.dialogSummary,
        ) {
            Button(
                onClick = onDismissError,
                modifier = Modifier.fillMaxWidth(),
                colors = actionColors,
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        }
    }
}
