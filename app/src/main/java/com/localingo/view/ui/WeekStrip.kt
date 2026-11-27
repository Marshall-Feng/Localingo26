package com.localingo.view.ui

// WeekStrip.kt
//
// What this file does: it draws the seven days of this week on Today, Monday first (Figma "Primary Interface"): each a
// letter over a 40 dp circle with the day's number. The circle's color says what the day holds: today is terracotta, a
// day with a real use of a phrase is yellow, a day with a check-in is the pale terracotta, any other day is white with
// a thin line. Every day also has a spoken description for the screen reader (the day's name and what happened), so the
// strip does not rest on color alone. The days are flat discs that open nothing: a tap
// that showed the same week again was a tap that did nothing useful. The strip draws what it is given and decides
// nothing.
//
// How it fits: Today's screen shows it with the days of weekOf (model/app/Week.kt); each day is ui_week_day.xml.

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.model.app.DayMark
import java.time.format.TextStyle
import java.util.Locale

/**
 * The week strip. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the attributes of
 * a layout).
 */
class WeekStrip @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    init {
        orientation = HORIZONTAL
    }

    /** Shows [days] (seven of them, from weekOf). The days are not buttons. */
    fun show(days: List<DayMark>) {
        removeAllViews()
        for (day in days) {
            val cell = LayoutInflater.from(context).inflate(R.layout.ui_week_day, this, false)
            val letter = cell.findViewById<TextView>(R.id.day_letter)
            val number = cell.findViewById<TextView>(R.id.day_number)

            // The narrow day name ("M", "T", ...) in the phone's language; today's is terracotta and bold.
            letter.text = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
            if (day.today) {
                letter.setTextColor(context.getColor(R.color.accent_strong))
                // Bold in the theme's own font (a null typeface would drop it).
                letter.setTypeface(letter.typeface, Typeface.BOLD)
            } else {
                letter.setTextColor(context.getColor(R.color.text_soft))
            }
            number.text = day.date.dayOfMonth.toString()

            // Today wins over the other marks; a real use wins over a check-in.
            if (day.today) {
                number.setBackgroundResource(R.drawable.bg_day_today)
            } else if (day.used) {
                number.setBackgroundResource(R.drawable.bg_day_used)
            } else if (day.checkedIn) {
                number.setBackgroundResource(R.drawable.bg_day_done)
            } else {
                number.setBackgroundResource(R.drawable.bg_day_none)
            }
            if (day.today) {
                number.setTextColor(context.getColor(R.color.on_accent))
            } else {
                number.setTextColor(context.getColor(R.color.text))
            }

            // The spoken description: a real use first, then a check-in, then today (the color of today does not say
            // what happened on it).
            var spoken = R.string.ui_day_nothing
            if (day.used) {
                spoken = R.string.ui_day_used
            } else if (day.checkedIn) {
                spoken = R.string.ui_day_checked_in
            } else if (day.today) {
                spoken = R.string.ui_day_today
            }
            val dayName = day.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
            cell.contentDescription = context.getString(spoken, dayName)

            addView(cell)
        }
    }
}
