package com.localingo.view.core

// HintTouches.kt
//
// What this file does: it sorts the learner's touches for Gallito's hints. A touch on something that does something (a
// key, a chip, a row, a text box, a page that scrolls, Gallito himself) is progress: the hint's clock starts again. A
// touch on something that does nothing (a card, a line of text, the scene) is a dead tap: it does not start the clock
// again, and the hints are told of it, so a second one soon after brings the hint at once. It never keeps a touch: every touch still reaches the app.
//
// The layer that feeds it lies over the whole window and keeps no touch, so it sees only where each touch starts (the
// finger going down): the rest of the touch goes to the view that takes it. That is why a touch is sorted the moment
// it starts.
//
// How it fits: GallitoLayer owns one and gives it every touch of the window (dispatchTouchEvent); GallitoHint reads
// lastProgress and listens for dead taps (listen, stopListening) while its step waits; a hint whose key is not on the
// screen ignores them.

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText

/** The touches of the window that [layer] covers, sorted for the hints. */
class HintTouches(private val layer: View) {

    /** When the learner last made progress (uptime milliseconds, as a touch event says). */
    var lastProgress: Long = 0L
        private set

    // The hints that listen for touches on something that does nothing.
    private val deadTapListeners: ArrayList<() -> Unit> = ArrayList()

    // A place for a view's position on the screen, used again for every view looked at.
    private val location: IntArray = IntArray(2)

    /** [listener] is called on every touch on something that does nothing (once, however often it is added). */
    fun listen(listener: () -> Unit) {
        if (listener !in deadTapListeners) {
            deadTapListeners.add(listener)
        }
    }

    /** [listener] is no longer called. */
    fun stopListening(listener: () -> Unit) {
        deadTapListeners.remove(listener)
    }

    /**
     * Sees one touch [event] of the window; only where a touch starts counts. [onGallito] is true when the touch lands
     * on Gallito and he takes it (his reactions): that is never a dead tap.
     */
    fun see(event: MotionEvent, onGallito: Boolean) {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) {
            return
        }
        val useful = onGallito || usefulAt(event.rawX.toInt(), event.rawY.toInt())
        if (useful) {
            lastProgress = event.eventTime
            return
        }
        // A copy, since a listener may stop listening while it is told.
        for (listener in ArrayList(deadTapListeners)) {
            listener()
        }
    }

    // True when something at the screen point ([x], [y]) does something when touched: a view (not the layer itself)
    // that is shown, enabled and clickable, long-clickable, a text box, or a page that can scroll.
    private fun usefulAt(x: Int, y: Int): Boolean {
        return usefulIn(layer.rootView, x, y)
    }

    // The same test for [view] and, front first, the views inside it.
    private fun usefulIn(view: View, x: Int, y: Int): Boolean {
        if (view === layer || view.visibility != View.VISIBLE) {
            return false
        }
        view.getLocationOnScreen(location)
        val inside = x >= location[0] && x < location[0] + view.width && y >= location[1] &&
            y < location[1] + view.height
        if (!inside) {
            return false
        }
        if (view.isEnabled && (view.isClickable || view.isLongClickable || view is EditText)) {
            return true
        }
        // A page that can scroll takes a drag: a touch there may be the learner reading on.
        if (view.canScrollVertically(1) || view.canScrollVertically(-1)) {
            return true
        }
        if (view is ViewGroup) {
            // The last child is drawn on top, so it is looked at first.
            for (index in view.childCount - 1 downTo 0) {
                if (usefulIn(view.getChildAt(index), x, y)) {
                    return true
                }
            }
        }
        return false
    }
}
