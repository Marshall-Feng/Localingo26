package com.localingo.ai.bert

// Pack.kt
//
// What this file does: it reads the small model's file, a "pack" (`.lpack`). One file holds everything the model
// needs: its sizes, the tokenizer's settings and vocabulary, and the weights (8-bit or float), so it can be mapped from
// the disk without being copied into memory.
//
// The layout of a pack (numbers are little endian):
//   bytes 0 to 7     the text LPACK001
//   bytes 8 to 11    the length H of the header, as an unsigned 32-bit number
//   then the header  H bytes of UTF-8 JSON, then zero bytes up to the next multiple of 64: the data section starts there
//   then the data    the tensors, each one starting at a multiple of 64 from the start of the data section
// The header holds the model's own keys (read by TransformerEncoder) and the key "tensors": a list of objects with
// "name", "dtype" ("f32": 4-byte floats; "q8": 8-bit numbers with a float scale for each row; "bytes": raw bytes),
// "shape", "offset" (in the data section) and, for "q8", "scales_offset" (where the row scales, as floats, start).
//
// How it fits: ModelRegistry opens the downloaded pack with Pack.open(file) and gives it to a TransformerEncoder.

import com.localingo.ai.framework.Json
import com.localingo.ai.framework.JsonException
import com.localingo.ai.framework.JsonObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.nio.file.StandardOpenOption

/** The first eight bytes of a pack. */
const val PACK_MAGIC: String = "LPACK001"

/** Tensors (and the data section) start at a multiple of this many bytes, so a mapped file is read on aligned places. */
const val PACK_ALIGN: Int = 64

/**
 * One tensor of a pack: its [name], its [dtype] ("f32", "q8" or "bytes"), its [shape], where it starts in the data
 * section ([offset]) and, for "q8", where its row scales start ([scalesOffset]; -1 otherwise).
 */
class PackTensor(val name: String, val dtype: String, val shape: List<Int>, val offset: Long, val scalesOffset: Long) {
    /**
     * The number of elements: the product of the sizes of the shape (the length in bytes for "bytes"). Throws
     * ArithmeticException when the product is too big for an Int.
     */
    val count: Int
        get() {
            var product = 1
            for (size in shape) {
                product = Math.multiplyExact(product, size)
            }
            return product
        }
}

/**
 * A pack that is open for reading. Nothing is copied except what a call asks for: floats() and bytes() copy one small
 * tensor, while weights() of a "q8" tensor keeps pointing into [buffer]. Read-only, and safe to use from several threads
 * (every read works on its own view of the buffer).
 */
