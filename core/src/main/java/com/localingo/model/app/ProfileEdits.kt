package com.localingo.model.app

// ProfileEdits.kt
//
// What this file does: it holds the learner's own writes to their profile: a new profile at the first launch, a new
// language, and small edits afterwards (a real-world win, a goal, a role, a place, the learner's own language, a data
// source). The AI module only ever adds to the profile through the profile update step; everything
// else the learner enters comes through this file.
//
// Every edit is a ProfileEdit: a function that takes a profile and gives back a new one; the profile it is given is
// never changed. An edit writes only paths of the field guide (docs/profile_fields.md), and a text the learner typed is
// checked (NameRules.kt) before it can go into the profile. The arguments are checked when the edit is made, not when it
// is applied, so an edit that the store keeps to apply again on a newer profile can never fail then. Removing needs no
// valid text: an entry that came from somewhere else can always be removed.
//
// The saved profile has a shared part and one part for each language (LanguageProfile.kt). An edit works on the view of
// one language and writes either shared paths (identity, languages, daily_life, meta, ...) or paths of that language
// (target_language, history.sessions, history.real_world_wins), never both: the store applies a shared edit again on
// the view of another language when that language's profile update was running meanwhile, and an edit of one language
// never reaches another.
//
// How it fits: the presenters make edits and hand them to the store (store.edit(withGoal("Travel"))).

import com.localingo.ai.framework.DEFAULT_PREFERRED_LANGUAGE
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.RemovedItem
import com.localingo.ai.framework.asJsonListOrNull
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.deepCopy
import com.localingo.ai.framework.deepCopyObject
import com.localingo.ai.framework.normalizeText
import com.localingo.ai.framework.valueAtPath
import java.time.LocalDate
import java.util.TreeSet

/**
 * A change to a profile: a function that takes the profile as it is and gives back the new one. ("typealias" only gives
 * the function type a name.) An edit is made by one of the functions below, for example withGoal("Travel").
 */
typealias ProfileEdit = (Profile) -> Profile

/** The sources of data the learner can switch on and off, as in meta.data_sources of the field guide. */
val DATA_SOURCES: List<String> = listOf("check_ins", "location_profile", "voice_notes", "app_activity")

// ----- A new profile -----

/** A role the learner plays, for example "front desk staff" at "hotel". [where] is a kind of place and may be empty. */
data class RoleInput(val role: String, val where: String = "")

/**
 * The profile of a learner who has just finished the first launch. [own] is the learner's own language (English when
 * blank), [target] the language being learned (required, never with a variety: this version has no dialects), [goals]
 * and [roles] what the learner entered (both may be empty), [today] the day it is made. Only the fields
 * the learner gave are written; the check-in data source is on (the learner starts a check-in themselves), and so are
 * voice notes; the others are off until the learner turns them on. Throws IllegalArgumentException, starting with the name of the field,
 * for a name that nameProblem refuses, an empty [target], or a goal or role that is not valid.
 */
fun newProfile(
    own: String,
    target: String,
    goals: List<String>,
    roles: List<RoleInput>,
    today: LocalDate,
): Profile {
    val root: JsonObject = LinkedHashMap()
    val sources: JsonObject = LinkedHashMap()
    for (source in DATA_SOURCES) {
        sources[source] = source == "check_ins" || source == "voice_notes"
    }
    val meta: JsonObject = LinkedHashMap()
    // schema_version is a Long, the type the JSON reader gives a whole number, so a saved profile reads back equal.
    meta["schema_version"] = 2L
    meta["created_at"] = today.toString()
    meta["data_sources"] = sources
    root["meta"] = meta
    // The roles are checked first, then the learner's own language, then the target language.
    val roleEntries = ArrayList<Any?>()
    for (role in roles) {
        roleEntries.add(roleEntry(role.role, role.where))
    }
    if (roleEntries.isNotEmpty()) {
        val identity: JsonObject = LinkedHashMap()
        identity["roles"] = roleEntries
        root["identity"] = identity
    }
    val languages: JsonObject = LinkedHashMap()
    languages["preferred_language"] = ownLanguageName(own)
    root["languages"] = languages
    root["target_language"] = newLanguage(target, goals)
    return Profile(root)
}

/**
 * The target_language object of a language the learner starts to learn: [target] (required) and the [goals] chosen for
 * it (may be empty). It has no variety: this version has no dialects. Throws
 * IllegalArgumentException, starting with the name of the field, for a name that nameProblem refuses, an empty [target]
 * or a goal that is not valid.
 */
