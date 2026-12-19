package com.CutePZY.SkyADB.ui.miuix.status

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ui.miuix.components.EmptyState
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.status.StatusUiState
import com.CutePZY.SkyADB.ui.status.StatusViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun StatusScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    viewModel: StatusViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    StatusContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onRefreshClick = viewModel::refreshNow,
    )
}

@Composable
private fun StatusContent(
    bottomPadding: Dp,
    uiState: StatusUiState,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(R.string.status_title),
            onBackClick = onBackClick,
            actions = {
                IconButton(
                    onClick = onRefreshClick,
                    enabled = !uiState.refreshing,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Refresh,
                        contentDescription = stringResource(R.string.status_refresh_desc),
                        modifier = Modifier.size(22.dp),
                        tint = if (uiState.refreshing) {
                            MiuixTheme.colorScheme.disabledOnSurface
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        },
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                top = 8.dp,
                end = 20.dp,
                bottom = 20.dp + bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (uiState.status.isEmpty && uiState.errorMessage == null) {
                item {
                    EmptyState(
                        title = stringResource(R.string.status_no_data),
                        message = stringResource(R.string.status_connect_hint),
                    )
                }
                return@LazyColumn
            }

            item { StatusHeader(uiState = uiState) }

            uiState.errorMessage?.let { message ->
                item {
                    StatusErrorCard(message = message, suggestion = uiState.errorSuggestion)
                }
            }

            item {
                InfoGrid(
                    items = listOf(
                        stringResource(R.string.status_network) to uiState.status.networkStatus,
                        stringResource(R.string.status_battery) to uiState.status.batteryStatus,
                        stringResource(R.string.status_storage) to uiState.status.storageStatus,
                        stringResource(R.string.status_cpu) to uiState.status.cpuUsage,
                        stringResource(R.string.status_memory) to uiState.status.memoryUsage,
                        stringResource(R.string.status_brightness) to uiState.status.screenBrightness,
                        stringResource(R.string.status_system_time) to uiState.status.systemTime,
                        stringResource(R.string.status_current_app) to uiState.status.currentApp,
                    ),
                )
            }

            item {
                StatusListCard(
                    title = stringResource(R.string.status_app_processes),
                    countText = stringResource(R.string.status_processes_format, uiState.status.appProcesses.size),
                    entries = uiState.status.appProcesses,
                )
            }

            item {
                StatusListCard(
                    title = stringResource(R.string.status_system_processes),
                    countText = stringResource(R.string.status_processes_format, uiState.status.systemProcesses.size),
                    entries = uiState.status.systemProcesses,
                )
            }

            item {
                StatusListCard(
                    title = stringResource(R.string.status_running_services),
                    countText = stringResource(R.string.status_services_format, uiState.status.runningServices.size),
                    entries = uiState.status.runningServices,
                )
            }
        }
    }
}

@Composable
private fun StatusHeader(uiState: StatusUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        uiState.lastUpdatedAt?.let { updatedAt ->
            Text(
                text = stringResource(
                    R.string.status_updated_at,
                    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(updatedAt)),
                ),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
        Text(
            text = stringResource(R.string.settings_status_refresh_desc),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote1,
        )
    }
}

@Composable
private fun StatusErrorCard(message: String, suggestion: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(16.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.errorContainer,
            contentColor = MiuixTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = message,
                style = MiuixTheme.textStyles.subtitle,
            )
            if (!suggestion.isNullOrBlank()) {
                Text(
                    text = suggestion,
                    style = MiuixTheme.textStyles.body2,
                )
            }
        }
    }
}

@Composable
private fun InfoGrid(items: List<Pair<String, String>>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    ) {
        items.forEachIndexed { index, (label, value) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = label,
                    modifier = Modifier.weight(0.8f),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
                Text(
                    text = value,
                    modifier = Modifier.weight(1.2f),
                    style = MiuixTheme.textStyles.body2,
                    textAlign = TextAlign.End,
                )
            }
            if (index < items.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MiuixTheme.colorScheme.dividerLine),
                )
            }
        }
    }
}

@Composable
private fun StatusListCard(
    title: String,
    countText: String,
    entries: List<String>,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MiuixTheme.textStyles.subtitle,
                )
                Text(
                    text = countText,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.unknown),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    entries.forEach { entry ->
                        Text(
                            text = entry,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            style = MiuixTheme.textStyles.footnote1,
                        )
                    }
                }
            }
        }
    }
}
