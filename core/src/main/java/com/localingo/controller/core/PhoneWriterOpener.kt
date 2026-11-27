package com.localingo.controller.core

// PhoneWriterOpener.kt
//
// What this file does: it is the language model on the phone as the AI module wants it: a PhoneWriterFactory that
// gives a Writer (a PhoneWriter) for a model file the learner downloaded. It keeps ONE engine for each file (loading
// takes seconds and gigabytes), and it can close the engines to free their memory when the app has been in the
// background a while.
//
// How it fits: the view (view/platform) makes one PhoneWriterOpener with its EngineOpener and gives it to the AI
// module, which calls open on its worker thread; the view's main window calls release on the main thread. Which file
// may be opened, and whether the phone has the memory for it, is the AI module's rule (ModelRegistry) and is not
// repeated here.

import com.localingo.ai.llm.PhoneWriterFactory
import com.localingo.ai.llm.Writer
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The factory the AI module asks for the model on the phone. [opener] loads an engine. Every writer it made is kept,
 * so release can free their memory. Its functions may be called from any thread.
 */
class PhoneWriterOpener(private val opener: EngineOpener) : PhoneWriterFactory {

    // The writers made so far. A CopyOnWriteArrayList may be walked on one thread while another changes it: a walk
    // sees the list as it was when the walk began.
    private val made: CopyOnWriteArrayList<PhoneWriter> = CopyOnWriteArrayList()

    /**
     * Loads [modelFile] and gives back its writer. A file that was opened before (a download that was registered again)
     * is closed first, so only one engine holds it. Throws ModelException (kind NOT_READY or OTHER) when the engine
     * cannot load the file or the phone has no memory for it, naming the reason in plain words.
     */
    override fun open(modelFile: File): Writer {
        // The writers of the same file, found first and then closed.
        val sameFile = ArrayList<PhoneWriter>()
        for (writer in made) {
            if (writer.file.path == modelFile.path) {
                sameFile.add(writer)
            }
        }
        for (old in sameFile) {
            made.remove(old)
            old.close()
        }
        val writer = PhoneWriter(modelFile, opener)
        // Loaded now, so that the first failure is reported when the step starts and not in the middle of a question.
        writer.load()
        made.add(writer)
        return writer
    }

    /**
     * Closes the engines to free their memory (the app has been in the background a while). Each is loaded again when
     * a step asks it a question. An engine that is answering a question is left alone: the caller tries again the next
     * time the app is left.
     */
    fun release() {
        for (writer in made) {
            writer.releaseIfIdle()
        }
    }

    /** "GPU" or "CPU" of the engine that is loaded now, or null when none is (for a developer's report). */
    fun backend(): String? {
        for (writer in made) {
            val backend = writer.backend()
            if (backend != null) {
                return backend
            }
        }
        return null
    }

    /** The number of tokens the last answer used, or null (for a developer's report). */
    fun lastTokens(): Int? {
        for (writer in made) {
            val tokens = writer.lastTokens()
            if (tokens != null) {
                return tokens
            }
        }
        return null
    }
}
