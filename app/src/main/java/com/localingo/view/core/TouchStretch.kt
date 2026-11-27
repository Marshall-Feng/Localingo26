package com.localingo.view.core

// TouchStretch.kt
//
// What this file does: it keeps every tappable part's touch area at least 48 dp on a card drawn smaller than 100 %
//. A key that is 48 dp in the layout is drawn about 43 dp at 90 %. When a touch starts outside
// every tappable part but inside the 48 dp area around a small one, this class says how far to move the touch so it
// lands on that part; the nearest part wins.
//
// How it fits: CardZoom asks shiftFor on each new touch while its screen is drawn smaller, and moves the whole gesture
// by the answer. A touch on a part, or far from every part, is not moved.

import android.graphics.PointF
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup

/** Finds the tappable part a touch beside it belongs to. [touchSize] is the smallest touch area, in pixels (48 dp). */
class TouchStretch(private val touchSize: Int) {

    /**
     * How far to move a touch at [x], [y] (in the card's pixels) so it lands on a tappable part of [screen], which is
     * drawn at [zoom] from the card's top left corner. Gives back null when the touch is already on a tappable part, or
     * when no part's 48 dp area holds it.
     */
    fun shiftFor(screen: View, x: Float, y: Float, zoom: Float): PointF? {
        val tappable = ArrayList<Rect>()
        if (screen is ViewGroup) {
            collect(screen, screen, zoom, tappable)
        }
        // A touch on a part goes to it as usual.
        for (box in tappable) {
            if (box.contains(x.toInt(), y.toInt())) {
                return null
            }
        }
        // The nearest part whose 48 dp area holds the touch.
        var best: Rect? = null
        var bestDistance = Float.MAX_VALUE
        for (box in tappable) {
            if (!stretched(box).contains(x.toInt(), y.toInt())) {
                continue
            }
            val distance = distanceTo(box, x, y)
            if (distance < bestDistance) {
                bestDistance = distance
                best = box
            }
        }
        if (best == null) {
            return null
        }
        // The touch moves to the nearest point inside the part, one pixel in from its edge.
        var targetX = x
        var targetY = y
        if (targetX < best.left + 1) {
            targetX = (best.left + 1).toFloat()
        }
        if (targetX > best.right - 1) {
            targetX = (best.right - 1).toFloat()
        }
        if (targetY < best.top + 1) {
            targetY = (best.top + 1).toFloat()
        }
        if (targetY > best.bottom - 1) {
            targetY = (best.bottom - 1).toFloat()
        }
        return PointF(targetX - x, targetY - y)
    }

    // Puts the drawn box (in the card's pixels) of every shown, usable, tappable view under [view] into [boxes].
    // [screen] is the screen's root, drawn at [zoom].
    private fun collect(screen: ViewGroup, view: View, zoom: Float, boxes: MutableList<Rect>) {
        if (view.visibility != View.VISIBLE) {
            return
        }
        if (view !== screen && view.isEnabled && (view.isClickable || view.isLongClickable)) {
            val box = Rect()
            view.getDrawingRect(box)
            screen.offsetDescendantRectToMyCoords(view, box)
            box.left = (box.left * zoom).toInt()
            box.top = (box.top * zoom).toInt()
            box.right = (box.right * zoom).toInt()
            box.bottom = (box.bottom * zoom).toInt()
            boxes.add(box)
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                collect(screen, view.getChildAt(index), zoom, boxes)
            }
        }
    }

    // [box] grown around its middle to at least the 48 dp touch size in each direction.
    private fun stretched(box: Rect): Rect {
        val grown = Rect(box)
        if (grown.width() < touchSize) {
            val extra = (touchSize - grown.width() + 1) / 2
            grown.left = grown.left - extra
            grown.right = grown.right + extra
        }
        if (grown.height() < touchSize) {
            val extra = (touchSize - grown.height() + 1) / 2
            grown.top = grown.top - extra
            grown.bottom = grown.bottom + extra
        }
        return grown
    }

    // How far the point [x], [y] is from [box] (0 inside it).
    private fun distanceTo(box: Rect, x: Float, y: Float): Float {
        var dx = 0f
        if (x < box.left) {
            dx = box.left - x
        } else if (x > box.right) {
            dx = x - box.right
        }
        var dy = 0f
        if (y < box.top) {
            dy = box.top - y
        } else if (y > box.bottom) {
            dy = y - box.bottom
        }
        return dx * dx + dy * dy
    }
}
