package com.localingo.ai.bert

// TransformerEncoder.kt
//
// What this file does: it runs the small model (a BERT or XLM-R "encoder") from a pack. One pass ("forward") turns a
// text into one meaning vector:
//   1. the text becomes token ids; each token's word vector, position vector and type vector are added, then
//      normalized;
//   2. each layer runs self-attention (every head looks at every token), adds its input back (a "residual"
//      connection) and normalizes, then a feed-forward block with the exact GELU curve, a second residual and a second
//      normalization;
//   3. the vectors of the tokens are averaged ("mean pooling") and scaled to length 1.
// This is the "post-LayerNorm" form that BERT, RoBERTa and XLM-R use. Everything is computed in float32 with the
// arithmetic of MathKernels.kt, so the result is the same on every phone and for any number of threads.
//
// How it fits: ModelRegistry makes one from the downloaded pack and gives it to a BertUnderstander, which reaches it
// through the EncoderModel interface.

import com.localingo.ai.framework.StoppedException
import kotlin.math.sqrt

/**
 * An encoder made from [pack] (kind "encoder", architecture "bert" or "xlmr"). [workers] share the matrix products;
 * they belong to the caller. Throws IllegalArgumentException, naming the pack, for a pack of another kind or one that
 * lacks a key or a tensor. One call at a time.
 */
class TransformerEncoder(private val pack: Pack, private val workers: Workers) : EncoderModel {

    // The weights of one layer, read once: the matrices stay in the pack, the vectors are small.
    private class Layer(
        val queryWeights: Weights,
        val queryBias: FloatArray,
        val keyWeights: Weights,
        val keyBias: FloatArray,
        val valueWeights: Weights,
        val valueBias: FloatArray,
        val outputWeights: Weights,
        val outputBias: FloatArray,
        val norm1Weight: FloatArray,
        val norm1Bias: FloatArray,
        val upWeights: Weights,
        val upBias: FloatArray,
        val downWeights: Weights,
        val downBias: FloatArray,
        val norm2Weight: FloatArray,
        val norm2Bias: FloatArray,
    )

    // The checks of the pack's kind come first, before anything else is read. ("init" blocks and the values below run
    // in the order they are written.)
    init {
        if (pack.text("kind") != "encoder") {
            throw IllegalArgumentException("${pack.source} is a ${pack.text("kind")} pack, not an encoder")
        }
        val architecture = pack.text("architecture")
        if (architecture != "bert" && architecture != "xlmr") {
            throw IllegalArgumentException(
                "${pack.source}: the architecture \"$architecture\" is not read by the encoder")
        }
    }

    // The sizes of the model, from the pack's header.
    private val layerCount: Int = requiredNumber("layers")
    private val hiddenSize: Int = requiredNumber("hidden")
    private val headCount: Int = requiredNumber("heads")
    // Not used in the arithmetic (the feed-forward matrices carry their own sizes), but a pack without it is refused.
    private val intermediateSize: Int = requiredNumber("intermediate")
    private val maxPositions: Int = requiredNumber("max_positions")
    // XLM-R counts positions from 2; BERT from 0.
    private val positionOffset: Int = numberOrDefault("position_offset", 0)
    // The small number added to the variance in a normalization, so it never divides by zero.
    private val epsilon: Float = epsilonOf()
    // A text put in front of every input (the e5 models need "query: ").
    private val prefix: String = textOrDefault("prefix", "")
    // "mean" (the average of all tokens) or "cls" (the first token's vector).
    private val pooling: String = textOrDefault("pooling", "mean")
    private val headSize: Int = hiddenSize / headCount

    init {
        if (hiddenSize % headCount != 0) {
            throw IllegalArgumentException(
                "${pack.source}: the hidden size $hiddenSize is not a multiple of the $headCount heads")
        }
    }

    private val tokenizer: Tokenizer = tokenizerFromPack(pack)
    private val wordTable: Weights = pack.weights("emb.word")
    private val positionTable: FloatArray = pack.floats("emb.pos")
    private val typeTable: FloatArray = pack.floats("emb.type")
    private val embeddingNormWeight: FloatArray = pack.floats("emb.ln.w")
    private val embeddingNormBias: FloatArray = pack.floats("emb.ln.b")
    private val layers: List<Layer> = readLayers()

    // True while a call runs; cancel() reads it. "@Volatile" because another thread reads and sets these.
    @Volatile
    private var running: Boolean = false

