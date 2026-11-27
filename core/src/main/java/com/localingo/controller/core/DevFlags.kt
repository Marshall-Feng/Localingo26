package com.localingo.controller.core

// DevFlags.kt
//
// What this file does: it holds what Developer options (debug builds only) ask the Demo and the speech recognizer to
// do: make the next model call fail, make every call slow, or "say" a fixed sentence when the mic button is held.
//
// How it fits: the app services (AppServices) hold the one DevFlags; Developer options set it from the main thread;
// DevWriter (DevWriter.kt) reads it on the AI module's worker thread, and DevSpeechInput (DevSpeechInput.kt) reads it
// on the main thread. Because two threads use it, its fields are "atomic" or "volatile": a change made on one thread
// is seen at once on the other.

import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger

/**
 * What Developer options ask the Demo to do. One object is shared by every step's calls, so "fail the next call" means
 * the next call of any step.
 */
/**
 * How "fail the next call" makes the Demo's next call fail:
 * - UNREACHABLE: the model could not be reached (Developer options, and the debug link's fail=1);
 * - BUSY: the free tier asks for a pause longer than Gallito waits by himself, so the step fails with a busy model and
 *   its "Try again" counts down (fail=busy);
 * - WAIT: the free tier asks for a short pause, which the step waits out by itself before it calls again (fail=wait).
 */
enum class DemoFailure { UNREACHABLE, BUSY, WAIT }

class DevFlags {

    // How the next call fails, while "fail the next call" is set and no call has used it yet (null: it does not).
    private val failNext: AtomicReference<DemoFailure?> = AtomicReference(null)

    // How many calls are waiting now because of slowSeconds.
    private val waitingCalls: AtomicInteger = AtomicInteger(0)

    /** How many seconds each call waits before it answers (0: no wait). */
    @Volatile
    var slowSeconds: Int = 0

    /**
     * The sentence the "say this" option gives when the mic button is held (see DevSpeechInput), or null when the
     * phone's own recognizer is used. Set from the main thread.
     */
    @Volatile
    var sayThis: String? = null

    /** True while "fail the next call" is set and no call has used it yet. */
    val failPending: Boolean
        get() {
            return failNext.get() != null
        }

    /** True while a call is waiting because of slowSeconds. */
    val waiting: Boolean
        get() {
            return waitingCalls.get() > 0
        }

    /** Back to normal: no failure pending, no wait and no sentence to say. */
    fun reset() {
        failNext.set(null)
        slowSeconds = 0
        sayThis = null
    }

    /** The next model call throws one ModelException: the model could not be reached. */
    fun failNextCall() {
        failNext.set(DemoFailure.UNREACHABLE)
    }

    /** The next model call fails as [failure] says (the debug link's fail=1, fail=busy or fail=wait). */
    fun failNextCallWith(failure: DemoFailure) {
        failNext.set(failure)
    }

    // Reads how the next call fails and clears it in one step ("get and set"), so two calls never both fail. Null: the
    // call does not fail.
    internal fun takeFailure(): DemoFailure? {
        return failNext.getAndSet(null)
    }

    // A call starts its wait.
    internal fun waitStarted() {
        waitingCalls.incrementAndGet()
    }

    // A call ends its wait.
    internal fun waitEnded() {
        waitingCalls.decrementAndGet()
    }
}
