package com.localingo.view.ui

// GallitoAnchor.kt
//
// What this file does: it reads, from the live views, what Gallito's guide needs to know about the screen (a
// GuideScene, model/app/rig/GuidePlanner.kt): the element he guides to (a screen names it by passing its view: the
// anchor), the box and corner radius of its visible face, and the boxes of the texts, icons and other keys he must not
// cover, all in the pixels of his layer. A key other than the element counts as all of it, not only its label: a hint
// stood him on the end of the key above the one he showed. The face is the top layer of the element's background (a round button drawn over pale
// halos is only its disc), so his wing touches what the learner sees as the button.
//
// How it fits: GallitoLayer calls readScene when a hint starts, and again whenever the page scrolls or lays out, so he
// follows the element and keeps off moving text. Gallito's plays (PlayMove) use boundsInWindow for the parts he plays
// on and readTexts for the texts he must keep clear of. Every box counts the scale of the parents (CardZoom draws a
// screen larger than it lays it out).

import android.graphics.Outline
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.LayerDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import com.localingo.model.app.rig.Box
import com.localingo.model.app.rig.GuideScene

/**
 * The scene of [target] as seen from [layer]. Null when the target is not wholly on the screen (scrolled partly out of
 * sight, hidden, or not laid out yet), since he guides only to an element the learner can see.
 */
fun readScene(layer: View, target: View): GuideScene? {
    if (!target.isShown || target.width == 0 || target.height == 0) {
        return null
    }
    // The part of the target that is on the screen: it must be the whole target.
    val seen = Rect()
    if (!target.getGlobalVisibleRect(seen) || seen.width() < target.width || seen.height() < target.height) {
        return null
    }
    val origin = IntArray(2)
    layer.getLocationInWindow(origin)

    // The visible face: its drawable's bounds inside the view (the background is drawn at the view's size, so they are
    // the view's own pixels), or the whole view when the background has no bounds yet (not drawn) or there is none.
    var face: Drawable? = null
    val background = target.background
    if (background != null) {
        val top = faceOf(background)
        if (!top.bounds.isEmpty) {
            face = top
        }
    }
    var bounds = Rect(0, 0, target.width, target.height)
    if (face != null) {
        bounds = face.bounds
    }
    val element = within(
        target, origin,
        bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat(),
    )
    if (element == null) {
        return null
    }

    // The corner radius of the face's outline (a rounded button, or a disc: half its side). A negative radius means
    // the outline is not a rounded rectangle, and no outline means square corners: both count as 0.
    val outline = Outline()
    if (face != null) {
        face.getOutline(outline)
    } else {
        val provider = target.outlineProvider
        if (provider != null) {
            provider.getOutline(target, outline)
        }
    }
    val avoid = ArrayList<Box>()
    collect(layer.rootView, layer, origin, avoid, target)
    val screen = Box(0.0, 0.0, layer.width.toDouble(), layer.height.toDouble())
    return GuideScene(element, maxOf(0f, outline.radius).toDouble(), avoid, screen)
}

// The drawable the learner sees as the element [drawable]: through a stack of layers, the top one (halos and rings lie
// under the button's face; a ripple's top layer is its shape), and through an inset, the drawable inside it (an inset
// with nothing inside is itself the face).
private fun faceOf(drawable: Drawable): Drawable {
    if (drawable is LayerDrawable && drawable.numberOfLayers > 0) {
        return faceOf(drawable.getDrawable(drawable.numberOfLayers - 1))
    }
    if (drawable is DrawableWrapper) {
        val inside = drawable.drawable
        if (inside != null) {
            return faceOf(inside)
        }
        return drawable
    }
    return drawable
}

// Adds to [out] the boxes of the texts and icons in [view] and its children, as they are on the screen; with a hint's
// [element] (not null), also the whole of every key but that one (he touches, peeks over or lifts the element, so only
// its label counts). Skipped: the layer itself, Gallito's own views, and what is hidden or fully transparent.
private fun collect(view: View, layer: View, origin: IntArray, out: MutableList<Box>, element: View? = null) {
    if (view === layer || view is GallitoView || view.visibility != View.VISIBLE || view.alpha == 0f) {
        return
    }
    if (element != null && view !== element && isKey(view)) {
        addBox(out, within(view, origin, 0f, 0f, view.width.toFloat(), view.height.toFloat()))
        return
    }
    if (view is ViewGroup) {
        for (index in 0 until view.childCount) {
            collect(view.getChildAt(index), layer, origin, out, element)
        }
    } else if (view is EditText) {
        // A text field: all of it, typed or not (its hint is text too, and the learner types there).
        addBox(out, within(view, origin, 0f, 0f, view.width.toFloat(), view.height.toFloat()))
    } else if (view is TextView) {
        textBoxes(view, origin, out)
    } else if (view is ImageView) {
        // An icon or a picture: as it is drawn, its drawable's bounds through the view's image matrix inside the
        // padding (the + of a large round button is only its own small icon, so his wing can touch the button's rim).
        val picture = view.drawable
        if (picture != null) {
            val drawn = RectF(picture.bounds)
            view.imageMatrix.mapRect(drawn)
            val left = view.paddingLeft.toFloat()
            val top = view.paddingTop.toFloat()
            addBox(out, within(
                view, origin,
                left + drawn.left, top + drawn.top, left + drawn.right, top + drawn.bottom,
            ))
        }
    }
}

