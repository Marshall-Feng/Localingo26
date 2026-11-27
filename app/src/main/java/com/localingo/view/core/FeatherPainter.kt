package com.localingo.view.core

// FeatherPainter.kt
//
// What this file does: it draws the feathers that fall from Gallito (core Feathers) on his layer. Each one is one of
// the designers' two loose feathers from the feather file (res/raw/gallito_feather.json, written by the pipeline from
// their mind-blown clip): the wing's blue one or the tail's light blue one, at its place, tilt and opacity. The colors
// come from the file, so a color theme of Gallito recolors the feathers too.
//
// How it fits: GallitoLayer makes one painter and calls draw after drawing Gallito; StageGallito owns the feathers.

import android.content.Context
import android.graphics.Canvas
import com.localingo.R
import com.localingo.model.app.rig.FEATHER_LENGTH_DP
import com.localingo.model.app.rig.FeatherKind
import com.localingo.model.app.rig.Feathers
import com.localingo.model.app.rig.RigEvaluator
import com.localingo.model.app.rig.RigOp
import com.localingo.view.ui.RigCanvas
import com.localingo.view.ui.RigDrawable

// The layers of the feather file: one feather each.
private const val WING_FEATHER: String = "feather_wing"
private const val TAIL_FEATHER: String = "feather_tail"

/** Draws the falling feathers; [context] gives the feather file and the screen's density. */
class FeatherPainter(private val context: Context) {

    private val painter: RigCanvas = RigCanvas()

    // The two feathers' shapes (read once, the first time a feather is drawn), the middle of the file's canvas, and
    // how long a feather is in the file (from its tip to its quill).
    private var wing: List<RigOp> = emptyList()
    private var tail: List<RigOp> = emptyList()
    private var middleX: Float = 0f
    private var middleY: Float = 0f
    private var fileLength: Float = 0f
    private var read: Boolean = false

    // How long a feather is drawn, in the layer's pixels.
    private val length: Float = (FEATHER_LENGTH_DP * context.resources.displayMetrics.density).toFloat()

    /** Draws every feather of [feathers] on [canvas] (the layer's pixels). */
    fun draw(canvas: Canvas, feathers: Feathers) {
        if (feathers.shown.isEmpty()) {
            return
        }
        readFile()
        if (fileLength <= 0f) {
            return
        }
        val scale = length / fileLength
        for (feather in feathers.shown) {
            var shapes = wing
            if (feather.kind == FeatherKind.TAIL) {
                shapes = tail
            }
            // At its place, turned by its tilt about its middle, at its size; faded by its opacity.
            canvas.save()
            canvas.translate(feathers.shownX(feather).toFloat(), feather.y.toFloat())
            canvas.rotate(feather.tilt.toFloat())
            canvas.scale(scale, scale)
            canvas.translate(-middleX, -middleY)
            painter.draw(canvas, faded(shapes, feather.opacity))
            canvas.restore()
        }
    }

    // Reads the feather file once: each feather's shapes, the canvas's middle, and the feathers' length in the file.
    private fun readFile() {
        if (read) {
            return
        }
        read = true
        val file = RigDrawable.file(context, R.raw.gallito_feather)
        val shapes = RigEvaluator(file).frame(0.0)
        val wingShapes: MutableList<RigOp> = ArrayList()
        val tailShapes: MutableList<RigOp> = ArrayList()
        var top = Double.MAX_VALUE
        var bottom = -Double.MAX_VALUE
        for (shape in shapes) {
            if (shape.layer == WING_FEATHER) {
                wingShapes.add(shape)
            } else if (shape.layer == TAIL_FEATHER) {
                tailShapes.add(shape)
            } else {
                continue
            }
            // The feather's height: its points' lowest and highest y (every second number of a path is a y).
            for (path in shape.paths) {
                var index = 1
                while (index < path.coords.size) {
                    top = minOf(top, path.coords[index])
                    bottom = maxOf(bottom, path.coords[index])
                    index = index + 2
                }
            }
        }
        wing = wingShapes
        tail = tailShapes
        middleX = (file.width / 2.0).toFloat()
        middleY = (file.height / 2.0).toFloat()
        if (bottom > top) {
            fileLength = (bottom - top).toFloat()
        }
    }

    // [shapes] with their opacity multiplied by [opacity] (a fading feather).
    private fun faded(shapes: List<RigOp>, opacity: Double): List<RigOp> {
        if (opacity >= 1.0) {
            return shapes
        }
        val result: MutableList<RigOp> = ArrayList()
        for (shape in shapes) {
            result.add(
                RigOp(
                    shape.layer, shape.paths, shape.red, shape.green, shape.blue, shape.alpha * opacity,
                    shape.evenOdd, shape.masks,
                ),
            )
        }
        return result
    }
}
