package com.CutePZY.SkyADB.ui.ai

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.swmansion.enriched.markdown.EnrichedMarkdown
import com.swmansion.enriched.markdown.compose.MarkdownStyle
import com.swmansion.enriched.markdown.plugin.InternalPluginApi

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

/**
 * 对 EnrichedMarkdown 的 AndroidView 封装。
 *
 * 库自带的 EnrichedMarkdownText 在后台解析 Markdown，View 渲染完成后通过 requestLayout 更新高度；
 * 在 LazyColumn 中首次组合时如果高度为 0，后续内容增长不会及时触发 Compose 重新测量，
 * 导致回复只显示第一段或被裁剪，滑动列表后才完整显示。
 * 这里监听 View 的实际布局高度，把它作为最小高度约束回传给 Compose，强制列表项在内容增长时重新测量。
 */
@OptIn(InternalPluginApi::class)
@Composable
internal fun AiMarkdownText(
    markdown: String,
    style: MarkdownStyle,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val fontFamilyResolver = LocalFontFamilyResolver.current
    val styleConfig = remember(style, context, density, fontFamilyResolver) {
        style.resolveStyleConfig(context, density, fontFamilyResolver)
    }
    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    var measuredHeight by remember { mutableIntStateOf(0) }
    val minHeight = with(density) { measuredHeight.coerceAtLeast(1).toDp() }
    AndroidView(
        modifier = modifier.fillMaxWidth().heightIn(min = minHeight),
        factory = { viewContext ->
            EnrichedMarkdown(viewContext).apply {
                setOnLinkPressCallback { url -> currentOnLinkClick(url) }
                setIsSelectable(true)
                setEnableTaskListItemToggle(true)
                setMarkdownStyle(styleConfig)
                setMarkdownContent(markdown)
                addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                    val height = bottom - top
                    if (height != oldBottom - oldTop) measuredHeight = height
                }
            }
        },
        update = { view ->
            view.setMarkdownStyle(styleConfig)
            view.setMarkdownContent(markdown)
        },
        onReset = { view ->
            view.prepareForViewReuse()
            measuredHeight = 0
        },
        onRelease = { view ->
            view.prepareForViewReuse()
        },
    )
}
