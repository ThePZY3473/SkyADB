package com.CutePZY.SkyADB.ui.miuix.files

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.RemoteFileEntry
import com.CutePZY.SkyADB.ui.files.DefaultDevicePath
import com.CutePZY.SkyADB.ui.files.DeviceFilesLaunchIntent
import com.CutePZY.SkyADB.ui.files.DeviceFilesUiState
import com.CutePZY.SkyADB.ui.files.DeviceFilesViewModel
import com.CutePZY.SkyADB.ui.miuix.components.AppIcons
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.EmptyState
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun DeviceFilesScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    initialPath: String = DefaultDevicePath,
    viewModel: DeviceFilesViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val resolvedPath = remember { DeviceFilesLaunchIntent.consume() ?: initialPath }

    LaunchedEffect(resolvedPath) {
        if (uiState.path != resolvedPath) {
            viewModel.load(resolvedPath)
        }
    }

    DeviceFilesContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onUpClick = viewModel::goUp,
        onEntryClick = viewModel::open,
        onPullClick = viewModel::pullSelected,
    )
}

@Composable
private fun DeviceFilesContent(
    bottomPadding: Dp = 0.dp,
    uiState: DeviceFilesUiState,
    onBackClick: () -> Unit,
    onUpClick: () -> Unit,
    onEntryClick: (RemoteFileEntry) -> Unit,
    onPullClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        SmallTopAppBar(
            title = stringResource(R.string.device_files_title),
            subtitle = uiState.path,
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = MiuixIcons.Back,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
            },
            actions = {
                IconButton(onClick = onUpClick) {
                    Icon(
                        imageVector = AppIcons.ArrowUp,
                        contentDescription = stringResource(R.string.device_files_up),
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
        )

        if (uiState.loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                height = 2.dp,
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 12.dp,
                end = 16.dp,
                bottom = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.entries.isEmpty() && !uiState.loading) {
                item { EmptyState(title = stringResource(R.string.device_files_empty)) }
            }
            items(uiState.entries, key = { it.path }) { entry ->
                DeviceEntryRow(
                    entry = entry,
                    selected = entry.path in uiState.selected,
                    onClick = { onEntryClick(entry) },
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    top = 8.dp,
                    end = 16.dp,
                    bottom = 16.dp + bottomPadding,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            uiState.status?.let { status ->
                Text(
                    text = status,
                    color = MiuixTheme.colorScheme.primary,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            uiState.error?.let { error ->
                Text(
                    text = error,
                    color = MiuixTheme.colorScheme.error,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            Button(
                onClick = onPullClick,
                enabled = uiState.selected.isNotEmpty() && !uiState.pulling,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = MiuixIcons.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (uiState.pulling) {
                        stringResource(R.string.device_files_pulling)
                    } else {
                        stringResource(R.string.device_files_pull_selected, uiState.selected.size)
                    },
                )
            }
        }
    }
}

@Composable
private fun DeviceEntryRow(
    entry: RemoteFileEntry,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        colors = CardDefaults.defaultColors(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (entry.isDirectory) MiuixIcons.Folder else MiuixIcons.File,
                contentDescription = null,
                tint = if (entry.isDirectory) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MiuixTheme.textStyles.body2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!entry.isDirectory && entry.sizeBytes > 0L) {
                    Text(
                        text = formatFileSize(entry.sizeBytes),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote2,
                    )
                }
            }
            if (!entry.isDirectory) {
                Checkbox(
                    state = ToggleableState(selected),
                    onClick = null,
                )
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    return when {
        kb < 1024 -> String.format(Locale.US, "%.1f KB", kb)
        kb < 1024 * 1024 -> String.format(Locale.US, "%.1f MB", kb / 1024.0)
        else -> String.format(Locale.US, "%.2f GB", kb / (1024.0 * 1024.0))
    }
}
