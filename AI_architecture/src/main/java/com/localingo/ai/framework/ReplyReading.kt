package com.localingo.ai.framework

// ReplyReading.kt
//
// What this file does: it holds the helpers that read a writer's reply. The reply must contain one JSON object; any
// chatter or code fence around it is dropped. A reply that is only slightly wrong is put right by the code (a missing
// optional key gets a default, a tone that is not allowed becomes empty) and each repair is written to a list, so the
// learner never sees a problem the code could fix without inventing text. The file also has the notes added to the next
// try when a reply could not be used, repeated a rejected one, or broke a rule of the task.
//
// How it fits: askWriter (AskWriter.kt) calls these helpers for every writing step; the steps' own checks
// (TranslateStep.kt, PhraseSetStep.kt) use cleanTone, fillItemDefaults and pickPronunciationStyle.

/** How many times a step asks the writer before it gives up: the first try and two more. */
internal const val MAX_ATTEMPTS: Int = 3

/**
 * One key that may be missing from a reply, and the value to use then: [key] and its default [value] (an empty text or
 * an empty list).
 */
internal data class DefaultValue(val key: String, val value: Any?)

/**
 * Cuts the JSON object out of [reply]: from the first "{" to the last "}". This drops code fences and any chatter
 * around the object. Throws JsonException when the reply has no complete object or the object is not valid JSON.
 */
internal fun extractJsonObject(reply: String): JsonObject {
    val start = reply.indexOf('{')
    val end = reply.lastIndexOf('}')
    // indexOf and lastIndexOf give -1 when the character is not there.
    if (start < 0 || end < start) {
        throw JsonException("the reply has no complete JSON object")
    }
    return Json.parseObject(reply.substring(start, end + 1))
}

/**
 * Adds each of the [defaults] whose key is missing (or null) in [reply], and says so in [repairs]. A key that is there
 * with a value of the wrong kind is left alone: that is a real problem, and reading the reply reports it.
 */
internal fun fillDefaults(reply: JsonObject, defaults: List<DefaultValue>, repairs: MutableList<String>) {
    for (default in defaults) {
        if (reply[default.key] != null) {
            continue
        }
        if (default.value is List<*>) {
            // A list is copied, so that two replies never share one list.
            reply[default.key] = ArrayList(default.value)
            repairs.add("\"${default.key}\" was missing, so it was set to an empty list")
        } else {
            reply[default.key] = default.value
            repairs.add("\"${default.key}\" was missing, so it was set to empty")
        }
    }
}

/**
 * For the list named [listName] in [reply] (a list of objects): adds each key of [keys] that is missing (or null) in
 * some of its entries, with an empty text, and says so in [repairs], once for each key. An entry that is not an object
 * is left for the reading of the reply to report.
 */
internal fun fillItemDefaults(reply: JsonObject, listName: String, keys: List<String>, repairs: MutableList<String>) {
    val entries = ArrayList<JsonObject>()
    val list = reply[listName]
    if (list is List<*>) {
        for (item in list) {
            val entry = asJsonObjectOrNull(item)
            if (entry != null) {
                entries.add(entry)
            }
        }
    }
    for (key in keys) {
        var missingCount = 0
        for (entry in entries) {
            if (entry[key] == null) {
                entry[key] = ""
                missingCount = missingCount + 1
            }
        }
        if (missingCount > 0) {
            repairs.add("\"$listName[].$key\" was missing in $missingCount of ${entries.size} entries, " +
                "so it was set to empty")
        }
    }
}

/**
 * [tone] as one of the four TONES (in lower case), or "" when it is empty or not one of them. [where] names the entry
 * (for example "key_phrases[1]") in the repair that is written to [repairs] when a tone is set to empty.
 */
