package com.CutePZY.SkyADB.ui.miuix.camera

import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.scrcpy.CameraFace
import com.CutePZY.SkyADB.ui.ImmersiveFullscreen
import com.CutePZY.SkyADB.ui.camera.CameraUiState
import com.CutePZY.SkyADB.ui.camera.CameraViewModel
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.AppIcons
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.ScreenCapture
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun CameraScreen(
    onBackClick: () -> Unit,
    viewModel: CameraViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    DisposableEffect(Unit) {
        onDispose { viewModel.stop() }
    }

    if (!uiState.started) {
        CameraSelectUi(
            onStart = viewModel::start,
            onBackClick = onBackClick,
        )
    } else {
        CameraDisplayUi(
            uiState = uiState,
            viewModel = viewModel,
            onBackClick = {
                viewModel.stop()
                onBackClick()
            },
        )
    }
}

/** 摄像头选择阶段：前置 / 后置。 */
@Composable
private fun CameraSelectUi(
    onStart: (CameraFace) -> Unit,
    onBackClick: () -> Unit,
) {
    var mode by remember { mutableStateOf(0) }
    val selection = when (mode) {
        1 -> CameraFace.Front
        else -> CameraFace.Back
    }
    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(R.string.camera_select_title),
            onBackClick = onBackClick,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(20.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = MiuixIcons.ScreenCapture,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MiuixTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.camera_select_hint),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { mode = 0 },
                            modifier = Modifier.weight(1f),
                            colors = if (mode == 0) {
                                ButtonDefaults.buttonColorsPrimary()
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                        ) {
                            Text(stringResource(R.string.camera_face_back))
                        }
                        Button(
                            onClick = { mode = 1 },
                            modifier = Modifier.weight(1f),
                            colors = if (mode == 1) {
                                ButtonDefaults.buttonColorsPrimary()
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                        ) {
                            Text(stringResource(R.string.camera_face_front))
                        }
                    }
                    Button(
                        onClick = { onStart(selection) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(stringResource(R.string.camera_start_view))
                    }
                }
            }
        }
    }
}

/** 摄像头显示阶段：单摄全屏 + 底部拍照/手电筒控制栏。 */
@Composable
private fun CameraDisplayUi(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    onBackClick: () -> Unit,
) {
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
            val videoSize = uiState.videoSize
            val mainModifier = Modifier.cameraSurfaceModifier(
                containerWidth = maxWidth.value,
                containerHeight = maxHeight.value,
                videoWidth = videoSize?.first ?: 0,
                videoHeight = videoSize?.second ?: 0,
            )
            CameraSurfaceView(
                modifier = mainModifier,
                onSurfaceCreated = viewModel::onSurfaceCreated,
                onSurfaceSizeChanged = viewModel::onSurfaceSizeChanged,
                onSurfaceDestroyed = viewModel::onSurfaceDestroyed,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(12.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val closeDesc = stringResource(R.string.camera_close_desc)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(role = Role.Button, onClick = onBackClick)
                    .semantics { contentDescription = closeDesc },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        CameraControlBar(
            uiState = uiState,
            onPhotoClick = viewModel::capturePhoto,
            onTorchClick = viewModel::toggleTorch,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp),
        )

        if (uiState.status is OperationStatus.Running || uiState.status is OperationStatus.Failed) {
            CameraStatus(
                modifier = Modifier.align(Alignment.Center),
                status = uiState.status,
            )
        }
    }
}

/** 底部控制栏：手电筒（仅后置）/ 拍照。 */
@Composable
private fun CameraControlBar(
    uiState: CameraUiState,
    onPhotoClick: () -> Unit,
    onTorchClick: () -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (uiState.face == CameraFace.Back) {
            CircleActionButton(
                onClick = onTorchClick,
                contentDescription = stringResource(
                    if (uiState.torchOn) R.string.camera_torch_off_desc else R.string.camera_torch_on_desc,
                ),
            ) {
                Icon(
                    imageVector = AppIcons.Wake,
                    contentDescription = null,
                    tint = if (uiState.torchOn) Color(0xFFFFD54F) else Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        CircleActionButton(
            onClick = onPhotoClick,
            contentDescription = stringResource(R.string.camera_take_photo_desc),
            emphasized = true,
        ) {
            Icon(
                imageVector = MiuixIcons.ScreenCapture,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

/** 带半透明圆形底色的操作按钮。 */
@Composable
private fun CircleActionButton(
    onClick: () -> Unit,
    contentDescription: String,
    emphasized: Boolean = false,
    content: @Composable () -> Unit,
) {
    val diameter = if (emphasized) 64.dp else 52.dp
    val desc = contentDescription
    Box(
        modifier = Modifier
            .size(diameter)
            .clip(CircleShape)
            .background(
                color = if (emphasized) {
                    MiuixTheme.colorScheme.primary
                } else {
                    Color.Black.copy(alpha = 0.45f)
                },
                shape = CircleShape,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun CameraSurfaceView(
    modifier: Modifier,
    onSurfaceCreated: (Surface) -> Unit,
    onSurfaceSizeChanged: (Int, Int) -> Unit,
    onSurfaceDestroyed: () -> Unit,
) {
    val currentOnCreated by rememberUpdatedState(onSurfaceCreated)
    val currentOnSizeChanged by rememberUpdatedState(onSurfaceSizeChanged)
    val currentOnDestroyed by rememberUpdatedState(onSurfaceDestroyed)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceView(context).apply {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        currentOnCreated(holder.surface)
                    }

                    override fun surfaceChanged(
                        holder: SurfaceHolder,
                        format: Int,
                        width: Int,
                        height: Int,
                    ) {
                        currentOnSizeChanged(width, height)
                    }

                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        currentOnDestroyed()
                    }
                })
            }
        },
    )
}

private fun Modifier.cameraSurfaceModifier(
    containerWidth: Float,
    containerHeight: Float,
    videoWidth: Int,
    videoHeight: Int,
): Modifier {
    if (containerWidth <= 0f || containerHeight <= 0f || videoWidth <= 0 || videoHeight <= 0) {
        return fillMaxSize()
    }
    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val containerRatio = containerWidth / containerHeight
    return if (containerRatio > videoRatio) {
        fillMaxHeight().aspectRatio(videoRatio)
    } else {
        fillMaxWidth().aspectRatio(videoRatio)
    }
}

@Composable
private fun CameraStatus(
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
