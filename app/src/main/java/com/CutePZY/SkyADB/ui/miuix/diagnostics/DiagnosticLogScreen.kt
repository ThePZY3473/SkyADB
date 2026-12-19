package com.CutePZY.SkyADB.ui.miuix.diagnostics

import android.content.ClipData
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.diagnostics.DiagnosticFormatter
import com.CutePZY.SkyADB.diagnostics.DiagnosticLog
import com.CutePZY.SkyADB.ui.diagnostics.DiagnosticLogViewModel
import com.CutePZY.SkyADB.ui.miuix.components.EmptyState
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.theme.AppDimens
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Clear
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun DiagnosticLogScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    viewModel: DiagnosticLogViewModel = viewModel(),
) {
    val logs by viewModel.logs.collectAsState()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val clipLabel = stringResource(R.string.diagnostics_clip_label)
    val copiedToast = stringResource(R.string.diagnostics_copied_toast)

    DiagnosticLogContent(
        bottomPadding = bottomPadding,
        logs = logs,
        onBackClick = onBackClick,
        onClearClick = viewModel::clear,
        onCopyClick = {
            coroutineScope.launch {
                clipboard.setClipEntry(
                    ClipEntry(ClipData.newPlainText(clipLabel, viewModel.copyText(logs))),
                )
                Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
            }
        },
    )
}

@Composable
private fun DiagnosticLogContent(
    bottomPadding: Dp = 0.dp,
    logs: List<DiagnosticLog>,
    onBackClick: () -> Unit,
    onClearClick: () -> Unit,
    onCopyClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(R.string.settings_diagnostics_title),
            subtitle = stringResource(R.string.diagnostics_subtitle),
            onBackClick = onBackClick,
            actions = {
                IconButton(onClick = onCopyClick, enabled = logs.isNotEmpty()) {
                    Icon(
                        imageVector = MiuixIcons.Copy,
                        contentDescription = stringResource(R.string.syslog_copy_desc),
                    )
                }
                IconButton(onClick = onClearClick, enabled = logs.isNotEmpty()) {
                    Icon(
                        imageVector = MiuixIcons.Clear,
                        contentDescription = stringResource(R.string.syslog_clear_desc),
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.ScreenPadding,
                top = AppDimens.ScreenPadding,
                end = AppDimens.ScreenPadding,
                bottom = AppDimens.ScreenPadding + bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SectionGap),
        ) {
            item {
                SectionHeader(
                    title = stringResource(R.string.diagnostics_recent_errors_title),
                    description = stringResource(R.string.diagnostics_count_format, logs.size),
                )
            }
            if (logs.isEmpty()) {
                item {
                    EmptyState(
                        title = stringResource(R.string.diagnostics_empty_title),
                        message = stringResource(R.string.diagnostics_empty_message),
                    )
                }
            } else {
                items(logs, key = { it.id }) { log ->
                    DiagnosticLogCard(log)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticLogCard(log: DiagnosticLog) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = AppDimens.CardRadius,
        insideMargin = PaddingValues(AppDimens.CardPadding),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${stringResource(log.module.labelRes)} · ${log.operation}",
                style = MiuixTheme.textStyles.subtitle,
            )
            log.target?.let {
                Text(
                    text = it,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                )
            }
            Text(
                text = log.message,
                color = MiuixTheme.colorScheme.error,
                style = MiuixTheme.textStyles.body2,
            )
            Text(
                text = log.suggestion,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
            )
            log.errorMessage?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1.copy(fontFamily = FontFamily.Monospace),
                )
            }
            Text(
                text = DiagnosticFormatter.formatTime(log.timeMillis),
                color = MiuixTheme.colorScheme.outline,
                style = MiuixTheme.textStyles.footnote2,
            )
        }
    }
}
