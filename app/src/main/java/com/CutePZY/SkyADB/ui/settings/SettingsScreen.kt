package com.CutePZY.SkyADB.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.CutePZY.SkyADB.ui.components.AppTopBar as TopAppBar
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Public
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.data.AdbImplementation
import com.CutePZY.SkyADB.data.ThemeMode
import com.CutePZY.SkyADB.data.UiStyle
import com.CutePZY.SkyADB.net.GitHubMirror
import com.CutePZY.SkyADB.i18n.AppLanguage
import com.CutePZY.SkyADB.scrcpy.MirrorQualityPreset
import com.CutePZY.SkyADB.ui.components.SettingBlock
import com.CutePZY.SkyADB.ui.components.SettingGroupCard
import com.CutePZY.SkyADB.ui.theme.AdbManagerTheme
import com.CutePZY.SkyADB.ui.theme.AppDimens
import com.CutePZY.SkyADB.R

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    bottomPadding: Dp = 0.dp,
    onDiagnosticsClick: () -> Unit = {},
    onUserGuideClick: () -> Unit = {},
    onCheckForUpdatesClick: (() -> Unit)? = null,
    viewModel: SettingsViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    SettingsContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onDefaultPortChanged = viewModel::onDefaultPortChanged,
        onConnectionTimeoutChanged = viewModel::onConnectionTimeoutChanged,
        onCommandTimeoutChanged = viewModel::onCommandTimeoutChanged,
        onScanRangesChanged = viewModel::onScanRangesChanged,
        onThemeModeSelected = viewModel::onThemeModeSelected,
        onUiStyleSelected = viewModel::onUiStyleSelected,
        onMirrorQualityPresetSelected = viewModel::onMirrorQualityPresetSelected,
        onMirrorCustomResolutionChanged = viewModel::onMirrorCustomResolutionChanged,
        onMirrorCustomFpsChanged = viewModel::onMirrorCustomFpsChanged,
        onMirrorCustomBitrateMbpsChanged = viewModel::onMirrorCustomBitrateMbpsChanged,
        onCameraResolutionChanged = viewModel::onCameraResolutionChanged,
        onCameraFpsChanged = viewModel::onCameraFpsChanged,
        onCameraBitrateMbpsChanged = viewModel::onCameraBitrateMbpsChanged,
        onStatusRefreshIntervalChanged = viewModel::onStatusRefreshIntervalChanged,
        onAdbImplementationChanged = viewModel::onAdbImplementationChanged,
        onAdbServerPortChanged = viewModel::onAdbServerPortChanged,
        onLanguageSelected = viewModel::onLanguageSelected,
        onClearRecentDevicesClicked = viewModel::onClearRecentDevicesClicked,
        onDiagnosticsClick = onDiagnosticsClick,
        onUserGuideClick = onUserGuideClick,
        onGithubMirrorChanged = viewModel::onGithubMirrorChanged,
        onMirrorWebTemplateChanged = viewModel::onMirrorWebTemplateChanged,
        onMirrorApiTemplateChanged = viewModel::onMirrorApiTemplateChanged,
        onResetMirrorTemplates = viewModel::resetMirrorTemplates,
        onCheckForUpdatesClick = onCheckForUpdatesClick ?: viewModel::checkForUpdates,
        onDownloadUpdateClick = viewModel::downloadUpdate,
        onInstallUpdateClick = viewModel::installDownloadedUpdate,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsContent(
    bottomPadding: Dp = 0.dp,
    uiState: SettingsUiState,
    onDefaultPortChanged: (String) -> Unit,
    onConnectionTimeoutChanged: (String) -> Unit,
    onCommandTimeoutChanged: (String) -> Unit,
    onScanRangesChanged: (String) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onUiStyleSelected: (UiStyle) -> Unit,
    onMirrorQualityPresetSelected: (MirrorQualityPreset) -> Unit,
    onMirrorCustomResolutionChanged: (String) -> Unit,
    onMirrorCustomFpsChanged: (String) -> Unit,
    onMirrorCustomBitrateMbpsChanged: (String) -> Unit,
    onCameraResolutionChanged: (String) -> Unit,
    onCameraFpsChanged: (String) -> Unit,
    onCameraBitrateMbpsChanged: (String) -> Unit,
    onStatusRefreshIntervalChanged: (String) -> Unit,
    onAdbImplementationChanged: (AdbImplementation) -> Unit,
    onAdbServerPortChanged: (String) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onClearRecentDevicesClicked: () -> Unit,
    onDiagnosticsClick: () -> Unit,
    onUserGuideClick: () -> Unit,
    onGithubMirrorChanged: (String) -> Unit,
    onMirrorWebTemplateChanged: (String) -> Unit,
    onMirrorApiTemplateChanged: (String) -> Unit,
    onResetMirrorTemplates: () -> Unit,
    onCheckForUpdatesClick: () -> Unit,
    onDownloadUpdateClick: () -> Unit,
    onInstallUpdateClick: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var currentLanguage by remember(configuration) { mutableStateOf(AppLanguage.current()) }
    var pendingAdbImplementation by remember { mutableStateOf<AdbImplementation?>(null) }
    val currentVersionLabel = stringResource(R.string.settings_update_current_version, uiState.currentVersion)
    val updateStatusText = when (val status = uiState.updateStatus) {
        UpdateCheckStatus.Idle -> currentVersionLabel
        UpdateCheckStatus.Checking -> stringResource(R.string.settings_update_checking)
        UpdateCheckStatus.Latest -> stringResource(R.string.settings_update_latest)
        is UpdateCheckStatus.UpdateAvailable -> stringResource(R.string.settings_update_available, status.latestVersion)
        UpdateCheckStatus.Failed -> stringResource(R.string.settings_update_failed)
    }
    val updateDescription = if (uiState.updateStatus is UpdateCheckStatus.Idle) {
        updateStatusText
    } else {
        "$currentVersionLabel · $updateStatusText"
    }
    val contactDesc = stringResource(R.string.settings_contact_desc)

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.settings_title)) })

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.ScreenPadding,
                top = 14.dp,
                end = AppDimens.ScreenPadding,
                bottom = 14.dp + bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SectionGap),
        ) {
            item {
                SettingGroupCard {
                    SettingBlock(
                        icon = Icons.Outlined.SettingsEthernet,
                        title = stringResource(R.string.settings_adb_implementation_title),
                        description = stringResource(R.string.settings_adb_implementation_desc),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_adb_original_switch_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = stringResource(R.string.settings_adb_original_switch_desc),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Switch(
                                checked = uiState.adbImplementation == AdbImplementation.OriginalAdb,
                                onCheckedChange = { checked ->
                                    val target = if (checked) {
                                        AdbImplementation.OriginalAdb
                                    } else {
                                        AdbImplementation.Kadb
                                    }
                                    if (target != uiState.adbImplementation) pendingAdbImplementation = target
                                },
                            )
                        }
                    }
                    SettingBlock(
                        icon = Icons.Outlined.SettingsEthernet,
                        title = stringResource(R.string.settings_adb_server_port_title),
                        description = stringResource(R.string.settings_adb_server_port_desc),
                    ) {
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = uiState.adbServerPort,
                            onValueChange = onAdbServerPortChanged,
                            singleLine = true,
                            enabled = uiState.adbImplementation == AdbImplementation.OriginalAdb,
                            suffix = { Text(stringResource(R.string.unit_port)) },
                            isError = uiState.adbServerPortError != null,
                            supportingText = uiState.adbServerPortError?.let { { Text(it) } },
                        )
                    }
                    SettingBlock(
                        icon = Icons.Outlined.SettingsEthernet,
                        title = stringResource(R.string.settings_default_port_title),
                        description = stringResource(R.string.settings_default_port_desc),
                    ) {
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = uiState.defaultPort,
                            onValueChange = onDefaultPortChanged,
                            singleLine = true,
                            suffix = { Text(stringResource(R.string.unit_port)) },
                            isError = uiState.defaultPortError != null,
                            supportingText = uiState.defaultPortError?.let { { Text(it) } },
                        )
                    }
                    SettingBlock(
                        icon = Icons.Outlined.Schedule,
                        title = stringResource(R.string.settings_connection_timeout_title),
                        description = stringResource(R.string.settings_connection_timeout_desc),
                    ) {
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = uiState.connectionTimeoutSeconds,
                            onValueChange = onConnectionTimeoutChanged,
                            singleLine = true,
                            suffix = { Text(stringResource(R.string.unit_seconds)) },
                            isError = uiState.connectionTimeoutError != null,
                            supportingText = uiState.connectionTimeoutError?.let { { Text(it) } },
                        )
                    }
                    SettingBlock(
                        icon = Icons.Outlined.Schedule,
                        title = stringResource(R.string.settings_command_timeout_title),
                        description = stringResource(R.string.settings_command_timeout_desc),
                    ) {
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = uiState.commandTimeoutSeconds,
                            onValueChange = onCommandTimeoutChanged,
                            singleLine = true,
                            suffix = { Text(stringResource(R.string.unit_seconds)) },
                            isError = uiState.commandTimeoutError != null,
                            supportingText = uiState.commandTimeoutError?.let { { Text(it) } },
                        )
                    }
                    SettingBlock(
                        icon = Icons.Outlined.SettingsEthernet,
                        title = stringResource(R.string.settings_scan_ranges_title),
                        description = stringResource(R.string.settings_scan_ranges_desc),
                    ) {
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = uiState.scanRanges,
                            onValueChange = onScanRangesChanged,
                            placeholder = { Text(stringResource(R.string.settings_scan_ranges_placeholder)) },
                            minLines = 1,
                            maxLines = 4,
                            isError = uiState.scanRangesError != null,
                            supportingText = uiState.scanRangesError?.let { { Text(it) } },
                        )
                    }
                }
            }

            item {
                SettingGroupCard {
                    SettingBlock(
                        icon = Icons.Outlined.Tune,
                        title = stringResource(R.string.settings_mirror_quality_title),
                        description = stringResource(R.string.settings_mirror_quality_desc),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MirrorQualityPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = uiState.mirrorQualityPreset == preset,
                                    onClick = { onMirrorQualityPresetSelected(preset) },
                                    label = { Text(stringResource(preset.labelRes)) },
                                )
                            }
                        }
                        if (uiState.mirrorQualityPreset == MirrorQualityPreset.Custom) {
                            QualityField(
                                label = stringResource(R.string.settings_mirror_custom_resolution_title),
                                desc = stringResource(R.string.settings_mirror_custom_resolution_desc),
                                value = uiState.mirrorCustomResolution,
                                onValueChange = onMirrorCustomResolutionChanged,
                                error = uiState.mirrorCustomResolutionError,
                            )
                            QualityField(
                                label = stringResource(R.string.settings_mirror_custom_fps_title),
                                desc = stringResource(R.string.settings_mirror_custom_fps_desc),
                                value = uiState.mirrorCustomFps,
                                onValueChange = onMirrorCustomFpsChanged,
                                error = uiState.mirrorCustomFpsError,
                                suffix = stringResource(R.string.unit_fps),
                            )
                            QualityField(
                                label = stringResource(R.string.settings_mirror_custom_bitrate_title),
                                desc = stringResource(R.string.settings_mirror_custom_bitrate_desc),
                                value = uiState.mirrorCustomBitrateMbps,
                                onValueChange = onMirrorCustomBitrateMbpsChanged,
                                error = uiState.mirrorCustomBitrateError,
                                suffix = stringResource(R.string.unit_mbps),
                            )
                        }
                    }
                }
            }

            item {
                SettingGroupCard {
                    SettingBlock(
                        icon = Icons.Outlined.Videocam,
                        title = stringResource(R.string.settings_camera_quality_title),
                        description = stringResource(R.string.settings_camera_quality_desc),
                    ) {
                        QualityField(
                            label = stringResource(R.string.settings_camera_resolution_title),
                            desc = stringResource(R.string.settings_mirror_custom_resolution_desc),
                            value = uiState.cameraResolution,
                            onValueChange = onCameraResolutionChanged,
                            error = uiState.cameraResolutionError,
                        )
                        QualityField(
                            label = stringResource(R.string.settings_camera_fps_title),
                            desc = stringResource(R.string.settings_mirror_custom_fps_desc),
                            value = uiState.cameraFps,
                            onValueChange = onCameraFpsChanged,
                            error = uiState.cameraFpsError,
                            suffix = stringResource(R.string.unit_fps),
                        )
                        QualityField(
                            label = stringResource(R.string.settings_camera_bitrate_title),
                            desc = stringResource(R.string.settings_mirror_custom_bitrate_desc),
                            value = uiState.cameraBitrateMbps,
                            onValueChange = onCameraBitrateMbpsChanged,
                            error = uiState.cameraBitrateError,
                            suffix = stringResource(R.string.unit_mbps),
                        )
                    }
                }
            }

            item {
                SettingGroupCard {
                    SettingBlock(
                        icon = Icons.Outlined.Speed,
                        title = stringResource(R.string.settings_status_refresh_title),
                        description = stringResource(R.string.settings_status_refresh_desc),
                    ) {
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = uiState.statusRefreshIntervalMs,
                            onValueChange = onStatusRefreshIntervalChanged,
                            singleLine = true,
                            suffix = { Text(stringResource(R.string.unit_ms)) },
                            isError = uiState.statusRefreshIntervalError != null,
                            supportingText = uiState.statusRefreshIntervalError?.let { { Text(it) } },
                        )
                    }
                }
            }

            item {
                SettingGroupCard {
                    SettingBlock(
                        icon = Icons.Outlined.Tune,
                        title = stringResource(R.string.settings_ui_style_title),
                        description = stringResource(R.string.settings_ui_style_desc),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            UiStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = uiState.uiStyle == style,
                                    onClick = { onUiStyleSelected(style) },
                                    label = { Text(stringResource(style.labelRes)) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingGroupCard {
                    SettingBlock(
                        icon = Icons.Outlined.DarkMode,
                        title = stringResource(R.string.settings_theme_mode_title),
                        description = stringResource(R.string.settings_theme_mode_desc),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = uiState.themeMode == mode,
                                    onClick = { onThemeModeSelected(mode) },
                                    label = { Text(stringResource(mode.labelRes)) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingGroupCard {
                    SettingBlock(
                        icon = Icons.Outlined.Language,
                        title = stringResource(R.string.settings_language),
                        description = stringResource(R.string.settings_language_desc),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AppLanguage.entries.forEach { language ->
                                FilterChip(
                                    selected = currentLanguage == language,
                                    onClick = {
                                        currentLanguage = language
                                        onLanguageSelected(language)
                                    },
                                    label = { Text(stringResource(language.labelRes)) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingGroupCard {
                    var advancedExpanded by remember { mutableStateOf(false) }
                    SettingBlock(
                        icon = Icons.Outlined.Public,
                        title = stringResource(R.string.settings_github_mirror_title),
                        description = stringResource(R.string.settings_github_mirror_desc),
                    ) {
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = uiState.githubMirror,
                            onValueChange = onGithubMirrorChanged,
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.settings_github_mirror_placeholder)) },
                            isError = uiState.githubMirrorError != null,
                            supportingText = {
                                Text(
                                    uiState.githubMirrorError
                                        ?: stringResource(R.string.settings_github_mirror_hint),
                                )
                            },
                        )
                        TextButton(onClick = { advancedExpanded = !advancedExpanded }) {
                            Text(
                                stringResource(
                                    if (advancedExpanded) {
                                        R.string.settings_mirror_advanced_hide
                                    } else {
                                        R.string.settings_mirror_advanced_show
                                    },
                                ),
                            )
                        }
                        if (advancedExpanded) {
                            Text(
                                text = stringResource(R.string.settings_mirror_advanced_desc),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            OutlinedTextField(
                                modifier = Modifier.fillMaxWidth(),
                                value = uiState.mirrorWebTemplate,
                                onValueChange = onMirrorWebTemplateChanged,
                                singleLine = true,
                                label = { Text(stringResource(R.string.settings_mirror_web_template_label)) },
                                isError = uiState.mirrorWebTemplateError != null,
                                supportingText = uiState.mirrorWebTemplateError?.let { error -> { Text(error) } },
                            )
                            OutlinedTextField(
                                modifier = Modifier.fillMaxWidth(),
                                value = uiState.mirrorApiTemplate,
                                onValueChange = onMirrorApiTemplateChanged,
                                singleLine = true,
                                label = { Text(stringResource(R.string.settings_mirror_api_template_label)) },
                                isError = uiState.mirrorApiTemplateError != null,
                                supportingText = uiState.mirrorApiTemplateError?.let { error -> { Text(error) } },
                            )
                            TextButton(
                                onClick = onResetMirrorTemplates,
                                enabled = uiState.mirrorWebTemplate != GitHubMirror.DefaultWebTemplate ||
                                    uiState.mirrorApiTemplate != GitHubMirror.DefaultApiTemplate,
                            ) {
                                Text(stringResource(R.string.settings_mirror_reset))
                            }
                        }
                    }
                }
            }

            item {
                SettingGroupCard {
                    SettingBlock(
                        icon = Icons.Outlined.SystemUpdate,
                        title = stringResource(R.string.settings_update_check_title),
                        description = updateDescription,
                        onClick = onCheckForUpdatesClick,
                    ) {
                        when (val download = uiState.updateDownload) {
                            UpdateDownloadStatus.Idle -> Unit
                            is UpdateDownloadStatus.Downloading -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LinearProgressIndicator(
                                        progress = { download.progress },
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.settings_update_downloading,
                                            (download.progress * 100).toInt(),
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            is UpdateDownloadStatus.Downloaded -> {
                                TextButton(onClick = onInstallUpdateClick) {
                                    Text(stringResource(R.string.settings_update_install))
                                }
                            }
                            UpdateDownloadStatus.Failed -> {
                                Text(
                                    text = stringResource(R.string.settings_update_download_failed),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                TextButton(onClick = onDownloadUpdateClick) {
                                    Text(stringResource(R.string.settings_update_download))
                                }
                            }
                        }
                        if (uiState.updateStatus is UpdateCheckStatus.UpdateAvailable &&
                            uiState.updateDownload is UpdateDownloadStatus.Idle
                        ) {
                            TextButton(onClick = onDownloadUpdateClick) {
                                Text(stringResource(R.string.settings_update_download))
                            }
                        }
                    }
                    SettingBlock(
                        icon = Icons.Outlined.BugReport,
                        title = stringResource(R.string.settings_diagnostics_title),
                        description = stringResource(R.string.settings_diagnostics_desc),
                        onClick = onDiagnosticsClick,
                    )
                    SettingBlock(
                        icon = Icons.Outlined.CleaningServices,
                        title = stringResource(R.string.settings_clear_recent_devices_title),
                        description = stringResource(R.string.settings_clear_recent_devices_desc),
                        onClick = onClearRecentDevicesClicked,
                    )
                }
            }

            item {
                SettingGroupCard {
                    SettingBlock(
                        icon = Icons.Outlined.MenuBook,
                        title = stringResource(R.string.settings_user_guide_title),
                        description = stringResource(R.string.settings_user_guide_desc),
                        onClick = onUserGuideClick,
                    )
                    SettingBlock(
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        title = stringResource(R.string.settings_project_url_title),
                        description = "ThePZY3473/SkyADB",
                        onClick = { uriHandler.openUri(ProjectUrl) },
                    )
                    SettingBlock(
                        icon = Icons.Outlined.Email,
                        title = stringResource(R.string.settings_contact_title),
                        description = contactDesc,
                        onLongClick = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard.setPrimaryClip(ClipData.newPlainText("Email", ContactEmail))
                            Toast.makeText(
                                context,
                                context.getString(R.string.settings_contact_copied),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                    )
                }
            }
        }

        pendingAdbImplementation?.let { target ->
            AlertDialog(
                onDismissRequest = { pendingAdbImplementation = null },
                title = { Text(stringResource(R.string.settings_adb_switch_confirm_title)) },
                text = {
                    Text(
                        stringResource(
                            if (target == AdbImplementation.OriginalAdb) {
                                R.string.settings_adb_switch_confirm_message_to_original
                            } else {
                                R.string.settings_adb_switch_confirm_message_to_kadb
                            },
                        ),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingAdbImplementation = null
                            onAdbImplementationChanged(target)
                        },
                    ) {
                        Text(stringResource(R.string.settings_adb_switch_confirm_action))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingAdbImplementation = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        }
    }
}

private const val ProjectUrl = "https://github.com/ThePZY3473/SkyADB"
private const val ContactEmail = "CutePZY@qq.com"

/** 画质参数输入项：标签 + 说明 + 输入框。 */
@Composable
private fun QualityField(
    label: String,
    desc: String,
    value: String,
    onValueChange: (String) -> Unit,
    error: String? = null,
    suffix: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = desc,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            suffix = suffix?.let { { Text(it) } },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
        )
    }
}

@Preview(name = "设置页", showBackground = true, widthDp = 390)
@Composable
private fun SettingsContentPreview() {
    AdbManagerTheme(dynamicColor = false) {
        SettingsContent(
            uiState = SettingsUiState(),
            onDefaultPortChanged = {},
            onConnectionTimeoutChanged = {},
            onCommandTimeoutChanged = {},
            onScanRangesChanged = {},
            onThemeModeSelected = {},
            onUiStyleSelected = {},
            onMirrorQualityPresetSelected = {},
            onMirrorCustomResolutionChanged = {},
            onMirrorCustomFpsChanged = {},
            onMirrorCustomBitrateMbpsChanged = {},
            onCameraResolutionChanged = {},
            onCameraFpsChanged = {},
            onCameraBitrateMbpsChanged = {},
            onStatusRefreshIntervalChanged = {},
            onAdbImplementationChanged = {},
            onAdbServerPortChanged = {},
            onLanguageSelected = {},
            onClearRecentDevicesClicked = {},
            onDiagnosticsClick = {},
            onUserGuideClick = {},
            onGithubMirrorChanged = {},
            onMirrorWebTemplateChanged = {},
            onMirrorApiTemplateChanged = {},
            onResetMirrorTemplates = {},
            onCheckForUpdatesClick = {},
            onDownloadUpdateClick = {},
            onInstallUpdateClick = {},
        )
    }
}
