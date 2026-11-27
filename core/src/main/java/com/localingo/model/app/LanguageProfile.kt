package com.localingo.model.app

// LanguageProfile.kt
//
// What this file does: it makes the one profile the AI module reads from the app's saved data, and cuts a changed
// profile back into it. The app saves a learner's profile in two kinds of file: a shared part (who the learner is,
// places, preferences: profile.json) and one part for each language (its target_language, and its history of sessions
// and real uses: languages/<key>.json). The AI module reads one ordinary Profile with one target_language, so the app
// builds that "view" for the language it asks about (composeView) and cuts a changed view back into its two kinds of
// part (splitView). The AI module and its prompts therefore never see another language's data.
//
// A view is cut by path: target_language and the two lists history.sessions and history.real_world_wins go to the
// language; everything else (meta, identity, languages, daily_life, social, learning_preferences, a key nobody knows)
// stays shared.
//
// Deleting a session needs the sessions of every language (an item that a Portuguese session also added must stay when
// a Spanish session is deleted), so removalView and settleRemoval do that work on parts and give the parts back.
//
// How it fits: the store (AppStore.kt) calls these functions; nothing else needs to. All of them are pure: they copy
// what they are given and never change it.

import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.asJsonListOrNull
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.deepCopy
import com.localingo.ai.framework.deepCopyObject
import com.localingo.ai.framework.valueAtPath

// The two lists of the history that belong to one language; every other key of "history" stays in the shared part.
private val LANGUAGE_HISTORY: List<String> = listOf("sessions", "real_world_wins")

// Every item that a language's profile update adds under target_language has a path that starts with this.
private const val TARGET_PREFIX: String = "target_language."

// The two lists of a session entry that record what it added (background_changes) and proposed (background_confirmed).
private val SESSION_RECORD_LISTS: List<String> = listOf("background_changes", "background_confirmed")

/**
 * A profile view cut in two. [shared] is the shared part as it goes into profile.json (the profile without
 * target_language and without the two history lists of a language). [language] is the language's own part as it goes
 * into languages/<key>.json, without the "dialect_asked" flag (a view does not know it): "target_language", and
 * "history" when it holds a session or a real use.
 */
class ProfileParts(val shared: JsonObject, val language: JsonObject)

/**
 * Cuts [view] into the shared part and the language's part (see the top of the file). The view is not changed. A view
 * that holds neither of the two history lists gives a language part with no "history", and a shared part whose
 * "history" is kept only when it holds some other key.
 */
fun splitView(view: Profile): ProfileParts {
    val shared = deepCopyObject(view.json)
    val language: JsonObject = LinkedHashMap()
    language["target_language"] = shared.remove("target_language")
    val history = asJsonObjectOrNull(shared["history"])
    if (history != null) {
        val own: JsonObject = LinkedHashMap()
        for (name in LANGUAGE_HISTORY) {
            // "remove" gives the list and takes it out of the shared copy in one step; a missing list gives null.
            val list = history.remove(name)
            if (list != null) {
                own[name] = list
            }
        }
        if (own.isNotEmpty()) {
            language["history"] = own
        }
        // An object with nothing left in it is not kept in the shared part.
        if (history.isEmpty()) {
            shared.remove("history")
        }
    }
    return ProfileParts(shared, language)
}

/**
 * The profile the AI module sees for one language: a copy of the [shared] part with the language's target_language put
 * in (right after "languages", where a profile reads it, or at the end when there is no "languages"), and its history
 * lists put into "history". [language] is the content of a languages/<key>.json file; its "dialect_asked" flag is not
 * part of the view. Throws IllegalArgumentException (from Profile) when the result has no target language.
 */
fun composeView(shared: JsonObject, language: JsonObject): Profile {
    val root: JsonObject = LinkedHashMap()
    var placed = false
    for (entry in shared.entries) {
        root[entry.key] = deepCopy(entry.value)
        if (entry.key == "languages") {
            root["target_language"] = deepCopy(language["target_language"])
            placed = true
        }
    }
    if (!placed) {
        root["target_language"] = deepCopy(language["target_language"])
    }
    val own = language["history"]
    if (own is Map<*, *>) {
        // The shared part may hold other keys of "history"; the language's lists are added to them.
        var history = asJsonObjectOrNull(root["history"])
        if (history == null) {
            history = LinkedHashMap()
            root["history"] = history
        }
        for (entry in own.entries) {
            history[entry.key as String] = deepCopy(entry.value)
        }
    }
    return Profile(root)
}

// ----- Deleting a session across languages -----

/**
 * What removeSession (of the AI module) works on, and how many of its sessions are the language's own. [view] is the
 * language's view with its own sessions first and then the sessions of every other language. Each of those other
 * sessions has the records of its two lists that are about an item of its own target_language left out: such an item
 * is not in this view, and only the other languages' shared items (an interest, a place) count as "another session also
 * added it".
 */
class Removal(val view: Profile, val ownSessions: Int)

// The sessions of a language part that are objects, in order (an entry that is not an object is not a session).
private fun sessionsOf(language: JsonObject): List<Map<*, *>> {
    val result = ArrayList<Map<*, *>>()
    val history = language["history"]
    if (history !is Map<*, *>) {
        return result
    }
    val sessions = history["sessions"]
    if (sessions !is List<*>) {
        return result
    }
    for (entry in sessions) {
        if (entry is Map<*, *>) {
            result.add(entry)
        }
    }
    return result
}

