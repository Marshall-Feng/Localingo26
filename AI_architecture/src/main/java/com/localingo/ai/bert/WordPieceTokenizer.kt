package com.localingo.ai.bert

// WordPieceTokenizer.kt
//
// What this file does: it is the WordPiece tokenizer of BERT models. It splits a text into words (lower case and
// without accents when the model wants that; every punctuation mark and every Chinese, Japanese or Korean ideograph is
// a word of its own), then splits each word into the longest pieces of the vocabulary, from the start; a piece that
// continues a word is written with "##" in front.
//
// How it fits: tokenizerFromPack (Tokenizer.kt) makes it from a pack whose tokenizer type is "wordpiece".

import java.text.Normalizer

/**
 * WordPiece. [vocabulary] is the word list in id order. [lowercase] and [stripAccents] say whether the model reads its
 * text in lower case and without accents (a BERT model's settings say). The ids of a text are [startId] (BERT's "[CLS]"
 * token), the pieces, then [endId] (BERT's "[SEP]" token). Throws IllegalArgumentException when a special id is not in
 * the vocabulary.
 */
class WordPieceTokenizer(
    private val vocabulary: List<String>,
    override val unknownId: Int,
    private val startId: Int,
    private val endId: Int,
    private val lowercase: Boolean,
    private val stripAccents: Boolean,
) : Tokenizer {

    init {
        val allInside = unknownId in vocabulary.indices && startId in vocabulary.indices && endId in vocabulary.indices
        if (!allInside) {
            throw IllegalArgumentException(
                "an id of a special token is not in the vocabulary of ${vocabulary.size} words")
        }
    }

    // The id of each word of the vocabulary. When a word is listed twice, the first id wins.
    private val idOf: HashMap<String, Int> = HashMap(vocabulary.size * 2)

    init {
        for (id in vocabulary.indices) {
            idOf.putIfAbsent(vocabulary[id], id)
        }
    }

    // A word longer than this many characters is unknown as a whole (BERT's own limit).
    private val maxWordLength: Int = 100

    override fun encode(text: String): IntArray {
        val ids = ArrayList<Int>()
        ids.add(startId)
        for (word in basicWords(text)) {
            ids.addAll(wordPieces(word))
        }
        ids.add(endId)
        return ids.toIntArray()
    }

    // The words of [text] before the pieces are looked up: white space separates words; every punctuation mark and
    // every CJK ideograph is a word of its own; control characters are dropped; case and accents follow the model's
    // settings.
    private fun basicWords(text: String): List<String> {
        var clean = Normalizer.normalize(text, Normalizer.Form.NFC)
        if (lowercase) {
            clean = clean.lowercase()
        }
        if (stripAccents) {
            clean = withoutAccents(clean)
        }
        val words = ArrayList<String>()
        val current = StringBuilder()
        // A "code point" is one whole character; a character outside the Basic Multilingual Plane takes two Kotlin
        // Chars, so the text is walked one code point at a time.
        var index = 0
        while (index < clean.length) {
            val codePoint = clean.codePointAt(index)
            index += Character.charCount(codePoint)
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
                endWord(current, words)
            } else if (codePoint == 0 || Character.getType(codePoint) == Character.CONTROL.toInt()) {
                // A control character carries no text (tab and line break were white space above).
            } else if (isPunctuation(codePoint) || isCjk(codePoint)) {
                endWord(current, words)
                words.add(String(Character.toChars(codePoint)))
            } else {
                current.appendCodePoint(codePoint)
            }
        }
        endWord(current, words)
        return words
    }

    // Adds the word being built in [current] to [words] (when there is one) and starts a new one.
    private fun endWord(current: StringBuilder, words: MutableList<String>) {
        if (current.isNotEmpty()) {
            words.add(current.toString())
        }
        current.setLength(0)
    }

    // [text] without accents: it is split into letters and their accent marks (Unicode NFD), and every accent mark (a
    // "non-spacing mark") is left out.
    private fun withoutAccents(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        val result = StringBuilder()
        for (character in decomposed) {
            if (Character.getType(character) != Character.NON_SPACING_MARK.toInt()) {
                result.append(character)
            }
        }
        return result.toString()
    }

    // The ids of one word: the longest piece from the start, then the longest "##" piece from where that one ended, and
    // so on. A word that cannot be covered by pieces is one unknown token.
    private fun wordPieces(word: String): List<Int> {
        if (word.length > maxWordLength) {
            return listOf(unknownId)
        }
        val ids = ArrayList<Int>()
        var begin = 0
        while (begin < word.length) {
            var end = word.length
            var found = -1
            // Try the longest piece first, then one character shorter, and so on.
            while (end > begin) {
                var piece = word.substring(begin, end)
                if (begin > 0) {
                    piece = "##" + piece
                }
                val id = idOf[piece]
                if (id != null) {
                    found = id
                    break
                }
                end--
            }
            if (found < 0) {
                return listOf(unknownId)
            }
            ids.add(found)
            begin = end
        }
        return ids
    }

    // BERT counts every ASCII symbol as punctuation (so "$" and "+" are split off too), and every Unicode punctuation
    // category. The four ranges are the ASCII symbols between the letters and digits.
    private fun isPunctuation(codePoint: Int): Boolean {
        if (codePoint in 33..47 || codePoint in 58..64 || codePoint in 91..96 || codePoint in 123..126) {
            return true
        }
        val type = Character.getType(codePoint).toByte()
        return type == Character.CONNECTOR_PUNCTUATION ||
            type == Character.DASH_PUNCTUATION ||
            type == Character.START_PUNCTUATION ||
            type == Character.END_PUNCTUATION ||
            type == Character.INITIAL_QUOTE_PUNCTUATION ||
            type == Character.FINAL_QUOTE_PUNCTUATION ||
            type == Character.OTHER_PUNCTUATION
    }

    // The CJK ideograph blocks that BERT splits one character at a time (the same ranges as the original code).
    private fun isCjk(codePoint: Int): Boolean {
        return codePoint in 0x4E00..0x9FFF ||
            codePoint in 0x3400..0x4DBF ||
            codePoint in 0x20000..0x2A6DF ||
            codePoint in 0x2A700..0x2B73F ||
            codePoint in 0x2B740..0x2B81F ||
            codePoint in 0x2B820..0x2CEAF ||
            codePoint in 0xF900..0xFAFF ||
            codePoint in 0x2F800..0x2FA1F
    }
}
