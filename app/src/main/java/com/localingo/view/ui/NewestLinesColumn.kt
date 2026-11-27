package com.localingo.view.ui

// NewestLinesColumn.kt
//
// What this file does: it shows the newest part of a chat without scrolling. It holds one column (its only child), whose first child is the talk so far, oldest line
// first. The column stands on the bottom of this view: when it is taller than the room, its top (the oldest lines) is
// cut off and fades out softly, so the newest lines and the learner's turn are always in view. A line of text is
// shown whole or not at all: one the top edge would cut in two is not drawn (the final walk: the
// practice's top line showed only its lower half under the header). A card the learner needs ("Try saying") is never
// left out: when the edge cuts one, it shows cut and faded, as before. The learner sees every line in "Whole
// conversation".
//
// When a card asks how tall it wants to be (CardZoom measures with no limit), it asks only for the room of the newest
// line and everything after it, since the older lines may go out of view.
//
// How it fits: practice_screen.xml puts the practice's chat, the line the learner answers and "Try saying" in it;
// PracticeScreen.kt fills them as before. Being a FrameLayout, it clips what is above its top.

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.localingo.R

/** A view that shows the bottom of its one child column, the newest lines in view. */
class NewestLinesColumn @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    init {
        // The cut-off top fades out over a short distance (the view's own fading edge, drawn by Android).
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(resources.getDimensionPixelSize(R.dimen.gap_xxl))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        if (childCount == 0) {
            setMeasuredDimension(width, paddingTop + paddingBottom)
            return
        }
        // The column is as tall as it wants to be, at this view's width.
        val column = getChildAt(0)
        val innerWidth = width - paddingLeft - paddingRight
        column.measure(
            MeasureSpec.makeMeasureSpec(innerWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        val columnHeight = column.measuredHeight
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        val size = MeasureSpec.getSize(heightMeasureSpec)
        var height: Int
        if (mode == MeasureSpec.EXACTLY) {
            height = size
        } else {
            // Asked how tall it wants to be: the room of the newest line and what comes after it.
            height = paddingTop + paddingBottom + columnHeight - olderLinesHeight(column)
            if (mode == MeasureSpec.AT_MOST && height > size) {
                height = size
            }
        }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        if (childCount == 0) {
            return
        }
        // The column stands on the bottom; what does not fit goes out of view at the top.
        val column = getChildAt(0)
        val columnBottom = height - paddingBottom
        val columnTop = columnBottom - column.measuredHeight
        column.layout(paddingLeft, columnTop, paddingLeft + column.measuredWidth, columnBottom)
    }

    /**
     * Draws the column ([canvas] is this view's), but nothing above the first line that is whole in view: a line of
     * text the top edge cuts is left out instead of shown in half.
     */
    override fun dispatchDraw(canvas: Canvas) {
        val firstWhole = firstWholeLineTop()
        if (firstWhole <= paddingTop) {
            super.dispatchDraw(canvas)
            return
        }
        canvas.save()
        canvas.clipRect(0, firstWhole, width, height)
        super.dispatchDraw(canvas)
        canvas.restore()
    }

    // The top (this view's pixels) of the first line that is whole below this view's top padding: the talk's lines,
    // then the column's other parts, top to bottom. Only a line of the talk or a line of text (a TextView) may be left
    // out; when the edge cuts anything else (a card), nothing is left out. Gives back paddingTop when nothing is cut.
    private fun firstWholeLineTop(): Int {
        if (childCount == 0) {
            return paddingTop
        }
        val column = getChildAt(0)
        if (column.top >= paddingTop || column !is ViewGroup) {
            return paddingTop
        }
        for (index in 0 until column.childCount) {
            val part = column.getChildAt(index)
            if (part.visibility != View.VISIBLE) {
                continue
            }
            // The talk counts line by line; every other part as one.
            if (index == 0 && part is ViewGroup) {
                for (lineIndex in 0 until part.childCount) {
                    val line = part.getChildAt(lineIndex)
                    if (line.visibility != View.VISIBLE) {
                        continue
                    }
                    val lineTop = column.top + part.top + line.top
                    if (lineTop >= paddingTop) {
                        return lineTop
                    }
                }
                continue
            }
            val partTop = column.top + part.top
            if (partTop >= paddingTop) {
                return partTop
            }
            // A part the edge cuts that is not a line of text (a card): it shows cut, as before.
            val partBottom = column.top + part.bottom
            if (partBottom > paddingTop && part !is TextView) {
                return paddingTop
            }
        }
        return paddingTop
    }

    // How tall the talk's lines are, all but the newest one: the first child of [column] is the talk, oldest first.
    private fun olderLinesHeight(column: View): Int {
        if (column !is ViewGroup || column.childCount == 0) {
            return 0
        }
        val talk = column.getChildAt(0)
        if (talk !is ViewGroup || talk.visibility != View.VISIBLE) {
            return 0
        }
        var total = 0
        var shownLines = 0
        var index = talk.childCount - 1
        while (index >= 0) {
            val line = talk.getChildAt(index)
            if (line.visibility == View.VISIBLE) {
                shownLines = shownLines + 1
                // The newest line counts as needed room; the older ones may go out of view.
                if (shownLines > 1) {
                    total = total + line.measuredHeight + marginsOf(line)
                }
            }
            index = index - 1
        }
        return total
    }

    // The top and bottom margins of [view] in its parent.
    private fun marginsOf(view: View): Int {
        val params = view.layoutParams
        if (params is MarginLayoutParams) {
            return params.topMargin + params.bottomMargin
        }
        return 0
    }

    /** The top fades only while the oldest lines are cut off there. */
    override fun getTopFadingEdgeStrength(): Float {
        if (childCount == 0) {
            return 0f
        }
        if (getChildAt(0).top < paddingTop) {
            return 1f
        }
        return 0f
    }

    /** The bottom never fades: the learner's turn is always whole. */
    override fun getBottomFadingEdgeStrength(): Float {
        return 0f
    }
}
