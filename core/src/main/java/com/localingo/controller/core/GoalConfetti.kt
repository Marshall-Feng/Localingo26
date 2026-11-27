package com.localingo.controller.core

// GoalConfetti.kt
//
// What this file does: it decides when Gallito throws a handful of confetti: the moment the learner's real uses of phrases this week reach their weekly
// goal ("Used this week 3 of 3"). It comes at most once a week; the Monday of the week it came is saved in the settings
// (AppSettings.reactionDays, under "goal_confetti"). It is only a celebration: nothing counts down to it, and nothing
// happens in a week that does not reach the goal.
//
// How it fits: the presenters that save a real use (ReviewPresenter and PracticePresenter, "I used it") call
// goalReachedNow right after saving it; when it gives back true they put a new confetti in their state, and the screen
// asks Gallito for it. Nothing here draws or plays anything.

import com.localingo.model.app.AppSettings
import com.localingo.model.app.mondayOf
import com.localingo.model.app.realUsesInWeek
import java.time.LocalDate

// The name the settings keep the confetti's week under.
private const val GOAL_CONFETTI: String = "goal_confetti"

/**
 * True when Gallito throws the confetti now, with the app's [services]: the real uses of this week, in every language
 * the learner learns, have reached the weekly goal, and no confetti came this week yet. When it gives back true, this
 * week's Monday is saved, so the confetti comes once a week.
 */
fun goalReachedNow(services: AppServices): Boolean {
    val store = services.store
    val settings = store.settings
    val monday = mondayOf(services.today())

    // Once a week: a confetti saved for this week's Monday already came.
    val lastWeek = settings.reactionDays[GOAL_CONFETTI]
    if (lastWeek != null && lastWeek == monday) {
        return false
    }

    // The week's real uses, of every language (the goal is for the learner's whole week, as Today counts it).
    var uses = 0
    for (language in store.learnedLanguages) {
        val profile = store.profileFor(language.key)
        if (profile != null) {
            uses = uses + realUsesInWeek(profile, monday)
        }
    }
    if (uses < settings.realUseGoal) {
        return false
    }

    // The goal is reached: this week's confetti is saved, then thrown.
    store.updateSettings({ old -> withConfettiWeek(old, monday) })
    return true
}

// The settings [old] with [monday] as the week the confetti last came.
private fun withConfettiWeek(old: AppSettings, monday: LocalDate): AppSettings {
    val days = LinkedHashMap(old.reactionDays)
    days[GOAL_CONFETTI] = monday
    // "copy" makes new settings with the same fields, except the one named.
    return old.copy(reactionDays = days)
}
