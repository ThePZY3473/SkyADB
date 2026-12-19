package com.CutePZY.SkyADB.ui.miuix.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.download.DownloadState
import com.CutePZY.SkyADB.download.DownloadTask
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.download.OnlineDownloadMode
import com.CutePZY.SkyADB.ui.download.OnlineDownloadUiState
import com.CutePZY.SkyADB.ui.download.OnlineDownloadViewModel
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.FlatTabRow
import com.CutePZY.SkyADB.ui.miuix.components.MiuixErrorText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import com.CutePZY.SkyADB.ui.theme.AppDimens
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun OnlineDownloadScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    viewModel: OnlineDownloadViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    OnlineDownloadContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onModeChanged = viewModel::onModeChanged,
        onUrlChanged = viewModel::onUrlChanged,
        onTargetPathChanged = viewModel::onTargetPathChanged,
        onStartClick = viewModel::onStartClick,
        onCancelClick = viewModel::onCancelClick,
        onResumeChoice = viewModel::onResumeChoice,
    )
}

@Composable
private fun OnlineDownloadContent(
    bottomPadding: Dp = 0.dp,
    uiState: OnlineDownloadUiState,
    onBackClick: () -> Unit,
    onModeChanged: (OnlineDownloadMode) -> Unit,
    onUrlChanged: (String) -> Unit,
    onTargetPathChanged: (String) -> Unit,
    onStartClick: () -> Unit,
    onCancelClick: () -> Unit,
    onResumeChoice: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(R.string.online_download_title),
            onBackClick = onBackClick,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = AppDimens.ScreenPadding,
                    top = AppDimens.ScreenPadding,
                    end = AppDimens.ScreenPadding,
                    bottom = AppDimens.ScreenPadding + bottomPadding,
                ),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SectionGap),
        ) {
            DownloadFormCard(
                uiState = uiState,
                onModeChanged = onModeChanged,
                onUrlChanged = onUrlChanged,
                onTargetPathChanged = onTargetPathChanged,
                onStartClick = onStartClick,
                onCancelClick = onCancelClick,
            )
            DownloadTaskCard(task = uiState.task)
            DownloadStatusMessage(status = uiState.operationStatus)
        }
    }

    ResumeDownloadDialog(
        pendingUrl = uiState.pendingResumeUrl,
        onResume = { onResumeChoice(true) },
        onRestart = { onResumeChoice(false) },
    )
}

@Composable
private fun ResumeDownloadDialog(
    pendingUrl: String?,
    onResume: () -> Unit,
    onRestart: () -> Unit,
) {
    if (pendingUrl == null) return

    WindowDialog(
        show = true,
        onDismissRequest = onRestart,
        title = stringResource(R.string.download_file_exists),
        summary = pendingUrl,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRestart, modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.download_file_exists_no),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onResume,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(
                    text = stringResource(R.string.download_file_exists_yes),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DownloadFormCard(
    uiState: OnlineDownloadUiState,
    onModeChanged: (OnlineDownloadMode) -> Unit,
    onUrlChanged: (String) -> Unit,
    onTargetPathChanged: (String) -> Unit,
    onStartClick: () -> Unit,
    onCancelClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(AppDimens.CardPadding),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionHeader(title = stringResource(R.string.online_download_task_title))
            FlatTabRow(
                tabs = OnlineDownloadMode.entries.map { stringResource(it.labelRes) },
                selectedTabIndex = OnlineDownloadMode.entries.indexOf(uiState.mode).coerceAtLeast(0),
                onTabSelected = { onModeChanged(OnlineDownloadMode.entries[it]) },
                minWidth = 120.dp,
                maxWidth = 200.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TextField(
                    value = uiState.url,
                    onValueChange = onUrlChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(R.string.online_download_url_label),
                    singleLine = true,
                )
                uiState.urlError?.let { error ->
                    MiuixErrorText(text = error)
                }
            }
            if (uiState.mode == OnlineDownloadMode.PushFile) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextField(
                        value = uiState.targetPath,
                        onValueChange = onTargetPathChanged,
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(R.string.online_download_target_path_label),
                        singleLine = true,
                    )
                    uiState.targetPathError?.let { error ->
                        MiuixErrorText(text = error)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onStartClick,
                    enabled = uiState.actionEnabled,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_start),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = onCancelClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_cancel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(task: DownloadTask?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(AppDimens.CardPadding),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(title = stringResource(R.string.online_download_task_status_title))
            if (task == null) {
                Text(
                    text = stringResource(R.string.online_download_no_task),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
            } else {
                Text(
                    text = task.fileName,
                    style = MiuixTheme.textStyles.subtitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = task.message,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
                LinearProgressIndicator(
                    progress = task.progress.coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(
                        R.string.online_download_status_format,
                        stringResource(task.state.labelRes),
                    ),
                    color = if (task.state == DownloadState.Failed) {
                        MiuixTheme.colorScheme.error
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    style = MiuixTheme.textStyles.footnote1,
                )
                if (task.targetPath.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.online_download_target_format, task.targetPath),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote1,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadStatusMessage(status: OperationStatus) {
    when (status) {
        OperationStatus.Idle -> Unit
        is OperationStatus.Running -> Text(
            text = status.text,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.body2,
        )
        is OperationStatus.Success -> Text(
            text = status.text,
            color = MiuixTheme.colorScheme.primary,
            style = MiuixTheme.textStyles.body2,
        )
        is OperationStatus.Failed -> MiuixErrorText(
            text = stringResource(R.string.device_status_error_format, status.text, status.suggestion),
        )
    }
}
