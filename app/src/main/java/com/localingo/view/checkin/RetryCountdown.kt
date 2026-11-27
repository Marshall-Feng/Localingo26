package com.localingo.view.checkin

// RetryCountdown.kt
//
// What this file does: it counts down on the problem page's "Try again" while the free tier asks for a long pause (a
// rate limit of more than 60 seconds, which the AI module does not wait out): the button is off and says "Try again
// in 1:12", once a second, and turns on with "Try again" at the end. It counts down to the moment the check-in gives
// (InputBar.Problem.pauseEndsAt, counted from when the failure was first seen), so a page opened again goes on with the
// same count instead of starting over. Purely visual: it decides nothing.
//
// How it fits: MessagePage makes one for its main button and starts it for a BUSY problem with a known pause.

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Button
import com.localingo.R
import java.time.Instant

/** The countdown on [button], with the words of [context]. */
class RetryCountdown(private val context: Context, private val button: Button) {

    // When the pause ends (null: nothing to count down).
    private var endsAt: Instant? = null

    // The ticker runs on the main thread once a second.
    private val handler: Handler = Handler(Looper.getMainLooper())
    private val ticker: Runnable = Runnable { tick() }

    /** Counts down to [pauseEndsAt], the moment the pause the free tier asked for is over. */
    fun start(pauseEndsAt: Instant) {
        handler.removeCallbacks(ticker)
        endsAt = pauseEndsAt
        tick()
    }

    /** Stops counting (the page is redrawn or hidden). */
    fun stop() {
        handler.removeCallbacks(ticker)
    }

    // Shows the seconds left on the button, and turns it on when none are left. A part of a second left counts as a
    // whole one, so the button never reads "in 0:00" while it is still off.
    private fun tick() {
        val end = endsAt
        if (end == null) {
            return
        }
        val millisLeft = end.toEpochMilli() - System.currentTimeMillis()
        val left = ((millisLeft + 999) / 1000).toInt()
        button.isEnabled = left <= 0
        if (left <= 0) {
            button.text = context.getString(R.string.checkin_try_again)
        } else {
            // Minutes and seconds: 72 seconds read "1:12".
            button.text = context.getString(R.string.checkin_try_again_in, left / 60, left % 60)
            handler.postDelayed(ticker, 1000)
        }
    }
}
