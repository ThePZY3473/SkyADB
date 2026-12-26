package com.CutePZY.SkyADB.ui.miuix.device

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.adb.AdbSessionKind
import com.CutePZY.SkyADB.data.AdbImplementation
import com.CutePZY.SkyADB.model.ConnectionState
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.model.RebootMode
import com.CutePZY.SkyADB.ui.device.AdbServerStatus
import com.CutePZY.SkyADB.ui.device.DeviceUiState
import com.CutePZY.SkyADB.ui.device.DeviceViewModel
import com.CutePZY.SkyADB.ui.device.FastbootPanel
import com.CutePZY.SkyADB.ui.miuix.components.AppIcons
import com.CutePZY.SkyADB.ui.miuix.components.AppStatusBadge
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.MiuixErrorText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixHintText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.PopupAnchor
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import com.CutePZY.SkyADB.ui.miuix.components.ToolActionEntry
import com.CutePZY.SkyADB.ui.miuix.components.miuixCardShadow
import com.CutePZY.SkyADB.ui.pairing.QrScanScreen
import com.CutePZY.SkyADB.ui.theme.AppDimens
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.icon.extended.Photos
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Scan
import top.yukonga.miuix.kmp.icon.extended.ScreenCapture
import top.yukonga.miuix.kmp.icon.extended.ScreenMirroring
import top.yukonga.miuix.kmp.icon.extended.Share
import top.yukonga.miuix.kmp.icon.extended.Show
import top.yukonga.miuix.kmp.icon.extended.Stopwatch
import top.yukonga.miuix.kmp.icon.extended.UploadCloud
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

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

    BackHandler(enabled = showScanScreen) { showScanScreen = false }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            MiuixTopBar(
                title = stringResource(R.string.device_details_title),
                actions = {
                    IconButton(
                        onClick = { showQrDialog = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Share,
                            contentDescription = stringResource(R.string.qr_share_title),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = { showScanScreen = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Scan,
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
                                imageVector = MiuixIcons.Refresh,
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .miuixCardShadow(),
                        cornerRadius = AppDimens.CardRadius,
                        insideMargin = PaddingValues(AppDimens.CardPadding),
                        colors = CardDefaults.defaultColors(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.deviceName,
                                    style = MiuixTheme.textStyles.title3,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.device_connect_hint),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    style = MiuixTheme.textStyles.body2,
                                )
                            }
                            if (uiState.connectionState == ConnectionState.Connected && !uiState.rebooting) {
                                val entries = DropdownEntry(
                                    RebootMode.entries.map { mode ->
                                        DropdownItem(
                                            text = stringResource(mode.label),
                                            onClick = { onReboot(mode) },
                                        )
                                    },
                                )
                                PopupAnchor {
                                    OverlayIconDropdownMenu(
                                        entry = entries,
                                        modifier = Modifier.semantics { contentDescription = rebootLabel },
                                    ) {
                                        AppStatusBadge(state = uiState.connectionState)
                                    }
                                }
                            } else {
                                AppStatusBadge(state = uiState.connectionState)
                            }
                        }
                    }
                }

                if (uiState.rebootStatus != OperationStatus.Idle) {
                    item { DeviceRefreshStatus(status = uiState.rebootStatus) }
                }

                if (uiState.sessionKind == AdbSessionKind.UsbFastboot) {
                    item { SectionHeader(title = stringResource(R.string.fb_images)) }
                    item {
                        ActionGrid(
                            actions = listOf(
                                QuickActionSpec(
                                    label = stringResource(R.string.fb_flash),
                                    icon = AppIcons.Install,
                                    onClick = { onFastbootAction(FastbootPanel.Flash) },
                                ),
                                QuickActionSpec(
                                    label = stringResource(R.string.fb_boot),
                                    icon = AppIcons.Power,
                                    onClick = { onFastbootAction(FastbootPanel.Boot) },
                                ),
                                QuickActionSpec(
                                    label = stringResource(R.string.fb_archive),
                                    icon = MiuixIcons.Folder,
                                    onClick = { onFastbootAction(FastbootPanel.Archive) },
                                ),
                            ),
                        )
                    }
                    item { SectionHeader(title = stringResource(R.string.fb_device)) }
                    item {
                        ActionGrid(
                            actions = listOf(
                                QuickActionSpec(
                                    label = stringResource(R.string.fb_slot),
                                    icon = MiuixIcons.GridView,
                                    onClick = { onFastbootAction(FastbootPanel.Slot) },
                                ),
                                QuickActionSpec(
                                    label = stringResource(R.string.fastboot_console_title),
                                    icon = AppIcons.Terminal,
                                    onClick = onShellClick,
                                ),
                            ),
                        )
                    }
                } else {
                    item { SectionHeader(title = stringResource(R.string.section_quick_actions)) }
                    item {
                        QuickActionGrid(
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
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = stringResource(R.string.section_system_info),
                        description = stringResource(
                            if (uiState.infoExpanded) {
                                R.string.device_info_expanded_desc
                            } else {
                                R.string.device_info_collapsed_desc
                            },
                        ),
                        trailing = {
                            IconButton(
                                onClick = onToggleInfoClick,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Info,
                                    contentDescription = stringResource(
                                        if (uiState.infoExpanded) {
                                            R.string.device_info_collapse_desc
                                        } else {
                                            R.string.device_info_expand_desc
                                        },
                                    ),
                                    modifier = Modifier.size(18.dp),
                                    tint = if (uiState.infoExpanded) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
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
        WindowDialog(
            show = true,
            onDismissRequest = { showQrDialog = false },
            title = stringResource(R.string.qr_share_title),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    address == null -> Text(
                        text = stringResource(R.string.qr_no_connection),
                        style = MiuixTheme.textStyles.body2,
                        textAlign = TextAlign.Center,
                    )
                    qrBitmap == null -> Text(
                        text = stringResource(R.string.qr_generate_failed),
                        style = MiuixTheme.textStyles.body2,
                        textAlign = TextAlign.Center,
                    )
                    else -> {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.qr_share_desc),
                            modifier = Modifier.size(220.dp),
                        )
                        Text(
                            text = "adb connect $address",
                            style = MiuixTheme.textStyles.body2,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Button(
                    onClick = { showQrDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(text = stringResource(R.string.qr_share_close))
                }
            }
        }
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
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.adb_5555_dialog_title),
        summary = stringResource(R.string.adb_5555_dialog_desc),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextField(
                value = portText,
                onValueChange = { value ->
                    portText = value.filter { it.isDigit() }.take(5)
                    error = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.adb_5555_port_label),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            if (error != null) {
                MiuixErrorText(text = error.orEmpty())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        val port = portText.toIntOrNull()
                        if (port == null || port !in 1..65535) {
                            error = errorText
                        } else {
                            onConfirm(port)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            }
        }
    }
}

@Composable
private fun StorageOverviewDialog(
    loading: Boolean,
    text: String?,
    onDismiss: () -> Unit,
) {
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.storage_overview_title),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loading) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(R.string.storage_overview_scanning),
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
            } else {
                Text(
                    text = text.orEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    fontFamily = FontFamily.Monospace,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(text = stringResource(R.string.action_confirm))
            }
        }
    }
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
        modifier = Modifier
            .fillMaxWidth()
            .miuixCardShadow(),
        cornerRadius = AppDimens.CardRadius,
        insideMargin = PaddingValues(horizontal = AppDimens.CardPadding, vertical = 10.dp),
        colors = CardDefaults.defaultColors(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.adb_server_title),
                    style = MiuixTheme.textStyles.body1,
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
                                if (running) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                CircleShape,
                            ),
                    )
                    Text(
                        text = statusText,
                        style = MiuixTheme.textStyles.footnote1,
                        color = if (running) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            if (isOriginal) {
                // 从右往左依次为：重新启动、终止、启动。
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onStart,
                        enabled = !busy && status == AdbServerStatus.Stopped,
                        minWidth = 0.dp,
                        minHeight = 36.dp,
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.adb_server_action_start))
                    }
                    Button(
                        onClick = onStop,
                        enabled = !busy && status == AdbServerStatus.Running,
                        minWidth = 0.dp,
                        minHeight = 36.dp,
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.adb_server_action_stop))
                    }
                    Button(
                        onClick = onRestart,
                        enabled = !busy && status == AdbServerStatus.Running,
                        minWidth = 0.dp,
                        minHeight = 36.dp,
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(stringResource(R.string.adb_server_action_restart))
                    }
                }
            }
            when (message) {
                OperationStatus.Idle -> Unit
                is OperationStatus.Running -> MiuixHintText(message.text)
                is OperationStatus.Success -> Text(
                    text = message.text,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary,
                )
                is OperationStatus.Failed -> {
                    MiuixErrorText(message.text)
                    MiuixHintText(message.suggestion)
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
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote1,
        )
        is OperationStatus.Success -> Text(
            text = status.text,
            color = MiuixTheme.colorScheme.primary,
            style = MiuixTheme.textStyles.footnote1,
        )
        is OperationStatus.Failed -> Text(
            text = stringResource(R.string.device_status_error_format, status.text, status.suggestion),
            color = MiuixTheme.colorScheme.error,
            style = MiuixTheme.textStyles.footnote1,
        )
    }
}

