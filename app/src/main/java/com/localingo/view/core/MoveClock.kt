package com.localingo.view.core

// MoveClock.kt
//
// What this file does: it is a steady clock for one of Gallito's reactions. It follows the phone's clock, but moves on
// by at most a twentieth of a second from one frame to the next, so when the phone is busy for a moment (the first
// drawing of a clip, a slow phone) the reaction goes on a little later where it was, instead of jumping ahead and
// skipping its part (the welcome's peek, the giggle).
//
// How it fits: each reaction move (WingFiveMove, ConfettiMove, NotesMove, WelcomeMove, TapMove, OfferMove) keeps one,
// starts it when it starts, and reads its time at every frame, touch and drawing.

// The longest step the clock takes from one reading to the next, in milliseconds.
private const val LONGEST_STEP_MS: Long = 50L

/** A steady clock, in the phone's uptime milliseconds. */
class MoveClock {

    // The phone's time at the last reading, and the steady time then.
    private var lastReal: Long = 0L
    private var steady: Long = 0L

    /** Starts the clock at [now] (the phone's uptime clock); gives back the steady time, [now]. */
    fun start(now: Long): Long {
        lastReal = now
        steady = now
        return now
    }

    /** The steady time at [now] (the phone's uptime clock): it moves on by at most LONGEST_STEP_MS since the last reading. */
    fun at(now: Long): Long {
        if (now > lastReal) {
            steady = steady + minOf(now - lastReal, LONGEST_STEP_MS)
            lastReal = now
        }
        return steady
    }
}
