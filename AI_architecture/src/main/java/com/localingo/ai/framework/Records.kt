package com.localingo.ai.framework

// Records.kt
//
// What this file does: it holds small records of what happened during a run: an output the learner turned down
// (Rejection), one model call (CallRecord), something the code put right by itself (Repair), the place a step reports
// both of those to (CallLog), and the answer of an action that may be refused (Check). None of them holds a key.
//
// How it fits: the steps write CallRecords and Repairs into the run's CallLog (see AskWriter.kt and RunOneStep.kt).
// The developer views of the app read them through Run.records() and Run.repairs(); the learner never sees them.

/** An [output] the learner turned down, with the [reason] when they gave one. T is the kind of output. */
data class Rejection<T>(val output: T, val reason: String? = null)

/**
 * One try of one model call, kept for the developer views. Every record says what produced it: the [model] that was
 * called, the [temperature], the [promptFile] and the [workflow]. [kind] is "writer" for a language model and "bert"
 * for the small understanding model. The small model has no prompt: for it, [reply] is the scores of the labels,
 * [promptFile] is the labels file and [user] is the learner's own words.
 */
data class CallRecord(
    // The key of the step, for example "understand".
    val step: String,
    // 1 for the first try, 2 for the try after a reply that could not be used, and so on.
    val attempt: Int,
    // Exactly what was sent to the model: the system prompt and the user message.
    val system: String,
    val user: String,
    // The model's raw reply. Null when the call itself failed.
    val reply: String?,
    // How long the call took, in milliseconds.
    val millis: Long,
    // Why the try failed (a reply that could not be used, or a failed call). Null when it worked.
    val error: String?,
    val model: String,
    val temperature: Double,
    val promptFile: String,
    val kind: String,
    val workflow: String,
)

/**
 * Something the code put right by itself, so the learner never sees a problem: a missing optional field filled with a
 * default, an entry the code refuses dropped, a step skipped because the writer gave no usable reply. [step] is the
 * key of the step, [text] says what was done. [fatal] is true when a whole step was skipped, false for a small repair.
 * For the developer views only, never shown to the learner.
 */
data class Repair(val step: String, val text: String, val fatal: Boolean = false)

/** Where a step reports its tries and its repairs. The run has one; it keeps everything it is told. */
interface CallLog {
    /** Called once for each try of a model call (a second try is a second call of this function). */
    fun call(record: CallRecord)

    /** Called for each thing the code put right by itself. */
    fun repair(repair: Repair)
}

/**
 * The answer of an action that may be refused (for example registering a downloaded model file): [ok] is true when it
 * went through, and [message] says in plain words what happened or why it was refused.
 */
data class Check(val ok: Boolean, val message: String) {
    companion object {
        /** The answer for an action that went through. */
        fun ok(message: String = "ok"): Check {
            return Check(true, message)
        }

        /** The answer for an action that was refused, with the reason. */
        fun refused(message: String): Check {
            return Check(false, message)
        }
    }
}
