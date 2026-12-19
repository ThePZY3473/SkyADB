package com.CutePZY.SkyADB.ui.miuix.gallery

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.ui.gallery.GalleryFilter
import com.CutePZY.SkyADB.ui.gallery.MediaGalleryUiState
import com.CutePZY.SkyADB.ui.gallery.MediaGalleryViewModel
import com.CutePZY.SkyADB.ui.gallery.MediaItem
import com.CutePZY.SkyADB.ui.gallery.MediaType
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.EmptyState
import com.CutePZY.SkyADB.ui.miuix.components.FlatButton
import com.CutePZY.SkyADB.ui.miuix.components.FlatTabRow
import com.CutePZY.SkyADB.ui.miuix.components.MiuixTopBar
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MediaGalleryScreen(
    bottomPadding: Dp = 0.dp,
    onBackClick: () -> Unit,
    viewModel: MediaGalleryViewModel = viewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var previewItem by remember { mutableStateOf<MediaItem?>(null) }
    var deleteCandidate by remember { mutableStateOf<MediaItem?>(null) }

    val photoSaveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png"),
    ) { uri -> previewItem?.let { viewModel.saveToUri(context, it, uri) } }
    val videoSaveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("video/mp4"),
    ) { uri -> previewItem?.let { viewModel.saveToUri(context, it, uri) } }

    val onSaveClick: (MediaItem) -> Unit = { item ->
        previewItem = item
        if (item.type == MediaType.Photo) {
            photoSaveLauncher.launch(item.name)
        } else {
            videoSaveLauncher.launch(item.name)
        }
    }
    val onDeleteClick: (MediaItem) -> Unit = { item ->
        previewItem = null
        deleteCandidate = item
    }

    MediaGalleryContent(
        bottomPadding = bottomPadding,
        uiState = uiState,
        onBackClick = onBackClick,
        onRefreshClick = viewModel::refresh,
        onFilterClick = viewModel::setFilter,
        onItemClick = { previewItem = it },
        onSaveClick = onSaveClick,
        onDeleteClick = onDeleteClick,
    )

    deleteCandidate?.let { item ->
        WindowDialog(
            show = true,
            onDismissRequest = { deleteCandidate = null },
            title = stringResource(R.string.gallery_delete_confirm_title),
            summary = stringResource(R.string.gallery_delete_confirm_message, item.name),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { deleteCandidate = null },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        deleteCandidate = null
                        viewModel.delete(item)
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        color = MiuixTheme.colorScheme.error,
                        contentColor = MiuixTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            }
        }
    }

    previewItem?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = { previewItem = null },
            onSave = { onSaveClick(item) },
            onDelete = { onDeleteClick(item) },
        )
    }
}

