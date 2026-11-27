package com.localingo.view.core

// CardZoom.kt
//
// What this file does: it is the card that holds one screen on the living stage, and it makes the screen fit the card
// without scrolling. The screen is laid out narrower or
// wider and then drawn larger or smaller, so its words, its buttons and its pictures change size together and keep
// their places. In this order, it:
// - draws the whole screen at the largest of 100, 110, 120, 130 and 145 % at which it fits (as approved);
// - on a phone shorter than the one the stage was approved on, draws the whole screen at 90 % when that fits, and keeps every tappable part's touch area at least 48 dp (TouchStretch.kt);
// - folds the screen's extra parts, the ones its layout marks (FoldingParts.kt: Today's shortcuts, an AI page's
// helpers, which then open from the page's chip "More" in a sheet, MoreSheet.kt), and its long lists (FoldingList.kt:
// what fits, then "See all"), at 100 %, or at 90 % on a short phone;
// - turns what still does not fit into pages, and shows an open list's entries in pages (FoldingList.pageInto).
// A screen with something folded is not drawn larger than 100 %, nor larger than lets every text its layout marks
// keep_whole fit on its line (a theme's name on the Look page: drawn larger, the screen is laid out narrower).
//
// The card's look is the style work's StageCard (bg_stage_card: the cream page as a tile on a sand ledge, with a soft
// warm shadow). The screen is laid out above the ledge, so the ledge always shows.
//
// How it fits: ScreenHost makes one CardZoom per screen and puts the screen's root in it; StageFrame stands Gallito on
// its top edge. Android passes taps and the screen reader's frames through the drawing by itself; on a card drawn at
// 90 % a tap just beside a small key is passed to that key (TouchStretch).

import android.content.Context
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.localingo.R

// The sizes tried, from the normal one up.
private val ZOOMS: FloatArray = floatArrayOf(1.0f, 1.1f, 1.2f, 1.3f, 1.45f)

// The smaller size a card may use on a short phone.
private const val SHORT_PHONE_ZOOM: Float = 0.9f

/** The card of one screen, which holds the screen's root as its only child. [context] is the window's. */
class CardZoom(context: Context) : FrameLayout(context, null, 0, R.style.StageCard) {

    // The height of the card's sand ledge at its bottom, which the screen leaves free.
    private val ledge: Int = resources.getDimensionPixelSize(R.dimen.stage_card_ledge)

    // The index in ZOOMS of the size used at the last measure: the next measure starts from it (a screen that changes
    // a little usually keeps its size, so few tries are needed).
    private var chosen: Int = 0

    // The screen's extra parts that fold on a short card, and which of them are folded now.
    private val parts: FoldingParts = FoldingParts()

    // Finds the key a tap just beside belongs to, on a card drawn smaller than 100 %.
    private val stretch: TouchStretch = TouchStretch(resources.getDimensionPixelSize(R.dimen.size_touch))

    // How far the touch that is going on now is moved onto a key (null: it is not moved).
    private var touchShift: PointF? = null

    // The foldable parts found at the last measure, and the chip "More" that was given its tap.
    private var lastParts: List<FoldingPart> = ArrayList()
    private var wiredKey: View? = null

