package com.localingo.gallito.player

// BesideKey.kt
//
// What this file does: it finds where Gallito stands for a hint at a key he cannot peek from behind: a round key (the
// record key) or a small one (the pencil). Such a key has no straight top edge to lean on and cannot hide his body,
// so he stands by it instead, small (his hint size), as the old app's guide did: beside it on its right, his feet
// level with the key's middle; or, when the card has no room on the key's right (a key at the card's right side, such
// as the pencil), on top of the key, his feet on its top edge (the words of a page are beside such a key, not over
// it). On top of a long key (wider than it is tall) he is smaller and stands toward its right end, so his comb stays
// clear of a title above the key, also a long one that reaches over the key's right end (the place profile's switch
// under "Perfil de lugares" in Spanish). On top of a small square key (the pencil, near the top of a card under the
// page's header and its step bar) he is smaller and stands on the key's drawing, a little below its touch area's top
// edge, so his comb stays clear of the step bar's labels above the card (the old app's hints never covered words). The
// place is a perch of its own: he flies there from his perch when the hint starts and back when it ends, around the
// page's words (SideFlight.kt), and with the phone's animations removed he is simply there.
//
// How it fits: GallitoActor asks besideKey for this place while the page asks for his hint and PeekMove.placeFor finds
// no place behind the key; the actor then treats it as his perch. The numbers are in his sizes (disc diameters,
// PerchSpot.sizePx), so they fit him at any size.

import android.graphics.RectF

// How far his body reaches each way from his feet when he stands, in his sizes, and the gap between the key and his
// body, in his sizes.
private const val STANDING_HALF_WIDTH: Float = 0.42f
private const val GAP_TO_KEY: Float = 0.08f

// On top of a long key: his size there, against his hint size (his comb then stays clear of the title over the place
// profile's switch, about 30 pixels under and right of "Perfil de lugares" on a 1080 by 2400 phone), and how far in
// from the key's right end his feet are, in his sizes (on the place profile's switch, a little in from its rounded
// right end).
private const val ON_LONG_KEY_SIZE: Float = 0.65f
private const val IN_FROM_RIGHT_END: Float = 0.08f

// On top of a small square key: his size there, against his hint size, and how far below the key's top edge his feet
// are, in the key's heights (a 48 dp key draws its 24 dp icon in its middle: its top quarter is empty).
private const val ON_SMALL_KEY_SIZE: Float = 0.7f
private const val SMALL_KEY_FEET_DOWN: Float = 0.25f

/**
 * Takes his perch [perch] (its edge gives the card's left and right sides), the key [key] (canvas pixels) and the
 * host's number for the key [keyNumber]. Gives back the place by the key where he stands for the hint, at his hint
 * size (smaller on a small square key): a place number of its own for each key (below zero, never a perch's number),
 * and no room to stroll.
 */
internal fun besideKey(perch: PerchSpot, key: RectF, keyNumber: Int): PerchSpot {
    var size = perch.hintSizePx
    var halfWidth = STANDING_HALF_WIDTH * size
    val gap = GAP_TO_KEY * size
    // Beside the key on its right, his feet level with its middle (the old guide's place by the record key), when all
    // of him fits on the card there.
    var feetX = key.right + gap + halfWidth
    var feetY = key.centerY()
    // Else on top of the key: on a long key, wider than it is tall (the switch), smaller, on its top edge toward its
    // right end, clear of the words above it; on a small square key (the pencil), smaller, over its middle, on its
    // drawing.
    if (feetX + halfWidth > perch.edge.right) {
        if (key.width() > key.height()) {
            size = ON_LONG_KEY_SIZE * size
            halfWidth = STANDING_HALF_WIDTH * size
            feetX = key.right - IN_FROM_RIGHT_END * size
            feetY = key.top
        } else {
            size = ON_SMALL_KEY_SIZE * size
            halfWidth = STANDING_HALF_WIDTH * size
            feetX = key.centerX()
            feetY = key.top + SMALL_KEY_FEET_DOWN * key.height()
        }
    }
    // What he stands on: only the line under his feet (nothing to hide behind; he has no stroll here).
    val edge = RectF(feetX - halfWidth, feetY, feetX + halfWidth, feetY)
    val placeNumber = besideKeyNumber(keyNumber)
    return PerchSpot(feetX, feetY, size, feetX, feetX, edge, perch.roomTop, placeNumber, size)
}

/**
 * Takes the host's number for a key [keyNumber]; gives back the number of the place beside that key: below zero, so
 * never a perch's number, and one of its own for each key.
 */
internal fun besideKeyNumber(keyNumber: Int): Int {
    return -1 - keyNumber
}
