package com.localingo.ai.testkit

// LiteRtPhoneWriters.kt
//
// What this file does: it runs Gemma on this computer the way the phone runs it: with LiteRT-LM (its desktop build, the
// same version as the app's), from the same.litertlm file, with the app's settings (a context of 16384 tokens, replies
// of at most 4096 tokens, thinking off, a new conversation for every question, the step's temperature). Nothing here
// reaches the network: the library runs the model inside the test's own process.
//
// One difference from the phone: it runs on the computer's CPU, not its GPU. On a Mac (measured, LiteRT-LM
// 0.18.1) the GPU backend (WebGPU) answers about five times faster but drops words, so the replies are broken JSON; the
// CPU gives the right replies. "-PaiGemmaBackend=GPU" tries the GPU again, for a later version of the library.
//
// How it fits: it fills the module's phone port (PhoneWriterFactory), as the app's GemmaWriterFactory does on a phone,
// so a model test goes through the same registry, catalog check and writer rules. It mirrors the app's GemmaEngine.kt and
// the limits of the controller's LanguageModelEngine.kt; keep them the same. Only the tests use the library.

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
import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.StoppedException
import com.localingo.ai.llm.PhoneWriterFactory
import com.localingo.ai.llm.Writer
import java.io.File

// The app's settings (GemmaEngine.kt and LanguageModelEngine.kt): the context the engine is opened with, the longest
// reply, and the sampler's other two settings.
private const val CONTEXT_TOKENS: Int = 16384
private const val MAX_REPLY_TOKENS: Int = 4096
private const val TOP_K: Int = 64
private const val TOP_P: Double = 0.95

/**
 * Opens a .litertlm file with LiteRT-LM. One engine is loaded for each file and kept for the whole test run, because
 * loading takes seconds and gigabytes; every writer of that file shares it. The backend is the CPU, or the GPU when the
 * system property "localingo.gemmaBackend" says GPU (set from the Gradle property aiGemmaBackend).
 */
object LiteRtPhoneWriters : PhoneWriterFactory {

    // The loaded engines, by the file's path, and the backend each runs on ("GPU" or "CPU").
    private val engines: MutableMap<String, Engine> = HashMap()
    private val backends: MutableMap<String, String> = HashMap()

    override fun open(modelFile: File): Writer {
        return LiteRtWriter(engineFor(modelFile))
    }

    /** The backend the engine of [modelFile] runs on, or null when it is not loaded. */
    fun backendOf(modelFile: File): String? {
        synchronized(engines) {
            return backends[modelFile.path]
        }
    }

    // The engine of [modelFile], loaded the first time on the chosen backend. Throws ModelException (NOT_READY) when
    // it cannot be loaded.
    private fun engineFor(modelFile: File): Engine {
        synchronized(engines) {
            val loaded = engines[modelFile.path]
            if (loaded != null) {
                return loaded
            }
            val cacheFolder = File(ProjectFiles.projectFolder, "AI_architecture/build/litertlm-cache")
            cacheFolder.mkdirs()
            var backendName = "CPU"
            var backend: Backend = Backend.CPU()
            if (System.getProperty("localingo.gemmaBackend") == "GPU") {
                backendName = "GPU"
                backend = Backend.GPU()
            }
            val engine: Engine
            try {
                engine = start(modelFile, backend, cacheFolder)
            } catch (problem: Throwable) {
                throw ModelException("LiteRT-LM cannot load ${modelFile.name} on the $backendName: ${problem.message}",
                    null, ProblemKind.NOT_READY)
            }
            engines[modelFile.path] = engine
            backends[modelFile.path] = backendName
            return engine
        }
    }

    // One engine on [backend], loaded and ready. An engine that fails to load is closed again.
    private fun start(modelFile: File, backend: Backend, cacheFolder: File): Engine {
        val engine = Engine(EngineConfig(
            modelPath = modelFile.path,
            backend = backend,
            maxNumTokens = CONTEXT_TOKENS,
            cacheDir = cacheFolder.path,
        ))
        try {
            engine.initialize()
        } catch (problem: Throwable) {
            try {
                engine.close()
            } catch (ignored: Throwable) {
            }
            throw problem
        }
        return engine
    }
}

/** One writer on a loaded [engine]: every call is a new conversation, as on the phone. */
private class LiteRtWriter(private val engine: Engine) : Writer {

    // The conversation that answers now, or null. stop() comes from another thread, so every use is locked.
    private var conversation: Conversation? = null
    private val lock = Any()

    @Volatile
    private var stopped: Boolean = false

    override fun write(system: String, user: String, temperature: Double): String {
        stopped = false
        // A temperature of 0 means the most likely word every time: a sampler that picks from one word.
        var topK = TOP_K
        if (temperature <= 0.0) {
            topK = 1
        }
        val config = ConversationConfig(
            systemInstruction = Contents.of(system),
            samplerConfig = SamplerConfig(topK = topK, topP = TOP_P, temperature = temperature),
            maxOutputToken = MAX_REPLY_TOKENS,
            thinkingConfig = ThinkingConfig(enableThinking = false),
        )
        val asking = engine.createConversation(config)
        synchronized(lock) {
            conversation = asking
        }
        try {
            val answer = asking.sendMessage(user)
            if (stopped) {
                throw StoppedException()
            }
            return textOf(answer)
        } catch (problem: StoppedException) {
            throw problem
        } catch (problem: Exception) {
            // A failure after a stop is the stop; anything else is the model's failure, in plain words.
            if (stopped) {
                throw StoppedException()
            }
            throw ModelException("the model failed: ${problem.message}", null, ProblemKind.OTHER)
        } finally {
            synchronized(lock) {
                conversation = null
            }
            asking.close()
        }
    }

    override fun stop() {
        stopped = true
        synchronized(lock) {
            val current = conversation
            if (current != null && current.isAlive) {
                current.cancelProcess()
            }
        }
    }

    // The text parts of [answer], joined.
    private fun textOf(answer: Message): String {
        val text = StringBuilder()
        for (part in answer.contents.contents) {
            if (part is Content.Text) {
                text.append(part.text)
            }
        }
        return text.toString()
    }
}
