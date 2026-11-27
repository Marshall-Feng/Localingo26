package com.localingo.ai.bert

// Vectors.kt
//
// What this file does: it holds the two small helpers for meaning vectors (lists of numbers that stand for the meaning
// of a text): scaling a vector to length 1, and comparing two vectors (cosine similarity).
//
// How it fits: the encoder (TransformerEncoder.kt) scales every vector it makes to length 1; the understanding step
// (UnderstandByLabels.kt) compares the learner's words with the label descriptions with cosine.

/**
 * Scales [vector] to length 1, in place, and gives back the same array. A vector of zeros (an empty text) stays zeros.
 * The sum of squares is added in Double, then the vector is multiplied by one Float factor.
 */
internal fun normalizeLength(vector: FloatArray): FloatArray {
    var squares = 0.0
    for (value in vector) {
        squares += value.toDouble() * value
    }
    if (squares == 0.0) {
        return vector
    }
    val inverse = (1.0 / Math.sqrt(squares)).toFloat()
    for (index in vector.indices) {
        vector[index] *= inverse
    }
    return vector
}

/**
 * The cosine similarity of two vectors of length 1, which is their dot product: near 1 for texts with a similar
 * meaning, lower for different ones. Throws IllegalArgumentException for vectors of different sizes.
 */
fun cosine(first: FloatArray, second: FloatArray): Float {
    if (first.size != second.size) {
        throw IllegalArgumentException("vectors of ${first.size} and ${second.size} numbers cannot be compared")
    }
    var sum = 0f
    for (index in first.indices) {
        sum += first[index] * second[index]
    }
    return sum
}
