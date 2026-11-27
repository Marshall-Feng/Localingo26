package com.localingo.view.core

// PartNudge.kt
//
// What this file does: it moves a part of the screen a little in its own place while Gallito plays with it (he lifts
// the main key toward the learner during a hint, he tugs a card's corner), and puts it back. The move goes through the
// view's animation matrix, which adds to the view's transform without touching its translation, so a key's own press
// (key_press.xml) and the stage's card moves keep working, and the view keeps its place and its listeners
// (docs/DESIGN.md, "How a part can move and change"). Gallito never taps the part. A move that takes a part out of its
// place uses the holder layer of docs/DESIGN.md instead.
//
// How it fits: the moves that play with a part (OfferMove; the playful work's tug) call nudge at every frame and
// release when they end, are cancelled, or a touch comes (the touch still reaches the app).

import android.graphics.Matrix
import android.view.View

/** Moves a part of the screen in its own place, and puts it back. Main thread only. */
object PartNudge {

    /** Draws [view] moved by [matrix] (in the view's own pixels; the identity puts it back). */
    fun nudge(view: View, matrix: Matrix) {
        view.setAnimationMatrix(matrix)
    }

    /** Puts [view] back at once, as it was. */
    fun release(view: View) {
        view.setAnimationMatrix(null)
    }
}
