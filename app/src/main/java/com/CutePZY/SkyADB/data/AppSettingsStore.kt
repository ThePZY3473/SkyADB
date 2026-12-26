package com.CutePZY.SkyADB.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.annotation.StringRes
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.net.GitHubMirror
import com.CutePZY.SkyADB.scrcpy.MirrorDefaultMaxSize
import com.CutePZY.SkyADB.scrcpy.MirrorQualityPreset
import com.CutePZY.SkyADB.scrcpy.parseResolutionSize
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.appSettingsDataStore by preferencesDataStore(name = "app_settings")

/** 码率以 Mbps 存储，内部使用时转换为 bps（* 1_000_000）。 */
const val BitrateMbpsToBps = 1_000_000

/** 列表型设置的分隔符（单元分隔符，命令中几乎不会出现）。 */
private const val ListSeparator = "\u001F"

data class AppSettings(
    val defaultPort: Int = 5555,
    val connectionTimeoutSeconds: Int = 10,
    val commandTimeoutSeconds: Int = 30,
    val scanRanges: String = "",
    val themeMode: ThemeMode = ThemeMode.System,
    val uiStyle: UiStyle = UiStyle.Material3,
    val mirrorQualityPreset: MirrorQualityPreset = MirrorQualityPreset.Balanced,
    val mirrorAudioEnabled: Boolean = true,
    val mirrorCustomResolution: String = "1920x1080",
    val mirrorCustomFps: Int = 30,
    val mirrorCustomBitrateMbps: Int = 4,
    val cameraResolution: String = "1280x720",
    val cameraFps: Int = 30,
    val cameraBitrateMbps: Int = 4,
    val statusRefreshIntervalMs: Int = 5000,
    val githubMirror: String = "",
    val mirrorWebTemplate: String = GitHubMirror.DefaultWebTemplate,
    val mirrorApiTemplate: String = GitHubMirror.DefaultApiTemplate,
    val shellHistory: List<String> = emptyList(),
    val shellFavorites: List<String> = emptyList(),
    val adbShellHistory: List<String> = emptyList(),
    val adbShellFavorites: List<String> = emptyList(),
    val adbImplementation: AdbImplementation = AdbImplementation.Kadb,
    val adbServerPort: Int = DefaultAdbServerPort,
) {
    val mirrorCustomMaxSize: Int
        get() = parseResolutionSize(mirrorCustomResolution, MirrorDefaultMaxSize)
}

enum class ThemeMode(@param:StringRes val labelRes: Int) {
    System(R.string.theme_system),
    Light(R.string.theme_light),
    Dark(R.string.theme_dark),
}

enum class UiStyle(@param:StringRes val labelRes: Int) {
    Material3(R.string.ui_style_material3),
    Miuix(R.string.ui_style_miuix),
}

class AppSettingsStore(context: Context) {
    private val dataStore = context.applicationContext.appSettingsDataStore

