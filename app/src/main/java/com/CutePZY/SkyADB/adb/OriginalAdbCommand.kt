package com.CutePZY.SkyADB.adb

/**
 * 原版 ADB Shell 直调的命令行解析（纯逻辑，便于 JVM 单测）。
 *
 * 支持省略开头的 `adb`（如 `devices` 等价于 `adb devices`），
 * 也支持带 `adb` 或指向 adb 可执行文件的路径（如 `/path/to/adb install -r a.apk`）。
 */
internal object OriginalAdbCommandLine {
    /** 按空白切分参数：支持单引号、双引号以及反斜杠转义；未闭合引号保留已收集内容。 */
    fun tokenize(input: String): List<String> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var tokenStarted = false
        var quote: Char? = null
        var escaped = false
        var index = 0
        while (index < input.length) {
            val ch = input[index]
            when {
                escaped -> {
                    current.append(ch)
                    tokenStarted = true
                    escaped = false
                }
                quote == '\'' -> {
                    if (ch == '\'') quote = null else current.append(ch)
                    tokenStarted = true
                }
                quote == '"' -> {
                    when (ch) {
                        '"' -> quote = null
                        '\\' -> {
                            val next = input.getOrNull(index + 1)
                            if (next == '"' || next == '\\') {
                                current.append(next)
                                index++
                            } else {
                                current.append(ch)
                            }
                            tokenStarted = true
                        }
                        else -> {
                            current.append(ch)
                            tokenStarted = true
                        }
                    }
                }
                ch == '\\' -> {
                    escaped = true
                    tokenStarted = true
                }
                ch == '\'' || ch == '"' -> {
                    quote = ch
                    tokenStarted = true
                }
                ch.isWhitespace() -> {
                    if (tokenStarted) {
                        tokens += current.toString()
                        current.clear()
                        tokenStarted = false
                    }
                }
                else -> {
                    current.append(ch)
                    tokenStarted = true
                }
            }
            index++
        }
        if (escaped) current.append('\\')
        if (tokenStarted) tokens += current.toString()
        return tokens
    }

    /** 去掉开头代表 adb 可执行文件的 token（`adb`、`ADB` 或路径末尾为 adb），返回传给 adb 的参数。 */
    fun normalize(tokens: List<String>): List<String> {
        if (tokens.isEmpty()) return emptyList()
        return if (isAdbToken(tokens.first())) tokens.drop(1) else tokens
    }

    private fun isAdbToken(token: String): Boolean {
        if (token.equals("adb", ignoreCase = true)) return true
        val slash = token.lastIndexOfAny(charArrayOf('/', '\\'))
        val base = if (slash >= 0) token.substring(slash + 1) else token
        return base.equals("adb", ignoreCase = true)
    }
}

/** 原版 ADB Shell 直调成功后需要同步到应用连接状态的动作。 */
internal sealed interface AdbConnectionSync {
    data object None : AdbConnectionSync
    data class AdoptWifi(val host: String, val port: Int) : AdbConnectionSync
    data object DisconnectAll : AdbConnectionSync
    data object DisconnectCurrent : AdbConnectionSync
    data object TcpipDisconnected : AdbConnectionSync
}

/**
 * 根据直调命令参数、退出码与输出判定连接状态同步动作（纯逻辑）。
 *
 * 仅识别作为子命令出现的 `connect`、`disconnect`、`tcpip`；
 * `adb shell connect ...` 或带全局选项的命令不会触发同步。
 */
internal object OriginalAdbConnectionSync {
    private val connectFailurePattern = Regex(
        "(?i)(failed to connect|unable to connect|cannot connect|could not|refused|error:)",
    )
    private val connectSuccessPattern = Regex("(?i)(connected to|already connected to)")
    private val disconnectErrorPattern = Regex("(?i)(error:|no such device|failed|cannot|unable)")
    private val tcpipErrorPattern = Regex("(?i)(error:|failed|cannot|unable|not found|no devices)")

    fun plan(args: List<String>, exitCode: Int, output: String, currentEndpoint: String?): AdbConnectionSync {
        if (args.isEmpty()) return AdbConnectionSync.None
        val command = args.first().lowercase()
        val rest = args.drop(1)
        return when (command) {
            "connect" -> {
                val target = parseConnectTarget(rest)
                if (target != null && connectSucceeded(exitCode, output)) {
                    AdbConnectionSync.AdoptWifi(target.first, target.second)
                } else {
                    AdbConnectionSync.None
                }
            }
            "disconnect" -> disconnectPlan(rest, exitCode, output, currentEndpoint)
            "tcpip" -> if (tcpipSucceeded(exitCode, output)) AdbConnectionSync.TcpipDisconnected else AdbConnectionSync.None
            else -> AdbConnectionSync.None
        }
    }

    private fun connectSucceeded(exitCode: Int, output: String): Boolean {
        if (exitCode != 0) return false
        val text = output.trim()
        if (text.isEmpty()) return false
        if (connectFailurePattern.containsMatchIn(text)) return false
        return connectSuccessPattern.containsMatchIn(text)
    }

    private fun disconnectPlan(
        args: List<String>,
        exitCode: Int,
        output: String,
        currentEndpoint: String?,
    ): AdbConnectionSync {
        if (exitCode != 0) return AdbConnectionSync.None
        val text = output.trim()
        if (disconnectErrorPattern.containsMatchIn(text)) return AdbConnectionSync.None
        val targets = args.filter { !it.startsWith("-") }
        if (targets.isEmpty()) return AdbConnectionSync.DisconnectAll
        if (!text.contains("disconnected", ignoreCase = true)) return AdbConnectionSync.None
        val target = targets.first()
        if (currentEndpoint == null) return AdbConnectionSync.None
        if (currentEndpoint.equals(target, ignoreCase = true)) return AdbConnectionSync.DisconnectCurrent
        if (currentEndpoint.startsWith("$target:", ignoreCase = true)) return AdbConnectionSync.DisconnectCurrent
        val escaped = Regex.escape(currentEndpoint)
        val currentPattern = Regex("(?i)disconnected\\s+$escaped(\\s|$)")
        return if (currentPattern.containsMatchIn(text)) AdbConnectionSync.DisconnectCurrent else AdbConnectionSync.None
    }

    private fun tcpipSucceeded(exitCode: Int, output: String): Boolean {
        if (exitCode != 0) return false
        return !tcpipErrorPattern.containsMatchIn(output)
    }

    /** 解析 `connect` 的目标参数，支持 `host`（默认 5555）与 `host:port`。 */
    private fun parseConnectTarget(args: List<String>): Pair<String, Int>? {
        val value = args.firstOrNull { !it.startsWith("-") }?.trim() ?: return null
        if (value.isEmpty()) return null
        val colon = value.lastIndexOf(':')
        if (colon < 0) return value to 5555
        val host = value.substring(0, colon)
        val port = value.substring(colon + 1).toIntOrNull() ?: return null
        if (host.isEmpty() || port !in 1..65535) return null
        return host to port
    }
}
