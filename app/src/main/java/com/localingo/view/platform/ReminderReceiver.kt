package com.localingo.view.platform

// ReminderReceiver.kt
//
// What this file does: the daily reminder's alarm arrives here, even when the app is not running (Android starts the
// app's process for it). It shows "Time for a 2-minute check-in" unless the learner already checked in today, said
// "Nothing today" or turned check-ins off (Reminders.shouldNotify), and it always schedules the next day, so the
// reminder goes on until the learner turns it off.
//
// How it fits: AndroidNotifier sets the alarm with this receiver as its target; the manifest names the receiver.

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.localingo.controller.settings.Reminders
import com.localingo.view.core.App

/** Shows the daily reminder when it is due, and sets the alarm for the next day. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        // No services means a saved file could not be read: the learner sees that when they open the app, and there is
        // no time to read.
        val services = app.services
        if (services == null) {
            return
        }
        // The reminder was turned off after the alarm was set: nothing to show and nothing to schedule.
        val time = services.store.settings.reminder
        if (time == null) {
            return
        }
        if (Reminders.shouldNotify(services.store, services.today())) {
            app.notifier.showReminder()
        }
        app.notifier.scheduleDaily(time)
    }
}
