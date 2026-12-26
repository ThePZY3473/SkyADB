package com.CutePZY.SkyADB.ui.miuix.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.data.AdbImplementation
import com.CutePZY.SkyADB.data.ThemeMode
import com.CutePZY.SkyADB.data.UiStyle
import com.CutePZY.SkyADB.i18n.AppLanguage
import com.CutePZY.SkyADB.net.GitHubMirror
import com.CutePZY.SkyADB.scrcpy.MirrorQualityPreset
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.FlatButton
import com.CutePZY.SkyADB.ui.miuix.components.MiuixErrorText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixHintText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.PreferenceIcon
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import com.CutePZY.SkyADB.ui.miuix.components.miuixCardShadow
import com.CutePZY.SkyADB.ui.settings.SettingsUiState
import com.CutePZY.SkyADB.ui.settings.SettingsViewModel
import com.CutePZY.SkyADB.ui.settings.UpdateCheckStatus
import com.CutePZY.SkyADB.ui.settings.UpdateDownloadStatus
import com.CutePZY.SkyADB.ui.theme.AppDimens
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Clear
import top.yukonga.miuix.kmp.icon.extended.Email
import top.yukonga.miuix.kmp.icon.extended.Forward
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.icon.extended.Report
import top.yukonga.miuix.kmp.icon.extended.ScreenCapture
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.Timer
import top.yukonga.miuix.kmp.icon.extended.Translate
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.Update
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun SettingsScreen(
    bottomPadding: Dp = 0.dp,
    onDiagnosticsClick: () -> Unit = {},
    onUserGuideClick: () -> Unit = {},
    onCheckForUpdatesClick: (() -> Unit)? = null,
    viewModel: SettingsViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val checkForUpdates = onCheckForUpdatesClick ?: viewModel::checkForUpdates

    MiuixSettingsContent(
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
        onCheckForUpdatesClick = checkForUpdates,
        onDownloadUpdateClick = viewModel::downloadUpdate,
        onInstallUpdateClick = viewModel::installDownloadedUpdate,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MiuixSettingsContent(
    bottomPadding: Dp,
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
    var advancedMirrorExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingAdbImplementation by remember { mutableStateOf<AdbImplementation?>(null) }
    val currentVersionLabel = stringResource(R.string.settings_update_current_version, uiState.currentVersion)
    val updateStatusText = when (val status = uiState.updateStatus) {
        UpdateCheckStatus.Idle -> currentVersionLabel
        UpdateCheckStatus.Checking -> stringResource(R.string.settings_update_checking)
        UpdateCheckStatus.Latest -> stringResource(R.string.settings_update_latest)
        is UpdateCheckStatus.UpdateAvailable ->
            stringResource(R.string.settings_update_available, status.latestVersion)
        UpdateCheckStatus.Failed -> stringResource(R.string.settings_update_failed)
    }
    val updateDescription = if (uiState.updateStatus is UpdateCheckStatus.Idle) {
        updateStatusText
    } else {
        "$currentVersionLabel · $updateStatusText"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(title = stringResource(R.string.settings_title))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                top = 12.dp,
                end = 20.dp,
                bottom = 20.dp + bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SettingCard {
                    SettingHeader(
                        icon = MiuixIcons.Settings,
                        title = stringResource(R.string.settings_adb_implementation_title),
                        description = stringResource(R.string.settings_adb_implementation_desc),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_adb_original_switch_title),
                                style = MiuixTheme.textStyles.body1,
                            )
                            MiuixHintText(stringResource(R.string.settings_adb_original_switch_desc))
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
                    if (uiState.adbImplementation == AdbImplementation.OriginalAdb) {
                        SettingHeader(
                            icon = MiuixIcons.Link,
                            title = stringResource(R.string.settings_adb_server_port_title),
                            description = stringResource(R.string.settings_adb_server_port_desc),
                        )
                        SettingTextField(
                            value = uiState.adbServerPort,
                            onValueChange = onAdbServerPortChanged,
                            error = uiState.adbServerPortError,
                            suffix = stringResource(R.string.unit_port),
                            keyboardType = KeyboardType.Number,
                        )
                    }
                }
            }

            item {
                SettingCard {
                    SettingHeader(
                        icon = MiuixIcons.Link,
                        title = stringResource(R.string.settings_default_port_title),
                        description = stringResource(R.string.settings_default_port_desc),
                    )
                    SettingTextField(
                        value = uiState.defaultPort,
                        onValueChange = onDefaultPortChanged,
                        error = uiState.defaultPortError,
                        suffix = stringResource(R.string.unit_port),
                        keyboardType = KeyboardType.Number,
                    )
                    SettingHeader(
                        icon = MiuixIcons.Timer,
                        title = stringResource(R.string.settings_connection_timeout_title),
                        description = stringResource(R.string.settings_connection_timeout_desc),
                    )
                    SettingTextField(
                        value = uiState.connectionTimeoutSeconds,
                        onValueChange = onConnectionTimeoutChanged,
                        error = uiState.connectionTimeoutError,
                        suffix = stringResource(R.string.unit_seconds),
                        keyboardType = KeyboardType.Number,
                    )
                    SettingHeader(
                        icon = MiuixIcons.Timer,
                        title = stringResource(R.string.settings_command_timeout_title),
                        description = stringResource(R.string.settings_command_timeout_desc),
                    )
                    SettingTextField(
                        value = uiState.commandTimeoutSeconds,
                        onValueChange = onCommandTimeoutChanged,
                        error = uiState.commandTimeoutError,
                        suffix = stringResource(R.string.unit_seconds),
                        keyboardType = KeyboardType.Number,
                    )
                    SettingHeader(
                        icon = MiuixIcons.Search,
                        title = stringResource(R.string.settings_scan_ranges_title),
                        description = stringResource(R.string.settings_scan_ranges_desc),
                    )
                    SettingTextField(
                        value = uiState.scanRanges,
                        onValueChange = onScanRangesChanged,
                        error = uiState.scanRangesError,
                        placeholder = stringResource(R.string.settings_scan_ranges_placeholder),
                        singleLine = false,
                        minLines = 1,
                        maxLines = 4,
                    )
                }
            }

            item {
                SettingCard {
                    SettingHeader(
                        icon = MiuixIcons.Tune,
                        title = stringResource(R.string.settings_mirror_quality_title),
                        description = stringResource(R.string.settings_mirror_quality_desc),
                    )
                    ChoiceRow(
                        options = MirrorQualityPreset.entries.map { stringResource(it.labelRes) },
                        selectedIndex = MirrorQualityPreset.entries.indexOf(uiState.mirrorQualityPreset),
                        onSelected = { onMirrorQualityPresetSelected(MirrorQualityPreset.entries[it]) },
                    )
                    if (uiState.mirrorQualityPreset == MirrorQualityPreset.Custom) {
                        SettingHeader(
                            title = stringResource(R.string.settings_mirror_custom_resolution_title),
                            description = stringResource(R.string.settings_mirror_custom_resolution_desc),
                        )
                        SettingTextField(
                            value = uiState.mirrorCustomResolution,
                            onValueChange = onMirrorCustomResolutionChanged,
                            error = uiState.mirrorCustomResolutionError,
                        )
                        SettingHeader(
                            title = stringResource(R.string.settings_mirror_custom_fps_title),
                            description = stringResource(R.string.settings_mirror_custom_fps_desc),
                        )
                        SettingTextField(
                            value = uiState.mirrorCustomFps,
                            onValueChange = onMirrorCustomFpsChanged,
                            error = uiState.mirrorCustomFpsError,
                            suffix = stringResource(R.string.unit_fps),
                            keyboardType = KeyboardType.Number,
                        )
                        SettingHeader(
                            title = stringResource(R.string.settings_mirror_custom_bitrate_title),
                            description = stringResource(R.string.settings_mirror_custom_bitrate_desc),
                        )
                        SettingTextField(
                            value = uiState.mirrorCustomBitrateMbps,
                            onValueChange = onMirrorCustomBitrateMbpsChanged,
                            error = uiState.mirrorCustomBitrateError,
                            suffix = stringResource(R.string.unit_mbps),
                            keyboardType = KeyboardType.Number,
                        )
                    }
                }
            }

            item {
                SettingCard {
                    SettingHeader(
                        icon = MiuixIcons.ScreenCapture,
                        title = stringResource(R.string.settings_camera_quality_title),
                        description = stringResource(R.string.settings_camera_quality_desc),
                    )
                    SettingHeader(
                        title = stringResource(R.string.settings_camera_resolution_title),
                        description = stringResource(R.string.settings_mirror_custom_resolution_desc),
                    )
                    SettingTextField(
                        value = uiState.cameraResolution,
                        onValueChange = onCameraResolutionChanged,
                        error = uiState.cameraResolutionError,
                    )
                    SettingHeader(
                        title = stringResource(R.string.settings_camera_fps_title),
                        description = stringResource(R.string.settings_mirror_custom_fps_desc),
                    )
                    SettingTextField(
                        value = uiState.cameraFps,
                        onValueChange = onCameraFpsChanged,
                        error = uiState.cameraFpsError,
                        suffix = stringResource(R.string.unit_fps),
                        keyboardType = KeyboardType.Number,
                    )
                    SettingHeader(
                        title = stringResource(R.string.settings_camera_bitrate_title),
                        description = stringResource(R.string.settings_mirror_custom_bitrate_desc),
                    )
                    SettingTextField(
                        value = uiState.cameraBitrateMbps,
                        onValueChange = onCameraBitrateMbpsChanged,
                        error = uiState.cameraBitrateError,
                        suffix = stringResource(R.string.unit_mbps),
                        keyboardType = KeyboardType.Number,
                    )
                }
            }

            item {
                SettingCard {
                    SettingHeader(
                        icon = MiuixIcons.Timer,
                        title = stringResource(R.string.settings_status_refresh_title),
                        description = stringResource(R.string.settings_status_refresh_desc),
                    )
                    SettingTextField(
                        value = uiState.statusRefreshIntervalMs,
                        onValueChange = onStatusRefreshIntervalChanged,
                        error = uiState.statusRefreshIntervalError,
                        suffix = stringResource(R.string.unit_ms),
                        keyboardType = KeyboardType.Number,
                    )
                }
            }

            item {
                SettingCard {
                    SettingHeader(
                        icon = MiuixIcons.Settings,
                        title = stringResource(R.string.settings_ui_style_title),
                        description = stringResource(R.string.settings_ui_style_desc),
                    )
                    ChoiceRow(
                        options = UiStyle.entries.map { stringResource(it.labelRes) },
                        selectedIndex = UiStyle.entries.indexOf(uiState.uiStyle),
                        onSelected = { onUiStyleSelected(UiStyle.entries[it]) },
                    )
                    SettingHeader(
                        icon = MiuixIcons.Theme,
                        title = stringResource(R.string.settings_theme_mode_title),
                        description = stringResource(R.string.settings_theme_mode_desc),
                    )
                    ChoiceRow(
                        options = ThemeMode.entries.map { stringResource(it.labelRes) },
                        selectedIndex = ThemeMode.entries.indexOf(uiState.themeMode),
                        onSelected = { onThemeModeSelected(ThemeMode.entries[it]) },
                    )
                    SettingHeader(
                        icon = MiuixIcons.Translate,
                        title = stringResource(R.string.settings_language),
                        description = stringResource(R.string.settings_language_desc),
                    )
                    ChoiceRow(
                        options = AppLanguage.entries.map { stringResource(it.labelRes) },
                        selectedIndex = AppLanguage.entries.indexOf(currentLanguage),
                        onSelected = {
                            currentLanguage = AppLanguage.entries[it]
                            onLanguageSelected(currentLanguage)
                        },
                    )
                }
            }

            item {
                SettingCard {
                    SettingHeader(
                        icon = MiuixIcons.Link,
                        title = stringResource(R.string.settings_github_mirror_title),
                        description = stringResource(R.string.settings_github_mirror_desc),
                    )
                    SettingTextField(
                        value = uiState.githubMirror,
                        onValueChange = onGithubMirrorChanged,
                        error = uiState.githubMirrorError,
                        hint = stringResource(R.string.settings_github_mirror_hint),
                        placeholder = stringResource(R.string.settings_github_mirror_placeholder),
                    )
                    FlatButton(
                        onClick = { advancedMirrorExpanded = !advancedMirrorExpanded },
                        primary = true,
                    ) {
                        Text(
                            stringResource(
                                if (advancedMirrorExpanded) {
                                    R.string.settings_mirror_advanced_hide
                                } else {
                                    R.string.settings_mirror_advanced_show
                                },
                            ),
                        )
                    }
                    if (advancedMirrorExpanded) {
                        MiuixHintText(stringResource(R.string.settings_mirror_advanced_desc))
                        SettingHeader(
                            title = stringResource(R.string.settings_mirror_web_template_label),
                        )
                        SettingTextField(
                            value = uiState.mirrorWebTemplate,
                            onValueChange = onMirrorWebTemplateChanged,
                            error = uiState.mirrorWebTemplateError,
                        )
                        SettingHeader(
                            title = stringResource(R.string.settings_mirror_api_template_label),
                        )
                        SettingTextField(
                            value = uiState.mirrorApiTemplate,
                            onValueChange = onMirrorApiTemplateChanged,
                            error = uiState.mirrorApiTemplateError,
                        )
                        FlatButton(
                            onClick = onResetMirrorTemplates,
                            enabled = uiState.mirrorWebTemplate != GitHubMirror.DefaultWebTemplate ||
                                uiState.mirrorApiTemplate != GitHubMirror.DefaultApiTemplate,
                            primary = true,
                        ) {
                            Text(stringResource(R.string.settings_mirror_reset))
                        }
                    }
                }
            }

            item {
                SettingCard {
                    ArrowPreference(
                        title = stringResource(R.string.settings_update_check_title),
                        summary = updateDescription,
                        startAction = { PreferenceIcon(MiuixIcons.Update) },
                        insideMargin = PaddingValues(0.dp),
                        onClick = onCheckForUpdatesClick,
                    )
                    when (val download = uiState.updateDownload) {
                        UpdateDownloadStatus.Idle -> Unit
                        is UpdateDownloadStatus.Downloading -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LinearProgressIndicator(
                                    progress = download.progress.coerceIn(0f, 1f),
                                    modifier = Modifier.weight(1f),
                                )
                                MiuixHintText(
                                    stringResource(
                                        R.string.settings_update_downloading,
                                        (download.progress * 100).toInt(),
                                    ),
                                )
                            }
                        }
                        is UpdateDownloadStatus.Downloaded -> {
                            FlatButton(onClick = onInstallUpdateClick, primary = true) {
                                Text(stringResource(R.string.settings_update_install))
                            }
                        }
                        UpdateDownloadStatus.Failed -> {
                            MiuixErrorText(stringResource(R.string.settings_update_download_failed))
                            FlatButton(onClick = onDownloadUpdateClick, primary = true) {
                                Text(stringResource(R.string.settings_update_download))
                            }
                        }
                    }
                    if (uiState.updateStatus is UpdateCheckStatus.UpdateAvailable &&
                        uiState.updateDownload is UpdateDownloadStatus.Idle
                    ) {
                        FlatButton(onClick = onDownloadUpdateClick, primary = true) {
                            Text(stringResource(R.string.settings_update_download))
                        }
                    }
                    ArrowPreference(
                        title = stringResource(R.string.settings_diagnostics_title),
                        summary = stringResource(R.string.settings_diagnostics_desc),
                        startAction = { PreferenceIcon(MiuixIcons.Report) },
                        insideMargin = PaddingValues(0.dp),
                        onClick = onDiagnosticsClick,
                    )
                    ArrowPreference(
                        title = stringResource(R.string.settings_clear_recent_devices_title),
                        summary = stringResource(R.string.settings_clear_recent_devices_desc),
                        startAction = { PreferenceIcon(MiuixIcons.Clear) },
                        insideMargin = PaddingValues(0.dp),
                        onClick = onClearRecentDevicesClicked,
                    )
                }
            }

            item {
                SettingCard {
                    ArrowPreference(
                        title = stringResource(R.string.settings_user_guide_title),
                        summary = stringResource(R.string.settings_user_guide_desc),
                        startAction = { PreferenceIcon(MiuixIcons.Notes) },
                        insideMargin = PaddingValues(0.dp),
                        onClick = onUserGuideClick,
                    )
                    ArrowPreference(
                        title = stringResource(R.string.settings_project_url_title),
                        summary = "ThePZY3473/SkyADB",
                        startAction = { PreferenceIcon(MiuixIcons.Forward) },
                        insideMargin = PaddingValues(0.dp),
                        onClick = { uriHandler.openUri(ProjectUrl) },
                    )
                    ArrowPreference(
                        title = stringResource(R.string.settings_contact_title),
                        summary = stringResource(R.string.settings_contact_desc),
                        startAction = { PreferenceIcon(MiuixIcons.Email) },
                        insideMargin = PaddingValues(0.dp),
                        onClick = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Email", ContactEmail))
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
            WindowDialog(
                show = true,
                onDismissRequest = { pendingAdbImplementation = null },
                title = stringResource(R.string.settings_adb_switch_confirm_title),
                summary = stringResource(
                    if (target == AdbImplementation.OriginalAdb) {
                        R.string.settings_adb_switch_confirm_message_to_original
                    } else {
                        R.string.settings_adb_switch_confirm_message_to_kadb
                    },
                ),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { pendingAdbImplementation = null },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {
                            pendingAdbImplementation = null
                            onAdbImplementationChanged(target)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(stringResource(R.string.settings_adb_switch_confirm_action))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingCard(content: @Composable ColumnScope.() -> Unit) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .miuixCardShadow(),
        cornerRadius = AppDimens.CardRadius,
        insideMargin = PaddingValues(16.dp),
        colors = CardDefaults.defaultColors(
            color = if (isDark) {
                MiuixTheme.colorScheme.surfaceContainerHighest
            } else {
                MiuixTheme.colorScheme.surfaceContainer
            },
        ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun SettingHeader(
    title: String,
    description: String? = null,
    icon: ImageVector? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            PreferenceIcon(icon)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.body1,
            )
            if (!description.isNullOrBlank()) {
                MiuixHintText(description)
            }
        }
    }
}

@Composable
private fun SettingTextField(
    value: String,
    onValueChange: (String) -> Unit,
    error: String? = null,
    hint: String? = null,
    suffix: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 4,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = placeholder.orEmpty(),
        useLabelAsPlaceholder = !placeholder.isNullOrEmpty(),
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        trailingIcon = if (suffix != null) {
            { Text(suffix, color = MiuixTheme.colorScheme.onSurfaceVariantSummary) }
        } else {
            null
        },
    )
    if (error != null) {
        MiuixErrorText(error)
    } else if (hint != null) {
        MiuixHintText(hint)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { index, label ->
            Button(
                onClick = { onSelected(index) },
                minWidth = 0.dp,
                minHeight = 36.dp,
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = if (index == selectedIndex) {
                    ButtonDefaults.buttonColorsPrimary()
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Text(label)
            }
        }
    }
}

private const val ProjectUrl = "https://github.com/ThePZY3473/SkyADB"
private const val ContactEmail = "CutePZY@qq.com"
