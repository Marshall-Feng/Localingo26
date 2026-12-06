package com.localingo.gallito.player

// MoveClock.kt
//
// What this file does: it is a steady clock for one of Gallito's moves. It follows the phone's clock, but moves on by
// at most a twentieth of a second from one frame to the next, so when the phone is busy for a moment (the first drawing
// of a clip, a slow phone) the move goes on a little later where it was, instead of jumping ahead and skipping a part.
//
// How it fits: PeekMove keeps one, starts it when the hint starts, and reads its time at every frame. It is the app's
// old MoveClock.kt, unchanged.

// The longest step the clock takes from one reading to the next, in milliseconds.
private const val LONGEST_STEP_MS: Long = 50L

/** A steady clock, in the phone's uptime milliseconds. */
internal class MoveClock {

    // The phone's time at the last reading, and the steady time then.
    private var lastReal: Long = 0L
    private var steady: Long = 0L

    /** Starts the clock at [now] (the phone's uptime clock); gives back the steady time, [now]. */
    fun start(now: Long): Long {
        lastReal = now
        steady = now
        return now
    }

    /**
     * The steady time at [now] (the phone's uptime clock): it moves on by at most LONGEST_STEP_MS since the last
     * reading.
     */
    fun at(now: Long): Long {
        if (now > lastReal) {
            steady = steady + minOf(now - lastReal, LONGEST_STEP_MS)
            lastReal = now
        }
        return steady
    }
}
