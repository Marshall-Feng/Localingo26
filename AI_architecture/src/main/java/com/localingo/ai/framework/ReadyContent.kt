package com.localingo.ai.framework

// ReadyContent.kt
//
// What this file does: it reads the ready content the app offers when no model can write: three common phrases for the
// learner's situation and target language, and a short, well-known joke in the learner's own language. The team
//: "If the free model is not available, maybe give some predecided examples, or some commonly used phrases
// for user to kill time... Ideally some famous jokes to help relax." The content is reviewed data, written for
// review: fallback/phrases.json and fallback/jokes.json beside the prompts (AiFiles.fallback). No model is
// needed, so it works offline and in every build.
//
// How it fits: when a writing step cannot run (its writer is busy, cannot be reached, cannot be opened, or none is
// set), the run (Run.kt) stays in Failed with everything kept and adds this content to the Failed state; the check-in
// screen shows it. AiReadWrite.readyContent gives the same content to the app at any time (Gallito's line while a step
// waits). The situation is picked by the small model's best label of the run, else "general" (situationOf).

import java.io.File

/** The key of the phrase set for any situation. */
const val GENERAL_SITUATION: String = "general"

/**
 * One ready phrase: the [simple] and [fuller] ways to say it in the target language ([fuller] may be ""), how to say it
 * ([pronunciation], may be ""), what it means in the learner's own language ([meaning]) and its [tone] ("casual",
 * "neutral" or "polite").
 */
data class ReadyPhrase(
    val simple: String,
    val fuller: String,
    val pronunciation: String,
    val meaning: String,
    val tone: String,
)

/** One short joke in the learner's own language: its [setup] and its [punchline]. */
data class ReadyJoke(val setup: String, val punchline: String)

/**
 * What the app offers when no model can write: the [situation] key whose phrases these are, the [phrases] for the
 * learner's target language (empty when the files have none for it), and a [joke] (null when there is none).
 */
data class ReadyContent(val situation: String, val phrases: List<ReadyPhrase>, val joke: ReadyJoke?)

/**
 * The ready content for the learner of [profile] in the situation [situation] (a key of labels.json, or null for
 * "general"), read from the folder [folder]. [pick] chooses the joke (the same pick gives the same joke). Gives back
 * null when the folder has neither phrases nor a joke for this learner. A file that is missing or cannot be read counts
 * as empty: ready content is a bonus and never makes anything fail.
 */
fun readyContentFor(folder: File, profile: Profile, situation: String?, pick: Int): ReadyContent? {
    val learnerCode = languageCodeOf(profile.preferredLanguage)
    val target = languageNameOf(profile.targetLanguage)

    // The phrases: the situation's set, else the general one.
    var key = GENERAL_SITUATION
    if (situation != null) {
        key = situation
    }
    val phrasesJson = readJsonOrNull(File(folder, "phrases.json"))
    var phrases = phrasesOf(phrasesJson, key, target, learnerCode)
    if (phrases.isEmpty() && key != GENERAL_SITUATION) {
        key = GENERAL_SITUATION
        phrases = phrasesOf(phrasesJson, key, target, learnerCode)
    }

    // The joke, in the learner's own language (else in English).
    val joke = jokeOf(readJsonOrNull(File(folder, "jokes.json")), learnerCode, pick)

    if (phrases.isEmpty() && joke == null) {
        return null
    }
    return ReadyContent(key, phrases, joke)
}

/**
 * The situation of a run for its ready content: the small model's best situation label in [records], when the small
 * model understood the learner's words (a try of kind "bert" with no error), else null (then "general" is used).
 */
fun situationOf(records: List<CallRecord>): String? {
    for (record in records) {
        if (record.kind != "bert" || record.error != null) {
            continue
        }
        val reply = record.reply
        if (reply == null) {
            continue
        }
        try {
            val scores = Json.parseObject(reply)
            val situations = scores["situation"]
            // The scores are ordered best first, so the first key is the best label.
            if (situations is Map<*, *>) {
                for (label in situations.keys) {
                    if (label is String) {
                        return label
                    }
                }
            }
        } catch (problem: JsonException) {
            // Scores that cannot be read give no situation.
        }
    }
    return null
}

