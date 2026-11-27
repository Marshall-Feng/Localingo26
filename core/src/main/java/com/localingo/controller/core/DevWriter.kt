package com.localingo.controller.core

// DevWriter.kt
//
// What this file does: it wraps the Demo's writer for Developer options. With it a developer can make the next model
// call fail, or make every call slow, to see the "busy" screen, the Stop button and the problem screens on a phone
// without a real model.
//
// How it fits: the view's App gives the AI module a function (its wrapDemo hook) that wraps the Demo in a DevWriter
// with the app's DevFlags. It wraps the Demo only: a real model is never slowed or failed on purpose, and a release
// build has no Demo at all. write runs on the AI module's worker thread; stop comes from the main thread.

import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.RateLimitException
import com.localingo.ai.framework.StoppedException
import com.localingo.ai.llm.Writer

// The pause a simulated busy free tier asks for: longer than a step waits by itself (60 seconds), so the step fails.
private const val DEMO_BUSY_SECONDS: Int = 90

// The pause a simulated short rate limit asks for: the step counts it down and calls again.
private const val DEMO_WAIT_SECONDS: Int = 15

/**
 * Wraps [inner] (the Demo's writer). A call first fails if [flags] say so, then waits DevFlags.slowSeconds, then asks
 * [inner]. stop ends the wait at once: the call then throws StoppedException, as a real writer does when stopped.
 */
class DevWriter(private val inner: Writer, private val flags: DevFlags) : Writer {

    // Set by stop (another thread) and cleared when a call starts, as the real writers do, so a stop that arrives when
    // nothing runs does nothing. "Volatile": a change on one thread is seen at once on the other.
    @Volatile
    private var cancelled: Boolean = false

    override fun write(system: String, user: String, temperature: Double): String {
        cancelled = false
        // The kind UNREACHABLE is what a server that is off gives; a rate limit is what a busy free tier gives, with the
        // pause it asks for.
        val failure = flags.takeFailure()
        if (failure == DemoFailure.UNREACHABLE) {
            throw ModelException(
                "simulated failure: Developer options set \"fail the next call\"",
                null,
                ProblemKind.UNREACHABLE,
            )
        }
        if (failure == DemoFailure.BUSY) {
            throw RateLimitException("simulated rate limit: the debug link set fail=busy", DEMO_BUSY_SECONDS)
        }
        if (failure == DemoFailure.WAIT) {
            throw RateLimitException("simulated rate limit: the debug link set fail=wait", DEMO_WAIT_SECONDS)
        }
        waitFor(flags.slowSeconds)
        return inner.write(system, user, temperature)
    }

    // Waits [seconds] in slices of 50 milliseconds, so a stop is noticed within a slice. Throws StoppedException when
    // the learner stopped.
    private fun waitFor(seconds: Int) {
        if (seconds <= 0) {
            return
        }
        flags.waitStarted()
        try {
            // System.nanoTime counts nanoseconds (a billion in a second) from an arbitrary start. Two values are
            // compared by their difference ("end - now > 0"), which stays right even when the count wraps around.
            val end = System.nanoTime() + seconds * 1_000_000_000L
            while (end - System.nanoTime() > 0) {
                if (cancelled) {
                    throw StoppedException()
                }
                Thread.sleep(50)
            }
            // A stop that came in the last slice still counts.
            if (cancelled) {
                throw StoppedException()
            }
        } finally {
            // Counted down however the wait ended.
            flags.waitEnded()
        }
    }

    override fun stop() {
        cancelled = true
        inner.stop()
    }
}
