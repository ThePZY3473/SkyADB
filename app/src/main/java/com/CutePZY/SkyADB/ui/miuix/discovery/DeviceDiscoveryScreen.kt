package com.CutePZY.SkyADB.ui.miuix.discovery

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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.discovery.AdbMdnsEndpoint
import com.CutePZY.SkyADB.discovery.AdbMdnsServiceType
import com.CutePZY.SkyADB.discovery.AdbScanResult
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.discovery.DeviceDiscoveryUiState
import com.CutePZY.SkyADB.ui.discovery.DeviceDiscoveryViewModel
import com.CutePZY.SkyADB.ui.miuix.components.AppIcons
import com.CutePZY.SkyADB.ui.miuix.components.EmptyState
import com.CutePZY.SkyADB.ui.miuix.components.FlatButton
import com.CutePZY.SkyADB.ui.miuix.components.MiuixErrorText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixHintText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.OperationProgressIndicator
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.theme.AppDimens
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun DeviceDiscoveryScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    onUseEndpoint: (String, Int) -> Unit,
    onPairEndpoint: (String, Int) -> Unit,
    viewModel: DeviceDiscoveryViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    DisposableEffect(viewModel) {
        viewModel.startDiscovery()
        onDispose {
            viewModel.stopDiscovery()
        }
    }

    DeviceDiscoveryContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onRefreshNetworkClick = viewModel::refreshNetwork,
        onStartScanClick = viewModel::startScan,
        onStopScanClick = viewModel::stopScan,
        onUseEndpoint = onUseEndpoint,
        onPairEndpoint = onPairEndpoint,
    )
}

@Composable
private fun DeviceDiscoveryContent(
    bottomPadding: Dp = 0.dp,
    uiState: DeviceDiscoveryUiState,
    onBackClick: () -> Unit,
    onRefreshNetworkClick: () -> Unit,
    onStartScanClick: () -> Unit,
    onStopScanClick: () -> Unit,
    onUseEndpoint: (String, Int) -> Unit,
    onPairEndpoint: (String, Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(R.string.discovery_title),
            onBackClick = onBackClick,
            actions = {
                IconButton(
                    onClick = onRefreshNetworkClick,
                    enabled = !uiState.scanning,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Refresh,
                        contentDescription = stringResource(R.string.discovery_refresh_network_desc),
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
            verticalArrangement = Arrangement.spacedBy(AppDimens.SectionGap),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = AppDimens.CardRadius,
                    insideMargin = PaddingValues(AppDimens.CardPadding),
                    colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader(title = stringResource(R.string.discovery_auto_discovery_title))
                        MdnsDiscoveryStatus(
                            running = uiState.mdnsRunning,
                            endpoints = uiState.mdnsEndpoints,
                            error = uiState.mdnsError,
                        )
                    }
                }
            }
            items(uiState.mdnsEndpoints, key = { it.id }) { endpoint ->
                MdnsEndpointCard(
                    endpoint = endpoint,
                    onUseEndpoint = onUseEndpoint,
                    onPairEndpoint = onPairEndpoint,
                )
            }
            item {
                ScanControlCard(
                    uiState = uiState,
                    onStartScanClick = onStartScanClick,
                    onStopScanClick = onStopScanClick,
                )
            }
            item { SectionHeader(title = stringResource(R.string.discovery_results_title)) }
            if (uiState.results.isEmpty()) {
                item {
                    EmptyState(
                        title = stringResource(
                            if (uiState.scanning) R.string.discovery_searching else R.string.discovery_no_results,
                        ),
                    )
                }
            } else {
                items(uiState.results, key = { it.endpoint }) { result ->
                    ScanResultCard(result = result, onUseEndpoint = onUseEndpoint)
                }
            }
        }
    }
}