    val settings: Flow<AppSettings> = dataStore.data
        .catch { throwable ->
            if (throwable is IOException) {
                emit(emptyPreferences())
            } else {
                throw throwable
            }
        }
        .map { preferences ->
            AppSettings(
                defaultPort = preferences[Keys.DefaultPort] ?: 5555,
                connectionTimeoutSeconds = preferences[Keys.ConnectionTimeoutSeconds] ?: 10,
                commandTimeoutSeconds = preferences[Keys.CommandTimeoutSeconds] ?: 30,
                scanRanges = preferences[Keys.ScanRanges].orEmpty(),
                themeMode = ThemeMode.entries.firstOrNull {
                    it.name == preferences[Keys.ThemeMode]
                } ?: ThemeMode.System,
                uiStyle = UiStyle.entries.firstOrNull {
                    it.name == preferences[Keys.UiStyle]
                } ?: UiStyle.Material3,
                mirrorQualityPreset = MirrorQualityPreset.fromName(preferences[Keys.MirrorQualityPreset]),
                mirrorAudioEnabled = preferences[Keys.MirrorAudioEnabled] ?: true,
                mirrorCustomResolution = preferences[Keys.MirrorCustomResolution] ?: "1920x1080",
                mirrorCustomFps = preferences[Keys.MirrorCustomFps] ?: 30,
                mirrorCustomBitrateMbps = preferences[Keys.MirrorCustomBitrateMbps] ?: 4,
                cameraResolution = preferences[Keys.CameraResolution] ?: "1280x720",
                cameraFps = preferences[Keys.CameraFps] ?: 30,
                cameraBitrateMbps = preferences[Keys.CameraBitrateMbps] ?: 4,
                statusRefreshIntervalMs = preferences[Keys.StatusRefreshIntervalMs] ?: 5000,
                githubMirror = preferences[Keys.GithubMirror].orEmpty(),
                mirrorWebTemplate = preferences[Keys.MirrorWebTemplate] ?: GitHubMirror.DefaultWebTemplate,
                mirrorApiTemplate = preferences[Keys.MirrorApiTemplate] ?: GitHubMirror.DefaultApiTemplate,
                shellHistory = decodeList(preferences[Keys.ShellHistory]),
                shellFavorites = decodeList(preferences[Keys.ShellFavorites]),
                adbShellHistory = decodeList(preferences[Keys.AdbShellHistory]),
                adbShellFavorites = decodeList(preferences[Keys.AdbShellFavorites]),
                adbImplementation = AdbImplementation.entries.firstOrNull {
                    it.name == preferences[Keys.AdbImplementation]
                } ?: AdbImplementation.Kadb,
                adbServerPort = (preferences[Keys.AdbServerPort] ?: DefaultAdbServerPort)
                    .takeIf { it in AdbServerPortMin..AdbServerPortMax }
                    ?: DefaultAdbServerPort,
            )
        }

