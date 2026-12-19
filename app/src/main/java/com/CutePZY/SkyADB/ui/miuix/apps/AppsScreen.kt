package com.CutePZY.SkyADB.ui.miuix.apps

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.localapps.LocalAppIcons
import com.CutePZY.SkyADB.model.AppInfo
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.apps.AppFilter
import com.CutePZY.SkyADB.ui.apps.AppPendingAction
import com.CutePZY.SkyADB.ui.apps.AppsUiState
import com.CutePZY.SkyADB.ui.apps.AppsViewModel
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.EmptyState
import com.CutePZY.SkyADB.ui.miuix.components.FlatButton
import com.CutePZY.SkyADB.ui.miuix.components.FlatTabRow
import com.CutePZY.SkyADB.ui.miuix.components.MiuixErrorText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.OperationProgressIndicator
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import com.CutePZY.SkyADB.ui.theme.AppDimens
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.SelectAll
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun AppsScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    viewModel: AppsViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive"),
        onResult = viewModel::exportPendingApp,
    )

    LaunchedEffect(Unit) {
        withFrameNanos { }
        viewModel.loadApps()
    }

    LaunchedEffect(uiState.pendingExportPackage) {
        uiState.pendingExportPackage?.let { packageName ->
            exportLauncher.launch("$packageName.apk")
        }
    }

    AppsContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onQueryChanged = viewModel::onQueryChanged,
        onFilterChanged = viewModel::onFilterChanged,
        onRefreshClick = { viewModel.loadApps(force = true) },
        loadIcon = viewModel::loadIcon,
        onLaunchClick = viewModel::launchApp,
        onStopClick = viewModel::forceStopApp,
        onSetEnabledClick = viewModel::setAppEnabled,
        onExportClick = viewModel::requestExport,
        onUninstallClick = viewModel::uninstallApp,
        onCancelPendingAction = viewModel::cancelPendingAction,
        onConfirmPendingAction = viewModel::confirmPendingAction,
        onToggleSelectionMode = viewModel::toggleSelectionMode,
        onToggleSelect = viewModel::toggleSelect,
        onBatchUninstallClick = viewModel::batchUninstallSelected,
        onBatchExportClick = viewModel::batchExportSelected,
        onBatchCancelClick = viewModel::toggleSelectionMode,
    )
}

@Composable
private fun AppsContent(
    bottomPadding: Dp = 0.dp,
    uiState: AppsUiState,
    onBackClick: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onFilterChanged: (AppFilter) -> Unit,
    onRefreshClick: () -> Unit,
    loadIcon: suspend (String) -> Bitmap?,
    onLaunchClick: (String) -> Unit,
    onStopClick: (String) -> Unit,
    onSetEnabledClick: (AppInfo, Boolean) -> Unit,
    onExportClick: (String) -> Unit,
    onUninstallClick: (String) -> Unit,
    onCancelPendingAction: () -> Unit,
    onConfirmPendingAction: () -> Unit,
    onToggleSelectionMode: () -> Unit = {},
    onToggleSelect: (String) -> Unit = {},
    onBatchUninstallClick: () -> Unit = {},
    onBatchExportClick: () -> Unit = {},
    onBatchCancelClick: () -> Unit = {},
) {
    var batchDialog by remember { mutableStateOf<BatchDialogType?>(null) }
    val filteredApps = remember(uiState.apps, uiState.filter, uiState.query) { uiState.filteredApps }

    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(R.string.apps_title),
            subtitle = stringResource(R.string.apps_subtitle),
            onBackClick = onBackClick,
            actions = {
                if (!uiState.selectionMode) {
                    IconButton(onClick = onRefreshClick) {
                        Icon(
                            imageVector = MiuixIcons.Refresh,
                            contentDescription = stringResource(R.string.apps_refresh_list_desc),
                        )
                    }
                }
                IconButton(onClick = onToggleSelectionMode) {
                    Icon(
                        imageVector = if (uiState.selectionMode) MiuixIcons.Close else MiuixIcons.SelectAll,
                        contentDescription = stringResource(R.string.apps_select_mode_desc),
                    )
                }
            },
        )

        if (uiState.selectionMode) {
            BatchActionBar(
                selectedCount = uiState.selectedPackages.size,
                onBatchUninstallClick = { batchDialog = BatchDialogType.Uninstall },
                onBatchExportClick = { batchDialog = BatchDialogType.Export },
                onCancelClick = onBatchCancelClick,
            )
        }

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
                        label = stringResource(R.string.apps_search_label),
                        singleLine = true,
                    )
                    AppFilterRow(
                        selected = uiState.filter,
                        apps = uiState.apps,
                        onFilterChanged = onFilterChanged,
                    )
                    if (uiState.operationStatus !is OperationStatus.Idle) {
                        AppsStatusMessage(status = uiState.operationStatus)
                    }
                    SectionHeader(
                        title = stringResource(R.string.apps_list_title),
                        description = stringResource(R.string.apps_list_desc_format, filteredApps.size),
                    )
                    if (uiState.loading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (!uiState.loading && filteredApps.isEmpty()) {
                item {
                    EmptyState(
                        title = stringResource(R.string.apps_empty_title),
                        message = stringResource(R.string.apps_empty_message),
                    )
                }
            } else {
                items(
                    items = filteredApps,
                    key = { it.packageName },
                ) { app ->
                    AppItemRow(
                        app = app,
                        iconRevision = uiState.iconRevision,
                        loadIcon = loadIcon,
                        selectionMode = uiState.selectionMode,
                        selected = app.packageName in uiState.selectedPackages,
                        onSelectClick = onToggleSelect,
                        onLaunchClick = onLaunchClick,
                        onStopClick = onStopClick,
                        onSetEnabledClick = onSetEnabledClick,
                        onExportClick = onExportClick,
                        onUninstallClick = onUninstallClick,
                    )
                }
            }
        }
    }

    BatchActionDialog(
        dialog = batchDialog,
        selectedCount = uiState.selectedPackages.size,
        onConfirm = {
            val type = batchDialog
            batchDialog = null
            when (type) {
                BatchDialogType.Uninstall -> onBatchUninstallClick()
                BatchDialogType.Export -> onBatchExportClick()
                null -> Unit
            }
        },
        onDismiss = { batchDialog = null },
    )

    PendingActionDialog(
        pendingAction = uiState.pendingAction,
        onDismiss = onCancelPendingAction,
        onConfirm = onConfirmPendingAction,
    )
}

