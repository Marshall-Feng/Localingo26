package com.localingo.gallito.engine

// StagePlacement.kt
//
// What this file does: it holds where a clip's canvas goes around Gallito's feet. Every clip is measured in "disc
// diameters" (his size: the diameter of the round disc the first designs drew him in). He stands in a "stage view" two
// disc diameters wide and 1.5 high, with his feet at its middle, STAGE_FEET below its top. An avatar clip (a canvas
// 2000 by 1500, the shape of the stage view) fills that view; a full-body clip (a canvas 1000 by 1000) is placed as the
// avatar clips draw his full body, so he has the same size and stands on the same feet in both kinds of clip.
//
// How it fits: ClipPainter places every clip it draws with placeOnStage; the moves (PeekMove) turn lines of the
// full-body canvas into pixels with bodyCanvasScale. The numbers are the app's old DiscCrop.kt (measured on the clips).
// The Gallito v2 clips keep the same two canvases and his place on them (measured: his feet and his comb's top within
// 0.01 disc diameters of v1's, in both kinds of clip), so the numbers stay.

import android.graphics.Matrix

/** Where his feet are in the stage view, in disc diameters from its top. */
internal const val STAGE_FEET: Float = 1.479f

/** The stage view's size, in disc diameters: as wide and as high as the avatar canvas. */
internal const val STAGE_WIDTH: Float = 2f
internal const val STAGE_HEIGHT: Float = 1.5f

/** How tall he stands, from his feet to the top of his comb, in disc diameters. */
internal const val STANDING_HEIGHT: Float = 1.07f

// How wide a full-body clip's canvas is in the stage view, in disc diameters, and where its corner is (from the view's
// left and top).
private const val BODY_SIZE: Float = 1.5441f
private const val BODY_LEFT: Float = 0.2009f
private const val BODY_TOP: Float = 0.0272f

// How wide a full-body clip's canvas is, in its own pixels.
private const val BODY_CANVAS: Float = 1000f

/**
 * Sets [matrix] so that a clip whose canvas is [canvas] pixels wide is placed in a stage view [width] pixels wide: an
 * avatar clip ([avatar] true) fills the view, a full-body clip stands where the avatar clips stand. Gives back nothing.
 */
internal fun placeOnStage(matrix: Matrix, width: Float, canvas: Float, avatar: Boolean) {
    val disc = width / STAGE_WIDTH
    // An avatar canvas has the shape of the view: it is only scaled.
    if (avatar) {
        val scale = width / canvas
        matrix.setScale(scale, scale)
        return
    }
    // A full-body canvas is scaled to its size in the view and moved to its corner.
    val scale = BODY_SIZE * disc / canvas
    matrix.setScale(scale, scale)
    matrix.postTranslate(BODY_LEFT * disc, BODY_TOP * disc)
}

/**
 * How many layer pixels one pixel of a full-body clip's canvas is, for Gallito [sizePx] pixels in size (his disc
 * diameter). Gives back that scale.
 */
internal fun bodyCanvasScale(sizePx: Float): Float {
    return BODY_SIZE * sizePx / BODY_CANVAS
}
