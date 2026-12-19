package com.CutePZY.SkyADB.ui.miuix.mirror

import android.view.KeyEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.ImmersiveFullscreen
import com.CutePZY.SkyADB.ui.mirror.MirrorViewModel
import com.CutePZY.SkyADB.ui.miuix.components.AppIcons
import com.CutePZY.SkyADB.ui.shared.screenStreamSurface
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Hide
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Show
import top.yukonga.miuix.kmp.icon.extended.VolumeOff
import top.yukonga.miuix.kmp.icon.extended.VolumeUp
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MirrorScreen(
    onBackClick: () -> Unit,
    viewModel: MirrorViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    var surface by remember { mutableStateOf<Surface?>(null) }
    // 右上角控制按钮（隐藏全部 / 菜单 / 退出）是否显示。
    var controlsVisible by remember { mutableStateOf(true) }
    // 底部按键条是否显示（由右上角菜单按钮单独控制）。
    var bottomVisible by remember { mutableStateOf(true) }
    // 上一次在“隐藏全部按钮”状态下按返回键的时间，用于区分单击回显 / 双击退出。
    var lastHiddenBackAt by remember { mutableLongStateOf(0L) }

    DisposableEffect(Unit) {
        onDispose { viewModel.stop() }
    }

    // 切回前台时自动重连：后台期间连接可能已被系统断开，无需用户手动重新进入控制模式。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppForeground()
    }

    // 隐藏全部按钮后：单击返回键/侧滑返回一次 -> 重新显示右上角按钮；
    // 双击返回键/侧滑返回两次 -> 快捷退出屏幕镜像。
    BackHandler {
        if (controlsVisible) {
            onBackClick()
        } else {
            val now = System.currentTimeMillis()
            if (now - lastHiddenBackAt <= DoubleBackExitIntervalMillis) {
                onBackClick()
            } else {
                lastHiddenBackAt = now
                controlsVisible = true
            }
        }
    }

    ImmersiveFullscreen()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val surfaceModifier = Modifier.screenStreamSurface(
                containerWidth = maxWidth.value,
                containerHeight = maxHeight.value,
                videoWidth = uiState.videoWidth,
                videoHeight = uiState.videoHeight,
            )
            AndroidView(
                modifier = surfaceModifier,
                factory = { context ->
                    SurfaceView(context).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                surface = holder.surface
                                viewModel.onSurfaceCreated(holder.surface)
                            }

                            override fun surfaceChanged(
                                holder: SurfaceHolder,
                                format: Int,
                                width: Int,
                                height: Int,
                            ) = Unit

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                surface = null
                                viewModel.onSurfaceDestroyed()
                            }
                        })
                        setOnTouchListener { view, event ->
                            if (surface != null) {
                                viewModel.sendTouch(event, view.width, view.height)
                            }
                            true
                        }
                    }
                },
            )
        }

        if (controlsVisible) {
            MirrorSideControls(
                modifier = Modifier.align(Alignment.TopEnd),
                bottomVisible = bottomVisible,
                screenPowerOn = uiState.screenPowerOn,
                audioEnabled = uiState.audioEnabled,
                onHideAll = {
                    controlsVisible = false
                    bottomVisible = false
                },
                onToggleControls = { bottomVisible = !bottomVisible },
                onClose = {
                    viewModel.stop()
                    onBackClick()
                },
                onScreenPowerClick = viewModel::toggleScreenPower,
                onAudioClick = viewModel::toggleAudioEnabled,
                onKey = viewModel::sendKey,
            )
        }

        uiState.audioError?.let { message ->
            MirrorNotice(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp, start = 96.dp, end = 96.dp),
                message = message,
            )
        }

        if (uiState.status is OperationStatus.Running || uiState.status is OperationStatus.Failed) {
            MirrorStatus(
                modifier = Modifier.align(Alignment.Center),
                status = uiState.status,
            )
        }
    }
}

private const val DoubleBackExitIntervalMillis = 400L

@Composable
private fun MirrorNotice(
    modifier: Modifier,
    message: String,
) {
    Card(
        modifier = modifier,
        cornerRadius = 12.dp,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surface,
            contentColor = MiuixTheme.colorScheme.error,
        ),
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            color = MiuixTheme.colorScheme.error,
            style = MiuixTheme.textStyles.footnote1,
        )
    }
}