private enum class BatchDialogType { Uninstall, Export }

@Composable
private fun BatchActionBar(
    selectedCount: Int,
    onBatchUninstallClick: () -> Unit,
    onBatchExportClick: () -> Unit,
    onCancelClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.ScreenPadding, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.apps_selected_count, selectedCount),
                style = MiuixTheme.textStyles.subtitle,
                modifier = Modifier.weight(1f),
            )
            FlatButton(onClick = onCancelClick) {
                Text(stringResource(R.string.apps_batch_cancel))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onBatchUninstallClick,
                enabled = selectedCount > 0,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(R.string.apps_batch_uninstall),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onBatchExportClick,
                enabled = selectedCount > 0,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(R.string.apps_batch_export),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BatchActionDialog(
    dialog: BatchDialogType?,
    selectedCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (dialog == null) return

    val isUninstall = dialog == BatchDialogType.Uninstall
    val title = stringResource(
        if (isUninstall) R.string.apps_batch_uninstall_title else R.string.apps_batch_export_title,
        selectedCount,
    )
    val message = stringResource(
        if (isUninstall) R.string.apps_batch_uninstall_message else R.string.apps_batch_export_message,
    )
    val confirmLabel = stringResource(
        if (isUninstall) R.string.apps_batch_uninstall else R.string.apps_batch_export,
    )

    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = title,
        summary = message,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_cancel))
            }
            Button(
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(confirmLabel)
            }
        }
    }
}

@Composable
private fun AppFilterRow(
    selected: AppFilter,
    apps: List<AppInfo>,
    onFilterChanged: (AppFilter) -> Unit,
) {
    val userCount = apps.count { !it.isSystem }
    val systemCount = apps.count { it.isSystem }
    val counts = mapOf(
        AppFilter.All to apps.size,
        AppFilter.User to userCount,
        AppFilter.System to systemCount,
    )

    FlatTabRow(
        tabs = AppFilter.entries.map { "${stringResource(it.labelRes)} ${counts[it] ?: 0}" },
        selectedTabIndex = AppFilter.entries.indexOf(selected).coerceAtLeast(0),
        onTabSelected = { onFilterChanged(AppFilter.entries[it]) },
        maxWidth = 120.dp,
    )
}

@Composable
private fun PendingActionDialog(
    pendingAction: AppPendingAction?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    if (pendingAction == null) return

    val title = stringResource(
        when (pendingAction) {
            is AppPendingAction.Uninstall -> R.string.apps_confirm_uninstall_title
            is AppPendingAction.SetEnabled -> {
                if (pendingAction.enabled) R.string.apps_confirm_enable_title else R.string.apps_confirm_freeze_title
            }
        },
    )
    val message = when (pendingAction) {
        is AppPendingAction.Uninstall ->
            stringResource(R.string.apps_uninstall_message_format, pendingAction.packageName)
        is AppPendingAction.SetEnabled -> when {
            pendingAction.enabled ->
                stringResource(R.string.apps_enable_message_format, pendingAction.packageName)
            pendingAction.isSystem -> stringResource(R.string.apps_freeze_system_warning)
            else -> stringResource(R.string.apps_freeze_message_format, pendingAction.packageName)
        }
    }
    val confirmLabel = stringResource(
        when (pendingAction) {
            is AppPendingAction.Uninstall -> R.string.action_uninstall
            is AppPendingAction.SetEnabled -> if (pendingAction.enabled) R.string.action_enable else R.string.action_freeze
        },
    )

    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = title,
        summary = message,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_cancel))
            }
            Button(
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(confirmLabel)
            }
        }
    }
}

