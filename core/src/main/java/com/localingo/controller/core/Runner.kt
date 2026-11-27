package com.localingo.controller.core

// Runner.kt
//
// What this file does: it says where slow work runs. The main thread owns every presenter and the data in memory,
// and it must never wait. So a model call (seconds to minutes) runs on one "model" thread, a file write runs in order
// on one "io" thread, and the result of a model call comes back to the main thread.
//
// How it fits: the three threads are three Executors given to the Runner. On the phone (the view's App) they are two
// single-thread executors and the main-thread executor of Android; in a test they can be one that runs everything at
// once (Runner.direct), or one that holds each job until the test lets it run (to see the "busy" state and press Stop).
// Presenters call onModel, onMain and onIo; the saved data (AppStore) writes its files through onIo.

import java.util.concurrent.Executor

/**
 * What a job gave: a value ([Ok]), or the exception it threw ([Failed]). Only an Exception is caught; an Error (such as
 * running out of memory) is a bug and is never turned into an Outcome. "out T" lets an Outcome of a more exact type be
 * used where an Outcome of a wider type is expected.
 */
sealed class Outcome<out T> {
    /** The job finished and gave [value]. */
    data class Ok<out T>(val value: T) : Outcome<T>()

    /** The job threw [error]. "Nothing" means a Failed outcome fits an Outcome of any type. */
    data class Failed(val error: Exception) : Outcome<Nothing>()
}

/**
 * Runs jobs on the model thread and the io thread and brings results back to the main thread.
 * - [model] runs one model call at a time;
 * - [io] runs file writes in the order they were asked for;
 * - [main] runs what must touch a presenter;
 * - [ioFailed] is told, on the io thread, when a file write throws. The default throws it again, so that a test sees
 *   the failure; the app passes a function that keeps it for the developer (never the learner's text).
 */
class Runner(
    private val model: Executor,
    private val io: Executor,
    private val main: Executor,
    private val ioFailed: (Exception) -> Unit = { error -> throw error },
) {
    /**
     * Runs [job] on the model thread. When it is done, [done] is called on the main thread with its Outcome: Ok with
     * the value, or Failed with the exception the job threw.
     */
    fun <T> onModel(job: () -> T, done: (Outcome<T>) -> Unit) {
        model.execute {
            // On the model thread: run the job and keep what it gave. Only an Exception is caught.
            var outcome: Outcome<T>
            try {
                outcome = Outcome.Ok(job())
            } catch (error: Exception) {
                outcome = Outcome.Failed(error)
            }
            // Back on the main thread: hand the outcome to [done]. A local value is captured, so the main thread
            // reads exactly what the model thread wrote.
            val finished: Outcome<T> = outcome
            main.execute {
                done(finished)
            }
        }
    }

    /**
     * Runs [job] on the main thread. For a callback that arrives on another thread (the model's call log) and must
     * touch a presenter.
     */
    fun onMain(job: () -> Unit) {
        main.execute(job)
    }

    /** Runs [job] on the io thread, after every job given to onIo before it. Nothing comes back. */
    fun onIo(job: () -> Unit) {
        io.execute {
            try {
                job()
            } catch (error: Exception) {
                ioFailed(error)
            }
        }
    }

    // A "companion object" holds functions of the class itself; a caller writes Runner.direct().
    companion object {
        /** A runner that does everything at once on the calling thread, in the order it is asked. For tests. */
        fun direct(): Runner {
            // One executor that runs the job it is given right away, used for all three threads.
            val atOnce: Executor = Executor { job -> job.run() }
            return Runner(atOnce, atOnce, atOnce)
        }
    }
}
