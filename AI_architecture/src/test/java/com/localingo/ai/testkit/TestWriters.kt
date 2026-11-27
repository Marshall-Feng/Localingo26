package com.localingo.ai.testkit

// TestWriters.kt
//
// What this file does: it holds writers that wrap the Demo's writer to make a hard moment happen on purpose: a call that
// waits until the test lets it go (so the learner can press Stop), a free tier that says "too many requests", and a
// reply that comes back changed (broken, or with faults the code must put right).
//
// How it fits: a test gives one of these to TestModules.demo(wrapDemo = ...), the same hook the debug build uses to make
// the Demo slow or fail (Developer options). They obey the rules of every Writer (Writer.kt): write answers or throws
// ModelException, and stop ends a call in progress so that write throws StoppedException.

import com.localingo.ai.framework.RateLimitException
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.StoppedException
import com.localingo.ai.llm.DemoWriter
import com.localingo.ai.llm.Writer
import java.util.concurrent.atomic.AtomicInteger

/**
 * A writer whose calls wait while [holding] is true, until the test calls release() or the run calls stop(). Use it to
 * press Stop while a step is working.
 */
class HoldingWriter(private val inner: Writer) : Writer {
    // "Volatile": the test's thread and the worker thread both read and write these, and each sees a change at once.
    @Volatile
    private var holding: Boolean = true

    @Volatile
    private var stopped: Boolean = false

    /** How many calls were made. */
    val calls: AtomicInteger = AtomicInteger(0)

    override fun write(system: String, user: String, temperature: Double): String {
        calls.incrementAndGet()
        stopped = false
        // Wait, a few milliseconds at a time, until the test lets the call go or the run stops it.
        while (holding && !stopped) {
            Thread.sleep(5)
        }
        if (stopped) {
            throw StoppedException()
        }
        return inner.write(system, user, temperature)
    }

    override fun stop() {
        stopped = true
    }

    /** Lets every call go on, now and later. */
    fun release() {
        holding = false
    }
}

/**
 * A writer that answers the first [times] calls of [step] with "too many requests", asking to wait [retryAfterSeconds]
 * (null: the provider does not say how long). Later calls go to the Demo.
 */
class RateLimitedWriter(
    private val inner: Writer,
    private val step: StepId,
    private val retryAfterSeconds: Int?,
    private val times: Int,
) : Writer {
    private val refused = AtomicInteger(0)

    override fun write(system: String, user: String, temperature: Double): String {
        if (DemoWriter.stepOf(user) == step && refused.get() < times) {
            refused.incrementAndGet()
            throw RateLimitException("429 too many requests", retryAfterSeconds)
        }
        return inner.write(system, user, temperature)
    }
}

/**
 * A writer that changes the Demo's reply to the calls of [step]: [change] gets the scripted reply and the number of the
 * call to that step (counted from 1), and gives back the reply the run receives. Calls to other steps are not changed.
 */
class ReplyChanger(
    private val inner: Writer,
    private val step: StepId,
    private val change: (String, Int) -> String,
) : Writer {
    private val stepCalls = AtomicInteger(0)

    override fun write(system: String, user: String, temperature: Double): String {
        val reply = inner.write(system, user, temperature)
        if (DemoWriter.stepOf(user) != step) {
            return reply
        }
        val number = stepCalls.incrementAndGet()
        return change(reply, number)
    }
}
