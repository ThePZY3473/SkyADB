package com.CutePZY.SkyADB.ui.docs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.data.AppSettingsStore
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.net.GitHubMirror
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class UserGuideUiState(
    val content: String? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val refreshFailed: Boolean = false,
)

class UserGuideViewModel(
    private val settingsStore: AppSettingsStore = AppServices.settingsStore,
) : ViewModel() {
    private val _uiState = MutableStateFlow(UserGuideUiState())
    val uiState: StateFlow<UserGuideUiState> = _uiState.asStateFlow()

    private val cacheFile: File
        get() = File(AppServices.context.filesDir, "user_guide/guide.md")

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    init {
        load()
    }

    fun retry() {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) {
                runCatching { cacheFile.takeIf { it.isFile }?.readText() }.getOrNull()
            }
            _uiState.value = _uiState.value.copy(
                content = cached,
                loading = cached == null,
                refreshing = cached != null,
                error = null,
                refreshFailed = false,
            )
            val remote = withContext(Dispatchers.IO) { fetchGuide() }
            when {
                remote != null -> {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            cacheFile.parentFile?.mkdirs()
                            cacheFile.writeText(remote)
                        }
                    }
                    _uiState.value = _uiState.value.copy(
                        content = remote,
                        loading = false,
                        refreshing = false,
                        error = null,
                        refreshFailed = false,
                    )
                }
                cached != null -> {
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        refreshing = false,
                        refreshFailed = true,
                    )
                }
                else -> {
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        refreshing = false,
                        error = appString(R.string.user_guide_failed),
                    )
                }
            }
        }
    }

    private suspend fun fetchGuide(): String? {
        return runCatching {
            val settings = settingsStore.settings.first()
            val url = GitHubMirror.rewrite(
                GuideUrl,
                settings.githubMirror,
                settings.mirrorWebTemplate,
                settings.mirrorApiTemplate,
            )
            val request = Request.Builder().url(url).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body.string()
                if (body.isBlank()) error("empty body")
                body
            }
        }.getOrNull()
    }

    companion object {
        private const val GuideUrl =
            "https://github.com/ThePZY3473/SkyADB/raw/main/docs/guide.md"
    }
}
