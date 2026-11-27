package com.localingo.view.ui

// DiscCrop.kt
//
// What this file does: it holds the geometry of Gallito's disc. The avatar files of the Figma design draw their own
// light-blue disc on a canvas that is 2 disc diameters wide and 1.5 high (the disc starts 0.5 diameters from the left
// and 0.4 from the top), so that Gallito can lean out of it.
//
// On the living stage (the chosen design) he stands on the top edge of a screen's card without his disc.
// There the view is the whole avatar canvas (2 disc diameters wide, 1.5 high) without the disc's clip, and his
// full-body files are placed as the avatar files draw his body, so his feet (in every clip) stand on
// the card's top edge at STAGE_FEET in both kinds of file.
//
// How it fits: GallitoView shows only the disc: cropToDisc places an avatar file, looseSpace gives the other files
// room; on the stage, placeOnStage places both kinds. StageFrame stands the view on the card with STAGE_FEET.

import android.graphics.Matrix

// The avatar canvas's width, in disc diameters.
private const val CANVAS_WIDTH: Float = 2f

// Where the disc starts on the avatar canvas, in disc diameters from the left and from the top.
private const val DISC_LEFT: Float = 0.5f
private const val DISC_TOP: Float = 0.4f

/**
 * Sets [matrix] so that an avatar canvas [canvas] pixels wide, drawn in a square view [width] pixels wide, shows only
 * its disc.
 */
internal fun cropToDisc(matrix: Matrix, width: Int, canvas: Int) {
    val scale = CANVAS_WIDTH * width / canvas
    matrix.setScale(scale, scale)
    matrix.postTranslate(-DISC_LEFT * width, -DISC_TOP * width)
}

/** Where the middle of his (missing) disc is in a view on the stage, in disc diameters from the view's top. */
const val STAGE_MIDDLE: Float = 0.9f

/**
 * Where his feet are in a view on the stage, in disc diameters from the view's top. Every clip has his legs since
 * (the avatar files had none, their disc hid them), so his feet stand on the card's top edge in every mood:
 * the full-body rest pose's soles (940 of its canvas) carried onto the avatar canvas (av_char's scale and place).
 */
const val STAGE_FEET: Float = 1.479f

/** The size of a view on the stage, in disc diameters: as wide and as high as the avatar canvas. */
const val STAGE_WIDTH: Float = 2f
const val STAGE_HEIGHT: Float = 1.5f

// A full-body file on the stage is placed exactly as the avatar files draw his full body (their av_char layer: the
// full-body canvas at 1.5441 times, its corner 0.2009 disc diameters from the view's left and 0.0272 from its top), so
// he has the same size and stands on the same feet in both kinds of file (measured on the clips).

/** How wide a full-body file's canvas is on the stage, in disc diameters (the stage's Gallito walks by it too). */
const val BODY_SIZE: Float = 1.5441f
private const val BODY_LEFT: Float = 0.2009f
private const val BODY_TOP: Float = 0.0272f

/**
 * Sets [matrix] so that a file [canvas] pixels wide is placed in a stage view [width] pixels wide (STAGE_WIDTH disc
 * diameters): an avatar file ([inDisc]) fills the view, a full-body file stands where the avatar files stand.
 */
internal fun placeOnStage(matrix: Matrix, width: Int, canvas: Int, inDisc: Boolean) {
    val disc = width / STAGE_WIDTH
    if (inDisc) {
        val scale = width.toFloat() / canvas
        matrix.setScale(scale, scale)
        return
    }
    val scale = BODY_SIZE * disc / canvas
    matrix.setScale(scale, scale)
    matrix.postTranslate(BODY_LEFT * disc, BODY_TOP * disc)
}

/**
 * The space around Gallito, in pixels, in a disc [width] pixels wide that the view draws itself (for the files that are
 * only Gallito): a tenth of the width.
 */
internal fun looseSpace(width: Int): Int {
    return (width * 0.1f).toInt()
}
