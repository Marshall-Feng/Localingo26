package com.localingo.ai.framework

// DraftLanguage.kt
//
// What this file does: it checks that the practice conversation written for an English-speaking learner is in English,
// as the conversation prompt asks. The conversation is a draft that the learner reads and approves before it is
// translated, so it must be in their own language. The models that run on a phone (Gemma 4 E2B and E4B) often write
// it in the target language instead, and then the learner approves a draft they may not be able to read.
//
// How it fits: ConversationStep.kt gives draftLanguageProblem to askWriter (AskWriter.kt) as the step's rule check.
// When it finds a problem, askWriter asks the writer once more and says what was wrong; a second draft with the same
// problem is used anyway, and that is reported as a repair. Only English learners are checked for now: English is the
// learner language the models got wrong in the tests, and a short list of common English words tells it apart from
// the languages the app teaches.

/** A turn with fewer words than this is not judged: a short turn ("Claro, Lin", "OK!") can be in either language. */
private const val FEWEST_WORDS_TO_JUDGE: Int = 4

/**
 * Common English words that the other languages the app teaches (Spanish, Portuguese, French, German, Italian) do not
 * use as words of their own. A turn of English almost always has one of them. Words those languages share with
 * English ("a", "no", "me", "in", "on", "so", "was", "come", "do", "ok") are left out on purpose: a Spanish turn with
 * "no" in it must not pass as English.
 */
private val COMMON_ENGLISH_WORDS: Set<String> = setOf(
    "the", "you", "your", "you're", "you'll", "i'm", "i'll", "i'd", "i've", "it", "it's", "its", "is", "isn't",
    "are", "aren't", "were", "be", "been", "to", "of", "and", "for", "with", "my", "mine", "our", "us", "we",
    "we're", "they", "they're", "them", "their", "she", "her", "his", "him", "can", "can't", "could", "would",
    "should", "what", "what's", "which", "who", "when", "where", "why", "how", "this", "that", "that's", "these",
    "those", "there", "there's", "here", "please", "thank", "thanks", "hi", "hello", "hey", "yes", "yeah", "sorry",
    "excuse", "have", "haven't", "had", "did", "does", "don't", "doesn't", "didn't", "just", "but", "if", "at",
    "by", "from", "or", "about", "up", "out", "not", "all", "any", "anyone", "some", "something", "anything",
    "nothing", "one", "sure", "let's", "great", "good", "nice", "fine", "glad", "happy", "see", "know", "need",
    "want", "get", "like", "make", "take", "give", "tell", "say", "ask", "look", "wait", "help", "think", "worry",
    "mind", "maybe", "very", "really", "much", "more", "too", "then", "than", "well", "right", "now", "go",
    "going", "time", "day", "today", "tomorrow", "again", "next", "last", "first", "back", "after", "before",
    "because", "still", "only", "other", "new", "little", "lot", "thing", "things", "way", "work", "every",
)

/**
 * The problem of [conversation] for the learner of [profile], or null when there is none. For a learner whose own
 * language is English and who learns another language, the problem names the turns that are not in English, counted
 * from 1. For any other learner it is always null: their drafts are not checked.
 */
internal fun draftLanguageProblem(conversation: Conversation, profile: Profile): String? {
    // Only an English-speaking learner of another language is checked.
    if (!isEnglish(profile.preferredLanguage)) {
        return null
    }
    if (isEnglish(profile.targetLanguage)) {
        return null
    }

    // Find the turns that are long enough to judge and have no common English word.
    val wrongTurns = ArrayList<Int>()
    for (index in conversation.turns.indices) {
        val words = wordsOf(conversation.turns[index].text)
        if (words.size >= FEWEST_WORDS_TO_JUDGE && !hasCommonEnglishWord(words)) {
            wrongTurns.add(index + 1)
        }
    }
    if (wrongTurns.isEmpty()) {
        return null
    }

    // Name them, for the record and for the note of the next try.
    if (wrongTurns.size == 1) {
        return "turn ${wrongTurns[0]} is not in English, the language under \"## Write in\""
    }
    return "turns ${numberList(wrongTurns)} are not in English, the language under \"## Write in\""
}

// True when the language name [name] is English: "English", or "English" with a variety after it in brackets
// ("English (American English)").
private fun isEnglish(name: String): Boolean {
    var language = name.trim()
    val bracket = language.indexOf(" (")
    if (bracket >= 0) {
        language = language.substring(0, bracket)
    }
    return language.equals("English", ignoreCase = true)
}

// True when one of [words] is a common English word.
private fun hasCommonEnglishWord(words: List<String>): Boolean {
    for (word in words) {
        if (COMMON_ENGLISH_WORDS.contains(word)) {
            return true
        }
    }
    return false
}

/**
 * The words of [text], in lower case. A word is a run of Latin letters (accents included), with the apostrophes inside
 * it ("don't"); a curly apostrophe counts as a straight one. Each letter of another script (Chinese, Japanese, Korean,
 * Cyrillic, ...) counts as a word of its own, because Chinese and Japanese put no spaces between words. Digits and
 * punctuation are not words.
 */
internal fun wordsOf(text: String): List<String> {
    val words = ArrayList<String>()
    val current = StringBuilder()
    for (original in text) {
        // A curly apostrophe (U+2019) is read as a straight one.
        var character = original
        if (character == '\u2019') {
            character = '\''
        }

        val isLetter = Character.isLetter(character)
        val isLatin = isLetter && Character.UnicodeScript.of(character.code) == Character.UnicodeScript.LATIN
        if (isLatin) {
            current.append(character.lowercaseChar())
        } else if (character == '\'' && current.isNotEmpty()) {
            // An apostrophe inside a word stays in it; one at the end is taken off when the word ends.
            current.append(character)
        } else {
            endWord(current, words)
            if (isLetter) {
                words.add(character.toString())
            }
        }
    }
    endWord(current, words)
    return words
}

// Adds the word being read ([current]) to [words], without an apostrophe at its end, and empties [current].
private fun endWord(current: StringBuilder, words: MutableList<String>) {
    var word = current.toString()
    while (word.endsWith("'")) {
        word = word.substring(0, word.length - 1)
    }
    if (word.isNotEmpty()) {
        words.add(word)
    }
    current.setLength(0)
}

// The numbers [numbers] as English words a model reads easily: "2 and 3", "1, 2 and 4".
private fun numberList(numbers: List<Int>): String {
    val text = StringBuilder()
    for (index in numbers.indices) {
        if (index > 0 && index == numbers.size - 1) {
            text.append(" and ")
        } else if (index > 0) {
            text.append(", ")
        }
        text.append(numbers[index])
    }
    return text.toString()
}
