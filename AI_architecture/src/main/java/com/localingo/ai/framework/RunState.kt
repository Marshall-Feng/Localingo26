package com.localingo.ai.framework

// RunState.kt
//
// What this file does: it names the states a run can be in. A run of a workflow is always in exactly one state, and
// every state is plain data that never changes: Working (a step runs), Waiting (a result waits for the learner),
// Failed (a step failed; the learner may try again), Stopped (the learner stopped the step) and Done (every step is
// finished). It also holds RunOutputs, what a finished run made.
//
// How it fits: the run (Run.kt) makes a new state at every change and hands it to the app through the listener the
// app gave. A screen draws the state and never asks the run anything else.

/**
 * What a finished run made. A field is null when the workflow has no step that makes it. [profile] is the learner's
 * profile after the profile update step, which the app saves. After a session with a safety note it holds only the
 * date and the marker of that session, never what it was about.
 */
data class RunOutputs(
    val situation: ContextIssue?,
    val conversation: Conversation?,
    val translation: Translation?,
    val phrases: PhraseSet?,
    val profile: Profile?,
)

/** The states of a run. The classes below are the only kinds of RunState ("sealed"). */
sealed interface RunState {

    /**
     * A [step] runs on [model] (a name for the screen, such as "online:groq:openai/gpt-oss-120b") since [startedAt]
     * (milliseconds since 1970, the usual clock of Java). When the free tier said "too many requests" and asked for a
     * short wait, the run waits by itself and then tries once more: [retryInSeconds] is the seconds left of that wait
     * (a new state each second, down to 1), and null while the step runs.
     */
    data class Working(
        val step: StepId,
        val model: String,
        val startedAt: Long,
        val retryInSeconds: Int? = null,
    ) : RunState

    /**
     * The [result] of [step] waits for the learner: confirm, reject (only when [canReject]), run again or go back.
     * [safetyNote] is the result's note, "" when there is none: the screen shows it first.
     */
    data class Waiting(
        val step: StepId,
        val result: StepResult,
        val canReject: Boolean,
        val safetyNote: String,
    ) : RunState

    /**
     * The [step] failed because of [problem]. With [canRetry] the learner may try again (after changing a model or a
     * key). Everything the run made so far, and the learner's words, are kept. When no model could write the step,
     * [ready] holds ready phrases and a joke to offer meanwhile (ReadyContent.kt); otherwise it is null.
     */
    data class Failed(
        val step: StepId,
        val problem: Problem,
        val canRetry: Boolean,
        val ready: ReadyContent? = null,
    ) : RunState

    /** The learner stopped [step]. Nothing was recorded. The learner may try again or go back. */
    data class Stopped(val step: StepId) : RunState

    /** Every step is finished. [additions] says what the profile update added, or is null when the workflow has none. */
    data class Done(val outputs: RunOutputs, val additions: ProfileAdditions?) : RunState

    /**
     * The state in words, for the message of an event that is not allowed now, for example "waiting for the learner at
     * conversation".
     */
    fun describe(): String {
        if (this is Working) {
            return "working on ${step.key}"
        }
        if (this is Waiting) {
            return "waiting for the learner at ${step.key}"
        }
        if (this is Failed) {
            return "failed at ${step.key}"
        }
        if (this is Stopped) {
            return "stopped at ${step.key}"
        }
        return "done"
    }
}
