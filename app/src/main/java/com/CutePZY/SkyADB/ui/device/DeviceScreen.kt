package com.CutePZY.SkyADB.ui.device

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InstallDesktop
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.CutePZY.SkyADB.ui.components.AppTopBar as TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.adb.AdbSessionKind
import com.CutePZY.SkyADB.data.AdbImplementation
import com.CutePZY.SkyADB.model.ConnectionState
import com.CutePZY.SkyADB.model.DeviceInfo
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.model.RebootMode
import com.CutePZY.SkyADB.ui.components.AppStatusBadge
import com.CutePZY.SkyADB.ui.components.SectionHeader
import com.CutePZY.SkyADB.ui.components.ToolActionCard
import com.CutePZY.SkyADB.ui.pairing.QrScanScreen
import com.CutePZY.SkyADB.ui.shared.SharedToolKeys
import com.CutePZY.SkyADB.ui.theme.AppDimens
import com.CutePZY.SkyADB.ui.theme.AdbManagerTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceScreen(
    bottomPadding: Dp = 0.dp,
    onMirrorClick: () -> Unit = {},
    onWatchClick: () -> Unit = {},
    onAppsClick: () -> Unit = {},
    onLocalAppsClick: () -> Unit = {},
    onCameraClick: () -> Unit = {},
    onGalleryClick: () -> Unit = {},
    onInstallClick: () -> Unit = {},
    onDownloadClick: () -> Unit = {},
    onFilesClick: () -> Unit = {},
    onScreenshotClick: () -> Unit = {},
    onRemoteClick: () -> Unit = {},
    onStatusClick: () -> Unit = {},
    onLogsClick: () -> Unit = {},
    onShellClick: () -> Unit = {},
    onAdbShellClick: () -> Unit = {},
    onUploadClick: () -> Unit = {},
    onPullClick: () -> Unit = {},
    onStorageOverviewClick: () -> Unit = {},
    onAdb5555Click: (Int) -> Unit = {},
    onScanQrClick: () -> Unit = {},
    viewModel: DeviceViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    var showAdbPortDialog by remember { mutableStateOf(false) }
    var fastbootPanel by rememberSaveable { mutableStateOf<FastbootPanel?>(null) }

    DeviceContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onMirrorClick = onMirrorClick,
        onWatchClick = onWatchClick,
        onAppsClick = onAppsClick,
        onLocalAppsClick = onLocalAppsClick,
        onCameraClick = onCameraClick,
        onGalleryClick = onGalleryClick,
        onInstallClick = onInstallClick,
        onDownloadClick = onDownloadClick,
        onFilesClick = onFilesClick,
        onScreenshotClick = onScreenshotClick,
        onRemoteClick = onRemoteClick,
        onStatusClick = onStatusClick,
        onLogsClick = onLogsClick,
        onShellClick = onShellClick,
        onAdbShellClick = onAdbShellClick,
        onUploadClick = onUploadClick,
        onPullClick = onPullClick,
        onAdb5555Click = { showAdbPortDialog = true },
        onStorageClick = onStorageOverviewClick,
        onDismissStorageClick = viewModel::dismissStorageOverview,
        onScanQrClick = onScanQrClick,
        onScanResult = viewModel::connectToScanResult,
        onRefreshClick = viewModel::refreshDeviceInfo,
        onToggleInfoClick = viewModel::toggleInfoExpanded,
        onReboot = viewModel::reboot,
        onFastbootAction = { fastbootPanel = it },
        onAdbServerStart = viewModel::startAdbServer,
        onAdbServerStop = viewModel::stopAdbServer,
        onAdbServerRestart = viewModel::restartAdbServer,
    )
    FastbootActions(
        panel = fastbootPanel,
        currentSlot = uiState.fastbootSummary?.values?.get("current-slot"),
        onClosed = { fastbootPanel = null },
        onRefresh = viewModel::refreshDeviceInfo,
    )
    if (showAdbPortDialog) {
        AdbPortDialog(
            onDismiss = { showAdbPortDialog = false },
            onConfirm = { port ->
                showAdbPortDialog = false
                onAdb5555Click(port)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceContent(
    bottomPadding: Dp = 0.dp,
    uiState: DeviceUiState,
    onMirrorClick: () -> Unit,
    onWatchClick: () -> Unit,
    onAppsClick: () -> Unit,
    onLocalAppsClick: () -> Unit,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onInstallClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onFilesClick: () -> Unit,
    onScreenshotClick: () -> Unit,
    onRemoteClick: () -> Unit,
    onStatusClick: () -> Unit,
    onLogsClick: () -> Unit,
    onShellClick: () -> Unit,
    onAdbShellClick: () -> Unit,
    onUploadClick: () -> Unit,
    onPullClick: () -> Unit,
    onAdb5555Click: () -> Unit,
    onStorageClick: () -> Unit,
    onDismissStorageClick: () -> Unit,
    onScanQrClick: () -> Unit,
    onScanResult: (host: String, port: Int) -> Unit,
    onRefreshClick: () -> Unit,
    onToggleInfoClick: () -> Unit,
    onReboot: (RebootMode) -> Unit = {},
    onFastbootAction: (FastbootPanel) -> Unit = {},
    onAdbServerStart: () -> Unit = {},
    onAdbServerStop: () -> Unit = {},
    onAdbServerRestart: () -> Unit = {},
) {
    var showQrDialog by remember { mutableStateOf(false) }
    var showScanScreen by remember { mutableStateOf(false) }
    var showRebootMenu by remember { mutableStateOf(false) }
    val rebootLabel = stringResource(R.string.fastboot_reboot_to)
    val fastbootUnavailable = stringResource(R.string.fastboot_not_provided)
    fun fastbootInfoValue(key: String): String {
        val raw = uiState.fastbootSummary?.values?.get(key)
        return if (key == "is-userspace") {
            when (raw) {
                "yes" -> "fastbootd"
                "no" -> "Bootloader"
                else -> fastbootUnavailable
            }
        } else {
            raw?.takeIf { it.isNotBlank() } ?: fastbootUnavailable
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.device_details_title)) },
            actions = {
                IconButton(
                    onClick = { showQrDialog = true },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.QrCode,
                        contentDescription = stringResource(R.string.qr_share_title),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = { showScanScreen = true },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.QrCodeScanner,
                        contentDescription = stringResource(R.string.qr_scan_title),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onRefreshClick,
                    enabled = !uiState.refreshing && uiState.connectionState == ConnectionState.Connected,
                    modifier = Modifier.size(36.dp),
                ) {
                    if (uiState.refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.device_refresh_info_desc),
                            modifier = Modifier.size(18.dp),
                        )
                    }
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
            verticalArrangement = Arrangement.spacedBy(AppDimens.SectionGap),
        ) {
            item {
                AdbServerStatusBar(
                    implementation = uiState.adbImplementation,
                    status = uiState.adbServerStatus,
                    busy = uiState.adbServerBusy,
                    message = uiState.adbServerMessage,
                    onStart = onAdbServerStart,
                    onStop = onAdbServerStop,
                    onRestart = onAdbServerRestart,
                )
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppDimens.CardRadius),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(AppDimens.CardPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.deviceName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.device_connect_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            if (uiState.connectionState == ConnectionState.Connected && !uiState.rebooting) {
                                Box {
                                    Box(
                                        modifier = Modifier.clickable(onClickLabel = rebootLabel) {
                                            showRebootMenu = true
                                        },
                                    ) {
                                        AppStatusBadge(state = uiState.connectionState)
                                    }
                                    DropdownMenu(
                                        expanded = showRebootMenu,
                                        onDismissRequest = { showRebootMenu = false },
                                    ) {
                                        RebootMode.entries.forEach { mode ->
                                            DropdownMenuItem(
                                                text = { Text(stringResource(mode.label)) },
                                                onClick = {
                                                    showRebootMenu = false
                                                    onReboot(mode)
                                                },
                                            )
                                        }
                                    }
                                }
                            } else {
                                AppStatusBadge(state = uiState.connectionState)
                            }
                        }
                    }
                }
            }

            if (uiState.rebootStatus != OperationStatus.Idle) {
                item { DeviceRefreshStatus(status = uiState.rebootStatus) }
            }

            item { SectionHeader(title = stringResource(R.string.section_quick_actions)) }
            item {
                QuickActionGrid(
                    sessionKind = uiState.sessionKind,
                    onMirrorClick = onMirrorClick,
                    onWatchClick = onWatchClick,
                    onAppsClick = onAppsClick,
                    onLocalAppsClick = onLocalAppsClick,
                    onCameraClick = onCameraClick,
                    onGalleryClick = onGalleryClick,
                    onInstallClick = onInstallClick,
                    onDownloadClick = onDownloadClick,
                    onFilesClick = onFilesClick,
                    onScreenshotClick = onScreenshotClick,
                    onRemoteClick = onRemoteClick,
                    onStatusClick = onStatusClick,
                    onLogsClick = onLogsClick,
                    onShellClick = onShellClick,
                    onAdbShellClick = onAdbShellClick,
                    onStorageClick = onStorageClick,
                    onUploadClick = onUploadClick,
                    onPullClick = onPullClick,
                    onAdb5555Click = onAdb5555Click,
                    onFastbootAction = onFastbootAction,
                )
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.section_system_info),
                    description = stringResource(
                        if (uiState.infoExpanded) R.string.device_info_expanded_desc else R.string.device_info_collapsed_desc,
                    ),
                    trailing = {
                        IconButton(
                            onClick = onToggleInfoClick,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = stringResource(
                                    if (uiState.infoExpanded) R.string.device_info_collapse_desc else R.string.device_info_expand_desc,
                                ),
                                modifier = Modifier.size(18.dp),
                                tint = if (uiState.infoExpanded) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    },
                )
            }
            if (uiState.infoExpanded) {
                item { DeviceRefreshStatus(status = uiState.refreshStatus) }
                item {
                    if (uiState.sessionKind == AdbSessionKind.UsbFastboot) {
                        InfoGrid(
                            items = listOf(
                                stringResource(R.string.fastboot_product) to fastbootInfoValue("product"),
                                stringResource(R.string.fastboot_serial) to fastbootInfoValue("serialno"),
                                stringResource(R.string.fastboot_bootloader_version) to fastbootInfoValue("version-bootloader"),
                                stringResource(R.string.fastboot_slot) to fastbootInfoValue("current-slot"),
                                stringResource(R.string.fastboot_mode) to fastbootInfoValue("is-userspace"),
                            ),
                        )
                    } else {
                        InfoGrid(
                            items = listOf(
                                stringResource(R.string.device_info_brand) to uiState.info.brand,
                                stringResource(R.string.device_info_manufacturer) to uiState.info.manufacturer,
                                stringResource(R.string.device_info_model) to uiState.info.model,
                                stringResource(R.string.device_info_device) to uiState.info.device,
                                stringResource(R.string.device_info_android_version) to uiState.info.androidVersion,
                                "SDK" to uiState.info.sdk,
                                "ABI" to uiState.info.abi,
                                stringResource(R.string.device_info_build) to uiState.info.buildId,
                                stringResource(R.string.device_info_security_patch) to uiState.info.securityPatch,
                                stringResource(R.string.device_info_resolution) to uiState.info.resolution,
                                stringResource(R.string.device_info_battery) to uiState.info.battery,
                            ),
                        )
                    }
                }
            }
        }
    }
    if (showScanScreen) {
        QrScanScreen(
            onResult = { host, port ->
                showScanScreen = false
                onScanResult(host, port)
            },
            onClose = { showScanScreen = false },
        )
    }
    }

    if (showQrDialog) {
        val address = uiState.connectionAddress
        val qrBitmap = remember(address) {
            address?.let { generateQrBitmap("adb connect $it", QrBitmapSizePx) }
        }
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = { Text(stringResource(R.string.qr_share_title)) },
            text = {
                when {
                    address == null -> Text(stringResource(R.string.qr_no_connection))
                    qrBitmap == null -> Text(stringResource(R.string.qr_generate_failed))
                    else -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.qr_share_desc),
                            modifier = Modifier.size(220.dp),
                        )
                        Text(
                            text = "adb connect $address",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQrDialog = false }) {
                    Text(stringResource(R.string.qr_share_close))
                }
            },
        )
    }

    if (uiState.storageLoading || uiState.storageOverview != null) {
        StorageOverviewDialog(
            loading = uiState.storageLoading,
            text = uiState.storageOverview,
            onDismiss = onDismissStorageClick,
        )
    }
}