    /** The size the screen is drawn at now: 1 is 100 %. */
    var zoom: Float = 1f
        private set

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val cardHeight = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, cardHeight)
        // The screen's room: the card above its ledge.
        var height = cardHeight - ledge
        if (height < 0) {
            height = 0
        }
        if (childCount == 0) {
            return
        }
        val screen = getChildAt(0)
        // Before the card has a size there is nothing to fit.
        if (width == 0 || height == 0) {
            screen.measure(widthMeasureSpec, heightMeasureSpec)
            return
        }

        // Every column shows all its parts while the card decides (a column left paging from the last time would make
        // the screen look shorter than it is); the columns page again at the end if they must.
        val columns = ArrayList<PagedColumn>()
        findColumns(screen, columns)
        for (column in columns) {
            if (column.stopPaging()) {
                measureAgain(column)
            }
        }

        // The long lists put their buttons back after a new state, and the foldable parts are found.
        val lists = ArrayList<FoldingList>()
        findLists(screen, lists)
        for (list in lists) {
            list.settle()
        }
        val found = parts.find(screen)
        parts.settle(found)
        lastParts = found
        // The page's chip "More" opens the sheet of the folded parts.
        val key = parts.moreKey
        if (key != null && key !== wiredKey) {
            key.setOnClickListener({ openMore() })
            wiredKey = key
        }

        // How tall the screen is at 100 % as it is now, and with every folded part shown again.
        val natural = naturalHeight(screen, width)
        val whole = natural + parts.hiddenHeight()
        val shortPhone = StageGeometry.isShortPhone(resources)

        var smaller = false
        if (whole <= height) {
            // Everything fits at 100 %: the folded parts come back, then the lists show what has room.
            parts.unfoldWithin(height - natural)
            if (lists.isNotEmpty()) {
                fitLists(screen, width, height, lists)
            }
        } else if (shortPhone && whole * SHORT_PHONE_ZOOM <= height) {
            // On a short phone everything fits at 90 %: the folded parts come back and the screen is drawn smaller.
            parts.unfoldWithin(whole)
            smaller = true
            if (lists.isNotEmpty()) {
                fitLists(screen, innerSize(width, SHORT_PHONE_ZOOM), innerSize(height, SHORT_PHONE_ZOOM), lists)
            }
        } else {
            // Too tall even then: the parts fold in their order (or come back within the room left), then the lists.
            if (natural > height) {
                parts.foldBy(found, natural - height)
            } else {
                parts.unfoldWithin(height - natural)
            }
            if (lists.isNotEmpty()) {
                fitLists(screen, width, height, lists)
            }
            // On a short phone what still does not fit at 100 % is drawn at 90 %.
            if (shortPhone && naturalHeight(screen, width) > height) {
                smaller = true
            }
        }

        // The size to draw at: 90 %, or 100 % with something folded, or the largest that fits.
        var somethingFolded = parts.folded
        for (list in lists) {
            if (list.folded || list.expanded) {
                somethingFolded = true
            }
        }
        if (smaller) {
            chosen = 0
            zoom = SHORT_PHONE_ZOOM
        } else if (somethingFolded) {
            chosen = 0
            zoom = ZOOMS[0]
        } else {
            chosen = largestFitting(screen, width, height)
            zoom = ZOOMS[chosen]
        }

        // An open list ("See all") shows the entries that fit in the card, in pages (FoldingList.pageInto).
        val innerWidth = innerSize(width, zoom)
        val innerHeight = innerSize(height, zoom)
        for (list in lists) {
            if (list.expanded) {
                val withList = naturalHeight(screen, innerWidth)
                list.pageInto(list.measuredHeight + innerHeight - withList)
            }
        }

        // What still does not fit turns pages instead of scrolling: a column of the screen (PagedColumn) shows the
        // parts that fit and the keys that turn the page. The innermost column whose every part fits on a page pages
        // (the rows of an open group of Settings, not the group as one part of the outer column). When no column can
        // (a single part, with the pinned controls, is taller than a page), nothing pages: keys would only take room.
        if (columns.isNotEmpty()) {
            val still = naturalHeight(screen, innerWidth)
            if (still > innerHeight) {
                val overflow = still - innerHeight
                val smallest = resources.getDimensionPixelSize(R.dimen.size_touch)
                val keysRoom = smallest + resources.getDimensionPixelSize(R.dimen.gap_s)
                var chosenColumn: PagedColumn? = null
                for (column in columns) {
                    val pageRoom = column.measuredHeight - overflow
                    // A page holds the column's own padding too (a card's is 36 dp), around its tallest part and the
                    // keys; without it a tall last row pushed the card's keys under the controls below the card.
                    val smallestPage = column.tallestPart() + column.paddingTop + column.paddingBottom + keysRoom
                    if (pageRoom >= smallest && smallestPage <= pageRoom) {
                        chosenColumn = column
                    }
                }
                if (chosenColumn != null) {
                    if (chosenColumn.pageTo(chosenColumn.measuredHeight - overflow)) {
                        measureAgain(chosenColumn)
                    }
                }
            }
        }

        // The screen is laid out on the card's size divided by the zoom, and drawn at the zoom from its top left corner.
        screen.measure(
            MeasureSpec.makeMeasureSpec(innerWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(innerHeight, MeasureSpec.EXACTLY),
        )
        screen.pivotX = 0f
        screen.pivotY = 0f
        screen.scaleX = zoom
        screen.scaleY = zoom
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        if (childCount == 0) {
            return
        }
        val screen = getChildAt(0)
        screen.layout(0, 0, screen.measuredWidth, screen.measuredHeight)
    }

    /**
     * Passes [event] to the screen. On a card drawn smaller than 100 %, a touch that starts just beside a small key (in
     * the 48 dp around it, but outside its drawing) is moved onto that key for the whole gesture, so every tappable part
     * keeps a 48 dp touch area. Gives back true when the screen used the touch.
     */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (zoom >= 1f || childCount == 0) {
            return super.dispatchTouchEvent(event)
        }
        // A new touch: is it just beside a key?
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touchShift = stretch.shiftFor(getChildAt(0), event.x, event.y, zoom)
        }
        val shift = touchShift
        if (shift == null) {
            return super.dispatchTouchEvent(event)
        }
        // The touch is moved onto the key, passed on, and moved back (the event object is Android's, not ours).
        event.offsetLocation(shift.x, shift.y)
        val used = super.dispatchTouchEvent(event)
        event.offsetLocation(-shift.x, -shift.y)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            touchShift = null
        }
        return used
    }

    // Opens the sheet "More" with the parts of the page folded now; when it closes they come back to the page, still
    // folded, and the card fits the page again.
    private fun openMore() {
        val folded = parts.hiddenMoreParts(lastParts)
        val sheet = MoreSheet(context)
        sheet.show(folded, { view -> parts.heightOf(view) }, { view, height ->
            parts.takeBack(view, height)
            requestLayout()
        })
    }

    // The size in the screen's own pixels of [size] card pixels, when the screen is drawn at [zoom].
    private fun innerSize(size: Int, zoom: Float): Int {
        return (size / zoom).toInt()
    }

    // How tall [screen] wants to be at 100 % on a card [width] pixels wide (the scrolling part at its full length).
    private fun naturalHeight(screen: View, width: Int): Int {
        screen.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        return screen.measuredHeight
    }

    // Marks [view] and every view between it and this card to measure again in the next measure. A column's paging
    // changed while nothing inside it asked for a new layout, and Android keeps the last measure of a view that is not
    // marked: the column would show what it showed before. Only marks: nothing is laid out twice.
    private fun measureAgain(view: View) {
        var current: View = view
        while (current !== this) {
            current.forceLayout()
            val parent = current.parent
            if (parent is View) {
                current = parent
            } else {
                return
            }
        }
    }

    // Puts every PagedColumn that is shown under [view] into [columns], each outer column before the ones inside it.
    private fun findColumns(view: View, columns: MutableList<PagedColumn>) {
        if (view.visibility != View.VISIBLE) {
            return
        }
        if (view is PagedColumn) {
            columns.add(view)
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findColumns(view.getChildAt(index), columns)
            }
        }
    }

    // Puts every FoldingList that is shown under [view] into [lists], in the order of the screen (top first).
    private fun findLists(view: View, lists: MutableList<FoldingList>) {
        if (view.visibility != View.VISIBLE) {
            return
        }
        if (view is FoldingList) {
            lists.add(view)
            return
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findLists(view.getChildAt(index), lists)
            }
        }
    }

    // When [screen] is taller than [width] x [height] pixels, the lists fold, the lowest first, until it fits; when
    // there is room left, the folded lists show entries again, the highest first.
    private fun fitLists(screen: View, width: Int, height: Int, lists: List<FoldingList>) {
        val natural = naturalHeight(screen, width)
        if (natural > height) {
            var overflow = natural - height
            var index = lists.size - 1
            while (index >= 0 && overflow > 0) {
                overflow = overflow - lists[index].foldBy(overflow)
                index = index - 1
            }
            return
        }
        var room = height - natural
        for (list in lists) {
            room = room - list.unfoldWithin(room)
        }
    }

    // The index in ZOOMS of the largest size at which [screen] fits a card [width] x [height] pixels: from the last
    // size chosen, up while the next one fits, or down until one fits (the normal size at the least).
    private fun largestFitting(screen: View, width: Int, height: Int): Int {
        var index = chosen
        if (fits(screen, width, height, ZOOMS[index])) {
            while (index + 1 < ZOOMS.size && fits(screen, width, height, ZOOMS[index + 1])) {
                index = index + 1
            }
            return index
        }
        while (index > 0) {
            index = index - 1
            if (fits(screen, width, height, ZOOMS[index])) {
                return index
            }
        }
        return 0
    }

    // True when [screen], laid out at the card's width divided by [zoom] and as tall as it wants to be (the scrolling
    // part at its full length), is no taller than the card once drawn [zoom] times larger.
    private fun fits(screen: View, width: Int, height: Int, zoom: Float): Boolean {
        val innerWidth = (width / zoom).toInt()
        screen.measure(
            MeasureSpec.makeMeasureSpec(innerWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        // Larger than 100 %, a text marked keep_whole that no longer fits its line means this size does not fit.
        if (zoom > 1f && cutsWholeText(screen)) {
            return false
        }
        return screen.measuredHeight * zoom <= height
    }

    // True when a shown text under [view] marked keep_whole (ids.xml) is cut at the width it was just measured at: its
    // last line ends in an ellipsis.
    private fun cutsWholeText(view: View): Boolean {
        if (view.visibility == View.GONE) {
            return false
        }
        if (view is TextView && view.getTag(R.id.keep_whole) != null) {
            val layout = view.layout
            if (layout != null && layout.lineCount > 0 && layout.getEllipsisCount(layout.lineCount - 1) > 0) {
                return true
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                if (cutsWholeText(view.getChildAt(index))) {
                    return true
                }
            }
        }
        return false
    }
}
