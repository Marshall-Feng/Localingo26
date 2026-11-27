package com.localingo.ai.framework

// CheckInResults.kt
//
// What this file does: it describes, as small Kotlin classes, what the steps of a check-in make: the situation
// (ContextIssue), the practice conversation (Conversation and its Turns) and the translation (Translation and its
// parts). Each class can be written as JSON (toJson) and read back from JSON (fromJson).
//
// How it fits: the steps read a writer's reply with fromJson (ConversationStep.kt, TranslateStep.kt, ...), and toJson
// is used to put an earlier result into the next prompt and to save a run. The JSON keys are written in snake_case,
// exactly as in the prompts' reply templates, and in the same order, because the order is part of what a model is sent.
// fromJson throws JsonException, naming the field, for a field that is missing or of the wrong kind, an empty list of
// turns or lines, or a speaker other than "user" or "partner".

/** The result of the understanding step: what happened, what the learner wanted to say, and why they could not. */
data class ContextIssue(
    // 1 to 3 sentences: the place, the people, what was happening.
    val context: String,
    // What the learner wanted to say, in their preferred language.
    val intendedMessage: String,
    // 1 to 3 sentences: why they could not say it.
    val issue: String,
    // The kinds of problem, such as vocabulary, grammar, listening, pronunciation, register.
    val issueTypes: List<String>,
    // Guesses the model made that the learner did not state, so the learner can correct them.
    val assumptions: List<String>,
    // Empty unless the model needs to say something about safety (for example, about a rude request).
    val safetyNote: String,
) {
    /** This situation as a JSON object with the keys of the prompts. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["context"] = context
        json["intended_message"] = intendedMessage
        json["issue"] = issue
        json["issue_types"] = issueTypes
        json["assumptions"] = assumptions
        json["safety_note"] = safetyNote
        return json
    }

    companion object {
        /** Reads a situation from [json]. Throws JsonException, naming the field, when one is missing or wrong. */
        fun fromJson(json: JsonObject): ContextIssue {
            return ContextIssue(
                context = json.getString("context"),
                intendedMessage = json.getString("intended_message"),
                issue = json.getString("issue"),
                issueTypes = json.getStringList("issue_types"),
                assumptions = json.getStringList("assumptions"),
                safetyNote = json.getString("safety_note"),
            )
        }
    }
}

/** One line of a conversation. [speaker] is "user" (the learner) or "partner" (the person they talk to). */
data class Turn(val speaker: String, val text: String) {
    /** This turn as a JSON object. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["speaker"] = speaker
        json["text"] = text
        return json
    }

    companion object {
        /** Reads a turn from [json]. Throws JsonException for a missing field or a speaker that is not allowed. */
        fun fromJson(json: JsonObject): Turn {
            return Turn(readSpeaker(json), json.getString("text"))
        }
    }
}

/** The result of the conversation step: a practice conversation, written in the learner's preferred language. */
data class Conversation(
    val title: String,
    // One sentence: where and when the conversation happens.
    val setting: String,
    // Who the learner talks to, for example "gym receptionist".
    val partnerRole: String,
    val turns: List<Turn>,
    // 2 to 4 key things the learner says in this conversation that solve their problem.
    val practicePoints: List<String>,
    val safetyNote: String,
) {
    /** This conversation as a JSON object with the keys of the prompts. */
    fun toJson(): JsonObject {
        val turnsJson = ArrayList<Any?>()
        for (turn in turns) {
            turnsJson.add(turn.toJson())
        }
        val json: JsonObject = LinkedHashMap()
        json["title"] = title
        json["setting"] = setting
        json["partner_role"] = partnerRole
        json["turns"] = turnsJson
        json["practice_points"] = practicePoints
        json["safety_note"] = safetyNote
        return json
    }

    companion object {
        /**
         * Reads a conversation from [json]. Throws JsonException, naming the field, when one is missing or wrong, and
         * when there are no turns (the translation step would have nothing to translate).
         */
        fun fromJson(json: JsonObject): Conversation {
            val turns = json.getObjectList("turns", { item -> Turn.fromJson(item) })
            if (turns.isEmpty()) {
                throw JsonException("\"turns\" must not be empty")
            }
            return Conversation(
                title = json.getString("title"),
                setting = json.getString("setting"),
                partnerRole = json.getString("partner_role"),
                turns = turns,
                practicePoints = json.getStringList("practice_points"),
                safetyNote = json.getString("safety_note"),
            )
        }
    }
}

