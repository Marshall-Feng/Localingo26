package com.localingo.ai.bert

// LabelVectors.kt
//
// What this file does: it keeps the meaning vectors of the label descriptions (the short texts that describe every
// situation, kind of problem and unsafe topic) for one encoder, so each one is computed only once.
//
// How it fits: BertUnderstander makes one LabelVectors for its encoder; understandByLabels (UnderstandByLabels.kt) asks
// it for the vectors of every description. The vectors a pack stores (the built-in labels) are there from the start;
// the others (for example the learner's own places and roles) are made when first needed and kept in memory for the
// life of the app. They are never written to disk, because a description may be the learner's own place or role.

/** The vectors of label descriptions for [encoder]. One thread at a time (the thread that runs the step). */
class LabelVectors(private val encoder: EncoderModel) {

    // Starts with the vectors the model already holds, so only the others are computed when first needed.
    private val known: HashMap<String, FloatArray> = HashMap(encoder.knownVectors())

    /**
     * The vector of each text of [texts]. The ones not known yet are made in one call to the encoder, in the order they
     * first appear in [texts]. "@Synchronized" lets one thread at a time run this function.
     */
    @Synchronized
    fun of(texts: List<String>): Map<String, FloatArray> {
        // The texts once each, in order of first appearance.
        val distinct = ArrayList<String>()
        val seen = HashSet<String>()
        for (text in texts) {
            if (seen.add(text)) {
                distinct.add(text)
            }
        }
        val missing = ArrayList<String>()
        for (text in distinct) {
            if (!known.containsKey(text)) {
                missing.add(text)
            }
        }
        if (missing.isNotEmpty()) {
            val vectors = encoder.embed(missing)
            for (index in missing.indices) {
                known[missing[index]] = vectors[index]
            }
        }
        val result = LinkedHashMap<String, FloatArray>()
        for (text in distinct) {
            result[text] = known.getValue(text)
        }
        return result
    }
}
