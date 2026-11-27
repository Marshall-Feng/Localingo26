package com.localingo.controller.core

// Notifier.kt
//
// What this file does: it declares the phone's notifications as the plain-Kotlin code sees them: "Practice ready", the
// daily reminder, and the phone's permission to show them.
//
// How it fits: this is a port. The view (view/platform) fills it in with Android's notifications and alarms. The
// presenters of the check-in, the places and Settings call it. A notification's text never shows the learner's words,
// a place or a phrase: it says the same words every time. Every function is called on the main thread, and every
// callback is called on it too.

import java.time.LocalTime

/** Notifications. */
interface Notifier {

    /** Shows "Practice ready"; tapping it opens [route]. */
    fun practiceReady(route: Route)

    /** Schedules the daily "Time for a 2-minute check-in" at [time], every day, in place of an earlier schedule. */
    fun scheduleDaily(time: LocalTime)

    /** Cancels the daily notification. Does nothing when none is scheduled. */
    fun cancelDaily()

    /** True when the phone lets this app show notifications now. */
    fun canNotify(): Boolean

    /**
     * Asks the phone's question "Allow Localingo to send notifications?" (Android 13 and later), after the app said
     * why. [done] is called, on the main thread, with whether notifications are allowed now. When the question is not
     * needed, it is called at once.
     */
    fun askPermission(done: (Boolean) -> Unit)
}
