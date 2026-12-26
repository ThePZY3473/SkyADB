package com.CutePZY.SkyADB.ui.files

import com.CutePZY.SkyADB.validation.FileNamePolicy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** 批量重命名配置。 */
data class BatchRenameOptions(
    val template: String = "{P}{S}",
    val find: String = "",
    val replace: String = "",
    val useRegex: Boolean = false,
)

data class BatchRenameItem(
    val originalName: String,
    val isDirectory: Boolean,
    val modifiedMillis: Long?,
)

data class BatchRenamePreview(
    val originalName: String,
    val newName: String,
    val valid: Boolean,
    val error: String? = null,
)

/** 批量重命名弹窗中可接收快捷文本的输入框。 */
enum class BatchRenameInput { Template, Find, Replace }

/** 在文本框的光标/选区位置插入文本后的结果。 */
data class BatchTextInsertion(val text: String, val cursor: Int)

object BatchRenameRules {
    const val DefaultTemplate = "{P}{S}"
    const val DefaultTimePattern = "yyyy-MM-dd_HH-mm-ss"

    /** 先展开 {P}/{S}/{T}/{N}/{zN}，再按查找/替换处理；返回错误文本或结果。 */
    fun buildNewName(
        item: BatchRenameItem,
        index: Int,
        options: BatchRenameOptions,
        timePattern: String,
        zone: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis(),
    ): BatchRenamePreview {
        val expanded = expandTemplate(item, index, options.template, timePattern, zone, nowMillis)
            ?: return BatchRenamePreview(item.originalName, item.originalName, false, "time")
        val replaced = runCatching {
            applyFindReplace(expanded, options.find, options.replace, options.useRegex)
        }.getOrElse { error ->
            return BatchRenamePreview(item.originalName, item.originalName, false, error.message ?: "regex")
        }
        return when {
            replaced.isBlank() -> BatchRenamePreview(item.originalName, replaced, false, "empty")
            !FileNamePolicy.isValid(replaced) -> BatchRenamePreview(item.originalName, replaced, false, "invalid")
            else -> BatchRenamePreview(item.originalName, replaced, true)
        }
    }

    fun buildPreviews(
        items: List<BatchRenameItem>,
        options: BatchRenameOptions,
        timePattern: String = DefaultTimePattern,
        zone: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis(),
    ): List<BatchRenamePreview> = items.mapIndexed { index, item ->
        buildNewName(item, index, options, timePattern, zone, nowMillis)
    }

    fun expandTemplate(
        item: BatchRenameItem,
        index: Int,
        template: String,
        timePattern: String,
        zone: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis(),
    ): String? {
        val source = template
        val (prefix, suffix) = splitName(item.originalName, item.isDirectory)
        val formatter = runCatching { DateTimeFormatter.ofPattern(timePattern, Locale.US) }.getOrNull() ?: return null
        val timeValue = runCatching {
            formatter.format(Instant.ofEpochMilli(item.modifiedMillis ?: nowMillis).atZone(zone))
        }.getOrElse { return null }
        val result = StringBuilder()
        var i = 0
        while (i < source.length) {
            val ch = source[i]
            if (ch != '{') {
                result.append(ch)
                i++
                continue
            }
            val end = source.indexOf('}', i + 1)
            if (end < 0) {
                result.append(ch)
                i++
                continue
            }
            val token = source.substring(i + 1, end)
            val replacement = when {
                token == "P" -> prefix
                token == "S" -> suffix
                token == "T" -> timeValue
                token.matches(Regex("z\\d+")) -> {
                    val start = token.drop(1).toLongOrNull() ?: return null
                    val number = start + index
                    number.toString().padStart(2, '0')
                }
                token.matches(Regex("\\d+")) -> {
                    val start = token.toLongOrNull() ?: return null
                    (start + index).toString()
                }
                else -> null
            }
            if (replacement == null) {
                result.append(ch)
                i++
            } else {
                result.append(replacement)
                i = end + 1
            }
        }
        return result.toString()
    }

    /** 返回 前缀 to 后缀（后缀含点）；隐藏文件与文件夹视为无扩展名。 */
    fun splitName(name: String, isDirectory: Boolean): Pair<String, String> {
        if (isDirectory) return name to ""
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return name to ""
        return name.substring(0, dot) to name.substring(dot)
    }

    fun applyFindReplace(value: String, find: String, replace: String, useRegex: Boolean): String {
        if (find.isEmpty()) return value
        return if (useRegex) {
            Regex(find).replace(value, replace)
        } else {
            value.replace(find, replace)
        }
    }

    fun validateTimePattern(pattern: String): Boolean {
        if (pattern.isBlank()) return false
        return try {
            DateTimeFormatter.ofPattern(pattern, Locale.US)
            true
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: DateTimeParseException) {
            false
        }
    }

    /** 在光标/选区位置插入文本；有选区时替换选区，返回新文本与新光标位置。 */
    fun insertAtSelection(text: String, selectionStart: Int, selectionEnd: Int, token: String): BatchTextInsertion {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val newText = buildString(text.length + token.length) {
            append(text, 0, start)
            append(token)
            append(text, end, text.length)
        }
        return BatchTextInsertion(newText, start + token.length)
    }

    /** 时间表达式是否包含未加引号的毫秒字段（S/SS/SSS），用于决定预览刷新频率。 */
    fun timePatternHasMillis(pattern: String): Boolean {
        var index = 0
        var inQuote = false
        while (index < pattern.length) {
            val ch = pattern[index]
            if (ch == '\'') {
                if (inQuote && index + 1 < pattern.length && pattern[index + 1] == '\'') {
                    index += 2
                    continue
                }
                inQuote = !inQuote
            } else if (!inQuote && ch == 'S') {
                return true
            }
            index++
        }
        return false
    }

    /** 按指定时间格式化时间表达式；非法表达式返回空字符串。 */
    fun formatTimePattern(pattern: String, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        return runCatching {
            DateTimeFormatter.ofPattern(pattern, Locale.US)
                .format(Instant.ofEpochMilli(nowMillis).atZone(zone))
        }.getOrDefault("")
    }

    /** 同名冲突时生成“名称 (1)”“名称 (2)”等，保留扩展名（目录不拆扩展名）。 */
    fun uniqueName(desired: String, isDirectory: Boolean, exists: (String) -> Boolean): String {
        if (!exists(desired)) return desired
        val (prefix, suffix) = splitName(desired, isDirectory)
        var counter = 1
        while (true) {
            val candidate = "$prefix ($counter)$suffix"
            if (!exists(candidate)) return candidate
            counter++
        }
    }
}
