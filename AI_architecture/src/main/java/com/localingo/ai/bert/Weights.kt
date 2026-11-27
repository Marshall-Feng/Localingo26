package com.localingo.ai.bert

// Weights.kt
//
// What this file does: it holds the weight matrices of the small model, in either of the two forms a pack stores them:
// plain floats (F32Weights) or 8-bit whole numbers with one scale for each row (Q8Weights), which take a quarter of the
// space and are read straight from the mapped file.
//
// How it fits: Pack.weights (Pack.kt) makes them; the matrix product (MathKernels.kt) and the encoder's word table
// (TransformerEncoder.kt) read them one row at a time through a RowReader. A matrix is stored row by row: element (row
// r, column c) of a matrix with `columns` columns is at position r * columns + c.

import java.nio.ByteBuffer

/**
 * Reads rows of one weight matrix. One reader belongs to one thread (it holds a scratch buffer of its own), so threads
 * never share a reader.
 */
abstract class RowReader {
    /**
     * Writes the row number [row] of the matrix as floats into out[0 until columns]. Throws IndexOutOfBoundsException
     * for a row that does not exist.
     */
    abstract fun read(row: Int, out: FloatArray)
}

/**
 * A weight matrix of [rows] by [columns], however it is stored. A layer of a Hugging Face model stores its weight as
 * [outputs, inputs], so `rows` is the number of outputs and `columns` the number of inputs.
 */
abstract class Weights(val rows: Int, val columns: Int) {
    /** A new reader, for one thread. */
    abstract fun reader(): RowReader
}

/** Weights held as floats in memory (small matrices). [data] has rows * columns numbers. */
class F32Weights(rows: Int, columns: Int, private val data: FloatArray) : Weights(rows, columns) {
    init {
        if (data.size != rows * columns) {
            throw IllegalArgumentException(
                "a ${rows}x$columns matrix needs ${rows * columns} numbers, found ${data.size}")
        }
    }

    override fun reader(): RowReader {
        return F32RowReader()
    }

    // Copies a row out of the float array.
    private inner class F32RowReader : RowReader() {
        override fun read(row: Int, out: FloatArray) {
            if (row < 0 || row >= rows) {
                throw IndexOutOfBoundsException("row $row of $rows")
            }
            System.arraycopy(data, row * columns, out, 0, columns)
        }
    }
}

/**
 * Weights stored as signed 8-bit numbers with one scale for each row: a stored number q stands for q * scales[row]. The
 * bytes are rows * columns long and start at [offset] in [buffer], which is usually the mapped model file, so the matrix
 * is never copied into memory. A row is turned back into floats only when a calculation needs it.
 */
class Q8Weights(
    rows: Int,
    columns: Int,
    private val buffer: ByteBuffer,
    private val offset: Int,
    private val scales: FloatArray,
) : Weights(rows, columns) {
    init {
        if (scales.size != rows) {
            throw IllegalArgumentException("a matrix of $rows rows needs $rows scales, found ${scales.size}")
        }
    }

    override fun reader(): RowReader {
        return Q8RowReader()
    }

    // Reads a row of bytes and turns each byte into a float.
    private inner class Q8RowReader : RowReader() {
        // A private view of the same bytes (with its own reading position), so threads never move each other's
        // position.
        private val view: ByteBuffer = buffer.duplicate()
        private val bytes: ByteArray = ByteArray(columns)

        override fun read(row: Int, out: FloatArray) {
            if (row < 0 || row >= rows) {
                throw IndexOutOfBoundsException("row $row of $rows")
            }
            view.position(offset + row * columns)
            view.get(bytes)
            val scale = scales[row]
            // The byte as a float, times the row's scale.
            for (column in 0 until columns) {
                out[column] = bytes[column].toFloat() * scale
            }
        }
    }
}