@Composable
private fun InfoGrid(items: List<Pair<String, String>>) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .miuixCardShadow(),
        cornerRadius = AppDimens.CardRadius,
        insideMargin = PaddingValues(horizontal = AppDimens.CardPadding, vertical = 6.dp),
        colors = CardDefaults.defaultColors(),
    ) {
        items.forEach { (label, value) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = value,
                    style = MiuixTheme.textStyles.body2,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun QuickActionGrid(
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
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SectionGap)) {
        ActionGroup(
            title = stringResource(R.string.group_screen),
            actions = listOf(
                QuickActionSpec(stringResource(R.string.action_mirror), MiuixIcons.ScreenMirroring, onMirrorClick),
                QuickActionSpec(stringResource(R.string.action_watch), MiuixIcons.Show, onWatchClick),
                QuickActionSpec(stringResource(R.string.nav_screenshot), MiuixIcons.ScreenCapture, onScreenshotClick),
                QuickActionSpec(stringResource(R.string.action_remote), AppIcons.Remote, onRemoteClick),
            ),
        )
        ActionGroup(
            title = stringResource(R.string.group_apps),
            actions = listOf(
                QuickActionSpec(stringResource(R.string.action_apps), MiuixIcons.GridView, onAppsClick),
                QuickActionSpec(stringResource(R.string.nav_local_apps), AppIcons.DeviceApps, onLocalAppsClick),
                QuickActionSpec(stringResource(R.string.action_install_apk), AppIcons.Install, onInstallClick),
                QuickActionSpec(stringResource(R.string.action_download_online), MiuixIcons.Download, onDownloadClick),
            ),
        )
        ActionGroup(
            title = stringResource(R.string.group_files),
            actions = listOf(
                QuickActionSpec(stringResource(R.string.action_file_manage), MiuixIcons.Folder, onFilesClick),
                QuickActionSpec(stringResource(R.string.action_push_to_device), MiuixIcons.UploadCloud, onUploadClick),
                QuickActionSpec(stringResource(R.string.action_pull_from_device), MiuixIcons.Download, onPullClick),
                QuickActionSpec(stringResource(R.string.action_storage_overview), MiuixIcons.Layers, onStorageClick),
            ),
        )
        ActionGroup(
            title = stringResource(R.string.group_system),
            actions = listOf(
                QuickActionSpec(stringResource(R.string.action_adb_5555), AppIcons.Wifi, onAdb5555Click),
                QuickActionSpec(stringResource(R.string.action_camera), MiuixIcons.Photos, onCameraClick),
                QuickActionSpec(stringResource(R.string.action_gallery), MiuixIcons.Photos, onGalleryClick),
                QuickActionSpec(stringResource(R.string.action_status), MiuixIcons.Stopwatch, onStatusClick),
                QuickActionSpec(stringResource(R.string.action_system_log), MiuixIcons.Notes, onLogsClick),
                QuickActionSpec(stringResource(R.string.nav_shell), AppIcons.Terminal, onShellClick),
                QuickActionSpec(stringResource(R.string.action_adb_shell), AppIcons.Terminal, onAdbShellClick),
            ),
        )
    }
}

/** 分组标题 + 两列快捷操作入口。 */
@Composable
private fun ActionGroup(
    title: String,
    actions: List<QuickActionSpec>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MiuixTheme.textStyles.subtitle,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        ActionGrid(actions = actions)
    }
}

@Composable
private fun ActionGrid(
    actions: List<QuickActionSpec>,
    columns: Int = 2,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .miuixCardShadow(),
        cornerRadius = AppDimens.CardRadius,
        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        colors = CardDefaults.defaultColors(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            actions.chunked(columns).forEach { rowActions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowActions.forEach { action ->
                        ToolActionEntry(
                            title = action.label,
                            icon = action.icon,
                            onClick = action.onClick,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - rowActions.size) {
                        Spacer(modifier = Modifier.weight(1f).height(1.dp))
                    }
                }
            }
        }
    }
}

private data class QuickActionSpec(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)
