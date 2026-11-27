package com.localingo.controller.languages

// LanguagesState.kt
//
// What this file does: it says what the lists of languages show (in Settings and in My data) and what the learner can
// do with the languages: switch to another one, add a language. The learner can learn several languages; one of them
// is "active" and every screen follows it. The state holds the languages as data (a name, a short code); the screens
// say the words around them. There are no dialects in this version.
//
// How it fits: LanguagesPresenter (LanguagesPresenter.kt) builds this state from the saved data (AppStore) and does the
// actions. Settings shows the lines and calls switchTo.

/**
 * A language the learner learns.
 * - [key] names it in the actions ("spanish"); [name] is its name ("Spanish"); [code] its short code ("ES");
 * - [active] is true for the language the screens follow.
 */
data class LanguageLine(
    val key: String,
    val name: String,
    val code: String,
    val active: Boolean,
)

/** The languages the learner learns, in alphabetical order ([languages]; empty before the first launch). */
data class LanguagesState(val languages: List<LanguageLine> = emptyList()) {

    /** The language the screens follow, or null when there is none. */
    val active: LanguageLine?
        get() {
            for (line in languages) {
                if (line.active) {
                    return line
                }
            }
            return null
        }
}

/** What the learner can do with the languages. */
interface LanguagesActions {

    /** Makes the language [key] the active one. Nothing is deleted. A key the learner does not learn does nothing. */
    fun switchTo(key: String)

    /** Opens the pages that ask for a new language: the language and its goals. */
    fun addLanguage()
}
