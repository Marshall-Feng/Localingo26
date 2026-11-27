package com.localingo.ai.prototype

// BenchPhoneWriters.kt
//
// What this file does: it runs Gemma on this computer exactly as LiteRtPhoneWriters does (the same file, engine and
// settings), and also writes down LiteRT-LM's own measurements of every call: how many tokens the prompt had, how fast
// they were read ("prefill"), how many tokens the reply had and how fast they were written ("decode"). These numbers
// let the review compare a Mac with a phone, because published phone numbers are given the same way.
//
// How it fits: a bench for comparing small, fast models. Only GemmaBench uses it. It
// is test code: nothing here ships in the app. It fills the module's phone port, as the app's GemmaWriterFactory does.

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.localingo.ai.llm.PhoneWriterFactory
import com.localingo.ai.llm.Writer
import com.localingo.ai.testkit.ProjectFiles
import java.io.File

// The app's settings, the same as LiteRtPhoneWriters.kt.
private const val CONTEXT_TOKENS: Int = 16384
private const val MAX_REPLY_TOKENS: Int = 4096
private const val TOP_K: Int = 64
private const val TOP_P: Double = 0.95

/**
 * One call's measurements: the step's task line (the first line of its prompt), the whole time in seconds, the prompt's
 * tokens and the speed they were read at, and the reply's tokens and the speed they were written at.
 */
data class CallSpeed(
    val task: String,
    val seconds: Double,
    val promptTokens: Int,
    val prefillTokensPerSecond: Double,
    val replyTokens: Int,
    val decodeTokensPerSecond: Double,
    val timeToFirstTokenSeconds: Double,
)

/**
 * Opens Gemma with LiteRT-LM on the CPU, measuring every call. [speeds] holds the measurements, in order. With
 * [speculative], LiteRT-LM's speculative decoding is on (it guesses several reply tokens at once and checks them, for a
 * model file that supports it). With [fileToOpen], that file is opened instead of the one the module asks for (see
 * open). LiteRT-LM calls speculative decoding and the measurements "experimental"; a bench may use them, the app does
 * not.
 */
@OptIn(ExperimentalApi::class)
class BenchPhoneWriters(
    private val speculative: Boolean = false,
    private val fileToOpen: File? = null,
) : PhoneWriterFactory {

    /** The measurements of every call so far. */
    val speeds: MutableList<CallSpeed> = ArrayList()

    /** How long the engine took to load, in seconds (0 until it is loaded). */
    var loadSeconds: Double = 0.0

    /**
     * The seed of the model's sampling, for the calls from now on. With the same seed and the same message the model
     * writes the same reply, so a bench that runs a case again gives each run its own seed. The app leaves it at 0.
     */
    @Volatile
    var seed: Int = 0

    private var engine: Engine? = null

    // Opens [modelFile], or [fileToOpen] when one is given: a bench of a model that is not in the app's catalog asks
    // the module for Gemma (which is installed) and is given this file instead. Only a bench does this.
    override fun open(modelFile: File): Writer {
        var file = modelFile
        if (fileToOpen != null) {
            file = fileToOpen
        }
        var loaded = engine
        if (loaded == null) {
            // LiteRT-LM measures a call only when this flag is on before the engine is made.
            ExperimentalFlags.enableBenchmark = true
            ExperimentalFlags.enableSpeculativeDecoding = speculative
            val cacheFolder = File(ProjectFiles.projectFolder, "AI_architecture/build/litertlm-cache")
            cacheFolder.mkdirs()
            val started = System.currentTimeMillis()
            loaded = Engine(EngineConfig(
                modelPath = file.path,
                backend = Backend.CPU(),
                maxNumTokens = CONTEXT_TOKENS,
                cacheDir = cacheFolder.path,
            ))
            loaded.initialize()
            loadSeconds = (System.currentTimeMillis() - started) / 1000.0
            engine = loaded
        }
        return BenchWriter(loaded, speeds, { seed })
    }

    /** Closes the engine. */
    fun close() {
        val loaded = engine
        if (loaded != null) {
            loaded.close()
        }
        engine = null
    }
}

/**
 * One writer on [engine]; every call is a new conversation, as on the phone, and is measured into [speeds]. [seedNow]
 * gives the sampling seed of each call.
 */
@OptIn(ExperimentalApi::class)
private class BenchWriter(
    private val engine: Engine,
    private val speeds: MutableList<CallSpeed>,
    private val seedNow: () -> Int,
) : Writer {

    override fun write(system: String, user: String, temperature: Double): String {
        var topK = TOP_K
        if (temperature <= 0.0) {
            topK = 1
        }
        val config = ConversationConfig(
            systemInstruction = Contents.of(system),
            samplerConfig = SamplerConfig(topK = topK, topP = TOP_P, temperature = temperature, seed = seedNow()),
            maxOutputToken = MAX_REPLY_TOKENS,
            thinkingConfig = ThinkingConfig(enableThinking = false),
        )
        val conversation = engine.createConversation(config)
        try {
            val started = System.currentTimeMillis()
            val answer = conversation.sendMessage(user)
            val seconds = (System.currentTimeMillis() - started) / 1000.0
            val info = conversation.getBenchmarkInfo()
            // The step is named by its prompt's task line ("# Task: write a practice conversation").
            var task = ""
            for (line in system.lines()) {
                if (task.isEmpty() && line.startsWith("# Task:")) {
                    task = line.removePrefix("# Task:").trim()
                }
            }
            synchronized(speeds) {
                speeds.add(CallSpeed(task, seconds, info.lastPrefillTokenCount, info.lastPrefillTokensPerSecond,
                    info.lastDecodeTokenCount, info.lastDecodeTokensPerSecond, info.timeToFirstTokenInSecond))
            }
            val text = StringBuilder()
            for (part in answer.contents.contents) {
                if (part is Content.Text) {
                    text.append(part.text)
                }
            }
            return text.toString()
        } finally {
            conversation.close()
        }
    }

    // The bench never stops a call: each one runs to its end, so that its time is complete.
    override fun stop() {
    }
}
