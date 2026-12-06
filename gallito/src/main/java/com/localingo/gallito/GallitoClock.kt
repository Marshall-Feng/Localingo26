package com.localingo.gallito

// GallitoClock.kt
//
// What this file does: it is the clock that moves Gallito on. While the phone's animations are on, it ticks at every
// frame the screen draws (Compose's frame clock), so he moves smoothly and only while his page is shown. With the
// phone's animations removed ("Remove animations" in the phone's settings) he does not move: the clock then ticks only
// twice a second, so he is drawn again when that setting changes or his page moves, always in a still pose.
//
// How it fits: Gallito and GallitoPage (Gallito.kt) read the clock's value while they draw him, so Compose draws him
// again at every tick; his life (GallitoActor) reads the phone's uptime clock itself.

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.delay

// How often the clock ticks while the animations are removed, in milliseconds.
private const val STILL_TICK_MS: Long = 500L

/**
 * Takes nothing; gives back a clock whose value is the phone's uptime (milliseconds) at its last tick. It ticks at
 * every frame while the animations are on, twice a second while they are removed, and stops with the composable.
 */
@Composable
internal fun rememberGallitoClock(): LongState {
    val clock: MutableLongState = remember { mutableLongStateOf(0L) }
    // The ticking runs as long as the composable that asked for the clock is shown.
    LaunchedEffect(clock) {
        while (true) {
            if (animationsOn()) {
                // Waits for the next frame of the screen, then ticks (the frame's own time is not needed: "_").
                withFrameMillis({ _ -> tickTo(clock) })
            } else {
                tickTo(clock)
                delay(STILL_TICK_MS)
            }
        }
    }
    return clock
}

/** Takes nothing; gives back true when the phone's animations are on (false with "Remove animations"). */
internal fun animationsOn(): Boolean {
    return ValueAnimator.areAnimatorsEnabled()
}

// Sets the clock [clock] to the phone's uptime now.
private fun tickTo(clock: MutableLongState) {
    clock.longValue = SystemClock.uptimeMillis()
}
