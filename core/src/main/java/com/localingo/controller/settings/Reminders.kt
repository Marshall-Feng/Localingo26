package com.localingo.controller.settings

// Reminders.kt
//
// What this file does: it holds the rules of the daily reminder: when it fires next (a plain function of the time,
// so daylight-saving days can be tried without a phone), setting the phone's alarm again, and whether the reminder
// should show at all today.
//
// How it fits: the phone's alarm and the notification are the app's (view/platform/AndroidNotifier.kt,
// ReminderReceiver.kt, BootReceiver.kt); they call these rules. Settings turns the reminder on and off
// (SettingsPresenter.setReminder); the time is kept in the settings (AppSettings.reminder).

import com.localingo.controller.core.Notifier
import com.localingo.model.app.AppStore
import com.localingo.model.app.dataSourceOn
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** The rules of the daily reminder. */
object Reminders {

    /**
     * The next moment the reminder at [time] is due, counted from [now]: today when [time] is still ahead, else
     * tomorrow. Exactly at [time] counts as passed (the alarm that just fired schedules the next day). The day is added
     * as a date and the time is put on it in the zone of [now], never as 24 hours, so the reminder stays at the same
     * clock time on a day with a daylight-saving change. A time that does not exist on that day (the clock jumps over
     * it) is moved forward by the length of the jump; a time that happens twice is the first one.
     */
    fun nextReminderAt(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        // isAfter is false for an equal moment, which is what makes "exactly now" mean tomorrow.
        if (today.isAfter(now)) {
            return today
        }
        return now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    }

    /**
     * Sets the daily alarm again from the time the learner chose in [store] (nothing when the reminder is off), through
     * [notifier]. The phone forgets alarms when it restarts and when the app is updated, and runs one at the old moment
     * when its time zone or clock changes, so the app asks again at every start and on each of those events. Setting
     * it again replaces the alarm that is there.
     */
    fun reschedule(store: AppStore, notifier: Notifier) {
        val time = store.settings.reminder
        if (time != null) {
            notifier.scheduleDaily(time)
        }
    }

    /**
     * True when the reminder should show on [today]: the first launch is done (there is a profile in [store]),
     * check-ins are on, the learner has not checked in today and did not say "Nothing today". A check-in that was
     * started earlier and is still open does not stop it: that is what the reminder is for.
     */
    fun shouldNotify(store: AppStore, today: LocalDate): Boolean {
        val profile = store.profile
        if (profile == null) {
            return false
        }
        if (!dataSourceOn(profile, "check_ins")) {
            return false
        }
        if (store.nothingDays.contains(today)) {
            return false
        }
        for (checkIn in store.checkIns) {
            if (checkIn.createdAt.toLocalDate() == today) {
                return false
            }
        }
        return true
    }
}
