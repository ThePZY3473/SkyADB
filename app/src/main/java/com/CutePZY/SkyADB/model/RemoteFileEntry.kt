package com.CutePZY.SkyADB.model

data class RemoteFileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    /** 修改时间（毫秒），远程列表未提供时为 null。 */
    val modifiedMillis: Long? = null,
)

