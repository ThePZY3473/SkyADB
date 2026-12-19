package com.CutePZY.SkyADB.ui.miuix.screenshot

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import com.CutePZY.SkyADB.ui.miuix.components.SectionHeader
import com.CutePZY.SkyADB.ui.screenshot.ScreenshotUiState
import com.CutePZY.SkyADB.ui.screenshot.ScreenshotViewModel
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Clear
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.ScreenCapture
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ScreenshotScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    viewModel: ScreenshotViewModel = viewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png"),
    ) { uri ->
        viewModel.saveToUri(context, uri)
    }

    ScreenshotContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onCaptureClick = { viewModel.capture(context) },
        onSaveClick = { saveLauncher.launch(uiState.latestFileName ?: "screenshot.png") },
        onClearClick = viewModel::clearPreview,
    )
}

@Composable
private fun ScreenshotContent(
    bottomPadding: Dp,
    uiState: ScreenshotUiState,
    onBackClick: () -> Unit,
    onCaptureClick: () -> Unit,
    onSaveClick: () -> Unit,
    onClearClick: () -> Unit,
) {
    val hasPreview = uiState.latestLocalPath != null
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        MiuixTopBar(
            title = stringResource(R.string.screenshot_title),
            subtitle = stringResource(R.string.screenshot_subtitle),
            onBackClick = onBackClick,
            actions = {
                IconButton(onClick = onClearClick, enabled = hasPreview) {
                    Icon(
                        imageVector = MiuixIcons.Clear,
                        contentDescription = stringResource(R.string.action_clear_preview),
                        modifier = Modifier.size(22.dp),
                        tint = if (hasPreview) {
                            MiuixTheme.colorScheme.onSurface
                        } else {
                            MiuixTheme.colorScheme.disabledOnSurface
                        },
                    )
                }
            },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 20.dp + bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                insideMargin = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.screenshot_task_title),
                        description = stringResource(R.string.screenshot_task_desc),
                    )
                    Text(
                        text = uiState.latestFileName ?: stringResource(R.string.screenshot_no_screenshot_yet),
                        style = MiuixTheme.textStyles.subtitle,
                    )
                    if (hasPreview) {
                        ScreenshotPreview(localPath = uiState.latestLocalPath)
                    }
                    ScreenshotStatus(status = uiState.operationStatus)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onCaptureClick,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Icon(
                                imageVector = MiuixIcons.ScreenCapture,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.nav_screenshot))
                        }
                        Button(
                            onClick = onSaveClick,
                            enabled = uiState.saveEnabled,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Download,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_save))
                        }
                    }
                    Button(
                        onClick = onClearClick,
                        enabled = hasPreview,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Clear,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_clear_preview))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenshotStatus(status: OperationStatus) {
    when (status) {
        OperationStatus.Idle -> Unit
        is OperationStatus.Running -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = status.text,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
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

@Composable
private fun ScreenshotPreview(localPath: String?) {
    val preview = key(localPath) {
        produceState<PreviewState>(initialValue = PreviewState.Loading) {
            val image = withContext(Dispatchers.IO) { decodePreviewImage(localPath) }
            value = if (image == null) PreviewState.Failed else PreviewState.Ready(image)
        }.value
    }
    when (preview) {
        PreviewState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        PreviewState.Failed -> Text(
            text = stringResource(R.string.screenshot_preview_failed),
            color = MiuixTheme.colorScheme.error,
            style = MiuixTheme.textStyles.footnote1,
        )
        is PreviewState.Ready -> Image(
            bitmap = preview.image,
            contentDescription = stringResource(R.string.screenshot_preview_desc),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(14.dp)),
            contentScale = ContentScale.FillWidth,
        )
    }
}

private sealed interface PreviewState {
    data object Loading : PreviewState
    data object Failed : PreviewState
    data class Ready(val image: ImageBitmap) : PreviewState
}

private fun decodePreviewImage(path: String?): ImageBitmap? {
    if (path.isNullOrBlank()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > PreviewMaxSize || bounds.outHeight / sampleSize > PreviewMaxSize) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize.coerceAtLeast(1) }
    return BitmapFactory.decodeFile(path, options)?.asImageBitmap()
}

private const val PreviewMaxSize = 1600
