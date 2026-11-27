package com.localingo.controller.core

// ScreenProblem.kt
//
// What this file does: it turns what went wrong with a model step into a form a screen can word for the learner (a
// ScreenProblem). The AI module reports a failed step as a Problem of its own (a kind, a sentence, the writer's raw
// reply) or throws an exception; the screens choose their words by the kind given here and never print a message
// that was not written for the learner.
//
// How it fits: the presenters of the check-in and the place phrases call screenProblemOf when a run fails or a job
// throws; OpenRun.kt uses it for the cards of other screens; the view's problem texts word each kind. The module's
// sentence (detail) is shown only by Developer options and the setup's reason.

import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.Problem
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.RateLimitException
import com.localingo.ai.framework.ReadyContent
import com.localingo.ai.framework.StoppedException

/** The kinds of problem a screen has words for. */
enum class ScreenProblemKind {
    // The learner pressed Stop. Not an error: the screen says "stopped" and offers to go on.
    STOPPED,

    // The provider said "too many requests" (a free tier). Try again in retryAfterSeconds, when it is known.
    BUSY,

    // The writer answered, but not in the form the step needs, even after the retries.
    BAD_REPLY,

    // The model could not be reached (no network, a server that does not answer, a wait that ran out).
    UNREACHABLE,

    // The provider refused the learner's own key.
    KEY_REJECTED,

    // The provider does not know the model.
    NOT_FOUND,

    // No model is ready for the step: none chosen, a file not downloaded, no key, too little memory, the internet
    // switch off. The setup says what is missing.
    NOT_READY,

    // Anything else: a bug, or a file that could not be used.
    UNEXPECTED,
}

/**
 * One problem, as a screen shows it. [retryAfterSeconds] is set only for BUSY, and only when the provider sent a
 * number. [detail] is the module's sentence or an exception's message, for Developer options and for the setup's
 * reason: it may hold the model's own words, so it is never written to a file. [ready] is the ready content to offer
 * while no model can write (three common phrases and a joke, the AI module's ReadyContent.kt), or null.
 */
data class ScreenProblem(
    val kind: ScreenProblemKind,
    val retryAfterSeconds: Int? = null,
    val detail: String = "",
    val ready: ReadyContent? = null,
)

/** The screen problem that the AI module's [problem] (a failed step) stands for. */
fun screenProblemOf(problem: Problem): ScreenProblem {
    // Each kind of the module has one kind of the screens; the module's OTHER is UNEXPECTED here.
    val kind: ScreenProblemKind = when (problem.kind) {
        ProblemKind.UNREACHABLE -> ScreenProblemKind.UNREACHABLE
        ProblemKind.KEY_REJECTED -> ScreenProblemKind.KEY_REJECTED
        ProblemKind.RATE_LIMIT -> ScreenProblemKind.BUSY
        ProblemKind.NOT_FOUND -> ScreenProblemKind.NOT_FOUND
        ProblemKind.BAD_REPLY -> ScreenProblemKind.BAD_REPLY
        ProblemKind.NOT_READY -> ScreenProblemKind.NOT_READY
        ProblemKind.OTHER -> ScreenProblemKind.UNEXPECTED
    }
    return ScreenProblem(kind, problem.retryAfterSeconds, problem.message)
}

/**
 * The screen problem that [error] stands for. The kind comes from the exception's class and fields, never from its
 * message, so rewording a message in the AI module cannot change what the learner sees. A StoppedException and a
 * RateLimitException are both ModelExceptions, so they are tested first.
 */
fun screenProblemOf(error: Exception): ScreenProblem {
    // The detail is the exception's message, or its class name when it has none.
    var detail = error.message
    if (detail == null) {
        detail = error::class.simpleName
    }
    if (detail == null) {
        detail = ""
    }
    if (error is StoppedException) {
        return ScreenProblem(ScreenProblemKind.STOPPED, null, detail)
    }
    if (error is RateLimitException) {
        return ScreenProblem(ScreenProblemKind.BUSY, error.retryAfterSeconds, detail)
    }
    if (error is ModelException) {
        return screenProblemOf(Problem.fromException(error))
    }
    return ScreenProblem(ScreenProblemKind.UNEXPECTED, null, detail)
}
