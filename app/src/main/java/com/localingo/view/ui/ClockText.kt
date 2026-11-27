package com.localingo.view.ui

// ClockText.kt
//
// What this file does: it writes a time of day the way the phone's clock shows it: in 12 or 24 hours as the phone is
// set (Settings > System > Date and time), with the app language's own words and order for the rest ("8:30 PM",
// "8:30 p. m.", "下午8:30" in 12 hours; "20:30" in 24 hours). The language alone does not decide the hours: an English
// app on a phone set to 24 hours shows "20:30", as the phone's own clock does.
//
// How it fits: Settings shows the reminder's time with it (the line under Reminder and sound, and the reminder row);
// the time picker of the same setting asks the phone's 12 or 24 hours too (PreferenceSection), so both agree.

import android.content.Context
import android.text.format.DateFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** The time [time] as the phone's clock writes it, in the app language of [context]. */
fun clockText(context: Context, time: LocalTime): String {
    val locale = context.resources.configuration.locales[0]
    // The skeleton names the parts only (hours, minutes, and the AM or PM mark in 12 hours); the platform gives each
    // language's own pattern for them.
    var skeleton = "hma"
    if (DateFormat.is24HourFormat(context)) {
        skeleton = "Hm"
    }
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    return DateTimeFormatter.ofPattern(pattern, locale).format(time)
}