@Composable
private fun AdbPortDialog(
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var portText by remember { mutableStateOf("5555") }
    var error by remember { mutableStateOf<String?>(null) }
    val errorText = stringResource(R.string.adb_5555_port_error)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.adb_5555_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.adb_5555_dialog_desc))
                OutlinedTextField(
                    value = portText,
                    onValueChange = { value ->
                        portText = value.filter { it.isDigit() }.take(5)
                        error = null
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.adb_5555_port_label)) },
                    isError = error != null,
                    supportingText = error?.let { text -> { Text(text) } },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val port = portText.toIntOrNull()
                    if (port == null || port !in 1..65535) {
                        error = errorText
                    } else {
                        onConfirm(port)
                    }
                },
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun StorageOverviewDialog(
    loading: Boolean,
    text: String?,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.storage_overview_title)) },
        text = {
            if (loading) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(R.string.storage_overview_scanning),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                Text(
                    text = text.orEmpty(),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_confirm))
            }
        },
    )
}

/** 生成内容为 text 的二维码 Bitmap，失败返回 null。 */
private fun generateQrBitmap(text: String, sizePx: Int): Bitmap? {
    return runCatching {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        for (x in 0 until sizePx) for (y in 0 until sizePx) {
            bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
        }
        bitmap
    }.getOrNull()
}

