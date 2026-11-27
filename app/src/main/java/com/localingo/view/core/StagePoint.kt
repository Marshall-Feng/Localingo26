package com.localingo.view.core

// StagePoint.kt
//
// What this file does: it finds where a point of one of Gallito's full-body clips (in the clip's canvas pixels, such as
// his beak's attach point) is drawn on his layer, for a given place and size of his. It places the clip exactly as
// GallitoLayer draws it: a stage view two disc diameters wide with his feet at its middle (DiscCrop's placeOnStage),
// flipped about his feet when he is drawn mirrored.
//
// How it fits: the playful extras (KnockMove, TugMove, CrowMove) use it to put the knock marks at his beak, to move a
// card's corner with his beak and to point the sun bubble at him.

import android.graphics.Matrix
import com.localingo.view.ui.STAGE_FEET
import com.localingo.view.ui.STAGE_WIDTH
import com.localingo.view.ui.placeOnStage

/** The canvas of every full-body clip, in pixels. */
private const val FULL_BODY_CANVAS: Int = 1000

/** Maps points of a full-body clip to the layer. */
class StagePoint {

    private val placing: Matrix = Matrix()
    private val point: FloatArray = FloatArray(2)

    /**
     * Writes into [out] (x, y) where the canvas point ([x], [y]) is drawn on the layer for Gallito with his feet at
     * ([feetX], [feetY]) and the size [sizePx] (the diameter of the disc he would have), flipped when [mirrored].
     */
    fun toLayer(x: Float, y: Float, feetX: Float, feetY: Float, sizePx: Float, mirrored: Boolean, out: FloatArray) {
        val viewWidth = STAGE_WIDTH * sizePx
        placeOnStage(placing, viewWidth.toInt(), FULL_BODY_CANVAS, false)
        point[0] = x
        point[1] = y
        placing.mapPoints(point)
        var layerX = feetX - viewWidth / 2f + point[0]
        val layerY = feetY - STAGE_FEET * sizePx + point[1]
        if (mirrored) {
            layerX = 2f * feetX - layerX
        }
        out[0] = layerX
        out[1] = layerY
    }
}
