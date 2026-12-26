package com.CutePZY.SkyADB.ai

/** 将底层会话/连接错误转换为可读提示，避免直接暴露内部异常文本。 */
internal object AgentErrors {
    const val SessionChanged = "ADB session changed"

    fun humanize(message: String, sessionChangedText: String): String =
        if (message.contains(SessionChanged)) sessionChangedText else message
}
