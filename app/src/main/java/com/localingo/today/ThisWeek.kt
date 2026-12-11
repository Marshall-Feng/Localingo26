package com.localingo.today

// ThisWeek.kt
//
// What this file does: it works out the seven days of this week, Monday first, and what each day holds: whether it is
// today, whether the learner checked in, and whether the learner used a phrase for real. A week starts on Monday
// whatever the phone's region says.
//
// How it fits: Today calls weekOf with today's date and the days it knows about, and the week strip (WeekStrip.kt)
// draws the result. Nothing is saved, so in a fresh demo no day has a check-in yet.

import java.time.LocalDate

/**
 * One day of the week strip: its [date], whether the learner checked in on it ([checkedIn]), used a phrase for real on
 * it ([used]), and whether it is [today].
 */
data class DayMark(
    val date: LocalDate,
    val checkedIn: Boolean,
    val used: Boolean,
    val today: Boolean,
)

/** The Monday of the week that [day] is in (the day itself on a Monday). */
fun mondayOf(day: LocalDate): LocalDate {
    // dayOfWeek.value is 1 for Monday up to 7 for Sunday.
    val daysSinceMonday: Long = (day.dayOfWeek.value - 1).toLong()
    return day.minusDays(daysSinceMonday)
}

/**
 * The seven days of the week that [today] is in, Monday first. [checkInDays] are the days with a check-in and
 * [useDays] the days with a real use of a phrase.
 */
fun weekOf(shown: LocalDate, today: LocalDate, checkInDays: Set<LocalDate>, useDays: Set<LocalDate>): List<DayMark> {
    val monday: LocalDate = mondayOf(shown)
    val days: ArrayList<DayMark> = ArrayList()
    for (offset in 0L..6L) {
        val day: LocalDate = monday.plusDays(offset)
        days.add(
            DayMark(
                date = day,
                checkedIn = checkInDays.contains(day),
                used = useDays.contains(day),
                today = day == today,
            )
        )
    }
    return days
}