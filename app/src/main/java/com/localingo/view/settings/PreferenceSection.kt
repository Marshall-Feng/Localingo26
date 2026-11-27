package com.localingo.view.settings

// PreferenceSection.kt
//
// What this file does: it draws the preferences of Settings: the daily reminder (a row that opens the phone's time
// picker, one line about notifications, and a button that turns it off), quiet mode, vibration and Hear it slower. It
// is the page "Reminder and sound" of Settings. The language of the app's own words is on the page Languages
// (AppLanguageSection).
//
// How it fits: SettingsScreen makes it with the screen's SettingsActions. Its views are in settings_preferences.xml,
// inside settings_screen.xml.

import android.app.TimePickerDialog
import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsState
import com.localingo.view.ui.ItemRow
import com.localingo.view.ui.SwitchRow
import com.localingo.view.ui.clockText
import java.time.LocalTime

/** The preferences. */
class PreferenceSection(root: View, context: Context, actions: SettingsActions) :
    SettingsSection(root, context, actions) {

    private val reminder: ItemRow = root.findViewById(R.id.settings_reminder)
    private val reminderNote: TextView = root.findViewById(R.id.settings_reminder_note)
    private val reminderOff: View = root.findViewById(R.id.settings_reminder_off)
    private val quiet: SwitchRow = root.findViewById(R.id.settings_quiet)
    private val vibration: SwitchRow = root.findViewById(R.id.settings_vibration)
    private val hearSlower: SwitchRow = root.findViewById(R.id.settings_hear_slower)

    // The state last drawn, which the dialogs start from (purely visual memory: the presenter owns the data).
    private var shown: SettingsState? = null

    init {
        reminder.setOnTap(true, { pickTime() })
        reminderOff.setOnClickListener({ actions.turnReminderOff() })
    }

    override fun render(state: SettingsState) {
        shown = state
        renderReminder(state)
        quiet.show(
            context.getString(R.string.settings_quiet_title),
            context.getString(R.string.settings_quiet_description),
            state.quietMode,
            { on -> actions.setQuietMode(on) },
        )
        vibration.show(
            context.getString(R.string.settings_vibration_title),
            context.getString(R.string.settings_vibration_description),
            state.vibration,
            { on -> actions.setVibration(on) },
        )
        hearSlower.show(
            context.getString(R.string.settings_hear_slower_title),
            context.getString(R.string.settings_hear_slower_description),
            state.hearItSlower,
            { on -> actions.setHearItSlower(on) },
        )
    }

    // The reminder's time (or "off"), the button to turn it off, and one line: why notifications are asked for, or
    // that they are off.
    private fun renderReminder(state: SettingsState) {
        val time = state.reminder
        val words: String
        if (time == null) {
            words = context.getString(R.string.settings_reminder_none)
        } else {
            // The time as the phone's clock writes it: its 12 or 24 hours, the app language's words ("8:30 PM", "20:30").
            val clock = clockText(context, time)
            words = context.getString(R.string.settings_reminder_on, clock)
        }
        reminder.show(words, null, null, null, null)
        if (time == null) {
            reminderOff.visibility = View.GONE
        } else {
            reminderOff.visibility = View.VISIBLE
        }
        // The line is for a learner who has not set a time yet (why notifications are asked for); once a time is set,
        // the line appears only to say that notifications cannot show.
        if (time == null || state.notificationsOff) {
            reminderNote.visibility = View.VISIBLE
        } else {
            reminderNote.visibility = View.GONE
        }
        if (state.notificationsOff) {
            reminderNote.text = context.getString(R.string.settings_reminder_blocked)
        } else {
            reminderNote.text = context.getString(R.string.settings_reminder_why)
        }
    }

    // The phone's own time picker, started at the time now set (else 8 PM). The 24-hour or 12-hour clock follows the
    // phone.
    private fun pickTime() {
        var start = LocalTime.of(20, 0)
        val state = shown
        if (state != null) {
            val saved = state.reminder
            if (saved != null) {
                start = saved
            }
        }
        // The picker gives the view, the hour and the minute; the view is not needed ("_").
        val dialog = TimePickerDialog(
            context,
            { _, hour, minute -> actions.setReminder(LocalTime.of(hour, minute)) },
            start.hour,
            start.minute,
            DateFormat.is24HourFormat(context),
        )
        dialog.show()
        // The framework's picker writes the title of its keyboard mode ("Set time") in white, which is right on its own
        // dark header and not on ours. The title is found by the framework's own name for it (0: this phone's picker
        // has no such view, and the title keeps its color).
        val titleId = Resources.getSystem().getIdentifier("input_header", "id", "android")
        if (titleId != 0) {
            val title: TextView? = dialog.findViewById(titleId)
            if (title != null) {
                title.setTextColor(context.getColor(R.color.text))
            }
        }
    }
}