/** One conversation turn after the translation step translated and explained it. */
data class TranslatedLine(
    val speaker: String,
    // The original turn text. The code puts the approved turn text here, so the writer cannot change it.
    val source: String,
    // The turn translated into the target language.
    val target: String,
    // How to say it, in the style the learner chose (respelling, IPA or romanization). May be empty.
    val pronunciation: String,
    // A word-by-word gloss in the preferred language. Empty when not useful.
    val literal: String,
    // The most useful thing to know about this line. Empty when nothing is worth noting.
    val notes: String,
) {
    /** This line as a JSON object with the keys of the prompts. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["speaker"] = speaker
        json["source"] = source
        json["target"] = target
        json["pronunciation"] = pronunciation
        json["literal"] = literal
        json["notes"] = notes
        return json
    }

    companion object {
        /** Reads a translated line from [json]. Throws JsonException, naming the field, when one is missing or wrong. */
        fun fromJson(json: JsonObject): TranslatedLine {
            return TranslatedLine(
                speaker = readSpeaker(json),
                source = json.getString("source"),
                target = json.getString("target"),
                pronunciation = json.getString("pronunciation"),
                literal = json.getString("literal"),
                notes = json.getString("notes"),
            )
        }
    }
}

/** The tones a version or a phrase may be labeled with. */
val TONES: List<String> = listOf("casual", "neutral", "polite", "formal")

/** The two ways of saying the learner's main message that the translation step gives, the shorter one first. */
val VERSION_LEVELS: List<String> = listOf("simple", "fuller")

/**
 * A reusable phrase from the translation. [target] must appear word for word in one translated line; [meaning] and
 * [usage] are in the learner's language. The labels come last and are optional, so an older reply without them still
 * reads: [function] is the phrase's reusable job in a few words ("make a plan conditional"), [tone] one of [TONES] (or
 * empty), [region] "general" or the region it belongs to.
 */
data class KeyPhrase(
    val target: String,
    val meaning: String,
    val usage: String,
    val function: String = "",
    val tone: String = "",
    val region: String = "",
) {
    /** This key phrase as a JSON object with the keys of the prompts. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["target"] = target
        json["meaning"] = meaning
        json["usage"] = usage
        json["function"] = function
        json["tone"] = tone
        json["region"] = region
        return json
    }

    companion object {
        /** Reads a key phrase from [json]. A missing label reads as "". Throws JsonException for a wrong field. */
        fun fromJson(json: JsonObject): KeyPhrase {
            return KeyPhrase(
                target = json.getString("target"),
                meaning = json.getString("meaning"),
                usage = json.getString("usage"),
                function = textOrEmpty(json.getStringOrNull("function")),
                tone = textOrEmpty(json.getStringOrNull("tone")),
                region = textOrEmpty(json.getStringOrNull("region")),
            )
        }
    }
}

/**
 * The learner's main message said in one of two ways: [level] is one of [VERSION_LEVELS] and [target] is the text in
 * the target language. [pronunciation], [tone] (one of [TONES], or empty) and [region] are optional.
 */
data class Version(
    val level: String,
    val target: String,
    val pronunciation: String = "",
    val tone: String = "",
    val region: String = "",
) {
    /** This version as a JSON object with the keys of the prompts. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["level"] = level
        json["target"] = target
        json["pronunciation"] = pronunciation
        json["tone"] = tone
        json["region"] = region
        return json
    }

    companion object {
        /** Reads a version from [json]. A missing optional part reads as "". Throws JsonException for a wrong field. */
        fun fromJson(json: JsonObject): Version {
            return Version(
                level = json.getString("level"),
                target = json.getString("target"),
                pronunciation = textOrEmpty(json.getStringOrNull("pronunciation")),
                tone = textOrEmpty(json.getStringOrNull("tone")),
                region = textOrEmpty(json.getStringOrNull("region")),
            )
        }
    }
}