// True when [view] is a key the learner taps: a button (a check box and a switch are buttons too), a round key with an
// icon, or any other single view that answers a tap (a chip, a star of the rating). Not a group: a tappable card or row
// is checked by its texts and icons, as before.
private fun isKey(view: View): Boolean {
    if (view is ViewGroup) {
        return false
    }
    if (view is Button || view is ImageButton) {
        return true
    }
    return view.isClickable && view !is EditText
}

// Adds [box] to [out] when there is one.
private fun addBox(out: MutableList<Box>, box: Box?) {
    if (box != null) {
        out.add(box)
    }
}

// The boxes of a text's lines (a button's label is one): each line from its first to its last letter. A text with an
// icon beside it (a compound drawable) counts as its whole inside, the icon included.
private fun textBoxes(text: TextView, origin: IntArray, out: MutableList<Box>) {
    val layout = text.layout
    val words = text.text
    if (words == null || words.isEmpty() || layout == null) {
        return
    }
    if (hasIcon(text)) {
        addBox(out, within(
            text, origin,
            text.paddingLeft.toFloat(), text.paddingTop.toFloat(),
            (text.width - text.paddingRight).toFloat(), (text.height - text.paddingBottom).toFloat(),
        ))
        return
    }
    // The total padding includes the gravity's vertical offset; the line's left and right include its alignment.
    val x = (text.totalPaddingLeft - text.scrollX).toFloat()
    val y = (text.totalPaddingTop - text.scrollY).toFloat()
    for (line in 0 until layout.lineCount) {
        addBox(out, within(
            text, origin,
            x + layout.getLineLeft(line), y + layout.getLineTop(line),
            x + layout.getLineRight(line), y + layout.getLineBottom(line),
        ))
    }
}

// True when [text] has an icon at any of its four sides.
private fun hasIcon(text: TextView): Boolean {
    for (icon in text.compoundDrawablesRelative) {
        if (icon != null) {
            return true
        }
    }
    return false
}

// The box ([left], [top], [right], [bottom]) of [view]'s own pixels, in the layer's pixels ([origin] is the layer's
// place in the window), cut to the part of the view that is on the screen; null when none of it is.
private fun within(view: View, origin: IntArray, left: Float, top: Float, right: Float, bottom: Float): Box? {
    val seen = Rect()
    if (!view.getGlobalVisibleRect(seen)) {
        return null
    }
    // The box as it is drawn in the window (every parent's scale counted); the layer's origin is subtracted to get the
    // layer's pixels.
    val drawn = RectF(left, top, right, bottom)
    mapToWindow(view, drawn)
    val box = Box(
        (drawn.left - origin[0]).toDouble(), (drawn.top - origin[1]).toDouble(),
        (drawn.right - origin[0]).toDouble(), (drawn.bottom - origin[1]).toDouble(),
    )
    val visible = Box(
        (seen.left - origin[0]).toDouble(), (seen.top - origin[1]).toDouble(),
        (seen.right - origin[0]).toDouble(), (seen.bottom - origin[1]).toDouble(),
    )
    return box.clip(visible)
}

/**
 * Puts into [out] where [view] is drawn in the window (window pixels), every parent's move, scale and turn counted
 * (CardZoom draws a screen larger than it lays it out, which getLocationInWindow and the view's size alone miss).
 * Gives back false when the view is not shown.
 */
fun boundsInWindow(view: View, out: RectF): Boolean {
    if (!view.isShown) {
        return false
    }
    out.set(0f, 0f, view.width.toFloat(), view.height.toFloat())
    mapToWindow(view, out)
    return true
}

/** The boxes of every text and icon on the screen, in [layer]'s pixels: what Gallito must keep clear of. */
fun readTexts(layer: View): List<Box> {
    val origin = IntArray(2)
    layer.getLocationInWindow(origin)
    val avoid = ArrayList<Box>()
    collect(layer.rootView, layer, origin, avoid)
    return avoid
}

// Carries [rect], in [view]'s own pixels, to the window's pixels: through each view's own matrix (its scale, turn and
// move about its pivot), then its place in its parent, from the view up to the window's root.
private fun mapToWindow(view: View, rect: RectF) {
    var current: View = view
    while (true) {
        current.matrix.mapRect(rect)
        rect.offset(current.left.toFloat(), current.top.toFloat())
        val parent = current.parent
        if (parent !is View) {
            return
        }
        rect.offset(-parent.scrollX.toFloat(), -parent.scrollY.toFloat())
        current = parent
    }
}
