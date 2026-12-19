package com.CutePZY.SkyADB.ui.docs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.data.AppSettingsStore
import com.CutePZY.SkyADB.i18n.AppLanguage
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
    private val localeTagProvider: () -> String = { AppLanguage.effectiveLocaleTag() },
) : ViewModel() {
    private val _uiState = MutableStateFlow(UserGuideUiState())
    val uiState: StateFlow<UserGuideUiState> = _uiState.asStateFlow()

    private var loadedLanguage: String? = null
    private var loadGeneration = 0

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    init {
        syncLanguage()
    }

    fun retry() {
        val language = documentLanguage()
        loadedLanguage = language
        load(language)
    }

    /** Reload when the app language switches between Chinese, Traditional Chinese and English documents. */
    fun syncLanguage(localeTag: String = localeTagProvider()) {
        val language = documentLanguage(localeTag)
        if (language == loadedLanguage) return
        loadedLanguage = language
        load(language)
    }

    private fun documentLanguage(localeTag: String = localeTagProvider()): String =
        when (AppLanguage.fromLanguageTag(localeTag)) {
            AppLanguage.ChineseTraditional -> "zh-TW"
            AppLanguage.Chinese -> "zh"
            else -> "en"
        }

    private fun cacheFile(language: String): File {
        val name = when (language) {
            "zh" -> "guide.md"
            "zh-TW" -> "guide-zh-TW.md"
            else -> "guide-en.md"
        }
        return File(AppServices.context.filesDir, "user_guide/$name")
    }

    private fun guideUrl(language: String): String = when (language) {
        "zh" -> GuideZhUrl
        "zh-TW" -> GuideZhTwUrl
        else -> GuideEnUrl
    }

    private fun load(language: String) {
        val generation = ++loadGeneration
        _uiState.value = UserGuideUiState()
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) {
                runCatching { cacheFile(language).takeIf { it.isFile }?.readText() }.getOrNull()
            }
            if (generation != loadGeneration) return@launch
            _uiState.value = UserGuideUiState(
                content = cached,
                loading = cached == null,
                refreshing = cached != null,
            )
            val remote = withContext(Dispatchers.IO) { fetchGuide(language) }
            if (generation != loadGeneration) return@launch
            when {
                remote != null -> {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            cacheFile(language).parentFile?.mkdirs()
                            cacheFile(language).writeText(remote)
                        }
                    }
                    if (generation != loadGeneration) return@launch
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

    private suspend fun fetchGuide(language: String): String? {
        return runCatching {
            val settings = settingsStore.settings.first()
            val url = GitHubMirror.rewrite(
                guideUrl(language),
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
        private const val GuideZhUrl =
            "https://github.com/ThePZY3473/SkyADB/raw/main/docs/guide.md"
        private const val GuideEnUrl =
            "https://github.com/ThePZY3473/SkyADB/raw/main/docs/guide-en.md"
        private const val GuideZhTwUrl =
            "https://github.com/ThePZY3473/SkyADB/raw/main/docs/guide-zh-TW.md"
    }
}
