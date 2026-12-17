package com.muzrc.voltpulse.core.locale

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.StringRes
import java.util.Locale

enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    MALAY("ms"),
    ENGLISH("en");

    companion object {
        fun fromCode(code: String?): AppLanguage {
            return entries.firstOrNull { it.code == code } ?: SYSTEM
        }
    }
}

object LocaleHelper {

    private const val PREFS_NAME = "voltpulse_locale_prefs"
    private const val KEY_LANGUAGE = "app_language"

    fun getSavedLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.code))
    }

    fun saveLanguage(context: Context, language: AppLanguage) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun resolveLocale(language: AppLanguage): Locale {
        return when (language) {
            AppLanguage.MALAY -> Locale("ms", "MY")
            AppLanguage.ENGLISH -> Locale.ENGLISH
            AppLanguage.SYSTEM -> {
                val systemLocales = Resources.getSystem().configuration.locales
                if (!systemLocales.isEmpty) systemLocales[0] else Locale.getDefault()
            }
        }
    }

    fun wrapContext(base: Context): Context {
        val language = getSavedLanguage(base)
        val locale = resolveLocale(language)
        Locale.setDefault(locale)

        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun getString(context: Context, @StringRes resId: Int, vararg formatArgs: Any): String {
        val localizedCtx = wrapContext(context)
        return if (formatArgs.isEmpty()) {
            localizedCtx.getString(resId)
        } else {
            localizedCtx.getString(resId, *formatArgs)
        }
    }

    fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
