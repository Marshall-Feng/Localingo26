package com.localingo.model.app

// Week.kt
//
// What this file does: it works out the learner's week and their real uses of phrases: the seven days of the week for
// the dots on the Today screen (which days had a check-in or "Nothing today", and which days a phrase was used in real
// life), the days and the phrases of the real uses, and how often a phrase was used.
//
// How it fits: Today, Review and the removal of a check-in call these. They are pure functions of dates and
// of the profile: the caller says which days are which, so nothing here reads a file or a clock.

import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.normalizeText
import com.localingo.ai.framework.valueAtPath
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * One day of the week strip: its [date]; [checkedIn]: the learner made a check-in that day or said "Nothing today";
 * [used]: the learner used a phrase in real life that day (a real-world win); [today]: this is the day it is now.
 */
data class DayMark(val date: LocalDate, val checkedIn: Boolean, val used: Boolean, val today: Boolean)

/** One real use of a phrase, read from history.real_world_wins: its [phrase] and its [date]. */
private class RealUse(val phrase: String, val date: LocalDate)

/**
 * The Monday of the week that [day] is in (the day itself on a Monday). A week starts on Monday whatever the phone's
 * region says, so the strip, the week's phrases and the export's summary all count the same weeks.
 */
fun mondayOf(day: LocalDate): LocalDate {
    // dayOfWeek.value is 1 for Monday up to 7 for Sunday.
    return day.minusDays((day.dayOfWeek.value - 1).toLong())
}

/**
 * The seven days of the week that [today] is in, Monday first, each marked from the three sets of days the caller gives:
 * [checkInDays] (days with a check-in), [nothingDays] (days the learner said "Nothing today") and [winDays] (days with a
 * real-world win). A day in either of the first two sets is "checked in". Dates outside the week are ignored.
 */
fun weekOf(
    today: LocalDate,
    checkInDays: Set<LocalDate>,
    nothingDays: Set<LocalDate>,
    winDays: Set<LocalDate>,
): List<DayMark> {
    val monday = mondayOf(today)
    val days = ArrayList<DayMark>()
    for (offset in 0L..6L) {
        val day = monday.plusDays(offset)
        val checkedIn = day in checkInDays || day in nothingDays
        days.add(DayMark(day, checkedIn, day in winDays, day == today))
    }
    return days
}

/**
 * The days on which the learner used a phrase in real life: the dates of history.real_world_wins. An entry without a
 * date, or with one that is not a date, is skipped, so a profile edited by hand never fails here.
 */
fun winDaysOf(background: Profile): Set<LocalDate> {
    val days = LinkedHashSet<LocalDate>()
    val wins = background.json.valueAtPath("history.real_world_wins")
    if (wins !is List<*>) {
        return days
    }
    for (win in wins) {
        if (win !is Map<*, *>) {
            continue
        }
        val date = parseDateOrNull(win["date"])
        if (date != null) {
            days.add(date)
        }
    }
    return days
}

/**
 * The phrases the learner used in real life on or after [from] (the phrase of each entry of history.real_world_wins
 * with a date from then on), in the form normalizeText gives, so a comparison ignores case, the way an accent is
 * composed, and punctuation. An entry without a phrase or a usable date is skipped.
 */
fun usedPhrasesSince(background: Profile, from: LocalDate): Set<String> {
    val phrases = LinkedHashSet<String>()
    for (use in realUsesOf(background)) {
        if (use.date >= from) {
            phrases.add(normalizeText(use.phrase))
        }
    }
    return phrases
}

/**
 * The positions (counted from 0, in history.real_world_wins) of the real uses of any of [texts] on or after [from]: the
 * wins whose phrase is one of [texts] (compared with normalizeText) and whose date is not before [from]. A deleted
 * check-in uses this to find the real uses of its phrases ([from] is the day of the check-in: an earlier use of the same
 * words was not about this check-in). An entry without a phrase or a usable date is skipped.
 */
fun winIndexesFor(background: Profile, texts: Collection<String>, from: LocalDate): List<Int> {
    val wanted = comparableTexts(texts)
    val indexes = ArrayList<Int>()
    val wins = background.json.valueAtPath("history.real_world_wins")
    if (wins !is List<*>) {
        return indexes
    }
    for (index in wins.indices) {
        val use = realUseOf(wins[index])
        if (use != null && use.date >= from && normalizeText(use.phrase) in wanted) {
            indexes.add(index)
        }
    }
    return indexes
}

/**
 * How many times the learner used a phrase in real life: the entries of history.real_world_wins whose phrase is one of
 * [texts], compared with normalizeText (case, the way an accent is composed, and punctuation do not matter). A phrase
 * with several ways of saying it passes all of them. An entry without a phrase is skipped (its date does not matter).
 */
fun timesUsed(background: Profile, texts: Collection<String>): Int {
    val wanted = comparableTexts(texts)
    val wins = background.json.valueAtPath("history.real_world_wins")
    if (wins !is List<*>) {
        return 0
    }
    var count = 0
    for (win in wins) {
        if (win is Map<*, *>) {
            val phrase = win["phrase"]
            if (phrase is String && normalizeText(phrase) in wanted) {
                count = count + 1
            }
        }
    }
    return count
}

// [texts] in comparable form, without the empty ones.
private fun comparableTexts(texts: Collection<String>): Set<String> {
    val result = HashSet<String>()
    for (text in texts) {
        val normalized = normalizeText(text)
        if (normalized.isNotEmpty()) {
            result.add(normalized)
        }
    }
    return result
}

/**
 * How many times the learner used a phrase in real life in the week that starts on [monday], in [background] (one
 * language's profile): the entries of history.real_world_wins dated that week.
 */
fun realUsesInWeek(background: Profile, monday: LocalDate): Int {
    val nextMonday = monday.plusDays(7)
    var count = 0
    for (use in realUsesOf(background)) {
        if (use.date >= monday && use.date < nextMonday) {
            count = count + 1
        }
    }
    return count
}

// The real uses of history.real_world_wins that have a phrase and a usable date, in order.
private fun realUsesOf(background: Profile): List<RealUse> {
    val uses = ArrayList<RealUse>()
    val wins = background.json.valueAtPath("history.real_world_wins")
    if (wins !is List<*>) {
        return uses
    }
    for (win in wins) {
        val use = realUseOf(win)
        if (use != null) {
            uses.add(use)
        }
    }
    return uses
}

// One entry of history.real_world_wins as a real use, or null when it is not an object with a text phrase and a date.
private fun realUseOf(win: Any?): RealUse? {
    if (win !is Map<*, *>) {
        return null
    }
    val phrase = win["phrase"]
    if (phrase !is String) {
        return null
    }
    val date = parseDateOrNull(win["date"])
    if (date == null) {
        return null
    }
    return RealUse(phrase, date)
}

// [value] as a date when it is a text like, else null.
private fun parseDateOrNull(value: Any?): LocalDate? {
    if (value !is String) {
        return null
    }
    try {
        return LocalDate.parse(value)
    } catch (problem: DateTimeParseException) {
        return null
    }
}
