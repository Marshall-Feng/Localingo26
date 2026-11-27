package com.localingo.ai.testkit

// LanguageCheck.kt
//
// What this file does: it tells, roughly but reliably for whole sentences, which of the app's three languages a text is
// in: Chinese (by its characters), or Spanish or English (by their most common words and Spanish's accents and marks).
// It also says when a text has Japanese kana (a third language the app does not teach) and whether a pronunciation is
// pinyin (Latin letters, tone marks allowed, no Chinese characters).
//
// How it fits: the language checks of the tests (LanguagePairsCheck, LanguageDataTest) call it on every output a
// learner reads. It is test code: the app never guesses a language this way.

/** The code of the language of a text: "zh", "es", "en", "ja" (kana), or "?" when a short text cannot be told. */
object LanguageCheck {

    // Common Spanish words that English does not use as words of its own ("a", "no" and "me" are left out).
    private val SPANISH_WORDS: Set<String> = setOf(
        "de", "la", "que", "el", "en", "los", "se", "del", "las", "por", "un", "para", "con", "una", "su", "al",
        "es", "lo", "como", "pero", "sus", "le", "ya", "este", "porque", "esta", "entre", "cuando", "muy", "sin",
        "sobre", "hasta", "hay", "donde", "desde", "todo", "nos", "todos", "uno", "les", "ese", "eso", "esto", "antes",
        "unos", "yo", "otro", "otra", "tanto", "esa", "estos", "mucho", "nada", "muchos", "cual", "poco", "ella",
        "estar", "estas", "algo", "nosotros", "mi", "mis", "te", "ti", "tu", "tus", "usted", "quiero", "puede",
        "puedo", "gracias", "hola", "bien", "favor", "estoy", "eres", "soy", "tengo", "tiene", "hacer", "decir",
        "quer\u00eda", "queria", "c\u00f3mo", "qu\u00e9", "s\u00ed", "est\u00e1", "tambi\u00e9n", "m\u00e1s", "aqu\u00ed", "ahora", "ma\u00f1ana", "noche",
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

    /**
     * The language of [text]: "zh" when most of its letters are Chinese characters, "ja" when it has kana, else "es"
     * or "en" by which language's common words it has more of (Spanish's accents and marks count for Spanish), or
     * "?" when the text has fewer than three words and no Chinese or kana.
     */
    fun languageOf(fullText: String): String {
        // Words in quotes or brackets are words being explained (an explanation in Chinese may quote the Spanish
        // phrase it teaches): only the rest counts, when there is a rest.
        var text = QUOTED.replace(fullText, " ")
        if (text.isBlank()) {
            text = fullText
        }
        var han = 0
        var kana = 0
        var latin = 0
        for (character in text) {
            val code = character.code
            if (code in 0x3040..0x30FF) {
                kana = kana + 1
            } else if (code in 0x4E00..0x9FFF) {
                han = han + 1
            } else if (Character.isLetter(character)) {
                latin = latin + 1
            }
        }
        if (kana > 0) {
            return "ja"
        }
        if (han > 0 && han * 3 >= latin) {
            // A Chinese sentence may hold a name or a word in Latin letters, but a Chinese character is a whole word,
            // about as much as three Latin letters.
            return "zh"
        }
        val words = wordsOf(text)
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
            if ("\u00bf\u00a1\u00f1\u00e1\u00e9\u00ed\u00f3\u00fa".indexOf(character) >= 0) {
                spanish = spanish + 1
            }
        }
        if (words.size < 3 && spanish == english) {
            return "?"
        }
        if (spanish > english) {
            return "es"
        }
        if (english > spanish) {
            return "en"
        }
        return "?"
    }

    // A part in quotes or brackets: straight, curly, Chinese corner and full-width quotes and brackets.
    private val QUOTED: Regex = Regex(
        "\"[^\"]*\"|'[^']*'|\u2018[^\u2019]*\u2019|\u201c[^\u201d]*\u201d|\u300c[^\u300d]*\u300d|" +
            "\uff08[^\uff09]*\uff09|\\([^)]*\\)",
    )

    /** True when [text] is pinyin: it has Latin letters and no Chinese characters (tone marks and numbers allowed). */
    fun isPinyin(text: String): Boolean {
        var letters = 0
        for (character in text) {
            if (character.code in 0x4E00..0x9FFF) {
                return false
            }
            if (Character.isLetter(character)) {
                letters = letters + 1
            }
        }
        return letters > 0
    }

    // The words of [text] in lower case: runs of letters and apostrophes.
    private fun wordsOf(text: String): List<String> {
        val words = ArrayList<String>()
        val current = StringBuilder()
        for (character in text.lowercase()) {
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
}
