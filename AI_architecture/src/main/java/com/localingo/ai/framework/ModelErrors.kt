package com.localingo.ai.framework

// ModelErrors.kt
//
// What this file does: it names the ways a model call can fail (ProblemKind), the exceptions a writer or a step
// throws (ModelException and its two special cases), and the Problem a failed step shows to the learner.
//
// How it fits: the writers (online providers, the model on the phone, the Demo) throw these exceptions. The run (Run.kt)
// catches them and turns each into a Problem inside the Failed state; the app then chooses the words for the learner
// from the ProblemKind. The learner never sees an exception message that was not written for them.

/** What went wrong, in a few words the app can choose a message by. */
enum class ProblemKind {
    /** No connection, a server that does not answer, or a wait that ran out. */
    UNREACHABLE,

    /** The online provider refused the learner's key. */
    KEY_REJECTED,

    /** The free tier said "too many requests". */
    RATE_LIMIT,

    /** The provider does not know the model or the address. */
    NOT_FOUND,

    /** The writer answered, but never with a reply the step could use, in all its tries. */
    BAD_REPLY,

    /** No model is set up for the step yet (nothing installed, no key). */
    NOT_READY,

    /** Anything else. */
    OTHER,
}

/**
 * A model problem the learner can understand: no connection, a key that was refused, a reply that could not be used.
 * [kind] says which. [rawOutput] holds the writer's reply when there was one, so a developer view can show it. "open"
 * means other exception classes may be built on this one (the two below are).
 */
open class ModelException(
    message: String,
    val rawOutput: String? = null,
    val kind: ProblemKind = ProblemKind.OTHER,
) : Exception(message)

/**
 * The free tier said "too many requests". [retryAfterSeconds] is how long the provider asked to wait (its
 * "Retry-After" answer), or null when it did not say.
 */
class RateLimitException(message: String, val retryAfterSeconds: Int?) :
    ModelException(message, null, ProblemKind.RATE_LIMIT)

/**
 * The learner stopped the step. It is a ModelException so that code which already handles model problems keeps
 * working, but it is not a fault of the model: a stopped step is never tried again, nothing is recorded, and the app
 * answers it with "stopped", not with an error.
 */
class StoppedException(message: String = "stopped") : ModelException(message)

/**
 * What a failed step shows: the [kind] of problem, a [message] in plain words, the writer's raw reply when there was
 * one ([rawOutput], for developer views), and how long the provider asked to wait after a rate limit
 * ([retryAfterSeconds], null when it did not say).
 */
data class Problem(
    val kind: ProblemKind,
    val message: String,
    val rawOutput: String? = null,
    val retryAfterSeconds: Int? = null,
) {
    // A "companion object" holds functions that belong to the class itself rather than to one Problem; a caller writes
    // Problem.fromException(...).
    companion object {
        /** The Problem that the model exception [exception] stands for. */
        fun fromException(exception: ModelException): Problem {
            var message = exception.message
            if (message == null) {
                message = "the model could not be used"
            }
            var retryAfterSeconds: Int? = null
            if (exception is RateLimitException) {
                retryAfterSeconds = exception.retryAfterSeconds
            }
            return Problem(exception.kind, message, exception.rawOutput, retryAfterSeconds)
        }
    }
}