    // Set by cancel() while a call runs; read between layers.
    @Volatile
    private var stopRequested: Boolean = false

    // A number of the header; a pack without it cannot be run. Throws IllegalArgumentException naming the key.
    private fun requiredNumber(key: String): Int {
        val value = pack.int(key)
        if (value == null) {
            throw IllegalArgumentException("${pack.source} has no \"$key\" in its header")
        }
        return value
    }

    // A number of the header, or [default] when it is missing.
    private fun numberOrDefault(key: String, default: Int): Int {
        val value = pack.int(key)
        if (value == null) {
            return default
        }
        return value
    }

    // A text of the header, or [default] when it is missing.
    private fun textOrDefault(key: String, default: String): String {
        val value = pack.text(key)
        if (value == null) {
            return default
        }
        return value
    }

    // The header's "eps" as a Float, or 1e-12 when it is missing.
    private fun epsilonOf(): Float {
        val value = pack.header["eps"]
        if (value is Number) {
            return value.toFloat()
        }
        return 1e-12f
    }

    // The weights of every layer, read in order. The tensor names are "l<number>.<part>".
    private fun readLayers(): List<Layer> {
        val result = ArrayList<Layer>()
        for (index in 0 until layerCount) {
            result.add(
                Layer(
                    queryWeights = pack.weights("l$index.q.w"),
                    queryBias = pack.floats("l$index.q.b"),
                    keyWeights = pack.weights("l$index.k.w"),
                    keyBias = pack.floats("l$index.k.b"),
                    valueWeights = pack.weights("l$index.v.w"),
                    valueBias = pack.floats("l$index.v.b"),
                    outputWeights = pack.weights("l$index.o.w"),
                    outputBias = pack.floats("l$index.o.b"),
                    norm1Weight = pack.floats("l$index.ln1.w"),
                    norm1Bias = pack.floats("l$index.ln1.b"),
                    upWeights = pack.weights("l$index.up.w"),
                    upBias = pack.floats("l$index.up.b"),
                    downWeights = pack.weights("l$index.down.w"),
                    downBias = pack.floats("l$index.down.b"),
                    norm2Weight = pack.floats("l$index.ln2.w"),
                    norm2Bias = pack.floats("l$index.ln2.b"),
                ),
            )
        }
        return result
    }

    // At most this many tokens fit: the position table has maxPositions rows, and the first position used is
    // positionOffset.
    override fun maxTokens(): Int {
        return maxPositions - positionOffset
    }

    override fun tokenCount(text: String): Int {
        return tokenizer.encode(prefix + text).size
    }

    // The label vectors the packer stored: "labels.texts" (one text per line) and "labels.vectors" (one row of
    // hiddenSize numbers for each line). None for a pack without them. When a text is listed twice, the later row wins.
    override fun knownVectors(): Map<String, FloatArray> {
        if (!pack.has("labels.texts") || !pack.has("labels.vectors")) {
            return emptyMap()
        }
        val texts = String(pack.bytes("labels.texts"), Charsets.UTF_8).split("\n")
        val allNumbers = pack.floats("labels.vectors")
        val vectors = LinkedHashMap<String, FloatArray>()
        for (index in texts.indices) {
            // Row number `index` is the numbers from index * hiddenSize up to (index + 1) * hiddenSize.
            vectors[texts[index]] = allNumbers.copyOfRange(index * hiddenSize, (index + 1) * hiddenSize)
        }
        return vectors
    }

    override fun cancel() {
        // Nothing to end when no call runs, so a stop that comes early must not hit the next call: it is dropped here.
        if (running) {
            stopRequested = true
        }
    }

    override fun embed(texts: List<String>): List<FloatArray> {
        stopRequested = false
        running = true
        try {
            val vectors = ArrayList<FloatArray>()
            for (text in texts) {
                vectors.add(forward(tokenizer.encode(prefix + text)))
            }
            return vectors
        } finally {
            running = false
        }
    }

