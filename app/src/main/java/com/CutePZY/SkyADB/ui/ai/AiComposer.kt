package com.CutePZY.SkyADB.ui.ai

import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ai.AI_INPUT_LIMIT
import com.CutePZY.SkyADB.ai.AiRunPhase
import com.CutePZY.SkyADB.ai.AiState
import com.CutePZY.SkyADB.ai.inputLength
import com.CutePZY.SkyADB.ui.theme.AppDimens

/**
 * Material3 版输入栏：运行/附件加载状态、待发送附件、字数提示与输入框。
 * 通过回调向外层报告高度，用于给消息列表预留底部空间。
 */
@Composable
internal fun MaterialAiComposer(
    state: AiState,
    ai: AiColors,
    onDraftChange: (String) -> Unit,
    onPickAttachments: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onHeightChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val input = state.draft
    val inputSize = remember(input) { inputLength(input) }
    val fieldColors = aiTextFieldColors()
    val canSend = (input.isNotBlank() || state.attachments.isNotEmpty()) &&
        inputSize <= AI_INPUT_LIMIT && !state.historyLoading && !state.attachmentsLoading
    Column(
        modifier = modifier
            // 输入栏覆盖在消息列表上方，必须使用不透明背景，避免消息从输入框和留白处透出。
            .background(ai.screenBackground)
            .onSizeChanged { onHeightChanged(it.height) }
            .animateContentSize(),
    ) {
        if (state.busy) {
            ComposerStatusRow(ai) {
                Text(
                    state.downloadProgress ?: stringResource(
                        when {
                            state.approval != null -> R.string.ai_waiting_approval
                            state.phase == AiRunPhase.Preparing -> R.string.ai_preparing
                            state.phase == AiRunPhase.Waiting -> R.string.ai_waiting_response
                            state.phase == AiRunPhase.Answering -> R.string.ai_answering
                            else -> R.string.ai_running
                        },
                    ),
                    color = ai.secondaryText,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (state.attachmentsLoading) {
            ComposerStatusRow(ai) {
                Text(
                    stringResource(R.string.ai_attachments_loading),
                    color = ai.secondaryText,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (state.attachments.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = AppDimens.ScreenPadding),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.CompactGap),
            ) {
                items(state.attachments, key = { it.id }) { attachment ->
                    Row(
                        modifier = Modifier
                            .animateItem()
                            .widthIn(max = 220.dp)
                            .clip(RoundedCornerShape(AppDimens.ControlRadius))
                            .background(ai.attachmentChipBackground)
                            .padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MaterialAttachmentThumbnail(Uri.parse(attachment.uri), attachment.name)
                        Text(
                            attachment.name,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = ai.content,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        IconButton(
                            onClick = { onRemoveAttachment(attachment.id) },
                            enabled = !state.busy && !state.attachmentsLoading,
                        ) {
                            Icon(
                                Icons.Outlined.Close,
                                stringResource(R.string.ai_remove_attachment_named, attachment.name),
                                modifier = Modifier.size(18.dp),
                                tint = ai.secondaryText,
                            )
                        }
                    }
                }
            }
        }
        if (inputSize >= AI_INPUT_LIMIT - 2000) {
            Text(
                text = stringResource(
                    if (inputSize > AI_INPUT_LIMIT) R.string.ai_input_over_limit else R.string.ai_input_count,
                    inputSize,
                    AI_INPUT_LIMIT,
                ),
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(horizontal = 20.dp),
                style = MaterialTheme.typography.bodySmall,
                color = if (inputSize > AI_INPUT_LIMIT) MaterialTheme.colorScheme.error else ai.secondaryText,
            )
        }
        OutlinedTextField(
            value = input,
            onValueChange = onDraftChange,
            enabled = !state.historyLoading,
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppDimens.ScreenPadding, end = AppDimens.ScreenPadding, top = 8.dp, bottom = 12.dp),
            placeholder = { Text(stringResource(R.string.ai_prompt)) },
            maxLines = 4,
            shape = RoundedCornerShape(24.dp),
            leadingIcon = {
                IconButton(
                    onClick = onPickAttachments,
                    modifier = Modifier.size(48.dp),
                    enabled = !state.busy && !state.attachmentsLoading && !state.historyLoading,
                ) {
                    Icon(Icons.Outlined.Add, stringResource(R.string.ai_attach))
                }
            },
            trailingIcon = {
                IconButton(
                    onClick = { if (state.busy) onStop() else onSend() },
                    modifier = Modifier.size(48.dp),
                    enabled = state.busy || canSend,
                ) {
                    if (state.busy) {
                        val stopDescription = stringResource(R.string.ai_stop)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .semantics { contentDescription = stopDescription },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Stop,
                                contentDescription = null,
                                tint = ai.stopControlContent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        Icon(
                            Icons.Outlined.ArrowUpward,
                            stringResource(R.string.ai_send),
                            tint = if (canSend) ai.sendEnabledTint else ai.sendDisabledTint,
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun ComposerStatusRow(ai: AiColors, content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.padding(horizontal = AppDimens.ScreenPadding, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp,
            color = ai.accentText,
        )
        content()
    }
}