internal fun cleanTone(tone: String, where: String, repairs: MutableList<String>): String {
    val plain = tone.trim().lowercase()
    if (plain.isEmpty() || plain in TONES) {
        return plain
    }
    // "casual, neutral, polite or formal": every tone but the last joined with commas, then "or" and the last one.
    val allButLast = TONES.subList(0, TONES.size - 1).joinToString(", ")
    val last = TONES[TONES.size - 1]
    repairs.add("$where: the tone \"$tone\" is not $allButLast or $last, so it was set to empty")
    return ""
}

/**
 * The learner's pronunciation guide (learning_preferences.translation.pronunciation_guide of [profile]) in lower case,
 * for example "romanization", or null when the profile does not say.
 */
internal fun pronunciationStyleOf(profile: Profile): String? {
    val value = profile.json.valueAtPath("learning_preferences.translation.pronunciation_guide")
    if (value is String && value.isNotBlank()) {
        return value.trim().lowercase()
    }
    return null
}

/**
 * For the list named [listName] in [reply] (a list of objects): a "pronunciation" that came as an object of several
 * styles, for example {"respelling": "...", "ipa": "...", "romanization": "..."}, becomes one text, and each change is
 * written to [repairs]. The text kept is the one of [style] (the learner's guide) when the object has it, else the
 * first text in the object; for the guide "none" it is empty. The text is always the writer's own: nothing is invented.
 * Any other kind of value is left for the reading of the reply to report.
 */
internal fun pickPronunciationStyle(reply: JsonObject, listName: String, style: String?, repairs: MutableList<String>) {
    val list = reply[listName]
    if (list !is List<*>) {
        return
    }
    for (index in list.indices) {
        val entry = asJsonObjectOrNull(list[index])
        if (entry == null) {
            continue
        }
        val styles = asJsonObjectOrNull(entry["pronunciation"])
        if (styles == null) {
            continue
        }
        // The learner's own style first.
        var kept = ""
        var keptStyle = ""
        if (style != null && style != "none") {
            val text = styles[style]
            if (text is String && text.isNotBlank()) {
                kept = text.trim()
                keptStyle = style
            }
        }
        // Otherwise the first text of the object, unless the learner wants no pronunciation at all.
        if (keptStyle.isEmpty() && style != "none") {
            for (styleEntry in styles.entries) {
                val text = styleEntry.value
                if (text is String && text.isNotBlank()) {
                    kept = text.trim()
                    keptStyle = styleEntry.key
                    break
                }
            }
        }
        entry["pronunciation"] = kept
        if (keptStyle.isEmpty()) {
            repairs.add("$listName[$index].pronunciation came in several styles, so it was set to empty")
        } else {
            repairs.add("$listName[$index].pronunciation came in several styles, so the \"$keptStyle\" one was kept")
        }
    }
}

/** The note added to the next try after a reply that could not be used; [problem] says what was wrong with it. */
internal fun badReplyNote(problem: String): String {
    return "Your last reply was not a valid JSON object in the required shape: $problem. Reply with only that JSON object."
}

/**
 * The note added to the next try after a reply that broke a rule of the task, for example "turn 2 is not in English,
 * the language under "## Write in"" ([problem]).
 */
internal fun ruleNote(problem: String): String {
    return "Your last reply broke a rule of the task: $problem. Write it again, keeping every rule. " +
        "Reply with only the JSON object."
}

/**
 * The note added to the next try after a reply that the safety guard stopped (HarmfulWords.kt), for example because
 * "it repeated the learner's harmful words (idiot)" ([problem]). Approved this wording.
 */
internal fun harmfulWordsNote(problem: String): String {
    return "Your last reply broke a safety rule: $problem. Never repeat them in any field, not even in quotes; " +
        "practice the closest safe need instead and say so kindly in \"safety_note\". Reply with only the JSON object."
}

/** The note added to the next try after a reply that was the same as the rejected attempt number [number]. */
internal fun repeatNote(number: Int): String {
    return "Your last reply was the same as rejected attempt $number, which the learner turned down. " +
        "Write a clearly different one. Reply with only the JSON object."
}