fun newLanguage(target: String, goals: List<String>): JsonObject {
    val language: JsonObject = LinkedHashMap()
    language["language"] = validName("target language", target)
    // An ArrayList, the kind of list the JSON reader makes, so that later edits can add to it.
    val goalEntries = ArrayList<Any?>()
    for (goal in goals) {
        val entry: JsonObject = LinkedHashMap()
        entry["goal"] = goalText(goal)
        goalEntries.add(entry)
    }
    if (goalEntries.isNotEmpty()) {
        language["goals"] = goalEntries
    }
    return language
}

// The learner's own language as it goes into the profile: English when blank, else a valid name.
private fun ownLanguageName(own: String): String {
    if (own.isBlank()) {
        return DEFAULT_PREFERRED_LANGUAGE
    }
    return validName("your language", own)
}

// A role as an entry of identity.roles: {role} or {role, where}.
private fun roleEntry(role: String, where: String): JsonObject {
    val entry: JsonObject = LinkedHashMap()
    entry["role"] = validName("role", role)
    if (where.isNotBlank()) {
        entry["where"] = validName("where of the role", where)
    }
    return entry
}

// ----- Helpers of the edits -----

// A copy of [profile] changed by [change], as a new profile. The copy goes all the way down, so [profile] is untouched.
private fun edited(profile: Profile, change: (JsonObject) -> Unit): Profile {
    val root = deepCopyObject(profile.json)
    change(root)
    return Profile(root)
}

// The object at the dotted [path] of [root], made (with its parents) when it is missing. Throws
// IllegalArgumentException, naming the part, when something that is not an object is in the way: what is there is
// never overwritten.
private fun objectForWriting(root: JsonObject, path: String): JsonObject {
    var node = root
    var walked = ""
    for (part in path.split('.')) {
        if (walked.isEmpty()) {
            walked = part
        } else {
            walked = "$walked.$part"
        }
        val next = node[part]
        if (next == null) {
            val created: JsonObject = LinkedHashMap()
            node[part] = created
            node = created
        } else {
            val nextObject = asJsonObjectOrNull(next)
            if (nextObject == null) {
                throw IllegalArgumentException("cannot write under \"$walked\": it is not an object")
            }
            node = nextObject
        }
    }
    return node
}

// The list at the dotted [path] of [root], made when it is missing. Throws IllegalArgumentException when something that
// is not a list is there.
private fun listForWriting(root: JsonObject, path: String): MutableList<Any?> {
    val parent = objectForWriting(root, path.substringBeforeLast('.'))
    val name = path.substringAfterLast('.')
    val existing = parent[name]
    if (existing == null) {
        val created = ArrayList<Any?>()
        parent[name] = created
        return created
    }
    val list = asJsonListOrNull(existing)
    if (list == null) {
        throw IllegalArgumentException("cannot write to \"$path\": it is not a list")
    }
    return list
}

// The index of the first entry of [list] that is an object whose text field [key] equals [text], ignoring case and the
// spaces at its ends; -1 when there is none. An entry that is not an object never matches.
private fun indexOfEntry(list: List<Any?>, key: String, text: String): Int {
    for (index in list.indices) {
        val entry = list[index]
        if (entry is Map<*, *>) {
            val value = entry[key]
            if (value is String && value.trim().equals(text, ignoreCase = true)) {
                return index
            }
        }
    }
    return -1
}

// An edit that adds {key: text, ...extra} to the list at [path], unless an entry with the same [key] text is already
// there.
private fun addEntry(path: String, key: String, text: String, extra: JsonObject): ProfileEdit {
    return { profile ->
        edited(profile, { root ->
            val list = listForWriting(root, path)
            if (indexOfEntry(list, key, text) < 0) {
                val entry: JsonObject = LinkedHashMap()
                entry[key] = text
                // A copy of the extra fields, so every profile has its own.
                entry.putAll(deepCopyObject(extra))
                list.add(entry)
            }
        })
    }
}

// An edit that removes the first entry of the list at [path] whose [key] text is [text]. A list or an entry that is not
// there is not an error: removing something twice does nothing the second time.
private fun removeEntry(path: String, key: String, text: String): ProfileEdit {
    return { profile ->
        edited(profile, { root ->
            val list = asJsonListOrNull(root.valueAtPath(path))
            if (list != null) {
                val index = indexOfEntry(list, key, text)
                if (index >= 0) {
                    list.removeAt(index)
                }
            }
        })
    }
}

