package com.localingo.view.platform

// BootReceiver.kt
//
// What this file does: it schedules the daily reminder again when Android forgot it or it went wrong. Alarms are lost
// when the phone restarts and when the app is updated (or installed again from Android Studio), and an alarm is an
// absolute moment, so it fires at the old clock time after the phone changes time zone or the clock is set. This runs
// after BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIMEZONE_CHANGED and TIME_SET (all are on Android's list of broadcasts
// that a receiver in the manifest still gets) and puts the alarm back from the time saved in the settings. It does
// nothing when the reminder is off.
//
// How it fits: the manifest names this receiver for those four broadcasts. The rule is the Settings feature's
// (Reminders.reschedule); the app also does it at every start (App).

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.localingo.controller.settings.Reminders
import com.localingo.view.core.App

/** Puts the daily reminder's alarm back after a restart, an update or a change of the clock. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        // No services means a saved file could not be read: the learner sees that when the app is opened.
        val services = app.services
        if (services == null) {
            return
        }
        Reminders.reschedule(services.store, app.notifier)
    }
}
