package com.localingo.view.core

// HintRoom.kt
//
// What this file does: it answers one question for Gallito's hints: is a box of the screen free for him? A box is free
// when it is inside the window (its left, right and top; his feet may go below the window's edge) and apart from every
// text, icon and other key the guide planner reads there. He never covers text or a key.
//
// How it fits: PeekMove (the peek from behind a key) and OfferMove (the lift of a button) ask it, in their ready(), for
// the boxes he takes; a scene comes from readScene (view/ui/GallitoAnchor.kt).

import com.localingo.model.app.rig.GuideScene

/**
 * True when the box ([left], [top], [right], [bottom]), in the layer's pixels, is inside the window of [scene] (its
 * left, right and top) and apart from every text, icon and other key of it (all of a key but the one he shows).
 */
internal fun roomIsFree(left: Float, top: Float, right: Float, bottom: Float, scene: GuideScene): Boolean {
    if (left < scene.screen.left || right > scene.screen.right || top < scene.screen.top) {
        return false
    }
    for (box in scene.avoid) {
        val apart = box.right <= left || box.left >= right || box.bottom <= top || box.top >= bottom
        if (!apart) {
            return false
        }
    }
    return true
}