    // The vector of one text, from its token [ids]. Throws IllegalArgumentException for a text longer than the window,
    // and StoppedException when cancel() asked to stop.
    private fun forward(ids: IntArray): FloatArray {
        val tokens = ids.size
        if (tokens > maxTokens()) {
            throw IllegalArgumentException("the text has $tokens tokens but this model reads at most ${maxTokens()}")
        }

        // 1. The embeddings: the word, the position (counted from positionOffset) and the first type, added in this
        // order.
        var states = FloatArray(tokens * hiddenSize)
        val reader = wordTable.reader()
        val wordVector = FloatArray(hiddenSize)
        for (token in 0 until tokens) {
            reader.read(ids[token], wordVector)
            for (dimension in 0 until hiddenSize) {
                val position = positionTable[(positionOffset + token) * hiddenSize + dimension]
                states[token * hiddenSize + dimension] = wordVector[dimension] + position + typeTable[dimension]
            }
        }
        states = layerNorm(states, tokens, hiddenSize, embeddingNormWeight, embeddingNormBias, epsilon)

        // 2. The layers. A stop is honored between two layers.
        for (layer in layers) {
            if (stopRequested) {
                throw StoppedException()
            }
            states = runLayer(layer, states, tokens)
        }
        if (stopRequested) {
            throw StoppedException()
        }

        // 3. Pooling: the first token's vector ("cls"), or the average of all tokens ("mean").
        val pooled = FloatArray(hiddenSize)
        if (pooling == "cls") {
            System.arraycopy(states, 0, pooled, 0, hiddenSize)
        } else {
            for (token in 0 until tokens) {
                for (dimension in 0 until hiddenSize) {
                    pooled[dimension] += states[token * hiddenSize + dimension]
                }
            }
            for (dimension in 0 until hiddenSize) {
                pooled[dimension] /= tokens
            }
        }
        return normalizeLength(pooled)
    }

    // One layer: attention with its residual and normalization, then the feed-forward block with its own.
    private fun runLayer(layer: Layer, states: FloatArray, tokens: Int): FloatArray {
        val queries = matmul(states, tokens, layer.queryWeights, layer.queryBias, workers)
        val keys = matmul(states, tokens, layer.keyWeights, layer.keyBias, workers)
        val values = matmul(states, tokens, layer.valueWeights, layer.valueBias, workers)
        val context = attention(queries, keys, values, tokens)
        val projected = matmul(context, tokens, layer.outputWeights, layer.outputBias, workers)
        // The residual: the layer's input is added back.
        for (index in projected.indices) {
            projected[index] += states[index]
        }
        val middle = layerNorm(projected, tokens, hiddenSize, layer.norm1Weight, layer.norm1Bias, epsilon)
        val up = matmul(middle, tokens, layer.upWeights, layer.upBias, workers)
        for (index in up.indices) {
            up[index] = gelu(up[index])
        }
        val down = matmul(up, tokens, layer.downWeights, layer.downBias, workers)
        // The second residual.
        for (index in down.indices) {
            down[index] += middle[index]
        }
        return layerNorm(down, tokens, hiddenSize, layer.norm2Weight, layer.norm2Bias, epsilon)
    }

    // Self-attention over all [tokens]. For each head, the score of a pair of tokens is the dot product of one token's
    // query with the other token's key, scaled by 1 / sqrt(head size) so the scores do not grow with the head size; the
    // scores are turned into weights by softmax, and a token's context is the weighted sum of the values. There is no
    // padding mask: one text is one sequence. Each head is computed by one thread, in a fixed order.
    private fun attention(queries: FloatArray, keys: FloatArray, values: FloatArray, tokens: Int): FloatArray {
        val context = FloatArray(tokens * hiddenSize)
        val scale = (1.0 / sqrt(headSize.toDouble())).toFloat()
        workers.forBlocks(headCount, { from, to ->
            val scores = FloatArray(tokens * tokens)
            for (head in from until to) {
                // This head's part of each token's vector starts here.
                val offset = head * headSize
                for (first in 0 until tokens) {
                    for (second in 0 until tokens) {
                        var dot = 0f
                        for (dimension in 0 until headSize) {
                            dot += queries[first * hiddenSize + offset + dimension] *
                                keys[second * hiddenSize + offset + dimension]
                        }
                        scores[first * tokens + second] = dot * scale
                    }
                }
                softmaxRows(scores, tokens, tokens)
                for (first in 0 until tokens) {
                    for (dimension in 0 until headSize) {
                        var sum = 0f
                        for (second in 0 until tokens) {
                            sum += scores[first * tokens + second] * values[second * hiddenSize + offset + dimension]
                        }
                        context[first * hiddenSize + offset + dimension] = sum
                    }
                }
            }
        })
        return context
    }
}
