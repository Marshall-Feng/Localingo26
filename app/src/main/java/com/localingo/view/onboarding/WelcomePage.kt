package com.localingo.view.onboarding

// WelcomePage.kt
//
// What this file does: it draws the first page of the first launch: Gallito dropping into his disc and waving, the
// welcome, what Localingo does, the chip of the app language, where the learner's words stay, and the button that starts. A tap on the chip opens the list of app languages,
// "Same as the phone" first, each in its own name; after a choice the window is made again in that language, on this
// page. It decides nothing.
//
// How it fits: OnboardingScreen makes it and gives it every state; it shows itself only on the welcome page. Its
// views are in onboarding_welcome.xml. The words for a choice come from Settings' appLanguageName, and the language is
// applied by the app shell's AppLanguage when the window is made.

import android.app.Activity
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.onboarding.OnboardingActions
import com.localingo.controller.onboarding.OnboardingPage
import com.localingo.controller.onboarding.OnboardingState
import com.localingo.view.core.AppLanguage
import com.localingo.view.settings.appLanguageName
import com.localingo.view.ui.Dialogs
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView

/** The welcome page of the first-launch screen [screen], calling [actions]. */
class WelcomePage(screen: View, private val actions: OnboardingActions) {

    private val context = screen.context
    private val page: View = screen.findViewById(R.id.onboarding_welcome)
    private val gallito: GallitoView = screen.findViewById(R.id.onboarding_gallito)
    private val uiLanguage: TextView = screen.findViewById(R.id.onboarding_ui_language)

    // The state last drawn, which the list of app languages starts from (purely visual memory).
    private var shown: OnboardingState? = null

    init {
        screen.findViewById<Button>(R.id.onboarding_start).setOnClickListener({ actions.start() })
        uiLanguage.setOnClickListener({ askUiLanguage() })
    }

    /** Shows the page while the state is on it, and hides it otherwise. */
    fun render(state: OnboardingState) {
        shown = state
        if (state.page == OnboardingPage.WELCOME) {
            page.visibility = View.VISIBLE
        } else {
            page.visibility = View.GONE
        }
        gallito.show(GallitoMood.WELCOME)
        uiLanguage.text = context.getString(R.string.settings_ui_language, appLanguageName(context, state.uiLanguage))
        // The window was made in the language of its resources: when the saved choice is another one, the window is
        // made again in that language (the presenter lives on in the app services, so the page stays). Only while this
        // page is shown: the other pages (and Add a language, which shares the screen) never make the window again.
        if (state.page != OnboardingPage.WELCOME || state.addingLanguage) {
            return
        }
        val wanted = AppLanguage.localeOf(state.uiLanguage).toLanguageTag()
        val current = context.resources.configuration.locales[0].toLanguageTag()
        if (current != wanted && context is Activity) {
            context.recreate()
        }
    }

    // The list of app languages: "Same as the phone" first, then each supported language in its own name; the one saved
    // now is marked.
    private fun askUiLanguage() {
        val state = shown
        if (state == null) {
            return
        }
        val tags = ArrayList<String>()
        tags.add("")
        tags.addAll(state.uiLanguages)
        val names = ArrayList<String>()
        for (tag in tags) {
            names.add(appLanguageName(context, tag))
        }
        // A saved tag that is not in the list marks the first row.
        var checked = tags.indexOf(state.uiLanguage)
        if (checked < 0) {
            checked = 0
        }
        Dialogs.choose(context, context.getString(R.string.settings_ui_language_title), names, checked,
            context.getString(R.string.action_cancel), { picked -> actions.setUiLanguage(tags[picked]) })
    }
}
