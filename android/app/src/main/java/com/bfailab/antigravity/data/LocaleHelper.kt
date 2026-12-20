package com.bfailab.antigravity.data

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import java.util.Locale

/**
 * Manages per-app language selection across Android 8-12 (SharedPreferences +
 * ConfigurationContext + Activity.recreate) and Android 13+ (LocaleManager
 * synchronized with res/xml/locales_config.xml).
 *
 * Supported tags:
 *  - ""   -> System default (uk -> Ukrainian, ru -> Russian, otherwise English)
 *  - "en" -> English
 *  - "uk" -> Ukrainian
 *  - "ru" -> Russian
 */
object LocaleHelper {
    private const val PREFS_NAME = "antigravity_locale_prefs"
    private const val KEY_LANGUAGE = "app_language"

    val supportedTags = listOf("", "en", "uk", "ru")

    fun getSavedLanguage(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(LocaleManager::class.java)
            val locales = lm?.applicationLocales
            if (locales != null) {
                if (locales.isEmpty) return ""
                val tag = locales.get(0)?.language?.lowercase().orEmpty()
                if (tag in listOf("en", "uk", "ru")) return tag
                return ""
            }
        }
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, "")
            .orEmpty()
        return if (saved in supportedTags) saved else ""
    }

    fun setLanguage(activity: Activity, languageTag: String) {
        val normalized = if (languageTag in supportedTags) languageTag else ""
        val current = getSavedLanguage(activity)
        activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, normalized)
            .apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = activity.getSystemService(LocaleManager::class.java)
            if (lm != null) {
                val list = if (normalized.isEmpty()) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(normalized)
                }
                lm.applicationLocales = list
                return
            }
        }
        if (current != normalized) {
            activity.recreate()
        }
    }

    fun wrapContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }
        val tag = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, "")
            .orEmpty()
        return applyTag(base, tag)
    }

    fun localizedContext(context: Context): Context {
        val tag = getSavedLanguage(context)
        return applyTag(context, tag)
    }

    fun getString(context: Context, @StringRes resId: Int, vararg args: Any): String {
        val ctx = localizedContext(context)
        return if (args.isEmpty()) ctx.getString(resId) else ctx.getString(resId, *args)
    }

    private fun applyTag(base: Context, tag: String): Context {
        val locale = if (tag.isNotEmpty()) {
            Locale.forLanguageTag(tag)
        } else {
            resolveSystemLocale()
        }
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    private fun resolveSystemLocale(): Locale {
        val sysLocales = Resources.getSystem().configuration.locales
        val primaryLang = if (!sysLocales.isEmpty) {
            sysLocales.get(0)?.language?.lowercase().orEmpty()
        } else {
            ""
        }
        return when (primaryLang) {
            "uk" -> Locale.forLanguageTag("uk")
            "ru" -> Locale.forLanguageTag("ru")
            else -> Locale.ENGLISH
        }
    }
}
