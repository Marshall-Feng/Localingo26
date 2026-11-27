package com.localingo.ai.framework

// ProfileMerge.kt
//
// What this file does: it checks the additions the profile update proposed and applies them to the learner's profile,
// and it adds the session's entry to the profile's history. The writer can only add to the lists named in APPENDABLE:
// it can never change or delete profile data, and our own code does the adding.
//
// How it fits: ProfileUpdateStep.kt reads the writer's reply with ProfileUpdateReply.read and then calls mergeSession.
// SessionRemoval.kt reads what mergeSession wrote (background_changes, background_confirmed) to remove a session later.
// Keep APPENDABLE the same as the path table in the prompt llm4_merge_background.md.

import java.time.LocalDate

/** A learner's history keeps at most this many sessions. Older ones are dropped. */
internal const val STORED_SESSIONS: Int = 30

// The one list whose items must come from the translation's key phrases (checked in Addition.fromJson).
private const val PRACTICING: String = "target_language.vocabulary.phrases_practicing"

/**
 * The lists the profile update may add to: the dotted path of each list, and the field that identifies an object item
 * of that list (null for a list of strings). The order is the order the prompt's "Allowed paths" section shows.
 */
val APPENDABLE: Map<String, String?> = linkedMapOf(
    "target_language.grammar.struggles" to null,
    "target_language.vocabulary.gap_domains" to null,
    PRACTICING to null,
    "target_language.recurring_mistakes" to "mistake",
    "target_language.pronunciation.difficulties" to null,
    "target_language.listening.difficulties" to null,
    "target_language.confidence.triggers" to null,
    "target_language.culture.etiquette_questions" to null,
    "daily_life.recurring_places" to "type",
    "social.people" to "role",
    "identity.interests" to null,
)

/**
 * One proposed addition: the [path] of the list, the [value] to add (a String, or a JsonObject for the lists that hold
 * objects), and the [evidence] the writer gave for it.
 */
data class Addition(val path: String, val value: Any, val evidence: String) {
    /** This addition as JSON: path, value, evidence. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["path"] = path
        json["value"] = value
        json["evidence"] = evidence
        return json
    }

    companion object {
        /**
         * Reads one addition from [json]. [keyPhrases] are the targets of the translation's key phrases: an addition
         * to phrases_practicing must be one of them. Throws JsonException for anything the model should not have
         * proposed: a path that is not allowed, a value of the wrong shape, an empty value, an invented phrase.
         */
        fun fromJson(json: JsonObject, keyPhrases: List<String>): Addition {
            val path = json.getString("path")
            // The allowlist: any other path is refused, whatever the model says.
            if (!APPENDABLE.containsKey(path)) {
                throw JsonException("\"path\" is not an allowed path: \"$path\"")
            }
            // null for a list of strings; otherwise the name of the field that identifies an object.
            val keyField = APPENDABLE[path]
            // The value must have the shape the path expects: a string, or an object with its key field.
            val raw = json["value"]
            val rawObject = asJsonObjectOrNull(raw)
            val value: Any
            if (raw is String) {
                if (keyField != null) {
                    throw JsonException("\"$path\" takes an object with \"$keyField\", found a string")
                }
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) {
                    throw JsonException("\"value\" for \"$path\" is empty")
                }
                value = trimmed
            } else if (rawObject != null) {
                if (keyField == null) {
                    throw JsonException("\"$path\" takes a string, found an object")
                }
                val name = rawObject[keyField]
                if (name !is String || name.isBlank()) {
                    throw JsonException("the object for \"$path\" needs a non-empty \"$keyField\"")
                }
                // A copy, so later changes can never reach back into the model's parsed reply.
                value = deepCopyObject(rawObject)
            } else {
                throw JsonException("\"value\" must be a string or an object, found ${typeName(raw)}")
            }
            // A practiced phrase must be copied from this session's key phrases, never invented.
            if (path == PRACTICING && !isKeyPhrase(value as String, keyPhrases)) {
                throw JsonException("\"$value\" is not one of the translation's key phrases")
            }
            return Addition(path, value, json.getString("evidence"))
        }

        // True when [phrase] is one of [keyPhrases], compared in normalized form.
        private fun isKeyPhrase(phrase: String, keyPhrases: List<String>): Boolean {
            val wanted = normalizeText(phrase)
            for (keyPhrase in keyPhrases) {
                if (normalizeText(keyPhrase) == wanted) {
                    return true
                }
            }
            return false
        }
    }
}

/** The profile update's whole reply: the proposed [additions], a note for a future tutor, and an optional safety note. */
data class ProfileUpdateReply(val additions: List<Addition>, val observations: String, val safetyNote: String) {
    companion object {
        /**
         * Reads the reply [json]. An addition the code refuses (a path that is not allowed, the wrong kind of value, a
         * practiced phrase that is not a key phrase) is left out and written to [repairs]; the valid ones are kept.
         * The allowlist is still enforced: nothing refused is ever applied. Throws JsonException only when "additions"
         * is not a list of objects or a text field is missing.
         */
        fun read(json: JsonObject, keyPhrases: List<String>, repairs: MutableList<String>): ProfileUpdateReply {
            val kept = ArrayList<Addition>()
            val additions = json.getList("additions")
            for (index in additions.indices) {
                val item = asJsonObjectOrNull(additions[index])
                if (item == null) {
                    throw JsonException("\"additions[$index]\" must be an object, found ${typeName(additions[index])}")
                }
                try {
                    kept.add(Addition.fromJson(item, keyPhrases))
                } catch (problem: JsonException) {
                    repairs.add("dropped additions[$index]: ${problem.message}")
                }
            }
            return ProfileUpdateReply(kept, json.getString("observations"), json.getString("safety_note"))
        }
    }
}

