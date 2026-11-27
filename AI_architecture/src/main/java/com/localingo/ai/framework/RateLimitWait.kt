package com.localingo.ai.framework

// RateLimitWait.kt
//
// What this file does: it decides what a step does when the free tier says "too many requests". When the wait the
// provider asks for is short, the step waits it out by itself, shows the countdown in the run's state, and makes the
// refused call once more. A longer wait, a second rate limit
// and every other kind of problem are shown to the learner as they are.
//
// How it fits: the run (Run.kt) makes one RateLimitWait for each step it runs and hands its waitOut function to the
// step's PreparedWriter; askWriter (AskWriter.kt) calls it when a call meets a rate limit. The class knows nothing of the
// run: it is given a way to tell the app (announce) and a way to wait (pause).

/** The longest wait after a rate limit that a step waits out by itself; a longer one is shown as a failure. */
const val MAX_RATE_LIMIT_WAIT_SECONDS: Int = 60

/** The wait when the provider says "too many requests" without saying how long. */
const val DEFAULT_RATE_LIMIT_WAIT_SECONDS: Int = 30

/**
 * The wait of ONE step after a rate limit. A step asks the writer up to three times (a reply that cannot be used is
 * asked for again), and the rate limit can come at any of those calls, so the wait is made at the call that was
 * refused: the step goes on from that call and never starts over. A step waits once only.
 * - [announce] tells the app how many seconds are left (null: the call is being made again). It gives back false when
 *   the run has moved on (the learner stopped it).
 * - [pause] waits the given number of seconds.
 */
internal class RateLimitWait(private val announce: (Int?) -> Boolean, private val pause: (Int) -> Unit) {

    // True once this step has waited; it never waits a second time.
    private var waited: Boolean = false

    /**
     * Called with the rate limit [rateLimit] of a call. Gives back true after waiting it out: the caller then makes the
     * call again. Gives back false, without waiting, when this step has waited already or the provider asks for more
     * than MAX_RATE_LIMIT_WAIT_SECONDS: the caller then passes the rate limit on. The wait is the provider's
     * Retry-After, else DEFAULT_RATE_LIMIT_WAIT_SECONDS, and at least one second. Throws StoppedException when
     * announce says the run has moved on; no second call is made then.
     */
    fun waitOut(rateLimit: RateLimitException): Boolean {
        var seconds = DEFAULT_RATE_LIMIT_WAIT_SECONDS
        if (rateLimit.retryAfterSeconds != null) {
            seconds = rateLimit.retryAfterSeconds
        }
        if (seconds < 1) {
            seconds = 1
        }
        if (waited || seconds > MAX_RATE_LIMIT_WAIT_SECONDS) {
            return false
        }
        waited = true
        // Count down one second at a time, telling the app each time how many are left.
        var left = seconds
        while (left >= 1) {
            if (!announce(left)) {
                throw StoppedException()
            }
            pause(1)
            left = left - 1
        }
        // Tell the app the call is made again now.
        if (!announce(null)) {
            throw StoppedException()
        }
        return true
    }
}
