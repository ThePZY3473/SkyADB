package com.CutePZY.SkyADB.ui.miuix.files

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.RemoteFileEntry
import com.CutePZY.SkyADB.ui.files.AttributeDialogState
import com.CutePZY.SkyADB.ui.files.AttributeEditField
import com.CutePZY.SkyADB.ui.files.BatchRenameInput
import com.CutePZY.SkyADB.ui.files.BatchRenameOptions
import com.CutePZY.SkyADB.ui.files.BatchRenameRules
import com.CutePZY.SkyADB.ui.files.BatchRenameUiState
import com.CutePZY.SkyADB.ui.files.ConflictChoice
import com.CutePZY.SkyADB.ui.files.ConflictDialogState
import com.CutePZY.SkyADB.ui.files.ConflictOperation
import com.CutePZY.SkyADB.ui.files.FileContextMenuState
import com.CutePZY.SkyADB.ui.files.FilePaneId
import com.CutePZY.SkyADB.ui.files.rememberTimePatternPreview
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.FlatButton
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

private fun miuixFormatTime(millis: Long?): String {
    if (millis == null || millis <= 0L) return ""
    return runCatching {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
            .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
    }.getOrDefault("")
}

private fun miuixFormatSize(bytes: Long?): String {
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
private fun MiuixMenuAction(
    text: String,
    color: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val borderColor = if (enabled) color.copy(alpha = 0.55f) else color.copy(alpha = 0.2f)
    val textColor = if (enabled) color else color.copy(alpha = 0.35f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.08f))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 13.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = textColor,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MiuixRadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = MiuixTheme.colorScheme.primary
        Box(
            modifier = Modifier
                .size(18.dp)
                .border(2.dp, color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .background(color, CircleShape),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(label, style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurface)
    }
}

@Composable
private fun MiuixCheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = MiuixTheme.colorScheme.primary
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(4.dp))
                .border(2.dp, color, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(color, RoundedCornerShape(2.dp)),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(label, style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurface)
    }
}

