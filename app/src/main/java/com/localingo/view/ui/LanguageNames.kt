package com.localingo.view.ui

// LanguageNames.kt
//
// What this file does: it says how the screens show the name of a language. The saved names stay the English names of
// the table (KnownLanguages.kt: "Spanish"), because they go to the model; only their display changes, and it is the
// platform's own name in the app language ("Spanish" is "Espanol" in Spanish, the Chinese name in Chinese), so there is
// no table of translated names to keep. In English nothing changes: the saved name is shown as it is. A name saved
// before this version that the table does not have is shown as saved. A language is always chosen from chips, which
// carry its saved name. There are no dialects in this version.
//
// How it fits: every screen that shows or asks for a language calls languageDisplayName (onboarding, Settings, the
// speech pack card, My data).

import android.content.Context
import com.localingo.model.app.KnownLanguage
import com.localingo.model.app.knownLanguage
import java.util.Locale

// The locale of [context]'s window: the language the app's words are in.
private fun appLocaleOf(context: Context): Locale {
    return context.resources.configuration.locales[0]
}

// True while the app's words are in English, where every saved name is shown as it is.
private fun inEnglish(context: Context): Boolean {
    return appLocaleOf(context).language == "en"
}

// The name of the known [language] in the app language. Standing alone (a chip, a field, a row) it starts with a
// capital letter. Inside a sentence, or after the colon of a label, [inSentence] gives it in lower case, because
// Spanish writes the name of a language that way ("el paquete de voz de espanol"); Chinese has no case and English
// never reaches this function.
private fun nameOfLanguage(context: Context, language: KnownLanguage, inSentence: Boolean = false): String {
    val locale = appLocaleOf(context)
    val name = Locale.forLanguageTag(language.tag).getDisplayLanguage(locale)
    if (inSentence) {
        return name.lowercase(locale)
    }
    // The first letter in title case ("titlecase" may give more than one letter), the rest as it is.
    if (name.isEmpty()) {
        return name
    }
    return name[0].titlecase(locale) + name.substring(1)
}

/**
 * The name of the language [saved] as the app language of [context] shows it: with a capital letter when it stands
 * alone, in lower case when [inSentence] (inside a sentence or after a label's colon). A language the table does not
 * know is shown as it was typed.
 */
fun languageDisplayName(context: Context, saved: String, inSentence: Boolean = false): String {
    if (inEnglish(context)) {
        return saved
    }
    val language = knownLanguage(saved)
    if (language == null) {
        return saved
    }
    return nameOfLanguage(context, language, inSentence)
}
