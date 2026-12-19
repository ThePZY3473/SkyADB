package com.CutePZY.SkyADB.ui.miuix.localapps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.localapps.LocalInstalledApp
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.localapps.LocalAppsUiState
import com.CutePZY.SkyADB.ui.localapps.LocalAppsViewModel
import com.CutePZY.SkyADB.ui.miuix.components.EmptyState
import com.CutePZY.SkyADB.ui.miuix.components.FlatButton
import com.CutePZY.SkyADB.ui.miuix.components.MiuixErrorText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.OperationProgressIndicator
import com.CutePZY.SkyADB.ui.miuix.components.PackageAppIcon
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import com.CutePZY.SkyADB.ui.theme.AppDimens
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun LocalAppsScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    viewModel: LocalAppsViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadApps()
    }

    LocalAppsContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onQueryChanged = viewModel::onQueryChanged,
        onRefreshClick = { viewModel.loadApps(force = true) },
        onInstallClick = viewModel::installToDevice,
    )
}

@Composable
private fun LocalAppsContent(
    bottomPadding: Dp = 0.dp,
    uiState: LocalAppsUiState,
    onBackClick: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onRefreshClick: () -> Unit,
    onInstallClick: (LocalInstalledApp) -> Unit,
) {
    val filteredApps = remember(uiState.apps, uiState.query) { uiState.filteredApps }

    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(R.string.local_apps_title),
            subtitle = stringResource(R.string.local_apps_subtitle),
            onBackClick = onBackClick,
            actions = {
                IconButton(onClick = onRefreshClick, enabled = !uiState.loading) {
                    Icon(
                        imageVector = MiuixIcons.Refresh,
                        contentDescription = stringResource(R.string.local_apps_refresh_desc),
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.ScreenPadding,
                top = AppDimens.ScreenPadding,
                end = AppDimens.ScreenPadding,
                bottom = AppDimens.ScreenPadding + bottomPadding,
            ),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextField(
                        value = uiState.query,
                        onValueChange = onQueryChanged,
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(R.string.local_apps_search_label),
                        singleLine = true,
                    )
                    if (uiState.operationStatus !is OperationStatus.Idle) {
                        LocalAppsStatus(status = uiState.operationStatus)
                    }
                    SectionHeader(
                        title = stringResource(R.string.local_apps_user_apps_title),
                        description = stringResource(R.string.local_apps_list_desc_format, filteredApps.size),
                    )
                    if (uiState.loading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (!uiState.loading && filteredApps.isEmpty()) {
                item {
                    EmptyState(
                        title = stringResource(R.string.local_apps_empty_title),
                        message = stringResource(R.string.local_apps_empty_message),
                    )
                }
            } else {
                items(filteredApps, key = { it.packageName }) { app ->
                    LocalAppRow(
                        app = app,
                        installing = uiState.operationStatus is OperationStatus.Running,
                        onInstallClick = onInstallClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalAppRow(
    app: LocalInstalledApp,
    installing: Boolean,
    onInstallClick: (LocalInstalledApp) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PackageAppIcon(packageName = app.packageName, modifier = Modifier.size(38.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = app.label,
                style = MiuixTheme.textStyles.subtitle,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = app.packageName,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (app.versionName.isBlank()) {
                    formatSize(app.apkSizeBytes)
                } else {
                    "${app.versionName} · ${formatSize(app.apkSizeBytes)}"
                },
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (app.installable) {
            FlatButton(
                onClick = { onInstallClick(app) },
                enabled = !installing,
                primary = true,
            ) {
                Text(
                    text = stringResource(R.string.nav_install),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = stringResource(R.string.local_apps_install_unsupported),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LocalAppsStatus(status: OperationStatus) {
    when (status) {
        OperationStatus.Idle -> Unit
        is OperationStatus.Running -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OperationProgressIndicator(progress = status.progress)
            if (status.text.isNotBlank()) {
                Text(
                    text = status.text,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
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

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return appString(R.string.local_apps_unknown_size)
    val mb = bytes / 1024.0 / 1024.0
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        "${bytes / 1024} KB"
    }
}
