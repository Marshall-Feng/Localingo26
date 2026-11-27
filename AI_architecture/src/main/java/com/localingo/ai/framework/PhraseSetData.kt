package com.localingo.ai.framework

// PhraseSetData.kt
//
// What this file does: it describes what the phrase set workflow works with: the thing a phrase set is for (a Focus: a
// goal, a role or a place from the learner's profile), one Phrase, and the PhraseSet the step makes.
//
// How it fits: the app starts a phrase set run with a Focus (UserInput.About in UserInput.kt). The phrase set step
// (PhraseSetStep.kt) reads the writer's reply into a PhraseSet with fromJson; a saved run writes it with toJson.

/** How many phrases a phrase set has. The prompt asks for exactly this many, and the code keeps no more. */
const val PHRASE_SET_SIZE: Int = 3

/**
 * What a phrase set is for: one thing the learner does regularly. [kind] is "goal", "role" or "place", and [item] is
 * the entry of the learner's profile it comes from: an item of `target_language.goals[]` (it needs a text "goal"), of
 * `identity.roles[]` (it needs a text "role") or of `daily_life.recurring_places[]` (it needs a text "type"). Anything
 * else is a mistake of the caller and throws IllegalArgumentException. The item is copied, so a later change of the
 * profile does not change the focus.
 */
class Focus(val kind: String, item: JsonObject) {

    /** The profile entry this focus is for (a copy). */
    val item: JsonObject

    // The field of the entry that names the focus: "goal", "role" or "type" (for a place).
    private val nameField: String

    // "init" runs when a Focus is made: it checks the kind and the entry, then keeps a copy of the entry.
    init {
        val field = nameFieldOf(kind)
        if (field == null) {
            throw IllegalArgumentException("a focus is a goal, a role or a place (found \"$kind\")")
        }
        val name = item[field]
        if (name !is String || name.isBlank()) {
            throw IllegalArgumentException("a $kind needs a text \"$field\"")
        }
        nameField = field
        this.item = deepCopyObject(item)
    }

    /** The focus in words: the goal, the role or the kind of place. */
    val label: String
        get() {
            return item[nameField] as String
        }

    // Two focuses are equal when they have the same kind and the same entry. Kotlin uses equals and hashCode to
    // compare objects and to find them in sets and maps, so both are written by hand for this plain class.
    override fun equals(other: Any?): Boolean {
        if (other !is Focus) {
            return false
        }
        return kind == other.kind && item == other.item
    }

    override fun hashCode(): Int {
        // 31 is the usual multiplier for combining two hash codes into one.
        return 31 * kind.hashCode() + item.hashCode()
    }

    override fun toString(): String {
        return "$kind: $label"
    }

    companion object {
        // The field of the profile entry that names each kind of focus, or null for a kind that is not allowed.
        private fun nameFieldOf(kind: String): String? {
            if (kind == "goal") {
                return "goal"
            }
            if (kind == "role") {
                return "role"
            }
            if (kind == "place") {
                return "type"
            }
            return null
        }
    }
}

/**
 * One phrase of a phrase set. [target] is in the target language; [meaning] and [usage] are in the learner's language.
 * [pronunciation], [function] (the phrase's reusable job in a few words) and [tone] (one of [TONES], or empty) are
 * optional.
 */
data class Phrase(
    val target: String,
    val meaning: String,
    val usage: String,
    val pronunciation: String = "",
    val function: String = "",
    val tone: String = "",
) {
    /** This phrase as a JSON object with the keys of the prompt. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["target"] = target
        json["meaning"] = meaning
        json["usage"] = usage
        json["pronunciation"] = pronunciation
        json["function"] = function
        json["tone"] = tone
        return json
    }

    companion object {
        /** Reads a phrase from [json]. A missing optional part reads as "". Throws JsonException for a wrong field. */
        fun fromJson(json: JsonObject): Phrase {
            return Phrase(
                target = json.getString("target"),
                meaning = json.getString("meaning"),
                usage = json.getString("usage"),
                pronunciation = textOrEmpty(json.getStringOrNull("pronunciation")),
                function = textOrEmpty(json.getStringOrNull("function")),
                tone = textOrEmpty(json.getStringOrNull("tone")),
            )
        }
    }
}

/** The result of the phrase set step: a short [title] and the [phrases]. [safetyNote] is empty unless steered. */
data class PhraseSet(val title: String, val phrases: List<Phrase>, val safetyNote: String) {
    /** This phrase set as a JSON object with the keys of the prompt. */
    fun toJson(): JsonObject {
        val phrasesJson = ArrayList<Any?>()
        for (phrase in phrases) {
            phrasesJson.add(phrase.toJson())
        }
        val json: JsonObject = LinkedHashMap()
        json["title"] = title
        json["phrases"] = phrasesJson
        json["safety_note"] = safetyNote
        return json
    }

    companion object {
        /** Reads a phrase set from [json]. Throws JsonException, naming the field, when one is missing or wrong. */
        fun fromJson(json: JsonObject): PhraseSet {
            val title = json.getString("title")
            val phrases = json.getObjectList("phrases", { item -> Phrase.fromJson(item) })
            val safetyNote = json.getString("safety_note")
            return PhraseSet(title, phrases, safetyNote)
        }
    }
}
