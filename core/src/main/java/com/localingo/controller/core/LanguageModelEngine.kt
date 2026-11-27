package com.localingo.controller.core

// LanguageModelEngine.kt
//
// What this file does: it declares the two small ports through which the plain-Kotlin code reaches the language model
// on the phone (Gemma): LanguageModelEngine (one loaded model that answers one question at a time) and EngineOpener
// (loads a model file into an engine), with the engine's two sizes.
//
// How it fits: the engine's library (LiteRT-LM) is used only in the view (view/platform), which fills in these ports.
// PhoneWriterOpener (PhoneWriterOpener.kt) and PhoneWriter (PhoneWriter.kt) use them to give the AI module a Writer
// for a model file the learner downloaded.

/**
 * The context the engine is opened with, in tokens (a token is a word or a piece of a word): a prompt of up to about
 * 40 thousand characters and its reply. A prompt that does not fit makes the step fail.
 */
const val ENGINE_CONTEXT_TOKENS: Int = 16384

/**
 * The longest reply a step may write, in tokens: enough for the translation (one to two thousand tokens), and an end
 * to a model that does not stop.
 */
const val ENGINE_MAX_REPLY_TOKENS: Int = 4096

/**
 * One language model loaded in the phone's memory. "AutoCloseable": close frees the memory.
 * - reply answers one question in a conversation of its own and blocks until the whole text is written;
 * - cancel is called from another thread and ends the generation that runs, so reply ends with an exception; it does
 *   nothing when none runs;
 * - backend is "GPU" or "CPU", and lastTokens is the number of tokens the last reply used (null when not known).
 */
interface LanguageModelEngine : AutoCloseable {

    /** "GPU" or "CPU": where the model runs. */
    val backend: String

    /** The number of tokens the last reply used, or null when not known. */
    val lastTokens: Int?

    /**
     * The reply to [user] under the instructions [system], written at [temperature] (how freely the model chooses its
     * words), at most [maxTokens] long.
     */
    fun reply(system: String, user: String, temperature: Double, maxTokens: Int): String

    /** Ends the generation that runs. */
    fun cancel()
}

/**
 * Loads the model file at a path into an engine (the GPU when the phone has one, else the CPU). It takes seconds. A
 * "fun interface" has one function, so the view can give it as a lambda.
 */
fun interface EngineOpener {

    /**
     * The engine for the model file at [modelPath], opened with [contextTokens]. Throws when the file cannot be used.
     */
    fun open(modelPath: String, contextTokens: Int): LanguageModelEngine
}
