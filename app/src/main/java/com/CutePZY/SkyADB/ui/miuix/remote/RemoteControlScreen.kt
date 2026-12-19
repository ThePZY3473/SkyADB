package com.CutePZY.SkyADB.ui.miuix.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.miuix.components.AppIcons
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.MiuixErrorText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixHintText
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import com.CutePZY.SkyADB.ui.remote.RemoteControlUiState
import com.CutePZY.SkyADB.ui.remote.RemoteControlViewModel
import com.CutePZY.SkyADB.ui.remote.RemoteKey
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.VolumeOff
import top.yukonga.miuix.kmp.icon.extended.VolumeUp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun RemoteControlScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    viewModel: RemoteControlViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    var showCustomKeys by remember { mutableStateOf(false) }

    RemoteControlContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onKeyClick = viewModel::sendKey,
        onOpenCustomKeys = { showCustomKeys = true },
    )

    if (showCustomKeys) {
        CustomKeysDialog(
            uiState = uiState,
            onDismiss = { showCustomKeys = false },
            onInputChanged = viewModel::onCustomKeyInputChanged,
            onAdd = { viewModel.addCustomKey(uiState.customKeyInput) },
            onRemove = viewModel::removeCustomKey,
            onClear = viewModel::clearCustomKeys,
            onKeyClick = { sequence ->
                viewModel.sendCustomKey(sequence)
                showCustomKeys = false
            },
        )
    }
}

@Composable
private fun RemoteControlContent(
    bottomPadding: Dp,
    uiState: RemoteControlUiState,
    onBackClick: () -> Unit,
    onKeyClick: (RemoteKey) -> Unit,
    onOpenCustomKeys: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(bottom = bottomPadding)) {
        MiuixTopBar(
            title = stringResource(R.string.remote_title),
            subtitle = stringResource(R.string.remote_subtitle),
            onBackClick = onBackClick,
            actions = {
                IconButton(onClick = onOpenCustomKeys) {
                    Icon(
                        imageVector = AppIcons.Keyboard,
                        contentDescription = stringResource(R.string.remote_custom_keys_title),
                    )
                }
            },
        )
        RemoteStatus(status = uiState.status)
        RemotePanel(modifier = Modifier.weight(1f).fillMaxWidth(), onKeyClick = onKeyClick)
    }
}

@Composable
private fun RemotePanel(modifier: Modifier = Modifier, onKeyClick: (RemoteKey) -> Unit) {
    BoxWithConstraints(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val landscape = maxWidth >= 480.dp && maxWidth > maxHeight
        val directionSize = (maxHeight - if (landscape) 80.dp else 272.dp).coerceIn(144.dp, 224.dp)
        Surface(
            modifier = if (landscape) {
                Modifier.widthIn(max = 640.dp).fillMaxSize()
            } else {
                Modifier.widthIn(max = 320.dp).fillMaxHeight().fillMaxWidth()
            },
            shape = RoundedCornerShape(32.dp),
            color = MiuixTheme.colorScheme.surfaceContainer,
        ) {
            if (landscape) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RemoteRow(powerKeys, onKeyClick)
                        DirectionPad(directionSize, onKeyClick)
                    }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        RemoteRow(navigationKeys, onKeyClick)
                        RemoteRow(volumeKeys, onKeyClick)
                        RemoteRow(mediaKeys, onKeyClick)
                    }
                }
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    RemoteRow(powerKeys, onKeyClick)
                    DirectionPad(directionSize, onKeyClick)
                    RemoteRow(navigationKeys, onKeyClick)
                    RemoteRow(volumeKeys, onKeyClick)
                    RemoteRow(mediaKeys, onKeyClick)
                }
            }
        }
    }
}

