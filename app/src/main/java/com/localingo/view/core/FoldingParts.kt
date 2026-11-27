package com.localingo.view.core

// FoldingParts.kt
//
// What this file does: it folds the extra parts of a screen when the screen's card is too short for all of it. A layout marks a part that may fold
// with a tag element, fold_hide or fold_more, whose value is the order in which the parts fold (1 first). A fold_hide
// part only hides (an extra such as Today's shortcuts, which live one tap away on another tab); a fold_more part hides
// from the card and the page's chip "More" (ui_more_key.xml, marked fold_more_key) shows instead, which opens the
// folded parts in a sheet. Where the card has room, nothing
// folds, and parts folded before come back, the last folded first.
//
// The parts fold by their visibility, the way FoldingList hides a list's entries: a part this class hid is GONE, and
// it remembers the part's height (with its margins) from when it was hidden, so it can tell whether the part fits again
// without showing it first. So that the screen and this class never fight over one view's visibility, the mark goes on
// a view the screen never shows or hides itself: a plain FrameLayout around the part when the screen does (Today's
// shortcuts), or the part itself when it is fixed (Today's hint room). The chip "More" costs its own height while it
// shows, and that is counted when a part folds or comes back.
//
// How it fits: CardZoom makes one FoldingParts per card and, while it measures the screen, asks it to find the marked
// parts, to fold some by a number of pixels, or to show parts again within the room there is; MoreSheet gives the
// parts it showed back with takeBack. The marks are the ids fold_hide, fold_more and fold_more_key of ids.xml.

import android.view.View
import android.view.ViewGroup
import com.localingo.R

/** One part that may fold: the [view], its [order] (1 folds first) and whether it goes to the "More" sheet ([more]). */
class FoldingPart(val view: View, val order: Int, val more: Boolean)

/** The foldable parts of one card's screen, and which of them this class has hidden. */
class FoldingParts {

    // The parts this class hid, in the order they were hidden, with each one's height (and margins) at that time, and
    // which of them belong in the "More" sheet.
    private val hidden: MutableList<View> = ArrayList()
    private val hiddenHeights: MutableMap<View, Int> = HashMap()
    private val hiddenMore: MutableSet<View> = HashSet()

    /** The page's chip "More" (null when the page has none), found by find. */
    var moreKey: View? = null
        private set

    /**
     * The marked parts under [screen], sorted by their order (the first to fold first), and the page's chip "More". A
     * part the screen hid itself is left out; a part this class hid is kept, since it may come back.
     */
    fun find(screen: View): List<FoldingPart> {
        val parts = ArrayList<FoldingPart>()
        collect(screen, parts)
        parts.sortBy({ part -> part.order })
        moreKey = findKey(screen)
        return parts
    }

