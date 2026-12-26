package com.CutePZY.SkyADB.ui.shell

/**
 * Shell / ADB Shell 实时输出缓冲（纯逻辑，便于 JVM 单测）。
 *
 * 按 UTF-8 字节数限制上限，超出后截断并置 [truncated]，不会切断代理对字符。
 */
internal class ShellOutputBuffer(val maxBytes: Int = DefaultMaxOutputBytes) {
    private val builder = StringBuilder()
    private var usedBytes = 0

    var truncated: Boolean = false
        private set

    /** 追加一段输出；返回文本是否发生变化（被截断后后续内容不再追加）。 */
    fun append(chunk: String): Boolean {
        if (chunk.isEmpty() || truncated) return false
        var changed = false
        var index = 0
        while (index < chunk.length) {
            val codePoint = chunk.codePointAt(index)
            val charCount = Character.charCount(codePoint)
            val bytes = utf8Bytes(codePoint)
            if (usedBytes + bytes > maxBytes) {
                truncated = true
                break
            }
            builder.append(chunk, index, index + charCount)
            usedBytes += bytes
            index += charCount
            changed = true
        }
        return changed
    }

    fun text(): String = builder.toString()

    companion object {
        const val DefaultMaxOutputBytes = 1_000_000

        fun utf8Bytes(codePoint: Int): Int = when {
            codePoint <= 0x7F -> 1
            codePoint <= 0x7FF -> 2
            codePoint <= 0xFFFF -> 3
            else -> 4
        }
    }
}
