package com.CutePZY.SkyADB.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.content.FileProvider
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.BuildConfig
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.data.AdbImplementation
import com.CutePZY.SkyADB.data.AdbRuntime
import com.CutePZY.SkyADB.data.AdbServerPortMax
import com.CutePZY.SkyADB.data.AdbServerPortMin
import com.CutePZY.SkyADB.data.AppSettingsStore
import com.CutePZY.SkyADB.data.DefaultAdbServerPort
import com.CutePZY.SkyADB.adb.AdbServerManager
import com.CutePZY.SkyADB.model.AdbOperationResult
import android.os.Build
import com.CutePZY.SkyADB.data.RecentDeviceStore
import com.CutePZY.SkyADB.data.ThemeMode
import com.CutePZY.SkyADB.data.UiStyle
import com.CutePZY.SkyADB.discovery.NetworkInfoProvider
import com.CutePZY.SkyADB.discovery.ScanRangeParser
import com.CutePZY.SkyADB.download.DownloadResult
import com.CutePZY.SkyADB.net.GitHubMirror
import com.CutePZY.SkyADB.i18n.AppLanguage
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.scrcpy.MirrorQualityPreset
import com.CutePZY.SkyADB.validation.NetworkInputValidator
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class SettingsUiState(
    val defaultPort: String = "5555",
    val connectionTimeoutSeconds: String = "10",
    val commandTimeoutSeconds: String = "30",
    val scanRanges: String = "",
    val themeMode: ThemeMode = ThemeMode.System,
    val uiStyle: UiStyle = UiStyle.Material3,
    val mirrorQualityPreset: MirrorQualityPreset = MirrorQualityPreset.Balanced,
    val mirrorCustomResolution: String = "1920x1080",
    val mirrorCustomFps: String = "30",
    val mirrorCustomBitrateMbps: String = "4",
    val cameraResolution: String = "1280x720",
    val cameraFps: String = "30",
    val cameraBitrateMbps: String = "4",
    val statusRefreshIntervalMs: String = "5000",
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val updateStatus: UpdateCheckStatus = UpdateCheckStatus.Idle,
    val updateDownload: UpdateDownloadStatus = UpdateDownloadStatus.Idle,
    val defaultPortError: String? = null,
    val connectionTimeoutError: String? = null,
    val commandTimeoutError: String? = null,
    val scanRangesError: String? = null,
    val mirrorCustomResolutionError: String? = null,
    val mirrorCustomFpsError: String? = null,
    val mirrorCustomBitrateError: String? = null,
    val cameraResolutionError: String? = null,
    val cameraFpsError: String? = null,
    val cameraBitrateError: String? = null,
    val statusRefreshIntervalError: String? = null,
    val adbImplementation: AdbImplementation = AdbImplementation.Kadb,
    val adbServerPort: String = DefaultAdbServerPort.toString(),
    val adbServerPortError: String? = null,
    val githubMirror: String = "",
    val githubMirrorError: String? = null,
    val mirrorWebTemplate: String = GitHubMirror.DefaultWebTemplate,
    val mirrorApiTemplate: String = GitHubMirror.DefaultApiTemplate,
    val mirrorWebTemplateError: String? = null,
    val mirrorApiTemplateError: String? = null,
)

