package com.CutePZY.SkyADB.ui.miuix.files

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ui.files.FileTransferDirection
import com.CutePZY.SkyADB.ui.files.FileTransferTask
import com.CutePZY.SkyADB.ui.files.FileTransferTaskStatus
import com.CutePZY.SkyADB.ui.files.OpenWithApp
import com.CutePZY.SkyADB.ui.files.OpenWithRequest
import com.CutePZY.SkyADB.ui.files.RemoteOpenRequest
import com.CutePZY.SkyADB.ui.files.formatTransferBytes
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.FlatButton
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/** 对话框底部统一操作区：左侧取消/关闭，右侧主操作确认按钮。 */
@Composable
internal fun FileDialogActions(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmLabel: String,
    dismissLabel: String = stringResource(R.string.action_cancel),
    confirmEnabled: Boolean = true,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
            Text(dismissLabel)
        }
        Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            Text(confirmLabel)
        }
    }
}

/** 应用内“打开方式”弹窗：三列应用网格、右上角搜索、底部取消。 */
@Composable
fun OpenWithDialog(
    request: OpenWithRequest,
    onDismiss: () -> Unit,
    onSelectApp: (OpenWithApp) -> Unit,
    onShare: () -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var systemShareMode by remember { mutableStateOf(false) }
    val filtered = remember(request.apps, query) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            request.apps
        } else {
            request.apps.filter {
                it.label.contains(keyword, ignoreCase = true) ||
                    it.appName.contains(keyword, ignoreCase = true)
            }
        }
    }
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_open_with_title),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        searching = !searching
                        if (!searching) query = ""
                    },
                ) {
                    Icon(
                        imageVector = if (searching) MiuixIcons.Close else MiuixIcons.Search,
                        contentDescription = stringResource(R.string.files_open_with_search),
                    )
                }
            }
            if (searching) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(R.string.files_open_with_search_hint),
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
            }
            if (filtered.isEmpty()) {
                Text(
                    text = stringResource(R.string.files_open_with_empty),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        count = filtered.size,
                        key = { index ->
                            val app = filtered[index]
                            "${app.packageName}/${app.activityName}"
                        },
                    ) { index ->
                        val app = filtered[index]
                        OpenWithAppItem(app = app, onClick = { onSelectApp(app) })
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        if (!systemShareMode) {
                            onShare()
                            systemShareMode = true
                        } else {
                            systemShareMode = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        stringResource(
                            if (systemShareMode) R.string.files_share_open_apps else R.string.files_share_system,
                        ),
                    )
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    }
}

@Composable
private fun OpenWithAppItem(
    app: OpenWithApp,
    onClick: () -> Unit,
) {
    val image = remember(app) { app.icon.toImageBitmap(144) }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(
            bitmap = image,
            contentDescription = app.label,
            modifier = Modifier.size(48.dp),
        )
        Text(
            text = app.label,
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

private fun Drawable.toImageBitmap(sizePx: Int): ImageBitmap {
    return runCatching {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, sizePx, sizePx)
        draw(canvas)
        bitmap.asImageBitmap()
    }.getOrElse {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

/** 打开 ADB 设备上的文件前的确认弹窗。 */
@Composable
fun RemoteOpenConfirmDialog(
    request: RemoteOpenRequest,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_remote_open_title),
        summary = stringResource(R.string.files_remote_open_message, request.entry.name),
    ) {
        FileDialogActions(
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            confirmLabel = stringResource(R.string.files_remote_open_confirm),
        )
    }
}

/** 传输进度弹窗：可取消任务、可隐藏到后台继续。 */
@Composable
fun TransferTaskProgressDialog(
    task: FileTransferTask,
    onHide: () -> Unit,
    onCancel: () -> Unit,
) {
    val title = when (task.direction) {
        FileTransferDirection.Upload -> stringResource(R.string.files_transfer_upload_title)
        FileTransferDirection.Download -> stringResource(R.string.files_transfer_download_title)
    }
    WindowDialog(
        show = true,
        onDismissRequest = onHide,
        title = title,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = task.title,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (task.status == FileTransferTaskStatus.Queued) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.files_transfer_waiting),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote2,
                )
            } else {
                LinearProgressIndicator(
                    progress = task.progress.coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${(task.progress * 100).toInt()}%",
                        style = MiuixTheme.textStyles.body2,
                    )
                    Text(
                        text = stringResource(
                            R.string.files_transfer_speed_format,
                            formatTransferBytes(task.speedBytesPerSecond),
                        ),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote2,
                    )
                }
                Text(
                    text = "${formatTransferBytes(task.bytesTransferred)} / ${formatTransferBytes(task.totalBytes)}",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote2,
                )
                if (task.filesTotal > 0) {
                    Text(
                        text = stringResource(
                            R.string.files_transfer_files_progress,
                            task.filesDone,
                            task.filesTotal,
                        ),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote2,
                    )
                }
                if (task.currentFileName.isNotBlank()) {
                    Text(
                        text = task.currentFileName,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FileDialogActions(
                onDismiss = onHide,
                onConfirm = onCancel,
                confirmLabel = stringResource(R.string.files_transfer_cancel),
                dismissLabel = stringResource(R.string.files_transfer_hide),
            )
        }
    }
}

