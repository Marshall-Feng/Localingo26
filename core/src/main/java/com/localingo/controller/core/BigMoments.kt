package com.localingo.controller.core

// BigMoments.kt
//
// What this file does: it decides when Gallito celebrates a big moment face to face: the
// learner's first check-in, a week of check-ins kept, and their first practice finished. Each big moment comes once
// in the learner's life with the app, and Gallito never celebrates two on the same day, so a celebration stays rare.
// The day each one happened is saved in the settings (AppSettings.bigMoments). A big moment is only ever a
// celebration: nothing counts down to one, and nothing happens when a day is missed.
//
// How it fits: the check-in's presenter (CheckInPresenter) and the practice's presenter (PracticePresenter) call
// celebrate when the moment happens; when it gives back true, they put a big moment in the done page's state, and
// the screen asks Gallito for it. Nothing here draws or plays anything.

import com.localingo.model.app.AppSettings
import java.time.LocalDate

/** The big moments, each with the [key] the settings keep it under. */
enum class BigMoment(val key: String) {
    // The learner's first check-in.
    FIRST_CHECK_IN("first_check_in"),

    // A week of check-ins kept (keptAWeek).
    WEEK_OF_CHECK_INS("week_of_check_ins"),

    // The learner's first practice finished.
    FIRST_PRACTICE("first_practice"),
}

// How many days in a row "a week of check-ins kept" asks for.
private const val WEEK_DAYS: Int = 7

/**
 * True when the learner kept a week of check-ins: a finished check-in on each of the last seven days, [today]
 * included, in any of their languages. [checkInDays] are the days that have a finished check-in, as the profile
 * writes them ("").
 */
fun keptAWeek(checkInDays: Set<String>, today: LocalDate): Boolean {
    for (back in 0 until WEEK_DAYS) {
        val day = today.minusDays(back.toLong())
        if (!checkInDays.contains(day.toString())) {
            return false
        }
    }
    return true
}

/**
 * The big [moment] happens now (the learner's first check-in, a week of check-ins kept, their first practice
 * finished), with the app's [services]. The first time it happens, today is saved as its day. Gives back true when Gallito celebrates it now: it
 * happens for the first time and no other big moment came today. A first time on a day that already had a big moment
 * is saved all the same and never celebrated later, because the moment itself has passed.
 */
fun celebrate(services: AppServices, moment: BigMoment): Boolean {
    val settings = services.store.settings
    val today = services.today()

    // Once in the learner's life with the app: a big moment already saved is not a first time.
    if (settings.bigMoments.containsKey(moment.key)) {
        return false
    }

    // Another big moment came today? (Read before today is saved for this one.)
    var anotherToday = false
    for (day in settings.bigMoments.values) {
        if (day == today) {
            anotherToday = true
        }
    }

    // The first time: today is saved as its day, celebrated or not.
    services.store.updateSettings({ old -> withBigMomentToday(old, moment.key, today) })
    return !anotherToday
}

// The settings [old] with [today] as the day of the big moment saved under [key].
private fun withBigMomentToday(old: AppSettings, key: String, today: LocalDate): AppSettings {
    val moments = LinkedHashMap(old.bigMoments)
    moments[key] = today
    // "copy" makes new settings with the same fields, except the one named.
    return old.copy(bigMoments = moments)
}
