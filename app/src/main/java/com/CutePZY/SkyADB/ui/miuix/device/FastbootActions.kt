package com.CutePZY.SkyADB.ui.miuix.device

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ui.device.ArchiveEntry
import com.CutePZY.SkyADB.ui.device.FastbootActionsViewModel
import com.CutePZY.SkyADB.ui.device.FastbootPanel
import com.CutePZY.SkyADB.ui.device.fastbootPartitionTarget
import com.CutePZY.SkyADB.ui.device.sanitizeArchiveFileName
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.MiuixErrorText
import com.CutePZY.SkyADB.ui.miuix.components.OperationProgressIndicator
import com.CutePZY.SkyADB.ui.miuix.components.PopupAnchor
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.menu.WindowIconDropdownMenu
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * Fastboot 镜像刷写、临时启动、固件 ZIP 浏览和槽位切换对话框。
 * [panel] 为外部请求打开的面板，[currentSlot] 用于槽位管理页显示当前活动槽位。
 */
@Composable
internal fun FastbootActions(
    panel: FastbootPanel?,
    currentSlot: String?,
    onClosed: () -> Unit,
    onRefresh: () -> Unit,
    model: FastbootActionsViewModel = viewModel(),
) {
    val state by model.uiState.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { model.select(it) }
    var exportEntry by remember { mutableStateOf<ArchiveEntry?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        exportEntry?.let { model.exportEntry(it, uri) }
        exportEntry = null
    }
    LaunchedEffect(panel) { if (panel != null && state.panel == null) model.open(panel) }
    LaunchedEffect(state.completed, state.panel) {
        if (state.completed && state.panel == FastbootPanel.Slot) onRefresh()
    }
    val active = state.panel ?: return
    val context = LocalContext.current
    val title = stringResource(
        when (active) {
            FastbootPanel.Flash -> R.string.fb_flash
            FastbootPanel.Boot -> R.string.fb_boot
            FastbootPanel.Archive -> R.string.fb_archive
            FastbootPanel.Slot -> R.string.fb_slot
        },
    )
    fun close() {
        if (!state.busy) {
            model.close()
            onClosed()
        }
    }
    val target = fastbootPartitionTarget(state.partition, state.slot)
    val invalidPartition = target == null
    val startEnabled = !state.busy && !state.completed && when (active) {
        FastbootPanel.Flash -> state.image != null && !invalidPartition
        FastbootPanel.Boot -> state.image != null
        FastbootPanel.Slot -> state.slot.isNotEmpty() && state.slot != currentSlot?.lowercase()
        FastbootPanel.Archive -> false
    }

    WindowDialog(
        show = true,
        onDismissRequest = { close() },
        title = title,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (active) {
                FastbootPanel.Flash, FastbootPanel.Boot -> {
                    Text(
                        text = state.name.ifEmpty { stringResource(R.string.fb_file_empty) },
                        style = MiuixTheme.textStyles.body2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.size >= 0) {
                        Text(
                            text = Formatter.formatFileSize(context, state.size),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Button(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.fb_choose_image))
                    }
                    if (active == FastbootPanel.Flash) {
                        TextField(
                            value = state.partition,
                            onValueChange = model::partition,
                            modifier = Modifier.fillMaxWidth(),
                            label = stringResource(R.string.fb_partition),
                            singleLine = true,
                            enabled = !state.busy,
                        )
                        SlotDropdown(
                            label = stringResource(R.string.fb_select_slot),
                            options = listOf(
                                "" to stringResource(R.string.fb_slot_default),
                                "a" to "A",
                                "b" to "B",
                            ),
                            selected = state.slot,
                            enabled = !state.busy,
                            alwaysShowSelection = true,
                            onSelected = model::slot,
                        )
                        if (state.partition.isNotEmpty() && invalidPartition) {
                            MiuixErrorText(text = stringResource(R.string.fb_invalid_partition))
                        }
                    }
                }
                FastbootPanel.Archive -> {
                    Text(
                        text = state.name.ifEmpty { stringResource(R.string.fb_file_empty) },
                        style = MiuixTheme.textStyles.body2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Button(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.fb_choose_zip))
                    }
                    if (state.name.isNotEmpty() && state.entries.isEmpty() && !state.busy && !state.failed) {
                        Text(
                            text = stringResource(R.string.fb_archive_empty),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                    ) {
                        items(state.entries) { entry ->
                            ArchiveEntryRow(
                                entry = entry,
                                enabled = !state.busy,
                                onFlash = { model.selectEntry(entry, FastbootPanel.Flash) },
                                onBoot = { model.selectEntry(entry, FastbootPanel.Boot) },
                                onExport = {
                                    exportEntry = entry
                                    exporter.launch(sanitizeArchiveFileName(entry.name))
                                },
                            )
                        }
                    }
                }
                FastbootPanel.Slot -> {
                    Text(
                        text = stringResource(R.string.fb_current_slot, currentSlot?.uppercase() ?: "—"),
                        style = MiuixTheme.textStyles.body2,
                    )
                    SlotDropdown(
                        label = stringResource(R.string.fb_select_slot),
                        options = listOf("a" to "A", "b" to "B"),
                        selected = state.slot,
                        enabled = !state.busy,
                        alwaysShowSelection = false,
                        onSelected = model::slot,
                    )
                }
            }
            if (state.busy) {
                OperationProgressIndicator(state.progress)
                val progress = state.progress
                val detail = if (progress == null) {
                    stringResource(R.string.fb_preparing)
                } else {
                    stringResource(
                        R.string.fb_progress,
                        (progress * 100).toInt(),
                        Formatter.formatFileSize(context, state.bytesPerSecond),
                    )
                }
                Text(
                    text = detail,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            if (state.status.isNotBlank()) {
                Text(
                    text = state.status,
                    modifier = Modifier
                        .heightIn(max = 120.dp)
                        .verticalScroll(rememberScrollState()),
                    color = if (state.failed) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { if (state.busy) model.cancel() else close() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(if (state.busy) R.string.action_cancel else R.string.fb_done))
                }
                if (active != FastbootPanel.Archive) {
                    Button(
                        onClick = { confirm = true },
                        enabled = startEnabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(text = stringResource(R.string.fb_start))
                    }
                }
            }
        }
    }

    if (confirm) {
        val message = when (active) {
            FastbootPanel.Flash -> stringResource(R.string.fb_confirm_flash, target.orEmpty()) + "\n" + state.name
            FastbootPanel.Boot -> stringResource(R.string.fb_confirm_boot) + "\n" + state.name
            FastbootPanel.Slot -> stringResource(R.string.fb_slot_confirm, state.slot.uppercase())
            FastbootPanel.Archive -> ""
        }
        WindowDialog(
            show = true,
            onDismissRequest = { confirm = false },
            title = title,
            summary = message,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { confirm = false },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        confirm = false
                        if (active == FastbootPanel.Slot) {
                            model.switchSlot(state.slot)
                        } else {
                            model.start()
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
private fun ArchiveEntryRow(
    entry: ArchiveEntry,
    enabled: Boolean,
    onFlash: () -> Unit,
    onBoot: () -> Unit,
    onExport: () -> Unit,
) {
    val context = LocalContext.current
    val entries = DropdownEntry(
        listOf(
            DropdownItem(
                text = stringResource(R.string.fb_flash),
                onClick = onFlash,
            ),
            DropdownItem(
                text = stringResource(R.string.fb_boot),
                onClick = onBoot,
            ),
            DropdownItem(
                text = stringResource(R.string.fb_export),
                onClick = onExport,
            ),
        ),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MiuixTheme.textStyles.body2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.size >= 0) {
                Text(
                    text = Formatter.formatFileSize(context, entry.size),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        PopupAnchor {
            WindowIconDropdownMenu(
                entry = entries,
                enabled = enabled,
            ) {
                Text(text = stringResource(R.string.fb_open))
            }
        }
    }
}

@Composable
private fun SlotDropdown(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    enabled: Boolean,
    alwaysShowSelection: Boolean,
    onSelected: (String) -> Unit,
) {
    val selectedIndex = options.indexOfFirst { it.first == selected }
    val showValue = alwaysShowSelection || selectedIndex >= 0
    PopupAnchor {
        WindowDropdownPreference(
            items = options.map { it.second },
            selectedIndex = selectedIndex,
            title = label,
            enabled = enabled,
            showValue = showValue,
            onSelectedIndexChange = { index ->
                options.getOrNull(index)?.let { onSelected(it.first) }
            },
        )
    }
}
