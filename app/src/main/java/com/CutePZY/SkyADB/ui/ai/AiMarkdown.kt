package com.CutePZY.SkyADB.ui.ai

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import com.mikepenz.markdown.compose.Markdown
import com.mikepenz.markdown.model.MarkdownColors
import com.mikepenz.markdown.model.MarkdownTypography

// MD4C treats a table immediately following a paragraph as part of that paragraph.
// Insert only the missing block boundary for a recognizable top-level GFM table.
internal fun separateMarkdownTables(markdown: String): String {
    if ('|' !in markdown || '-' !in markdown) return markdown
    val insertions = mutableListOf<Int>()
    var fenceChar = '\u0000'
    var fenceLength = 0
    var lineStart = 0
    var previousStart = -1
    var beforePrevious = ""
    var previous = ""
    while (lineStart < markdown.length) {
        val end = markdown.indexOf('\n', lineStart).let { if (it < 0) markdown.length else it }
        val line = markdown.substring(lineStart, end).removeSuffix("\r")
        val trimmed = line.trimStart(' ')
        val indent = line.length - trimmed.length
        val marker = trimmed.firstOrNull()
        val markerCount = if (marker == '`' || marker == '~') trimmed.takeWhile { it == marker }.length else 0
        if (indent <= 3 && markerCount >= 3) {
            if (fenceChar == '\u0000') { fenceChar = marker!!; fenceLength = markerCount }
            else if (marker == fenceChar && markerCount >= fenceLength && trimmed.drop(markerCount).isBlank()) fenceChar = '\u0000'
        } else if (fenceChar == '\u0000' && previousStart >= 0 && beforePrevious.isNotBlank() &&
            !beforePrevious.trimStart().startsWith('>') && !beforePrevious.trimStart().startsWith('|') &&
            isTableDelimiter(line) && tableColumnCount(previous) == tableColumnCount(line) && tableColumnCount(line) >= 1) {
            insertions.add(previousStart)
        }
        beforePrevious = previous
        previous = line
        previousStart = lineStart
        lineStart = if (end == markdown.length) markdown.length else end + 1
    }
    if (insertions.isEmpty()) return markdown
    return buildString(markdown.length + insertions.size) {
        var start = 0
        for (offset in insertions) { append(markdown, start, offset); append('\n'); start = offset }
        append(markdown, start, markdown.length)
    }
}

private val tableDelimiter = Regex("^ {0,3}\\|?\\s*:?-+:?\\s*(?:\\|\\s*:?-+:?\\s*)*\\|?\\s*$")
private fun isTableDelimiter(line: String): Boolean = '|' in line && tableDelimiter.matches(line)

// Ignore pipes escaped or inside code spans; trailing and leading pipes are optional in GFM.
private fun tableColumnCount(line: String): Int {
    if (line.startsWith("    ") || line.startsWith('\t')) return 0
    val text = line.trim()
    if (text.isEmpty() || text.startsWith('>')) return 0
    var pipes = 0
    var firstPipe = -1
    var lastPipe = -1
    var codeTicks = 0
    var i = 0
    while (i < text.length) {
        when (text[i]) {
            '\\' -> { i += 2; continue }
            '`' -> {
                val start = i
                while (i < text.length && text[i] == '`') i++
                val count = i - start
                if (codeTicks == 0) codeTicks = count else if (codeTicks == count) codeTicks = 0
                continue
            }
            '|' -> if (codeTicks == 0) { if (firstPipe < 0) firstPipe = i; lastPipe = i; pipes++ }
        }
        i++
    }
    if (pipes == 0) return 0
    return pipes + 1 - (if (firstPipe == 0) 1 else 0) - (if (lastPipe == text.lastIndex) 1 else 0)
}

/** 纯 Compose Markdown 渲染所需的配色与排版配置。 */
@Immutable
internal data class AiMarkdownTheme(
    val colors: MarkdownColors,
    val typography: MarkdownTypography,
)

/**
 * 使用纯 Compose Markdown 渲染器绘制消息。
 *
 * 不再使用原生 AndroidView 渲染 Markdown：AndroidView 在 LazyColumn 中内容超过一屏时
 * 无法可靠同步高度，会表现为整条消息空白。纯 Compose 节点由 Compose 正常测量和布局，
 * 超长消息可以直接滚动显示。
 */
@Composable
internal fun AiMarkdownText(
    markdown: String,
    theme: AiMarkdownTheme,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onHeightGrow: () -> Unit = {},
) {
    val currentOnLinkClick = rememberUpdatedState(onLinkClick)
    val currentOnHeightGrow = rememberUpdatedState(onHeightGrow)
    val lastHeight = remember { intArrayOf(0) }
    val linkHandler = remember {
        object : UriHandler {
            override fun openUri(uri: String) {
                currentOnLinkClick.value.invoke(uri)
            }
        }
    }
    CompositionLocalProvider(LocalUriHandler provides linkHandler) {
        Markdown(
            content = markdown,
            colors = theme.colors,
            typography = theme.typography,
            modifier = modifier
                .fillMaxWidth()
                .onSizeChanged { size ->
                    if (size.height > lastHeight[0]) currentOnHeightGrow.value.invoke()
                    lastHeight[0] = size.height
                },
            retainState = true,
        )
    }
}
