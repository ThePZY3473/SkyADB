package com.CutePZY.SkyADB.ui.miuix.logs

import android.content.ClipData
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.logs.LogLevelAll
import com.CutePZY.SkyADB.ui.logs.LogLevels
import com.CutePZY.SkyADB.ui.logs.LogLineLimits
import com.CutePZY.SkyADB.ui.logs.SystemLogUiState
import com.CutePZY.SkyADB.ui.logs.SystemLogViewModel
import com.CutePZY.SkyADB.ui.miuix.components.EmptyState
import com.CutePZY.SkyADB.ui.miuix.components.FlatTabRow
import com.CutePZY.SkyADB.ui.miuix.components.MiuixErrorText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixHintText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.OperationProgressIndicator
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import com.CutePZY.SkyADB.ui.theme.AppDimens
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.Clear
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SystemLogScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    viewModel: SystemLogViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val clipLabel = stringResource(R.string.syslog_clip_label)
    val copiedToast = stringResource(R.string.syslog_copied_toast)

    SystemLogContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onRefreshClick = viewModel::loadLogs,
        onClearClick = viewModel::clearLogs,
        onCopyClick = {
            coroutineScope.launch {
                val clipData = ClipData.newPlainText(clipLabel, buildLogCopyText(uiState))
                clipboard.setClipEntry(ClipEntry(clipData))
                Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
            }
        },
        onQueryChanged = viewModel::onQueryChanged,
        onLevelSelected = viewModel::onLevelSelected,
        onLineLimitSelected = viewModel::onLineLimitSelected,
    )
}

@Composable
private fun SystemLogContent(
    bottomPadding: Dp = 0.dp,
    uiState: SystemLogUiState,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onClearClick: () -> Unit,
    onCopyClick: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onLevelSelected: (String) -> Unit,
    onLineLimitSelected: (Int) -> Unit,
) {
    val filteredLogs = remember(uiState) { uiState.filteredLogs }
    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(R.string.syslog_title),
            subtitle = stringResource(R.string.syslog_subtitle),
            onBackClick = onBackClick,
            actions = {
                IconButton(
                    onClick = onCopyClick,
                    enabled = filteredLogs.isNotEmpty(),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Copy,
                        contentDescription = stringResource(R.string.syslog_copy_desc),
                    )
                }
                IconButton(
                    onClick = onClearClick,
                    enabled = uiState.logs.isNotEmpty(),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Clear,
                        contentDescription = stringResource(R.string.syslog_clear_desc),
                    )
                }
                IconButton(
                    onClick = onRefreshClick,
                    enabled = !uiState.loading,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Refresh,
                        contentDescription = stringResource(R.string.syslog_refresh_desc),
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.ScreenPadding,
                top = AppDimens.CompactGap,
                end = AppDimens.ScreenPadding,
                bottom = AppDimens.ScreenPadding + bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(AppDimens.CompactGap)) {
                    LogFilters(
                        uiState = uiState,
                        onQueryChanged = onQueryChanged,
                        onLevelSelected = onLevelSelected,
                        onLineLimitSelected = onLineLimitSelected,
                    )
                    if (uiState.status !is OperationStatus.Idle) {
                        LogStatus(uiState.status, uiState.loading)
                    }
                    SectionHeader(
                        title = stringResource(R.string.syslog_content_title),
                        description = stringResource(
                            R.string.syslog_content_desc_format,
                            filteredLogs.size,
                            uiState.logs.size,
                        ),
                    )
                }
            }
            if (filteredLogs.isEmpty()) {
                item {
                    EmptyState(
                        title = stringResource(R.string.syslog_empty_title),
                        message = stringResource(R.string.syslog_empty_message),
                    )
                }
            } else {
                items(filteredLogs.takeLast(MaxDisplayLogs)) { line ->
                    LogLine(line = line)
                }
            }
        }
    }
}

@Composable
private fun LogFilters(
    uiState: SystemLogUiState,
    onQueryChanged: (String) -> Unit,
    onLevelSelected: (String) -> Unit,
    onLineLimitSelected: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextField(
            value = uiState.query,
            onValueChange = onQueryChanged,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(R.string.syslog_keyword_label),
            useLabelAsPlaceholder = true,
            singleLine = true,
        )

        FlatTabRow(
            tabs = LogLineLimits.map(Int::toString),
            selectedTabIndex = LogLineLimits.indexOf(uiState.lineLimit).coerceAtLeast(0),
            onTabSelected = { onLineLimitSelected(LogLineLimits[it]) },
        )
        FlatTabRow(
            tabs = LogLevels.map { if (it == LogLevelAll) stringResource(R.string.logs_level_all) else it },
            selectedTabIndex = LogLevels.indexOf(uiState.level).coerceAtLeast(0),
            onTabSelected = { onLevelSelected(LogLevels[it]) },
            minWidth = 48.dp,
        )
    }
}

@Composable
private fun LogLine(line: String) {
    var expanded by remember(line) { mutableStateOf(false) }
    var canExpand by remember(line) { mutableStateOf(false) }
    val context = LocalContext.current
    val copyLabel = stringResource(R.string.syslog_copy_desc)
    val copied = stringResource(R.string.syslog_copied_toast)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimens.ControlRadius))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .combinedClickable(
                onClickLabel = stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
                onLongClickLabel = copyLabel,
                onClick = { expanded = !expanded },
                onLongClick = {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText(copyLabel, line))
                    Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                },
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = line,
            modifier = Modifier.weight(1f),
            color = MiuixTheme.colorScheme.onSurface,
            style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) canExpand = it.hasVisualOverflow },
        )
        if (canExpand || expanded) {
            Icon(
                imageVector = MiuixIcons.ChevronBackward,
                contentDescription = null,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(if (expanded) 90f else 270f),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun LogStatus(status: OperationStatus, loading: Boolean) {
    when (status) {
        OperationStatus.Idle -> Unit

        is OperationStatus.Running -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (loading) OperationProgressIndicator(progress = null)
            MiuixHintText(text = status.text)
        }

        is OperationStatus.Success -> Text(
            text = status.text,
            color = MiuixTheme.colorScheme.primary,
            style = MiuixTheme.textStyles.footnote1,
        )

        is OperationStatus.Failed -> MiuixErrorText(
            text = stringResource(R.string.device_status_error_format, status.text, status.suggestion),
        )
    }
}

private fun buildLogCopyText(uiState: SystemLogUiState): String {
    return uiState.filteredLogs
        .takeLast(MaxDisplayLogs)
        .joinToString(separator = "\n")
}

private const val MaxDisplayLogs = 1000