/** 传输失败弹窗：自动弹出，可重试（从头开始）或关闭。 */
@Composable
fun TransferFailedDialog(
    task: FileTransferTask,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_transfer_failed_title),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = task.title,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = task.errorMessage ?: stringResource(R.string.files_transfer_interrupted),
                color = MiuixTheme.colorScheme.error,
                style = MiuixTheme.textStyles.body2,
            )
            if (!task.errorSuggestion.isNullOrBlank()) {
                Text(
                    text = task.errorSuggestion,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote2,
                )
            }
            Text(
                text = stringResource(R.string.files_transfer_retry_hint),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote2,
            )
            FileDialogActions(
                onDismiss = onDismiss,
                onConfirm = onRetry,
                confirmLabel = stringResource(R.string.files_transfer_retry),
                dismissLabel = stringResource(R.string.files_transfer_close),
            )
        }
    }
}

/** 所有传输任务列表：可查看进度、取消、重试、清除已结束记录。 */
@Composable
fun TransferTaskListDialog(
    tasks: List<FileTransferTask>,
    onDismiss: () -> Unit,
    onShowTask: (Long) -> Unit,
    onCancelTask: (Long) -> Unit,
    onRetryTask: (Long) -> Unit,
    onClearFinished: () -> Unit,
) {
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_transfer_list_title),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tasks.isEmpty()) {
                Text(
                    text = stringResource(R.string.files_transfer_empty),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(tasks.asReversed(), key = { it.id }) { task ->
                        TransferTaskRow(
                            task = task,
                            onShow = { onShowTask(task.id) },
                            onCancel = { onCancelTask(task.id) },
                            onRetry = { onRetryTask(task.id) },
                        )
                    }
                }
            }
            FileDialogActions(
                onDismiss = onDismiss,
                onConfirm = onClearFinished,
                confirmLabel = stringResource(R.string.files_transfer_clear_finished),
                dismissLabel = stringResource(R.string.files_transfer_close),
                confirmEnabled = tasks.any { it.isFinished },
            )
        }
    }
}

@Composable
private fun TransferTaskRow(
    task: FileTransferTask,
    onShow: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    val statusText = when (task.status) {
        FileTransferTaskStatus.Queued -> stringResource(R.string.files_transfer_status_queued)
        FileTransferTaskStatus.Running -> stringResource(R.string.files_transfer_status_running)
        FileTransferTaskStatus.Completed -> stringResource(R.string.files_transfer_status_completed)
        FileTransferTaskStatus.Failed -> stringResource(R.string.files_transfer_status_failed)
        FileTransferTaskStatus.Canceled -> stringResource(R.string.files_transfer_status_canceled)
    }
    val statusColor = when (task.status) {
        FileTransferTaskStatus.Completed -> MiuixTheme.colorScheme.primary
        FileTransferTaskStatus.Failed -> MiuixTheme.colorScheme.error
        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MiuixTheme.textStyles.body2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusText,
                    color = statusColor,
                    style = MiuixTheme.textStyles.footnote1,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when (task.status) {
                FileTransferTaskStatus.Queued, FileTransferTaskStatus.Running -> {
                    FlatButton(onClick = onShow) {
                        Text(stringResource(R.string.files_transfer_view))
                    }
                    FlatButton(onClick = onCancel) {
                        Text(stringResource(R.string.files_transfer_cancel))
                    }
                }
                FileTransferTaskStatus.Failed -> {
                    FlatButton(onClick = onRetry) {
                        Text(stringResource(R.string.files_transfer_retry))
                    }
                }
                else -> Unit
            }
        }
        if (task.status == FileTransferTaskStatus.Running) {
            LinearProgressIndicator(
                progress = task.progress.coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${(task.progress * 100).toInt()}% · " +
                        "${formatTransferBytes(task.bytesTransferred)} / ${formatTransferBytes(task.totalBytes)}",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote2,
                )
                Text(
                    text = stringResource(
                        R.string.files_transfer_speed_format,
                        formatTransferBytes(task.speedBytesPerSecond),
                    ),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote2,
                )
            }
        }
    }
}
