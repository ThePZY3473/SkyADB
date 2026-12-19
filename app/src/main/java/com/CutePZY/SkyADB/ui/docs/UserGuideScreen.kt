package com.CutePZY.SkyADB.ui.docs

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.i18n.AppLanguage
import com.CutePZY.SkyADB.ui.components.AppTopBar
import com.CutePZY.SkyADB.ui.theme.AppDimens
import kotlinx.coroutines.launch

@Composable
fun UserGuideScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit = {},
    viewModel: UserGuideViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val documentLanguage = AppLanguage.effectiveLocaleTag()
    LaunchedEffect(documentLanguage) {
        viewModel.syncLanguage(documentLanguage)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = { Text(stringResource(R.string.user_guide_title)) },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
            },
        )

        val content = uiState.content
        when {
            content == null && uiState.loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.user_guide_loading),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            content == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = uiState.error ?: stringResource(R.string.user_guide_failed),
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = viewModel::retry) {
                            Text(stringResource(R.string.user_guide_retry))
                        }
                    }
                }
            }
            else -> {
                MarkdownContent(
                    markdown = content,
                    bottomPadding = bottomPadding,
                    refreshFailed = uiState.refreshFailed,
                )
            }
        }
    }
}

@Composable
private fun MarkdownContent(
    markdown: String,
    bottomPadding: Dp,
    refreshFailed: Boolean,
) {
    val rendered = remember(markdown) { parseMarkdown(markdown) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val headingIndex = remember(rendered) {
        buildMap {
            rendered.forEachIndexed { index, line ->
                if (line is MarkdownLine.Heading) {
                    put(githubSlug(line.text), index)
                }
            }
        }
    }
    val extraItemCount = if (refreshFailed) 1 else 0
    val onLinkClick: (String) -> Unit = { target ->
        if (target.startsWith("#")) {
            val anchor = Uri.decode(target.removePrefix("#")).trim().lowercase()
            val index = headingIndex[anchor]
                ?: headingIndex.entries.firstOrNull { it.key.substringAfter('-') == anchor }?.value
            if (index != null) {
                scope.launch { listState.animateScrollToItem(index + extraItemCount) }
            }
        } else {
            val url = resolveLinkUrl(target)
            if (url != null) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppDimens.ScreenPadding,
            top = AppDimens.ScreenPadding,
            end = AppDimens.ScreenPadding,
            bottom = AppDimens.ScreenPadding + bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (refreshFailed) {
            item {
                Text(
                    text = stringResource(R.string.user_guide_offline_refresh_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        itemsIndexed(rendered) { _, line ->
            when (line) {
                is MarkdownLine.Heading -> {
                    val style: TextStyle = when (line.level) {
                        1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        3 -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        else -> MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    }
                    Text(text = line.text, style = style)
                }
                is MarkdownLine.Paragraph -> {
                    MarkdownTextLine(
                        raw = line.raw,
                        style = MaterialTheme.typography.bodyMedium,
                        onLinkClick = onLinkClick,
                    )
                }
                is MarkdownLine.Bullet -> {
                    MarkdownTextLine(
                        raw = line.raw,
                        style = MaterialTheme.typography.bodyMedium,
                        onLinkClick = onLinkClick,
                        modifier = Modifier.padding(start = (6 + line.depth * 14).dp),
                        prefix = "• ",
                    )
                }
                is MarkdownLine.Quote -> {
                    MarkdownTextLine(
                        raw = line.raw,
                        style = MaterialTheme.typography.bodyMedium,
                        onLinkClick = onLinkClick,
                        modifier = Modifier.padding(start = 6.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontStyle = FontStyle.Italic,
                    )
                }
                is MarkdownLine.Code -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        )
                    }
                }
                is MarkdownLine.Table -> {
                    MarkdownTableView(table = line, onLinkClick = onLinkClick)
                }
                MarkdownLine.CodeFence -> Unit
                MarkdownLine.Divider -> HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                MarkdownLine.Blank -> Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun MarkdownTextLine(
    raw: String,
    style: TextStyle,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    prefix: String = "",
    color: Color = Color.Unspecified,
    fontStyle: FontStyle? = null,
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(raw, linkColor, prefix) {
        buildAnnotatedString {
            append(prefix)
            appendInlineMarkdown(this, raw, linkColor)
        }
    }
    val links = remember(raw) { extractLinks(raw) }
    val clickableModifier = if (links.isNotEmpty()) {
        Modifier.clickable { onLinkClick(links.first().second) }
    } else {
        Modifier
    }
    Text(
        text = annotated,
        style = style,
        modifier = modifier.then(clickableModifier),
        color = color,
        fontStyle = fontStyle,
    )
}

@Composable
private fun MarkdownTableView(
    table: MarkdownLine.Table,
    onLinkClick: (String) -> Unit,
) {
    val columnCount = maxOf(table.header.size, table.rows.maxOfOrNull { it.size } ?: 0)
    if (columnCount == 0) return
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, borderColor, RoundedCornerShape(8.dp)),
    ) {
        MarkdownTableRow(
            cells = table.header,
            columnCount = columnCount,
            header = true,
            onLinkClick = onLinkClick,
        )
        table.rows.forEach { row ->
            HorizontalDivider(color = borderColor)
            MarkdownTableRow(
                cells = row,
                columnCount = columnCount,
                header = false,
                onLinkClick = onLinkClick,
            )
        }
    }
}

@Composable
private fun MarkdownTableRow(
    cells: List<String>,
    columnCount: Int,
    header: Boolean,
    onLinkClick: (String) -> Unit,
) {
    val backgroundColor = if (header) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        Color.Transparent
    }
    val linkColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor),
    ) {
        for (index in 0 until columnCount) {
            val raw = cells.getOrElse(index) { "" }
            val annotated = remember(raw, linkColor) {
                buildAnnotatedString { appendInlineMarkdown(this, raw, linkColor) }
            }
            val links = remember(raw) { extractLinks(raw) }
            val weight = if (columnCount == 2) {
                if (index == 0) 0.9f else 1.1f
            } else {
                1f
            }
            val cellModifier = Modifier
                .weight(weight)
                .then(
                    if (links.isNotEmpty()) {
                        Modifier.clickable { onLinkClick(links.first().second) }
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 8.dp, vertical = 6.dp)
            Text(
                text = annotated,
                style = if (header) {
                    MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                } else {
                    MaterialTheme.typography.bodySmall
                },
                modifier = cellModifier,
            )
        }
    }
}

private sealed class MarkdownLine {
    data class Heading(val text: String, val level: Int) : MarkdownLine()
    data class Paragraph(val raw: String) : MarkdownLine()
    data class Bullet(val raw: String, val depth: Int) : MarkdownLine()
    data class Quote(val raw: String) : MarkdownLine()
    data class Code(val text: String) : MarkdownLine()
    data class Table(val header: List<String>, val rows: List<List<String>>) : MarkdownLine()
    data object CodeFence : MarkdownLine()
    data object Divider : MarkdownLine()
    data object Blank : MarkdownLine()
}

private val MarkdownLinkRegex = Regex("""\[([^\]]+)\]\(([^)\s]+)\)""")
private val TableSeparatorRegex = Regex("(?<!\\\\)\\|")

private fun parseMarkdown(markdown: String): List<MarkdownLine> {
    val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val result = mutableListOf<MarkdownLine>()
    var inCodeBlock = false
    var index = 0
    while (index < lines.size) {
        val trimmed = lines[index].trimEnd()
        val content = trimmed.trimStart()
        when {
            content.startsWith("```") -> {
                inCodeBlock = !inCodeBlock
                result.add(MarkdownLine.CodeFence)
            }
            inCodeBlock -> result.add(MarkdownLine.Code(trimmed))
            content.startsWith("#### ") -> {
                result.add(MarkdownLine.Heading(cleanInline(content.removePrefix("#### ")), 4))
            }
            content.startsWith("### ") -> {
                result.add(MarkdownLine.Heading(cleanInline(content.removePrefix("### ")), 3))
            }
            content.startsWith("## ") -> {
                result.add(MarkdownLine.Heading(cleanInline(content.removePrefix("## ")), 2))
            }
            content.startsWith("# ") -> {
                result.add(MarkdownLine.Heading(cleanInline(content.removePrefix("# ")), 1))
            }
            content == "---" -> result.add(MarkdownLine.Divider)
            content.startsWith("> ") -> result.add(MarkdownLine.Quote(content.removePrefix("> ")))
            content.startsWith("- ") || content.startsWith("* ") -> {
                val indent = trimmed.length - content.length
                val depth = (indent / 2).coerceIn(0, 2)
                result.add(MarkdownLine.Bullet(content.drop(2).trimStart(), depth))
            }
            content.startsWith("|") && index + 1 < lines.size && isTableSeparator(lines[index + 1]) -> {
                val header = splitTableRow(content)
                val rows = mutableListOf<List<String>>()
                var next = index + 2
                while (next < lines.size && lines[next].trim().startsWith("|")) {
                    val cells = splitTableRow(lines[next])
                    if (cells.any { it.isNotBlank() }) {
                        rows.add(cells)
                    }
                    next++
                }
                result.add(MarkdownLine.Table(header, rows))
                index = next
                continue
            }
            content.isBlank() -> result.add(MarkdownLine.Blank)
            else -> result.add(MarkdownLine.Paragraph(content))
        }
        index++
    }
    return result
}

private fun isTableSeparator(line: String): Boolean {
    val content = line.trim()
    if (!content.startsWith("|") || !content.contains('-')) return false
    val cells = splitTableRow(content)
    return cells.isNotEmpty() && cells.all { cell ->
        val value = cell.trim()
        value.isNotEmpty() && value.all { it == '-' || it == ':' || it == ' ' }
    }
}

private fun splitTableRow(line: String): List<String> {
    var content = line.trim()
    if (content.startsWith("|")) content = content.removePrefix("|")
    if (content.endsWith("|")) content = content.removeSuffix("|")
    return content.split(TableSeparatorRegex).map { it.trim().replace("\\|", "|") }
}

private fun extractLinks(raw: String): List<Pair<String, String>> =
    MarkdownLinkRegex.findAll(raw).map { it.groupValues[1] to it.groupValues[2] }.toList()

private fun appendInlineMarkdown(
    builder: AnnotatedString.Builder,
    raw: String,
    linkColor: Color,
) {
    var cursor = 0
    for (match in MarkdownLinkRegex.findAll(raw)) {
        builder.append(cleanInline(raw.substring(cursor, match.range.first)))
        val label = cleanInline(match.groupValues[1])
        builder.withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
            append(label)
        }
        cursor = match.range.last + 1
    }
    builder.append(cleanInline(raw.substring(cursor)))
}

/** 去掉行内常见 Markdown 标记，链接只保留显示文字。 */
private fun cleanInline(text: String): String = text
    .replace(MarkdownLinkRegex) { it.groupValues[1] }
    .replace("**", "")
    .replace("`", "")

/** 生成与 GitHub 标题锚点一致的 slug（小写、去标点、空格转连字符）。 */
private fun githubSlug(text: String): String = buildString {
    for (ch in text.trim().lowercase()) {
        when {
            ch == ' ' -> append('-')
            ch.isLetterOrDigit() || ch == '-' || ch == '_' -> append(ch)
        }
    }
}

private fun resolveLinkUrl(target: String): String? {
    val value = target.trim()
    if (value.isEmpty()) return null
    if (value.startsWith("http://") || value.startsWith("https://") || value.startsWith("mailto:")) {
        return value
    }
    val repoBase = "https://github.com/ThePZY3473/SkyADB/blob/main/"
    return if (value.startsWith("../")) {
        repoBase + value.removePrefix("../")
    } else {
        repoBase + "docs/" + value.removePrefix("./")
    }
}
