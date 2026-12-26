package com.CutePZY.SkyADB.ui.files

import com.CutePZY.SkyADB.model.RemoteFileEntry

/** 复制/剪切剪贴板（仅内存状态）。 */
data class FileClipboard(
    val sourcePane: FilePaneId,
    val sourceDir: String,
    val entries: List<RemoteFileEntry>,
    val move: Boolean,
)

data class FileContextMenuState(
    val pane: FilePaneId,
    /** 长按空白处打开的菜单没有目标条目。 */
    val entry: RemoteFileEntry?,
    val entries: List<RemoteFileEntry>,
) {
    val blank: Boolean get() = entries.isEmpty()
}

enum class ConflictChoice { Replace, Skip, KeepBoth }

data class FileConflictItem(
    val name: String,
    val key: String = name,
    val pendingModified: Long?,
    val pendingSize: Long?,
    val existingModified: Long?,
    val existingSize: Long?,
    val isDirectory: Boolean,
)

sealed interface ConflictOperation {
    data class Paste(
        val clipboard: FileClipboard,
        val targetPane: FilePaneId,
        val targetDir: String,
        val choices: Map<String, ConflictChoice> = emptyMap(),
    ) : ConflictOperation

    data class RenameBatch(
        val pane: FilePaneId,
        val results: List<Pair<RemoteFileEntry, String>>,
        val choices: Map<String, ConflictChoice> = emptyMap(),
    ) : ConflictOperation
}

data class ConflictDialogState(
    val operation: ConflictOperation,
    val items: List<FileConflictItem>,
    val index: Int = 0,
    val applyToAll: Boolean = false,
    val selected: ConflictChoice = ConflictChoice.Replace,
)

enum class AttributeEditField { Permission, Owner, Group }

data class AttributeDialogState(
    val pane: FilePaneId,
    val entries: List<RemoteFileEntry>,
    val loading: Boolean = true,
    val summary: Boolean = false,
    val totalSizeBytes: Long? = null,
    val fileCount: Int = 0,
    val directoryCount: Int = 0,
    val name: String = "",
    val directory: String = "",
    val type: String = "",
    val sizeText: String = "",
    val modifiedText: String = "",
    val permission: String = "",
    val octalPermission: String = "",
    val owner: String = "",
    val group: String = "",
    val error: String? = null,
    val editing: AttributeEditField? = null,
    val editInput: String = "",
    val editError: String? = null,
    val message: String? = null,
    val permissionEditorVisible: Boolean = false,
)

data class BatchRenameUiState(
    /** 打开批量重命名菜单时固定的目标列表，避免依赖/修改选区。 */
    val entries: List<RemoteFileEntry> = emptyList(),
    val options: BatchRenameOptions = BatchRenameOptions(),
    val timePattern: String = BatchRenameRules.DefaultTimePattern,
    val previews: List<BatchRenamePreview> = emptyList(),
    val previewVisible: Boolean = false,
    val timeDialogVisible: Boolean = false,
    val timeDocVisible: Boolean = false,
    val error: String? = null,
)
