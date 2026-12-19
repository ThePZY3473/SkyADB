package com.CutePZY.SkyADB.i18n

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.CutePZY.SkyADB.R

/**
 * Per-app language preference backed by [AppCompatDelegate.setApplicationLocales].
 * Empty locale list means follow the system language.
 */
enum class AppLanguage(
    val languageTag: String?,
    @param:StringRes val labelRes: Int,
) {
    FollowSystem(languageTag = null, labelRes = R.string.language_follow_system),
    Chinese(languageTag = "zh-CN", labelRes = R.string.language_chinese),
    English(languageTag = "en", labelRes = R.string.language_english),
    ;

    fun toLocaleList(): LocaleListCompat {
        return if (languageTag == null) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(languageTag)
        }
    }

    companion object {
        fun current(): AppLanguage {
            val locales = AppCompatDelegate.getApplicationLocales()
            if (locales.isEmpty) return FollowSystem
            val tag = locales[0]?.toLanguageTag().orEmpty()
            return when {
                tag.startsWith("zh", ignoreCase = true) -> Chinese
                tag.startsWith("en", ignoreCase = true) -> English
                else -> FollowSystem
            }
        }

        /** Effective app locale (per-app language first, otherwise system default). */
        fun effectiveLocaleTag(): String {
            val locales = AppCompatDelegate.getApplicationLocales()
            if (!locales.isEmpty) {
                return locales[0]?.toLanguageTag().orEmpty()
            }
            val systemLocales = Resources.getSystem().configuration.locales
            return if (systemLocales.isEmpty()) "" else systemLocales[0]?.toLanguageTag().orEmpty()
        }

        /** Apply on the main thread; AppCompat recreates activities automatically. */
        fun apply(language: AppLanguage) {
            AppCompatDelegate.setApplicationLocales(language.toLocaleList())
        }
    }
}