@Composable
private fun MirrorSideControls(
    modifier: Modifier,
    bottomVisible: Boolean,
    screenPowerOn: Boolean,
    audioEnabled: Boolean,
    onHideAll: () -> Unit,
    onToggleControls: () -> Unit,
    onClose: () -> Unit,
    onScreenPowerClick: () -> Unit,
    onAudioClick: () -> Unit,
    onKey: (Int) -> Unit,
) {
    // 顶部操作与展开后的控制键统一放在右侧一列；横屏或小屏时可滚动，避免按键被裁掉。
    Column(
        modifier = modifier
            .statusBarsPadding()
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 隐藏全部按钮：进入纯净操作界面，单击返回键/侧滑返回一次即可恢复。
            MirrorLabeledButton(
                icon = MiuixIcons.Hide,
                label = stringResource(R.string.mirror_label_hide),
                contentDescription = stringResource(R.string.mirror_hide_all_desc),
                onClick = onHideAll,
            )
            MirrorLabeledButton(
                icon = MiuixIcons.More,
                label = stringResource(R.string.mirror_label_controls),
                contentDescription = stringResource(
                    if (bottomVisible) R.string.mirror_hide_controls_desc else R.string.mirror_show_controls_desc,
                ),
                onClick = onToggleControls,
            )
            MirrorLabeledButton(
                icon = MiuixIcons.Close,
                label = stringResource(R.string.mirror_label_exit),
                contentDescription = stringResource(R.string.mirror_close_desc),
                onClick = onClose,
            )
        }
        if (bottomVisible) {
            MirrorLabeledButton(
                icon = MiuixIcons.Back,
                label = stringResource(R.string.action_back),
                contentDescription = stringResource(R.string.action_back),
            ) { onKey(KeyEvent.KEYCODE_BACK) }
            MirrorLabeledButton(
                icon = AppIcons.RecentTasks,
                label = stringResource(R.string.mirror_label_recent),
                contentDescription = stringResource(R.string.mirror_recent_tasks_desc),
            ) { onKey(KeyEvent.KEYCODE_APP_SWITCH) }
            MirrorLabeledButton(
                icon = MiuixIcons.Home,
                label = stringResource(R.string.mirror_label_home),
                contentDescription = stringResource(R.string.remote_key_home),
            ) { onKey(KeyEvent.KEYCODE_HOME) }
            MirrorLabeledButton(
                icon = AppIcons.Power,
                label = stringResource(R.string.mirror_label_power),
                contentDescription = stringResource(R.string.remote_key_power),
            ) { onKey(KeyEvent.KEYCODE_POWER) }
            MirrorLabeledButton(
                icon = AppIcons.VolumeDown,
                label = stringResource(R.string.mirror_label_volume_down),
                contentDescription = stringResource(R.string.mirror_volume_down_desc),
            ) { onKey(KeyEvent.KEYCODE_VOLUME_DOWN) }
            MirrorLabeledButton(
                icon = MiuixIcons.VolumeUp,
                label = stringResource(R.string.mirror_label_volume_up),
                contentDescription = stringResource(R.string.mirror_volume_up_desc),
            ) { onKey(KeyEvent.KEYCODE_VOLUME_UP) }
            // 接管音频开关：开/关设备音频输出，避免设备无声音；与观看模式共用同一设置。
            MirrorLabeledButton(
                icon = if (audioEnabled) MiuixIcons.VolumeUp else MiuixIcons.VolumeOff,
                label = stringResource(R.string.mirror_label_audio),
                contentDescription = stringResource(
                    if (audioEnabled) R.string.mirror_audio_on_desc else R.string.mirror_audio_off_desc,
                ),
                tint = if (audioEnabled) Color.White else Color.White.copy(alpha = 0.45f),
                onClick = onAudioClick,
            )
            MirrorLabeledButton(
                icon = if (screenPowerOn) MiuixIcons.Hide else MiuixIcons.Show,
                label = stringResource(R.string.mirror_label_privacy),
                contentDescription = stringResource(
                    if (screenPowerOn) R.string.mirror_privacy_on_desc else R.string.mirror_privacy_off_desc,
                ),
                onClick = onScreenPowerClick,
            )
        }
    }
}

@Composable
private fun MirrorLabeledButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    enabled: Boolean = true,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    val contentColor = if (enabled) tint else tint.copy(alpha = 0.38f)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(24.dp),
            tint = contentColor,
        )
        Text(
            text = label,
            color = contentColor,
            style = MiuixTheme.textStyles.footnote2,
            maxLines = 1,
        )
    }
}

@Composable
private fun MirrorStatus(
    modifier: Modifier,
    status: OperationStatus,
) {
    Card(
        modifier = modifier.padding(24.dp),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surface,
            contentColor = MiuixTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (status) {
                is OperationStatus.Running -> Text(status.text)
                is OperationStatus.Failed -> {
                    Text(status.text, color = MiuixTheme.colorScheme.error)
                    Text(
                        text = status.suggestion,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
                else -> Unit
            }
        }
    }
}
