package com.CutePZY.SkyADB.ui.miuix.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ai.AiMessage
import com.CutePZY.SkyADB.ai.AiToolStatus
import com.CutePZY.SkyADB.ui.theme.AppDimens
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Miuix 版工作过程：运行中或存在异常时默认展开，展开状态按首条消息 id 记忆。 */
@Composable
internal fun WorkProcess(messages: List<AiMessage>) {
    val running = messages.any { it.toolStatus == AiToolStatus.Running }
    val hasIssue = messages.any {
        it.toolStatus == AiToolStatus.Failed ||
            it.toolStatus == AiToolStatus.Interrupted ||
            it.toolStatus == AiToolStatus.Declined
    }
    val ai = rememberMiuixAiColors()
    var manualExpanded by rememberSaveable(messages.first().id) { mutableStateOf<Boolean?>(null) }
    val expanded = manualExpanded ?: (running || hasIssue)
    val containerShape = RoundedCornerShape(AppDimens.ControlRadius)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(ai.toolCardBackground)
            .border(1.dp, ai.toolCardBorder, containerShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { manualExpanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                if (running) {
                    CircularProgressIndicator(size = 16.dp, strokeWidth = 2.dp)
                } else {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(
                                if (hasIssue) MiuixTheme.colorScheme.error else ai.secondaryText,
                                CircleShape,
                            ),
                    )
                }
            }
            Text(
                stringResource(R.string.ai_work_process),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MiuixTheme.textStyles.body2,
                color = ai.content,
            )
            Text(
                stringResource(R.string.ai_work_steps, messages.size),
                style = MiuixTheme.textStyles.footnote1,
                color = ai.secondaryText,
            )
            Icon(
                MiuixIcons.ChevronBackward,
                stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
                modifier = Modifier.size(18.dp).rotate(if (expanded) 90f else 270f),
                tint = ai.secondaryText,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                messages.forEach { message ->
                    key(message.id) { MiuixToolStep(message) }
                }
            }
        }
    }
}

@Composable
private fun MiuixToolStep(message: AiMessage) {
    var expanded by rememberSaveable(message.id) { mutableStateOf(false) }
    val toolLabel = miuixToolLabel(message.text.substringBefore('\n'))
    val ai = rememberMiuixAiColors()
    val cardShape = RoundedCornerShape(AppDimens.ControlRadius)
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(ai.thumbnailBackground)
                .border(1.dp, ai.toolCardBorder, cardShape)
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                toolLabel,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MiuixTheme.textStyles.body2,
                color = ai.content,
            )
            message.toolStatus?.let { status ->
                Text(
                    stringResource(
                        when (status) {
                            AiToolStatus.Running -> R.string.ai_running
                            AiToolStatus.Finished -> R.string.ai_tool_finished
                            AiToolStatus.Failed -> R.string.ai_tool_failed
                            AiToolStatus.Interrupted -> R.string.ai_operation_interrupted
                            AiToolStatus.Declined -> R.string.ai_tool_declined
                        },
                    ),
                    maxLines = 1,
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (status == AiToolStatus.Failed || status == AiToolStatus.Interrupted) {
                        MiuixTheme.colorScheme.error
                    } else {
                        ai.secondaryText
                    },
                )
            }
            Icon(
                MiuixIcons.ChevronBackward,
                stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
                modifier = Modifier.size(18.dp).rotate(if (expanded) 90f else 270f),
                tint = ai.secondaryText,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                message.text.substringAfter('\n', ""),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                color = ai.secondaryText,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
    }
}

@Composable
private fun miuixToolLabel(toolName: String): String {
    val labelRes = when (toolName) {
        "download_file" -> R.string.ai_tool_download
        "pull_device_file" -> R.string.ai_tool_pull
        "export_device_apk" -> R.string.ai_tool_export_apk
        "list_authorized_files" -> R.string.ai_tool_local_list
        "read_authorized_file" -> R.string.ai_tool_local_read
        "write_authorized_file" -> R.string.ai_tool_local_write
        "open_local_app" -> R.string.ai_tool_open_app
        "usb_devices" -> R.string.ai_tool_usb_devices
        "usb_connect" -> R.string.ai_tool_usb_connect
        "fastboot_command" -> R.string.ai_tool_fastboot_command
        "fastboot_image" -> R.string.ai_tool_fastboot_image
        "fastboot_pull" -> R.string.ai_tool_fastboot_pull
        "fastboot_archive" -> R.string.ai_tool_fastboot_archive
        "agent_environments" -> R.string.ai_agent_environments
        "agent_discover" -> R.string.ai_agent_discover
        "agent_connect" -> R.string.ai_agent_connect
        "agent_disconnect" -> R.string.ai_agent_disconnect
        "agent_shell" -> R.string.ai_agent_shell
        "agent_screen" -> R.string.ai_agent_screen
        "agent_transfer" -> R.string.ai_agent_transfer
        "get_device_info" -> R.string.ai_tool_device
        "list_remote_files" -> R.string.ai_tool_files
        "run_device_shell" -> R.string.ai_tool_shell
        "upload_selected_file" -> R.string.ai_tool_upload
        "read_selected_file" -> R.string.ai_tool_read
        "list_selected_archive" -> R.string.ai_tool_archive_list
        "read_selected_archive_text" -> R.string.ai_tool_archive_read
        "list_local_files" -> R.string.ai_tool_local_list
        "read_local_file" -> R.string.ai_tool_local_read
        "upload_local_file" -> R.string.ai_tool_local_upload
        else -> null
    }
    return labelRes?.let { stringResource(it) } ?: toolName
}
