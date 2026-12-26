package com.CutePZY.SkyADB.ui.miuix.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.swmansion.enriched.markdown.compose.MarkdownStyle
import com.swmansion.enriched.markdown.compose.markdownStyle
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.layout.DialogDefaults
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Miuix 版 AI 页面局部配色。浅色模式保持原有颜色，深色模式从 Miuix 主题色派生，
 * 不使用纯黑 surface 作为大面积底色，也不使用硬编码色值。
 */
@Immutable
internal data class MiuixAiColors(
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
    val composerBackground: Color,
    val composerBorder: Color,
    val composerShadow: Color,
    val fieldBackground: Color,
    val floatingButtonBackground: Color,
    val floatingButtonContent: Color,
    val sendEnabledTint: Color,
    val sendDisabledTint: Color,
    val stopControlBackground: Color,
    val stopControlContent: Color,
    val dialogBackground: Color,
    val dialogTitle: Color,
    val dialogSummary: Color,
    val primaryActionBackground: Color,
    val primaryActionContent: Color,
    val textButtonContent: Color,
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
internal fun rememberMiuixAiColors(): MiuixAiColors {
    val scheme = MiuixTheme.colorScheme
    val dialogBackground = DialogDefaults.backgroundColor()
    val dialogTitle = DialogDefaults.titleColor()
    val dialogSummary = DialogDefaults.summaryColor()
    return remember(scheme, dialogBackground, dialogTitle, dialogSummary) {
        buildMiuixAiColors(scheme, dialogBackground, dialogTitle, dialogSummary)
    }
}

private fun buildMiuixAiColors(
    scheme: Colors,
    dialogBackground: Color,
    dialogTitle: Color,
    dialogSummary: Color,
): MiuixAiColors {
    val dark = scheme.background.luminance() < 0.5f
    return if (!dark) {
        MiuixAiColors(
            dark = false,
            screenBackground = scheme.background,
            content = scheme.onBackground,
            secondaryText = scheme.onSurfaceVariantSummary,
            accentText = scheme.primary,
            userBubbleBackground = scheme.primary.copy(alpha = 0.10f),
            userBubbleContent = scheme.onBackground,
            toolCardBackground = scheme.onBackground.copy(alpha = 0.04f),
            toolCardBorder = Color.Transparent,
            thumbnailBackground = scheme.onBackground.copy(alpha = 0.06f),
            attachmentChipBackground = scheme.background,
            composerBackground = scheme.background,
            composerBorder = scheme.onBackground.copy(alpha = 0.08f),
            composerShadow = scheme.windowDimming,
            fieldBackground = scheme.background,
            floatingButtonBackground = scheme.background,
            floatingButtonContent = scheme.onBackground,
            sendEnabledTint = scheme.onBackground,
            sendDisabledTint = scheme.onBackground.copy(alpha = 0.35f),
            stopControlBackground = scheme.onBackground,
            stopControlContent = scheme.background,
            dialogBackground = dialogBackground,
            dialogTitle = dialogTitle,
            dialogSummary = dialogSummary,
            primaryActionBackground = scheme.primary,
            primaryActionContent = scheme.onPrimary,
            textButtonContent = scheme.onSurface,
            codeBackground = scheme.surfaceContainerHighest,
            codeBlockBackground = scheme.surfaceContainerHighest,
            codeBorder = scheme.outline,
            quoteBackground = scheme.surfaceContainerHighest,
            quoteBorder = scheme.outline,
            quoteText = scheme.onSurfaceVariantSummary,
            tableHeaderBackground = scheme.surfaceContainerHighest,
            tableRowEven = scheme.surfaceContainerHighest,
            tableRowOdd = scheme.background,
            tableBorder = scheme.outline,
        )
    } else {
        val accent = lerp(scheme.primary, scheme.onBackgroundVariant, 0.40f)
        MiuixAiColors(
            dark = true,
            screenBackground = scheme.background,
            content = scheme.onBackground,
            secondaryText = scheme.onSurfaceSecondary,
            accentText = accent,
            userBubbleBackground = lerp(scheme.surfaceContainerHighest, scheme.primary, 0.18f),
            userBubbleContent = scheme.onSurface,
            toolCardBackground = scheme.surfaceContainerHighest,
            toolCardBorder = scheme.outline,
            thumbnailBackground = scheme.surfaceContainerHighest,
            attachmentChipBackground = scheme.surfaceContainerHighest,
            composerBackground = scheme.surfaceContainerHighest,
            composerBorder = scheme.outline,
            composerShadow = scheme.windowDimming.copy(alpha = 0.35f),
            fieldBackground = scheme.surfaceContainerHighest,
            floatingButtonBackground = scheme.surfaceContainerHighest,
            floatingButtonContent = scheme.onSurface,
            sendEnabledTint = accent,
            sendDisabledTint = scheme.onBackground.copy(alpha = 0.35f),
            stopControlBackground = scheme.outline,
            stopControlContent = scheme.onSurface,
            dialogBackground = scheme.surfaceContainerHighest,
            dialogTitle = scheme.onSurface,
            dialogSummary = scheme.onSurfaceSecondary,
            primaryActionBackground = lerp(scheme.surfaceContainerHighest, scheme.primary, 0.55f),
            primaryActionContent = scheme.onPrimary,
            textButtonContent = accent,
            codeBackground = scheme.surfaceContainerHighest,
            codeBlockBackground = scheme.surfaceContainerHighest,
            codeBorder = scheme.outline,
            quoteBackground = scheme.surfaceContainerHighest,
            quoteBorder = scheme.outline,
            quoteText = scheme.onSurfaceSecondary,
            tableHeaderBackground = lerp(scheme.surfaceContainerHighest, scheme.primary, 0.12f),
            tableRowEven = scheme.surfaceContainerHighest,
            tableRowOdd = scheme.background,
            tableBorder = scheme.outline,
        )
    }
}

/** 深色下设置页输入框使用高层容器底色，浅色保持 Miuix 默认。 */
@Composable
internal fun miuixAiTextFieldColors(ai: MiuixAiColors) =
    if (ai.dark) TextFieldDefaults.textFieldColors(backgroundColor = ai.fieldBackground)
    else TextFieldDefaults.textFieldColors()

/** 浅色保持 Miuix 原按钮颜色，深色改用低饱和主操作色。 */
@Composable
internal fun miuixAiButtonColors(ai: MiuixAiColors, primary: Boolean = false) =
    if (ai.dark) ButtonDefaults.buttonColors(
        color = ai.primaryActionBackground,
        contentColor = ai.primaryActionContent,
    ) else if (primary) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors()

@Composable
internal fun rememberMiuixAiMarkdownStyle(ai: MiuixAiColors): MarkdownStyle = remember(ai) {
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
