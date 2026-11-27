package com.localingo.controller.languages

// LanguagesPresenter.kt
//
// What this file does: it does what the learner asks of the languages: make another language the active one and start
// adding a language. It keeps LanguagesState (the lines of the languages) up to
// date with the saved data.
//
// How it fits: it is not the presenter of a screen. The app services (AppServices) keep one instance for the life of
// the app, because a switch must reach every screen, whichever one is shown; Settings gets it as its LanguagesActions.
// It listens to the saved data (AppStore) and builds its state with languageLines (LanguageLines.kt). Removing a
// language is asked in Settings and in My data and done by removeLanguage (RemoveLanguage.kt).

import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.model.app.AppStore

/** The languages of the app [services]: their lines and what the learner can do with them. */
class LanguagesPresenter(private val services: AppServices) :
    Presenter<LanguagesState>(LanguagesState(languageLines(services.store))), LanguagesActions {

    private val store: AppStore = services.store

    // Called by the store after every change (a switch, a new language): the state is made again. It is
    // kept in a value so that dispose can take the same function off the store's list again.
    private val refresher: () -> Unit = { refresh() }

    init {
        store.addListener(refresher)
    }

    /** The app dropped this presenter: it stops listening to the store. */
    override fun dispose() {
        store.removeListener(refresher)
    }

    // Makes the state again from the saved data.
    private fun refresh() {
        state = LanguagesState(languageLines(store))
    }

    override fun switchTo(key: String) {
        if (!learns(key)) {
            return
        }
        // Nothing but the active language changes; the store tells every listener, and every screen draws again.
        store.setActiveLanguage(key)
        refresh()
    }

    override fun addLanguage() {
        services.navigator.go(Route.AddLanguage)
    }

    // True when the learner learns the language [key].
    private fun learns(key: String): Boolean {
        for (learned in store.learnedLanguages) {
            if (learned.key == key) {
                return true
            }
        }
        return false
    }
}
