package com.localingo.controller.quick

// TerminatePresenter.kt
//
// What this file does: it decides what the terminate key at the top left of a task's screen does. It ends the whole task and returns to the tab
// the task was started from (the bottom of the back stack). When something would be lost it asks first; the learner
// says yes or stays.
//
// How it fits: there is one for the life of the app's process (AppServices.terminate). The window's TerminateView draws
// its question and calls its actions; the screen host shows the key where terminateKeyShownOn says. Ending the task
// drops the presenters of the task's screens (AppServices.forgetPresenter), so what lived only in their memory goes,
// while the saved data stays (an open check-in still waits on Today as "Continue").

import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.controller.core.UnsavedProgress

/** The terminate question: [asking] while the learner is asked whether to return to the main screen. */
data class TerminateState(val asking: Boolean = false)

/** What the learner can do with the terminate key and its question. */
interface TerminateActions {

    /** A tap on the terminate key: ends the task at once when nothing would be lost, else asks first. */
    fun keyTapped()

    /** The learner said yes: the task ends and its tab is shown. */
    fun confirm()

    /** The learner stays on the task. */
    fun cancel()
}

/**
 * True when the screen of [route] is a screen of a task, which shows the terminate key at its top left: the check-in,
 * the new phrases, the practice, a place's phrases, and a review round.
 */
fun terminateKeyShownOn(route: Route): Boolean {
    return when (route) {
        is Route.CheckIn, is Route.NewPhrases, is Route.Practice, is Route.PlacePractice -> true
        Route.ReviewRound -> true
        else -> false
    }
}

/** The presenter of the terminate key and its question, for the app's [services]. */
class TerminatePresenter(private val services: AppServices) :
    Presenter<TerminateState>(TerminateState()), TerminateActions {

    override fun keyTapped() {
        if (!terminateKeyShownOn(services.navigator.current)) {
            return
        }
        if (somethingWouldBeLost()) {
            state = TerminateState(asking = true)
            return
        }
        endTask()
    }

    override fun confirm() {
        state = TerminateState(asking = false)
        endTask()
    }

    override fun cancel() {
        state = TerminateState(asking = false)
    }

    /**
     * A finished task's "Back to Today" (a done page): nothing is lost, so the task ends without a question and its tab
     * is shown.
     */
    fun finishTask() {
        state = TerminateState(asking = false)
        endTask()
    }

    // True when a presenter of a screen above the tab (the task's screens) says ending now would lose something.
    private fun somethingWouldBeLost(): Boolean {
        val stack = services.navigator.stack
        for (index in 1 until stack.size) {
            val presenter = services.presenterIfMade(stack[index])
            if (presenter is UnsavedProgress && presenter.hasUnsavedProgress()) {
                return true
            }
        }
        return false
    }

    // Ends the task: the tab at the bottom of the stack is shown alone, and the presenters of the screens that were
    // above it are dropped, so what lived only in their memory goes (the saved data stays).
    private fun endTask() {
        val stack = services.navigator.stack
        if (stack.size < 2) {
            return
        }
        services.navigator.resetTo(stack[0])
        for (index in 1 until stack.size) {
            services.forgetPresenter(stack[index])
        }
    }
}
