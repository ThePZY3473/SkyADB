package com.CutePZY.SkyADB.ui.remote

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.components.AppTopBar
import com.CutePZY.SkyADB.ui.theme.AdbManagerTheme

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
    bottomPadding: Dp = 0.dp,
    uiState: RemoteControlUiState,
    onBackClick: () -> Unit,
    onKeyClick: (RemoteKey) -> Unit,
    onOpenCustomKeys: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(bottom = bottomPadding)) {
        AppTopBar(
            title = {
                Column {
                    Text(stringResource(R.string.remote_title))
                    Text(
                        stringResource(R.string.remote_subtitle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
            },
            actions = {
                IconButton(onClick = onOpenCustomKeys) {
                    Icon(
                        Icons.Outlined.Keyboard,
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
            color = MaterialTheme.colorScheme.surfaceContainer,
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
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
    ) {
        DirectionKey(
            key = RemoteKey.Up,
            icon = Icons.Outlined.KeyboardArrowUp,
            modifier = Modifier.align(Alignment.TopCenter).size(keySize),
            onKeyClick = onKeyClick,
        )
        DirectionKey(
            key = RemoteKey.Left,
            icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
            modifier = Modifier.align(Alignment.CenterStart).size(keySize),
            onKeyClick = onKeyClick,
        )
        DirectionKey(
            key = RemoteKey.Right,
            icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            modifier = Modifier.align(Alignment.CenterEnd).size(keySize),
            onKeyClick = onKeyClick,
        )
        DirectionKey(
            key = RemoteKey.Down,
            icon = Icons.Outlined.KeyboardArrowDown,
            modifier = Modifier.align(Alignment.BottomCenter).size(keySize),
            onKeyClick = onKeyClick,
        )
        RemoteKeySurface(
            key = RemoteKey.Center,
            modifier = Modifier.align(Alignment.Center).size(keySize),
            onKeyClick = onKeyClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Text(
                text = stringResource(RemoteKey.Center.labelRes),
                style = MaterialTheme.typography.titleMedium,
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
            modifier = Modifier.size(28.dp),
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
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                        style = MaterialTheme.typography.labelSmall,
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
        contentColor = MaterialTheme.colorScheme.onSurface,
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
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (showDetails && status is OperationStatus.Failed) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text(status.text) },
            text = { Text(status.suggestion) },
            confirmButton = {
                TextButton(onClick = { showDetails = false }) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
        )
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.remote_custom_keys_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = uiState.customKeyInput,
                    onValueChange = onInputChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.remote_custom_key_label)) },
                    singleLine = true,
                    isError = uiState.customKeyError != null,
                )
                if (uiState.customKeyError != null) {
                    Text(
                        text = uiState.customKeyError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.remote_custom_key_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onAdd,
                        enabled = uiState.customKeyInput.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.remote_add_custom_key))
                    }
                    OutlinedButton(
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    uiState.customKeys.forEach { sequence ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onKeyClick(sequence) }
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = sequence,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { onRemove(sequence) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = stringResource(R.string.remote_delete_custom_key),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_confirm))
            }
        },
    )
}

private data class KeyAction(
    val key: RemoteKey,
    val icon: ImageVector,
)

private val powerKeys = listOf(
    KeyAction(RemoteKey.Wakeup, Icons.Outlined.PowerSettingsNew),
    KeyAction(RemoteKey.Power, Icons.Outlined.PowerSettingsNew),
    KeyAction(RemoteKey.Sleep, Icons.Outlined.PowerSettingsNew),
)

private val navigationKeys = listOf(
    KeyAction(RemoteKey.Back, Icons.AutoMirrored.Outlined.ArrowBack),
    KeyAction(RemoteKey.Home, Icons.Outlined.Home),
    KeyAction(RemoteKey.Menu, Icons.Outlined.Menu),
)

private val volumeKeys = listOf(
    KeyAction(RemoteKey.VolumeDown, Icons.AutoMirrored.Outlined.VolumeDown),
    KeyAction(RemoteKey.Mute, Icons.AutoMirrored.Outlined.VolumeOff),
    KeyAction(RemoteKey.VolumeUp, Icons.AutoMirrored.Outlined.VolumeUp),
)

private val mediaKeys = listOf(
    KeyAction(RemoteKey.Previous, Icons.AutoMirrored.Outlined.KeyboardArrowLeft),
    KeyAction(RemoteKey.PlayPause, Icons.Outlined.PlayArrow),
    KeyAction(RemoteKey.Next, Icons.AutoMirrored.Outlined.KeyboardArrowRight),
)

@Preview(name = "虚拟遥控器", showBackground = true, widthDp = 390)
@Composable
private fun RemoteControlContentPreview() {
    AdbManagerTheme(dynamicColor = false) {
        RemoteControlContent(
            uiState = RemoteControlUiState(),
            onBackClick = {},
            onKeyClick = {},
            onOpenCustomKeys = {},
        )
    }
}
