package com.localingo.controller.core

// PhoneWriter.kt
//
// What this file does: it is the writer of one model file on the phone. It loads the engine when the writer is made
// and again after release closed it; it asks one question at a time; a stop ends the generation that runs (the call
// then throws StoppedException); and it turns the engine's failures into ModelException with plain words.
//
// How it fits: PhoneWriterOpener (PhoneWriterOpener.kt) makes one PhoneWriter for each model file and gives it to the
// AI module, which calls write on its worker thread and stop from the main thread. The engine comes from the
// EngineOpener port (LanguageModelEngine.kt), which the view fills in.

import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.StoppedException
import com.localingo.ai.llm.Writer
import java.io.File
import java.util.concurrent.locks.ReentrantLock

/**
 * The writer of the model [file], whose engine [opener] loads. One question at a time (the AI module has one worker
 * thread, and the lock makes it true for every caller), and no change of the engine (load, close) while one is asked.
 * "AutoCloseable": close frees the engine.
 */
internal class PhoneWriter(val file: File, private val opener: EngineOpener) : Writer, AutoCloseable {

    // Held while a question is asked or the engine is loaded or closed. Only one thread can hold it at a time; another
    // thread that asks for it waits (lock) or gives up at once (tryLock).
    private val callLock: ReentrantLock = ReentrantLock()

    // The loaded engine, or null. It is changed only while callLock is held. "Volatile": a change on one thread is
    // seen at once on another (stop and backend read it without the lock).
    @Volatile
    private var engine: LanguageModelEngine? = null

    // True while a question is asked, so that a stop that comes between questions does nothing.
    @Volatile
    private var asking: Boolean = false

    // True from a stop until the next question starts: the engine ends a cancelled generation with some failure of its
    // own, and this tells that failure from a real one.
    @Volatile
    private var cancelled: Boolean = false

    /** Loads the engine when it is not loaded. Throws ModelException (NOT_READY or OTHER) with a plain message. */
    fun load() {
        callLock.lock()
        try {
            engineForCall()
        } finally {
            callLock.unlock()
        }
    }

    override fun write(system: String, user: String, temperature: Double): String {
        callLock.lock()
        try {
            cancelled = false
            asking = true
            try {
                val loaded = engineForCall()
                // A stop that came while the engine was loading (which cannot be interrupted) ends the step now,
                // before any question is asked.
                if (cancelled) {
                    throw StoppedException()
                }
                val text = ask(loaded, system, user, temperature)
                // A stop that came as the reply was finished: the learner asked to stop, so the reply is not used.
                if (cancelled) {
                    throw StoppedException()
                }
                return text
            } finally {
                asking = false
            }
        } finally {
            callLock.unlock()
        }
    }

    override fun stop() {
        // Nothing runs: nothing to stop, and no flag is left for the next question.
        if (!asking) {
            return
        }
        cancelled = true
        val current = engine
        if (current != null) {
            current.cancel()
        }
    }

    override fun close() {
        // A close waits for the question that runs (a few seconds at most for a stopped one).
        callLock.lock()
        try {
            closeEngine()
        } finally {
            callLock.unlock()
        }
    }

    /** Closes the engine unless a question runs now (then it does nothing). */
    fun releaseIfIdle() {
        if (!callLock.tryLock()) {
            return
        }
        try {
            closeEngine()
        } finally {
            callLock.unlock()
        }
    }

    /** "GPU" or "CPU" of the loaded engine, or null when none is loaded. */
    fun backend(): String? {
        val current = engine
        if (current == null) {
            return null
        }
        return current.backend
    }

    /** The number of tokens the last answer used, or null when no engine is loaded or it does not say. */
    fun lastTokens(): Int? {
        val current = engine
        if (current == null) {
            return null
        }
        return current.lastTokens
    }

    // Closes the engine, when there is one. Called with callLock held. A failure to close (of any kind) frees nothing
    // more and tells nothing the learner could use, so it is ignored.
    private fun closeEngine() {
        val old = engine
        if (old == null) {
            return
        }
        engine = null
        try {
            old.close()
        } catch (ignored: Throwable) {
        }
    }

    // The engine for a question: the loaded one, or one loaded now. Called with callLock held.
    private fun engineForCall(): LanguageModelEngine {
        val current = engine
        if (current != null) {
            return current
        }
        if (!file.isFile) {
            throw ModelException("the model file ${file.name} is not on this phone", null, ProblemKind.NOT_READY)
        }
        try {
            val opened = opener.open(file.path, ENGINE_CONTEXT_TOKENS)
            engine = opened
            return opened
        } catch (error: OutOfMemoryError) {
            throw ModelException(
                "this phone does not have enough memory to load ${file.name}",
                null,
                ProblemKind.NOT_READY,
            )
        } catch (error: Exception) {
            throw ModelException(
                "the model ${file.name} could not be loaded: ${reasonOf(error)}",
                null,
                ProblemKind.OTHER,
            )
        } catch (error: LinkageError) {
            // The engine's native library cannot be loaded on this phone (for example an unsupported processor).
            throw ModelException(
                "the model ${file.name} cannot run on this phone: ${reasonOf(error)}",
                null,
                ProblemKind.OTHER,
            )
        }
    }

    // One question to the engine. A failure of the engine is a stop when the learner asked for one; otherwise it is a
    // failure of this call only, which does not make the model unusable (the next question may work).
    private fun ask(loaded: LanguageModelEngine, system: String, user: String, temperature: Double): String {
        try {
            return loaded.reply(system, user, temperature, ENGINE_MAX_REPLY_TOKENS)
        } catch (error: ModelException) {
            // Already in the form the AI module reads (a stop included): passed on as it is.
            throw error
        } catch (error: OutOfMemoryError) {
            if (cancelled) {
                throw StoppedException()
            }
            throw ModelException(
                "this phone ran out of memory while ${file.name} was writing",
                null,
                ProblemKind.NOT_READY,
            )
        } catch (error: Exception) {
            if (cancelled) {
                throw StoppedException()
            }
            throw ModelException("the model ${file.name} failed: ${reasonOf(error)}", null, ProblemKind.OTHER)
        }
    }

    // The message of [error] for developers: its own text, or its class name.
    private fun reasonOf(error: Throwable): String {
        val message = error.message
        if (message != null) {
            return message
        }
        val name = error::class.simpleName
        if (name != null) {
            return name
        }
        return ""
    }
}