    // Puts the marked parts under [view] into [parts]. A view the screen hid (and this class did not) is skipped with
    // everything in it.
    private fun collect(view: View, parts: MutableList<FoldingPart>) {
        val hiddenByUs = hidden.contains(view)
        if (view.visibility != View.VISIBLE && !hiddenByUs) {
            return
        }
        val hideMark = view.getTag(R.id.fold_hide)
        val moreMark = view.getTag(R.id.fold_more)
        if (hideMark != null) {
            parts.add(FoldingPart(view, orderOf(hideMark), false))
            return
        }
        if (moreMark != null) {
            parts.add(FoldingPart(view, orderOf(moreMark), true))
            return
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                collect(view.getChildAt(index), parts)
            }
        }
    }

    // The view under [view] marked fold_more_key (shown or not, since this class shows and hides it), or null. A
    // screen may hold several pages, each with its chip: only a chip on the page shown counts, so a hidden part of the
    // screen is skipped.
    private fun findKey(view: View): View? {
        if (view.getTag(R.id.fold_more_key) != null) {
            return view
        }
        if (view.visibility != View.VISIBLE) {
            return null
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                val found = findKey(view.getChildAt(index))
                if (found != null) {
                    return found
                }
            }
        }
        return null
    }

    // The order written in a mark (its value, a number as text), or a large number when it cannot be read.
    private fun orderOf(mark: Any): Int {
        val text = mark.toString()
        val number = text.toIntOrNull()
        if (number == null) {
            return 1000
        }
        return number
    }

    /**
     * Forgets the parts this class hid that the screen has shown again itself (after a new state) or that are no
     * longer among [parts] (a part shown in the "More" sheet is not on the page), and hides the chip "More" when no
     * part of the sheet is folded any more. Called before the card decides anything.
     */
    fun settle(parts: List<FoldingPart>) {
        val stillThere = HashSet<View>()
        for (part in parts) {
            stillThere.add(part.view)
        }
        val forget = ArrayList<View>()
        for (view in hidden) {
            if (!stillThere.contains(view) || view.visibility == View.VISIBLE) {
                forget.add(view)
            }
        }
        for (view in forget) {
            hidden.remove(view)
            hiddenHeights.remove(view)
            hiddenMore.remove(view)
        }
        val key = moreKey
        if (key != null && hiddenMore.isEmpty() && key.visibility == View.VISIBLE) {
            key.visibility = View.GONE
        }
    }

    /**
     * The pixels the page would change by if every folded part were shown again: the parts' heights, less the chip
     * "More", which would go.
     */
    fun hiddenHeight(): Int {
        var total = 0
        for (view in hidden) {
            val height = hiddenHeights[view]
            if (height != null) {
                total = total + height
            }
        }
        val key = moreKey
        if (key != null && key.visibility == View.VISIBLE) {
            total = total - heightWithMargins(key)
        }
        return total
    }

    /** True when this class has hidden at least one part. */
    val folded: Boolean
        get() {
            return hidden.isNotEmpty()
        }

    /** The parts this class hid that belong in the "More" sheet, in the order of the page (top first). */
    fun hiddenMoreParts(parts: List<FoldingPart>): List<View> {
        val more = ArrayList<View>()
        for (part in parts) {
            if (part.more && hiddenMore.contains(part.view)) {
                more.add(part.view)
            }
        }
        return more
    }

    /** The height (with its margins) [view] had when this class hid it, or 0. */
    fun heightOf(view: View): Int {
        val height = hiddenHeights[view]
        if (height == null) {
            return 0
        }
        return height
    }

    /**
     * Hides parts in their order, the ones still shown, until about [need] pixels are saved. The first part of the
     * "More" sheet to fold shows the chip "More", whose height counts against the pixels saved. Gives back the pixels
     * saved (0 when nothing more can fold).
     */
    fun foldBy(parts: List<FoldingPart>, need: Int): Int {
        var saved = 0
        for (part in parts) {
            if (saved >= need) {
                break
            }
            val view = part.view
            if (hidden.contains(view) || view.visibility != View.VISIBLE) {
                continue
            }
            val height = heightWithMargins(view)
            hidden.add(view)
            hiddenHeights[view] = height
            view.visibility = View.GONE
            saved = saved + height
            if (part.more) {
                hiddenMore.add(view)
                saved = saved - showKey()
            }
        }
        return saved
    }

    /**
     * Shows parts again, the last hidden first, while each one fits in [room] pixels (the last part of the "More" sheet
     * to come back also gives back the chip's room). Gives back the pixels the parts shown again take.
     */
    fun unfoldWithin(room: Int): Int {
        var used = 0
        while (hidden.isNotEmpty()) {
            val view = hidden[hidden.size - 1]
            var height = heightOf(view)
            // The last part of the sheet to come back takes the chip "More" away with it.
            val lastOfSheet = hiddenMore.size == 1 && hiddenMore.contains(view)
            val key = moreKey
            if (lastOfSheet && key != null && key.visibility == View.VISIBLE) {
                height = height - heightWithMargins(key)
            }
            if (used + height > room) {
                break
            }
            hidden.removeAt(hidden.size - 1)
            hiddenHeights.remove(view)
            hiddenMore.remove(view)
            view.visibility = View.VISIBLE
            if (lastOfSheet && key != null) {
                key.visibility = View.GONE
            }
            used = used + height
        }
        return used
    }

    /**
     * Takes back [view], a part of the "More" sheet that the sheet gave back to the page (still folded, GONE), with
     * the [height] it had when it folded, so it can come back when there is room.
     */
    fun takeBack(view: View, height: Int) {
        if (hidden.contains(view)) {
            return
        }
        view.visibility = View.GONE
        hidden.add(view)
        hiddenHeights[view] = height
        hiddenMore.add(view)
        showKey()
    }

    // Shows the chip "More" when it is hidden; gives back the pixels it now takes (0 when it was shown already or the
    // page has none).
    private fun showKey(): Int {
        val key = moreKey
        if (key == null || key.visibility == View.VISIBLE) {
            return 0
        }
        key.visibility = View.VISIBLE
        // It was not measured while hidden: it is measured now, as wide as it wants to be.
        key.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        return heightWithMargins(key)
    }

    // The height [view] takes in its parent: its measured height and its top and bottom margins.
    private fun heightWithMargins(view: View): Int {
        var height = view.measuredHeight
        val params = view.layoutParams
        if (params is ViewGroup.MarginLayoutParams) {
            height = height + params.topMargin + params.bottomMargin
        }
        return height
    }
}
