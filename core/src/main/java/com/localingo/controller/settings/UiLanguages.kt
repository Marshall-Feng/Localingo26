package com.localingo.controller.settings

// UiLanguages.kt
//
// What this file does: it lists the languages the app's own words come in (buttons, titles, questions, the reminder's
// notification): English, Spanish and Chinese (Simplified). The learner chooses one in Settings, or "Same as the
// phone" (the empty tag, the default).
//
// How it fits: the list is plain data. Every entry other than English has a folder of translations in the app
// (res/values-es, res/values-zh); adding a language is one entry here and one folder of translations. Settings
// (SettingsPresenter.setUiLanguage) checks a choice with isUiLanguageChoice; the app shell (AppLanguage) applies it.

/**
 * The tags of the supported app languages, in the order Settings lists them: English, Spanish and Chinese (Simplified).
 */
val UI_LANGUAGES: List<String> = listOf("en", "es", "zh-Hans")

/** True for [tag] when it is a supported app language, or the empty tag (follow the phone). */
fun isUiLanguageChoice(tag: String): Boolean {
    if (tag.isEmpty()) {
        return true
    }
    return UI_LANGUAGES.contains(tag)
}
