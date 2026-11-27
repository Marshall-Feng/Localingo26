package com.localingo.view.ui

// RigCanvas.kt
//
// What this file does: it draws one frame of Gallito's rig engine (the filled shapes that RigEvaluator gives) on an
// Android Canvas, with the framework's own Path and Paint (no library). A mask is applied as a path intersection
// (Path.op), so its edge is smoothed like the shapes. One RigCanvas reuses its Path and Paint objects from frame to
// frame.
//
// How it fits: RigDrawable (Gallito in his disc) and GallitoLayer (Gallito out guiding) draw through it.

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.localingo.model.app.rig.RigOp
import com.localingo.model.app.rig.RigPath

/** Draws the shapes of a rig frame. */
class RigCanvas {

    // The paint of every shape: smoothed edges (ANTI_ALIAS_FLAG), filled.
    private val paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // The shape being drawn, its mask, and one path of it while it is built.
    private val shape: Path = Path()
    private val mask: Path = Path()
    private val part: Path = Path()

    /**
     * The color painted in place of the avatar files' own disc color (#E3F0FF, used by the disc only): the learner's
     * theme's gallito_disc. Null keeps the file's colors (Gallito himself never changes color with the theme).
     */
    var discColor: Int? = null

    init {
        paint.style = Paint.Style.FILL
    }

    // True when [op] is painted in the avatar files' disc color (0.8902, 0.9412, 1.0 in the file's 0 to 1 channels).
    private fun isFileDisc(op: RigOp): Boolean {
        val near = 0.002
        return Math.abs(op.red - 0.8902) < near && Math.abs(op.green - 0.9412) < near && Math.abs(op.blue - 1.0) < near
    }

    /**
     * Draws [ops] (bottom first) on [canvas], whose matrix already places the rig's canvas pixels on the view. A shape
     * with masks keeps only what lies inside every one of them.
     */
    fun draw(canvas: Canvas, ops: List<RigOp>) {
        for (op in ops) {
            build(shape, op.paths)
            if (op.evenOdd) {
                shape.fillType = Path.FillType.EVEN_ODD
            } else {
                shape.fillType = Path.FillType.WINDING
            }
            for (entry in op.masks) {
                build(mask, entry)
                shape.op(mask, Path.Op.INTERSECT)
            }
            // The color's channels are 0 to 1 in the file; Paint takes 0 to 255. coerceIn keeps the opacity in range.
            val alpha = (op.alpha * 255).toInt().coerceIn(0, 255)
            val disc = discColor
            if (disc != null && isFileDisc(op)) {
                // The disc in the theme's color, with the file's opacity.
                paint.color = disc
                paint.alpha = alpha
            } else {
                paint.setARGB(alpha, (op.red * 255).toInt(), (op.green * 255).toInt(), (op.blue * 255).toInt())
            }
            canvas.drawPath(shape, paint)
        }
    }

    // Makes [into] the union of [paths]: each starts with a move to its first point, then one cubic curve per segment
    // (two control points and an end point: six numbers), then closes if it is closed.
    private fun build(into: Path, paths: List<RigPath>) {
        into.reset()
        for (path in paths) {
            part.reset()
            val coords = path.coords
            part.moveTo(coords[0].toFloat(), coords[1].toFloat())
            var at = 2
            while (at + 5 < coords.size) {
                part.cubicTo(
                    coords[at].toFloat(), coords[at + 1].toFloat(),
                    coords[at + 2].toFloat(), coords[at + 3].toFloat(),
                    coords[at + 4].toFloat(), coords[at + 5].toFloat(),
                )
                at += 6
            }
            if (path.closed) {
                part.close()
            }
            into.addPath(part)
        }
    }
}
