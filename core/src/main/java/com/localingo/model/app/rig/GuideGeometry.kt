package com.localingo.model.app.rig

// GuideGeometry.kt
//
// What this file does: it holds the geometry of Gallito's guide: a box on the screen or the canvas (Box), where his
// drawing goes on the screen (Placement: the canvas's corner, its scale, and whether he faces the other way), and the
// box around a drawn shape (boundsOf).
//
// How it fits: the guide planner (GuidePlanner.kt) measures every place it tries with these; the guide's motion
// (GuideMotion.kt) and the view (GallitoLayer, GallitoAnchor) place and clip him with them.

/** A box from its left top corner ([left], [top]) to its right bottom one ([right], [bottom]), in pixels. */
class Box(val left: Double, val top: Double, val right: Double, val bottom: Double) {

    /** The area this box shares with [other]; 0 when they do not meet. */
    fun overlap(other: Box): Double {
        val width = minOf(right, other.right) - maxOf(left, other.left)
        val height = minOf(bottom, other.bottom) - maxOf(top, other.top)
        if (width > 0 && height > 0) {
            return width * height
        }
        return 0.0
    }

    /** The part of this box inside [other], or null when they do not meet. */
    fun clip(other: Box): Box? {
        if (overlap(other) > 0) {
            return Box(maxOf(left, other.left), maxOf(top, other.top), minOf(right, other.right),
                minOf(bottom, other.bottom))
        }
        return null
    }

    /** True when this box lies inside [other] (touching its edge counts as inside). */
    fun inside(other: Box): Boolean {
        return left >= other.left && top >= other.top && right <= other.right && bottom <= other.bottom
    }

    /** This box moved by ([dx], [dy]). */
    fun moved(dx: Double, dy: Double): Box {
        return Box(left + dx, top + dy, right + dx, bottom + dy)
    }
}

/**
 * Where his drawing goes on the screen: the canvas point (0, 0) lands at ([left], [top]), and a canvas pixel is
 * [scale] screen pixels. [mirror] turns him to face the other way: the canvas, [width] pixels wide, is flipped left to
 * right.
 */
class Placement(val left: Double, val top: Double, val scale: Double, val mirror: Boolean, val width: Double) {

    /** The screen point of the canvas point ([canvasX], [canvasY]). */
    fun screen(canvasX: Double, canvasY: Double): DoubleArray {
        var x = canvasX
        if (mirror) {
            x = width - canvasX
        }
        return doubleArrayOf(left + x * scale, top + canvasY * scale)
    }

    /** The canvas point of the screen point ([screenX], [screenY]). */
    fun canvas(screenX: Double, screenY: Double): DoubleArray {
        val x = (screenX - left) / scale
        var canvasX = x
        if (mirror) {
            canvasX = width - x
        }
        return doubleArrayOf(canvasX, (screenY - top) / scale)
    }

    /** The screen box of a canvas [box] (a mirrored box keeps its left edge on the left). */
    fun box(box: Box): Box {
        val first = screen(box.left, box.top)
        val second = screen(box.right, box.bottom)
        return Box(minOf(first[0], second[0]), first[1], maxOf(first[0], second[0]), second[1])
    }

    /** This placement moved by ([dx], [dy]) screen pixels. */
    fun moved(dx: Double, dy: Double): Placement {
        return Placement(left + dx, top + dy, scale, mirror, width)
    }
}

/**
 * The canvas box of one filled shape's paths, control points included (so it never misses a curve); null when the shape
 * has no point.
 */
fun boundsOf(op: RigOp): Box? {
    var box: Box? = null
    for (path in op.paths) {
        // The coordinates are x, y pairs.
        var index = 0
        while (index + 1 < path.coords.size) {
            val x = path.coords[index]
            val y = path.coords[index + 1]
            val current = box
            if (current == null) {
                box = Box(x, y, x, y)
            } else {
                box = Box(minOf(current.left, x), minOf(current.top, y), maxOf(current.right, x),
                    maxOf(current.bottom, y))
            }
            index += 2
        }
    }
    return box
}

/** The smallest box around all of [boxes]. Throws NoSuchElementException for an empty list. */
fun unionOf(boxes: List<Box>): Box {
    if (boxes.isEmpty()) {
        throw NoSuchElementException("there is no box")
    }
    var left = boxes[0].left
    var top = boxes[0].top
    var right = boxes[0].right
    var bottom = boxes[0].bottom
    for (box in boxes) {
        left = minOf(left, box.left)
        top = minOf(top, box.top)
        right = maxOf(right, box.right)
        bottom = maxOf(bottom, box.bottom)
    }
    return Box(left, top, right, bottom)
}
