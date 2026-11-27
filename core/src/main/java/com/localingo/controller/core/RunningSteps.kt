package com.localingo.controller.core

// RunningSteps.kt
//
// What this file does: it knows which model steps run right now, each named by a key (a check-in's id, a place's
// key), which step it is, and how many seconds are left while it waits out a short rate limit of the free tier.
//
// How it fits: a presenter that starts a step (the check-in, a phrase set for a place) tells it here when the step
// starts, at every new second of a rate-limit wait, and when the step ends. A screen that only shows the fact (Today:
// "Gallito is working on it"; the card of an open check-in) asks it and listens. The app services (AppServices) hold
// the one RunningSteps and forget everything when the data is replaced. Used from the main thread only. Nothing is
// saved: after a restart no step runs (and the check-in that held one is gone, UnfinishedCheckIns.kt).

import com.localingo.ai.framework.StepId

/** The steps that run now, by key. */
class RunningSteps {

    // Where each running step is, by key, in the order they started.
    private val runs: LinkedHashMap<String, OpenRun> = LinkedHashMap()

    // The functions to call after a change.
    private val listeners: MutableList<() -> Unit> = ArrayList()

    /** True while the step named [key] runs. */
    fun isRunning(key: String): Boolean {
        return runs.containsKey(key)
    }

    /** Where the run named [key] is while it runs (always WORKING), or null when it does not run. */
    fun whereIs(key: String): OpenRun? {
        return runs[key]
    }

    /** True while any step runs. */
    val any: Boolean
        get() {
            return runs.isNotEmpty()
        }

    /**
     * The step named [key] starts, or goes on: [step] is the step it is, [retryIn] the seconds left while it waits for
     * the free tier (null while it does not wait). The listeners are called when this is a change.
     */
    fun start(key: String, step: StepId? = null, retryIn: Int? = null) {
        val now = OpenRun(RunPlace.WORKING, step, retryIn)
        // "put" gives back what the key held before; OpenRun is a data class, so equal values mean nothing changed.
        val before = runs.put(key, now)
        if (before != now) {
            changed()
        }
    }

    /**
     * The step named [key] ended, whatever the outcome (done, failed, stopped). The listeners are called when this is a
     * change.
     */
    fun finish(key: String) {
        val before = runs.remove(key)
        if (before != null) {
            changed()
        }
    }

    /** Forgets every step (the data was replaced). The listeners are called when this is a change. */
    fun clear() {
        if (runs.isNotEmpty()) {
            runs.clear()
            changed()
        }
    }

    /** Calls [listener] after every change, until removeListener. */
    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    /** Stops calling [listener]. */
    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    // Calls every listener. A copy of the list is walked, so a listener may remove itself while it runs.
    private fun changed() {
        val copy: List<() -> Unit> = ArrayList(listeners)
        for (listener in copy) {
            listener()
        }
    }
}
