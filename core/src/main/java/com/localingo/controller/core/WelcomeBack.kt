package com.localingo.controller.core

// WelcomeBack.kt
//
// What this file does: it decides when Gallito welcomes the learner back: when the app comes back after it was out of sight for at least 4 hours, at most once a day, and
// never on the first start (the first launch has its own welcome). The day of the last welcome is saved in the
// settings (AppSettings.reactionDays, under "welcome_back"). It is only a hello: nothing counts the time away, and
// nothing is said about it.
//
// How it fits: MainActivity notes when its window went out of sight and asks welcomeBackNow when it comes back; when it
// gives back true, it asks Gallito's layer for the welcome. Nothing here draws or plays anything.

import com.localingo.model.app.AppSettings
import java.time.LocalDate

/** How long the app must have been out of sight before Gallito welcomes the learner back, in milliseconds (4 hours). */
const val WELCOME_BACK_AFTER_MS: Long = 4L * 60L * 60L * 1000L

// The name the settings keep the day of the last welcome under.
private const val WELCOME_BACK: String = "welcome_back"

/**
 * True when Gallito welcomes the learner back now, with the app's [services]: the app was out of sight for [awayMs]
 * milliseconds (null when it was never left before: the first start), the learner has finished the first launch, and
 * no welcome came today. When it gives back true, today is saved, so the welcome comes once a day.
 */
fun welcomeBackNow(services: AppServices, awayMs: Long?): Boolean {
    val store = services.store
    if (awayMs == null || awayMs < WELCOME_BACK_AFTER_MS) {
        return false
    }
    // The first launch has its own welcome (Gallito drops in and waves).
    if (!store.settings.onboarded) {
        return false
    }
    // Once a day.
    val today = services.today()
    if (store.settings.reactionDays[WELCOME_BACK] == today) {
        return false
    }
    store.updateSettings({ old -> withWelcomeDay(old, today) })
    return true
}

// The settings [old] with [today] as the day of the last welcome.
private fun withWelcomeDay(old: AppSettings, today: LocalDate): AppSettings {
    val days = LinkedHashMap(old.reactionDays)
    days[WELCOME_BACK] = today
    // "copy" makes new settings with the same fields, except the one named.
    return old.copy(reactionDays = days)
}
