package com.localingo.controller.checkin

// CheckInFacts.kt
//
// What this file does: it holds small facts the check-in's pages show beside the chat: a key phrase of a translation
// (KeyLine), the payoff of a finished check-in (Payoff), and what
// Gallito will remember from the profile update. They are plain data with no display text; the texts are the model's,
// as it wrote them.
//
// How it fits: chatOf (CheckInChat.kt) and CheckInPresenter build these from the run of the AI module; the check-in
// pages (TranslationPage, DonePage) draw them.

import com.localingo.ai.framework.KeyPhrase
import com.localingo.ai.framework.ProfileAdditions
import com.localingo.ai.framework.RunView
import com.localingo.ai.framework.Translation
import com.localingo.ai.framework.Version

/**
 * One key phrase of a translation that waits for the learner: the phrase in the language learned ([target]), its
 * [meaning] in the learner's own language, and its labels ([function], [tone], [region]; "" when the model gave none).
 */
data class KeyLine(val target: String, val meaning: String, val function: String, val tone: String, val region: String)

/**
 * The payoff of a finished check-in ("Now you can say it"): the [sentence] the learner could not say, in the language
 * learned (the simple version), its [meaning] in the learner's own words, and the key [phrases].
 */
data class Payoff(val sentence: String, val meaning: String, val phrases: List<KeyLine>)

/** The most items the done page lists under "Gallito will remember". */
internal const val REMEMBER_MAX: Int = 4

/** The key phrases of [translation] that have a text, as lines for the pages, in order. */
internal fun keyLinesOf(translation: Translation): List<KeyLine> {
    val lines = ArrayList<KeyLine>()
    for (phrase in translation.keyPhrases) {
        if (phrase.target.isNotBlank()) {
            lines.add(keyLineOf(phrase))
        }
    }
    return lines
}

// One key phrase as a line for the pages.
private fun keyLineOf(phrase: KeyPhrase): KeyLine {
    return KeyLine(phrase.target, phrase.meaning, phrase.function, phrase.tone, phrase.region)
}

/**
 * The first version of [translation] with the level [level] ("simple" or "fuller"), or null when it has none. Only the
 * first one counts, even when its text is blank.
 */
internal fun versionOf(translation: Translation, level: String): Version? {
    for (version in translation.versions) {
        if (version.level == level) {
            return version
        }
    }
    return null
}

/**
 * The payoff of the finished check-in [run]: the simple version of the main message (the sentence the learner could not
 * say), what they wanted to say, and the key phrases. Null when there is no translation, or its simple version is
 * missing or blank (an older translation): the page then shows no payoff.
 */
internal fun payoffOf(run: RunView): Payoff? {
    val translation = run.translation
    if (translation == null) {
        return null
    }
    val simple = versionOf(translation, "simple")
    if (simple == null || simple.target.isBlank()) {
        return null
    }
    // What the learner wanted to say, from the approved situation ("" when there is none).
    var meaning = ""
    val situation = run.situation
    if (situation != null) {
        meaning = situation.intendedMessage
    }
    return Payoff(simple.target, meaning, keyLinesOf(translation))
}

/**
 * What Gallito will remember, from what the profile update added ([additions]): the short items it put into lists of
 * the profile, in the learner's own language (the prompt asks for the language under "Write in"), at most
 * REMEMBER_MAX, each once. The phrases it keeps for practice are in the target language and the learner sees them
 * elsewhere, so they are left out. A session steered to a safer practice (redirected) adds nothing, so the list is
 * empty; so it is with no additions (null). The items are a few words each, not sentences: the page lists them.
 */
internal fun rememberOf(additions: ProfileAdditions?): List<String> {
    val facts = ArrayList<String>()
    if (additions == null || additions.redirected) {
        return facts
    }
    for (addition in additions.applied) {
        if (addition.path.endsWith("phrases_practicing")) {
            continue
        }
        // A list of strings gets a string; a list of objects gets an object, whose key field names the item: the first
        // of "mistake", "type" and "role" that is there (and only when it is a string).
        val value = addition.value
        var text: String? = null
        if (value is String) {
            text = value
        } else if (value is Map<*, *>) {
            var keyValue: Any? = value["mistake"]
            if (keyValue == null) {
                keyValue = value["type"]
            }
            if (keyValue == null) {
                keyValue = value["role"]
            }
            if (keyValue is String) {
                text = keyValue
            }
        }
        if (text == null) {
            continue
        }
        // Blank items are left out, and an item already listed is not listed twice.
        val fact = text.trim()
        if (fact.isEmpty() || facts.contains(fact)) {
            continue
        }
        facts.add(fact)
        if (facts.size == REMEMBER_MAX) {
            break
        }
    }
    return facts
}
