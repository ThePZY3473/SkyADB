package com.CutePZY.SkyADB.ui.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.RemoteFileEntry
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun formatDialogTime(millis: Long?): String {
    if (millis == null || millis <= 0L) return ""
    return runCatching {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
            .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
    }.getOrDefault("")
}

private fun formatDialogSize(bytes: Long?): String {
    if (bytes == null) return "-"
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = -1
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return String.format(Locale.US, "%.2f %s", value, units[unit])
}

@Composable
private fun MenuActionButton(
    text: String,
    color: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = if (enabled) 0.55f else 0.2f)),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            color = if (enabled) color else color.copy(alpha = 0.35f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun FileContextMenuDialog(
    menu: FileContextMenuState?,
    transferring: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onTransfer: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onAttribute: () -> Unit,
    onNewFolder: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
) {
    if (menu == null) return
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when {
                    menu.blank -> stringResource(R.string.files_action_new_folder)
                    menu.entries.size == 1 -> menu.entry?.name.orEmpty()
                    else -> stringResource(R.string.files_items_count, menu.entries.size)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            if (menu.blank) {
                MenuActionButton(
                    text = stringResource(R.string.files_action_new_folder),
                    color = colors.primary,
                    enabled = !transferring,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onNewFolder,
                )
            } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MenuActionButton(
                        text = stringResource(R.string.files_action_open),
                        color = colors.primary,
                        enabled = menu.entries.size == 1 && !transferring,
                        modifier = Modifier.weight(1f),
                        onClick = onOpen,
                    )
                    MenuActionButton(
                        text = stringResource(
                            if (menu.pane == FilePaneId.Local) R.string.files_action_upload else R.string.files_action_download,
                        ),
                        color = colors.primary,
                        enabled = !transferring,
                        modifier = Modifier.weight(1f),
                        onClick = onTransfer,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MenuActionButton(
                        text = stringResource(R.string.files_action_delete),
                        color = colors.error,
                        enabled = !transferring,
                        modifier = Modifier.weight(1f),
                        onClick = onDelete,
                    )
                    MenuActionButton(
                        text = stringResource(R.string.files_action_rename),
                        color = colors.onSurfaceVariant,
                        enabled = !transferring,
                        modifier = Modifier.weight(1f),
                        onClick = onRename,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MenuActionButton(
                        text = stringResource(R.string.files_action_properties),
                        color = colors.onSurfaceVariant,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                        onClick = onAttribute,
                    )
                    MenuActionButton(
                        text = stringResource(R.string.files_action_new_folder),
                        color = colors.secondary,
                        enabled = !transferring,
                        modifier = Modifier.weight(1f),
                        onClick = onNewFolder,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MenuActionButton(
                        text = stringResource(R.string.files_action_copy),
                        color = colors.secondary,
                        enabled = !transferring,
                        modifier = Modifier.weight(1f),
                        onClick = onCopy,
                    )
                    MenuActionButton(
                        text = stringResource(R.string.files_action_move),
                        color = colors.secondary,
                        enabled = !transferring,
                        modifier = Modifier.weight(1f),
                        onClick = onMove,
                    )
                }
                MenuActionButton(
                    text = stringResource(R.string.files_action_share),
                    color = colors.primary,
                    enabled = menu.entries.isNotEmpty() && menu.entries.all { !it.isDirectory } && !transferring,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onShare,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun AttributeRow(
    label: String,
    value: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.width(84.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun FileAttributeDialog(
    dialog: AttributeDialogState?,
    onDismiss: () -> Unit,
    onCopyAll: () -> Unit,
    onEditField: (AttributeEditField) -> Unit,
    onOpenPermission: () -> Unit,
    onEditInputChange: (String) -> Unit,
    onDismissEdit: () -> Unit,
    onConfirmEdit: () -> Unit,
    onDismissPermission: () -> Unit,
    onConfirmPermission: (String) -> Unit,
) {
    if (dialog == null) return
    val change = stringResource(R.string.files_attr_change)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_attr_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                when {
                    dialog.loading -> Text(stringResource(R.string.files_attr_loading))
                    dialog.summary -> {
                        AttributeRow(stringResource(R.string.files_attr_count), dialog.entries.size.toString())
                        AttributeRow(stringResource(R.string.files_attr_files_count), dialog.fileCount.toString())
                        AttributeRow(stringResource(R.string.files_attr_dirs_count), dialog.directoryCount.toString())
                        AttributeRow(stringResource(R.string.files_attr_total_size), formatDialogSize(dialog.totalSizeBytes))
                        AttributeRow(
                            stringResource(R.string.files_attr_directory),
                            dialog.entries.firstOrNull()?.path?.substringBeforeLast('/')?.ifBlank { "/" } ?: "/",
                        )
                    }
                    else -> {
                        (dialog.editError ?: dialog.error)?.let { error ->
                            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        AttributeRow(stringResource(R.string.files_attr_name), dialog.name)
                        AttributeRow(stringResource(R.string.files_attr_directory), dialog.directory)
                        AttributeRow(stringResource(R.string.files_attr_type), dialog.type)
                        AttributeRow(stringResource(R.string.files_attr_size), dialog.sizeText)
                        AttributeRow(stringResource(R.string.files_attr_modified), dialog.modifiedText)
                        AttributeRow(
                            stringResource(R.string.files_attr_permission),
                            if (dialog.octalPermission.isNotBlank()) "${dialog.permission} (${dialog.octalPermission})" else dialog.permission,
                            change,
                            onOpenPermission,
                        )
                        AttributeRow(stringResource(R.string.files_attr_owner), dialog.owner, change) {
                            onEditField(AttributeEditField.Owner)
                        }
                        AttributeRow(stringResource(R.string.files_attr_group), dialog.group, change) {
                            onEditField(AttributeEditField.Group)
                        }
                    }
                }
                dialog.message?.let { message ->
                    Text(
                        text = message,
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCopyAll) { Text(stringResource(R.string.files_attr_copy_all)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.files_attr_close)) }
        },
    )

    dialog.editing?.let { field ->
        if (field != AttributeEditField.Permission) {
            val isOwner = field == AttributeEditField.Owner
            AlertDialog(
                onDismissRequest = onDismissEdit,
                title = {
                    Text(
                        stringResource(
                            if (isOwner) R.string.files_attr_edit_owner_title else R.string.files_attr_edit_group_title,
                        ),
                    )
                },
                text = {
                    OutlinedTextField(
                        value = dialog.editInput,
                        onValueChange = onEditInputChange,
                        singleLine = true,
                        isError = dialog.editError != null,
                        supportingText = dialog.editError?.let { { Text(it) } },
                        label = {
                            Text(
                                stringResource(
                                    if (isOwner) R.string.files_attr_owner_other else R.string.files_attr_group_other,
                                ),
                            )
                        },
                    )
                },
                confirmButton = {
                    TextButton(onClick = onConfirmEdit) { Text(stringResource(R.string.action_confirm)) }
                },
                dismissButton = {
                    TextButton(onClick = onDismissEdit) { Text(stringResource(R.string.action_cancel)) }
                },
            )
        }
    }
    if (dialog.permissionEditorVisible) {
        PermissionEditorDialog(
            initialOctal = dialog.octalPermission,
            onDismiss = onDismissPermission,
            onConfirm = onConfirmPermission,
        )
    }
}

@Composable
private fun PermissionEditorDialog(
    initialOctal: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val parsed = initialOctal.toIntOrNull(8) ?: 0
    var rOwner by remember(initialOctal) { mutableStateOf(parsed and 0x100 != 0) }
    var wOwner by remember(initialOctal) { mutableStateOf(parsed and 0x80 != 0) }
    var xOwner by remember(initialOctal) { mutableStateOf(parsed and 0x40 != 0) }
    var rGroup by remember(initialOctal) { mutableStateOf(parsed and 0x20 != 0) }
    var wGroup by remember(initialOctal) { mutableStateOf(parsed and 0x10 != 0) }
    var xGroup by remember(initialOctal) { mutableStateOf(parsed and 0x8 != 0) }
    var rOther by remember(initialOctal) { mutableStateOf(parsed and 0x4 != 0) }
    var wOther by remember(initialOctal) { mutableStateOf(parsed and 0x2 != 0) }
    var xOther by remember(initialOctal) { mutableStateOf(parsed and 0x1 != 0) }
    var setUid by remember(initialOctal) { mutableStateOf(parsed and 0x800 != 0) }
    var setGid by remember(initialOctal) { mutableStateOf(parsed and 0x400 != 0) }
    var sticky by remember(initialOctal) { mutableStateOf(parsed and 0x200 != 0) }
    var octalInput by remember(initialOctal) { mutableStateOf(if (initialOctal.isBlank()) "600" else initialOctal.padStart(3, '0')) }

    fun buildOctal(): String {
        var value = 0
        if (rOwner) value = value or 0x100
        if (wOwner) value = value or 0x80
        if (xOwner) value = value or 0x40
        if (rGroup) value = value or 0x20
        if (wGroup) value = value or 0x10
        if (xGroup) value = value or 0x8
        if (rOther) value = value or 0x4
        if (wOther) value = value or 0x2
        if (xOther) value = value or 0x1
        if (setUid) value = value or 0x800
        if (setGid) value = value or 0x400
        if (sticky) value = value or 0x200
        return value.toString(8).padStart(4, '0').takeLast(4).trimStart('0').padStart(3, '0')
    }

    var selectedOctal by remember(initialOctal) { mutableStateOf(buildOctal()) }

    fun update(block: () -> Unit) {
        block()
        val value = buildOctal()
        octalInput = value
        selectedOctal = value
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_attr_permission_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    Triple(stringResource(R.string.files_attr_owner_other), rOwner, wOwner) to xOwner,
                    Triple(stringResource(R.string.files_attr_group_other), rGroup, wGroup) to xGroup,
                    Triple(stringResource(R.string.files_attr_other), rOther, wOther) to xOther,
                ).forEachIndexed { index, (row, execute) ->
                    val (label, read, write) = row
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        PermissionBit(stringResource(R.string.files_attr_read), read) {
                            update {
                                when (index) {
                                    0 -> rOwner = it
                                    1 -> rGroup = it
                                    else -> rOther = it
                                }
                            }
                        }
                        PermissionBit(stringResource(R.string.files_attr_write), write) {
                            update {
                                when (index) {
                                    0 -> wOwner = it
                                    1 -> wGroup = it
                                    else -> wOther = it
                                }
                            }
                        }
                        PermissionBit(stringResource(R.string.files_attr_execute), execute) {
                            update {
                                when (index) {
                                    0 -> xOwner = it
                                    1 -> xGroup = it
                                    else -> xOther = it
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PermissionBit(stringResource(R.string.files_attr_setuid), setUid) { update { setUid = it } }
                    PermissionBit(stringResource(R.string.files_attr_setgid), setGid) { update { setGid = it } }
                    PermissionBit(stringResource(R.string.files_attr_sticky), sticky) { update { sticky = it } }
                }
                OutlinedTextField(
                    value = octalInput,
                    onValueChange = { input ->
                        if (input.all { it in '0'..'7' } && input.length <= 4) {
                            octalInput = input
                            selectedOctal = input
                        }
                    },
                    label = { Text(stringResource(R.string.files_attr_octal_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val preview = buildString {
                    append(if (rOwner) 'r' else '-')
                    append(if (wOwner) 'w' else '-')
                    append(if (xOwner) 'x' else '-')
                    append(if (rGroup) 'r' else '-')
                    append(if (wGroup) 'w' else '-')
                    append(if (xGroup) 'x' else '-')
                    append(if (rOther) 'r' else '-')
                    append(if (wOther) 'w' else '-')
                    append(if (xOther) 'x' else '-')
                }
                Text(
                    text = "$preview (${octalInput.ifBlank { selectedOctal }})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(octalInput.ifBlank { selectedOctal }) }) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun PermissionBit(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .clickable { onChange(!checked) }
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange, modifier = Modifier.size(34.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun FileConflictDialog(
    dialog: ConflictDialogState?,
    onDismiss: () -> Unit,
    onChoice: (ConflictChoice) -> Unit,
    onApplyAll: (Boolean) -> Unit,
    onConfirm: () -> Unit,
) {
    if (dialog == null) return
    val item = dialog.items.getOrNull(dialog.index) ?: return
    val isMove = when (val op = dialog.operation) {
        is ConflictOperation.Paste -> op.clipboard.move
        is ConflictOperation.RenameBatch -> true
    }
    val unknownTime = stringResource(R.string.files_conflict_unknown_time)
    fun detail(millis: Long?, size: Long?): String {
        val time = formatDialogTime(millis).ifBlank { unknownTime }
        return "$time · ${formatDialogSize(size)}"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_conflict_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = if (dialog.items.size > 1) {
                        "${item.name} (${dialog.index + 1}/${dialog.items.size})"
                    } else {
                        item.name
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.files_conflict_pending),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(detail(item.pendingModified, item.pendingSize), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.files_conflict_existing),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(detail(item.existingModified, item.existingSize), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                val replaceLabel = stringResource(
                    if (isMove) R.string.files_conflict_replace_move else R.string.files_conflict_replace_copy,
                )
                val keepBothLabel = stringResource(
                    if (isMove) R.string.files_conflict_keep_both_move else R.string.files_conflict_keep_both_copy,
                )
                ConflictOption(replaceLabel, dialog.selected == ConflictChoice.Replace) {
                    onChoice(ConflictChoice.Replace)
                }
                ConflictOption(stringResource(R.string.files_conflict_skip), dialog.selected == ConflictChoice.Skip) {
                    onChoice(ConflictChoice.Skip)
                }
                ConflictOption(keepBothLabel, dialog.selected == ConflictChoice.KeepBoth) {
                    onChoice(ConflictChoice.KeepBoth)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onApplyAll(!dialog.applyToAll) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = dialog.applyToAll, onCheckedChange = onApplyAll)
                    Text(stringResource(R.string.files_conflict_apply_all), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun ConflictOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchRenameDialog(
    batch: BatchRenameUiState?,
    onDismiss: () -> Unit,
    onTemplateChange: (String) -> Unit,
    onFindChange: (String) -> Unit,
    onReplaceChange: (String) -> Unit,
    onRegexChange: (Boolean) -> Unit,
    onOpenTime: () -> Unit,
    onPreview: () -> Unit,
) {
    if (batch == null || batch.previewVisible || batch.timeDialogVisible) return
    var templateField by remember {
        mutableStateOf(TextFieldValue(batch.options.template, TextRange(batch.options.template.length)))
    }
    var findField by remember {
        mutableStateOf(TextFieldValue(batch.options.find, TextRange(batch.options.find.length)))
    }
    var replaceField by remember {
        mutableStateOf(TextFieldValue(batch.options.replace, TextRange(batch.options.replace.length)))
    }
    var lastFocused by remember { mutableStateOf(BatchRenameInput.Template) }

    fun insertAt(target: BatchRenameInput, token: String) {
        when (target) {
            BatchRenameInput.Template -> {
                val result = BatchRenameRules.insertAtSelection(
                    templateField.text,
                    templateField.selection.start,
                    templateField.selection.end,
                    token,
                )
                templateField = TextFieldValue(result.text, TextRange(result.cursor))
                onTemplateChange(result.text)
            }
            BatchRenameInput.Find -> {
                val result = BatchRenameRules.insertAtSelection(
                    findField.text,
                    findField.selection.start,
                    findField.selection.end,
                    token,
                )
                findField = TextFieldValue(result.text, TextRange(result.cursor))
                onFindChange(result.text)
            }
            BatchRenameInput.Replace -> {
                val result = BatchRenameRules.insertAtSelection(
                    replaceField.text,
                    replaceField.selection.start,
                    replaceField.selection.end,
                    token,
                )
                replaceField = TextFieldValue(result.text, TextRange(result.cursor))
                onReplaceChange(result.text)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_batch_rename_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = templateField,
                    onValueChange = {
                        templateField = it
                        lastFocused = BatchRenameInput.Template
                        onTemplateChange(it.text)
                    },
                    label = { Text(stringResource(R.string.files_batch_template)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (it.isFocused) lastFocused = BatchRenameInput.Template },
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf("{P}", "{S}", "{T}", "{N}", "{zN}").forEach { token ->
                        Surface(
                            onClick = { insertAt(BatchRenameInput.Template, token) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                token,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    Surface(
                        onClick = onOpenTime,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            stringResource(R.string.files_batch_time_link, batch.timePattern),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                Text(
                    stringResource(R.string.files_batch_variable_tip),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = findField,
                    onValueChange = {
                        findField = it
                        lastFocused = BatchRenameInput.Find
                        onFindChange(it.text)
                    },
                    label = { Text(stringResource(R.string.files_batch_find)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (it.isFocused) lastFocused = BatchRenameInput.Find },
                )
                OutlinedTextField(
                    value = replaceField,
                    onValueChange = {
                        replaceField = it
                        lastFocused = BatchRenameInput.Replace
                        onReplaceChange(it.text)
                    },
                    label = { Text(stringResource(R.string.files_batch_replace)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (it.isFocused) lastFocused = BatchRenameInput.Replace },
                )
                Text(
                    stringResource(R.string.files_batch_replace_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onRegexChange(!batch.options.useRegex) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = batch.options.useRegex, onCheckedChange = onRegexChange)
                    Text(stringResource(R.string.files_batch_regex), style = MaterialTheme.typography.bodySmall)
                }
                batch.error?.let { error ->
                    Text(error, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                TextButton(onClick = onPreview) { Text(stringResource(R.string.files_batch_preview)) }
            }
        },
        dismissButton = {
            TextButton(onClick = { insertAt(lastFocused, "{}") }) { Text("{}") }
        },
    )
}

@Composable
fun BatchRenamePreviewDialog(
    batch: BatchRenameUiState?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    if (batch == null || !batch.previewVisible) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_batch_preview_title)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(batch.previews) { item ->
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(
                            text = "${item.originalName}  >  ${item.newName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (item.valid) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.files_batch_confirm_rename)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchTimePatternDialog(
    batch: BatchRenameUiState?,
    onDismiss: () -> Unit,
    onOpenDoc: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    if (batch == null || !batch.timeDialogVisible) return
    var patternField by remember {
        mutableStateOf(TextFieldValue(batch.timePattern, TextRange(batch.timePattern.length)))
    }
    val sample = rememberTimePatternPreview(patternField.text)
    val insertToken: (String) -> Unit = { token ->
        val result = BatchRenameRules.insertAtSelection(
            patternField.text,
            patternField.selection.start,
            patternField.selection.end,
            token,
        )
        patternField = TextFieldValue(result.text, TextRange(result.cursor))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_batch_time_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = patternField,
                    onValueChange = { patternField = it },
                    label = { Text(stringResource(R.string.files_batch_time_pattern)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = sample,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (sample.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf("yyyy", "MM", "dd", "HH", "mm", "ss").forEach { token ->
                        Surface(
                            onClick = { insertToken(token) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(token, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onOpenDoc) { Text(stringResource(R.string.files_batch_time_more)) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                TextButton(onClick = { onConfirm(patternField.text) }) { Text(stringResource(R.string.action_confirm)) }
            }
        },
    )
}

@Composable
fun TimePatternDocDialog(
    batch: BatchRenameUiState?,
    onDismiss: () -> Unit,
) {
    if (batch == null || !batch.timeDocVisible) return
    val titles = stringArrayResource(R.array.time_pattern_doc_titles)
    val contents = stringArrayResource(R.array.time_pattern_doc_contents)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_time_doc_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                titles.forEachIndexed { index, title ->
                    Column {
                        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                        Text(
                            contents.getOrElse(index) { "" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.files_attr_close)) }
        },
    )
}

@Composable
fun ShareCacheConfirmDialog(
    entries: List<RemoteFileEntry>?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    if (entries == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_share_need_cache_title)) },
        text = {
            Text(
                text = stringResource(R.string.files_share_need_cache_message) +
                    "\n\n" + entries.joinToString("\n") { it.name },
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.files_share_cache_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
