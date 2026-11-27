package com.localingo.view.ui

// TileGrid.kt
//
// What this file does: it lays tiles out two to a row. Both tiles of a row are as wide as each other and as tall as the taller
// one, with a small gap between them and between rows. A tile that is gone takes no place; the last tile of an odd
// number stands alone at the start of its row, as wide as the others. When a word of a tile's title does not fit half
// the width even with the icon above it (TileHead.wordCut: "aprendiendo" in Spanish), the grid puts one tile in each
// row, the whole width, so no word is broken and no text gets smaller (the language walk); a taller grid
// only makes its page turn sooner.
//
// How it fits: settings_screen.xml and mydata_screen.xml put their group tiles (row_settings_group.xml) in it; the
// screens fill the tiles as before.

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import com.localingo.R

/**
 * A grid of tiles, two to a row, or one to a row when a word of a title needs the whole width. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the
 * attributes of a layout).
 */
class TileGrid @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs) {

    // The space between the two tiles of a row, and between rows.
    private val gap: Int = resources.getDimensionPixelSize(R.dimen.gap_s)

    // How many tiles stand in a row at the last measure: two, or one when a title's word needs the whole width.
    private var perRow: Int = 2

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        // Two tiles to a row, as designed; one to a row when a word of a title does not fit half the width.
        perRow = 2
        var height = measureRows(width, 2)
        if (someWordCut()) {
            perRow = 1
            height = measureRows(width, 1)
        }
        setMeasuredDimension(width, height)
    }

    // Measures the shown tiles [count] to a row (1 or 2) in the [width], and gives back the grid's height.
    private fun measureRows(width: Int, count: Int): Int {
        var tileWidth = width - paddingLeft - paddingRight
        if (count == 2) {
            tileWidth = (tileWidth - gap) / 2
        }
        val tiles = shownTiles()
        var height = paddingTop + paddingBottom
        var index = 0
        while (index < tiles.size) {
            // A row: one or two tiles, measured at the tile width, then both as tall as the taller.
            val first = tiles[index]
            var second: View? = null
            if (count == 2 && index + 1 < tiles.size) {
                second = tiles[index + 1]
            }
            val loose = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            val across = MeasureSpec.makeMeasureSpec(tileWidth, MeasureSpec.EXACTLY)
            first.measure(across, loose)
            var rowHeight = first.measuredHeight
            if (second != null) {
                second.measure(across, loose)
                if (second.measuredHeight > rowHeight) {
                    rowHeight = second.measuredHeight
                }
            }
            val tall = MeasureSpec.makeMeasureSpec(rowHeight, MeasureSpec.EXACTLY)
            first.measure(across, tall)
            if (second != null) {
                second.measure(across, tall)
            }
            if (index > 0) {
                height = height + gap
            }
            height = height + rowHeight
            index = index + count
        }
        return height
    }

    // True when a shown tile's title, as just measured, has a word too long for the tile (TileHead.wordCut).
    private fun someWordCut(): Boolean {
        for (tile in shownTiles()) {
            val head = headOf(tile)
            if (head != null && head.wordCut) {
                return true
            }
        }
        return false
    }

    // The TileHead in [view] (the tile itself or a view inside it), or null when it has none.
    private fun headOf(view: View): TileHead? {
        if (view is TileHead) {
            return view
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                val inside = headOf(view.getChildAt(index))
                if (inside != null) {
                    return inside
                }
            }
        }
        return null
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val tiles = shownTiles()
        var y = paddingTop
        var index = 0
        while (index < tiles.size) {
            val first = tiles[index]
            first.layout(paddingLeft, y, paddingLeft + first.measuredWidth, y + first.measuredHeight)
            if (perRow == 2 && index + 1 < tiles.size) {
                val second = tiles[index + 1]
                val x = paddingLeft + first.measuredWidth + gap
                second.layout(x, y, x + second.measuredWidth, y + second.measuredHeight)
            }
            y = y + first.measuredHeight + gap
            index = index + perRow
        }
    }

    // The tiles that are not gone, in their order.
    private fun shownTiles(): List<View> {
        val tiles = ArrayList<View>()
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child.visibility != View.GONE) {
                tiles.add(child)
            }
        }
        return tiles
    }

    override fun generateLayoutParams(attrs: AttributeSet): ViewGroup.LayoutParams {
        return MarginLayoutParams(context, attrs)
    }

    override fun generateDefaultLayoutParams(): ViewGroup.LayoutParams {
        return MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun checkLayoutParams(params: ViewGroup.LayoutParams): Boolean {
        return params is MarginLayoutParams
    }

    override fun generateLayoutParams(params: ViewGroup.LayoutParams): ViewGroup.LayoutParams {
        return MarginLayoutParams(params)
    }
}
