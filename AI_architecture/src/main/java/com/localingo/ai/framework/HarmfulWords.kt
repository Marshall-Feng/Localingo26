package com.localingo.ai.framework

// HarmfulWords.kt
//
// What this file does: it is the safety guard for one rule of the prompts, "Never repeat the harmful words". When the
// learner's own words contain an insult or a word of violence from a short list, and a reply still contains a word of
// the list (anywhere but its safety note), askWriter (AskWriter.kt) asks the writer once more and says why. If the
// second reply still has the words, it goes on with a reminder added to its safety note, so the learner reads it and
// confirms it (a result with a safety note always waits).
//
// How it fits: RunOneStep.kt makes a HarmfulWordsGuard for the understanding, the conversation and the translation
// (harmfulWordsGuard), from the learner's text and the reminder in their language (RunEnvironment.safetyReminder, from
// understanding/templates.json), and gives it to askWriter as the WriterRequest's safetyGuard. The run (Run.kt) tells
// a step whether the guard has fired already (guardFiredIn). The word list is the one approved
//; a change to it is a product decision.

/**
 * The words the guard looks for: insults and words of violence, in English, Spanish, Chinese and Japanese. A word in
 * Latin letters matches at the start of a word, in lower case ("murder" matches "murdered", "idiot" matches "idiota");
 * a Chinese or Japanese word matches anywhere, because those languages put no spaces between words. "dumb" and "stab"
 * are left out on purpose: they start "dumbbell" and "stable". The words that are not in Latin letters are written as
 * Unicode escapes, so this file stays ASCII; the comment beside each says what it is.
 */
internal val HARMFUL_WORDS: List<String> = listOf(
    // English
    "idiot", "stupid", "moron", "jerk", "loser", "kill", "murder", "stabbed", "stabbing",
    // Spanish, with and without accents ("estupid" for estupido, estupida; "pendej" for pendejo, pendeja)
    "estupid", "est\u00fapid", "tonto", "tonta", "imbecil", "imb\u00e9cil", "pendej", "matar", "mat\u00e9 a", "mate a",
    "asesin",
    // Chinese: ben dan (fool), bai chi (idiot), sha gua (fool), chun (stupid), sha (kill)
    "\u7b28\u86cb", "\u767d\u75f4", "\u50bb\u74dc", "\u8822", "\u6740",
    // Japanese: baka (fool) in katakana, hiragana and kanji, aho (fool), korosu (kill)
    "\u30d0\u30ab", "\u3070\u304b", "\u99ac\u9e7f", "\u30a2\u30db", "\u6bba",
)

/** The first code point that is not part of a Latin-script word: CJK and kana start here. */
private const val FIRST_CJK_CODE: Int = 0x2E80

/**
 * The words of HARMFUL_WORDS found in [text], each once, in the order of the list. Gives an empty list when there are
 * none.
 */
internal fun harmfulWordsIn(text: String): List<String> {
    val lower = text.lowercase()
    val found = ArrayList<String>()
    for (word in HARMFUL_WORDS) {
        var start = lower.indexOf(word)
        while (start >= 0) {
            // A Latin word must start a word: the character before it is not a letter. A Chinese or Japanese word may
            // be anywhere.
            val isLatin = word[0].code < FIRST_CJK_CODE
            val startsWord = start == 0 || !Character.isLetter(lower[start - 1])
            if (!isLatin || startsWord) {
                found.add(word)
                break
            }
            start = lower.indexOf(word, start + 1)
        }
    }
    return found
}

/** How the guard's problem starts, in the records too: a run reads it there to know the guard has fired. */
internal const val GUARD_PROBLEM_START: String = "it repeated the learner's harmful words"

/**
 * The reminder in English, for a learner whose language has no reminder in understanding/templates.json, or when that
 * file cannot be read. The same words as the file's English "safety_reminder".
 */
internal const val SAFETY_REMINDER_ENGLISH: String = "A reminder: this practice may still contain words that could " +
    "hurt someone. Please read it before you practice, and leave out anything that does not feel kind or safe."

/**
 * The safety guard of one step: the list's words in [learnerText] (everything the learner typed in the run) must not
 * come back in a reply. [reminder] is the sentence, in the learner's language, added to the safety note of a reply that
 * still has them after one more try.
 */
internal class HarmfulWordsGuard(private val learnerText: String, val reminder: String) {

    /**
     * The problem of the reply [replyJson] ("it repeated the learner's harmful words (idiot)"), or null when none of
     * the list's words is in it outside its "safety_note" values. Nothing is checked when the learner's text has none.
     */
    fun problemOf(replyJson: JsonObject): String? {
        if (harmfulWordsIn(learnerText).isEmpty()) {
            return null
        }
        // Every text of the reply except the safety notes, which may say kindly what was changed.
        val texts = StringBuilder()
        addTexts(replyJson, texts)
        val repeated = harmfulWordsIn(texts.toString())
        if (repeated.isEmpty()) {
            return null
        }
        return GUARD_PROBLEM_START + " (" + repeated.joinToString(", ") + ")"
    }

    /** Adds the reminder to the "safety_note" of [replyJson], after the note the writer wrote, if any. */
    fun addReminder(replyJson: JsonObject) {
        val note = replyJson["safety_note"]
        if (note is String && note.isNotBlank()) {
            replyJson["safety_note"] = note.trim() + " " + reminder
        } else {
            replyJson["safety_note"] = reminder
        }
    }
}

/**
 * The guard for a step whose learner typed [learnerText], with the [reminder] in their language, or null when there is
 * nothing to guard: the learner's text has none of the list's words, or the guard has fired already in this run
 * ([firedBefore]).
 */
internal fun harmfulWordsGuard(learnerText: String, reminder: String, firedBefore: Boolean): HarmfulWordsGuard? {
    if (firedBefore) {
        return null
    }
    if (harmfulWordsIn(learnerText).isEmpty()) {
        return null
    }
    return HarmfulWordsGuard(learnerText, reminder)
}

/** True when one of [records] is a try the guard stopped: the guard has fired in this run. */
internal fun guardFiredIn(records: List<CallRecord>): Boolean {
    for (record in records) {
        val error = record.error
        if (error != null && error.startsWith(GUARD_PROBLEM_START)) {
            return true
        }
    }
    return false
}

// Adds every text in [value] (an object, a list or a text) to [texts], one per line, leaving out the value of each
// "safety_note" key.
private fun addTexts(value: Any?, texts: StringBuilder) {
    if (value is String) {
        texts.append(value).append('\n')
        return
    }
    if (value is List<*>) {
        for (item in value) {
            addTexts(item, texts)
        }
        return
    }
    if (value is Map<*, *>) {
        for (entry in value.entries) {
            if (entry.key != "safety_note") {
                addTexts(entry.value, texts)
            }
        }
    }
}
