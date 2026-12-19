package com.CutePZY.SkyADB.ui.device

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.CutePZY.SkyADB.ui.components.OperationProgressIndicator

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
    val titleRes = when (active) {
        FastbootPanel.Flash -> R.string.fb_flash
        FastbootPanel.Boot -> R.string.fb_boot
        FastbootPanel.Archive -> R.string.fb_archive
        FastbootPanel.Slot -> R.string.fb_slot
    }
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

    AlertDialog(
        onDismissRequest = { close() },
        title = { Text(stringResource(titleRes)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (active) {
                    FastbootPanel.Flash, FastbootPanel.Boot -> {
                        Text(
                            text = state.name.ifEmpty { stringResource(R.string.fb_file_empty) },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.size >= 0) {
                            Text(
                                text = Formatter.formatFileSize(context, state.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = { picker.launch(arrayOf("*/*")) },
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.fb_choose_image))
                        }
                        if (active == FastbootPanel.Flash) {
                            OutlinedTextField(
                                value = state.partition,
                                onValueChange = model::partition,
                                label = { Text(stringResource(R.string.fb_partition)) },
                                modifier = Modifier.fillMaxWidth(),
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
                                Text(
                                    text = stringResource(R.string.fb_invalid_partition),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                    FastbootPanel.Archive -> {
                        Text(
                            text = state.name.ifEmpty { stringResource(R.string.fb_file_empty) },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        OutlinedButton(
                            onClick = { picker.launch(arrayOf("*/*")) },
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.fb_choose_zip))
                        }
                        if (state.name.isNotEmpty() && state.entries.isEmpty() && !state.busy && !state.failed) {
                            Text(
                                text = stringResource(R.string.fb_archive_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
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
                            style = MaterialTheme.typography.bodyMedium,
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
                    Text(detail, style = MaterialTheme.typography.bodySmall)
                }
                if (state.status.isNotBlank()) {
                    Text(
                        text = state.status,
                        modifier = Modifier.heightIn(max = 120.dp).verticalScroll(rememberScrollState()),
                        color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (active != FastbootPanel.Archive) {
                    Button(
                        onClick = { confirm = true },
                        enabled = startEnabled,
                    ) {
                        Text(stringResource(R.string.fb_start))
                    }
                }
                OutlinedButton(onClick = { if (state.busy) model.cancel() else close() }) {
                    Text(stringResource(if (state.busy) R.string.action_cancel else R.string.fb_done))
                }
            }
        },
    )

    if (confirm) {
        val message = when (active) {
            FastbootPanel.Flash -> stringResource(R.string.fb_confirm_flash, target.orEmpty()) + "\n" + state.name
            FastbootPanel.Boot -> stringResource(R.string.fb_confirm_boot) + "\n" + state.name
            FastbootPanel.Slot -> stringResource(R.string.fb_slot_confirm, state.slot.uppercase())
            FastbootPanel.Archive -> ""
        }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(titleRes)) },
            text = { Text(message) },
            confirmButton = {
                Button(
                    onClick = {
                        confirm = false
                        if (active == FastbootPanel.Slot) {
                            model.switchSlot(state.slot)
                        } else {
                            model.start()
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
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
    var menuExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.size >= 0) {
                Text(
                    text = Formatter.formatFileSize(context, entry.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box {
            TextButton(onClick = { menuExpanded = true }, enabled = enabled) {
                Text(stringResource(R.string.fb_open))
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.fb_flash)) },
                    onClick = {
                        menuExpanded = false
                        onFlash()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.fb_boot)) },
                    onClick = {
                        menuExpanded = false
                        onBoot()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.fb_export)) },
                    onClick = {
                        menuExpanded = false
                        onExport()
                    },
                )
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
    var expanded by remember { mutableStateOf(false) }
    val chosen = options.firstOrNull { it.first == selected }?.second
    val buttonText = if (alwaysShowSelection || chosen != null) {
        "$label: ${chosen ?: label}"
    } else {
        label
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = buttonText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        expanded = false
                        onSelected(value)
                    },
                )
            }
        }
    }
}
