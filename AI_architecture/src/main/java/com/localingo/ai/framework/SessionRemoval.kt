package com.localingo.ai.framework

// SessionRemoval.kt
//
// What this file does: it removes one session from the learner's profile, together with what only that session added
// to the profile's lists. The learner's own items are never touched.
//
// How it fits: each session entry that mergeSession (ProfileMerge.kt) wrote carries its id, background_changes (the
// items it added) and background_confirmed (the items it proposed that were already there). removeSession reads them.
// The app calls it when the learner deletes a check-in (My data, the Diary).

/** One item that removeSession took out of the profile: the list it was in ([path]) and the item itself ([value]). */
data class RemovedItem(val path: String, val value: Any)

/** What removeSession gives back: the new [profile], and the items it [removed] besides the session entry. */
data class SessionRemoval(val profile: Profile, val removed: List<RemovedItem>)

/** One record of a session entry's background_changes or background_confirmed: the list's [path] and the item. */
private class ItemRecord(val path: String, val value: Any)

/**
 * Gives back [profile] without the session whose id is [id], and without what only that session added. [profile]
 * itself is not changed.
 *
 * - The session entry goes.
 * - Each item of its background_changes that is still in its list goes too, unless a remaining session also lists it:
 *   an item another session also added stays as it is; an item another session confirmed stays, and is handed over to
 *   that session (the oldest one), so that deleting that session later removes it. Nothing is left behind once all the
 *   sessions that named an item are gone.
 * - Items are compared the way duplicates are when a session is merged (isSameItem).
 * - Items no session added, such as the learner's own, are never touched, and nothing is ever added.
 *
 * Throws IllegalArgumentException when the profile has no session with this id. Entries that are not in the shape
 * mergeSession writes are skipped, never an error.
 */
fun removeSession(profile: Profile, id: String): SessionRemoval {
    // Work on a full copy, so the original profile stays exactly as it was.
    val root = deepCopyObject(profile.json)
    val sessionList = asJsonListOrNull(root.valueAtPath("history.sessions"))
    if (sessionList == null) {
        throw IllegalArgumentException("the profile has no sessions")
    }
    // The session entries that are objects (anything else in the list is skipped).
    val sessions = ArrayList<JsonObject>()
    for (item in sessionList) {
        val session = asJsonObjectOrNull(item)
        if (session != null) {
            sessions.add(session)
        }
    }

    // Find the entry and take it out of the list. "===" compares identity: it is this very entry object, not just an
    // equal-looking one.
    var entry: JsonObject? = null
    for (session in sessions) {
        if (session["id"] == id) {
            entry = session
            break
        }
    }
    if (entry == null) {
        throw IllegalArgumentException("the profile has no session with the id \"$id\"")
    }
    val iterator = sessionList.iterator()
    while (iterator.hasNext()) {
        if (iterator.next() === entry) {
            iterator.remove()
        }
    }
    val others = ArrayList<JsonObject>()
    for (session in sessions) {
        if (session !== entry) {
            others.add(session)
        }
    }

    val removed = ArrayList<RemovedItem>()
    for (record in recordsOf(entry["background_changes"])) {
        val path = record.path
        val value = record.value
        // A path that is not allowed cannot have been written by a merge: leave it alone.
        if (!APPENDABLE.containsKey(path)) {
            continue
        }
        val keyField = APPENDABLE[path]
        // Another session added the same item too: it stays as it is.
        if (anySessionLists(others, "background_changes", path, value, keyField)) {
            continue
        }
        // Another session only confirmed it: it stays, and the first such session now counts as the one that added it.
        val confirming = firstSessionListing(others, "background_confirmed", path, value, keyField)
        if (confirming != null) {
            handOver(confirming, path, value, keyField)
            continue
        }
        // Nobody else lists it: take it out of its list (the first equal item), if it is still there.
        val list = asJsonListOrNull(root.valueAtPath(path))
        if (list == null) {
            continue
        }
        for (index in list.indices) {
            if (isSameItem(list[index], value, keyField)) {
                list.removeAt(index)
                removed.add(RemovedItem(path, value))
                break
            }
        }
    }
    return SessionRemoval(Profile(root), removed)
}

// The records of a list like background_changes: each {path, value, evidence} with a text path and a text or object
// value. A record of any other shape is skipped.
private fun recordsOf(records: Any?): List<ItemRecord> {
    val result = ArrayList<ItemRecord>()
    if (records !is List<*>) {
        return result
    }
    for (record in records) {
        if (record !is Map<*, *>) {
            continue
        }
        val path = record["path"]
        val value = record["value"]
        if (path is String && (value is String || value is Map<*, *>)) {
            result.add(ItemRecord(path, value))
        }
    }
    return result
}

// True when one of [sessions] has, in its list named [listName], a record of the item ([path], [value]).
private fun anySessionLists(
    sessions: List<JsonObject>,
    listName: String,
    path: String,
    value: Any,
    keyField: String?,
): Boolean {
    return firstSessionListing(sessions, listName, path, value, keyField) != null
}

// The first of [sessions] that has, in its list named [listName], a record of the item ([path], [value]); or null.
private fun firstSessionListing(
    sessions: List<JsonObject>,
    listName: String,
    path: String,
    value: Any,
    keyField: String?,
): JsonObject? {
    for (session in sessions) {
        for (record in recordsOf(session[listName])) {
            if (record.path == path && isSameItem(record.value, value, keyField)) {
                return session
            }
        }
    }
    return null
}

// Moves the record of the item ([path], [value]) from background_confirmed to background_changes of [session], which
// then counts as the session that added the item.
private fun handOver(session: JsonObject, path: String, value: Any, keyField: String?) {
    val confirmed = asJsonListOrNull(session["background_confirmed"])
    if (confirmed == null) {
        return
    }
    // Find the record in background_confirmed.
    var foundIndex = -1
    for (index in confirmed.indices) {
        val record = confirmed[index]
        if (record is Map<*, *> && record["path"] == path) {
            val recordValue = record["value"]
            if (recordValue != null && isSameItem(recordValue, value, keyField)) {
                foundIndex = index
                break
            }
        }
    }
    if (foundIndex < 0) {
        return
    }
    val record = confirmed.removeAt(foundIndex)
    if (confirmed.isEmpty()) {
        session.remove("background_confirmed")
    }
    // Add it to background_changes, making that list when the session has none.
    var changes = asJsonListOrNull(session["background_changes"])
    if (changes == null) {
        changes = ArrayList()
        session["background_changes"] = changes
    }
    changes.add(record)
}
