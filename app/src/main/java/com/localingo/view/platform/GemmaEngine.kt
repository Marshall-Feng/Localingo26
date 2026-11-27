package com.localingo.view.platform

// GemmaEngine.kt
//
// What this file does: it is the language model on the phone, as LiteRT-LM runs it: one Engine for the app, loaded
// from the model file (a Gemma 4 .litertlm file), and a conversation of its own for every question. This is the only
// file that uses the library. The engine tries the phone's GPU first and falls back to the CPU; thinking is turned off
// (the steps need the answer, not the model's reasoning); the sampler takes the temperature of the step. Nothing here
// reaches the network: the library runs the model in the app's own process, and it adds no permission (the manifest
// asks for the GPU libraries as optional).
//
// How it fits: this fills in the controller's LanguageModelEngine port. GemmaWriterFactory opens it through the
// EngineOpener port; PhoneWriter (controller) decides when the engine is loaded, closed and cancelled.

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.localingo.controller.core.LanguageModelEngine

// The sampler's other settings: the number of most likely words the next word is chosen from, and the share of
// probability they must cover (Gemma's usual values).
private const val TOP_K: Int = 64
private const val TOP_P: Double = 0.95

/** One loaded Gemma model ([engine]), running on [backend] ("GPU" or "CPU"). Made by GemmaEngine.open. */
internal class GemmaEngine private constructor(
    private val engine: Engine,
    override val backend: String,
) : LanguageModelEngine {

    // The conversation that answers now, or null. cancel comes from another thread, so every use is inside
    // synchronized(lock): only one thread at a time runs such a block.
    private var conversation: Conversation? = null
    private val lock: Any = Any()

    // The number of tokens of the last answer. "Volatile": the worker thread writes it and the main thread reads it.
    @Volatile
    private var tokensOfLastReply: Int? = null

    override val lastTokens: Int?
        get() {
            return tokensOfLastReply
        }

    override fun reply(system: String, user: String, temperature: Double, maxTokens: Int): String {
        // A temperature of 0 means the most likely word every time: a sampler that picks from one word.
        var topK = TOP_K
        if (temperature <= 0.0) {
            topK = 1
        }
        val sampler = SamplerConfig(topK = topK, topP = TOP_P, temperature = temperature)
        val config = ConversationConfig(
            systemInstruction = Contents.of(system),
            samplerConfig = sampler,
            maxOutputToken = maxTokens,
            thinkingConfig = ThinkingConfig(enableThinking = false),
        )
        // A new conversation for every question: the steps share nothing but the loaded model, and the answer of one
        // must not leak into the next.
        val asking = engine.createConversation(config)
        synchronized(lock) {
            conversation = asking
        }
        try {
            val answer = asking.sendMessage(user)
            tokensOfLastReply = asking.getTokenCount()
            return textOf(answer)
        } finally {
            // Taken out first, so a cancel that comes now finds nothing to cancel, then closed.
            synchronized(lock) {
                conversation = null
            }
            asking.close()
        }
    }

    override fun cancel() {
        synchronized(lock) {
            // The isAlive test skips a conversation that has just been closed.
            val current = conversation
            if (current != null && current.isAlive) {
                current.cancelProcess()
            }
        }
    }

    override fun close() {
        engine.close()
    }

    // The text of an [answer]: its text parts joined (an answer may have other parts, such as a tool call, which the
    // steps never ask for).
    private fun textOf(answer: Message): String {
        val text = StringBuilder()
        for (part in answer.contents.contents) {
            if (part is Content.Text) {
                text.append(part.text)
            }
        }
        return text.toString()
    }

    // A "companion object" holds functions of the class itself; a caller writes GemmaEngine.open(...).
    companion object {

        /**
         * Loads the model file at [modelPath]: on the GPU when the phone has one that works, else on the CPU.
         * [cacheDir] is where the library keeps what it prepares for the phone's GPU, which makes the next load faster;
         * [contextTokens] is the context the engine is opened with. Takes seconds. Throws when the file cannot be
         * loaded on either.
         */
        fun open(modelPath: String, cacheDir: String, contextTokens: Int): GemmaEngine {
            // The GPU first. Its failure is kept, to attach to the CPU's failure for the developer.
            val gpuProblem: Exception
            try {
                return GemmaEngine(start(modelPath, Backend.GPU(), cacheDir, contextTokens), "GPU")
            } catch (error: Exception) {
                gpuProblem = error
            }
            try {
                return GemmaEngine(start(modelPath, Backend.CPU(), cacheDir, contextTokens), "CPU")
            } catch (error: Exception) {
                // The CPU failed too: its failure is the one reported, with the GPU's attached ("suppressed").
                error.addSuppressed(gpuProblem)
                throw error
            }
        }

        // One engine on [backend], loaded and ready. An engine that fails to load is closed again (a failure to close
        // is ignored), so no memory is held, and the load's failure is passed on.
        private fun start(modelPath: String, backend: Backend, cacheDir: String, contextTokens: Int): Engine {
            val engine = Engine(
                EngineConfig(
                    modelPath = modelPath,
                    backend = backend,
                    maxNumTokens = contextTokens,
                    cacheDir = cacheDir,
                ),
            )
            try {
                engine.initialize()
            } catch (error: Throwable) {
                try {
                    engine.close()
                } catch (ignored: Throwable) {
                }
                throw error
            }
            return engine
        }
    }
}
