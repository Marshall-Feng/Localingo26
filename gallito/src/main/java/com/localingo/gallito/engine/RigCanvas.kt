package com.localingo.gallito.engine

// RigCanvas.kt
//
// What this file does: it draws one frame of Gallito's rig engine (the filled shapes that RigEvaluator gives) on an
// Android Canvas, with the framework's own Path and Paint (no library). A mask is applied as a path intersection
// (Path.op), so its edge is smoothed like the shapes. One RigCanvas reuses its Path and Paint objects from frame to
// frame.
//
// How it fits: ClipPainter draws every frame of Gallito through it. It is the app's old RigCanvas.kt, without the
// color of his disc (here he is never drawn in his disc).

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/** Draws the shapes of a rig frame. */
internal class RigCanvas {

    // The paint of every shape: smoothed edges (ANTI_ALIAS_FLAG), filled.
    private val paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // The shape being drawn, its mask, and one path of it while it is built.
    private val shape: Path = Path()
    private val mask: Path = Path()
    private val part: Path = Path()

    init {
        paint.style = Paint.Style.FILL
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
            paint.setARGB(alpha, (op.red * 255).toInt(), (op.green * 255).toInt(), (op.blue * 255).toInt())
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