class SettingsViewModel(
    private val settingsStore: AppSettingsStore = AppServices.settingsStore,
    private val recentDeviceStore: RecentDeviceStore = AppServices.recentDeviceStore,
    private val networkInfoProvider: NetworkInfoProvider = AppServices.networkInfoProvider,
) : ViewModel() {
    private val state = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = state.asStateFlow()
    private var defaultScanRangeSaved = false
    private var adbServerPortJob: Job? = null
    private var adbImplementationJob: Job? = null
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    init {
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                val scanRanges = settings.scanRanges.ifBlank { currentDefaultScanRange() }
                state.value = state.value.copy(
                    defaultPort = settings.defaultPort.toString(),
                    connectionTimeoutSeconds = settings.connectionTimeoutSeconds.toString(),
                    commandTimeoutSeconds = settings.commandTimeoutSeconds.toString(),
                    scanRanges = scanRanges,
                    themeMode = settings.themeMode,
                    uiStyle = settings.uiStyle,
                    mirrorQualityPreset = settings.mirrorQualityPreset,
                    mirrorCustomResolution = settings.mirrorCustomResolution,
                    mirrorCustomFps = settings.mirrorCustomFps.toString(),
                    mirrorCustomBitrateMbps = settings.mirrorCustomBitrateMbps.toString(),
                    cameraResolution = settings.cameraResolution,
                    cameraFps = settings.cameraFps.toString(),
                    cameraBitrateMbps = settings.cameraBitrateMbps.toString(),
                    statusRefreshIntervalMs = settings.statusRefreshIntervalMs.toString(),
                    adbImplementation = settings.adbImplementation,
                    adbServerPort = settings.adbServerPort.toString(),
                    githubMirror = settings.githubMirror,
                    mirrorWebTemplate = settings.mirrorWebTemplate,
                    mirrorApiTemplate = settings.mirrorApiTemplate,
                    githubMirrorError = null,
                    mirrorWebTemplateError = null,
                    mirrorApiTemplateError = null,
                    defaultPortError = null,
                    connectionTimeoutError = null,
                    commandTimeoutError = null,
                    scanRangesError = null,
                )
                if (!defaultScanRangeSaved && settings.scanRanges.isBlank() && scanRanges.isNotBlank()) {
                    defaultScanRangeSaved = true
                    settingsStore.updateScanRanges(scanRanges)
                }
            }
        }
    }

    fun onDefaultPortChanged(value: String) {
        val filtered = value.filter { it.isDigit() }.take(5)
        val error = NetworkInputValidator.portError(filtered)?.resolve(AppServices.context)
        state.value = state.value.copy(defaultPort = filtered, defaultPortError = error)
        val port = filtered.toIntOrNull()
        if (port != null && error == null) {
            viewModelScope.launch {
                settingsStore.updateDefaultPort(port)
            }
        }
    }

    fun onConnectionTimeoutChanged(value: String) {
        updateTimeout(
            value = value,
            onState = { text, error ->
                state.value = state.value.copy(
                    connectionTimeoutSeconds = text,
                    connectionTimeoutError = error,
                )
            },
            onSave = settingsStore::updateConnectionTimeoutSeconds,
        )
    }

    fun onCommandTimeoutChanged(value: String) {
        updateTimeout(
            value = value,
            onState = { text, error ->
                state.value = state.value.copy(
                    commandTimeoutSeconds = text,
                    commandTimeoutError = error,
                )
            },
            onSave = settingsStore::updateCommandTimeoutSeconds,
        )
    }

    fun onScanRangesChanged(value: String) {
        val normalized = value
            .lineSequence()
            .joinToString("\n") { line -> line.trim().take(32) }
        val error = ScanRangeParser.validationError(normalized)?.resolve(AppServices.context)
        state.value = state.value.copy(scanRanges = normalized, scanRangesError = error)
        if (error == null) {
            viewModelScope.launch {
                settingsStore.updateScanRanges(normalized)
            }
        }
    }

    fun onThemeModeSelected(themeMode: ThemeMode) {
        state.value = state.value.copy(themeMode = themeMode)
        viewModelScope.launch {
            settingsStore.updateThemeMode(themeMode)
        }
    }

    fun onUiStyleSelected(uiStyle: UiStyle) {
        state.value = state.value.copy(uiStyle = uiStyle)
        viewModelScope.launch {
            settingsStore.updateUiStyle(uiStyle)
        }
    }

    /**
     * 切换 ADB/Fastboot 实现。旧模式的连接与外部 adb server 会先被清理；
     * 切到原版模式后自动启动 adb server，切换完成后由用户重新连接设备。
     */
    fun onAdbImplementationChanged(implementation: AdbImplementation) {
        if (state.value.adbImplementation == implementation) return
        state.value = state.value.copy(adbImplementation = implementation)
        adbImplementationJob?.cancel()
        adbImplementationJob = viewModelScope.launch {
            val port = AdbRuntime.serverPort
            withContext(Dispatchers.IO) {
                // 旧模式上的镜像、摄像头会话先停止，再断开连接。
                runCatching { AppServices.scrcpyRepository.requestStop() }
                runCatching { AppServices.cameraRepository.stopAll() }
                runCatching { AppServices.adbRepository.disconnect() }
                if (implementation == AdbImplementation.Kadb) {
                    runCatching { AdbServerManager.kill(AppServices.context, port) }
                }
            }
            settingsStore.updateAdbImplementation(implementation)
            if (implementation == AdbImplementation.OriginalAdb) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                runCatching { AdbServerManager.start(AppServices.context, port) }
            }
        }
    }

    /** adb server 端口：输入过程只校验，防抖后保存；原版模式下保存后自动重启 server。 */
    fun onAdbServerPortChanged(value: String) {
        val filtered = value.filter { it.isDigit() }.take(5)
        val port = filtered.toIntOrNull()
        val error = when {
            filtered.isBlank() -> appString(R.string.settings_adb_server_port_required)
            port == null || port !in AdbServerPortMin..AdbServerPortMax ->
                appString(R.string.settings_adb_server_port_range, AdbServerPortMin, AdbServerPortMax)
            else -> null
        }
        state.value = state.value.copy(adbServerPort = filtered, adbServerPortError = error)
        adbServerPortJob?.cancel()
        if (port == null || error != null) return
        adbServerPortJob = viewModelScope.launch {
            delay(700)
            val previousPort = AdbRuntime.serverPort
            if (previousPort == port) return@launch
            if (AdbRuntime.state.value.implementation == AdbImplementation.OriginalAdb) {
                // 修改端口后自动重启 server；所有连接需要重新建立。
                val result = withContext(Dispatchers.IO) {
                    runCatching { AppServices.adbRepository.disconnect() }
                    AdbServerManager.restartOnPortChange(AppServices.context, port, previousPort)
                }
                settingsStore.updateAdbServerPort(port)
                if (result is AdbOperationResult.Failure) {
                    state.value = state.value.copy(adbServerPortError = result.message)
                }
            } else {
                settingsStore.updateAdbServerPort(port)
            }
        }
    }

    fun onMirrorQualityPresetSelected(preset: MirrorQualityPreset) {
        state.value = state.value.copy(mirrorQualityPreset = preset)
        viewModelScope.launch {
            settingsStore.updateMirrorQualityPreset(preset)
        }
    }

    fun onMirrorCustomResolutionChanged(value: String) {
        updateResolution(
            value = value,
            onState = { text, error ->
                state.value = state.value.copy(
                    mirrorCustomResolution = text,
                    mirrorCustomResolutionError = error,
                )
            },
            onSave = settingsStore::updateMirrorCustomResolution,
        )
    }

    fun onMirrorCustomFpsChanged(value: String) {
        updateFps(
            value = value,
            onState = { text, error ->
                state.value = state.value.copy(
                    mirrorCustomFps = text,
                    mirrorCustomFpsError = error,
                )
            },
            onSave = settingsStore::updateMirrorCustomFps,
        )
    }

    fun onMirrorCustomBitrateMbpsChanged(value: String) {
        updateBitrate(
            value = value,
            onState = { text, error ->
                state.value = state.value.copy(
                    mirrorCustomBitrateMbps = text,
                    mirrorCustomBitrateError = error,
                )
            },
            onSave = settingsStore::updateMirrorCustomBitrateMbps,
        )
    }

    fun onCameraResolutionChanged(value: String) {
        updateResolution(
            value = value,
            onState = { text, error ->
                state.value = state.value.copy(
                    cameraResolution = text,
                    cameraResolutionError = error,
                )
            },
            onSave = settingsStore::updateCameraResolution,
        )
    }

    fun onCameraFpsChanged(value: String) {
        updateFps(
            value = value,
            onState = { text, error ->
                state.value = state.value.copy(
                    cameraFps = text,
                    cameraFpsError = error,
                )
            },
            onSave = settingsStore::updateCameraFps,
        )
    }

    fun onCameraBitrateMbpsChanged(value: String) {
        updateBitrate(
            value = value,
            onState = { text, error ->
                state.value = state.value.copy(
                    cameraBitrateMbps = text,
                    cameraBitrateError = error,
                )
            },
            onSave = settingsStore::updateCameraBitrateMbps,
        )
    }

    fun onStatusRefreshIntervalChanged(value: String) {
        val filtered = value.filter { it.isDigit() }.take(5)
        val intervalMs = filtered.toIntOrNull()
        val error = when {
            filtered.isBlank() -> appString(R.string.settings_status_refresh_required)
            intervalMs == null ||
                intervalMs !in StatusRefreshIntervalMinMs..StatusRefreshIntervalMaxMs -> {
                appString(R.string.settings_status_refresh_range)
            }
            else -> null
        }
        state.value = state.value.copy(
            statusRefreshIntervalMs = filtered,
            statusRefreshIntervalError = error,
        )
        if (intervalMs != null && error == null) {
            viewModelScope.launch {
                settingsStore.updateStatusRefreshIntervalMs(intervalMs)
            }
        }
    }

    fun onLanguageSelected(language: AppLanguage) {
        AppLanguage.apply(language)
    }

    fun onGithubMirrorChanged(value: String) {
        val trimmed = value.trim()
        val error = when {
            trimmed.isEmpty() -> null
            trimmed.contains("://") -> appString(R.string.settings_mirror_error_scheme)
            trimmed.trimEnd('/').any { it.isWhitespace() || it == '/' } ->
                appString(R.string.settings_mirror_error_invalid)
            else -> null
        }
        state.value = state.value.copy(githubMirror = value, githubMirrorError = error)
        if (error == null) {
            viewModelScope.launch {
                settingsStore.updateGithubMirror(trimmed.trimEnd('/'))
            }
        }
    }

    private fun templateError(value: String): String? {
        val trimmed = value.trim()
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
            return appString(R.string.settings_mirror_template_error)
        }
        if (!trimmed.contains("{mirror}") || !trimmed.contains("{path}")) {
            return appString(R.string.settings_mirror_template_error)
        }
        return null
    }

    fun onMirrorWebTemplateChanged(value: String) {
        val error = templateError(value)
        state.value = state.value.copy(mirrorWebTemplate = value, mirrorWebTemplateError = error)
        if (error == null) {
            viewModelScope.launch { settingsStore.updateMirrorWebTemplate(value.trim()) }
        }
    }

    fun onMirrorApiTemplateChanged(value: String) {
        val error = templateError(value)
        state.value = state.value.copy(mirrorApiTemplate = value, mirrorApiTemplateError = error)
        if (error == null) {
            viewModelScope.launch { settingsStore.updateMirrorApiTemplate(value.trim()) }
        }
    }

    fun resetMirrorTemplates() {
        state.value = state.value.copy(
            mirrorWebTemplate = GitHubMirror.DefaultWebTemplate,
            mirrorApiTemplate = GitHubMirror.DefaultApiTemplate,
            mirrorWebTemplateError = null,
            mirrorApiTemplateError = null,
        )
        viewModelScope.launch {
            settingsStore.updateMirrorWebTemplate(GitHubMirror.DefaultWebTemplate)
            settingsStore.updateMirrorApiTemplate(GitHubMirror.DefaultApiTemplate)
        }
    }

    fun onClearRecentDevicesClicked() {
        viewModelScope.launch {
            recentDeviceStore.clear()
        }
    }

    /** 检查 GitHub Releases 是否有新版本。 */
    fun checkForUpdates() {
        state.value = state.value.copy(updateStatus = UpdateCheckStatus.Checking, updateDownload = UpdateDownloadStatus.Idle)
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                runCatching {
                    val settings = settingsStore.settings.first()
                    val checkUrl = GitHubMirror.rewrite(
                        UpdateCheckUrl,
                        settings.githubMirror,
                        settings.mirrorWebTemplate,
                        settings.mirrorApiTemplate,
                    )
                    val request = Request.Builder()
                        .url(checkUrl)
                        .header("Accept", "application/vnd.github+json")
                        .get()
                        .build()
                    httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        val body = response.body.string().orEmpty()
                        val latest = JSONObject(body).optString("tag_name").trim()
                            .removePrefix("v")
                        if (latest.isEmpty()) error("tag_name missing")
                        when {
                            latest == BuildConfig.VERSION_NAME -> UpdateCheckStatus.Latest
                            isNewerVersion(latest, BuildConfig.VERSION_NAME) -> {
                                UpdateCheckStatus.UpdateAvailable(latest)
                            }
                            else -> UpdateCheckStatus.Latest
                        }
                    }
                }.getOrElse { UpdateCheckStatus.Failed }
            }
            state.value = state.value.copy(updateStatus = status)
        }
    }

    /** 下载最新版 APK 到应用缓存目录，下载完成后可触发安装。 */
    fun downloadUpdate() {
        val latestVersion = (state.value.updateStatus as? UpdateCheckStatus.UpdateAvailable)?.latestVersion
            ?: return
        if (state.value.updateDownload is UpdateDownloadStatus.Downloading) return
        state.value = state.value.copy(updateDownload = UpdateDownloadStatus.Downloading(0f))
        viewModelScope.launch {
            var preferredAssetName: String? = null
            val apkUrl = withContext(Dispatchers.IO) {
                val settings = settingsStore.settings.first()
                val checkUrl = GitHubMirror.rewrite(
                    UpdateCheckUrl,
                    settings.githubMirror,
                    settings.mirrorWebTemplate,
                    settings.mirrorApiTemplate,
                )
                val fallbackUrl = GitHubMirror.rewrite(
                    fallbackApkUrl(latestVersion),
                    settings.githubMirror,
                    settings.mirrorWebTemplate,
                    settings.mirrorApiTemplate,
                )
                runCatching {
                    val request = Request.Builder()
                        .url(checkUrl)
                        .header("Accept", "application/vnd.github+json")
                        .get()
                        .build()
                    httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        val json = JSONObject(response.body.string().orEmpty())
                        val assets = json.optJSONArray("assets")
                        val apkAssets = (0 until (assets?.length() ?: 0)).asSequence()
                            .map { assets!!.getJSONObject(it) }
                            .mapNotNull { obj ->
                                val name = obj.optString("name")
                                val url = obj.optString("browser_download_url")
                                if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) (name to url) else null
                            }
                            .toList()
                        val selected = selectUpdateAsset(latestVersion, apkAssets, Build.SUPPORTED_ABIS.toList())
                        val rawUrl = selected?.second ?: fallbackApkUrl(latestVersion)
                        selected?.first?.let { preferredAssetName = it }
                        GitHubMirror.rewrite(
                            rawUrl,
                            settings.githubMirror,
                            settings.mirrorWebTemplate,
                            settings.mirrorApiTemplate,
                        )
                    }
                }.getOrElse { fallbackUrl }
            }
            val result = AppServices.downloadManager.download(
                url = apkUrl,
                preferredFileName = preferredAssetName ?: defaultUpdateAssetName(latestVersion),
                onProgress = { task ->
                    state.value = state.value.copy(
                        updateDownload = UpdateDownloadStatus.Downloading(task.progress.coerceIn(0f, 1f)),
                    )
                },
            )
            state.value = when (result) {
                is DownloadResult.Success -> state.value.copy(
                    updateDownload = UpdateDownloadStatus.Downloaded(result.localPath),
                )
                is DownloadResult.Failure -> state.value.copy(
                    updateDownload = UpdateDownloadStatus.Failed,
                )
                DownloadResult.Canceled -> state.value.copy(
                    updateDownload = UpdateDownloadStatus.Idle,
                )
            }
        }
    }

    /** 触发系统安装器安装已下载的更新 APK。 */
    fun installDownloadedUpdate() {
        val localPath = (state.value.updateDownload as? UpdateDownloadStatus.Downloaded)?.localPath
            ?: return
        val file = File(localPath)
        if (!file.isFile) {
            state.value = state.value.copy(updateDownload = UpdateDownloadStatus.Failed)
            return
        }
        val context = AppServices.context
        // 未授予"安装未知来源应用"权限时，引导用户去系统设置开启后再点击安装
        if (!context.packageManager.canRequestPackageInstalls()) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        }
    }

    /** 兜底构造 GitHub Releases 的 APK 下载地址（优先通用包）。 */
    private fun fallbackApkUrl(version: String): String =
        "https://github.com/ThePZY3473/SkyADB/releases/download/v$version/${defaultUpdateAssetName(version)}"

    /**
     * 简单版本号比较：按 '.' 分段比较数字，candidate > current 返回 true。
     * 兼容预发布后缀（如 0.2.2-1）：主版本按数字比较，主版本相同时带后缀的视为更旧。
     */
    private fun isNewerVersion(candidate: String, current: String): Boolean {
        val (cMain, cSuffix) = splitVersion(candidate)
        val (bMain, bSuffix) = splitVersion(current)
        val maxLen = maxOf(cMain.size, bMain.size)
        for (i in 0 until maxLen) {
            val av = cMain.getOrElse(i) { 0 }
            val bv = bMain.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return cSuffix.isEmpty() && bSuffix.isNotEmpty()
    }

    /** 把 "0.2.2-1" 拆成主版本数字段 [0,2,2] 与后缀 "-1"。 */
    private fun splitVersion(version: String): Pair<List<Int>, String> {
        val dashIndex = version.indexOf('-')
        val main = if (dashIndex >= 0) version.substring(0, dashIndex) else version
        val suffix = if (dashIndex >= 0) version.substring(dashIndex) else ""
        return main.split('.').mapNotNull { it.toIntOrNull() } to suffix
    }

    private fun updateTimeout(
        value: String,
        onState: (String, String?) -> Unit,
        onSave: suspend (Int) -> Unit,
    ) {
        val filtered = value.filter { it.isDigit() }.take(3)
        val seconds = filtered.toIntOrNull()
        val error = when {
            filtered.isBlank() -> appString(R.string.settings_timeout_required)
            seconds == null || seconds !in 1..300 -> appString(R.string.settings_timeout_range)
            else -> null
        }
        onState(filtered, error)
        if (seconds != null && error == null) {
            viewModelScope.launch {
                onSave(seconds)
            }
        }
    }

    /** 分辨率输入：允许 1920x1080 形式，校验通过后保存。 */
    private fun updateResolution(
        value: String,
        onState: (String, String?) -> Unit,
        onSave: suspend (String) -> Unit,
    ) {
        val trimmed = value.trim().filter { it.isLetterOrDigit() || it == 'x' || it == 'X' || it == '×' }
        val error = if (com.CutePZY.SkyADB.scrcpy.parseResolutionSize(trimmed, 0) > 0) {
            null
        } else {
            appString(R.string.settings_resolution_invalid)
        }
        onState(trimmed, error)
        if (error == null && trimmed.isNotBlank()) {
            viewModelScope.launch {
                onSave(trimmed)
            }
        }
    }

    /** 帧率输入：1..120。 */
    private fun updateFps(
        value: String,
        onState: (String, String?) -> Unit,
        onSave: suspend (Int) -> Unit,
    ) {
        val filtered = value.filter { it.isDigit() }.take(3)
        val fps = filtered.toIntOrNull()
        val error = when {
            filtered.isBlank() -> appString(R.string.settings_fps_range)
            fps == null || fps !in 1..120 -> appString(R.string.settings_fps_range)
            else -> null
        }
        onState(filtered, error)
        if (fps != null && error == null) {
            viewModelScope.launch {
                onSave(fps)
            }
        }
    }

    /** 码率输入（Mbps）：1..100。 */
    private fun updateBitrate(
        value: String,
        onState: (String, String?) -> Unit,
        onSave: suspend (Int) -> Unit,
    ) {
        val filtered = value.filter { it.isDigit() }.take(3)
        val mbps = filtered.toIntOrNull()
        val error = when {
            filtered.isBlank() -> appString(R.string.settings_bitrate_range)
            mbps == null || mbps !in 1..100 -> appString(R.string.settings_bitrate_range)
            else -> null
        }
        onState(filtered, error)
        if (mbps != null && error == null) {
            viewModelScope.launch {
                onSave(mbps)
            }
        }
    }

    private fun currentDefaultScanRange(): String {
        return networkInfoProvider.currentLocalNetworks()
            .firstOrNull()
            ?.subnetLabel
            .orEmpty()
    }
}