@Composable
private fun DirectionPad(diameter: Dp, onKeyClick: (RemoteKey) -> Unit) {
    // 向下取整，避免像素取整导致相邻触摸区域重叠。
    val keySize = (diameter.value / 3).toInt().dp
    Box(
        modifier = Modifier
            .size(diameter)
            .background(MiuixTheme.colorScheme.surfaceContainerHigh, CircleShape),
    ) {
        DirectionKey(
            key = RemoteKey.Up,
            icon = MiuixIcons.ChevronBackward,
            modifier = Modifier.align(Alignment.TopCenter).size(keySize),
            onKeyClick = onKeyClick,
            rotation = 90f,
        )
        DirectionKey(
            key = RemoteKey.Left,
            icon = MiuixIcons.ChevronBackward,
            modifier = Modifier.align(Alignment.CenterStart).size(keySize),
            onKeyClick = onKeyClick,
        )
        DirectionKey(
            key = RemoteKey.Right,
            icon = MiuixIcons.ChevronForward,
            modifier = Modifier.align(Alignment.CenterEnd).size(keySize),
            onKeyClick = onKeyClick,
        )
        DirectionKey(
            key = RemoteKey.Down,
            icon = MiuixIcons.ChevronBackward,
            modifier = Modifier.align(Alignment.BottomCenter).size(keySize),
            onKeyClick = onKeyClick,
            rotation = 270f,
        )
        RemoteKeySurface(
            key = RemoteKey.Center,
            modifier = Modifier.align(Alignment.Center).size(keySize),
            onKeyClick = onKeyClick,
            shape = CircleShape,
            color = MiuixTheme.colorScheme.surface,
        ) {
            Text(
                text = stringResource(RemoteKey.Center.labelRes),
                style = MiuixTheme.textStyles.subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DirectionKey(
    key: RemoteKey,
    icon: ImageVector,
    modifier: Modifier,
    onKeyClick: (RemoteKey) -> Unit,
    rotation: Float = 0f,
) {
    RemoteKeySurface(
        key = key,
        modifier = modifier,
        onKeyClick = onKeyClick,
        shape = CircleShape,
        color = Color.Transparent,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(28.dp).rotate(rotation),
        )
    }
}

@Composable
private fun RemoteRow(keys: List<KeyAction>, onKeyClick: (RemoteKey) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        keys.forEach { (key, icon) ->
            RemoteKeySurface(
                key = key,
                modifier = Modifier.weight(1f).height(56.dp),
                onKeyClick = onKeyClick,
                shape = RoundedCornerShape(18.dp),
                color = MiuixTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(key.labelRes),
                        style = MiuixTheme.textStyles.footnote2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteKeySurface(
    key: RemoteKey,
    modifier: Modifier,
    onKeyClick: (RemoteKey) -> Unit,
    shape: Shape = RoundedCornerShape(18.dp),
    color: Color,
    content: @Composable () -> Unit,
) {
    val label = stringResource(key.labelRes)
    Surface(
        onClick = { onKeyClick(key) },
        modifier = modifier.semantics { contentDescription = label },
        shape = shape,
        color = color,
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun RemoteStatus(status: OperationStatus) {
    var showDetails by remember(status) { mutableStateOf(false) }
    val text = when (status) {
        OperationStatus.Idle -> ""
        is OperationStatus.Running -> status.text
        is OperationStatus.Success -> status.text
        is OperationStatus.Failed ->
            stringResource(R.string.device_status_error_format, status.text, status.suggestion)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                enabled = status is OperationStatus.Failed,
                role = Role.Button,
            ) { showDetails = true },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (status is OperationStatus.Failed) {
                MiuixTheme.colorScheme.error
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (showDetails && status is OperationStatus.Failed) {
        WindowDialog(
            show = true,
            onDismissRequest = { showDetails = false },
            title = status.text,
            summary = status.suggestion,
        ) {
            Button(
                onClick = { showDetails = false },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        }
    }
}

@Composable
private fun CustomKeysDialog(
    uiState: RemoteControlUiState,
    onDismiss: () -> Unit,
    onInputChanged: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onKeyClick: (String) -> Unit,
) {
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.remote_custom_keys_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextField(
                value = uiState.customKeyInput,
                onValueChange = onInputChanged,
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.remote_custom_key_label),
                useLabelAsPlaceholder = false,
                singleLine = true,
            )
            if (uiState.customKeyError != null) {
                MiuixErrorText(text = uiState.customKeyError)
            } else {
                MiuixHintText(text = stringResource(R.string.remote_custom_key_hint))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onAdd,
                    enabled = uiState.customKeyInput.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(stringResource(R.string.remote_add_custom_key))
                }
                Button(
                    onClick = onClear,
                    enabled = uiState.customKeys.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.remote_clear_custom_keys))
                }
            }

            if (uiState.customKeys.isEmpty()) {
                Text(
                    text = stringResource(R.string.remote_custom_key_empty),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.customKeys.forEach { sequence ->
                        Surface(
                            onClick = { onKeyClick(sequence) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MiuixTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = sequence,
                                    modifier = Modifier.weight(1f),
                                    style = MiuixTheme.textStyles.body1,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(
                                    onClick = { onRemove(sequence) },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Delete,
                                        contentDescription = stringResource(R.string.remote_delete_custom_key),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        }
    }
}

private data class KeyAction(
    val key: RemoteKey,
    val icon: ImageVector,
)

private val powerKeys = listOf(
    KeyAction(RemoteKey.Wakeup, AppIcons.Wake),
    KeyAction(RemoteKey.Power, AppIcons.Power),
    KeyAction(RemoteKey.Sleep, AppIcons.Sleep),
)

private val navigationKeys = listOf(
    KeyAction(RemoteKey.Back, MiuixIcons.Back),
    KeyAction(RemoteKey.Home, MiuixIcons.Home),
    KeyAction(RemoteKey.Menu, MiuixIcons.More),
)

private val volumeKeys = listOf(
    KeyAction(RemoteKey.VolumeDown, AppIcons.VolumeDown),
    KeyAction(RemoteKey.Mute, MiuixIcons.VolumeOff),
    KeyAction(RemoteKey.VolumeUp, MiuixIcons.VolumeUp),
)

private val mediaKeys = listOf(
    KeyAction(RemoteKey.Previous, AppIcons.SkipPrevious),
    KeyAction(RemoteKey.PlayPause, AppIcons.PlayPause),
    KeyAction(RemoteKey.Next, AppIcons.SkipNext),
)
