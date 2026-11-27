package com.localingo.ai.framework

// NormalizeText.kt
//
// What this file does: it turns a text into a form in which two texts can be compared fairly: the same letters in the
// same order count as equal, whatever their capital letters, punctuation and spacing.
//
// How it fits: phrases are compared in this form everywhere: the key phrases of a translation against its lines, new
// phrases against the phrases the learner already has, a reply against a rejected one, and the small understanding
// model reads words in this form. The app's own code (saved data, presenters) uses it too.

import java.text.Normalizer

// Any punctuation character in any script. "\p{P}" is the Unicode class of punctuation; it covers, for example, the
// Spanish inverted question and exclamation marks and the full-width marks of Chinese and Japanese.
private val PUNCTUATION: Regex = Regex("\\p{P}")

// One or more whitespace or separator characters in a row. "\s" is ordinary whitespace and "\p{Z}" the Unicode
// separators, which include the wide space used in Chinese and Japanese.
private val SPACES: Regex = Regex("[\\s\\p{Z}]+")

/**
 * The comparable form of [text]: Unicode-normalized (NFC), in lower case, with punctuation removed in any script and
 * every run of spaces made one space, with no space at either end. For example "  Hola, Que tal? " and "hola que tal"
 * become the same text.
 */
fun normalizeText(text: String): String {
    // NFC makes different ways of writing the same letter equal: the single character U+00E9 ("e" with an accent)
    // and "e" followed by the combining accent U+0301 become the same character.
    val composed = Normalizer.normalize(text, Normalizer.Form.NFC)
    val lowerCase = composed.lowercase()
    val withoutPunctuation = lowerCase.replace(PUNCTUATION, "")
    val singleSpaced = withoutPunctuation.replace(SPACES, " ")
    return singleSpaced.trim()
}