/** 系统状态刷新间隔范围（毫秒）。 */
const val StatusRefreshIntervalMinMs = 500
const val StatusRefreshIntervalMaxMs = 10_000

/** 版本更新检查状态。 */
sealed interface UpdateCheckStatus {
    data object Idle : UpdateCheckStatus
    data object Checking : UpdateCheckStatus
    data object Latest : UpdateCheckStatus
    data class UpdateAvailable(val latestVersion: String) : UpdateCheckStatus
    data object Failed : UpdateCheckStatus
}

/** 更新 APK 下载状态。 */
sealed interface UpdateDownloadStatus {
    data object Idle : UpdateDownloadStatus
    data class Downloading(val progress: Float) : UpdateDownloadStatus
    data class Downloaded(val localPath: String) : UpdateDownloadStatus
    data object Failed : UpdateDownloadStatus
}

/**
 * 按 Build.SUPPORTED_ABIS 顺序从 Release assets 中挑选匹配的 ABI 包；
 * 没有匹配的 ABI 包时回退通用包；再没有则返回任意 APK。
 *
 * 命名约定：SkyADB-<版本>-<渠道>[-<abi>].apk，测试版渠道为 beta。
 */
internal fun selectUpdateAsset(
    latestVersion: String,
    assets: List<Pair<String, String>>,
    supportedAbis: List<String>,
): Pair<String, String>? {
    val betaBase = latestVersion.removeSuffix("-beta")
    val isBetaVersion = latestVersion != betaBase
    val prefixes = if (isBetaVersion) {
        listOf("SkyADB-$betaBase-beta")
    } else {
        listOf("SkyADB-$latestVersion-release")
    }
    val apks = assets.filter { it.first.endsWith(".apk", ignoreCase = true) && it.second.isNotBlank() }
    for (abi in supportedAbis) {
        val match = apks.firstOrNull { (name, _) ->
            prefixes.any { prefix -> name.equals("$prefix-$abi.apk", ignoreCase = true) }
        }
        if (match != null) return match
    }
    val universal = apks.firstOrNull { (name, _) ->
        prefixes.any { prefix -> name.equals("$prefix.apk", ignoreCase = true) }
    }
    if (universal != null) return universal
    // 兼容旧发布命名：SkyADB-<版本>-release.apk
    return apks.firstOrNull { (name, _) -> name.equals("SkyADB-$latestVersion-release.apk", ignoreCase = true) }
        ?: apks.firstOrNull()
}

internal fun defaultUpdateAssetName(latestVersion: String): String {
    val betaBase = latestVersion.removeSuffix("-beta")
    return if (latestVersion != betaBase) "SkyADB-$betaBase-beta.apk" else "SkyADB-$latestVersion-release.apk"
}

private const val UpdateCheckUrl = "https://api.github.com/repos/ThePZY3473/SkyADB/releases/latest"
