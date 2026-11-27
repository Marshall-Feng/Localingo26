package com.localingo.model.app

// Suggestions.kt
//
// What this file does: it makes the chips under the check-in box ("Anything you want to say on your next
// conversation?"). Each one is a short label taken word for word from the learner's own profile: an event that is
// coming, a goal, a role, a place. No model is called and nothing is invented, so a learner with an empty profile gets
// no suggestion and one with a full profile gets the things they said matter to them.
//
// How it fits: the check-in presenter calls suggestionsFor when the check-in page opens.

import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.valueAtPath
import java.time.LocalDate
import java.time.format.DateTimeParseException

// How many days ahead an upcoming event still counts as "coming up".
private const val EVENT_DAYS: Long = 7L

// The order of a goal's priority in the field guide, the most important first. A goal without a known priority comes
// last.
private val PRIORITY_ORDER: List<String> = listOf("high", "medium", "low")

// An event of the next days: its [date] and its [label].
private class ComingEvent(val date: LocalDate, val label: String)

/**
 * Up to [max] suggestions for [today], from the profile [background], in this order:
 * - the events of daily_life.upcoming_events in the next 7 days (today included), soonest first;
 * - the goals of target_language.goals, high priority first;
 * - the roles of identity.roles;
 * - the places of daily_life.recurring_places, most visited first.
 * Each is the text the profile has (its event, goal, role or place type). A label that was already suggested (ignoring
 * case) is not suggested again. An entry with no text, or an event whose date is not a full date (for example
 * "2027-06"), is skipped. The sorts keep entries that are equal in their order.
 */
fun suggestionsFor(background: Profile, today: LocalDate, max: Int = 3): List<String> {
    // The events of the next 7 days, soonest first.
    val events = ArrayList<ComingEvent>()
    for (event in objectsAt(background, "daily_life.upcoming_events")) {
        val label = textOf(event, "event")
        val dateText = textOf(event, "date")
        if (label == null || dateText == null) {
            continue
        }
        val date: LocalDate
        try {
            date = LocalDate.parse(dateText)
        } catch (problem: DateTimeParseException) {
            continue
        }
        if (date < today || date > today.plusDays(EVENT_DAYS)) {
            continue
        }
        events.add(ComingEvent(date, label))
    }
    events.sortBy { event -> event.date }

    // The goals, the most important priority first.
    val goalEntries = ArrayList(objectsAt(background, "target_language.goals"))
    goalEntries.sortBy { goal -> priorityRank(goal) }

    // The places, the most visited first. A whole number of visits is a Long, a fraction a Double; a missing count is 0.
    val placeEntries = ArrayList(objectsAt(background, "daily_life.recurring_places"))
    placeEntries.sortByDescending { place -> visitsOf(place) }

    // Every label in order, then each one kept only the first time it is met (ignoring case).
    val labels = ArrayList<String>()
    for (event in events) {
        labels.add(event.label)
    }
    for (goal in goalEntries) {
        addText(labels, textOf(goal, "goal"))
    }
    for (role in objectsAt(background, "identity.roles")) {
        addText(labels, textOf(role, "role"))
    }
    for (place in placeEntries) {
        addText(labels, textOf(place, "type"))
    }
    val seen = HashSet<String>()
    val result = ArrayList<String>()
    for (label in labels) {
        // "add" gives true only the first time a label (in lower case) is met.
        if (seen.add(label.lowercase()) && result.size < max) {
            result.add(label)
        }
    }
    return result
}

// Adds [text] to [labels] when there is one.
private fun addText(labels: MutableList<String>, text: String?) {
    if (text != null) {
        labels.add(text)
    }
}

// The place of a goal's priority in PRIORITY_ORDER; a missing or unknown priority sorts last.
private fun priorityRank(goal: Map<*, *>): Int {
    val rank = PRIORITY_ORDER.indexOf(textOf(goal, "priority"))
    if (rank < 0) {
        return PRIORITY_ORDER.size
    }
    return rank
}

// The visits a week of a place, or 0 when it does not say.
private fun visitsOf(place: Map<*, *>): Double {
    val visits = place["visits_per_week"]
    if (visits is Number) {
        return visits.toDouble()
    }
    return 0.0
}

// The entries of the list at [path] that are objects (anything else in the list is skipped).
private fun objectsAt(background: Profile, path: String): List<Map<*, *>> {
    val result = ArrayList<Map<*, *>>()
    val list = background.json.valueAtPath(path)
    if (list !is List<*>) {
        return result
    }
    for (entry in list) {
        if (entry is Map<*, *>) {
            result.add(entry)
        }
    }
    return result
}

// The text of [key] in [entry], trimmed, or null when it is missing, not a string, or blank.
private fun textOf(entry: Map<*, *>, key: String): String? {
    val value = entry[key]
    if (value !is String) {
        return null
    }
    val trimmed = value.trim()
    if (trimmed.isEmpty()) {
        return null
    }
    return trimmed
}
