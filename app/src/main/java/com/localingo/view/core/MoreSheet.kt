package com.localingo.view.core

// MoreSheet.kt
//
// What this file does: it is the sheet "More": it shows the parts of a page that folded because the page's card was
// too short, such as the check-in's
// example and suggestions or the done page's rating. The parts are the page's own views: they move into the sheet
// while it is open, so they keep working (a tap on a suggestion still puts it in the box), and go back to their places
// in the page, still folded, when it closes. A tap on anything tappable in the sheet (but a text box) closes it, so the
// learner sees what the tap did on the page.
//
// How it fits: CardZoom opens it from the page's chip "More" (ui_more_key.xml) with the parts FoldingParts folded, and
// gives them back to FoldingParts (takeBack) when it closes. Its layout is ui_more_sheet.xml; it looks like the other
// sheets (Theme.Localingo.Sheet, fixed to the bottom of the window).

import android.app.Dialog
import android.content.Context
import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import com.localingo.R

// Where one part was in its page before it moved into the sheet: its [parent], its [index] there, its [params] and
// the [height] it had when it folded.
private class Place(val view: View, val parent: ViewGroup, val index: Int, val params: ViewGroup.LayoutParams,
    val height: Int)

/** The sheet of a page's folded parts, over [context]'s window. */
class MoreSheet(private val context: Context) {

    /**
     * Opens the sheet with [parts] (views of the page, folded and GONE), each with the height [heightOf] gives. When
     * it closes, each part is back in its place, GONE, and [onReturned] is called for it with its height.
     */
    fun show(parts: List<View>, heightOf: (View) -> Int, onReturned: (View, Int) -> Unit) {
        if (parts.isEmpty()) {
            return
        }
        val sheet = TapClosesDialog(context)
        sheet.setContentView(R.layout.ui_more_sheet)
        val holder = sheet.findViewById<LinearLayout>(R.id.more_sheet_parts)
        sheet.findViewById<View>(R.id.more_sheet_close).setOnClickListener({ sheet.dismiss() })
        sheet.parts = holder

        // Each part leaves its page for the sheet; where it was is kept, in the order the parts left.
        val places = ArrayList<Place>()
        val gap = context.resources.getDimensionPixelSize(R.dimen.gap_s)
        for (view in parts) {
            val parent = view.parent
            if (parent !is ViewGroup) {
                continue
            }
            val index = parent.indexOfChild(view)
            places.add(Place(view, parent, index, view.layoutParams, heightOf(view)))
            parent.removeView(view)
            val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT)
            params.topMargin = gap
            view.visibility = View.VISIBLE
            holder.addView(view, params)
        }

        // When it closes the parts go back, the last to leave first, so every index is right again.
        sheet.setOnDismissListener({
            var index = places.size - 1
            while (index >= 0) {
                val place = places[index]
                holder.removeView(place.view)
                place.view.visibility = View.GONE
                var at = place.index
                if (at > place.parent.childCount) {
                    at = place.parent.childCount
                }
                place.parent.addView(place.view, at, place.params)
                onReturned(place.view, place.height)
                index = index - 1
            }
        })

        // Fixed to the bottom, as wide as the window.
        val window = sheet.window
        if (window != null) {
            window.setGravity(Gravity.BOTTOM)
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        sheet.show()
    }
}

// The sheet's dialog: a tap that ends on something tappable among the parts closes it, once the tap is done.
private class TapClosesDialog(context: Context) : Dialog(context, R.style.Theme_Localingo_Sheet) {

    // The holder of the parts in the sheet.
    var parts: ViewGroup? = null

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val used = super.dispatchTouchEvent(event)
        val holder = parts
        if (event.actionMasked == MotionEvent.ACTION_UP && holder != null) {
            if (onTappable(holder, event.rawX.toInt(), event.rawY.toInt())) {
                // After the tap has done its work.
                holder.post({ dismiss() })
            }
        }
        return used
    }

    // True when the point [x], [y] (on the screen) is on a shown, usable, tappable view under [view].
    private fun onTappable(view: View, x: Int, y: Int): Boolean {
        if (view.visibility != View.VISIBLE) {
            return false
        }
        // A text box is for typing in: a tap on it keeps the sheet open.
        if (view is EditText) {
            return false
        }
        if (view.isEnabled && view.isClickable) {
            val at = IntArray(2)
            view.getLocationOnScreen(at)
            val box = Rect(at[0], at[1], at[0] + view.width, at[1] + view.height)
            if (box.contains(x, y)) {
                return true
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                if (onTappable(view.getChildAt(index), x, y)) {
                    return true
                }
            }
        }
        return false
    }
}
