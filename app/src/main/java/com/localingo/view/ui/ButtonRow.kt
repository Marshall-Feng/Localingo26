package com.localingo.view.ui

// ButtonRow.kt
//
// What this file does: it is a row of buttons that shares its width equally while every label fits on one line in its
// share, and turns into a column (each button as wide as the row) when one does not: in Spanish or Chinese, with large
// text, or in a narrow window. It replaces a horizontal row of weighted buttons that would cut or wrap a word. A single
// visible button is as wide as the row. Buttons of one row have the same height. A button that is gone takes no room.
//
// How it fits: the pages' layouts put their buttons in a ButtonRow; SpeechPackBox has one.

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import com.localingo.R
import kotlin.math.max

/**
 * A row of buttons that stacks when a label does not fit. "@JvmOverloads" makes the two constructors Android uses
 * (with and without [attrs], the attributes of a layout).
 */
class ButtonRow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs) {

    // The space between buttons, side by side or one above the other.
    private val gap: Int = resources.getDimensionPixelSize(R.dimen.gap_s)

    // True when the last measure decided that the labels do not fit side by side.
    private var stacked: Boolean = false

    // The row decides the size of its children, so a child's own width and height are not read: a layout does not have
    // to give them.
    override fun generateDefaultLayoutParams(): LayoutParams {
        return LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
    }

    override fun generateLayoutParams(attrs: AttributeSet): LayoutParams {
        return generateDefaultLayoutParams()
    }

    override fun generateLayoutParams(p: LayoutParams): LayoutParams {
        return generateDefaultLayoutParams()
    }

    override fun checkLayoutParams(p: LayoutParams): Boolean {
        return true
    }

    // The children that take room (not gone), in order.
    private fun visibleChildren(): List<View> {
        val visible = ArrayList<View>()
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child.visibility != View.GONE) {
                visible.add(child)
            }
        }
        return visible
    }

    // Decides side by side or stacked from the natural width of every label, then measures the children for that.
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec) - paddingStart - paddingEnd
        val children = visibleChildren()
        if (children.isEmpty()) {
            setMeasuredDimension(
                resolveSize(paddingStart + paddingEnd, widthSpec),
                resolveSize(paddingTop + paddingBottom, heightSpec),
            )
            return
        }
        val share = (width - gap * (children.size - 1)) / children.size
        // A button's natural width is its width with all its words on one line ("UNSPECIFIED": as wide as it wants).
        // The first one that is wider than its share decides: the row is stacked (the buttons after it are not
        // measured this way).
        stacked = false
        if (children.size > 1) {
            for (child in children) {
                child.measure(
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                )
                if (child.measuredWidth > share) {
                    stacked = true
                    break
                }
            }
        }
        val height: Int
        if (stacked) {
            // One above the other, each as wide as the row.
            var total = 0
            for (child in children) {
                child.measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                )
                total += child.measuredHeight
            }
            height = total + gap * (children.size - 1)
        } else {
            // Side by side, each its share; then all at the height of the tallest.
            var tallest = 0
            for (child in children) {
                child.measure(
                    MeasureSpec.makeMeasureSpec(share, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                )
                tallest = max(tallest, child.measuredHeight)
            }
            for (child in children) {
                child.measure(
                    MeasureSpec.makeMeasureSpec(share, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(tallest, MeasureSpec.EXACTLY),
                )
            }
            height = tallest
        }
        setMeasuredDimension(
            resolveSize(width + paddingStart + paddingEnd, widthSpec),
            resolveSize(height + paddingTop + paddingBottom, heightSpec),
        )
    }

    // Puts the children one after the other from the start side (the left, or the right in a language written from
    // right to left), or one under the other.
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val total = r - l
        var x = paddingStart
        var y = paddingTop
        for (child in visibleChildren()) {
            if (stacked) {
                child.layout(paddingStart, y, paddingStart + child.measuredWidth, y + child.measuredHeight)
                y += child.measuredHeight + gap
            } else {
                var left = x
                if (rtl) {
                    left = total - x - child.measuredWidth
                }
                child.layout(left, paddingTop, left + child.measuredWidth, paddingTop + child.measuredHeight)
                x += child.measuredWidth + gap
            }
        }
    }
}