@Composable
private fun MediaGalleryContent(
    bottomPadding: Dp,
    uiState: MediaGalleryUiState,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onFilterClick: (GalleryFilter) -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onSaveClick: (MediaItem) -> Unit,
    onDeleteClick: (MediaItem) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MiuixTopBar(
            title = stringResource(R.string.gallery_title),
            subtitle = stringResource(R.string.gallery_subtitle),
            onBackClick = onBackClick,
            actions = {
                IconButton(
                    onClick = onRefreshClick,
                    enabled = !uiState.loading,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Refresh,
                        contentDescription = stringResource(R.string.gallery_refresh_desc),
                        modifier = Modifier.size(22.dp),
                        tint = if (uiState.loading) {
                            MiuixTheme.colorScheme.disabledOnSurface
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        },
                    )
                }
            },
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            FlatTabRow(
                tabs = GalleryFilter.entries.map { stringResource(it.labelRes) },
                selectedTabIndex = GalleryFilter.entries.indexOf(uiState.filter),
                onTabSelected = { onFilterClick(GalleryFilter.entries[it]) },
                maxWidth = 120.dp,
            )
        }

        if (uiState.operationStatus !is OperationStatus.Idle) {
            GalleryStatus(
                status = uiState.operationStatus,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }

        when {
            uiState.loading && uiState.items.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .width(160.dp)
                        .padding(vertical = 8.dp),
                )
            }

            uiState.items.isEmpty() -> EmptyState(
                title = stringResource(R.string.gallery_empty_title),
                message = stringResource(R.string.gallery_empty_message),
                modifier = Modifier.padding(20.dp),
            )

            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    top = 8.dp,
                    end = 20.dp,
                    bottom = 20.dp + bottomPadding,
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(uiState.items, key = { it.file.absolutePath }) { item ->
                    MediaGridCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        onSaveClick = { onSaveClick(item) },
                        onDeleteClick = { onDeleteClick(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryStatus(
    status: OperationStatus,
    modifier: Modifier = Modifier,
) {
    when (status) {
        OperationStatus.Idle -> Unit
        is OperationStatus.Running -> Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = status.text,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
        is OperationStatus.Success -> Text(
            text = status.text,
            modifier = modifier,
            color = MiuixTheme.colorScheme.primary,
            style = MiuixTheme.textStyles.footnote1,
        )
        is OperationStatus.Failed -> Text(
            text = stringResource(R.string.device_status_error_format, status.text, status.suggestion),
            modifier = modifier,
            color = MiuixTheme.colorScheme.error,
            style = MiuixTheme.textStyles.footnote1,
        )
    }
}

@Composable
private fun MediaGridCard(
    item: MediaItem,
    onClick: () -> Unit,
    onSaveClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(0.dp),
        onClick = onClick,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                MediaThumbnail(item = item)
            }
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.name,
                    style = MiuixTheme.textStyles.body2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatSize(item.sizeBytes)} \u00b7 ${formatDate(item.lastModified)}",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                FlatButton(onClick = onSaveClick, primary = true) {
                    Icon(
                        imageVector = MiuixIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_save),
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
                FlatButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = MiuixIcons.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_delete),
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaThumbnail(item: MediaItem, modifier: Modifier = Modifier) {
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, key1 = item.file) {
        value = withContext(Dispatchers.IO) { decodeThumbnail(item) }
    }
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val image = thumbnail
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = stringResource(R.string.gallery_preview_desc),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                imageVector = MiuixIcons.Image,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.outline,
                modifier = Modifier.size(32.dp),
            )
        }
        if (item.type == MediaType.Video) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(38.dp)
                    .background(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Play,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun MediaPreviewDialog(
    item: MediaItem,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = item.name,
        maxWidth = 480.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (item.type) {
                MediaType.Photo -> PhotoPreview(item = item)
                MediaType.Video -> VideoPreview(item = item)
            }
            Text(
                text = "${formatSize(item.sizeBytes)} \u00b7 ${formatDate(item.lastModified)}",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_save))
                }
                Button(
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_delete))
                }
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    }
}

@Composable
private fun PhotoPreview(item: MediaItem) {
    val preview by produceState<ImageBitmap?>(initialValue = null, key1 = item.file) {
        value = withContext(Dispatchers.IO) { decodePreviewImage(item.file.absolutePath) }
    }
    val image = preview
    if (image == null) {
        Text(
            text = stringResource(R.string.gallery_preview_failed),
            color = MiuixTheme.colorScheme.error,
            style = MiuixTheme.textStyles.footnote1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        )
    } else {
        Image(
            bitmap = image,
            contentDescription = stringResource(R.string.gallery_preview_desc),
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(14.dp)),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun VideoPreview(item: MediaItem) {
    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                setVideoPath(item.file.absolutePath)
                setOnPreparedListener { it.start() }
                setOnErrorListener { _, _, _ -> true }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
            .clip(RoundedCornerShape(14.dp)),
    )
}

private fun decodeThumbnail(item: MediaItem): ImageBitmap? = try {
    when (item.type) {
        MediaType.Photo -> decodePreviewImage(item.file.absolutePath, ThumbMaxSize)
        MediaType.Video -> {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(item.file.absolutePath)
                retriever.getFrameAtTime(0)?.asImageBitmap()
            } finally {
                runCatching { retriever.release() }
            }
        }
    }
} catch (_: Exception) {
    null
}

private fun decodePreviewImage(path: String, maxSize: Int = PreviewMaxSize): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxSize || bounds.outHeight / sampleSize > maxSize) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize.coerceAtLeast(1) }
    return BitmapFactory.decodeFile(path, options)?.asImageBitmap()
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.getDefault(), "%.1f MB", mb)
    return String.format(Locale.getDefault(), "%.2f GB", mb / 1024.0)
}

private fun formatDate(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

private const val ThumbMaxSize = 400
private const val PreviewMaxSize = 1600
