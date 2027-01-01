package com.kcorena.gpsjoystick

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.annotation.PluralsRes
import androidx.core.content.edit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

internal enum class Language(val tag: String) {
    SYSTEM(""), ENGLISH("en"), CHINESE("zh-Hans");

    fun resolve(preferences: List<Locale>): Locale {
        if (this == SYSTEM) {
            for (language in preferences) {
                when (language.language) {
                    "zh" -> return Locale.SIMPLIFIED_CHINESE
                    "en" -> return Locale.ENGLISH
                }
            }
        }
        return if (this == CHINESE) Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH
    }
}

// Compose observes changes in place so switching languages never restarts a walk or drops a draft.
internal object AppLanguage {
    var choice by mutableStateOf(Language.SYSTEM)
        private set
    var locale by mutableStateOf(Locale.ENGLISH)
        private set
    @Volatile private lateinit var strings: Resources

    fun refresh(context: Context) {
        val app = context.applicationContext
        val requested: String
        val system: LocaleList
        if (Build.VERSION.SDK_INT >= 33) {
            val manager = app.getSystemService(LocaleManager::class.java)
            requested = manager.applicationLocales.let { if (it.isEmpty) "" else it[0].language }
            system = manager.systemLocales
        } else {
            requested = app.getSharedPreferences("interface", Context.MODE_PRIVATE)
                .getString("language", "").orEmpty()
            system = app.resources.configuration.locales
        }
        choice = Language.entries.firstOrNull { it.tag.substringBefore('-') == requested } ?: Language.SYSTEM
        val resolved = choice.resolve(List(system.size()) { system[it] })
        val config = Configuration().apply { setLocale(resolved) }
        strings = app.createConfigurationContext(config).resources
        locale = resolved
    }

    fun select(context: Context, next: Language) {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= 33) {
            app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(next.tag)
        } else {
            app.getSharedPreferences("interface", Context.MODE_PRIVATE).edit {
                putString("language", next.tag.substringBefore('-'))
            }
        }
        refresh(app)
    }

    fun text(@StringRes id: Int, vararg args: Any): String {
        val language = locale
        val value = strings.getString(id)
        return if (args.isEmpty()) value else String.format(language, value, *args)
    }

    fun quantity(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        String.format(locale, strings.getQuantityString(id, count), count, *args)
}

internal fun tr(@StringRes id: Int, vararg args: Any) = AppLanguage.text(id, *args)

// Import codecs also run without Android framework resources in plain JVM tests.
internal fun localized(english: String, chinese: String) =
    if (AppLanguage.locale.language == "zh") chinese else english
