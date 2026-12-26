package com.CutePZY.SkyADB.ui.ai

import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.swmansion.enriched.markdown.compose.MarkdownStyle
import com.swmansion.enriched.markdown.compose.markdownStyle

/**
 * AI 页面局部配色。浅色模式保持原有颜色，深色模式从主题语义色派生分层中性色，
 * 避免纯黑底与高亮纯色，且不使用硬编码色值。
 */
@Immutable
internal data class AiColors(
    val dark: Boolean,
    val screenBackground: Color,
    val content: Color,
    val secondaryText: Color,
    val accentText: Color,
    val userBubbleBackground: Color,
    val userBubbleContent: Color,
    val toolCardBackground: Color,
    val toolCardBorder: Color,
    val thumbnailBackground: Color,
    val attachmentChipBackground: Color,
    val floatingButtonBackground: Color,
    val floatingButtonContent: Color,
    val sendEnabledTint: Color,
    val sendDisabledTint: Color,
    val stopControlContent: Color,
    val dialogBackground: Color,
    val dialogTitle: Color,
    val dialogSummary: Color,
    val primaryActionBackground: Color,
    val primaryActionContent: Color,
    val codeBackground: Color,
    val codeBlockBackground: Color,
    val codeBorder: Color,
    val quoteBackground: Color,
    val quoteBorder: Color,
    val quoteText: Color,
    val tableHeaderBackground: Color,
    val tableRowEven: Color,
    val tableRowOdd: Color,
    val tableBorder: Color,
)

@Composable
internal fun rememberAiColors(): AiColors {
    val scheme = MaterialTheme.colorScheme
    val dialogBackground = AlertDialogDefaults.containerColor
    val dialogTitle = AlertDialogDefaults.titleContentColor
    val dialogSummary = AlertDialogDefaults.textContentColor
    return remember(scheme, dialogBackground, dialogTitle, dialogSummary) {
        buildAiColors(scheme, dialogBackground, dialogTitle, dialogSummary)
    }
}

private fun buildAiColors(
    scheme: ColorScheme,
    dialogBackground: Color,
    dialogTitle: Color,
    dialogSummary: Color,
): AiColors {
    val dark = scheme.surface.luminance() < 0.5f
    return if (!dark) {
        AiColors(
            dark = false,
            screenBackground = scheme.background,
            content = scheme.onBackground,
            secondaryText = scheme.onSurfaceVariant,
            accentText = scheme.primary,
            userBubbleBackground = scheme.primary.copy(alpha = 0.10f),
            userBubbleContent = scheme.onSurface,
            toolCardBackground = scheme.onSurface.copy(alpha = 0.04f),
            toolCardBorder = Color.Transparent,
            thumbnailBackground = scheme.onSurface.copy(alpha = 0.06f),
            attachmentChipBackground = scheme.surfaceContainer,
            floatingButtonBackground = scheme.background,
            floatingButtonContent = scheme.onBackground,
            sendEnabledTint = scheme.primary,
            sendDisabledTint = scheme.onSurface.copy(alpha = 0.35f),
            stopControlContent = scheme.error,
            dialogBackground = dialogBackground,
            dialogTitle = dialogTitle,
            dialogSummary = dialogSummary,
            primaryActionBackground = scheme.primary,
            primaryActionContent = scheme.onPrimary,
            codeBackground = scheme.surfaceContainerHigh,
            codeBlockBackground = scheme.surfaceContainerLow,
            codeBorder = scheme.outline,
            quoteBackground = scheme.surfaceContainerLow,
            quoteBorder = scheme.outline,
            quoteText = scheme.onSurfaceVariant,
            tableHeaderBackground = scheme.surfaceContainerHigh,
            tableRowEven = scheme.surfaceContainerLow,
            tableRowOdd = scheme.surface,
            tableBorder = scheme.outline,
        )
    } else {
        val accent = lerp(scheme.primary, scheme.onSurfaceVariant, 0.30f)
        AiColors(
            dark = true,
            screenBackground = scheme.surface,
            content = scheme.onBackground,
            secondaryText = scheme.onSurfaceVariant,
            accentText = accent,
            userBubbleBackground = lerp(scheme.surfaceContainerHigh, scheme.primary, 0.18f),
            userBubbleContent = scheme.onSurface,
            toolCardBackground = scheme.surfaceContainerHigh,
            toolCardBorder = scheme.outline,
            thumbnailBackground = scheme.surfaceContainerHigh,
            attachmentChipBackground = scheme.surfaceContainerHigh,
            floatingButtonBackground = scheme.surfaceContainerHigh,
            floatingButtonContent = scheme.onSurface,
            sendEnabledTint = accent,
            sendDisabledTint = scheme.onSurface.copy(alpha = 0.42f),
            stopControlContent = scheme.error,
            dialogBackground = scheme.surfaceContainerHigh,
            dialogTitle = scheme.onSurface,
            dialogSummary = scheme.onSurfaceVariant,
            primaryActionBackground = lerp(scheme.primaryContainer, scheme.surfaceContainerHigh, 0.40f),
            primaryActionContent = scheme.onPrimaryContainer,
            codeBackground = scheme.surfaceContainerHigh,
            codeBlockBackground = scheme.surfaceContainerLow,
            codeBorder = scheme.outline,
            quoteBackground = scheme.surfaceContainerLow,
            quoteBorder = scheme.outline,
            quoteText = scheme.onSurfaceVariant,
            tableHeaderBackground = lerp(scheme.surfaceContainerHigh, scheme.primary, 0.10f),
            tableRowEven = scheme.surfaceContainerLow,
            tableRowOdd = scheme.surface,
            tableBorder = scheme.outline,
        )
    }
}