@Composable
private fun MdnsDiscoveryStatus(
    running: Boolean,
    endpoints: List<AdbMdnsEndpoint>,
    error: String?,
) {
    when {
        error != null -> MiuixErrorText(
            text = stringResource(R.string.discovery_mdns_error_suffix_format, error),
        )
        endpoints.isNotEmpty() -> Text(
            text = stringResource(R.string.discovery_mdns_found_format, endpoints.size),
            color = MiuixTheme.colorScheme.primary,
            style = MiuixTheme.textStyles.footnote1,
        )
        running -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OperationProgressIndicator(progress = null)
            MiuixHintText(text = stringResource(R.string.discovery_mdns_running))
        }
        else -> EmptyState(title = stringResource(R.string.discovery_mdns_none_found))
    }
}

@Composable
private fun MdnsEndpointCard(
    endpoint: AdbMdnsEndpoint,
    onUseEndpoint: (String, Int) -> Unit,
    onPairEndpoint: (String, Int) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = AppDimens.CardRadius,
        insideMargin = PaddingValues(AppDimens.CardPadding),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = endpoint.type.icon(),
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(endpoint.name, style = MiuixTheme.textStyles.subtitle)
                Text(
                    text = "${stringResource(endpoint.type.labelRes)} · ${endpoint.endpoint}",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            FlatButton(
                onClick = {
                    if (endpoint.type == AdbMdnsServiceType.Pairing) {
                        onPairEndpoint(endpoint.host, endpoint.port)
                    } else {
                        onUseEndpoint(endpoint.host, endpoint.port)
                    }
                },
                primary = true,
            ) {
                Text(stringResource(endpoint.type.actionLabelRes))
            }
        }
    }
}

private fun AdbMdnsServiceType.icon(): ImageVector {
    return when (this) {
        AdbMdnsServiceType.Pairing -> AppIcons.Wifi
        AdbMdnsServiceType.Connect -> MiuixIcons.Link
        AdbMdnsServiceType.Legacy -> MiuixIcons.Link
    }
}

@Composable
private fun ScanControlCard(
    uiState: DeviceDiscoveryUiState,
    onStartScanClick: () -> Unit,
    onStopScanClick: () -> Unit,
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
            SectionHeader(
                title = stringResource(R.string.discovery_scan_range_title),
                description = scanRangeDescription(uiState),
            )
            if (uiState.scanning) {
                OperationProgressIndicator(
                    progress = if (uiState.totalCount == 0) 0f else uiState.scannedCount.toFloat() / uiState.totalCount,
                )
                MiuixHintText(
                    text = stringResource(
                        R.string.discovery_scan_progress_format,
                        uiState.scannedCount,
                        uiState.totalCount,
                        uiState.results.size,
                    ),
                )
            }
            DiscoveryStatus(status = uiState.status)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FlatButton(
                    onClick = onStartScanClick,
                    enabled = uiState.network != null && !uiState.scanning,
                    primary = true,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_start_scan))
                }
                FlatButton(
                    onClick = onStopScanClick,
                    enabled = uiState.scanning,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    }
}

@Composable
private fun DiscoveryStatus(status: OperationStatus) {
    when (status) {
        OperationStatus.Idle -> Unit
        is OperationStatus.Running -> Text(
            text = status.text,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.body2,
        )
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

@Composable
private fun ScanResultCard(
    result: AdbScanResult,
    onUseEndpoint: (String, Int) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = AppDimens.CardRadius,
        insideMargin = PaddingValues(AppDimens.CardPadding),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MiuixIcons.Link,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(result.endpoint, style = MiuixTheme.textStyles.subtitle)
                Text(
                    text = "${stringResource(result.state.labelRes)} · ${result.latencyMs}ms",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            FlatButton(
                onClick = { onUseEndpoint(result.host, result.port) },
                primary = true,
            ) {
                Text(stringResource(R.string.action_use))
            }
        }
    }
}

@Composable
private fun scanRangeDescription(uiState: DeviceDiscoveryUiState): String {
    if (uiState.networks.isEmpty()) return stringResource(R.string.discovery_connect_wifi_first)
    val parts = ArrayList<String>(uiState.networks.size)
    for (network in uiState.networks) {
        val source = stringResource(network.sourceLabelRes)
        parts += stringResource(R.string.discovery_network_with_source, network.subnetLabel, source)
    }
    return stringResource(
        R.string.discovery_scan_range_format,
        parts.joinToString(", "),
        uiState.ports.joinToString(" / "),
    )
}
