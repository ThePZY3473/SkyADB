package com.CutePZY.SkyADB.ui.miuix.storage

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.storage.StorageCategory
import com.CutePZY.SkyADB.ui.storage.StorageCategoryItem
import com.CutePZY.SkyADB.ui.storage.StorageOverviewUiState
import com.CutePZY.SkyADB.ui.storage.StorageOverviewViewModel
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val CategoryColors = mapOf(
    StorageCategory.Images to Color(0xFF3B82F6),
    StorageCategory.Videos to Color(0xFF8B5CF6),
    StorageCategory.Audio to Color(0xFFEC4899),
    StorageCategory.Documents to Color(0xFF10B981),
    StorageCategory.Apk to Color(0xFFF59E0B),
    StorageCategory.Archives to Color(0xFFEF4444),
    StorageCategory.Downloads to Color(0xFF06B6D4),
    StorageCategory.Other to Color(0xFF6B7280),
)

@Composable
fun StorageOverviewScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    onOpenCategory: (path: String) -> Unit = {},
    viewModel: StorageOverviewViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    StorageOverviewContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onOpenCategory = onOpenCategory,
    )
}

@Composable
private fun StorageOverviewContent(
    bottomPadding: Dp = 0.dp,
    uiState: StorageOverviewUiState,
    onBackClick: () -> Unit,
    onOpenCategory: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background),
    ) {
        MiuixTopBar(
            title = stringResource(R.string.storage_overview_title),
            onBackClick = onBackClick,
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 8.dp,
                end = 16.dp,
                bottom = 16.dp + bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (uiState.loading) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            height = 2.dp,
                        )
                        Text(
                            text = stringResource(R.string.storage_overview_scanning),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            style = MiuixTheme.textStyles.footnote1,
                        )
                    }
                }
            }

            item {
                UsageHeaderCard(uiState)
            }

            if (uiState.categories.isNotEmpty()) {
                item { SectionHeader(title = stringResource(R.string.storage_section_user)) }
                item { CategoryListCard(uiState.categories, onOpenCategory) }
            }

            uiState.error?.let { error ->
                item {
                    Text(
                        text = error,
                        color = MiuixTheme.colorScheme.error,
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
            }
        }
    }
}

@Composable
private fun UsageHeaderCard(uiState: StorageOverviewUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatSize(uiState.usedBytes),
                    style = MiuixTheme.textStyles.title1,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.storage_of_total_format, formatSize(uiState.totalBytes)),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            SegmentedBar(uiState)
            Text(
                text = stringResource(R.string.storage_free_format, formatSize(uiState.freeBytes)),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
    }
}

@Composable
private fun SegmentedBar(uiState: StorageOverviewUiState) {
    val total = uiState.totalBytes.coerceAtLeast(1L)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (uiState.categories.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(uiState.usedRatio.coerceIn(0f, 1f))
                    .height(14.dp)
                    .background(MiuixTheme.colorScheme.primary),
            )
        } else {
            uiState.categories.forEach { item ->
                val fraction = (item.sizeBytes.toDouble() / total).toFloat().coerceAtLeast(0f)
                if (fraction > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(fraction)
                            .height(14.dp)
                            .background(CategoryColors[item.category] ?: Color.Gray),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryListCard(
    categories: List<StorageCategoryItem>,
    onOpenCategory: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(),
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            categories.forEach { item ->
                val path = item.category.path
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = path != null) { path?.let(onOpenCategory) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                color = CategoryColors[item.category] ?: Color.Gray,
                                shape = CircleShape,
                            ),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(item.category.labelRes),
                        modifier = Modifier.weight(1f),
                        style = MiuixTheme.textStyles.body1,
                    )
                    Text(
                        text = formatSize(item.sizeBytes),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = MiuixIcons.ChevronForward,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    return when {
        kb < 1024 -> String.format(Locale.US, "%.1f KB", kb)
        kb < 1024 * 1024 -> String.format(Locale.US, "%.1f MB", kb / 1024.0)
        kb < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", kb / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f TB", kb / (1024.0 * 1024.0 * 1024.0))
    }
}
