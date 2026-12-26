package com.CutePZY.SkyADB.ui.miuix.ai

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ai.AiMessage
import com.CutePZY.SkyADB.ai.AiRunPhase
import com.CutePZY.SkyADB.ai.imageMime
import com.CutePZY.SkyADB.ui.ai.separateMarkdownTables
import com.CutePZY.SkyADB.ui.ai.smoothStreamingText
import com.CutePZY.SkyADB.ui.theme.AppDimens
import com.swmansion.enriched.markdown.compose.EnrichedMarkdownText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Miuix 版单条消息：助手消息使用 Markdown，用户消息显示为气泡与附件列表。 */
@Composable
internal fun MiuixAiMessage(
    message: AiMessage,
    visible: Boolean,
    phase: AiRunPhase?,
    lastMessageId: String?,
    onLinkClick: (String) -> Unit,
    onStreamingTextGrow: () -> Unit,
) {
    val ai = rememberMiuixAiColors()
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.role == "user") Alignment.End else Alignment.Start,
    ) {
        when (message.role) {
            "assistant" -> {
                val streaming = visible && phase == AiRunPhase.Answering && message.id == lastMessageId
                val displayed = smoothStreamingText(message.id, message.text, streaming)
                val renderText = remember(displayed) { separateMarkdownTables(displayed) }
                val markdownStyle = rememberMiuixAiMarkdownStyle(ai)
                // 平滑流式展示会在状态文本不再增长后继续追加可见内容，此时也要在跟随底部时贴底。
                val currentOnStreamingTextGrow by rememberUpdatedState(onStreamingTextGrow)
                val trackedLength = remember(message.id) { intArrayOf(-1) }
                LaunchedEffect(displayed.length) {
                    if (trackedLength[0] >= 0 && displayed.length > trackedLength[0]) currentOnStreamingTextGrow()
                    trackedLength[0] = displayed.length
                }
                // 文本从空变为非空时重建一次，避免 Markdown 组件缓存首次空测量结果导致高度为 0，同时避免流式追加时每帧都重建组件。
                key(renderText.isNotEmpty()) {
                    EnrichedMarkdownText(
                        markdown = renderText,
                        style = markdownStyle,
                        onLinkClick = onLinkClick,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            "user" -> MiuixUserBubble(message, ai)
            else -> Text(message.text, color = ai.content)
        }
    }
}

@Composable
private fun MiuixUserBubble(message: AiMessage, ai: MiuixAiColors) {
    Column(
        modifier = Modifier
            .widthIn(max = 320.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(ai.userBubbleBackground)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (message.attachments.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.widthIn(max = 292.dp),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.CompactGap),
            ) {
                items(message.attachments, key = { it.id }) { attachment ->
                    Row(
                        modifier = Modifier.widthIn(max = 200.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiuixAttachmentThumbnail(Uri.parse(attachment.uri), attachment.name)
                        Text(
                            attachment.name,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = ai.secondaryText,
                            style = MiuixTheme.textStyles.footnote1,
                        )
                    }
                }
            }
        } else if (message.attachmentName.isNotBlank()) {
            Text(
                message.attachmentName,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = ai.secondaryText,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
        if (message.text.isNotBlank()) {
            Text(message.text, color = ai.userBubbleContent)
        }
    }
}

/** 附件缩略图：图片解码为小尺寸位图，其它类型显示“文件”占位文字。 */
@Composable
internal fun MiuixAttachmentThumbnail(uri: Uri, name: String) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, uri, name) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                if (imageMime(resolver.getType(uri), name)?.startsWith("image/") != true) return@runCatching null
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 96 || bounds.outHeight / sample > 96) sample *= 2
                resolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(
                        it,
                        null,
                        android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
                    )
                }
            }.getOrNull()
        }
    }
    val ai = rememberMiuixAiColors()
    Box(
        modifier = Modifier
            .padding(end = 8.dp)
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ai.thumbnailBackground),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                stringResource(R.string.ai_file),
                style = MiuixTheme.textStyles.footnote1,
                color = ai.secondaryText,
            )
        }
    }
}