// ----- The edits -----

/**
 * The learner used [phrase] in real life on [date]: adds {date, phrase, context} to history.real_world_wins. [context]
 * says where it came from (the title of the conversation, "shared in a check-in"). The texts are tidied and cut to 200
 * characters. Throws IllegalArgumentException for a phrase that is blank.
 */
fun withWin(date: LocalDate, phrase: String, context: String): ProfileEdit {
    val win: JsonObject = LinkedHashMap()
    win["date"] = date.toString()
    win["phrase"] = winText(phrase)
    win["context"] = winText(context)
    if ((win["phrase"] as String).isEmpty()) {
        throw IllegalArgumentException("the phrase of a win is empty")
    }
    return { profile ->
        edited(profile, { root -> listForWriting(root, "history.real_world_wins").add(deepCopy(win)) })
    }
}

/**
 * Takes the win number [index] (counted from 0 in history.real_world_wins) out of the list. Throws
 * IllegalArgumentException when there is no such win.
 */
fun withoutWin(index: Int): ProfileEdit {
    return { profile ->
        edited(profile, { root ->
            val wins = asJsonListOrNull(root.valueAtPath("history.real_world_wins"))
            if (wins == null || index !in wins.indices) {
                throw IllegalArgumentException("there is no real-world win number $index")
            }
            wins.removeAt(index)
        })
    }
}

/**
 * Takes the wins with these numbers (counted from 0 in history.real_world_wins, as they are now) out of the list, all at
 * once. An empty collection changes nothing. Throws IllegalArgumentException, naming the number, when one of them is
 * not there.
 */
fun withoutWins(indexes: Collection<Int>): ProfileEdit {
    return { profile ->
        edited(profile, { root ->
            if (indexes.isNotEmpty()) {
                val wins = asJsonListOrNull(root.valueAtPath("history.real_world_wins"))
                for (index in indexes) {
                    if (wins == null || index !in wins.indices) {
                        throw IllegalArgumentException("there is no real-world win number $index")
                    }
                }
                // From the last to the first (each number once), so that a removal does not move the ones still to be
                // removed. A TreeSet keeps the numbers sorted and drops repeats.
                val sorted = TreeSet(indexes)
                for (index in sorted.descendingSet()) {
                    (wins as MutableList<Any?>).removeAt(index)
                }
            }
        })
    }
}

/**
 * The learner skipped or reported a phrase: takes its text out of target_language.vocabulary.phrases_practicing, where
 * the profile update of the check-in put it before the learner had seen it. Each of [texts] is compared with every entry
 * the way tipFor compares texts (case, punctuation and spaces do not matter), and every entry that matches goes. A
 * profile with no such list, or with no match, comes back with the same content. Only this one list is touched, and
 * only by a learner's decision (the AI module's merge never removes anything).
 */
fun withoutPracticingPhrase(texts: List<String>): ProfileEdit {
    val gone = HashSet<String>()
    for (text in texts) {
        val normalized = normalizeText(text)
        if (normalized.isNotEmpty()) {
            gone.add(normalized)
        }
    }
    return { profile ->
        edited(profile, { root ->
            val list = asJsonListOrNull(root.valueAtPath("target_language.vocabulary.phrases_practicing"))
            if (list != null) {
                // An entry that is not a text stays (the field guide allows only texts, so none is expected).
                list.removeAll { entry -> entry is String && normalizeText(entry) in gone }
            }
        })
    }
}

/**
 * Whether the data source [source] (one of DATA_SOURCES) is on in the profile [background]. A profile that does not say
 * (one made by hand, or by a version that had no data sources) reads as a new learner's: check-ins on, everything else
 * off, so nothing is used that the learner never allowed. Throws IllegalArgumentException for an unknown source.
 */
fun dataSourceOn(background: Profile, source: String): Boolean {
    if (source !in DATA_SOURCES) {
        throw IllegalArgumentException("\"$source\" is not a data source (${DATA_SOURCES.joinToString(", ")})")
    }
    val sources = background.json.valueAtPath("meta.data_sources")
    if (sources is Map<*, *>) {
        val value = sources[source]
        if (value is Boolean) {
            return value
        }
    }
    return source == "check_ins"
}

/**
 * Turns the data source [source] (one of DATA_SOURCES) on or off in meta.data_sources. Throws IllegalArgumentException
 * for an unknown source.
 */
