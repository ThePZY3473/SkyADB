package com.CutePZY.SkyADB.ui.miuix.shell

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.EmptyState
import com.CutePZY.SkyADB.ui.miuix.components.MiuixHintText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import com.CutePZY.SkyADB.ui.shell.ShellMode
import com.CutePZY.SkyADB.ui.shell.ShellUiState
import com.CutePZY.SkyADB.ui.shell.ShellViewModel
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ShellScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    mode: ShellMode = ShellMode.Device,
    viewModel: ShellViewModel = viewModel(key = "shell_${mode.name}"),
) {
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(mode) { viewModel.setMode(mode) }

    ShellContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        mode = mode,
        onBackClick = onBackClick,
        onCommandChanged = viewModel::onCommandChanged,
        onExecuteClick = viewModel::onExecuteClick,
        onStopClick = viewModel::stopExecution,
        onHistoryCommandClick = viewModel::onHistoryCommandClick,
        onToggleFavoriteClick = viewModel::toggleFavorite,
        onFavoriteClick = viewModel::onFavoriteClick,
    )
}

@Composable
private fun ShellContent(
    bottomPadding: Dp = 0.dp,
    uiState: ShellUiState,
    mode: ShellMode = ShellMode.Device,
    onBackClick: () -> Unit,
    onCommandChanged: (String) -> Unit,
    onExecuteClick: () -> Unit,
    onHistoryCommandClick: (String) -> Unit,
    onToggleFavoriteClick: (String) -> Unit = {},
    onFavoriteClick: (String) -> Unit = {},
    onStopClick: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(
                when {
                    mode == ShellMode.AdbHost -> R.string.adb_shell_title
                    uiState.fastboot -> R.string.fastboot_console_title
                    else -> R.string.shell_title
                },
            ),
            onBackClick = onBackClick,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                top = 16.dp,
                end = 20.dp,
                bottom = 20.dp + bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ShellCommandCard(
                    uiState = uiState,
                    mode = mode,
                    onCommandChanged = onCommandChanged,
                    onExecuteClick = onExecuteClick,
                    onStopClick = onStopClick,
                    onToggleFavoriteClick = onToggleFavoriteClick,
                )
            }
            item { ShellOutputCard(output = uiState.output) }
            item {
                ShellFavoritesCard(
                    favorites = uiState.favorites,
                    onFavoriteClick = onFavoriteClick,
                    onRemoveFavoriteClick = onToggleFavoriteClick,
                )
            }
            item {
                ShellHistoryCard(history = uiState.history, onHistoryCommandClick = onHistoryCommandClick)
            }
        }
    }
}

@Composable
private fun ShellCommandCard(
    uiState: ShellUiState,
    mode: ShellMode = ShellMode.Device,
    onCommandChanged: (String) -> Unit,
    onExecuteClick: () -> Unit,
    onStopClick: () -> Unit,
    onToggleFavoriteClick: (String) -> Unit,
) {
    val labelText = stringResource(
        when {
            mode == ShellMode.AdbHost -> R.string.adb_shell_command_label
            uiState.fastboot -> R.string.fastboot_console_title
            else -> R.string.shell_command_label
        },
    )
    val placeholderText = stringResource(
        when {
            mode == ShellMode.AdbHost -> R.string.adb_shell_placeholder
            uiState.fastboot -> R.string.fastboot_command_placeholder
            else -> R.string.shell_command_placeholder
        },
    )
    val hintText = if (mode == ShellMode.Device) {
        stringResource(
            if (uiState.fastboot) {
                R.string.fastboot_command_input_hint
            } else {
                R.string.adb_command_input_hint
            },
        )
    } else {
        null
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(title = stringResource(R.string.shell_command_input_title))
            MiuixHintText(labelText)
            TextField(
                value = uiState.command,
                onValueChange = onCommandChanged,
                modifier = Modifier.fillMaxWidth(),
                label = placeholderText,
                useLabelAsPlaceholder = true,
                enabled = !uiState.running,
                singleLine = false,
                minLines = 1,
                maxLines = 4,
                trailingIcon = {
                    if (uiState.command.isNotBlank()) {
                        val isFavorite = uiState.command.trim() in uiState.favorites
                        IconButton(onClick = { onToggleFavoriteClick(uiState.command) }) {
                            Icon(
                                imageVector = if (isFavorite) MiuixIcons.FavoritesFill else MiuixIcons.Favorites,
                                contentDescription = stringResource(
                                    if (isFavorite) R.string.shell_remove_favorite else R.string.shell_add_favorite,
                                ),
                            )
                        }
                    }
                },
            )
            if (hintText != null) {
                MiuixHintText(hintText)
            }
            ShellStatusMessage(status = uiState.operationStatus)
            if (uiState.running) {
                Button(
                    onClick = onStopClick,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        color = MiuixTheme.colorScheme.error,
                        contentColor = MiuixTheme.colorScheme.onError,
                    ),
                ) {
                    Icon(imageVector = MiuixIcons.Close, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.action_stop))
                }
            } else {
                Button(
                    onClick = onExecuteClick,
                    enabled = uiState.executeEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Icon(imageVector = MiuixIcons.Play, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.action_execute))
                }
            }
        }
    }
}

