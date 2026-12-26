package com.CutePZY.SkyADB.ui.files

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.window.Dialog
import com.CutePZY.SkyADB.R
import java.util.Locale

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
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.files_open_with_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            searching = !searching
                            if (!searching) query = ""
                        },
                    ) {
                        Icon(
                            imageVector = if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.files_open_with_search),
                        )
                    }
                }
                if (searching) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.files_open_with_search_hint)) },
                    )
                }
                if (filtered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.files_open_with_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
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
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_cancel))
                    }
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
            style = MaterialTheme.typography.labelSmall,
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_remote_open_title)) },
        text = {
            Text(stringResource(R.string.files_remote_open_message, request.entry.name))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.files_remote_open_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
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
    AlertDialog(
        onDismissRequest = onHide,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (task.status == FileTransferTaskStatus.Queued) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(R.string.files_transfer_waiting),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { task.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${(task.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(
                                R.string.files_transfer_speed_format,
                                formatTransferBytes(task.speedBytesPerSecond),
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        text = "${formatTransferBytes(task.bytesTransferred)} / ${formatTransferBytes(task.totalBytes)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (task.filesTotal > 0) {
                        Text(
                            text = stringResource(
                                R.string.files_transfer_files_progress,
                                task.filesDone,
                                task.filesTotal,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (task.currentFileName.isNotBlank()) {
                        Text(
                            text = task.currentFileName,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.files_transfer_cancel))
            }
        },
        dismissButton = {
            TextButton(onClick = onHide) {
                Text(stringResource(R.string.files_transfer_hide))
            }
        },
    )
}

/** 传输失败弹窗：自动弹出，可重试（从头开始）或关闭。 */
@Composable
fun TransferFailedDialog(
    task: FileTransferTask,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_transfer_failed_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = task.errorMessage ?: stringResource(R.string.files_transfer_interrupted),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!task.errorSuggestion.isNullOrBlank()) {
                    Text(
                        text = task.errorSuggestion,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    text = stringResource(R.string.files_transfer_retry_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.files_transfer_retry))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.files_transfer_close))
            }
        },
    )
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_transfer_list_title)) },
        text = {
            if (tasks.isEmpty()) {
                Text(
                    text = stringResource(R.string.files_transfer_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        },
        confirmButton = {
            TextButton(
                onClick = onClearFinished,
                enabled = tasks.any { it.isFinished },
            ) {
                Text(stringResource(R.string.files_transfer_clear_finished))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.files_transfer_close))
            }
        },
    )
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
        FileTransferTaskStatus.Completed -> MaterialTheme.colorScheme.primary
        FileTransferTaskStatus.Failed -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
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
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusText,
                    color = statusColor,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when (task.status) {
                FileTransferTaskStatus.Queued, FileTransferTaskStatus.Running -> {
                    TextButton(onClick = onShow) {
                        Text(stringResource(R.string.files_transfer_view))
                    }
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.files_transfer_cancel))
                    }
                }
                FileTransferTaskStatus.Failed -> {
                    TextButton(onClick = onRetry) {
                        Text(stringResource(R.string.files_transfer_retry))
                    }
                }
                else -> Unit
            }
        }
        if (task.status == FileTransferTaskStatus.Running) {
            LinearProgressIndicator(
                progress = { task.progress },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${(task.progress * 100).toInt()}% · " +
                        "${formatTransferBytes(task.bytesTransferred)} / ${formatTransferBytes(task.totalBytes)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(
                    text = stringResource(
                        R.string.files_transfer_speed_format,
                        formatTransferBytes(task.speedBytesPerSecond),
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

internal fun formatTransferBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
