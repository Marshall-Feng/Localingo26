package com.localingo.ai.framework

// StepModel.kt
//
// What this file does: it holds what one step runs on, opened when the step starts: a writer, or for the
// understanding step the small model with (when there is one) a writer that can take over.
//
// How it fits: the facade (AiReadWrite.kt) makes a StepModel when the run asks for one (RunEnvironment.open). The run
// (Run.kt) keeps it while the step runs, so that stop() can reach it; RunOneStep.kt uses it. The model is read when the
// step starts and kept to its end, so a model call already running is never switched.

import com.localingo.ai.bert.Understander
import com.localingo.ai.llm.Writer

/**
 * What a step runs on. [name] labels the records and the Working state.
 * - A writing step has a writer and no [understander].
 * - The understanding step may have an [understander] (the small model). Then [canHandOver] says whether a writer can
 *   take the step over: the writer named [writerName], opened only when it is needed. Without one ([canHandOver]
 *   false) the small model must answer by itself.
 * [openWriter] opens the writer the first time it is needed (loading a model on the phone takes seconds and memory).
 */
class StepModel(
    val name: String,
    val understander: Understander?,
    val canHandOver: Boolean,
    val writerName: String,
    private val openWriter: () -> Writer,
) {
    // The writer once it was opened, else null. "@Volatile" makes a change made on one thread seen at once by the
    // others: stop() is called from the main thread while the worker thread may be opening the writer.
    @Volatile
    private var openedWriter: Writer? = null

    // Only one thread at a time may open the writer.
    private val openLock = Any()

    /** The writer. It is opened the first time it is asked for, and kept. */
    val writer: Writer
        get() {
            // "synchronized" lets one thread at a time run the block, so the writer is never opened twice.
            synchronized(openLock) {
                val current = openedWriter
                if (current != null) {
                    return current
                }
                val opened = openWriter()
                openedWriter = opened
                return opened
            }
        }

    /**
     * Ends the call in progress on the small model and on the writer, if the writer was opened. It never opens anything
     * and never waits for the opening of the writer.
     */
    fun stop() {
        if (understander != null) {
            understander.stop()
        }
        val current = openedWriter
        if (current != null) {
            current.stop()
        }
    }

    companion object {
        /** The model of a writing step: [writer] under the name [name]. */
        fun ofWriter(name: String, writer: Writer): StepModel {
            return StepModel(name, null, true, name, { writer })
        }
    }
}
