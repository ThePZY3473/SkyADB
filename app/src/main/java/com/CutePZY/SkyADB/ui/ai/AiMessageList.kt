package com.CutePZY.SkyADB.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.CutePZY.SkyADB.ai.AiRunPhase
import com.CutePZY.SkyADB.ui.theme.AppDimens

/**
 * Material3 版消息时间线。使用正序列表（不反转、不放底部占位项），
 * 自动贴底由外层根据 followsBottom 请求滚动到最后一项完成。
 */
@Composable
internal fun MaterialAiMessageList(
    timeline: List<AiTimelineEntry>,
    listState: LazyListState,
    visible: Boolean,
    phase: AiRunPhase?,
    lastMessageId: String?,
    bottomContentPadding: Dp,
    onLinkClick: (String) -> Unit,
    onStreamingTextGrow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppDimens.ScreenPadding,
            end = AppDimens.ScreenPadding,
            top = AppDimens.ScreenPadding,
            bottom = bottomContentPadding + AppDimens.ScreenPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(
            items = timeline,
            key = { it.key },
            contentType = { if (it is AiTimelineEntry.Work) "work" else "message" },
        ) { entry ->
            when (entry) {
                is AiTimelineEntry.Work -> MaterialWorkProcess(entry.messages)
                is AiTimelineEntry.Message -> MaterialMessage(
                    message = entry.message,
                    visible = visible,
                    phase = phase,
                    lastMessageId = lastMessageId,
                    onLinkClick = onLinkClick,
                    onStreamingTextGrow = onStreamingTextGrow,
                )
            }
        }
    }
}
