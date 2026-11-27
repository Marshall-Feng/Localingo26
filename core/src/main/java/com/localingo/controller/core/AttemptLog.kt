package com.localingo.controller.core

// AttemptLog.kt
//
// What this file does: it remembers the last runs of a debug build, so Developer options can list their model
// attempts (call records) and repairs. It keeps them in memory only: the attempts hold the prompts, which hold the
// learner's profile, so they are never written to a file.
//
// How it fits: the app services (AppServices) hold one AttemptLog; a presenter hands it every run it starts
// (AppServices.track); Developer options read calls and repairs. A run keeps its own records, so this only remembers
// the runs. The presenters use it on the main thread and the AI module's worker thread fills the records, so every
// function is "synchronized": only one thread at a time is inside any of them.

import com.localingo.ai.framework.CallRecord
import com.localingo.ai.framework.Repair
import com.localingo.ai.framework.Run

// How many model attempts and repairs Developer options can look at (the last 50 of each).
private const val LOG_SIZE: Int = 50

// How many runs are kept to take them from.
private const val RUNS_KEPT: Int = 10

/** The last runs, whose model attempts and repairs Developer options list. */
class AttemptLog {

    // The runs, the oldest first.
    private val runs: ArrayDeque<Run> = ArrayDeque()

    /** Remembers [run] (once); the oldest run beyond the last ten is forgotten. */
    @Synchronized
    fun add(run: Run) {
        // "===" asks whether it is the same run object, not an equal one.
        for (kept in runs) {
            if (kept === run) {
                return
            }
        }
        runs.addLast(run)
        if (runs.size > RUNS_KEPT) {
            runs.removeFirst()
        }
    }

    /** A copy of the last attempts of the kept runs, the oldest first. */
    @Synchronized
    fun calls(): List<CallRecord> {
        val all = ArrayList<CallRecord>()
        for (run in runs) {
            all.addAll(run.records())
        }
        return lastOf(all)
    }

    /** A copy of the last repairs of the kept runs, the oldest first. */
    @Synchronized
    fun repairs(): List<Repair> {
        val all = ArrayList<Repair>()
        for (run in runs) {
            all.addAll(run.repairs())
        }
        return lastOf(all)
    }

    /** Forgets every run. */
    @Synchronized
    fun clear() {
        runs.clear()
    }

    // A new list with the last LOG_SIZE items of [all] (all of them when there are fewer), in their order.
    private fun <T> lastOf(all: List<T>): List<T> {
        var start = all.size - LOG_SIZE
        if (start < 0) {
            start = 0
        }
        return ArrayList(all.subList(start, all.size))
    }
}