// True when [record], a {path, value, evidence} of background_changes or background_confirmed, is about the
// target_language.
private fun isAboutTarget(record: Any?): Boolean {
    if (record !is Map<*, *>) {
        return false
    }
    val path = record["path"]
    return path is String && path.startsWith(TARGET_PREFIX)
}

// A full copy of a session entry [entry] (an object of the profile JSON), as a JSON object.
private fun copyOfEntry(entry: Map<*, *>): JsonObject {
    return asJsonObjectOrNull(deepCopy(entry)) as JsonObject
}

// A copy of [session] (of another language) without the records about its target_language.
private fun forRemoval(session: Map<*, *>): JsonObject {
    val copy = copyOfEntry(session)
    for (field in SESSION_RECORD_LISTS) {
        val list = asJsonListOrNull(copy[field])
        if (list != null) {
            val iterator = list.iterator()
            while (iterator.hasNext()) {
                if (isAboutTarget(iterator.next())) {
                    iterator.remove()
                }
            }
        }
    }
    return copy
}

/**
 * The view for deleting a session of the language whose part is [own] (see Removal). [shared] is the shared part and
 * [others] the parts of the other languages. Nothing given is changed.
 */
fun removalView(shared: JsonObject, own: JsonObject, others: List<JsonObject>): Removal {
    val view = composeView(shared, own)
    var history = asJsonObjectOrNull(view.json["history"])
    if (history == null) {
        history = LinkedHashMap()
        view.json["history"] = history
    }
    var sessions = asJsonListOrNull(history["sessions"])
    if (sessions == null) {
        sessions = ArrayList()
        history["sessions"] = sessions
    }
    val ownCount = sessions.size
    for (other in others) {
        for (session in sessionsOf(other)) {
            sessions.add(forRemoval(session))
        }
    }
    return Removal(view, ownCount)
}

/**
 * The parts after a session was deleted. [shared] and [own] are the new shared part and the language's new part (it keeps
 * the "dialect_asked" flag of the old one). [others] are the other languages' parts, each the very same object as before
 * when nothing changed in it. (A session of another language changes when it confirmed an item that the deleted session
 * added: the item is handed over to it; see removeSession in the AI module.)
 */
class Settled(val shared: JsonObject, val own: JsonObject, val others: List<JsonObject>)

/**
 * Puts the [result] of removeSession on removal.view back into parts. [own] is the language's part and [others] the
 * other languages' parts as they were before; none is changed. The first (ownSessions - 1) sessions of the result are
 * the language's own (one of them was deleted), and the rest are the other languages' sessions in the order
 * removalView put them in.
 */
fun settleRemoval(result: Profile, removal: Removal, own: JsonObject, others: List<JsonObject>): Settled {
    val view = deepCopyObject(result.json)
    val history = asJsonObjectOrNull(view["history"]) as JsonObject
    val all = asJsonListOrNull(history["sessions"]) as MutableList<Any?>
    // The language's own sessions are the first ones; the others are put back below, one language at a time.
    val ownKept = ArrayList<Any?>()
    for (index in 0 until minOf(removal.ownSessions - 1, all.size)) {
        ownKept.add(all[index])
    }
    history["sessions"] = ownKept
    val parts = splitView(Profile(view))
    val newOwn = deepCopyObject(own)
    newOwn["target_language"] = parts.language["target_language"]
    // The history of the view is the language's: its lists replace the old ones (a list that is no longer there goes).
    if (parts.language["history"] != null) {
        newOwn["history"] = parts.language["history"]
    } else {
        newOwn.remove("history")
    }

    // The other languages, each with its sessions taken back from the result in order.
    var cursor = removal.ownSessions - 1
    val newOthers = ArrayList<JsonObject>()
    for (other in others) {
        val otherHistory = other["history"]
        var original: List<*>? = null
        if (otherHistory is Map<*, *>) {
            val sessions = otherHistory["sessions"]
            if (sessions is List<*>) {
                original = sessions
            }
        }
        if (original == null) {
            newOthers.add(other)
            continue
        }
        val rebuilt = ArrayList<Any?>()
        var changed = false
        for (entry in original) {
            if (entry !is Map<*, *>) {
                rebuilt.add(deepCopy(entry))
                continue
            }
            val back = all[cursor] as Map<*, *>
            cursor = cursor + 1
            // Unchanged when the view's session is what it was made from. Otherwise the other language's session gets
            // the records of its shared items from the result, and keeps its own target_language records.
            if (back == forRemoval(entry)) {
                rebuilt.add(deepCopy(entry))
                continue
            }
            changed = true
            val session = copyOfEntry(entry)
            for (field in SESSION_RECORD_LISTS) {
                val combined = ArrayList<Any?>()
                val keptRecords = session[field]
                if (keptRecords is List<*>) {
                    for (record in keptRecords) {
                        if (isAboutTarget(record)) {
                            combined.add(record)
                        }
                    }
                }
                val fromResult = back[field]
                if (fromResult is List<*>) {
                    for (record in fromResult) {
                        combined.add(deepCopy(record))
                    }
                }
                if (combined.isEmpty()) {
                    session.remove(field)
                } else {
                    session[field] = combined
                }
            }
            rebuilt.add(session)
        }
        if (!changed) {
            newOthers.add(other)
            continue
        }
        val newOther = deepCopyObject(other)
        val newOtherHistory = asJsonObjectOrNull(newOther["history"]) as JsonObject
        newOtherHistory["sessions"] = rebuilt
        newOthers.add(newOther)
    }
    return Settled(parts.shared, newOwn, newOthers)
}