/** A grammar point the conversation uses, with a short explanation and an example copied from the lines. */
data class GrammarPoint(val point: String, val explanation: String, val example: String) {
    /** This grammar point as a JSON object with the keys of the prompts. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["point"] = point
        json["explanation"] = explanation
        json["example"] = example
        return json
    }

    companion object {
        /** Reads a grammar point from [json]. Throws JsonException, naming the field, when one is missing or wrong. */
        fun fromJson(json: JsonObject): GrammarPoint {
            return GrammarPoint(json.getString("point"), json.getString("explanation"), json.getString("example"))
        }
    }
}

/** The result of the translation step: the whole conversation in the target language, with study notes. */
data class Translation(
    val title: String,
    // The variety of the language that was used (for example "Mexican Spanish").
    val varietyUsed: String,
    // Exactly one entry for each conversation turn, in the same order.
    val lines: List<TranslatedLine>,
    // 2 to 4 reusable phrases, the most useful first.
    val keyPhrases: List<KeyPhrase>,
    val grammarPoints: List<GrammarPoint>,
    // Short notes on etiquette or customs that matter for this exchange.
    val cultureNotes: List<String>,
    val safetyNote: String,
    // The learner's main message as a simple and a fuller version (at most one of each). It comes last and is optional,
    // so an older reply or saved translation without it still reads.
    val versions: List<Version> = emptyList(),
) {
    /** This translation as a JSON object with the keys of the prompts, in the prompts' order. */
    fun toJson(): JsonObject {
        val linesJson = ArrayList<Any?>()
        for (line in lines) {
            linesJson.add(line.toJson())
        }
        val versionsJson = ArrayList<Any?>()
        for (version in versions) {
            versionsJson.add(version.toJson())
        }
        val keyPhrasesJson = ArrayList<Any?>()
        for (keyPhrase in keyPhrases) {
            keyPhrasesJson.add(keyPhrase.toJson())
        }
        val grammarPointsJson = ArrayList<Any?>()
        for (grammarPoint in grammarPoints) {
            grammarPointsJson.add(grammarPoint.toJson())
        }
        val json: JsonObject = LinkedHashMap()
        json["title"] = title
        json["variety_used"] = varietyUsed
        json["lines"] = linesJson
        json["versions"] = versionsJson
        json["key_phrases"] = keyPhrasesJson
        json["grammar_points"] = grammarPointsJson
        json["culture_notes"] = cultureNotes
        json["safety_note"] = safetyNote
        return json
    }

    companion object {
        /**
         * Reads a translation from [json]. Throws JsonException, naming the field, when one is missing or wrong, and
         * when there are no lines.
         */
        fun fromJson(json: JsonObject): Translation {
            // The fields are read in this order on purpose: when several are wrong, the first one is named, and that
            // message goes into the next try's prompt, so the order is part of what a model is sent.
            val lines = json.getObjectList("lines", { item -> TranslatedLine.fromJson(item) })
            if (lines.isEmpty()) {
                throw JsonException("\"lines\" must not be empty")
            }
            val title = json.getString("title")
            val varietyUsed = json.getString("variety_used")
            val keyPhrases = json.getObjectList("key_phrases", { item -> KeyPhrase.fromJson(item) })
            val grammarPoints = json.getObjectList("grammar_points", { item -> GrammarPoint.fromJson(item) })
            val cultureNotes = json.getStringList("culture_notes")
            val safetyNote = json.getString("safety_note")
            // Missing or null: an older translation, which has no versions.
            var versions: List<Version> = emptyList()
            if (json["versions"] != null) {
                versions = json.getObjectList("versions", { item -> Version.fromJson(item) })
            }
            return Translation(title, varietyUsed, lines, keyPhrases, grammarPoints, cultureNotes, safetyNote, versions)
        }
    }
}

// Reads the field "speaker" of [json] and checks that it is one of the two allowed values. Throws JsonException when
// it is not. "private" means only this file uses it.
private fun readSpeaker(json: JsonObject): String {
    val speaker = json.getString("speaker")
    if (speaker != "user" && speaker != "partner") {
        throw JsonException("\"speaker\" must be \"user\" or \"partner\", found \"$speaker\"")
    }
    return speaker
}

/** [text], or "" when it is null. Used for the optional labels of a reply. */
internal fun textOrEmpty(text: String?): String {
    if (text == null) {
        return ""
    }
    return text
}
