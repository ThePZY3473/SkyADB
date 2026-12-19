package com.CutePZY.SkyADB.ui.miuix.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ui.theme.AppDimens
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Standard Miuix top bar used by all migrated pages. */
@Composable
fun MiuixTopBar(
    title: String,
    subtitle: String = "",
    onBackClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    SmallTopAppBar(
        title = title,
        subtitle = subtitle,
        color = MiuixTheme.colorScheme.background,
        navigationIcon = {
            if (onBackClick != null) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = MiuixIcons.Back,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
            }
        },
        actions = actions,
    )
}

@Composable
fun PreferenceIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = modifier.size(24.dp),
        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

@Composable
fun MiuixErrorText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = MiuixTheme.colorScheme.error,
        style = MiuixTheme.textStyles.footnote1,
    )
}

@Composable
fun MiuixHintText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        style = MiuixTheme.textStyles.footnote1,
    )
}

val DefaultPagePadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)

/**
 * Miuix 功能卡片统一阴影：浅色主题加深，暗色主题适度减弱（与卡片背景色区分配合）。
 */
@Composable
fun Modifier.miuixCardShadow(
    cornerRadius: Dp = AppDimens.CardRadius,
    lightElevation: Dp = 3.dp,
    darkElevation: Dp = 1.dp,
): Modifier {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    return shadow(
        elevation = if (isDark) darkElevation else lightElevation,
        shape = RoundedCornerShape(cornerRadius),
        clip = false,
    )
}
