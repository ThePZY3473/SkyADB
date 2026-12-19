package com.CutePZY.SkyADB.adb

import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.ShellCommandResult
import com.CutePZY.SkyADB.repository.AdbRepository
import java.io.File

/**
 * ADB Shell 页面使用的主机侧命令执行器。
 *
 * 应用不携带 adb 二进制与 adb server，这里把常用的 `adb ...` 主机命令
 * 解析并映射到应用现有的 kadb 会话能力上，不支持的参数/命令会明确提示。
 */
class AdbHostCommandRunner(
    private val adbRepository: AdbRepository,
    private val kadbManager: KadbManager,
) {
    suspend fun run(rawCommand: String): AdbOperationResult<String> {
        val tokens = tokenize(rawCommand.trim())
        if (tokens.isEmpty()) {
            return missingArgument("adb")
        }
        var index = 0
        if (tokens[index].equals("adb", ignoreCase = true)) index++
        // 单设备模式：忽略 -s <serial>、-d、-e 等目标选择参数
        while (index < tokens.size) {
            when (tokens[index]) {
                "-s" -> index += 2
                "-d", "-e" -> index++
                else -> break
            }
        }
        if (index >= tokens.size) return missingArgument("adb")
        val command = tokens[index].lowercase()
        val args = tokens.drop(index + 1)
        return when (command) {
            "version" -> AdbOperationResult.Success(
                "SkyADB host command runner\nAndroid Debug Bridge version 1.0.41 (kadb compatible)",
            )
            "devices" -> devices()
            "get-state" -> {
                val state = if (adbRepository.sessionKind() == AdbSessionKind.None) "" else "device"
                if (state.isEmpty()) {
                    AdbOperationResult.Failure(
                        message = appString(R.string.adb_shell_no_device),
                        suggestion = appString(R.string.adb_shell_connect_first),
                    )
                } else {
                    AdbOperationResult.Success("device")
                }
            }
            "get-serialno" -> {
                val serial = kadbManager.currentEndpoint()
                if (serial.isNullOrBlank()) {
                    AdbOperationResult.Failure(
                        message = appString(R.string.adb_shell_no_device),
                        suggestion = appString(R.string.adb_shell_connect_first),
                    )
                } else {
                    AdbOperationResult.Success(serial)
                }
            }
            "connect" -> connect(args)
            "disconnect" -> disconnect()
            "tcpip" -> tcpip(args)
            "shell" -> shell(args)
            "reboot" -> reboot(args)
            "root" -> hostService("root:")
            "unroot" -> hostService("unroot:")
            "remount" -> hostService("remount:")
            "install" -> install(args)
            "uninstall" -> uninstall(args)
            "push" -> push(args)
            "pull" -> pull(args)
            "pair" -> pair(args)
            "logcat" -> logcat(args)
            else -> unsupported(command)
        }
    }

    private fun unsupported(command: String): AdbOperationResult.Failure {
        return AdbOperationResult.Failure(
            message = appString(R.string.adb_shell_unsupported_command, command),
            suggestion = appString(R.string.adb_shell_supported_commands),
        )
    }

    private fun missingArgument(name: String): AdbOperationResult.Failure {
        return AdbOperationResult.Failure(
            message = appString(R.string.adb_shell_missing_argument, name),
            suggestion = appString(R.string.adb_shell_supported_commands),
        )
    }

    private suspend fun devices(): AdbOperationResult<String> {
        val kind = adbRepository.sessionKind()
        val endpoint = kadbManager.currentEndpoint() ?: when (kind) {
            AdbSessionKind.UsbAdb -> "usb"
            AdbSessionKind.UsbFastboot -> "fastboot"
            else -> null
        }
        val body = if (endpoint == null) "" else "$endpoint\tdevice"
        return AdbOperationResult.Success("List of devices attached\n$body")
    }

    private suspend fun connect(args: List<String>): AdbOperationResult<String> {
        val target = args.firstOrNull() ?: return missingArgument("connect <host[:port]>")
        val parsed = parseHostPort(target, 5555)
            ?: return AdbOperationResult.Failure(
                message = appString(R.string.adb_shell_invalid_address, target),
                suggestion = appString(R.string.adb_shell_connect_example),
            )
        return when (val result = adbRepository.connect(parsed.first, parsed.second)) {
            is AdbOperationResult.Success ->
                AdbOperationResult.Success(appString(R.string.adb_shell_connected, "${parsed.first}:${parsed.second}"))
            is AdbOperationResult.Failure -> result
        }
    }

    private suspend fun disconnect(): AdbOperationResult<String> {
        if (adbRepository.sessionKind() == AdbSessionKind.None) {
            return AdbOperationResult.Failure(
                message = appString(R.string.adb_shell_no_device),
                suggestion = appString(R.string.adb_shell_connect_first),
            )
        }
        adbRepository.disconnect()
        return AdbOperationResult.Success(appString(R.string.adb_shell_disconnected))
    }

    private suspend fun tcpip(args: List<String>): AdbOperationResult<String> {
        val port = args.firstOrNull()?.toIntOrNull()
        if (port == null || port !in 1..65535) {
            return AdbOperationResult.Failure(
                message = appString(R.string.adb_shell_invalid_port),
                suggestion = "adb tcpip 5555",
            )
        }
        return when (val result = adbRepository.enableTcpIp(port)) {
            is AdbOperationResult.Success ->
                AdbOperationResult.Success(appString(R.string.adb_shell_tcpip_switched, port))
            is AdbOperationResult.Failure -> result
        }
    }

    private suspend fun shell(args: List<String>): AdbOperationResult<String> {
        if (args.isEmpty()) return missingArgument("shell <command>")
        val command = args.joinToString(" ")
        return when (val result = adbRepository.runShell(command)) {
            is AdbOperationResult.Success -> {
                val data = result.data
                val output = buildString {
                    if (data.output.isNotBlank()) append(data.output.trim())
                    if (data.errorOutput.isNotBlank()) {
                        if (isNotEmpty()) appendLine()
                        append(data.errorOutput.trim())
                    }
                }
                AdbOperationResult.Success(output.ifBlank { appString(R.string.shell_command_no_output) })
            }
            is AdbOperationResult.Failure -> result
        }
    }

    private suspend fun reboot(args: List<String>): AdbOperationResult<String> {
        val mode = args.firstOrNull()?.lowercase().orEmpty()
        if (adbRepository.sessionKind() == AdbSessionKind.UsbFastboot) {
            val fastbootCommand = if (mode.isEmpty()) "reboot" else "reboot-$mode"
            return when (val result = adbRepository.runFastbootCommand(fastbootCommand)) {
                is AdbOperationResult.Success ->
                    AdbOperationResult.Success(appString(R.string.adb_shell_reboot_sent, mode.ifEmpty { "system" }))
                is AdbOperationResult.Failure -> result
            }
        }
        val allowed = setOf("", "bootloader", "recovery", "fastboot", "sideload", "sideload-auto-reboot")
        if (mode !in allowed) {
            return AdbOperationResult.Failure(
                message = appString(R.string.adb_shell_invalid_reboot_mode, mode),
                suggestion = appString(R.string.adb_shell_reboot_usage),
            )
        }
        return when (val result = kadbManager.reboot(mode)) {
            is AdbOperationResult.Success ->
                AdbOperationResult.Success(appString(R.string.adb_shell_reboot_sent, mode.ifEmpty { "system" }))
            is AdbOperationResult.Failure -> result
        }
    }

    private suspend fun hostService(service: String): AdbOperationResult<String> {
        return when (val result = kadbManager.hostService(service)) {
            is AdbOperationResult.Success -> {
                val reply = result.data.trim()
                AdbOperationResult.Success(reply.ifBlank { appString(R.string.adb_shell_command_sent) })
            }
            is AdbOperationResult.Failure -> result
        }
    }

    private suspend fun install(args: List<String>): AdbOperationResult<String> {
        val path = args.firstOrNull { !it.startsWith("-") }
            ?: return missingArgument(appString(R.string.adb_shell_usage_install))
        val file = File(path)
        if (!file.isFile) {
            return AdbOperationResult.Failure(
                message = appString(R.string.adb_shell_local_file_not_found, path),
                suggestion = appString(R.string.adb_shell_local_path_hint),
            )
        }
        return when (val result = adbRepository.install(file)) {
            is AdbOperationResult.Success -> AdbOperationResult.Success(appString(R.string.adb_shell_installed))
            is AdbOperationResult.Failure -> result
        }
    }

    private suspend fun uninstall(args: List<String>): AdbOperationResult<String> {
        val packageName = args.firstOrNull { !it.startsWith("-") }
            ?: return missingArgument(appString(R.string.adb_shell_usage_uninstall))
        return when (val result = adbRepository.uninstall(packageName)) {
            is AdbOperationResult.Success -> AdbOperationResult.Success(appString(R.string.adb_shell_uninstalled))
            is AdbOperationResult.Failure -> result
        }
    }

    private suspend fun push(args: List<String>): AdbOperationResult<String> {
        if (args.size < 2) return missingArgument(appString(R.string.adb_shell_usage_push))
        val file = File(args[0])
        if (!file.exists()) {
            return AdbOperationResult.Failure(
                message = appString(R.string.adb_shell_local_file_not_found, args[0]),
                suggestion = appString(R.string.adb_shell_local_path_hint),
            )
        }
        return when (val result = adbRepository.push(file, args[1])) {
            is AdbOperationResult.Success ->
                AdbOperationResult.Success(appString(R.string.adb_shell_pushed, args[1]))
            is AdbOperationResult.Failure -> result
        }
    }

    private suspend fun pull(args: List<String>): AdbOperationResult<String> {
        if (args.size < 2) return missingArgument(appString(R.string.adb_shell_usage_pull))
        val remotePath = args[0]
        var local = File(args[1])
        if (local.isDirectory) {
            local = File(local, remotePath.substringAfterLast('/').ifBlank { "pulled" })
        }
        return when (val result = adbRepository.pull(remotePath, local)) {
            is AdbOperationResult.Success ->
                AdbOperationResult.Success(appString(R.string.adb_shell_pulled, local.absolutePath))
            is AdbOperationResult.Failure -> result
        }
    }

    private suspend fun pair(args: List<String>): AdbOperationResult<String> {
        if (args.size < 2) return missingArgument(appString(R.string.adb_shell_usage_pair))
        val parsed = parseHostPort(args[0], 0)
            ?: return AdbOperationResult.Failure(
                message = appString(R.string.adb_shell_invalid_address, args[0]),
                suggestion = appString(R.string.adb_shell_pair_usage),
            )
        return when (val result = adbRepository.pair(parsed.first, parsed.second, args[1])) {
            is AdbOperationResult.Success -> AdbOperationResult.Success(appString(R.string.adb_shell_paired))
            is AdbOperationResult.Failure -> result
        }
    }

    private suspend fun logcat(args: List<String>): AdbOperationResult<String> {
        // 避免不带 -d 时命令永久阻塞：没有结束类参数就默认加 -d。
        val terminating = args.any { it == "-d" || it == "-c" || it == "-g" || it == "-t" || it.startsWith("-t") }
        val finalArgs = if (terminating) args else listOf("-d") + args
        return shell(listOf("logcat") + finalArgs)
    }

    /** 解析 `host` 或 `host:port`；未提供端口时使用 [defaultPort]。 */
    private fun parseHostPort(value: String, defaultPort: Int): Pair<String, Int>? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        val colon = trimmed.lastIndexOf(':')
        if (colon < 0) {
            return if (defaultPort in 1..65535) trimmed to defaultPort else null
        }
        val host = trimmed.substring(0, colon)
        val port = trimmed.substring(colon + 1).toIntOrNull() ?: return null
        if (host.isEmpty() || port !in 1..65535) return null
        return host to port
    }

    /** 按空白切分，支持单引号与双引号包裹的参数。 */
    private fun tokenize(input: String): List<String> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var quote: Char? = null
        for (ch in input) {
            when {
                quote != null -> if (ch == quote) quote = null else current.append(ch)
                ch == '\'' || ch == '"' -> quote = ch
                ch.isWhitespace() -> if (current.isNotEmpty()) {
                    tokens += current.toString()
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) tokens += current.toString()
        return tokens
    }
}
