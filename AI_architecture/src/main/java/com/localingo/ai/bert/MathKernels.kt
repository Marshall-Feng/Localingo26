package com.localingo.ai.bert

// MathKernels.kt
//
// What this file does: it holds the arithmetic the small model is built from: the matrix product (spread over a few
// threads), softmax, layer normalization, and the GELU curve with the error function it needs. Plain Kotlin on
// FloatArray, no library. A matrix is a FloatArray stored row by row: element (row r, column c) of a matrix with
// `columns` columns is at position r * columns + c. Every function says the sizes it takes.
//
// How it fits: the encoder (TransformerEncoder.kt) calls these for every layer. One rule makes the results the same on
// every phone: each output number is computed by exactly one thread, adding its terms in one fixed order, so a matrix
// product gives the very same bits with 1 thread and with 8. Do not change the order of an addition or the type
// (Float or Double) of a calculation: the result would change.

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * The product output = input x weights (transposed) + bias. [input] is [rowCount] rows of `weights.columns` numbers;
 * the result is [rowCount] rows of `weights.rows` numbers. [bias] has `weights.rows` numbers, or is null for none. Each
 * row of the weights is read once and used for every row of the input, which keeps the cost of turning 8-bit weights
 * into floats low. The work is split over the rows of the weights (the output columns), see the rule at the top.
 * Throws IllegalArgumentException when the sizes do not fit.
 */
fun matmul(input: FloatArray, rowCount: Int, weights: Weights, bias: FloatArray?, workers: Workers): FloatArray {
    val inputSize = weights.columns
    val outputSize = weights.rows
    if (input.size != rowCount * inputSize) {
        throw IllegalArgumentException("the input has ${input.size} numbers but $rowCount rows of $inputSize are needed")
    }
    if (bias != null && bias.size != outputSize) {
        throw IllegalArgumentException("the bias has ${bias.size} numbers but $outputSize are needed")
    }
    val output = FloatArray(rowCount * outputSize)
    workers.forBlocks(outputSize, { from, to ->
        // Each thread has its own reader and its own row buffer.
        val reader = weights.reader()
        val weightRow = FloatArray(inputSize)
        for (outputIndex in from until to) {
            reader.read(outputIndex, weightRow)
            for (row in 0 until rowCount) {
                // The terms are added from the first column to the last, always: this order is part of the rule.
                var sum = 0f
                val base = row * inputSize
                for (column in 0 until inputSize) {
                    sum += weightRow[column] * input[base + column]
                }
                if (bias != null) {
                    output[row * outputSize + outputIndex] = sum + bias[outputIndex]
                } else {
                    output[row * outputSize + outputIndex] = sum
                }
            }
        }
    })
    return output
}

/**
 * The softmax of every row of [values] ([rows] by [columns]), in place: each row becomes positive numbers that add up
 * to 1, the largest number staying the largest. The largest number of a row is subtracted first, so that exp never
 * overflows. The sum is added in Double.
 */
fun softmaxRows(values: FloatArray, rows: Int, columns: Int) {
    for (row in 0 until rows) {
        val base = row * columns
        var top = Float.NEGATIVE_INFINITY
        for (column in 0 until columns) {
            top = max(top, values[base + column])
        }
        var sum = 0.0
        for (column in 0 until columns) {
            val raised = exp((values[base + column] - top).toDouble())
            values[base + column] = raised.toFloat()
            sum += raised
        }
        for (column in 0 until columns) {
            values[base + column] = (values[base + column] / sum).toFloat()
        }
    }
}

/**
 * Layer normalization of [rows] rows of [size] numbers: each row minus its mean, divided by the square root of
 * (variance + [epsilon]), times [gamma] plus [beta] (both have [size] numbers). Gives back a new array; [input] is not
 * changed. The mean and the variance are added in Double. Throws IllegalArgumentException when the sizes do not fit.
 */
fun layerNorm(
    input: FloatArray,
    rows: Int,
    size: Int,
    gamma: FloatArray,
    beta: FloatArray,
    epsilon: Float,
): FloatArray {
    if (input.size != rows * size || gamma.size != size || beta.size != size) {
        throw IllegalArgumentException("layerNorm: the shapes do not fit ($rows x $size)")
    }
    val output = FloatArray(rows * size)
    for (row in 0 until rows) {
        val base = row * size
        var mean = 0.0
        for (column in 0 until size) {
            mean += input[base + column]
        }
        mean /= size
        var variance = 0.0
        for (column in 0 until size) {
            val delta = input[base + column] - mean
            variance += delta * delta
        }
        variance /= size
        val inverse = 1.0 / sqrt(variance + epsilon)
        for (column in 0 until size) {
            output[base + column] = (((input[base + column] - mean) * inverse) * gamma[column] + beta[column]).toFloat()
        }
    }
    return output
}

/**
 * The error function erf, accurate to about 1e-12. For |value| below 2.5 it adds up a Taylor series; beyond it, it
 * uses a continued fraction for the complement (the series loses digits there). erf is odd (erf(-x) = -erf(x)), so the
 * sign is handled once at the end.
 */
fun erf(value: Double): Double {
    val magnitude = abs(value)
    val result: Double
    if (magnitude < 2.5) {
        // erf(a) = 2/sqrt(pi) * the sum over n of (-1)^n a^(2n+1) / (n! (2n+1)). Each term is made from the one
        // before; the loop ends when a term no longer changes the sum (or after 200 terms).
        var term = magnitude
        var sum = magnitude
        var n = 0
        while (abs(term) > 1e-17 * abs(sum) && n < 200) {
            n++
            term *= -magnitude * magnitude / n
            sum += term / (2 * n + 1)
        }
        result = 2.0 / sqrt(Math.PI) * sum
    } else if (magnitude > 6.0) {
        // erf is 1 to the precision of a Double this far out.
        result = 1.0
    } else {
        // erfc(a) = exp(-a^2) / (sqrt(pi) * t) with t = a + (1/2)/(a + 1/(a + (3/2)/(a + 2/(a + ...)))), worked out
        // from the inside to the outside.
        var t = magnitude
        for (k in 60 downTo 1) {
            t = magnitude + (k / 2.0) / t
        }
        result = 1.0 - exp(-magnitude * magnitude) / (sqrt(Math.PI) * t)
    }
    if (value < 0) {
        return -result
    }
    return result
}

/**
 * The exact GELU curve of BERT and XLM-R: value * Phi(value), where Phi is the normal distribution function, written
 * with [erf]. It is computed in Double and given back as a Float.
 */
fun gelu(value: Float): Float {
    return (0.5 * value * (1.0 + erf(value / sqrt(2.0)))).toFloat()
}
