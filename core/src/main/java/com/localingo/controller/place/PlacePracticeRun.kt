package com.localingo.controller.place

// PlacePracticeRun.kt
//
// What this file does: it holds the run of the AI module's PHRASE_SET workflow that writes the sets of one visit to a
// place. It starts the run, follows its states (the busy line, the problem of a failed or stopped step, a new set that
// waits for the learner), passes "Try again", "Stop" and "New set" (a rejection of the set) to it, and lets it go when
// the visit is over. It holds no phrase and decides nothing about the visit.
//
// How it fits: PlacePracticePresenter makes one PlacePracticeRun and is told of each new state (to draw) and of each
// new set (to save and show). The run reaches the AI module through the app services (AppServices.ai) and tells the
// running steps (RunningSteps), so Today knows a step of this place runs.

import com.localingo.ai.framework.Focus
import com.localingo.ai.framework.PHRASE_SET
import com.localingo.ai.framework.PhraseSet
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.Run
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepResult
import com.localingo.ai.framework.UserInput
import com.localingo.controller.checkin.Busy
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.ScreenProblem
import com.localingo.controller.core.ScreenProblemKind
import com.localingo.controller.core.screenProblemOf
import java.time.Instant

/**
 * The run of a visit, with the app's [services]. [key] names the run (and is what Today reads as "running"). [changed]
 * is called after every new state of the run (on the main thread), so the presenter draws again. [onSet] is called
 * with each new set the learner has to look at.
 */
internal class PlacePracticeRun(
    private val services: AppServices,
    private val key: String,
    private val changed: () -> Unit,
    private val onSet: (PhraseSet) -> Unit,
) {
    // The run of the visit, or null before the first ask and after it was let go.
    private var run: Run? = null

    // How many runs this object has started; each run is known by its number.
    private var startedRuns = 0

    // The number of the run whose states count, or 0 for none. A state of a run that was let go carries another
    // number and is dropped.
    private var currentRun = 0

    // The latest set given to onSet, so that a state that comes twice shows its set once.
    private var lastSet: PhraseSet? = null

    /** The step that runs now, or null. */
    var busy: Busy? = null
        private set

    /** The problem of the step that failed or was stopped, or null. */
    var problem: ScreenProblem? = null
        private set

    /** True while a step of the run is working. */
    fun running(): Boolean {
        val current = run
        if (current == null) {
            return false
        }
        return current.state is RunState.Working
    }

    /** True when there is a run to ask again or to reject a set of. */
    fun hasRun(): Boolean {
        return run != null
    }

    /** Starts the run for [focus] with the learner's [profile]. A run that was there is let go first. */
    fun start(focus: Focus, profile: Profile) {
        drop()
        startedRuns = startedRuns + 1
        val number = startedRuns
        currentRun = number
        // The module gives the writer a summary of the profile, never the whole of it. The function at the end is
        // called with every new state of the run; it only says which run the state belongs to ("_" stands for the
        // state, which sync reads from the run itself).
        val started = services.ai.start(PHRASE_SET, UserInput.About(focus), profile, key,
            { _ -> onState(number) })
        run = started
        services.track(started)
        sync()
    }

    /** Stops the step that runs. */
    fun stop() {
        val current = run
        if (current != null) {
            current.stop()
        }
        sync()
    }

    /** Runs the step again after a failure or a stop. */
    fun again() {
        val current = run
        if (current != null) {
            current.again()
        }
        sync()
    }

    /**
     * "New set" or "Different ones": the set that was shown is turned down (with the learner's [reason], or null for
     * none), so the next one differs from it.
     */
    fun reject(reason: String?) {
        val current = run
        if (current != null) {
            current.reject(reason)
        }
        sync()
    }

    /** Lets the run go: a step that runs is stopped, and the run's later states are dropped. */
    fun drop() {
        currentRun = 0
        val current = run
        if (current != null) {
            current.stop()
        }
        run = null
        lastSet = null
        services.running.finish(key)
        busy = null
    }

    // A new state of the run with the number [number] reached the app (main thread). Only the current run counts.
    private fun onState(number: Int) {
        if (number != currentRun) {
            return
        }
        sync()
        changed()
    }

    // Reads the state of the run as it is now: the busy line, the problem, and a new set that waits for the learner.
    private fun sync() {
        val current = run
        if (current == null) {
            return
        }
        // The model's call log may have a new try (Developer options show it).
        services.attemptsChanged()
        val state = current.state
        when (state) {
            is RunState.Working -> {
                // The moment the step started is kept while it waits for the free tier; only the countdown changes,
                // each second.
                val busyBefore = busy
                val startedAt: Instant
                if (busyBefore != null) {
                    startedAt = busyBefore.startedAt
                } else {
                    startedAt = services.clock.instant()
                }
                busy = Busy(state.step, startedAt, state.retryInSeconds)
                problem = null
                services.running.start(key)
            }
            is RunState.Failed -> notRunning(screenProblemOf(state.problem))
            is RunState.Stopped -> notRunning(ScreenProblem(ScreenProblemKind.STOPPED))
            is RunState.Waiting -> {
                notRunning(null)
                // A set that is new (the first one, or another one after "New set") is given to the presenter.
                val result = state.result
                if (result is StepResult.Phrases) {
                    val set = result.set
                    if (set !== lastSet) {
                        lastSet = set
                        onSet(set)
                    }
                }
            }
            is RunState.Done -> notRunning(null)
        }
    }

    // The step is not running: no busy line, and [why] is the problem (or null for none).
    private fun notRunning(why: ScreenProblem?) {
        busy = null
        problem = why
        services.running.finish(key)
    }
}
