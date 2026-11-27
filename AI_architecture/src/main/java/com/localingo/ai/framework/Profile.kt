package com.localingo.ai.framework

// Profile.kt
//
// What this file does: it holds the learner's profile, one JSON object that describes the learner (the fields are
// described in docs/profile_fields.md). The class checks the one field that must be there (the target language) and
// reads two fields every prompt needs: the language the learner reads and the language they learn.
//
// How it fits: the app gives a Profile when it starts a run (AiReadWrite.start). A Profile is the view of ONE target
// language: the module never sees another language's data. The writers are sent only a summary of it
// (ProfileSummary.kt); the profile update step gives back a new Profile (ProfileMerge.kt).

/** The language a learner reads when their profile does not say: the app's default. */
const val DEFAULT_PREFERRED_LANGUAGE: String = "English"

/**
 * How every step is told a Chinese target: Mandarin in Simplified characters, the one standard of this version. Code that compares language names drops
 * the note in brackets, so it still reads as Chinese.
 */
const val CHINESE_STANDARD: String = "Chinese (Mandarin, Simplified characters)"

/**
 * The learner's profile, kept as the JSON object [json]. Most fields are not checked. One field is required,
 * target_language.language; languages.preferred_language is English when it is not set. A Profile is a value: nothing
 * in the module changes one in place, and a step that adds to the profile gives back a new Profile. Making a Profile
 * throws IllegalArgumentException, naming the field, when the target language is missing or a text field is not text.
 */
class Profile(val json: JsonObject) {

    /**
     * The learner's own language, chosen when they first open the app. Explanations and the conversation draft are
     * written in it. English when the profile does not set it.
     */
    val preferredLanguage: String

    /**
     * The language being learned, as every step is told it: the saved name ("Spanish", "English"), except Chinese,
     * which is told with its one standard written out ("Chinese (Mandarin, Simplified characters)"), because with no
     * variety nothing else would say which characters to write. This version has no dialects, so a variety saved before
     * (target_language.variety) stays in the profile and is not read.
     */
    val targetLanguage: String

    // "init" runs when a Profile is made: it reads and checks the two fields.
    init {
        val preferred = readOptionalText("languages.preferred_language")
        if (preferred == null) {
            preferredLanguage = DEFAULT_PREFERRED_LANGUAGE
        } else {
            preferredLanguage = preferred
        }

        targetLanguage = standardTarget(readRequiredText("target_language.language"))
    }

    // The target as the steps are told it: a Chinese target ("Chinese", "Mandarin", "Mandarin Chinese", "Chinese
    // (Mandarin)": the name before any note in brackets, in any case) is CHINESE_STANDARD; any other name stays as saved.
    private fun standardTarget(language: String): String {
        val name = language.substringBefore('(').trim().lowercase()
        if (name == "chinese" || name == "mandarin" || name == "mandarin chinese") {
            return CHINESE_STANDARD
        }
        return language
    }

    // Reads the text field at the dotted [path] and insists it is a non-blank text, so a bad profile is refused right
    // away with a message that names the missing field.
    private fun readRequiredText(path: String): String {
        val value = json.valueAtPath(path)
        if (value is String && value.isNotBlank()) {
            return value
        }
        throw IllegalArgumentException("the profile needs \"$path\" (a non-empty string)")
    }

    // Reads an optional text field at the dotted [path]. A missing, null or blank value gives null (the caller then uses
    // the default). Any other kind of value (a number, a list, ...) is a mistake in the profile and is refused.
    private fun readOptionalText(path: String): String? {
        val value = json.valueAtPath(path)
        if (value == null) {
            return null
        }
        if (value is String) {
            if (value.isBlank()) {
                return null
            }
            return value
        }
        throw IllegalArgumentException("the profile: \"$path\" must be a string, found ${typeName(value)}")
    }

    companion object {
        /**
         * Reads a profile from JSON [text]. Throws JsonException for text that is not a JSON object, and
         * IllegalArgumentException when the target language is missing.
         */
        fun fromJson(text: String): Profile {
            return Profile(Json.parseObject(text))
        }
    }
}
