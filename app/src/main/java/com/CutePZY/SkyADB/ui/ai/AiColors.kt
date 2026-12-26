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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import com.mikepenz.markdown.model.DefaultMarkdownColors
import com.mikepenz.markdown.model.DefaultMarkdownTypography
import com.mikepenz.markdown.model.markdownAlertColors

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

/** Markdown 主题：正文与标题使用 Material3 排版，颜色取自当前 AI 页面配色，保证深浅色下都清晰可读。 */
@Composable
internal fun rememberAiMarkdownTheme(ai: AiColors): AiMarkdownTheme {
    val typography = MaterialTheme.typography
    return remember(ai, typography) {
        val content = ai.content
        val body = typography.bodyLarge.copy(color = content)
        val small = typography.bodyMedium.copy(color = content)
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
                h1 = typography.titleLarge.copy(color = content, fontWeight = FontWeight.Bold),
                h2 = typography.titleMedium.copy(color = content, fontWeight = FontWeight.Bold),
                h3 = typography.titleSmall.copy(color = content, fontWeight = FontWeight.SemiBold),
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
