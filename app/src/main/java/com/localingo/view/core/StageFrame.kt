package com.localingo.view.core

// StageFrame.kt
//
// What this file does: it holds one screen on the living stage (the chosen design "C. Living stage"): the
// screen's card, and Gallito standing on the card's top edge at the screen's perch (StageGeometry.perchFor). Nothing
// else stands on the scene: Today's words are in its card, under big Gallito in the middle. The whole frame moves when the screen changes, so he goes along with his card.
//
// Gallito himself stays the screen's own: a layout marks its Gallito with android:tag="perch", and the frame lifts the
// marked view out of the layout onto the stage. The screen
// keeps calling show on the same view, so his moods do not change; the place the view leaves in the layout closes up,
// which gives the card more room. A screen with more than one marked Gallito (a page each) shows the one whose page is
// shown. A screen with none marked shows the frame's own Gallito, at rest. The lifted view is held: it draws nothing,
// and the stage's one Gallito (StageGallito, drawn on GallitoLayer) stands at its perch in its mood, so he can walk,
// hop to the next screen and doze. Gallito is decoration (a screen reader
// skips him and every touch goes through him).
//
// For the Gallito sessions (the app-wide Gallito, his flights and his play with the cards) the frame says where things
// are, in window pixels: his perch point and size, and the sky above the card.
//
// How it fits: ScreenHost makes one frame per screen it shows (with the card it made) and calls refresh after the
// screen draws a state, since a state can show another page with its own Gallito. Gallito's measures on the stage are
// in DiscCrop.kt (STAGE_FEET), the perch in StageGeometry.kt.

import android.content.Context
import android.graphics.PointF
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.localingo.R
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.STAGE_FEET
import com.localingo.view.ui.STAGE_HEIGHT
import com.localingo.view.ui.STAGE_WIDTH

// The marks a layout puts on the views the frame lifts onto the stage.
private const val PERCH_TAG: String = "perch"

/**
 * A view that was lifted onto the stage: the [view] itself, and the empty [mark] left in its place in the layout (its
 * page is shown when the mark's parents are).
 */
private class Lifted(val mark: View, val view: View)

/**
 * The frame of one screen on the stage: the [card] (laid out by ScreenHost, with the sky above it), and Gallito on
 * [perch], or no Gallito when [perch] is null. [context] is the window's.
 */
class StageFrame(context: Context, private val card: View, private val perch: Perch?) : FrameLayout(context) {

    // The views lifted out of the screen's layout so far, in the order they were found.
    private val lifted: MutableList<Lifted> = ArrayList()

    // The Gallito on the stage now (a lifted one or the frame's own), or null.
    private var shownGallito: GallitoView? = null

    // The frame's own Gallito, at rest, for a screen whose layout marks none. Made the first time it is needed.
    private var ownGallito: GallitoView? = null

    // A pixel is this many dp: the measures are in dp.
    private val dp: Float = resources.displayMetrics.density

    // How high the card stands: Gallito is drawn over it.
    private val cardElevation: Float = resources.getDimension(R.dimen.card_elevation)

    /** Gives the play elements of the screen on this card (ScreenHost sets it to the shown screen's). */
    var screenPlayElements: () -> List<PlayElement> = { emptyList() }

    init {
        // The card fills the frame (with the margins ScreenHost gave it); Gallito may stand outside the frame's edges.
        clipChildren = false
        clipToPadding = false
        addView(card)
    }

    /**
     * Looks in the screen's view tree [screenRoot] for the views its layout marks for the stage, lifts the new ones
     * out, and shows the Gallito whose page is shown. Called when the screen is shown and
     * after every state it draws.
     */
    fun refresh(screenRoot: View) {
        if (perch == null) {
            return
        }
        // The marks of pages that are gone are forgotten, then the new marked views are lifted.
        forgetGone(lifted, screenRoot)
        liftMarked(screenRoot)
        // The Gallito of the page that is shown, else the frame's own.
        var gallito: GallitoView? = null
        val shownLifted = firstShown(lifted, screenRoot)
        if (shownLifted != null && shownLifted.view is GallitoView) {
            gallito = shownLifted.view
        }
        if (gallito == null) {
            gallito = ownGallito()
        }
        showGallito(gallito)
    }

