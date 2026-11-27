package com.localingo.view.platform

// AndroidNotifier.kt
//
// What this file does: it shows the app's notifications and sets the daily alarm. "Practice ready" and "Time for a
// 2-minute check-in" say only that, and tapping one opens the screen (a route key travels inside the tap, never in the
// text): a notification never shows the learner's words, a place or a phrase. The phone's permission to show
// notifications (Android 13 and later) is asked once, by the place profile or by the reminder, after the screen said
// why. The daily reminder is an inexact alarm that ReminderReceiver answers.
//
// How it fits: this fills in the controller's Notifier port. The view's App makes one; the main window (MainActivity)
// sets activity and passes the answer to the permission question to permissionResult; ReminderReceiver calls
// showReminder; the time of the next reminder is the Settings feature's rule (Reminders.nextReminderAt).

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import com.localingo.R
import com.localingo.controller.core.CheckInMode
import com.localingo.controller.core.Notifier
import com.localingo.controller.core.Route
import com.localingo.controller.settings.Reminders
import com.localingo.view.core.AppLanguage
import com.localingo.view.core.NOTIFICATION_ENTRY
import java.time.LocalTime
import java.time.ZonedDateTime

// The two channels (the learner can switch each off in the phone's settings).
private const val CHANNEL_PRACTICE: String = "practice"
private const val CHANNEL_REMINDERS: String = "reminders"

// The number that names our permission request, so its answer can be told from another one.
private const val PERMISSION_REQUEST: Int = 4712

// The alarm may fire anywhere in the 15 minutes after the chosen time. A window this long is an inexact alarm, which
// needs no permission for exact alarms (the phone can then save battery by batching alarms).
private const val REMINDER_WINDOW_MS: Long = 15 * 60 * 1000L

/**
 * The phone's notifications. [app] is the application's context; [language] gives the app language now ("en", "es",
 * "zh"), so every word is made in it when it is shown, also when it is the alarm that starts the process.
 */
class AndroidNotifier(private val app: Context, private val language: () -> String) : Notifier {

    /**
     * The window that is in front, set by MainActivity: the permission question is asked through it. Null when no
     * window is.
     */
    var activity: Activity? = null

    // The function waiting for the answer to the permission question, or null.
    private var pending: ((Boolean) -> Unit)? = null

    // The phone's notification and alarm services. Their type is left to the compiler on purpose: Android's own
    // (NotificationManager, AlarmManager), which is never missing on a phone, so the code does not test it.
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val alarms = app.getSystemService(AlarmManager::class.java)

    init {
        refreshChannels()
    }

    // A context whose words are in the app language (AppLanguage), made again at each use because the language may
    // have changed.
    private fun words(): Context {
        return AppLanguage.wrap(app, language())
    }

    /**
     * Makes the two channels, or updates their names to the app language. The channels are what the learner switches
     * off in the phone's settings; their names are string resources. Creating a channel that exists only changes its
     * name, so this is called again when the app language may have changed.
     */
    fun refreshChannels() {
        val words = words()
        val practice = NotificationChannel(
            CHANNEL_PRACTICE,
            words.getString(R.string.notification_channel_practice),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannel(practice)
        val reminders = NotificationChannel(
            CHANNEL_REMINDERS,
            words.getString(R.string.notification_channel_reminders),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannel(reminders)
    }

    override fun practiceReady(route: Route) {
        show(CHANNEL_PRACTICE, route, R.string.app_name, R.string.notification_practice_ready)
    }

    /**
     * Shows "Time for a 2-minute check-in"; tapping it opens the check-in. Called by ReminderReceiver when the alarm
     * fires.
     */
    fun showReminder() {
        show(CHANNEL_REMINDERS, Route.CheckIn(CheckInMode.TYPE), R.string.notification_reminder_title,
            R.string.notification_reminder)
    }

    // Shows a notification on [channel] with the fixed [title] and the fixed [text] (string resources), and Gallito's
    // head as the large icon; tapping it opens the main window with the key of [route] (the same extra the debug link
    // uses). The words are the same every time, so they say nothing about the learner.
    private fun show(channel: String, route: Route, title: Int, text: Int) {
        val words = words()
        // The tap starts the notification entry (a non-exported alias of MainActivity): only through it does a release
        // build take the route.
        val open = Intent()
        open.setClassName(app, NOTIFICATION_ENTRY)
        open.putExtra("route", route.key)
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // The route key's hash code names the notification and its tap, so one route has one notification.
        val tap = PendingIntent.getActivity(app, route.key.hashCode(), open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // A "builder" collects the parts of the notification one call at a time and makes it at the end (build).
        val builder = Notification.Builder(app, channel)
        builder.setSmallIcon(R.drawable.ic_notification)
        builder.setLargeIcon(Icon.createWithResource(app, R.drawable.ic_notification_large))
        builder.setContentTitle(words.getString(title))
        builder.setContentText(words.getString(text))
        builder.setContentIntent(tap)
        builder.setAutoCancel(true)
        manager.notify(route.key.hashCode(), builder.build())
    }

    // The alarm's intent. The same one is made again to cancel the alarm: Android finds the alarm by its intent.
    private fun alarmIntent(): PendingIntent {
        return PendingIntent.getBroadcast(app, 0, Intent(app, ReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    override fun scheduleDaily(time: LocalTime) {
        // The next moment at that clock time, by the phone's own time zone. RTC_WAKEUP wakes the phone for it;
        // setWindow replaces an alarm that is already scheduled with the same intent.
        val at = Reminders.nextReminderAt(ZonedDateTime.now(), time)
        alarms.setWindow(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), REMINDER_WINDOW_MS, alarmIntent())
    }

    override fun cancelDaily() {
        alarms.cancel(alarmIntent())
    }

    override fun canNotify(): Boolean {
        return manager.areNotificationsEnabled()
    }

    override fun askPermission(done: (Boolean) -> Unit) {
        val window = activity
        // With no window, or when the permission is granted already (it always is below Android 13), there is nothing
        // to ask.
        if (window == null ||
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            done(canNotify())
            return
        }
        pending = done
        window.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), PERMISSION_REQUEST)
    }

    /**
     * MainActivity passes the learner's answer to the permission question here: [requestCode] names the request and
     * [granted] says whether the learner allowed it.
     */
    fun permissionResult(requestCode: Int, granted: Boolean) {
        if (requestCode != PERMISSION_REQUEST) {
            return
        }
        val done = pending
        if (done == null) {
            return
        }
        pending = null
        done(granted && canNotify())
    }
}
