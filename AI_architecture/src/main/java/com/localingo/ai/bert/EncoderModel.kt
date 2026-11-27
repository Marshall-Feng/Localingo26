package com.localingo.ai.bert

// EncoderModel.kt
//
// What this file does: it says what the understanding step needs from a small model that only reads text. A language
// model (a Writer) writes text; an encoder only turns a text into a meaning vector, so that texts with a similar meaning
// get vectors that point the same way.
//
// How it fits: TransformerEncoder (TransformerEncoder.kt) is the one implementation; BertUnderstander,
// UnderstandByLabels.kt and LabelVectors use it through this interface.

/**
 * Turns texts into vectors of the same length. Every vector has length 1, so the dot product of two vectors is their
 * cosine similarity. One call at a time.
 */
interface EncoderModel {
    /**
     * The vectors of [texts], in the same order. Throws IllegalArgumentException for a text longer than maxTokens(), and
     * StoppedException when cancel() ended the call.
     */
    fun embed(texts: List<String>): List<FloatArray>

    /** How many tokens (words and pieces of words, with the special tokens) the model can read in one text. */
    fun maxTokens(): Int

    /** How many tokens [text] has for this model (what maxTokens() is compared with). */
    fun tokenCount(text: String): Int

    /**
     * Ends the call in progress at once, so that embed() throws StoppedException. It is called from another thread.
     * It does nothing when no call is running.
     */
    fun cancel()

    /**
     * Vectors this model already holds, by text: the label descriptions a pack stores, equal to what embed() would give
     * for them. LabelVectors starts with these, so the first check-in does not compute them. None by default.
     */
    fun knownVectors(): Map<String, FloatArray> {
        return emptyMap()
    }
}
