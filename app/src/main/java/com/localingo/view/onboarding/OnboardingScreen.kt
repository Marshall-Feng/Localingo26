package com.localingo.view.onboarding

// OnboardingScreen.kt
//
// What this file does: it draws the first launch: a welcome, the two languages, and the goals and roles. Each page is
// its own class (WelcomePage, LanguagesPage, GoalsPage) that shows itself while the state is on it; the screen only
// gives the state to the three, scrolls to the top when the page changes, and sends the back gesture to the presenter.
// The same screen adds one more language (the state says so): there is no welcome, the question about the learner's
// own language and the role are hidden, and the title says "Add a language".
//
// How it fits: the app shell's ScreenFactory makes it for Route.Onboarding and for Route.AddLanguage, each with its
// own OnboardingPresenter (its OnboardingActions). Its layout is onboarding_screen.xml, which holds the three pages.

import android.content.Context
import android.view.View
import android.widget.ScrollView
import com.localingo.R
import com.localingo.controller.onboarding.OnboardingActions
import com.localingo.controller.onboarding.OnboardingPage
import com.localingo.controller.onboarding.OnboardingState
import com.localingo.view.core.Screen

/** The first-launch screen in the window [context]; [actions] is what a tap calls. */
class OnboardingScreen(context: Context, private val actions: OnboardingActions) : Screen<OnboardingState>(context) {

    override val root: View = View.inflate(context, R.layout.onboarding_screen, null)

    private val scroll: ScrollView = root.findViewById(R.id.onboarding_scroll)
    private val welcome: WelcomePage = WelcomePage(root, actions)
    private val languages: LanguagesPage = LanguagesPage(root, context, actions)
    private val goals: GoalsPage = GoalsPage(root, context, actions)

    // Purely visual memory: the page shown last (to scroll to the top when it changes) and the state last drawn (for
    // the back gesture).
    private var shownPage: OnboardingPage? = null
    private var last: OnboardingState? = null

    override fun render(state: OnboardingState) {
        last = state
        welcome.render(state)
        languages.render(state)
        goals.render(state)
        if (shownPage != state.page) {
            scroll.scrollTo(0, 0)
            shownPage = state.page
        }
    }

    // Back goes to the page before, until the welcome (the first page), where the app's own back closes the app.
    override fun canGoBack(): Boolean {
        val state = last
        if (state == null) {
            return false
        }
        return state.page != OnboardingPage.WELCOME
    }

    override fun onBack(): Boolean {
        if (!canGoBack()) {
            return false
        }
        // A page that asks two questions goes back to its first one before the screen goes to the page before.
        if (languages.back() || goals.back()) {
            return true
        }
        actions.back()
        return true
    }
}
