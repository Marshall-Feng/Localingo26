package com.localingo.controller.place

// Places.kt
//
// What this file does: it reads the learner's places from the profile (the list daily_life.recurring_places) and lists
// the common kinds of place the app offers when the learner adds one. A place is a kind of place ("gym"), never an
// address and never a coordinate. These functions only read the profile: it is changed only through the learner's own
// edits (withPlace and withoutPlace in model/app/ProfileEdits.kt).
//
// How it fits: the place profile (PlaceProfilePresenter), the place practice (PlacePracticePresenter) and the arrival
// at a place (Arrivals.kt) use them. Other features use two of them: Today, Developer options and the practice chat
// list the places with placeTypes, and My data lists them with placeEntries.

import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.valueAtPath

/** The kinds of place offered as chips when the learner adds one. The learner may also write their own. */
val COMMON_PLACES: List<String> = listOf(
    "gym", "office", "school", "campus", "grocery store", "pharmacy", "restaurant", "cafe", "bank", "post office",
    "doctor's office",
)

/**
 * The place entries of [profile], as the model sees them, in the profile's order. An entry is kept only when it is a
 * JSON object with a text "type" that is not blank; anything else in the list is left out. The entries are the
 * profile's own objects, not copies: a caller must not change them.
 */
fun placeEntries(profile: Profile): List<JsonObject> {
    val entries = ArrayList<JsonObject>()
    val places = profile.json.valueAtPath("daily_life.recurring_places")
    // No list at that path (a profile without places): no entries.
    if (places !is List<*>) {
        return entries
    }
    for (item in places) {
        val entry = asJsonObjectOrNull(item)
        if (entry == null) {
            continue
        }
        val type = entry["type"]
        if (type is String && type.isNotBlank()) {
            entries.add(entry)
        }
    }
    return entries
}

/** The kinds of place [profile] lists, written as the profile writes them ("gym"), in order. */
fun placeTypes(profile: Profile): List<String> {
    val types = ArrayList<String>()
    for (entry in placeEntries(profile)) {
        // placeEntries keeps only entries whose type is a text, so this test is always true; it tells Kotlin the type.
        val type = entry["type"]
        if (type is String) {
            types.add(type)
        }
    }
    return types
}

/**
 * The entry of the kind of place [type] in [profile], or null when the profile has none. The comparison ignores the
 * case and the spaces at both ends ("Gym " finds "gym"); the first entry that matches wins.
 */
fun placeEntry(profile: Profile, type: String): JsonObject? {
    val wanted = type.trim()
    for (entry in placeEntries(profile)) {
        val entryType = entry["type"]
        if (entryType is String && entryType.trim().equals(wanted, ignoreCase = true)) {
            return entry
        }
    }
    return null
}

/**
 * What the learner may do at the place of [entry]: its list "typical_interactions", or, when that has no text, its
 * list "activities", or else nothing (the place practice then offers one general choice). Blank texts and values that
 * are not texts are left out.
 */
fun interactionsOf(entry: JsonObject): List<String> {
    val interactions = textsOf(entry, "typical_interactions")
    if (interactions.isNotEmpty()) {
        return interactions
    }
    return textsOf(entry, "activities")
}

// The texts that are not blank in the list [key] of [entry], in order; an empty list when there is no such list.
private fun textsOf(entry: JsonObject, key: String): List<String> {
    val texts = ArrayList<String>()
    val list = entry[key]
    if (list !is List<*>) {
        return texts
    }
    for (item in list) {
        if (item is String && item.isNotBlank()) {
            texts.add(item)
        }
    }
    return texts
}
