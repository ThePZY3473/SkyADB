package com.CutePZY.SkyADB.ui.miuix.pairing

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.miuix.components.FlatButton
import com.CutePZY.SkyADB.ui.miuix.components.MiuixErrorText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixHintText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.OperationProgressIndicator
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import com.CutePZY.SkyADB.ui.pairing.PairingUiState
import com.CutePZY.SkyADB.ui.pairing.PairingViewModel
import com.CutePZY.SkyADB.ui.theme.AppDimens
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.extended.ExpandMore
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun PairingScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    onContinueToConnect: (host: String, connectPort: Int?) -> Unit = { _, _ -> },
    discoveredHost: String = "",
    discoveredPort: String = "",
    onDiscoveredEndpointConsumed: () -> Unit = {},
    viewModel: PairingViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    var showQrScanner by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(discoveredHost, discoveredPort) {
        val port = discoveredPort.toIntOrNull()
        if (discoveredHost.isNotBlank() && port != null) {
            viewModel.onDiscoveredEndpointSelected(discoveredHost, port)
            onDiscoveredEndpointConsumed()
        }
    }

    if (showQrScanner) {
        QrScanScreen(
            onResult = { host, port ->
                viewModel.onDiscoveredEndpointSelected(host, port)
                showQrScanner = false
            },
            onClose = { showQrScanner = false },
        )
    } else {
        PairingContent(
            bottomPadding = bottomPadding,
            uiState = uiState,
            onBackClick = onBackClick,
            onIpChanged = viewModel::onIpChanged,
            onPairingPortChanged = viewModel::onPairingPortChanged,
            onPairingCodeChanged = viewModel::onPairingCodeChanged,
            onPairClick = viewModel::onPairClicked,
            onScanQrClick = { showQrScanner = true },
            onContinueToConnect = { onContinueToConnect(uiState.ip, uiState.connectPort) },
        )
    }
}

@Composable
private fun PairingContent(
    bottomPadding: Dp = 0.dp,
    uiState: PairingUiState,
    onBackClick: () -> Unit,
    onIpChanged: (String) -> Unit,
    onPairingPortChanged: (String) -> Unit,
    onPairingCodeChanged: (String) -> Unit,
    onPairClick: () -> Unit,
    onScanQrClick: () -> Unit,
    onContinueToConnect: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(R.string.action_wireless_pairing),
            onBackClick = onBackClick,
            actions = {
                IconButton(onClick = onScanQrClick) {
                    Icon(
                        imageVector = PairingIcons.QrCode,
                        contentDescription = stringResource(R.string.qr_scan_title),
                    )
                }
            },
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
            PairingGuideCard()
            PairingFormCard(
                uiState = uiState,
                onIpChanged = onIpChanged,
                onPairingPortChanged = onPairingPortChanged,
                onPairingCodeChanged = onPairingCodeChanged,
                onPairClick = onPairClick,
                onScanQrClick = onScanQrClick,
                onContinueToConnect = onContinueToConnect,
            )
        }
    }
}

@Composable
private fun PairingGuideCard() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = AppDimens.CardRadius,
        insideMargin = PaddingValues(AppDimens.CardPadding),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.pairing_guide_title),
                    style = MiuixTheme.textStyles.subtitle,
                )
                Icon(
                    imageVector = if (expanded) MiuixIcons.ExpandLess else MiuixIcons.ExpandMore,
                    contentDescription = stringResource(
                        if (expanded) R.string.action_collapse else R.string.action_expand,
                    ),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GuideStep("1", stringResource(R.string.pairing_guide_step1))
                    GuideStep("2", stringResource(R.string.pairing_guide_step2))
                    GuideStep("3", stringResource(R.string.pairing_guide_step3))
                }
            }
        }
    }
}

@Composable
private fun GuideStep(index: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = index,
            color = MiuixTheme.colorScheme.primary,
            style = MiuixTheme.textStyles.body2,
        )
        Text(
            text = text,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.body2,
        )
    }
}

@Composable
private fun PairingFormCard(
    uiState: PairingUiState,
    onIpChanged: (String) -> Unit,
    onPairingPortChanged: (String) -> Unit,
    onPairingCodeChanged: (String) -> Unit,
    onPairClick: () -> Unit,
    onScanQrClick: () -> Unit,
    onContinueToConnect: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = AppDimens.CardRadius,
        insideMargin = PaddingValues(AppDimens.CardPadding),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeader(title = stringResource(R.string.pairing_info_title))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextField(
                    value = uiState.ip,
                    onValueChange = onIpChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(R.string.pairing_ip_label),
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
                uiState.ipError?.let { MiuixErrorText(text = it) }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextField(
                    value = uiState.pairingPort,
                    onValueChange = onPairingPortChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(R.string.pairing_port_label),
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                uiState.portError?.let { MiuixErrorText(text = it) }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextField(
                    value = uiState.pairingCode,
                    onValueChange = onPairingCodeChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(R.string.pairing_code_label),
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                uiState.codeError?.let { MiuixErrorText(text = it) }
            }

            PairingStatusMessage(status = uiState.operationStatus)

            if (uiState.readyToConnect) {
                FlatButton(
                    onClick = onContinueToConnect,
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.action_go_connect))
                }
            } else {
                FlatButton(
                    onClick = onPairClick,
                    primary = true,
                    enabled = uiState.pairEnabled,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = PairingIcons.Key,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.action_start_pairing))
                }
            }

            FlatButton(
                onClick = onScanQrClick,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = PairingIcons.QrCode,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.qr_scan_title))
            }
        }
    }
}

@Composable
private fun PairingStatusMessage(status: OperationStatus) {
    when (status) {
        OperationStatus.Idle -> Unit
        is OperationStatus.Running -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OperationProgressIndicator(progress = null)
            MiuixHintText(text = status.text)
        }
        is OperationStatus.Success -> Text(
            text = status.text,
            color = MiuixTheme.colorScheme.primary,
            style = MiuixTheme.textStyles.footnote1,
        )
        is OperationStatus.Failed -> Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = AppDimens.CardRadius,
            insideMargin = PaddingValues(12.dp),
            colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.errorContainer),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = status.text,
                    color = MiuixTheme.colorScheme.onErrorContainer,
                    style = MiuixTheme.textStyles.subtitle,
                )
                Text(
                    text = status.suggestion,
                    color = MiuixTheme.colorScheme.onErrorContainer,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
        }
    }
}

/** 配对页补充图标：Miuix 内置图标集中没有二维码与钥匙。 */
private object PairingIcons {
    val QrCode: ImageVector = icon(
        "QrCode",
        "M4 4 H10 V10 H4 Z M14 4 H20 V10 H14 Z M4 14 H10 V20 H4 Z " +
            "M7 7 L7.01 7 M17 7 L17.01 7 M7 17 L7.01 17 " +
            "M14 14 H16 M19 14 H20 M14 17 H16 M18 17 H20 M15 20 H16 M19 20 H20",
    )

    val Key: ImageVector = icon(
        "Key",
        "M15 9 A3.5 3.5 0 1 1 8 9 A3.5 3.5 0 1 1 15 9 " +
            "M12.5 11.5 L20 19 M16.5 16 L18.5 14 M18.5 18 L20.5 16",
    )

    private fun icon(name: String, path: String): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(path).toNodes(),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}