@Composable
private fun AppItemRow(
    app: AppInfo,
    iconRevision: Long,
    loadIcon: suspend (String) -> Bitmap?,
    selectionMode: Boolean,
    selected: Boolean,
    onSelectClick: (String) -> Unit,
    onLaunchClick: (String) -> Unit,
    onStopClick: (String) -> Unit,
    onSetEnabledClick: (AppInfo, Boolean) -> Unit,
    onExportClick: (String) -> Unit,
    onUninstallClick: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .then(
                if (selectionMode) {
                    Modifier.clickable { onSelectClick(app.packageName) }
                } else {
                    Modifier
                },
            )
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectionMode) {
            Checkbox(
                state = if (selected) ToggleableState.On else ToggleableState.Off,
                onClick = { onSelectClick(app.packageName) },
            )
        }
        DeviceAppIcon(app = app, iconRevision = iconRevision, loadIcon = loadIcon)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MiuixTheme.textStyles.subtitle,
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
        }
        if (!selectionMode) {
            Text(
                text = stringResource(app.statusLabelRes),
                color = if (app.enabled) {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                } else {
                    MiuixTheme.colorScheme.error
                },
                style = MiuixTheme.textStyles.footnote1,
                maxLines = 1,
            )
            AppActionMenu(
                app = app,
                onLaunchClick = onLaunchClick,
                onStopClick = onStopClick,
                onSetEnabledClick = onSetEnabledClick,
                onExportClick = onExportClick,
                onUninstallClick = onUninstallClick,
            )
        }
    }
}

@Composable
private fun DeviceAppIcon(
    app: AppInfo,
    iconRevision: Long,
    loadIcon: suspend (String) -> Bitmap?,
) {
    val context = LocalContext.current
    val currentLoadIcon by rememberUpdatedState(loadIcon)
    val bitmap by produceState(
        initialValue = LocalAppIcons.peek(app.packageName)?.asImageBitmap(),
        key1 = app.packageName,
        key2 = iconRevision,
    ) {
        value = currentLoadIcon(app.packageName)?.asImageBitmap()
            ?: LocalAppIcons.load(context, app.packageName)?.asImageBitmap()
    }
    Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
        val icon = bitmap
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                imageVector = MiuixIcons.GridView,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun AppActionMenu(
    app: AppInfo,
    onLaunchClick: (String) -> Unit,
    onStopClick: (String) -> Unit,
    onSetEnabledClick: (AppInfo, Boolean) -> Unit,
    onExportClick: (String) -> Unit,
    onUninstallClick: (String) -> Unit,
) {
    val entries = DropdownEntry(
        listOf(
            DropdownItem(
                text = stringResource(R.string.action_launch),
                enabled = app.enabled,
                onClick = { onLaunchClick(app.packageName) },
            ),
            DropdownItem(
                text = stringResource(R.string.action_stop),
                enabled = app.enabled,
                onClick = { onStopClick(app.packageName) },
            ),
            DropdownItem(
                text = stringResource(if (app.enabled) R.string.action_freeze else R.string.action_enable),
                onClick = { onSetEnabledClick(app, !app.enabled) },
            ),
            DropdownItem(
                text = stringResource(R.string.action_export),
                onClick = { onExportClick(app.packageName) },
            ),
            DropdownItem(
                text = stringResource(R.string.action_uninstall),
                onClick = { onUninstallClick(app.packageName) },
            ),
        ),
    )
    OverlayIconDropdownMenu(entry = entries, modifier = Modifier.size(36.dp)) {
        Icon(
            imageVector = MiuixIcons.More,
            contentDescription = stringResource(R.string.apps_action_menu_desc),
            modifier = Modifier.size(18.dp),
        )
    }
}

private val AppInfo.statusLabelRes: Int
    get() = when {
        !enabled && isSystem -> R.string.app_status_system_frozen
        !enabled -> R.string.app_status_frozen
        isSystem -> R.string.app_status_system
        else -> R.string.app_status_user
    }

@Composable
private fun AppsStatusMessage(status: OperationStatus) {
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
