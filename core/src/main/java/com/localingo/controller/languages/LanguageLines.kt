package com.localingo.controller.languages

// LanguageLines.kt
//
// What this file does: it turns the languages the learner learns, as the saved data has them, into the lines that the
// screens show (LanguageLine): the name, the short code and which language is active. There are no dialects in this
// version; a variety saved before is not read.
//
// How it fits: LanguagesPresenter and the Settings state call languageLines. It reads the saved data (AppStore) and the
// app's table of known languages (KnownLanguages.kt); it changes nothing.

import com.localingo.model.app.AppStore
import com.localingo.model.app.languageCode

/** The languages of [store] as lines, in the store's order (alphabetical by name). */
fun languageLines(store: AppStore): List<LanguageLine> {
    val active = store.activeLanguage
    val lines = ArrayList<LanguageLine>()
    for (learned in store.learnedLanguages) {
        lines.add(
            LanguageLine(
                key = learned.key,
                name = learned.name,
                code = languageCode(learned.name),
                active = learned.key == active,
            ),
        )
    }
    return lines
}
