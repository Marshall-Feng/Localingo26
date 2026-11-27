package com.localingo.controller.core

// OpenRun.kt
//
// What this file does: it says where the run of an open check-in is, as facts (OpenRun), for the cards and lists that
// point to it while the learner is elsewhere: Today's check-in card.
//
// How it fits: Today's presenter calls openRunOf with the run and with what RunningSteps says about it; its screen
// turns the facts into words and a tag.

import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.RunView
import com.localingo.ai.framework.StepId

/** The four places an open run can be in. */
enum class RunPlace {
    // A model step runs (or waits out a short rate limit and tries again by itself).
    WORKING,

    // A result waits for the learner's yes.
    WAITING,

    // A step failed: the learner can try again.
    NEEDS_RETRY,

    // The learner stopped a step.
    PAUSED,
}

/**
 * Where an open run is:
 * - [place]: one of the four places;
 * - [step]: the step it is at (null: not known);
 * - [retryIn]: the seconds left while the free tier is busy and the step waits to try again by itself (null otherwise);
 * - [problem]: the kind of problem when it needs a retry (null otherwise).
 */
data class OpenRun(
    val place: RunPlace,
    val step: StepId? = null,
    val retryIn: Int? = null,
    val problem: ScreenProblemKind? = null,
)

/**
 * Where [run] is, as the cards and lists of other screens say it. [live] is what RunningSteps.whereIs says about the
 * run: while a step runs now, it wins, with the step and the seconds left while the free tier is busy. Otherwise the
 * run's own state tells:
 * - a step saved while it worked (the app was closed): WORKING;
 * - a result that waits: WAITING, except the profile update, which the check-in confirms at once, so it counts as
 *   WORKING;
 * - a failed step: NEEDS_RETRY, with the kind of the problem;
 * - a stopped step: PAUSED;
 * - a finished run: null.
 */
fun openRunOf(run: RunView, live: OpenRun?): OpenRun? {
    if (live != null) {
        return live
    }
    val state = run.state
    if (state is RunState.Working) {
        return OpenRun(RunPlace.WORKING, state.step, state.retryInSeconds)
    }
    if (state is RunState.Waiting) {
        if (state.step == StepId.PROFILE_UPDATE) {
            return OpenRun(RunPlace.WORKING, state.step)
        }
        return OpenRun(RunPlace.WAITING, state.step)
    }
    if (state is RunState.Failed) {
        val problem = screenProblemOf(state.problem)
        return OpenRun(RunPlace.NEEDS_RETRY, state.step, null, problem.kind)
    }
    if (state is RunState.Stopped) {
        return OpenRun(RunPlace.PAUSED, state.step)
    }
    // The only state left is Done: a finished run has no card.
    return null
}
