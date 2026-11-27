package com.localingo.ai.bert

// UnigramTokenizer.kt
//
// What this file does: it is the SentencePiece Unigram tokenizer of XLM-R models (such as the small model the app
// downloads). Every piece of the vocabulary has a score (how likely it is); the text is split into the pieces whose
// scores add up to the best total. The best split is found by the Viterbi method: for every position in the text, the
// best split of the text up to there is remembered and built on.
//
// How it fits: tokenizerFromPack (Tokenizer.kt) makes it from a pack whose tokenizer type is "unigram".

import java.text.Normalizer

/** The SentencePiece mark for a space (U+2581, LOWER ONE EIGHTH BLOCK), written as an escape so this file stays ASCII. */
private const val SPACE_MARK: String = "\u2581"

/**
 * SentencePiece Unigram. [pieces] is the vocabulary in id order and [scores] the score (log probability) of each piece;
 * higher is better, and a special token has a score nobody uses. A negative [startId] or [endId] means that token
 * ("<s>" or "</s>") is not added. The text is normalized (Unicode NFKC), its runs of white space become one space, a
 * space is put before the first word (XLM-R does that), and every space becomes the space mark. [lowercase] is for
 * models whose vocabulary is in lower case only. Throws IllegalArgumentException when the sizes do not fit or the
 * unknown id is not in the vocabulary.
 */
class UnigramTokenizer(
    private val pieces: List<String>,
    private val scores: FloatArray,
    override val unknownId: Int,
    private val startId: Int,
    private val endId: Int,
    private val lowercase: Boolean,
) : Tokenizer {

    init {
        if (pieces.size != scores.size) {
            throw IllegalArgumentException("the vocabulary has ${pieces.size} pieces but ${scores.size} scores")
        }
        if (unknownId !in pieces.indices) {
            throw IllegalArgumentException("the unknown id $unknownId is not in the vocabulary")
        }
    }

    // The id of each piece. When a piece is listed twice, the first id wins. The special tokens are in the map too,
    // which is harmless: a text that contains "<s>" written out is split into characters unless "<s>" is a piece, as in
    // the original.
    private val idOf: HashMap<String, Int> = HashMap(pieces.size * 2)

    init {
        for (id in pieces.indices) {
            idOf.putIfAbsent(pieces[id], id)
        }
    }

    // The longest piece in characters (code points); it limits how far the search looks ahead. At least 1.
    private val longest: Int = longestPieceLength()

    // The score given to an unknown character: lower than every real piece, so a real split always wins when there is
    // one.
    private val unknownScore: Double = lowestScore().toDouble() - 10.0

    // The length of the longest piece, in code points (at least 1).
    private fun longestPieceLength(): Int {
        var longestLength = pieces[0].codePointCount(0, pieces[0].length)
        for (piece in pieces) {
            val length = piece.codePointCount(0, piece.length)
            if (length > longestLength) {
                longestLength = length
            }
        }
        if (longestLength < 1) {
            return 1
        }
        return longestLength
    }

    // The lowest score of the vocabulary (0 when there are no scores).
    private fun lowestScore(): Float {
        if (scores.isEmpty()) {
            return 0f
        }
        var lowest = scores[0]
        for (score in scores) {
            lowest = minOf(lowest, score)
        }
        return lowest
    }

    override fun encode(text: String): IntArray {
        val ids = ArrayList<Int>()
        if (startId >= 0) {
            ids.add(startId)
        }
        ids.addAll(split(prepare(text)))
        if (endId >= 0) {
            ids.add(endId)
        }
        return ids.toIntArray()
    }

    // The text as the vocabulary expects it: NFKC, one space between words, none at the ends, and the space mark in
    // front of each word.
    private fun prepare(text: String): String {
        var normal = Normalizer.normalize(text, Normalizer.Form.NFKC)
        if (lowercase) {
            normal = normal.lowercase()
        }
        // "\s+" is one or more white space characters: the text is cut into words there.
        val words = ArrayList<String>()
        for (word in normal.trim().split(Regex("\\s+"))) {
            if (word.isNotEmpty()) {
                words.add(word)
            }
        }
        if (words.isEmpty()) {
            return ""
        }
        return SPACE_MARK + words.joinToString(SPACE_MARK)
    }

    // The ids of the best split of [prepared] (Viterbi, see the top of the file).
    private fun split(prepared: String): List<Int> {
        val characters = prepared.codePoints().toArray()
        val count = characters.size
        if (count == 0) {
            return emptyList()
        }
        // best[end]: the best total score of a split of the first `end` characters. The piece that ends there started
        // at start[end] and has the id piece[end].
        val best = DoubleArray(count + 1)
        for (index in best.indices) {
            best[index] = Double.NEGATIVE_INFINITY
        }
        val start = IntArray(count + 1)
        val piece = IntArray(count + 1)
        best[0] = 0.0
        for (from in 0 until count) {
            // No split reaches this position, so nothing can be built on it.
            if (best[from] == Double.NEGATIVE_INFINITY) {
                continue
            }
            var singleKnown = false
            for (length in 1..minOf(longest, count - from)) {
                val id = idOf[String(characters, from, length)]
                if (id == null) {
                    continue
                }
                if (length == 1) {
                    singleKnown = true
                }
                val score = best[from] + scores[id]
                // Only a strictly better score replaces an earlier one, so a tie keeps the split found first.
                if (score > best[from + length]) {
                    best[from + length] = score
                    start[from + length] = from
                    piece[from + length] = id
                }
            }
            // A character that is in no piece becomes the unknown token (it can be the only way to go on).
            if (!singleKnown) {
                val score = best[from] + unknownScore
                if (score > best[from + 1]) {
                    best[from + 1] = score
                    start[from + 1] = from
                    piece[from + 1] = unknownId
                }
            }
        }
        // Walk back from the end along the remembered pieces, then turn the list around.
        val ids = ArrayList<Int>()
        var at = count
        while (at > 0) {
            ids.add(piece[at])
            at = start[at]
        }
        ids.reverse()
        return ids
    }
}
