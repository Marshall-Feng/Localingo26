package com.localingo.ai.framework

// TextLanguage.kt
//
// What this file does: it tells which of the app's three languages a text a model wrote is in: Chinese (by its
// characters), or Spanish or English (by their most common words, and Spanish's accents and marks). Words in quotes or
// brackets do not count, because an explanation often quotes the phrase it explains. A short text that cannot be told
// apart is "unknown", and every check treats unknown as fine: a check only acts on a text it is sure about.
//
// How it fits: the language checks of the writing steps use it (DraftLanguage.kt for the conversation draft,
// TranslateStep.kt and PhraseSetStep.kt for explanations and target lines), to hold a model to the prompts' own rule:
// explanations in the learner's language ("## Write in"), practice in the target language. This version teaches
// English, Spanish and Chinese only.

/** The code of one of the app's three languages: "en", "es" or "zh". */
const val ENGLISH_CODE: String = "en"
const val SPANISH_CODE: String = "es"
const val CHINESE_CODE: String = "zh"

/** The code of a text whose language cannot be told (too short, or none of the three). */
const val UNKNOWN_LANGUAGE: String = "?"

// Common Spanish words that English does not use as words of its own ("a", "no" and "me" are left out).
private val SPANISH_WORDS: Set<String> = setOf(
    "de", "la", "que", "el", "en", "los", "se", "del", "las", "por", "un", "para", "con", "una", "su", "al",
    "es", "lo", "como", "pero", "sus", "le", "ya", "este", "porque", "esta", "entre", "cuando", "muy", "sin",
    "sobre", "hasta", "hay", "donde", "desde", "todo", "nos", "todos", "uno", "les", "ese", "eso", "esto", "antes",
    "unos", "yo", "otro", "otra", "tanto", "esa", "estos", "mucho", "nada", "muchos", "cual", "poco", "ella",
    "estar", "estas", "algo", "nosotros", "mi", "mis", "te", "ti", "tu", "tus", "usted", "quiero", "puede",
    "puedo", "gracias", "hola", "bien", "favor", "estoy", "eres", "soy", "tengo", "tiene", "hacer", "decir",
    "queria", "ahora", "noche",
)

// Common English words that Spanish does not use as words of its own.
private val ENGLISH_WORDS: Set<String> = setOf(
    "the", "you", "your", "i'm", "it", "it's", "is", "are", "to", "of", "and", "for", "with", "my", "can",
    "could", "would", "what", "this", "that", "please", "thank", "thanks", "hi", "hello", "yes", "sorry", "we",
    "they", "have", "be", "how", "just", "but", "if", "at", "there", "here", "sure", "great", "good", "see",
    "not", "know", "need", "want", "get", "like", "about", "when", "where", "who", "why", "from", "our", "will",
    "was", "were", "been", "did", "does", "don't", "very", "really", "much", "more", "then", "than", "well",
    "right", "now", "time", "today", "tomorrow", "help", "wanted", "said", "couldn't", "an", "on", "in",
)

// The letters and marks only Spanish uses among the three: the inverted marks, n with a tilde, and accented vowels.
private const val SPANISH_MARKS: String = "\u00bf\u00a1\u00f1\u00e1\u00e9\u00ed\u00f3\u00fa"

// A part in quotes or brackets: straight, curly, Chinese corner and full-width quotes and brackets.
private val QUOTED: Regex = Regex(
    "\"[^\"]*\"|'[^']*'|\u2018[^\u2019]*\u2019|\u201c[^\u201d]*\u201d|\u300c[^\u300d]*\u300d|" +
        "\uff08[^\uff09]*\uff09|\\([^)]*\\)",
)

/**
 * The code of the language a learner's profile names as [name] ("English", "Spanish", "Chinese", "Chinese
 * (Mandarin)", "Mandarin Chinese (Simplified)"), or null for any other language.
 */
fun languageCodeOfName(name: String): String? {
    val lower = name.trim().lowercase()
    if (lower.startsWith("english")) {
        return ENGLISH_CODE
    }
    if (lower.startsWith("spanish") || lower.startsWith("espa")) {
        return SPANISH_CODE
    }
    if (lower.contains("chinese") || lower.contains("mandarin")) {
        return CHINESE_CODE
    }
    return null
}

