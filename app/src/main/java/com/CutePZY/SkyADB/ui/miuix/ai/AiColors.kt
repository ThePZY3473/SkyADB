package com.CutePZY.SkyADB.ui.miuix.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import com.CutePZY.SkyADB.ui.ai.AiMarkdownTheme
import com.mikepenz.markdown.model.DefaultMarkdownColors
import com.mikepenz.markdown.model.DefaultMarkdownTypography
import com.mikepenz.markdown.model.markdownAlertColors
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

/** Miuix 版 Markdown 主题：排版取自 Miuix 文字样式，颜色取自当前 AI 页面配色，不混用 Material3 组件。 */
@Composable
internal fun rememberMiuixAiMarkdownTheme(ai: MiuixAiColors): AiMarkdownTheme {
    val textStyles = MiuixTheme.textStyles
    return remember(ai, textStyles) {
        val content = ai.content
        val body = textStyles.main.copy(color = content)
        val small = textStyles.body2.copy(color = content)
        val subtitle = textStyles.subtitle.copy(color = content)
        val linkStyle = TextLinkStyles(
            style = SpanStyle(
                color = ai.accentText,
                fontWeight = FontWeight.Medium,
                textDecoration = TextDecoration.Underline,
            ),
        )
        AiMarkdownTheme(
            colors = DefaultMarkdownColors(
                text = content,
                codeBackground = ai.codeBlockBackground,
                inlineCodeBackground = ai.codeBackground,
                dividerColor = ai.tableBorder,
                tableBackground = ai.tableRowEven,
                alert = markdownAlertColors(darkTheme = ai.dark),
                highlightText = content,
                highlightBackground = ai.accentText.copy(alpha = 0.16f),
            ),
            typography = DefaultMarkdownTypography(
                h1 = subtitle.copy(fontWeight = FontWeight.Bold),
                h2 = subtitle.copy(fontWeight = FontWeight.SemiBold),
                h3 = subtitle.copy(fontWeight = FontWeight.Medium),
                h4 = body.copy(fontWeight = FontWeight.SemiBold),
                h5 = body.copy(fontWeight = FontWeight.Medium),
                h6 = body.copy(fontWeight = FontWeight.Medium),
                text = body,
                code = small.copy(fontFamily = FontFamily.Monospace),
                inlineCode = body.copy(fontFamily = FontFamily.Monospace, fontSize = TextUnit.Unspecified),
                quote = small.copy(color = ai.quoteText, fontStyle = FontStyle.Italic),
                paragraph = body,
                ordered = body,
                bullet = body,
                list = body,
                textLink = linkStyle,
                table = small,
                alertTitle = body.copy(fontWeight = FontWeight.Bold),
            ),
        )
    }
}