    suspend fun updateDefaultPort(port: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.DefaultPort] = port
        }
    }

    suspend fun updateConnectionTimeoutSeconds(seconds: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.ConnectionTimeoutSeconds] = seconds
        }
    }

    suspend fun updateCommandTimeoutSeconds(seconds: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.CommandTimeoutSeconds] = seconds
        }
    }

    suspend fun updateScanRanges(value: String) {
        dataStore.edit { preferences ->
            preferences[Keys.ScanRanges] = value
        }
    }

    suspend fun updateThemeMode(themeMode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[Keys.ThemeMode] = themeMode.name
        }
    }

    suspend fun updateUiStyle(uiStyle: UiStyle) {
        dataStore.edit { preferences ->
            preferences[Keys.UiStyle] = uiStyle.name
        }
    }

    suspend fun updateMirrorQualityPreset(preset: MirrorQualityPreset) {
        dataStore.edit { preferences ->
            preferences[Keys.MirrorQualityPreset] = preset.name
        }
    }

    suspend fun updateMirrorAudioEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.MirrorAudioEnabled] = enabled
        }
    }

    suspend fun updateMirrorCustomResolution(value: String) {
        dataStore.edit { preferences ->
            preferences[Keys.MirrorCustomResolution] = value
        }
    }

    suspend fun updateMirrorCustomFps(fps: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.MirrorCustomFps] = fps
        }
    }

    suspend fun updateMirrorCustomBitrateMbps(mbps: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.MirrorCustomBitrateMbps] = mbps
        }
    }

    suspend fun updateCameraResolution(value: String) {
        dataStore.edit { preferences ->
            preferences[Keys.CameraResolution] = value
        }
    }

    suspend fun updateCameraFps(fps: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.CameraFps] = fps
        }
    }

    suspend fun updateCameraBitrateMbps(mbps: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.CameraBitrateMbps] = mbps
        }
    }

    suspend fun updateStatusRefreshIntervalMs(intervalMs: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.StatusRefreshIntervalMs] = intervalMs
        }
    }

    suspend fun updateGithubMirror(value: String) {
        dataStore.edit { preferences ->
            preferences[Keys.GithubMirror] = value
        }
    }

    suspend fun updateMirrorWebTemplate(value: String) {
        dataStore.edit { preferences ->
            preferences[Keys.MirrorWebTemplate] = value
        }
    }

    suspend fun updateMirrorApiTemplate(value: String) {
        dataStore.edit { preferences ->
            preferences[Keys.MirrorApiTemplate] = value
        }
    }

    suspend fun updateShellHistory(items: List<String>) {
        dataStore.edit { preferences ->
            preferences[Keys.ShellHistory] = encodeList(items)
        }
    }

    suspend fun updateShellFavorites(items: List<String>) {
        dataStore.edit { preferences ->
            preferences[Keys.ShellFavorites] = encodeList(items)
        }
    }

    suspend fun updateAdbShellHistory(items: List<String>) {
        dataStore.edit { preferences ->
            preferences[Keys.AdbShellHistory] = encodeList(items)
        }
    }

    suspend fun updateAdbShellFavorites(items: List<String>) {
        dataStore.edit { preferences ->
            preferences[Keys.AdbShellFavorites] = encodeList(items)
        }
    }

    suspend fun updateAdbImplementation(implementation: AdbImplementation) {
        dataStore.edit { preferences ->
            preferences[Keys.AdbImplementation] = implementation.name
        }
    }

    suspend fun updateAdbServerPort(port: Int) {
        if (port !in AdbServerPortMin..AdbServerPortMax) return
        dataStore.edit { preferences ->
            preferences[Keys.AdbServerPort] = port
        }
    }

    private fun encodeList(items: List<String>): String = items.joinToString(ListSeparator)

    private fun decodeList(raw: String?): List<String> =
        raw?.takeIf { it.isNotEmpty() }
            ?.split(ListSeparator)
            ?.filter { it.isNotBlank() }
            ?: emptyList()

    private object Keys {
        val DefaultPort = intPreferencesKey("default_port")
        val ConnectionTimeoutSeconds = intPreferencesKey("connection_timeout_seconds")
        val CommandTimeoutSeconds = intPreferencesKey("command_timeout_seconds")
        val ScanRanges = stringPreferencesKey("scan_ranges")
        val ThemeMode = stringPreferencesKey("theme_mode")
        val UiStyle = stringPreferencesKey("ui_style")
        val MirrorQualityPreset = stringPreferencesKey("mirror_quality_preset")
        val MirrorAudioEnabled = booleanPreferencesKey("mirror_audio_enabled")
        val MirrorCustomResolution = stringPreferencesKey("mirror_custom_resolution")
        val MirrorCustomFps = intPreferencesKey("mirror_custom_fps")
        val MirrorCustomBitrateMbps = intPreferencesKey("mirror_custom_bitrate_mbps")
        val CameraResolution = stringPreferencesKey("camera_resolution")
        val CameraFps = intPreferencesKey("camera_fps")
        val CameraBitrateMbps = intPreferencesKey("camera_bitrate_mbps")
        val StatusRefreshIntervalMs = intPreferencesKey("status_refresh_interval_ms")
        val GithubMirror = stringPreferencesKey("github_mirror")
        val MirrorWebTemplate = stringPreferencesKey("mirror_web_template")
        val MirrorApiTemplate = stringPreferencesKey("mirror_api_template")
        val ShellHistory = stringPreferencesKey("shell_history")
        val ShellFavorites = stringPreferencesKey("shell_favorites")
        val AdbShellHistory = stringPreferencesKey("adb_shell_history")
        val AdbShellFavorites = stringPreferencesKey("adb_shell_favorites")
        val AdbImplementation = stringPreferencesKey("adb_implementation")
        val AdbServerPort = intPreferencesKey("adb_server_port")
    }
}
