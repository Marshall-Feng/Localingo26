package com.localingo.ai.framework

// ProfileSummary.kt
//
// What this file does: it makes the short summary of the learner's profile that a writer is sent. The summary holds
// only the parts of the profile the steps use, and the last few sessions in short form.
//
// How it fits: every prompt carries the profile (UserMessage.kt calls profileSummary). On a phone the prompt is read
// before every reply, so its length is paid at every step; and with an online writer everything in a prompt leaves the
// phone. So only this summary is ever sent. The profile itself is never cut: the run keeps the full profile, and the
// profile update applies its additions to the full profile (ProfileMerge.kt). The kept paths must match the list in
// the privacy rules (what an online writer is sent).

/** How many of the last sessions the summary keeps: enough to see what was practiced lately. */
const val SUMMARY_SESSIONS: Int = 5

/**
 * One part of the profile that the summary keeps: the dotted [path], and for a list of objects the [fields] kept of
 * each object (null keeps the value as it is).
 */
private class KeptPath(val path: String, val fields: List<String>?)

// What a summary keeps. The paths are those the prompts name (the five step prompts), every list the profile update
// may add to (APPENDABLE in ProfileMerge.kt), and learning_preferences.topics_to_avoid (the topics the learner asked
// never to practice: the safety rules read it). For a list of objects, the field that tells two items apart is always
// among the kept fields. No variety is sent, of the learner's own language or of the one they learn: this version has
// no dialects, and a variety saved before stays in the profile, unread.
private val KEPT_PATHS: List<KeptPath> = listOf(
    KeptPath("identity.display_name", null),
    KeptPath("identity.age_range", null),
    KeptPath("identity.pronouns", null),
    KeptPath("identity.grammatical_gender_for_self", null),
    KeptPath("identity.life_stage", null),
    KeptPath("identity.occupation", null),
    KeptPath("identity.roles", listOf("role", "where")),
    KeptPath("identity.interests", null),
    KeptPath("languages.preferred_language", null),
    KeptPath("languages.native_languages", listOf("language")),
    KeptPath("target_language.language", null),
    KeptPath("target_language.level", null),
    KeptPath("target_language.goals", listOf("goal", "priority")),
    KeptPath("target_language.use.interlocutors", null),
    KeptPath("target_language.register.preferred", null),
    KeptPath("target_language.grammar.struggles", null),
    KeptPath("target_language.vocabulary.gap_domains", null),
    KeptPath("target_language.vocabulary.phrases_practicing", null),
    KeptPath("target_language.vocabulary.phrases_mastered", null),
    KeptPath("target_language.recurring_mistakes", listOf("mistake", "example")),
    KeptPath("target_language.native_language_interference", null),
    KeptPath("target_language.pronunciation.difficulties", null),
    KeptPath("target_language.listening.difficulties", null),
    KeptPath("target_language.confidence.triggers", null),
    KeptPath("target_language.culture.etiquette_questions", null),
    KeptPath("daily_life.recurring_places", listOf("type", "visits_per_week", "target_language_use", "typical_interactions")),
    KeptPath("daily_life.weekly_schedule", listOf("days", "time", "activity", "place_type")),
    KeptPath("daily_life.upcoming_events", listOf("event", "date")),
    KeptPath("social.people", listOf("role", "relationship", "speaks_target_language")),
    KeptPath("learning_preferences.conversation", null),
    KeptPath("learning_preferences.translation", null),
    KeptPath("learning_preferences.correction_style", null),
    KeptPath("learning_preferences.topics_to_avoid", null),
)

// The fields kept of each past session: which session and when, what the learner wanted to say, the kinds of problem,
// the practice conversation's title, the note the profile update wrote for a future tutor, and the marker of a session
// that was steered to a safer practice. The context, the issue text, the practice points, the key phrases and the
// changes the session made are left out: the changes are already in the profile's lists, and the rest repeats the
// intended message.
private val SESSION_FIELDS: List<String> =
    listOf("id", "date", "intended_message", "issue_types", "conversation_title", "observations", "safety_redirect")

/**
 * The summary of [profile]: only the parts of KEPT_PATHS, and the last [SUMMARY_SESSIONS] sessions with only their
 * session fields. The profile itself is not changed. A summary of a summary is the same summary. Throws
 * IllegalArgumentException (from Profile) when the profile has no target language.
 */
fun profileSummary(profile: Profile): Profile {
    val summary: JsonObject = LinkedHashMap()

    // Copy each kept part that the profile has.
    for (keptPath in KEPT_PATHS) {
        val value = profile.json.valueAtPath(keptPath.path)
        if (value == null) {
            continue
        }
        val fields = keptPath.fields
        if (fields != null && value is List<*>) {
            // A list of objects keeps only the named fields of each object; an entry that is not an object is dropped.
            val keptItems = ArrayList<Any?>()
            for (item in value) {
                if (item is Map<*, *>) {
                    keptItems.add(keepFields(item, fields))
                }
            }
            putAtPath(summary, keptPath.path, keptItems)
        } else {
            // Anything else is copied whole.
            putAtPath(summary, keptPath.path, deepCopy(value))
        }
    }

    // Keep the newest sessions, which come last in the list. An entry that is not an object is skipped.
    val allSessions = ArrayList<Map<*, *>>()
    val sessionsValue = profile.json.valueAtPath("history.sessions")
    if (sessionsValue is List<*>) {
        for (entry in sessionsValue) {
            if (entry is Map<*, *>) {
                allSessions.add(entry)
            }
        }
    }
    if (allSessions.isNotEmpty()) {
        var firstKept = allSessions.size - SUMMARY_SESSIONS
        if (firstKept < 0) {
            firstKept = 0
        }
        val keptSessions = ArrayList<Any?>()
        for (index in firstKept until allSessions.size) {
            keptSessions.add(keepFields(allSessions[index], SESSION_FIELDS))
        }
        putAtPath(summary, "history.sessions", keptSessions)
    }
    return Profile(summary)
}

// A copy of [item] with only those of the [fields] it has (a field that is missing or null is left out), in the order
// of [fields].
private fun keepFields(item: Map<*, *>, fields: List<String>): JsonObject {
    val copy: JsonObject = LinkedHashMap()
    for (field in fields) {
        val value = item[field]
        if (value != null) {
            copy[field] = deepCopy(value)
        }
    }
    return copy
}

// Puts [value] at the dotted [path] of [root], making the objects on the way when they are not there yet.
private fun putAtPath(root: JsonObject, path: String, value: Any?) {
    val parts = path.split('.')
    var node = root
    // Every part but the last is an object; the last part is the name the value is stored under.
    for (index in 0 until parts.size - 1) {
        val part = parts[index]
        var child = asJsonObjectOrNull(node[part])
        if (child == null) {
            child = LinkedHashMap()
            node[part] = child
        }
        node = child
    }
    node[parts[parts.size - 1]] = value
}