/** 深色下输入框使用不透明容器与清晰边框，浅色保持 Material3 默认。 */
@Composable
internal fun aiTextFieldColors(): TextFieldColors {
    val ai = rememberAiColors()
    if (!ai.dark) return OutlinedTextFieldDefaults.colors()
    val scheme = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = scheme.onSurface,
        unfocusedTextColor = scheme.onSurface,
        disabledTextColor = scheme.onSurfaceVariant.copy(alpha = 0.7f),
        focusedContainerColor = scheme.surfaceContainerLow,
        unfocusedContainerColor = scheme.surfaceContainerLow,
        disabledContainerColor = scheme.surfaceContainerLow,
        cursorColor = scheme.primary,
        focusedBorderColor = scheme.primary,
        unfocusedBorderColor = scheme.outline,
        disabledBorderColor = scheme.outline.copy(alpha = 0.5f),
        focusedPlaceholderColor = scheme.onSurfaceVariant,
        unfocusedPlaceholderColor = scheme.onSurfaceVariant,
        focusedLabelColor = scheme.primary,
        unfocusedLabelColor = scheme.onSurfaceVariant,
        disabledLabelColor = scheme.onSurfaceVariant.copy(alpha = 0.7f),
        focusedLeadingIconColor = scheme.onSurfaceVariant,
        unfocusedLeadingIconColor = scheme.onSurfaceVariant,
        disabledLeadingIconColor = scheme.onSurfaceVariant.copy(alpha = 0.5f),
        focusedTrailingIconColor = ai.accentText,
        unfocusedTrailingIconColor = scheme.onSurfaceVariant,
        disabledTrailingIconColor = scheme.onSurfaceVariant.copy(alpha = 0.5f),
    )
}

@Composable
internal fun aiPrimaryButtonColors(ai: AiColors) = ButtonDefaults.buttonColors(
    containerColor = ai.primaryActionBackground,
    contentColor = ai.primaryActionContent,
)

@Composable
internal fun aiTextButtonColors(ai: AiColors) = ButtonDefaults.textButtonColors(contentColor = ai.accentText)

@Composable
internal fun aiOutlinedButtonColors(ai: AiColors) = ButtonDefaults.outlinedButtonColors(contentColor = ai.accentText)

/** Markdown 样式：浅色沿用原有段落/标题/链接配色，深色下补充代码、引用与表格的深色底和清晰边框。 */
@Composable
internal fun rememberAiMarkdownStyle(ai: AiColors): MarkdownStyle = remember(ai) {
    markdownStyle {
        val content = ai.content
        paragraph { this.color = content }
        h1 { this.color = content }
        h2 { this.color = content }
        h3 { this.color = content }
        h4 { this.color = content }
        h5 { this.color = content }
        h6 { this.color = content }
        link { this.color = ai.accentText }
        if (ai.dark) {
            // 深色下为各类行内正文元素显式指定正文色，避免库默认深色文字在深色底上不可读。
            strong { this.color = content }
            emphasis { this.color = content }
            strikethrough { this.color = content }
            underline { this.color = content }
            list {
                this.color = content
                this.bulletColor = content
                this.markerColor = content
            }
            taskList {
                this.checkedTextColor = content
                this.checkedColor = ai.accentText
                this.borderColor = ai.secondaryText
                this.checkmarkColor = ai.screenBackground
            }
            code {
                this.color = content
                this.backgroundColor = ai.codeBackground
                this.borderColor = ai.codeBorder
            }
            codeBlock {
                this.color = content
                this.backgroundColor = ai.codeBlockBackground
                this.borderColor = ai.codeBorder
                this.borderWidth = 1.dp
                this.cornerRadius = 8.dp
                this.padding = 10.dp
            }
            blockquote {
                this.color = ai.quoteText
                this.backgroundColor = ai.quoteBackground
                this.borderColor = ai.quoteBorder
                this.borderWidth = 1.dp
                this.cornerRadius = 8.dp
                this.padding = 10.dp
            }
            table {
                this.color = content
                this.headerBackgroundColor = ai.tableHeaderBackground
                this.headerTextColor = content
                this.rowEvenBackgroundColor = ai.tableRowEven
                this.rowOddBackgroundColor = ai.tableRowOdd
                this.borderColor = ai.tableBorder
                this.borderWidth = 1.dp
            }
        }
    }
}