@Composable
private fun MiuixSmallChip(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MiuixTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        style = MiuixTheme.textStyles.footnote2,
        color = MiuixTheme.colorScheme.onSecondaryContainer,
    )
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
    val colors = MiuixTheme.colorScheme
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = when {
            menu.blank -> stringResource(R.string.files_action_new_folder)
            menu.entries.size == 1 -> menu.entry?.name.orEmpty()
            else -> stringResource(R.string.files_items_count, menu.entries.size)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (menu.blank) {
                MiuixMenuAction(
                    text = stringResource(R.string.files_action_new_folder),
                    color = colors.primary,
                    enabled = !transferring,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onNewFolder,
                )
            } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiuixMenuAction(
                    text = stringResource(R.string.files_action_open),
                    color = colors.primary,
                    enabled = menu.entries.size == 1 && !transferring,
                    modifier = Modifier.weight(1f),
                    onClick = onOpen,
                )
                MiuixMenuAction(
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
                MiuixMenuAction(
                    text = stringResource(R.string.files_action_delete),
                    color = colors.error,
                    enabled = !transferring,
                    modifier = Modifier.weight(1f),
                    onClick = onDelete,
                )
                MiuixMenuAction(
                    text = stringResource(R.string.files_action_rename),
                    color = colors.onSurfaceVariantSummary,
                    enabled = !transferring,
                    modifier = Modifier.weight(1f),
                    onClick = onRename,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiuixMenuAction(
                    text = stringResource(R.string.files_action_properties),
                    color = colors.onSurfaceVariantSummary,
                    enabled = true,
                    modifier = Modifier.weight(1f),
                    onClick = onAttribute,
                )
                MiuixMenuAction(
                    text = stringResource(R.string.files_action_new_folder),
                    color = colors.secondaryContainer,
                    enabled = !transferring,
                    modifier = Modifier.weight(1f),
                    onClick = onNewFolder,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiuixMenuAction(
                    text = stringResource(R.string.files_action_copy),
                    color = colors.secondaryContainer,
                    enabled = !transferring,
                    modifier = Modifier.weight(1f),
                    onClick = onCopy,
                )
                MiuixMenuAction(
                    text = stringResource(R.string.files_action_move),
                    color = colors.secondaryContainer,
                    enabled = !transferring,
                    modifier = Modifier.weight(1f),
                    onClick = onMove,
                )
            }
            MiuixMenuAction(
                text = stringResource(R.string.files_action_share),
                color = colors.primary,
                enabled = menu.entries.isNotEmpty() && menu.entries.all { !it.isDirectory } && !transferring,
                modifier = Modifier.fillMaxWidth(),
                onClick = onShare,
            )
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    }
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
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.width(80.dp),
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
            )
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
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_attr_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            when {
                dialog.loading -> Text(stringResource(R.string.files_attr_loading), style = MiuixTheme.textStyles.body2)
                dialog.summary -> {
                    AttributeRow(stringResource(R.string.files_attr_count), dialog.entries.size.toString())
                    AttributeRow(stringResource(R.string.files_attr_files_count), dialog.fileCount.toString())
                    AttributeRow(stringResource(R.string.files_attr_dirs_count), dialog.directoryCount.toString())
                    AttributeRow(stringResource(R.string.files_attr_total_size), miuixFormatSize(dialog.totalSizeBytes))
                    AttributeRow(
                        stringResource(R.string.files_attr_directory),
                        dialog.entries.firstOrNull()?.path?.substringBeforeLast('/')?.ifBlank { "/" } ?: "/",
                    )
                }
                else -> {
                    (dialog.editError ?: dialog.error)?.let { error ->
                        Text(error, color = MiuixTheme.colorScheme.error, style = MiuixTheme.textStyles.footnote1)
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
                    modifier = Modifier.padding(top = 4.dp),
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        FileDialogActions(
            onDismiss = onDismiss,
            onConfirm = onCopyAll,
            confirmLabel = stringResource(R.string.files_attr_copy_all),
            dismissLabel = stringResource(R.string.files_attr_close),
        )
    }

    dialog.editing?.let { field ->
        if (field != AttributeEditField.Permission) {
            val isOwner = field == AttributeEditField.Owner
            WindowDialog(
                show = true,
                onDismissRequest = onDismissEdit,
                title = stringResource(
                    if (isOwner) R.string.files_attr_edit_owner_title else R.string.files_attr_edit_group_title,
                ),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(
                        value = dialog.editInput,
                        onValueChange = onEditInputChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(
                            if (isOwner) R.string.files_attr_owner_other else R.string.files_attr_group_other,
                        ),
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    dialog.editError?.let { error ->
                        Text(error, color = MiuixTheme.colorScheme.error, style = MiuixTheme.textStyles.footnote1)
                    }
                    FileDialogActions(
                        onDismiss = onDismissEdit,
                        onConfirm = onConfirmEdit,
                        confirmLabel = stringResource(R.string.action_confirm),
                    )
                }
            }
        }
    }
    if (dialog.permissionEditorVisible) {
        PermissionEditorDialog(dialog.octalPermission, onDismissPermission, onConfirmPermission)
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
    fun update(block: () -> Unit) {
        block()
        octalInput = buildOctal()
    }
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
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_attr_permission_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(
                Triple(stringResource(R.string.files_attr_owner_other), rOwner, wOwner) to xOwner,
                Triple(stringResource(R.string.files_attr_group_other), rGroup, wGroup) to xGroup,
                Triple(stringResource(R.string.files_attr_other), rOther, wOther) to xOther,
            ).forEachIndexed { index, (row, execute) ->
                val (label, read, write) = row
                Text(label, style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiuixCheckRow(stringResource(R.string.files_attr_read), read) {
                        update {
                            when (index) {
                                0 -> rOwner = it
                                1 -> rGroup = it
                                else -> rOther = it
                            }
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    MiuixCheckRow(stringResource(R.string.files_attr_write), write) {
                        update {
                            when (index) {
                                0 -> wOwner = it
                                1 -> wGroup = it
                                else -> wOther = it
                            }
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    MiuixCheckRow(stringResource(R.string.files_attr_execute), execute) {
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiuixCheckRow(stringResource(R.string.files_attr_setuid), setUid) { update { setUid = it } }
                Spacer(Modifier.width(4.dp))
                MiuixCheckRow(stringResource(R.string.files_attr_setgid), setGid) { update { setGid = it } }
                Spacer(Modifier.width(4.dp))
                MiuixCheckRow(stringResource(R.string.files_attr_sticky), sticky) { update { sticky = it } }
            }
            TextField(
                value = octalInput,
                onValueChange = { input ->
                    if (input.all { it in '0'..'7' } && input.length <= 4) octalInput = input
                },
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.files_attr_octal_hint),
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Text(
                text = "$preview (${octalInput.ifBlank { buildOctal() }})",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Spacer(Modifier.height(8.dp))
        FileDialogActions(
            onDismiss = onDismiss,
            onConfirm = { onConfirm(octalInput.ifBlank { buildOctal() }) },
            confirmLabel = stringResource(R.string.action_confirm),
        )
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
        val time = miuixFormatTime(millis).ifBlank { unknownTime }
        return "$time · ${miuixFormatSize(size)}"
    }
    val replaceLabel = stringResource(
        if (isMove) R.string.files_conflict_replace_move else R.string.files_conflict_replace_copy,
    )
    val keepBothLabel = stringResource(
        if (isMove) R.string.files_conflict_keep_both_move else R.string.files_conflict_keep_both_copy,
    )
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_conflict_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = if (dialog.items.size > 1) {
                    "${item.name} (${dialog.index + 1}/${dialog.items.size})"
                } else {
                    item.name
                },
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.files_conflict_pending),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(detail(item.pendingModified, item.pendingSize), style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.files_conflict_existing),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(detail(item.existingModified, item.existingSize), style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            MiuixRadioRow(replaceLabel, dialog.selected == ConflictChoice.Replace) { onChoice(ConflictChoice.Replace) }
            MiuixRadioRow(stringResource(R.string.files_conflict_skip), dialog.selected == ConflictChoice.Skip) { onChoice(ConflictChoice.Skip) }
            MiuixRadioRow(keepBothLabel, dialog.selected == ConflictChoice.KeepBoth) { onChoice(ConflictChoice.KeepBoth) }
            MiuixCheckRow(stringResource(R.string.files_conflict_apply_all), dialog.applyToAll, onApplyAll)
        }
        Spacer(Modifier.height(8.dp))
        FileDialogActions(
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            confirmLabel = stringResource(R.string.action_confirm),
        )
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

    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_batch_rename_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TextField(
                value = templateField,
                onValueChange = {
                    templateField = it
                    lastFocused = BatchRenameInput.Template
                    onTemplateChange(it.text)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) lastFocused = BatchRenameInput.Template },
                label = stringResource(R.string.files_batch_template),
                useLabelAsPlaceholder = false,
                singleLine = true,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("{P}", "{S}", "{T}", "{N}", "{zN}").forEach { token ->
                    MiuixSmallChip(token) { insertAt(BatchRenameInput.Template, token) }
                }
                MiuixSmallChip(stringResource(R.string.files_batch_time_link, batch.timePattern)) { onOpenTime() }
            }
            Text(
                stringResource(R.string.files_batch_variable_tip),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            TextField(
                value = findField,
                onValueChange = {
                    findField = it
                    lastFocused = BatchRenameInput.Find
                    onFindChange(it.text)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) lastFocused = BatchRenameInput.Find },
                label = stringResource(R.string.files_batch_find),
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            TextField(
                value = replaceField,
                onValueChange = {
                    replaceField = it
                    lastFocused = BatchRenameInput.Replace
                    onReplaceChange(it.text)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) lastFocused = BatchRenameInput.Replace },
                label = stringResource(R.string.files_batch_replace),
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Text(
                stringResource(R.string.files_batch_replace_hint),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            MiuixCheckRow(stringResource(R.string.files_batch_regex), batch.options.useRegex, onRegexChange)
            batch.error?.let { error ->
                Text(error, style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { insertAt(lastFocused, "{}") }, modifier = Modifier.weight(1f)) {
                Text("{}")
            }
            Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_cancel))
            }
            Button(
                onClick = onPreview,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(stringResource(R.string.files_batch_preview))
            }
        }
    }
}

@Composable
fun BatchRenamePreviewDialog(
    batch: BatchRenameUiState?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    if (batch == null || !batch.previewVisible) return
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_batch_preview_title),
    ) {
        LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
            items(batch.previews) { item ->
                Text(
                    text = "${item.originalName}  >  ${item.newName}",
                    modifier = Modifier.padding(vertical = 4.dp),
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (item.valid) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.error,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        FileDialogActions(
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            confirmLabel = stringResource(R.string.files_batch_confirm_rename),
        )
    }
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
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_batch_time_title),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TextField(
                value = patternField,
                onValueChange = { patternField = it },
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.files_batch_time_pattern),
                useLabelAsPlaceholder = false,
                singleLine = true,
            )
            Text(
                text = sample,
                style = MiuixTheme.textStyles.footnote1,
                color = if (sample.isNotBlank()) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.error,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("yyyy", "MM", "dd", "HH", "mm", "ss").forEach { token ->
                    MiuixSmallChip(token) { insertToken(token) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlatButton(onClick = onOpenDoc, primary = true) {
                Text(stringResource(R.string.files_batch_time_more))
            }
            Spacer(Modifier.weight(1f))
            FlatButton(onClick = onDismiss, primary = true) {
                Text(stringResource(R.string.action_cancel))
            }
            FlatButton(onClick = { onConfirm(patternField.text) }, primary = true) {
                Text(stringResource(R.string.action_confirm))
            }
        }
    }
}

@Composable
fun TimePatternDocDialog(
    batch: BatchRenameUiState?,
    onDismiss: () -> Unit,
) {
    if (batch == null || !batch.timeDocVisible) return
    val titles = stringArrayResource(R.array.time_pattern_doc_titles)
    val contents = stringArrayResource(R.array.time_pattern_doc_contents)
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_time_doc_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            titles.forEachIndexed { index, title ->
                Column {
                    Text(
                        title,
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Text(
                        contents.getOrElse(index) { "" },
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.files_attr_close))
        }
    }
}

@Composable
fun ShareCacheConfirmDialog(
    entries: List<RemoteFileEntry>?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    if (entries == null) return
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.files_share_need_cache_title),
        summary = stringResource(R.string.files_share_need_cache_message),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEach { entry ->
                Text(
                    entry.name,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FileDialogActions(
                onDismiss = onDismiss,
                onConfirm = onConfirm,
                confirmLabel = stringResource(R.string.files_share_cache_confirm),
            )
        }
    }
}