private const val QrBitmapSizePx = 512

/** 设备页顶部 adb server 状态栏：显示运行状态与启动/终止/重新启动操作。 */
@Composable
private fun AdbServerStatusBar(
    implementation: AdbImplementation,
    status: AdbServerStatus,
    busy: Boolean,
    message: OperationStatus,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
) {
    val isOriginal = implementation == AdbImplementation.OriginalAdb
    val running = !isOriginal || status == AdbServerStatus.Running
    val statusText = stringResource(
        when {
            !isOriginal -> R.string.adb_server_status_running
            status == AdbServerStatus.Checking -> R.string.adb_server_status_checking
            status == AdbServerStatus.Running -> R.string.adb_server_status_running
            else -> R.string.adb_server_status_stopped
        },
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimens.CardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = AppDimens.CardPadding, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.adb_server_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                CircleShape,
                            ),
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (isOriginal) {
                // 从右往左依次为：重新启动、终止、启动。
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onStart,
                        enabled = !busy && status == AdbServerStatus.Stopped,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Text(stringResource(R.string.adb_server_action_start))
                    }
                    TextButton(
                        onClick = onStop,
                        enabled = !busy && status == AdbServerStatus.Running,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Text(stringResource(R.string.adb_server_action_stop))
                    }
                    TextButton(
                        onClick = onRestart,
                        enabled = !busy && status == AdbServerStatus.Running,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Text(stringResource(R.string.adb_server_action_restart))
                    }
                }
            }
            when (message) {
                OperationStatus.Idle -> Unit
                is OperationStatus.Running -> Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is OperationStatus.Success -> Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                is OperationStatus.Failed -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = message.suggestion,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceRefreshStatus(status: OperationStatus) {
    when (status) {
        OperationStatus.Idle -> Unit
        is OperationStatus.Running -> Text(
            text = status.text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        is OperationStatus.Success -> Text(
            text = status.text,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall,
        )
        is OperationStatus.Failed -> Text(
            text = stringResource(R.string.device_status_error_format, status.text, status.suggestion),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun InfoGrid(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (label, value) ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppDimens.CardRadius),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.CardPadding, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = label,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(text = value, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun QuickActionGrid(
    sessionKind: AdbSessionKind,
    onMirrorClick: () -> Unit,
    onWatchClick: () -> Unit,
    onAppsClick: () -> Unit,
    onLocalAppsClick: () -> Unit,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onInstallClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onFilesClick: () -> Unit,
    onScreenshotClick: () -> Unit,
    onRemoteClick: () -> Unit,
    onStatusClick: () -> Unit,
    onLogsClick: () -> Unit,
    onShellClick: () -> Unit,
    onAdbShellClick: () -> Unit,
    onStorageClick: () -> Unit,
    onUploadClick: () -> Unit,
    onPullClick: () -> Unit,
    onAdb5555Click: () -> Unit,
    onFastbootAction: (FastbootPanel) -> Unit = {},
) {
    val shellLabel = stringResource(R.string.nav_shell)
    if (sessionKind == AdbSessionKind.UsbFastboot) {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SectionGap)) {
            ActionGroup(
                title = stringResource(R.string.fb_images),
                actions = listOf(
                    QuickActionSpec(
                        stringResource(R.string.fb_flash),
                        Icons.Outlined.InstallDesktop,
                        onClick = { onFastbootAction(FastbootPanel.Flash) },
                    ),
                    QuickActionSpec(
                        stringResource(R.string.fb_boot),
                        Icons.Outlined.PlayArrow,
                        onClick = { onFastbootAction(FastbootPanel.Boot) },
                    ),
                    QuickActionSpec(
                        stringResource(R.string.fb_archive),
                        Icons.Outlined.FolderOpen,
                        onClick = { onFastbootAction(FastbootPanel.Archive) },
                    ),
                ),
            )
            ActionGroup(
                title = stringResource(R.string.fb_device),
                actions = listOf(
                    QuickActionSpec(
                        stringResource(R.string.fb_slot),
                        Icons.Outlined.GridView,
                        onClick = { onFastbootAction(FastbootPanel.Slot) },
                    ),
                    QuickActionSpec(
                        stringResource(R.string.fastboot_console_title),
                        Icons.Outlined.Terminal,
                        onClick = onShellClick,
                        sharedContentKey = SharedToolKeys.Shell,
                    ),
                ),
            )
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SectionGap)) {
        ActionGroup(
            title = stringResource(R.string.group_screen),
            actions = listOf(
                QuickActionSpec(stringResource(R.string.action_mirror), Icons.Outlined.Android, onMirrorClick),
                QuickActionSpec(stringResource(R.string.action_watch), Icons.Outlined.Visibility, onWatchClick),
                QuickActionSpec(stringResource(R.string.nav_screenshot), Icons.Outlined.PhotoCamera, onScreenshotClick, SharedToolKeys.Screenshot),
                QuickActionSpec(stringResource(R.string.action_remote), Icons.Outlined.SettingsRemote, onRemoteClick, SharedToolKeys.Remote),
            ),
        )
        ActionGroup(
            title = stringResource(R.string.group_apps),
            actions = listOf(
                QuickActionSpec(stringResource(R.string.action_apps), Icons.Outlined.Apps, onAppsClick, SharedToolKeys.Apps),
                QuickActionSpec(stringResource(R.string.nav_local_apps), Icons.Outlined.PhoneAndroid, onLocalAppsClick, SharedToolKeys.LocalApps),
                QuickActionSpec(stringResource(R.string.action_install_apk), Icons.Outlined.InstallDesktop, onInstallClick, SharedToolKeys.Install),
                QuickActionSpec(stringResource(R.string.action_download_online), Icons.Outlined.Download, onDownloadClick, SharedToolKeys.Download),
            ),
        )
        ActionGroup(
            title = stringResource(R.string.group_files),
            actions = listOf(
                QuickActionSpec(stringResource(R.string.action_file_manage), Icons.Outlined.FolderOpen, onFilesClick, SharedToolKeys.Files),
                QuickActionSpec(
                    label = stringResource(R.string.action_push_to_device),
                    icon = Icons.Outlined.Upload,
                    onClick = onUploadClick,
                ),
                QuickActionSpec(
                    label = stringResource(R.string.action_pull_from_device),
                    icon = Icons.Outlined.Download,
                    onClick = onPullClick,
                ),
                QuickActionSpec(stringResource(R.string.action_storage_overview), Icons.Outlined.Storage, onStorageClick),
            ),
        )
        ActionGroup(
            title = stringResource(R.string.group_system),
            actions = listOf(
                QuickActionSpec(stringResource(R.string.action_adb_5555), Icons.Outlined.Wifi, onAdb5555Click),
                QuickActionSpec(stringResource(R.string.action_camera), Icons.Outlined.CameraAlt, onCameraClick),
                QuickActionSpec(stringResource(R.string.action_gallery), Icons.Outlined.PhotoLibrary, onGalleryClick, SharedToolKeys.Gallery),
                QuickActionSpec(stringResource(R.string.action_status), Icons.Outlined.Speed, onStatusClick),
                QuickActionSpec(stringResource(R.string.action_system_log), Icons.Outlined.Code, onLogsClick, SharedToolKeys.Logs),
                QuickActionSpec(shellLabel, Icons.Outlined.Terminal, onShellClick, SharedToolKeys.Shell),
                QuickActionSpec(stringResource(R.string.action_adb_shell), Icons.Outlined.Terminal, onAdbShellClick, SharedToolKeys.AdbShell),
            ),
        )
    }
}

/** 分组标题 + 两列快捷操作卡片。 */
@Composable
private fun ActionGroup(
    title: String,
    actions: List<QuickActionSpec>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        actions.chunked(2).forEach { rowActions ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowActions.forEach { action ->
                    ToolActionCard(
                        title = action.label,
                        icon = action.icon,
                        onClick = action.onClick,
                        modifier = Modifier.weight(1f),
                        sharedContentKey = action.sharedContentKey,
                    )
                }
                if (rowActions.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private data class QuickActionSpec(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val sharedContentKey: String? = null,
)

@Preview(name = "设备详情 - 未连接", showBackground = true, widthDp = 390)
@Composable
private fun DeviceContentDisconnectedPreview() {
    AdbManagerTheme(dynamicColor = false) {
        DeviceContent(
            uiState = DeviceUiState(),
            onMirrorClick = {},
            onWatchClick = {},
            onAppsClick = {},
            onLocalAppsClick = {},
            onCameraClick = {},
            onGalleryClick = {},
            onInstallClick = {},
            onDownloadClick = {},
            onFilesClick = {},
            onScreenshotClick = {},
            onRemoteClick = {},
            onStatusClick = {},
            onLogsClick = {},
            onShellClick = {},
            onAdbShellClick = {},
            onUploadClick = {},
            onPullClick = {},
            onAdb5555Click = {},
            onStorageClick = {},
            onDismissStorageClick = {},
            onScanQrClick = {},
            onScanResult = { _, _ -> },
            onRefreshClick = {},
            onToggleInfoClick = {},
        )
    }
}

@Preview(name = "设备详情 - 已连接", showBackground = true, widthDp = 390)
@Composable
private fun DeviceContentConnectedPreview() {
    AdbManagerTheme(dynamicColor = false) {
        DeviceContent(
            uiState = DeviceUiState(
                deviceName = "客厅电视",
                connectionState = ConnectionState.Connected,
                sessionKind = AdbSessionKind.Wifi,
                info = DeviceInfo(
                    brand = "Google",
                    model = "Android TV",
                    androidVersion = "14",
                    sdk = "34",
                    abi = "arm64-v8a",
                    resolution = "3840 x 2160",
                    battery = "未知",
                ),
            ),
            onMirrorClick = {},
            onWatchClick = {},
            onAppsClick = {},
            onLocalAppsClick = {},
            onCameraClick = {},
            onGalleryClick = {},
            onInstallClick = {},
            onDownloadClick = {},
            onFilesClick = {},
            onScreenshotClick = {},
            onRemoteClick = {},
            onStatusClick = {},
            onLogsClick = {},
            onShellClick = {},
            onAdbShellClick = {},
            onUploadClick = {},
            onPullClick = {},
            onAdb5555Click = {},
            onStorageClick = {},
            onDismissStorageClick = {},
            onScanQrClick = {},
            onScanResult = { _, _ -> },
            onRefreshClick = {},
            onToggleInfoClick = {},
        )
    }
}
