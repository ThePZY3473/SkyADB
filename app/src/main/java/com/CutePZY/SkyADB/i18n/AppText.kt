package com.CutePZY.SkyADB.i18n

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.CutePZY.SkyADB.AppServices

/**
 * Deferred UI text resolved against the active per-app locales.
 * Prefer [Res] for static copy; use [Plain] only for dynamic/user/device content.
 */
@Immutable
sealed interface AppText {
    data class Res(@param:StringRes val id: Int, val args: List<Any> = emptyList()) : AppText {
        constructor(@StringRes id: Int, vararg args: Any) : this(id, args.toList())
    }

    data class Plain(val value: String) : AppText

    fun resolve(context: Context): String = when (this) {
        is Res -> {
            val localized = context.withAppLocales()
            if (args.isEmpty()) {
                localized.getString(id)
            } else {
                localized.getString(id, *args.resolveNested(localized))
            }
        }
        is Plain -> value
    }
}

/** 缓存 Application Context 对应的本地化 Context，避免每次 appString 都重建配置。 */
@Volatile
private var localizedAppContextCache: Pair<String, Context>? = null

/**
 * 返回按应用内语言本地化的 Context。
 * AppServices.context 是 Application Context，不随 AppCompatDelegate 的应用语言切换，
 * 因此不能直接用它读取用户可见文案。
 */
private fun Context.withAppLocales(): Context {
    val locales = AppCompatDelegate.getApplicationLocales()
    if (locales.isEmpty) return this
    val languageTags = locales.toLanguageTags()
    if (languageTags.isBlank()) return this
    val isAppContext = this === AppServices.context
    if (isAppContext) {
        localizedAppContextCache?.takeIf { it.first == languageTags }?.let { return it.second }
    }
    val configuration = Configuration(resources.configuration).apply {
        setLocales(LocaleList.forLanguageTags(languageTags))
    }
    val localized = createConfigurationContext(configuration)
    if (isAppContext) {
        localizedAppContextCache = languageTags to localized
    }
    return localized
}

/** Allows a [Res] arg (e.g. a nested label resource) to resolve before formatting. */
private fun List<Any>.resolveNested(context: Context): Array<Any> {
    return map { arg -> if (arg is AppText) arg.resolve(context) else arg }.toTypedArray()
}

/** Resolve using the application context with the active AppCompat per-app locales. */
fun appString(@StringRes id: Int): String =
    AppServices.context.withAppLocales().getString(id)

fun appString(@StringRes id: Int, vararg formatArgs: Any): String =
    AppServices.context.withAppLocales().getString(id, *formatArgs)

@Composable
@ReadOnlyComposable
fun AppText.resolve(): String {
    return when (this) {
        is AppText.Res -> {
            if (args.isEmpty()) {
                stringResource(id)
            } else {
                val resolvedArgs = args.map { arg -> if (arg is AppText) arg.resolve() else arg }
                stringResource(id, *resolvedArgs.toTypedArray())
            }
        }
        is AppText.Plain -> value
    }
}