    /** The Gallito of the page shown on this card (held: the stage's one Gallito draws him), or null with none. */
    val gallito: GallitoView?
        get() {
            return shownGallito
        }

    /**
     * Gallito's perch on this card, in window pixels: the point between his feet on the card's top edge, put into
     * [out]. Gives back false (and leaves [out] alone) when the screen has no Gallito (My data). It follows the card
     * while it moves (a change of screen), since the card's place in the window counts its frame's movement.
     */
    fun perchPointInWindow(out: PointF): Boolean {
        if (perch == null) {
            return false
        }
        val at = IntArray(2)
        card.getLocationInWindow(at)
        out.x = at[0] + card.width * perch.x
        out.y = at[1].toFloat()
        return true
    }

    /**
     * The parts Gallito may play on here: this card's top edge first, where every play may
     * happen (its face is the cream page), then the screen's own play elements. None on a card with no Gallito.
     */
    fun playElements(): List<PlayElement> {
        val elements = ArrayList<PlayElement>()
        if (perch == null) {
            return elements
        }
        elements.add(PlayElement(card, setOf(Play.STAND, Play.LEAN, Play.DIG), R.color.screen))
        elements.addAll(screenPlayElements())
        return elements
    }

    /**
     * True when Gallito is small on this card, so he sits there (StageGallito.seat): every perch but Today's big one,
     * where he speaks. False with no Gallito.
     */
    fun smallPerch(): Boolean {
        if (perch == null) {
            return false
        }
        return !perch.speaks
    }

    /** Gallito's size on this card in pixels (the diameter of the disc he would have), or 0 with no Gallito. */
    fun perchSize(): Float {
        if (perch == null) {
            return 0f
        }
        return perch.sizeDp * dp
    }

    /**
     * Where Gallito's middle may be when he walks on this card's top edge, in window pixels, from [out]'s left to its
     * right (its top and bottom are the edge itself). Gives back false with no Gallito. On Today it is short, so he
     * stays between the two keys.
     */
    fun walkSpanInWindow(out: Rect): Boolean {
        if (perch == null) {
            return false
        }
        val at = IntArray(2)
        card.getLocationInWindow(at)
        out.left = (at[0] + card.width * perch.walkFrom).toInt()
        out.right = (at[0] + card.width * perch.walkTo).toInt()
        out.top = at[1]
        out.bottom = at[1]
        return true
    }

    /**
     * The sky above this card, in window pixels, put into [out]: from the frame's top (just under the status bar) down
     * to the card's top edge, and as wide as the card. Gives back false with no Gallito.
     */
    fun skyInWindow(out: Rect): Boolean {
        if (perch == null) {
            return false
        }
        val frameAt = IntArray(2)
        getLocationInWindow(frameAt)
        val cardAt = IntArray(2)
        card.getLocationInWindow(cardAt)
        out.left = cardAt[0]
        out.right = cardAt[0] + card.width
        out.top = frameAt[1]
        out.bottom = cardAt[1]
        return true
    }

    // Lifts every view under [view] that is marked for the stage and not lifted yet. A lifted view's own children are
    // not looked at.
    private fun liftMarked(view: View) {
        if (view !is ViewGroup) {
            return
        }
        // By position: a lifted child is replaced by its mark at the same position, so the count does not change.
        for (index in 0 until view.childCount) {
            val child = view.getChildAt(index)
            val tag = child.tag
            if (tag == PERCH_TAG && child is GallitoView) {
                lifted.add(lift(view, index, child))
            } else {
                liftMarked(child)
            }
        }
    }

    // Takes [child] out of [parent], where it was at [index], and leaves an empty mark there that takes no room.
    private fun lift(parent: ViewGroup, index: Int, child: View): Lifted {
        val params = child.layoutParams
        parent.removeViewAt(index)
        val mark = View(context)
        mark.visibility = View.GONE
        mark.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        parent.addView(mark, index, params)
        return Lifted(mark, child)
    }

