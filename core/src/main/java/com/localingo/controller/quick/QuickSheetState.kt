package com.localingo.controller.quick

// QuickSheetState.kt
//
// What this file does: it describes the quick sheet, the short sheet of settings the learner opens from the settings
// key at the top of the screen, what the learner can do on it, and the rule for where the key is shown. The sheet holds the same rows on
// every screen (the chosen design "First + 'Hear it slower'"): the look, the phone's own settings for text, motion and
// voice, "Hear it slower", and All settings.
//
// How it fits: QuickSheetPresenter holds this state; the window's QuickSheetView draws it, and the screen host asks
// settingsKeyShownOn and settingsKeyOpensSettings for each route it shows. Settings asks taskUnderSettings for its line
// "Back returns to your...".

import com.localingo.controller.core.Route
import com.localingo.model.app.AppTheme

/**
 * The quick sheet: [open] while it is shown; [theme], the look the learner chose; [hearItSlower], the switch "Hear it
 * slower".
 */
data class QuickSheetState(
    val open: Boolean = false,
    val theme: AppTheme = AppTheme.CLAY,
    val hearItSlower: Boolean = false,
)

/** What the learner can do with the settings key and on the quick sheet. */
interface QuickSheetActions {

    /**
     * A tap on the settings key. On Today it opens Settings itself; on every other screen it opens the quick sheet over
     * the screen, which stays as it was under it.
     */
    fun keyTapped()

    /** Closes the quick sheet (its close key, a tap outside it, or Back). */
    fun close()

    /** Chooses the look [theme]. The window is made again in that look, with the sheet still open. */
    fun setTheme(theme: AppTheme)

    /** "Hear it slower" on or off ([on]). */
    fun setHearItSlower(on: Boolean)

    /** Closes the sheet and opens Settings over the screen; Back returns to the screen as it was. */
    fun openAllSettings()
}

/**
 * True when the settings key is shown on the screen of [route]: on the tabs and on every screen of a task, but not on
 * Settings and its own pages (they are settings already; on Look, Gallito shows the parts of the app across the sky),
 * the first launch and the setup.
 */
fun settingsKeyShownOn(route: Route): Boolean {
    return when (route) {
        Route.Settings, Route.PlaceProfile, Route.MyData, Route.Developer, Route.AddLanguage -> false
        Route.Onboarding, Route.Setup -> false
        else -> true
    }
}

/** True when the settings key opens Settings itself on the screen of [route] (Today); else it opens the quick sheet. */
fun settingsKeyOpensSettings(route: Route): Boolean {
    return route == Route.Today
}

/**
 * The task under Settings when Settings was opened over one, for its line "Back returns to your...": a check-in, a practice, phrases (new ones or a place's), or a review round.
 */
enum class TaskUnder { CHECK_IN, PRACTICE, PHRASES, REVIEW }

/**
 * The task right under Settings in the back stack [stack] (the bottom first), or null when Settings is not in the stack
 * or was opened over something that is not a task (a tab's own page).
 */
fun taskUnderSettings(stack: List<Route>): TaskUnder? {
    val settingsAt = stack.indexOf(Route.Settings)
    if (settingsAt < 1) {
        return null
    }
    val under = stack[settingsAt - 1]
    return when (under) {
        is Route.CheckIn -> TaskUnder.CHECK_IN
        is Route.Practice -> TaskUnder.PRACTICE
        is Route.NewPhrases -> TaskUnder.PHRASES
        is Route.PlacePractice -> TaskUnder.PHRASES
        Route.ReviewRound -> TaskUnder.REVIEW
        else -> null
    }
}
