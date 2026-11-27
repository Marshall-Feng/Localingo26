package com.localingo.view.ui

// Motion.kt
//
// What this file does: it holds the motion of the app, in one place and with Material 3's names (m3.material.io, read
//): the easing curves, the durations and the three movements the app has. Nothing else moves.
// - A tab change is a fade through: the old screen fades out in 90 ms, the new one fades in over 210 ms and grows from
// 92 to 100 percent.
// - A pushed screen comes in with a shared axis on X (a 30 dp slide and a fade, 300 ms, emphasized decelerate), and a
// screen that is left with the back arrow goes out the same way in 200 ms (emphasized accelerate).
// - A chat bubble that appears fades in and rises 8 dp (200 ms, standard).
// All of it uses the framework's ViewPropertyAnimator (view.animate), which follows the phone's "Remove animations"
// setting by itself: with it on, every animation ends at once.
//
// How it fits: the screen host uses the tab and screen movements; the chat screens use bubbleIn.

import android.view.View
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator

/** The app's motion. An "object" has one instance; a caller writes Motion.bubbleIn(view). */
object Motion {

    // Durations, in milliseconds.
    const val FADE_THROUGH_OUT_MS: Long = 90L
    const val FADE_THROUGH_IN_MS: Long = 210L
    const val SHARED_AXIS_IN_MS: Long = 300L
    const val SHARED_AXIS_OUT_MS: Long = 200L
    const val BUBBLE_MS: Long = 200L

    // The distances: the slide of a shared axis and the rise of a bubble, in dp; the size the new screen of a fade
    // through starts from.
    const val SHARED_AXIS_DP: Float = 30f
    const val BUBBLE_RISE_DP: Float = 8f
    const val FADE_THROUGH_START_SCALE: Float = 0.92f

    // The easing curves: Material's emphasized decelerate (things that come in), emphasized accelerate (things that go
    // out) and standard. The four numbers are the two control points of a cubic curve from (0, 0) to (1, 1).
    val EMPHASIZED_DECELERATE: Interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f)
    val EMPHASIZED_ACCELERATE: Interpolator = PathInterpolator(0.3f, 0.0f, 0.8f, 0.15f)
    val STANDARD: Interpolator = PathInterpolator(0.2f, 0.0f, 0.0f, 1.0f)

    /** The new screen [view] of a tab change: it waits while the old one fades out, then fades in and grows. */
    fun fadeThroughIn(view: View) {
        view.alpha = 0f
        view.scaleX = FADE_THROUGH_START_SCALE
        view.scaleY = FADE_THROUGH_START_SCALE
        // "animate" gives the view's animator; each call sets one part of the movement, and start runs it.
        val animator = view.animate()
        animator.alpha(1f)
        animator.scaleX(1f)
        animator.scaleY(1f)
        animator.setStartDelay(FADE_THROUGH_OUT_MS)
        animator.setDuration(FADE_THROUGH_IN_MS)
        animator.setInterpolator(EMPHASIZED_DECELERATE)
        animator.start()
    }

    /** The old screen [view] of a tab change: it fades out, then [onEnd] runs (the host removes it). */
    fun fadeThroughOut(view: View, onEnd: () -> Unit) {
        val animator = view.animate()
        animator.alpha(0f)
        animator.setDuration(FADE_THROUGH_OUT_MS)
        animator.setInterpolator(STANDARD)
        animator.withEndAction(onEnd)
        animator.start()
    }

    /**
     * A pushed screen [view] comes in: it starts SHARED_AXIS_DP to the end side (the right in a language written from
     * left to right), invisible, and slides and fades in.
     */
    fun sharedAxisIn(view: View) {
        view.alpha = 0f
        view.translationX = endSide(view) * SHARED_AXIS_DP * view.resources.displayMetrics.density
        val animator = view.animate()
        animator.alpha(1f)
        animator.translationX(0f)
        animator.setDuration(SHARED_AXIS_IN_MS)
        animator.setInterpolator(EMPHASIZED_DECELERATE)
        animator.start()
    }

    /**
     * A screen [view] is left (back): it slides SHARED_AXIS_DP to the end side and fades out, then [onEnd] runs (the
     * host removes it).
     */
    fun sharedAxisOut(view: View, onEnd: () -> Unit) {
        val animator = view.animate()
        animator.alpha(0f)
        animator.translationX(endSide(view) * SHARED_AXIS_DP * view.resources.displayMetrics.density)
        animator.setDuration(SHARED_AXIS_OUT_MS)
        animator.setInterpolator(EMPHASIZED_ACCELERATE)
        animator.withEndAction(onEnd)
        animator.start()
    }

    /** A chat bubble [view] (or a card of the chat) that appears: it fades in and rises BUBBLE_RISE_DP. */
    fun bubbleIn(view: View) {
        view.alpha = 0f
        view.translationY = BUBBLE_RISE_DP * view.resources.displayMetrics.density
        val animator = view.animate()
        animator.alpha(1f)
        animator.translationY(0f)
        animator.setDuration(BUBBLE_MS)
        animator.setInterpolator(STANDARD)
        animator.start()
    }

    // The end side of [view] as a sign: 1 (the right) in a language written from left to right, -1 in one written from
    // right to left.
    private fun endSide(view: View): Float {
        if (view.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
            return -1f
        }
        return 1f
    }
}