    // Drops from [list] the views whose mark is no longer in [screenRoot] (their page was taken away); one of them on
    // the stage leaves it too.
    private fun forgetGone(list: MutableList<Lifted>, screenRoot: View) {
        val iterator = list.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (!isUnder(entry.mark, screenRoot)) {
                iterator.remove()
                if (entry.view === shownGallito) {
                    removeView(entry.view)
                    shownGallito = null
                }
            }
        }
    }

    // The first view of [list] that is shown: itself visible, and every parent of its mark up to [screenRoot] visible.
    private fun firstShown(list: List<Lifted>, screenRoot: View): Lifted? {
        for (entry in list) {
            if (entry.view.visibility == View.VISIBLE && pageShown(entry.mark, screenRoot)) {
                return entry
            }
        }
        return null
    }

    // True when every parent of [mark] up to [screenRoot] is visible.
    private fun pageShown(mark: View, screenRoot: View): Boolean {
        var parent = mark.parent
        while (parent is View) {
            if (parent.visibility != View.VISIBLE) {
                return false
            }
            if (parent === screenRoot) {
                return true
            }
            parent = parent.parent
        }
        return false
    }

    // True when [view] is [screenRoot] or lies somewhere under it.
    private fun isUnder(view: View, screenRoot: View): Boolean {
        var current: Any? = view
        while (current is View) {
            if (current === screenRoot) {
                return true
            }
            current = current.parent
        }
        return false
    }

    // The frame's own Gallito: on the stage, at rest.
    private fun ownGallito(): GallitoView {
        val made = ownGallito
        if (made != null) {
            return made
        }
        val gallito = GallitoView(context)
        gallito.onStage = true
        gallito.show(GallitoMood.IDLE)
        ownGallito = gallito
        return gallito
    }

    // Puts [gallito] on the stage in place of the one there: without his disc, as big as the perch says, over the card.
    private fun showGallito(gallito: GallitoView) {
        if (gallito === shownGallito) {
            return
        }
        val old = shownGallito
        if (old != null) {
            removeView(old)
        }
        if (perch == null) {
            return
        }
        gallito.onStage = true
        // The stage's one Gallito (GallitoLayer) draws him: this view only shows which mood and where (held). A new
        // mood asks the layer to draw again (needed with "Remove animations", when nothing else moves).
        gallito.held = true
        gallito.onShown = { redrawLayer() }
        val disc = perch.sizeDp * dp
        val params = LayoutParams((STAGE_WIDTH * disc).toInt(), (STAGE_HEIGHT * disc).toInt())
        gallito.outlineProvider = null
        gallito.elevation = cardElevation + dp
        addView(gallito, params)
        shownGallito = gallito
    }

    // Asks Gallito's layer to draw again.
    private fun redrawLayer() {
        val layer = rootView.findViewById<View>(R.id.gallito_layer)
        if (layer != null) {
            layer.invalidate()
        }
    }

    // Gallito's middle on the card's top edge, in this frame's pixels, for a card [cardLeft] pixels from the left and
    // [cardWidth] wide.
    private fun perchMiddle(cardLeft: Int, cardWidth: Int): Float {
        if (perch == null) {
            return 0f
        }
        return cardLeft + cardWidth * perch.x
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (perch == null) {
            return
        }
        // Gallito: his middle at the perch, his feet on the card's top edge.
        val disc = perch.sizeDp * dp
        val middle = perchMiddle(card.left, card.width)
        val feet = card.top.toFloat()
        val gallito = shownGallito
        if (gallito != null) {
            val gallitoLeft = (middle - gallito.measuredWidth / 2f).toInt()
            val gallitoTop = (feet - STAGE_FEET * disc).toInt()
            gallito.layout(gallitoLeft, gallitoTop, gallitoLeft + gallito.measuredWidth,
                gallitoTop + gallito.measuredHeight)
        }
    }
}