// The phrases of the set [key] in [json] (phrases.json) for the target language [target], with meanings in the
// language [learnerCode] (else in English). A phrase without that target is left out.
private fun phrasesOf(json: JsonObject?, key: String, target: String, learnerCode: String): List<ReadyPhrase> {
    val phrases = ArrayList<ReadyPhrase>()
    if (json == null) {
        return phrases
    }
    val sets = json["sets"]
    if (sets !is Map<*, *>) {
        return phrases
    }
    val set = sets[key]
    if (set !is List<*>) {
        return phrases
    }
    for (item in set) {
        if (item !is Map<*, *>) {
            continue
        }
        val targets = item["targets"]
        if (targets !is Map<*, *>) {
            continue
        }
        val forTarget = targets[target]
        if (forTarget !is Map<*, *>) {
            continue
        }
        val simple = textOf(forTarget["simple"])
        if (simple.isEmpty()) {
            continue
        }
        phrases.add(ReadyPhrase(
            simple = simple,
            fuller = textOf(forTarget["fuller"]),
            pronunciation = textOf(forTarget["pronunciation"]),
            meaning = inLanguage(item["meaning"], learnerCode),
            tone = textOf(item["tone"]),
        ))
    }
    return phrases
}

// The joke number [pick] (counted round the list) of [json] (jokes.json), in the language [learnerCode] (else in
// English), or null when there is none.
private fun jokeOf(json: JsonObject?, learnerCode: String, pick: Int): ReadyJoke? {
    if (json == null) {
        return null
    }
    val jokes = json["jokes"]
    if (jokes !is List<*> || jokes.isEmpty()) {
        return null
    }
    var index = pick % jokes.size
    if (index < 0) {
        index = index + jokes.size
    }
    val joke = jokes[index]
    if (joke !is Map<*, *>) {
        return null
    }
    var inLanguage = joke[learnerCode]
    if (inLanguage !is Map<*, *>) {
        inLanguage = joke["en"]
    }
    if (inLanguage !is Map<*, *>) {
        return null
    }
    val setup = textOf(inLanguage["setup"])
    val punchline = textOf(inLanguage["punchline"])
    if (setup.isEmpty() || punchline.isEmpty()) {
        return null
    }
    return ReadyJoke(setup, punchline)
}

// The text of [value] in the language [code] when [value] is an object of texts by language, else its English text,
// else "".
private fun inLanguage(value: Any?, code: String): String {
    if (value !is Map<*, *>) {
        return ""
    }
    val text = textOf(value[code])
    if (text.isNotEmpty()) {
        return text
    }
    return textOf(value["en"])
}

// [value] when it is a text, trimmed, else "".
private fun textOf(value: Any?): String {
    if (value is String) {
        return value.trim()
    }
    return ""
}

// The code of the learner's own language for the files' meanings and jokes: "es" for Spanish, "zh" for Chinese
// (Mandarin), else "en".
private fun languageCodeOf(name: String): String {
    val lower = name.lowercase()
    if (lower.contains("spanish") || lower.contains("espa")) {
        return "es"
    }
    if (lower.contains("chinese") || lower.contains("mandarin")) {
        return "zh"
    }
    return "en"
}

// The name of a target language as the files key it ("Spanish", "Chinese", "English", ...): [name] without its
// variety in brackets, with Mandarin counted as Chinese.
private fun languageNameOf(name: String): String {
    var language = name.trim()
    val bracket = language.indexOf(" (")
    if (bracket >= 0) {
        language = language.substring(0, bracket)
    }
    val lower = language.lowercase()
    if (lower.contains("chinese") || lower.contains("mandarin")) {
        return "Chinese"
    }
    return language
}

// The JSON object in [file], or null when the file is missing or is not a JSON object.
private fun readJsonOrNull(file: File): JsonObject? {
    if (!file.isFile) {
        return null
    }
    try {
        return Json.parseObject(file.readText(Charsets.UTF_8))
    } catch (problem: JsonException) {
        return null
    } catch (problem: java.io.IOException) {
        return null
    }
}