@Composable
private fun ShellOutputCard(output: String) {
    val context = LocalContext.current
    var copied by remember(output) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(
                title = stringResource(R.string.shell_output_title),
                trailing = if (output.isNotBlank()) {
                    @Composable {
                        IconButton(
                            onClick = {
                                copyShellText(context, output)
                                copied = true
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (copied) MiuixIcons.Ok else MiuixIcons.Copy,
                                contentDescription = stringResource(
                                    if (copied) R.string.shell_output_copied else R.string.shell_copy_output,
                                ),
                                modifier = Modifier.size(18.dp),
                                tint = if (copied) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                } else {
                    null
                },
            )
            if (output.isBlank()) {
                EmptyState(title = stringResource(R.string.shell_no_output))
            } else {
                Text(
                    text = output,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                    fontFamily = FontFamily.Monospace,
                    style = MiuixTheme.textStyles.body2,
                )
            }
        }
    }
}

private fun copyShellText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("shell_output", text))
}

@Composable
private fun ShellFavoritesCard(
    favorites: List<String>,
    onFavoriteClick: (String) -> Unit,
    onRemoveFavoriteClick: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader(title = stringResource(R.string.shell_favorites_title))
            if (favorites.isEmpty()) {
                EmptyState(title = stringResource(R.string.shell_no_favorites))
            } else {
                favorites.forEach { command ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .clickable { onFavoriteClick(command) }
                            .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = command,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 10.dp),
                            fontFamily = FontFamily.Monospace,
                            style = MiuixTheme.textStyles.body2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { onRemoveFavoriteClick(command) }) {
                            Icon(
                                imageVector = MiuixIcons.Close,
                                contentDescription = stringResource(R.string.shell_remove_favorite),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShellHistoryCard(
    history: List<String>,
    onHistoryCommandClick: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader(title = stringResource(R.string.shell_history_title))
            if (history.isEmpty()) {
                EmptyState(title = stringResource(R.string.shell_no_history))
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    history.forEach { command ->
                        Button(
                            onClick = { onHistoryCommandClick(command) },
                            minWidth = 0.dp,
                            minHeight = 36.dp,
                            insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = command,
                                modifier = Modifier.widthIn(max = 280.dp),
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShellStatusMessage(status: OperationStatus) {
    when (status) {
        OperationStatus.Idle -> Unit
        is OperationStatus.Running -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            MiuixHintText(status.text)
        }
        is OperationStatus.Success -> Text(
            text = status.text,
            color = MiuixTheme.colorScheme.primary,
            style = MiuixTheme.textStyles.body2,
        )
        is OperationStatus.Failed -> Text(
            text = stringResource(R.string.device_status_error_format, status.text, status.suggestion),
            color = MiuixTheme.colorScheme.error,
            style = MiuixTheme.textStyles.body2,
        )
    }
}