/**
 * The language of [fullText]: "zh" when Chinese characters are about a third or more of its letters, else "es" or
 * "en" by which language's common words it has more of (Spanish's marks count for Spanish), else UNKNOWN_LANGUAGE.
 * Quoted and bracketed words are left out when anything else is left.
 */
fun textLanguage(fullText: String): String {
    var text = QUOTED.replace(fullText, " ")
    if (text.isBlank()) {
        text = fullText
    }
    var han = 0
    var latin = 0
    for (character in text) {
        if (isChineseCharacter(character)) {
            han = han + 1
        } else if (Character.isLetter(character)) {
            latin = latin + 1
        }
    }
    // A Chinese character is a whole word, about as much as three Latin letters.
    if (han > 0 && han * 3 >= latin) {
        return CHINESE_CODE
    }
    val words = lowerWordsOf(text)
    var spanish = 0
    var english = 0
    for (word in words) {
        if (SPANISH_WORDS.contains(word)) {
            spanish = spanish + 1
        }
        if (ENGLISH_WORDS.contains(word)) {
            english = english + 1
        }
    }
    for (character in text) {
        if (SPANISH_MARKS.indexOf(character) >= 0) {
            spanish = spanish + 1
        }
    }
    if (words.size < 3 && spanish == english) {
        return UNKNOWN_LANGUAGE
    }
    if (spanish > english) {
        return SPANISH_CODE
    }
    if (english > spanish) {
        return ENGLISH_CODE
    }
    return UNKNOWN_LANGUAGE
}

/**
 * True when [text] is surely not in the language [code]: its language can be told and is another one, and it has not
 * one common word of [code] (an English note that quotes Spanish words unquoted, "estar, not ser", is still English);
 * or, for Chinese, it has three or more letters and not one Chinese character. False when it cannot be told.
 */
fun isSurelyNotIn(text: String, code: String): Boolean {
    if (code == CHINESE_CODE && !hasChineseCharacter(text)) {
        var letters = 0
        for (character in text) {
            if (Character.isLetter(character)) {
                letters = letters + 1
            }
        }
        return letters >= 3
    }
    val found = textLanguage(text)
    if (found == UNKNOWN_LANGUAGE || found == code) {
        return false
    }
    // A text with a common word of the expected language may only quote the other one.
    return commonWordsIn(text, code) == 0
}

// How many common words of the language [code] ("en" or "es") [text] has; 0 for Chinese, which has no word list.
private fun commonWordsIn(text: String, code: String): Int {
    var words: Set<String> = emptySet()
    if (code == ENGLISH_CODE) {
        words = ENGLISH_WORDS
    } else if (code == SPANISH_CODE) {
        words = SPANISH_WORDS
    }
    var count = 0
    for (word in lowerWordsOf(text)) {
        if (words.contains(word)) {
            count = count + 1
        }
    }
    return count
}

/** True when [text] has a Chinese character. */
fun hasChineseCharacter(text: String): Boolean {
    for (character in text) {
        if (isChineseCharacter(character)) {
            return true
        }
    }
    return false
}

/** True when [text] has a letter of any script (a pronunciation of only "..." has none). */
fun hasLetter(text: String): Boolean {
    for (character in text) {
        if (Character.isLetter(character)) {
            return true
        }
    }
    return false
}

// True when [character] is in the main block of Chinese characters.
private fun isChineseCharacter(character: Char): Boolean {
    return character.code in 0x4E00..0x9FFF
}

// The words of [text] in lower case: runs of letters and apostrophes, with accents taken off Spanish vowels so that
// "queria" and "quer\u00eda" are the same word.
private fun lowerWordsOf(text: String): List<String> {
    val words = ArrayList<String>()
    val current = StringBuilder()
    for (original in text.lowercase()) {
        var character = original
        if (character == '\u00e1') {
            character = 'a'
        } else if (character == '\u00e9') {
            character = 'e'
        } else if (character == '\u00ed') {
            character = 'i'
        } else if (character == '\u00f3') {
            character = 'o'
        } else if (character == '\u00fa') {
            character = 'u'
        }
        if (Character.isLetter(character) || character == '\'') {
            current.append(character)
        } else {
            if (current.isNotEmpty()) {
                words.add(current.toString())
            }
            current.setLength(0)
        }
    }
    if (current.isNotEmpty()) {
        words.add(current.toString())
    }
    return words
}
