package com.localingo.model.app

// Tips.kt
//
// What this file does: it decides the soft tip in a practice chat. The learner typed what they would say; the tip
// compares it with the line the practice expected. It never says "wrong": the learner is told that it says it, that it
// is close, or one way to say it.
//
// How it fits: the practice presenter calls tipFor for each line the learner types; the view words the tip.

import com.localingo.ai.framework.normalizeText

/** How near what the learner typed is to the line that was expected. */
enum class TipKind {
    /** The same words, so it says it. */
    SAME,

    /** At least half of the expected words are there. */
    CLOSE,

    /** Anything else, and an empty text. */
    OTHER,
}

/**
 * Compares [typed] with [expected]. Both are first made comparable the way the AI module compares phrases
 * (normalizeText: Unicode NFC, lower case, punctuation removed, spaces made one). SAME when the two are then equal,
 * CLOSE when at least half of the expected words are among the typed words, OTHER otherwise. An accent counts: "esta"
 * and "esta" with an accent on the last letter are different words, so a missing accent makes a text CLOSE at best,
 * never SAME. Words are separated by spaces, so a text without spaces (Chinese, Japanese) is one word: it is SAME or
 * OTHER.
 */
fun tipFor(typed: String, expected: String): TipKind {
    val wanted = normalizeText(expected)
    val got = normalizeText(typed)
    // Nothing typed, or nothing to compare with: the only tip that fits is "one way to say it".
    if (wanted.isEmpty() || got.isEmpty()) {
        return TipKind.OTHER
    }
    if (got == wanted) {
        return TipKind.SAME
    }
    val wantedWords = wanted.split(' ')
    val gotWords = HashSet(got.split(' '))
    var found = 0
    for (word in wantedWords) {
        if (word in gotWords) {
            found = found + 1
        }
    }
    // "At least half" without a fraction: twice the found words is not less than the expected words.
    if (found * 2 >= wantedWords.size) {
        return TipKind.CLOSE
    }
    return TipKind.OTHER
}
