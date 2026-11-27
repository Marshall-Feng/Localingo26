package com.localingo.ai.bert

// Tokenizer.kt
//
// What this file does: it says what a tokenizer is (it turns a text into the numbers, "ids", of a model's vocabulary)
// and picks the right one for a pack. There are two, both in plain Kotlin: SentencePiece Unigram (XLM-R models:
// UnigramTokenizer.kt) and WordPiece (BERT models: WordPieceTokenizer.kt). Both read their vocabulary from the pack, so
// the pack file is all a model needs.
//
// Known differences from the original tokenizers, said once: SentencePiece's own normalization rules (a precompiled
// character map) are replaced by Unicode NFKC and collapsed spaces, and several unknown characters in a row are not
// fused into one unknown token.
//
// How it fits: TransformerEncoder calls tokenizerFromPack once and then encode() for every text.

import java.nio.charset.StandardCharsets

/** Turns a text into the ids of a model's vocabulary. */
interface Tokenizer {
    /** The id of the unknown token: what a character that is in no piece of the vocabulary becomes. */
    val unknownId: Int

    /**
     * The ids of [text], with the model's special tokens around them (for example `<s>` ... `</s>`). There is no length
     * limit: the caller compares the count with the model's window.
     */
    fun encode(text: String): IntArray
}

/**
 * The tokenizer that [pack] holds. The header key "tokenizer" is an object: "type" ("unigram" or "wordpiece"), the ids
 * of the special tokens ("unk", "bos", "eos", "cls", "sep"; -1 for none) and the flags ("lowercase", "strip_accents").
 * The words are the "bytes" tensor "tokenizer.vocab" (the words joined by a line break, in id order) and, for Unigram,
 * the "f32" tensor "tokenizer.scores". Throws IllegalArgumentException, naming the pack, when something is missing.
 */
fun tokenizerFromPack(pack: Pack): Tokenizer {
    val settings = pack.header["tokenizer"]
    if (settings !is Map<*, *>) {
        throw IllegalArgumentException("${pack.source} has no \"tokenizer\" settings")
    }
    val words = String(pack.bytes("tokenizer.vocab"), StandardCharsets.UTF_8).split("\n")
    val type = settings["type"]
    if (type == "unigram") {
        return UnigramTokenizer(
            pieces = words,
            scores = pack.floats("tokenizer.scores"),
            unknownId = specialId(settings, "unk"),
            startId = specialId(settings, "bos"),
            endId = specialId(settings, "eos"),
            lowercase = settings["lowercase"] == true,
        )
    }
    if (type == "wordpiece") {
        return WordPieceTokenizer(
            vocabulary = words,
            unknownId = specialId(settings, "unk"),
            startId = specialId(settings, "cls"),
            endId = specialId(settings, "sep"),
            lowercase = settings["lowercase"] != false,
            stripAccents = settings["strip_accents"] != false,
        )
    }
    throw IllegalArgumentException("${pack.source}: the tokenizer type must be unigram or wordpiece (found \"$type\")")
}

// The id of the special token [key] in the tokenizer [settings], or -1 when there is none.
private fun specialId(settings: Map<*, *>, key: String): Int {
    val value = settings[key]
    if (value is Number) {
        return value.toInt()
    }
    return -1
}