/**
 * True when one of the approved steps carries a safety note: the session was steered to a safer practice, or someone
 * may be in danger. Such a session is not sent to the profile update, and the profile keeps only its date.
 */
fun steeredForSafety(contextIssue: ContextIssue, conversation: Conversation, translation: Translation): Boolean {
    if (contextIssue.safetyNote.isNotBlank()) {
        return true
    }
    if (conversation.safetyNote.isNotBlank()) {
        return true
    }
    return translation.safetyNote.isNotBlank()
}

/**
 * What a merge did: the new [profile], the additions that were [applied] to a list, the ones that were already there
 * ([confirmed]), and whether the session was [redirected] for safety (then nothing was added and nothing but its date
 * is kept).
 */
data class MergeResult(
    val profile: Profile,
    val applied: List<Addition>,
    val confirmed: List<Addition>,
    val redirected: Boolean,
)

/**
 * Applies a session to the learner's profile and gives back a new profile; [profile] itself is never changed.
 *
 * - Each proposed addition of [reply] is added to its list, unless an equal item is already there (then it counts as
 *   confirmed). An addition that cannot be applied, because the profile has something else where its list belongs, is
 *   left out and described in [skipped].
 * - A session entry is always added to history.sessions, starting with [sessionId] and dated [today]. It records what
 *   the session added (background_changes) and what it proposed that was already there (background_confirmed), so
 *   removeSession can later take out what only this session added.
 * - A session with a safety note in any step (the profile update's included) keeps nothing but its id and date: the
 *   entry is {id, date, safety_redirect: true} and no addition is applied. The profile is sent with every future
 *   prompt, so what an unsafe request or a moment of danger was about must never reach it. A safety note's text is
 *   never stored.
 *
 * Throws IllegalArgumentException when [sessionId] is blank.
 */
fun mergeSession(
    profile: Profile,
    contextIssue: ContextIssue,
    conversation: Conversation,
    translation: Translation,
    reply: ProfileUpdateReply,
    today: LocalDate,
    skipped: MutableList<String>,
    sessionId: String,
): MergeResult {
    if (sessionId.isBlank()) {
        throw IllegalArgumentException("a session id is empty")
    }
    // Work on a full copy, so the original profile stays exactly as it was.
    val root = deepCopyObject(profile.json)
    val redirected = steeredForSafety(contextIssue, conversation, translation) || reply.safetyNote.isNotBlank()

    // Step 1: add each proposed item to its list, unless an equal item is already there. "applied" collects what
    // really changed, for the session entry, and "confirmed" what was already there. A redirected session applies
    // nothing.
    val applied = ArrayList<Addition>()
    val confirmed = ArrayList<Addition>()
    var additionsToApply: List<Addition> = reply.additions
    if (redirected) {
        additionsToApply = emptyList()
    }
    for (addition in additionsToApply) {
        val list: MutableList<Any?>
        try {
            list = listAtPath(root, addition.path)
        } catch (problem: IllegalArgumentException) {
            // Never overwrite what is there: leave the addition out and say why.
            skipped.add("skipped an addition to ${addition.path}: ${problem.message}")
            continue
        }
        val keyField = APPENDABLE[addition.path]
        if (listHasItem(list, addition.value, keyField)) {
            confirmed.add(addition)
        } else {
            list.add(deepCopy(addition.value))
            applied.add(addition)
        }
    }

    // Step 2: build the session entry for history.sessions. A redirected session stores only its id, its date and a
    // marker, so neither its topic nor any safety note is ever kept. The lists are new ArrayLists, the same kind of
    // list the JSON reader makes, so later code can change them.
    val session: JsonObject = LinkedHashMap()
    // The id comes first, so a reader sees at once which session an entry is.
    session["id"] = sessionId
    session["date"] = today.toString()
    if (redirected) {
        session["safety_redirect"] = true
    } else {
        session["context"] = contextIssue.context
        session["intended_message"] = contextIssue.intendedMessage
        session["issue"] = contextIssue.issue
        session["issue_types"] = ArrayList<Any?>(contextIssue.issueTypes)
        session["conversation_title"] = conversation.title
        session["practice_points"] = ArrayList<Any?>(conversation.practicePoints)
        val keyPhrases = ArrayList<Any?>()
        for (keyPhrase in translation.keyPhrases) {
            keyPhrases.add(keyPhrase.target)
        }
        session["key_phrases"] = keyPhrases
        session["observations"] = reply.observations
        val changes = ArrayList<Any?>()
        for (addition in applied) {
            changes.add(addition.toJson())
        }
        session["background_changes"] = changes
        // Only items that were confirmed are worth remembering here.
        if (confirmed.isNotEmpty()) {
            val confirmedJson = ArrayList<Any?>()
            for (addition in confirmed) {
                confirmedJson.add(addition.toJson())
            }
            session["background_confirmed"] = confirmedJson
        }
    }

    // Step 3: add the session, and drop the oldest ones beyond the limit.
    val sessions = listAtPath(root, "history.sessions")
    sessions.add(session)
    while (sessions.size > STORED_SESSIONS) {
        sessions.removeAt(0)
    }

    // Step 4: record when the profile was last updated.
    objectAtPath(root, "meta")["updated_at"] = today.toString()
    return MergeResult(Profile(root), applied, confirmed, redirected)
}

// True when [list] already has an item that is the same as [value] (see isSameItem).
private fun listHasItem(list: List<Any?>, value: Any, keyField: String?): Boolean {
    for (existing in list) {
        if (isSameItem(existing, value, keyField)) {
            return true
        }
    }
    return false
}