class Pack private constructor(
    /** Where the pack came from, for messages (a file path). */
    val source: String,
    /** The header: the model's keys and the table of tensors. */
    val header: JsonObject,
    private val buffer: ByteBuffer,
    private val dataStart: Int,
    private val table: Map<String, PackTensor>,
) {
    /** True when the pack has a tensor named [name]. */
    fun has(name: String): Boolean {
        return table.containsKey(name)
    }

    /** The tensor named [name]. Throws IllegalArgumentException, naming the pack and the tensor, when there is none. */
    fun tensor(name: String): PackTensor {
        val found = table[name]
        if (found == null) {
            throw IllegalArgumentException("$source has no tensor \"$name\"")
        }
        return found
    }

    /** The numbers of the "f32" tensor [name], read into memory (biases, norms, small tables, label vectors). */
    fun floats(name: String): FloatArray {
        val found = tensor(name)
        if (found.dtype != "f32") {
            throw IllegalArgumentException("$source: tensor \"$name\" is ${found.dtype}, not f32")
        }
        return readFloats(dataStart + found.offset.toInt(), found.count)
    }

    /** The bytes of the "bytes" tensor [name] (the vocabulary), copied. */
    fun bytes(name: String): ByteArray {
        val found = tensor(name)
        if (found.dtype != "bytes") {
            throw IllegalArgumentException("$source: tensor \"$name\" is ${found.dtype}, not bytes")
        }
        val out = ByteArray(found.count)
        val view = buffer.duplicate()
        view.position(dataStart + found.offset.toInt())
        view.get(out)
        return out
    }

    /**
     * The weight matrix [name] (a tensor of two sizes, "q8" or "f32"). A "q8" matrix stays in the buffer; only its
     * scales are copied. An "f32" matrix is copied into memory.
     */
    fun weights(name: String): Weights {
        val found = tensor(name)
        if (found.shape.size != 2) {
            throw IllegalArgumentException("$source: tensor \"$name\" has shape ${found.shape}, a matrix needs two numbers")
        }
        val rows = found.shape[0]
        val columns = found.shape[1]
        if (found.dtype == "q8") {
            val scales = readFloats(dataStart + found.scalesOffset.toInt(), rows)
            return Q8Weights(rows, columns, buffer, dataStart + found.offset.toInt(), scales)
        }
        if (found.dtype == "f32") {
            return F32Weights(rows, columns, readFloats(dataStart + found.offset.toInt(), rows * columns))
        }
        throw IllegalArgumentException("$source: tensor \"$name\" is ${found.dtype}, not a matrix")
    }

    // Reads [count] little-endian floats starting at the place [at] of the buffer.
    private fun readFloats(at: Int, count: Int): FloatArray {
        val view = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        view.position(at)
        val out = FloatArray(count)
        view.asFloatBuffer().get(out)
        return out
    }

    /** The number [key] of the header, or null when it is missing (JSON whole numbers are read as Long). */
    fun int(key: String): Int? {
        val value = header[key]
        if (value is Number) {
            return value.toInt()
        }
        return null
    }

    /** The text [key] of the header, or null. */
    fun text(key: String): String? {
        val value = header[key]
        if (value is String) {
            return value
        }
        return null
    }

    companion object {
        /**
         * Maps the file [file] (read-only) and opens it. The file stays mapped as long as the pack (and anything reading
         * it) lives. Throws IllegalArgumentException, naming the file, for a file that is missing, does not start with
         * PACK_MAGIC, is cut short (the header or any tensor reaches past its end), or whose header is not the expected
         * JSON.
         */
        fun open(file: File): Pack {
            if (!file.isFile) {
                throw IllegalArgumentException("there is no model pack at ${file.path}")
            }
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            val mapped: ByteBuffer
            try {
                mapped = channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size())
            } finally {
                // The mapping stays valid after the channel is closed.
                channel.close()
            }
            return openBuffer(mapped, file.path)
        }

        // Opens the pack in [buffer] (all of the file, from its first byte). [source] names the file in messages.
        private fun openBuffer(buffer: ByteBuffer, source: String): Pack {
            val whole = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            whole.clear()
            if (whole.remaining() < 12) {
                throw IllegalArgumentException(
                    "$source is not a Localingo model pack (it is only ${whole.remaining()} bytes)")
            }
            val magic = ByteArray(8)
            whole.get(magic)
            if (String(magic, StandardCharsets.US_ASCII) != PACK_MAGIC) {
                throw IllegalArgumentException("$source is not a Localingo model pack (it does not start with $PACK_MAGIC)")
            }
            // An unsigned 32-bit number: a value above Int.MAX_VALUE reads as negative here, which the next check
            // refuses.
            val headerLength = whole.int
            if (headerLength <= 0 || headerLength > whole.remaining()) {
                throw IllegalArgumentException(
                    "$source is cut short: its header says $headerLength bytes but only ${whole.remaining()} are left")
            }
            val headerBytes = ByteArray(headerLength)
            whole.get(headerBytes)
            val header: JsonObject
            try {
                header = Json.parseObject(String(headerBytes, StandardCharsets.UTF_8))
            } catch (problem: JsonException) {
                throw IllegalArgumentException("$source has a header that is not JSON: ${problem.message}")
            }
            // 12 bytes come before the header: the magic text (8) and the header's length (4).
            val dataStart = alignUp(12 + headerLength)
            val dataLength = whole.limit() - dataStart
            val table = LinkedHashMap<String, PackTensor>()
            val entries = header["tensors"]
            if (entries !is List<*>) {
                throw IllegalArgumentException("$source has no tensor table (\"tensors\")")
            }
            for (entry in entries) {
                val tensor = readTensorEntry(entry, source, dataLength)
                table[tensor.name] = tensor
            }
            // The pack reads through its own view that starts at 0, whatever position the caller's buffer had.
            val view = buffer.duplicate()
            view.clear()
            return Pack(source, header, view, dataStart, table)
        }

        // Reads one entry of the tensor table and checks that the tensor's bytes are inside the file ([dataLength] bytes
        // of data). Throws IllegalArgumentException, naming the pack, for an entry that is wrong or reaches too far.
        private fun readTensorEntry(entry: Any?, source: String, dataLength: Int): PackTensor {
            if (entry !is Map<*, *>) {
                throw IllegalArgumentException("$source: an entry of \"tensors\" is not an object")
            }
            val name = entry["name"]
            if (name !is String) {
                throw IllegalArgumentException("$source: a tensor has no name")
            }
            val dtype = entry["dtype"]
            if (dtype !is String) {
                throw IllegalArgumentException("$source: tensor \"$name\" has no dtype")
            }
            val shapeValue = entry["shape"]
            if (shapeValue !is List<*>) {
                throw IllegalArgumentException("$source: tensor \"$name\" has no shape")
            }
            val shape = ArrayList<Int>()
            for (size in shapeValue) {
                shape.add((size as Number).toInt())
            }
            val offset = (entry["offset"] as Number).toLong()
            var scalesOffset = -1L
            val scalesValue = entry["scales_offset"]
            if (scalesValue is Number) {
                scalesOffset = scalesValue.toLong()
            }
            val tensor = PackTensor(name, dtype, shape, offset, scalesOffset)
            // The end of the tensor's bytes must be inside the file, or the file was cut short while it was copied.
            val bytesNeeded: Long
            if (dtype == "f32") {
                bytesNeeded = tensor.count * 4L
            } else if (dtype == "q8" || dtype == "bytes") {
                bytesNeeded = tensor.count.toLong()
            } else {
                throw IllegalArgumentException("$source: tensor \"$name\" has the unknown type \"$dtype\"")
            }
            if (tensor.offset < 0 || tensor.offset + bytesNeeded > dataLength) {
                throw IllegalArgumentException("$source is cut short: tensor \"$name\" reaches past the end of the file")
            }
            if (dtype == "q8") {
                // A "q8" matrix also has one float scale (4 bytes) for each row.
                val scalesFit = shape.size == 2 && tensor.scalesOffset >= 0 &&
                    tensor.scalesOffset + shape[0] * 4L <= dataLength
                if (!scalesFit) {
                    throw IllegalArgumentException(
                        "$source is cut short: the scales of tensor \"$name\" reach past the end of the file")
                }
            }
            return tensor
        }

        // The smallest multiple of PACK_ALIGN that is at least [length].
        private fun alignUp(length: Int): Int {
            return (length + PACK_ALIGN - 1) / PACK_ALIGN * PACK_ALIGN
        }
    }
}
