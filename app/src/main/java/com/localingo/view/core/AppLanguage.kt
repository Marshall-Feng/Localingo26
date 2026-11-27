package com.localingo.view.core

// AppLanguage.kt
//
// What this file does: it is the one place that applies the language of the app's own words. The choice is
// AppSettings.uiLanguage: a language tag of UI_LANGUAGES ("en", "es", "zh-Hans"), or empty for the phone's language.
// The framework's per-app language needs Android 13 and the app runs on Android 12, so the choice is kept in the
// app's settings and applied here: wrap gives a context whose resources are in that language, and sets the process's
// default locale too, so the date and weekday code that asks for the default locale (ofLocalizedDate and the like)
// follows without change.
//
// How it fits: the window applies it before it is created (MainActivity.attachBaseContext), and everything that turns
// a string resource into text outside the window (the notifier, the reminder and boot receivers through it, the
// download's title) uses the same function, so a notification posted by an alarm in a fresh process is in the chosen
// language too. Settings lists the languages by ownName.

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import com.localingo.controller.settings.UI_LANGUAGES
import java.util.Locale

/** The app language. An "object" has one instance; a caller writes AppLanguage.wrap(...). */
object AppLanguage {

    // The languages of the supported tags ("en", "es", "zh"): a phone in any other language gets English.
    private val supportedLanguages: Set<String> = languagesOf(UI_LANGUAGES)

    // The language part of each tag of [tags], once each.
    private fun languagesOf(tags: List<String>): Set<String> {
        val languages = LinkedHashSet<String>()
        for (tag in tags) {
            languages.add(Locale.forLanguageTag(tag).language)
        }
        return languages
    }

    /**
     * The locale the app's words are in for the saved choice [tag]. A tag of the list is its own locale. The empty tag
     * follows the phone: the phone's own locale (also after another language was chosen, because the system's resources
     * are asked, not this app's) when the app has its language, and English for any other language of the phone.
     */
    fun localeOf(tag: String): Locale {
        if (tag.isNotEmpty()) {
            return Locale.forLanguageTag(tag)
        }
        val phone = Resources.getSystem().configuration.locales[0]
        if (supportedLanguages.contains(phone.language)) {
            return phone
        }
        return Locale.ENGLISH
    }

    /**
     * The saved choice, read from the app's services through [context] (the empty tag when the data could not be
     * opened, or before the services exist).
     */
    fun chosen(context: Context): String {
        val app = context.applicationContext
        if (app !is App) {
            return ""
        }
        val services = app.services
        if (services == null) {
            return ""
        }
        return services.store.settings.uiLanguage
    }

    /**
     * The name of the app language [tag] in its own language ("English", "Espanol" with its accent, the Chinese name),
     * so a learner finds it whatever words are shown now.
     */
    fun ownName(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        val name = locale.getDisplayName(locale)
        // The first letter in title case ("titlecase" may give more than one letter), the rest as it is.
        if (name.isEmpty()) {
            return name
        }
        return name[0].titlecase(locale) + name.substring(1)
    }

    /**
     * A context whose resources are in the language of [tag], made from [base] (which is not changed), and the
     * process's default locale set to it.
     */
    fun wrap(base: Context, tag: String): Context {
        val locale = localeOf(tag)
        Locale.setDefault(locale)
        // A copy of the configuration with only the locale changed, so the day or night theme, the font size and the
        // orientation stay as they are.
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        return base.createConfigurationContext(configuration)
    }
}