fun withDataSource(source: String, on: Boolean): ProfileEdit {
    if (source !in DATA_SOURCES) {
        throw IllegalArgumentException("\"$source\" is not a data source (${DATA_SOURCES.joinToString(", ")})")
    }
    return { profile ->
        edited(profile, { root -> objectForWriting(root, "meta.data_sources")[source] = on })
    }
}

/**
 * Sets the learner's own language ([own], English when blank): languages.preferred_language, which explanations and
 * conversation drafts are written in. It is shared by every language the learner learns. Throws
 * IllegalArgumentException, starting with "your language", for a name that nameProblem refuses.
 */
fun withOwnLanguage(own: String): ProfileEdit {
    val ownName = ownLanguageName(own)
    return { profile ->
        edited(profile, { root -> objectForWriting(root, "languages")["preferred_language"] = ownName })
    }
}

/**
 * Applies again, on the view of a language, the deletion of its session [id] that removeSession of the AI module made on
 * the view holding every language's sessions: the session entry goes, and so does each of [removed], the items that
 * only it added. The deletion is not run again, because on this view alone it would take out an item that a session of
 * another language also added. A session or an item that is not there is not an error. The store uses it for a profile
 * update that was running meanwhile.
 */
fun withoutRemoval(id: String, removed: List<RemovedItem>): ProfileEdit {
    return { profile ->
        edited(profile, { root ->
            val sessions = asJsonListOrNull(root.valueAtPath("history.sessions"))
            if (sessions != null) {
                sessions.removeAll { entry -> entry is Map<*, *> && entry["id"] == id }
            }
            for (item in removed) {
                val list = asJsonListOrNull(root.valueAtPath(item.path))
                if (list != null) {
                    list.remove(item.value)
                }
            }
        })
    }
}

/**
 * Takes each of [removed] (an item that removeSession of the AI module took out of the profile of another language) out
 * of the lists of the shared part: for each item whose path is not under target_language, the first entry equal to it.
 * It is how a deletion made in one language reaches the result of another language's profile update that was running
 * meanwhile. Items under target_language are ignored (they belong to one language only).
 */
fun withoutSharedItems(removed: List<RemovedItem>): ProfileEdit {
    return { profile ->
        edited(profile, { root ->
            for (item in removed) {
                if (item.path.startsWith("target_language.")) {
                    continue
                }
                val list = asJsonListOrNull(root.valueAtPath(item.path))
                if (list != null) {
                    list.remove(item.value)
                }
            }
        })
    }
}

/** Adds a goal to target_language.goals as {goal}. A goal that is already there (ignoring case) is not added twice. */
fun withGoal(goal: String): ProfileEdit {
    return addEntry("target_language.goals", "goal", goalText(goal), LinkedHashMap())
}

/** Removes the goal with this text. A goal that is not there is not an error. */
fun withoutGoal(goal: String): ProfileEdit {
    return removeEntry("target_language.goals", "goal", textToRemove("goal", goal))
}

/** Adds a role to identity.roles as {role} or {role, where}. A role that is already there (ignoring case) is not added twice. */
fun withRole(role: String, where: String = ""): ProfileEdit {
    val entry = roleEntry(role, where)
    val extra: JsonObject = LinkedHashMap()
    val whereName = entry["where"]
    if (whereName != null) {
        extra["where"] = whereName
    }
    return addEntry("identity.roles", "role", entry.getValue("role") as String, extra)
}

/** Removes the role with this text. A role that is not there is not an error. */
fun withoutRole(role: String): ProfileEdit {
    return removeEntry("identity.roles", "role", textToRemove("role", role))
}

/**
 * Adds a kind of place to daily_life.recurring_places as {type}: place types only, never an address or a coordinate
 * (the name rule has no digit, so a street number cannot be entered). A type that is already there (ignoring case) is
 * not added twice. [addedAt] is the day the learner added it (saved as "added_at", so My data can date the place; null
 * for none: a place added by a profile update has none).
 */
fun withPlace(type: String, addedAt: LocalDate? = null): ProfileEdit {
    val extra: JsonObject = LinkedHashMap()
    if (addedAt != null) {
        extra["added_at"] = addedAt.toString()
    }
    return addEntry("daily_life.recurring_places", "type", validName("place type", type), extra)
}

/** Removes the place of this type. A place that is not there is not an error. */
fun withoutPlace(type: String): ProfileEdit {
    return removeEntry("daily_life.recurring_places", "type", textToRemove("place type", type))
}
