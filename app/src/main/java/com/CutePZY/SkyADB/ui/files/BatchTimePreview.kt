package com.CutePZY.SkyADB.ui.files

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * 时间表达式弹窗的实时预览。
 *
 * 打开期间按整秒刷新；表达式包含毫秒字段（S/SS/SSS）时改为约 50ms 刷新。
 * 弹窗关闭或 [pattern] 变化时协程自动取消/重启，非法表达式返回空字符串。
 */
@Composable
fun rememberTimePatternPreview(pattern: String): String {
    val hasMillis = remember(pattern) { BatchRenameRules.timePatternHasMillis(pattern) }
    var preview by remember(pattern) {
        mutableStateOf(BatchRenameRules.formatTimePattern(pattern, System.currentTimeMillis()))
    }
    LaunchedEffect(pattern, hasMillis) {
        if (!BatchRenameRules.validateTimePattern(pattern)) {
            preview = ""
            return@LaunchedEffect
        }
        while (true) {
            val now = System.currentTimeMillis()
            preview = BatchRenameRules.formatTimePattern(pattern, now)
            val waitMillis = if (hasMillis) 50L else (1000L - now % 1000L).coerceAtLeast(1L)
            delay(waitMillis)
        }
    }
    return preview
}
