package com.CutePZY.SkyADB.ui.docs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ui.components.AppTopBar
import com.CutePZY.SkyADB.ui.theme.AppDimens

@Composable
fun UserGuideScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit = {},
    viewModel: UserGuideViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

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
    val lines = remember(markdown) { markdown.replace("\r\n", "\n").split('\n') }
    var inCodeBlock = false
    val rendered = remember(lines) {
        lines.map { line ->
            val trimmed = line.trimEnd()
            when {
                trimmed.trimStart().startsWith("```") -> {
                    inCodeBlock = !inCodeBlock
                    MarkdownLine.CodeFence
                }
                inCodeBlock -> MarkdownLine.Code(trimmed)
                trimmed.startsWith("#### ") -> MarkdownLine.Heading(trimmed.removePrefix("#### "), 4)
                trimmed.startsWith("### ") -> MarkdownLine.Heading(trimmed.removePrefix("### "), 3)
                trimmed.startsWith("## ") -> MarkdownLine.Heading(trimmed.removePrefix("## "), 2)
                trimmed.startsWith("# ") -> MarkdownLine.Heading(trimmed.removePrefix("# "), 1)
                trimmed.trim() == "---" -> MarkdownLine.Divider
                trimmed.startsWith("> ") -> MarkdownLine.Quote(cleanInline(trimmed.removePrefix("> ")))
                trimmed.trimStart().startsWith("- ") || trimmed.trimStart().startsWith("* ") -> {
                    MarkdownLine.Bullet(cleanInline(trimmed.trimStart().drop(2)))
                }
                trimmed.isBlank() -> MarkdownLine.Blank
                else -> MarkdownLine.Paragraph(cleanInline(trimmed.trimStart()))
            }
        }
    }

    LazyColumn(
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
                    Text(text = line.text, style = MaterialTheme.typography.bodyMedium)
                }
                is MarkdownLine.Bullet -> {
                    Text(
                        text = "• ${line.text}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                is MarkdownLine.Quote -> {
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp),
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
                MarkdownLine.CodeFence -> Unit
                MarkdownLine.Divider -> HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                MarkdownLine.Blank -> Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

private sealed class MarkdownLine {
    data class Heading(val text: String, val level: Int) : MarkdownLine()
    data class Paragraph(val text: String) : MarkdownLine()
    data class Bullet(val text: String) : MarkdownLine()
    data class Quote(val text: String) : MarkdownLine()
    data class Code(val text: String) : MarkdownLine()
    data object CodeFence : MarkdownLine()
    data object Divider : MarkdownLine()
    data object Blank : MarkdownLine()
}

/** 去掉行内常见 Markdown 标记，保留可读文本。 */
private fun cleanInline(text: String): String = text
    .replace("**", "")
    .replace("`", "")
