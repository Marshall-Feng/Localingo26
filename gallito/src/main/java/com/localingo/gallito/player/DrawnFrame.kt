package com.localingo.gallito.player

// DrawnFrame.kt
//
// What this file does: it holds the two small pieces of plain data that pass between the parts of the player: where
// Gallito's perch is (PerchSpot, told by the page or by his box) and what to draw of him at one moment (DrawnFrame,
// worked out by GallitoActor or by PeekMove). All places are in the pixels of the canvas he is drawn on.
//
// How it fits: Gallito.kt makes a PerchSpot from the boxes Compose reports and hands it to GallitoActor; the actor and
// PeekMove give back a DrawnFrame, which the actor draws through the engine's ClipPainter.

import android.graphics.Path
import android.graphics.RectF

/**
 * Where Gallito stands, in canvas pixels:
 * - [feetX], [feetY]: his feet (a little sunk into the edge he stands on, so they touch it);
 * - [sizePx]: his size, the diameter of the disc he would have (he stands about 1.07 of it tall);
 * - [walkLeft], [walkRight]: how far left and right his feet may stroll along the edge;
 * - [edge]: the thing he stands on, from its left to its right, its top at the edge (he hides behind it in a hint);
 * - [roomTop]: the top of the room he may be drawn in (he flies out above it);
 * - [placeNumber]: which place this is; a new number is a new place, and he hops to it;
 * - [hintSizePx]: his size in a hint, behind or beside a key (on a page smaller than on his perch, as in the old app;
 *   in his own box the same).
 */
internal class PerchSpot(
    val feetX: Float,
    val feetY: Float,
    val sizePx: Float,
    val walkLeft: Float,
    val walkRight: Float,
    val edge: RectF,
    val roomTop: Float,
    val placeNumber: Int,
    val hintSizePx: Float = sizePx,
)

/**
 * What to draw of Gallito at one moment, in canvas pixels: the [clip] (R.raw.gallito_...) at its [frame], with his
 * feet at ([feetX], [feetY]) and his size [sizePx]; [behind], when not null, is an outline he is hidden behind (every
 * part of him inside it is not drawn: he is behind a key or behind the thing he stands on), except the parts named in
 * [front] (the clip's layer names, such as his wings leaning on a key), which are drawn over it.
 */
internal class DrawnFrame(
    val clip: Int,
    val frame: Double,
    val feetX: Float,
    val feetY: Float,
    val sizePx: Float,
    val behind: Path? = null,
    val front: Set<String> = emptySet(),
)
