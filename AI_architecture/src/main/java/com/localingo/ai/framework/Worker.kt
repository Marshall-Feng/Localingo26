package com.localingo.ai.framework

// Worker.kt
//
// What this file does: it runs the module's model calls on one background thread, one call at a time, in the order
// they were given.
//
// How it fits: the facade (AiReadWrite) makes one Worker, and every run gives its model calls to it. A screen never
// handles a thread: it calls an event of the run (confirm, reject, ...) and gets the next state through the `deliver`
// function the app gave. Because one worker serves every run, two runs never call models at the same time (a phone has
// one model, and a free provider has one limit).

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory

/** One background thread that runs jobs one at a time, in the order they were given. Close it to stop the thread. */
class Worker : AutoCloseable {

    // Makes the one thread of the worker. The thread is a "daemon", so it never keeps the program alive by itself, and
    // it has a name, so a list of the program's threads says what it is for.
    private val threadFactory: ThreadFactory = object : ThreadFactory {
        override fun newThread(job: Runnable): Thread {
            val thread = Thread(job, "ai-architecture")
            thread.isDaemon = true
            return thread
        }
    }

    // Java's ready-made queue of jobs with one thread. A job given to it waits until the jobs before it have finished.
    private val executor: ExecutorService = Executors.newSingleThreadExecutor(threadFactory)

    /** Runs [job] on the worker's thread, after the jobs that were given before it. */
    fun submit(job: Runnable) {
        executor.execute(job)
    }

    /** Stops the thread. A job that has not started yet is dropped. */
    override fun close() {
        executor.shutdownNow()
    }
}
