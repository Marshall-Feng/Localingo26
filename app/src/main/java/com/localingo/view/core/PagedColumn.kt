package com.localingo.view.core

// PagedColumn.kt
//
// What this file does: it is the column of a page's parts, which never scrolls. While the parts fit, it stacks them like a vertical LinearLayout. When its card is
// too short even after the card's other ways (a smaller zoom, the folds), the card tells it how tall it may be, and it
// shows its parts in pages: as many whole parts as fit, then the keys that turn the page (ui_pager.xml: back, "Page 1
// of 3", on). A part is never cut. A part marked page_pin (a tag element, as the fold marks are) is the page's main
// control (Today's main key, the check-in's box and Send or its microphone): it stays at the bottom of every page, under
// the keys, so the learner can always act. A part marked page_start begins a new page (the busy page's ready card, after
// what happened and what is kept, and each of its phrases after the first), also a marked part of a column inside. When
// everything fits on one page after all, the column does not page. While a long list in it is open ("See all",
// FoldingList.kt) it shows only that list and the title above it: the list's own page (decision 7).
//
// It never hides a part by its visibility (the screen shows and hides its own parts): a part that is not on the page
// shown is laid out with no size, so it is not drawn, not touched and not read by a screen reader. A text box that has
// the focus (the learner types) brings its page into view.
//
// A PagedColumn inside a PagedColumn lends its parts to the outer one: while the outer column turns pages, each part of
// the inner column is a unit of its own, so a block such as "I am learning" (its title, its box, its chips) can end on
// one page and go on on the next; the inner column then shows only the parts of the page shown (showWindow).
//
// How it fits: the pages' layouts use it as the column inside their ScrollView (the ScrollView stays only so that a
// single part taller than the whole card, at a very large text size, can still be reached). CardZoom finds it and
// calls pageTo or stopPaging while it fits the screen to its card. Like a LinearLayout, its parts may have margins,
// a layout_gravity across and a layout_weight (they share the room left when the column is taller than its parts), and
// the column's own gravity may center them or stand them at the bottom.

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R

/**
 * A column of parts that turns pages instead of scrolling. "@JvmOverloads" makes the two constructors Android uses (with
 * and without [attrs], the attributes of a layout).
 */
class PagedColumn @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    // The tallest the column may be while it pages, in pixels; 0 while it shows every part.
    private var pageHeight: Int = 0

    // The page shown (from 0), and the units of each page, as laid out at the last measure. A unit is a part of this
    // column, or a part of a column inside it.
    private var page: Int = 0
    private val pages: MutableList<List<PageUnit>> = ArrayList()

    // While an outer column turns pages: the parts of this column on its page, from windowFrom up to (not with)
    // windowTo; -1: every part.
    private var windowFrom: Int = -1
    private var windowTo: Int = -1

    // The parts laid out now (the page shown and the pinned parts, or every part), and the text box that had the focus
    // last time.
    private val shown: MutableSet<View> = HashSet()
    private val pinned: MutableList<View> = ArrayList()

    // True while the column really shows pages (more than one): the keys and the pinned parts stand at the bottom.
    private var turning: Boolean = false
    private var lastFocus: View? = null

    // The keys that turn the page, made the first time the column pages. They are the column's last child, laid out
    // only while it pages.
    private var pager: View? = null

    init {
        orientation = VERTICAL
    }

    /** True while the column shows its parts in pages. */
    val paging: Boolean
        get() {
            return pageHeight > 0
        }

    /**
     * Shows the parts in pages, the column at most [height] pixels tall (the keys that turn the page included). It
     * gives back true when that changed what the column shows (it then measures again; the card makes the views
     * around it measure again too).
     */
    fun pageTo(height: Int): Boolean {
        var tallest = height
        if (tallest < 1) {
            tallest = 1
        }
        if (pageHeight == tallest) {
            return false
        }
        pageHeight = tallest
        forceLayout()
        return true
    }

    /** Shows every part again, as a plain column. It gives back true when the column was paging. */
    fun stopPaging(): Boolean {
        if (pageHeight == 0) {
            return false
        }
        pageHeight = 0
        forceLayout()
        return true
    }

    /**
     * Shows only the parts from [from] up to (not with) [to], for an outer column that turns pages and has them on its
     * page. Called by the outer column only, which measures it right after. Android keeps a view's last measure unless
     * the view is marked to measure again, so a change marks it (forceLayout): without that, a turned page kept the
     * parts of the page before.
     */
    fun showWindow(from: Int, to: Int) {
        if (windowFrom == from && windowTo == to) {
            return
        }
        windowFrom = from
        windowTo = to
        forceLayout()
    }

    /** Shows every part again (the outer column does not page, or this column is not on its page). */
    fun clearWindow() {
        if (windowFrom == -1 && windowTo == -1) {
            return
        }
        windowFrom = -1
        windowTo = -1
        forceLayout()
    }

    /** The parts an outer column may put on its pages one by one: those this column lays out. */
    fun lentParts(): List<View> {
        return partsToLayOut()
    }

    /**
     * The height of the tallest part that is not pinned, plus every pinned part (margins counted), at the last
     * measure: no page can be shorter.
     */
    fun tallestPart(): Int {
        var tallest = 0
        var pinnedTotal = 0
        // The height of the parts that lead into the part after them: they share its page.
        var leading = 0
        for (part in partsToLayOut()) {
            if (isPinned(part)) {
                pinnedTotal = pinnedTotal + heightWithMargins(part)
                continue
            }
            // A column inside lends its parts one by one, with its own padding and margins around them on every page
            // it is on: the parts that lead into it share a page with its first part only, and its tallest part may
            // stand on a page of its own.
            if (part is PagedColumn && !part.paging) {
                val frame = frameOf(part)
                val withLead = leading + part.firstPart() + frame
                val alone = part.tallestPart() + frame
                if (withLead > tallest) {
                    tallest = withLead
                }
                if (alone > tallest) {
                    tallest = alone
                }
                leading = 0
                continue
            }
            val height = heightWithMargins(part)
            if (leading + height > tallest) {
                tallest = leading + height
            }
            // A lead-in that may be left out (page_lead 2) is not counted with the part after it: when they cannot
            // share a page, it is left out.
            val unit = PageUnit(part, null, 0, height, 0)
            if (leadsIn(unit)) {
                if (!mayBeLeftOut(unit)) {
                    leading = leading + heightWithMargins(part)
                }
            } else {
                leading = 0
            }
        }
        return tallest + pinnedTotal
    }

    /**
     * The height of this column's first part that is not pinned, with the parts that lead into it (margins counted),
     * at the last measure: what an outer column puts on a page with the parts that lead into this column.
     */
    fun firstPart(): Int {
        var leading = 0
        for (part in partsToLayOut()) {
            if (isPinned(part)) {
                continue
            }
            val height = heightWithMargins(part)
            if (leadsIn(PageUnit(part, null, 0, height, 0))) {
                leading = leading + height
                continue
            }
            return leading + height
        }
        return leading
    }

    // True when [part] is marked to stay at the bottom of every page.
    private fun isPinned(part: View): Boolean {
        return part.getTag(R.id.page_pin) != null
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val parts = partsToLayOut()

        // Every part is measured as tall as it wants to be, at the column's width (a column inside shows all its
        // parts for that).
        for (part in parts) {
            if (part is PagedColumn) {
                part.clearWindow()
            }
            measureChildWithMargins(part, widthMeasureSpec, 0, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0)
        }

        // Asked by an outer column to show only some parts: those, as a plain column.
        if (windowFrom >= 0 && !paging) {
            shown.clear()
            pinned.clear()
            turning = false
            var windowHeight = paddingTop + paddingBottom
            for (index in parts.indices) {
                if (index >= windowFrom && index < windowTo) {
                    shown.add(parts[index])
                    windowHeight = windowHeight + heightWithMargins(parts[index])
                }
            }
            setMeasuredDimension(width, windowHeight)
            return
        }

        // The parts of the page shown and the pinned parts (every part while the column does not page, or when all fits
        // on one page after all).
        shown.clear()
        pinned.clear()
        var keysHeight = 0
        turning = false
        if (paging) {
            val keys = keysView()
            measureChildWithMargins(keys, widthMeasureSpec, 0, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0)
            val loose = ArrayList<View>()
            var pinnedHeight = 0
            for (part in parts) {
                if (isPinned(part)) {
                    pinned.add(part)
                    pinnedHeight = pinnedHeight + heightWithMargins(part)
                } else {
                    loose.add(part)
                }
            }
            splitIntoPages(unitsOf(loose), pageHeight - paddingTop - paddingBottom - heightWithMargins(keys) - pinnedHeight)
            if (pages.size > 1) {
                turning = true
                keysHeight = heightWithMargins(keys)
                followFocus()
                showPage(widthMeasureSpec)
                shown.addAll(pinned)
                showPageLine()
            }
        }
        if (!turning) {
            // The page shown is kept: the card measures the column whole first, then tells it to page again.
            shown.addAll(parts)
        }

        // The column's height: its parts', or what its parent asks for.
        var contentHeight = paddingTop + paddingBottom + keysHeight
        for (part in parts) {
            if (shown.contains(part)) {
                contentHeight = contentHeight + heightWithMargins(part)
            }
        }
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        val size = MeasureSpec.getSize(heightMeasureSpec)
        var height = contentHeight
        // While it turns pages the column takes all the room it was given, so the keys and the pinned parts stand at
        // the same place on every page, also under a short last page.
        if (turning && height < pageHeight) {
            height = pageHeight
        }
        if (mode == MeasureSpec.EXACTLY) {
            height = size
        } else if (mode == MeasureSpec.AT_MOST && contentHeight > size) {
            height = size
        }

        // Room left in a taller column goes to the parts with a weight (a Space that pushes the keys down).
        if (!turning && height > contentHeight) {
            shareRoomLeft(parts, widthMeasureSpec, height - contentHeight)
        }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val width = right - left
        val keys = pager
        // The parts in the flow: the page shown (the pinned parts stand at the bottom while the column turns pages).
        var partsHeight = 0
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child === keys || child.visibility == View.GONE || !shown.contains(child)) {
                continue
            }
            if (turning && pinned.contains(child)) {
                continue
            }
            partsHeight = partsHeight + heightWithMargins(child)
        }
        // Where the parts start: at the top, or lower by the column's gravity (centered or at the bottom) while the
        // column is taller than its parts and does not page.
        var y = paddingTop
        val roomLeft = height - paddingTop - paddingBottom - partsHeight
        if (!turning && roomLeft > 0) {
            val vertical = gravity and Gravity.VERTICAL_GRAVITY_MASK
            if (vertical == Gravity.CENTER_VERTICAL) {
                y = y + roomLeft / 2
            } else if (vertical == Gravity.BOTTOM) {
                y = y + roomLeft
            }
        }
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child === keys || child.visibility == View.GONE) {
                continue
            }
            if (!shown.contains(child)) {
                // Not on the page shown: no size, so it is not drawn, touched or read.
                child.layout(0, 0, 0, 0)
                continue
            }
            if (turning && pinned.contains(child)) {
                continue
            }
            val params = child.layoutParams as LayoutParams
            y = y + params.topMargin
            val x = leftOf(child, params, width)
            child.layout(x, y, x + child.measuredWidth, y + child.measuredHeight)
            y = y + child.measuredHeight + params.bottomMargin
        }
        if (keys == null) {
            return
        }
        if (!turning) {
            keys.layout(0, 0, 0, 0)
            return
        }
        // While the column turns pages: at the bottom, the keys that turn the page, then the pinned parts under them.
        var pinnedHeight = 0
        for (part in pinned) {
            pinnedHeight = pinnedHeight + heightWithMargins(part)
        }
        val keysParams = keys.layoutParams as LayoutParams
        var keysTop = height - paddingBottom - pinnedHeight - keys.measuredHeight - keysParams.bottomMargin
        if (keysTop < y + keysParams.topMargin) {
            keysTop = y + keysParams.topMargin
        }
        keys.layout(paddingLeft, keysTop, paddingLeft + keys.measuredWidth, keysTop + keys.measuredHeight)
        var pinY = keysTop + keys.measuredHeight + keysParams.bottomMargin
        for (part in pinned) {
            val params = part.layoutParams as LayoutParams
            pinY = pinY + params.topMargin
            val x = leftOf(part, params, width)
            part.layout(x, pinY, x + part.measuredWidth, pinY + part.measuredHeight)
            pinY = pinY + part.measuredHeight + params.bottomMargin
        }
    }

    // The parts the column lays out: its children that are not gone (the keys left out). While a long list in it is
    // open ("See all"), only the part that holds the list and the title just before it.
    private fun partsToLayOut(): List<View> {
        val parts = ArrayList<View>()
        val keys = pager
        var openList = -1
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child === keys || child.visibility == View.GONE) {
                continue
            }
            parts.add(child)
            if (openList < 0 && holdsOpenList(child)) {
                openList = parts.size - 1
            }
        }
        if (openList < 0) {
            return parts
        }
        val listPage = ArrayList<View>()
        if (openList > 0 && isTitle(parts[openList - 1])) {
            listPage.add(parts[openList - 1])
        }
        listPage.add(parts[openList])
        return listPage
    }

    // True when [view] is or holds a long list the learner opened with "See all".
    private fun holdsOpenList(view: View): Boolean {
        if (view.visibility != View.VISIBLE) {
            return false
        }
        if (view is FoldingList) {
            return view.expanded
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                if (holdsOpenList(view.getChildAt(index))) {
                    return true
                }
            }
        }
        return false
    }

    // True when [view] is a title (a heading for a screen reader, or a text in a title style).
    private fun isTitle(view: View): Boolean {
        return view.isAccessibilityHeading || (view is TextView && !view.isClickable && view.text.length < 60)
    }

    // Splits [parts] into pages of at most [room] pixels, every page at least one part.
    private fun splitIntoPages(units: List<PageUnit>, room: Int) {
        pages.clear()
        // A page never ends before it holds something to see: parts with almost no height (an empty frame, a margin)
        // do not make a page of their own (review: "the first page empty"). The first part
        // with content then stays on that page, even when it is taller than the room.
        // Nor does a page end on what leads into the next part (Gallito's ask, a title, a label): it goes on to the
        // next page with its content, so a question is never alone on a page with its answer on the next. When a page would hold nothing but such parts, the content joins them there: it is split
        // instead (a column inside lends its parts one by one), never the question from it.
        val someContent = resources.getDimensionPixelSize(R.dimen.size_touch)
        var current = ArrayList<PageUnit>()
        var used = 0
        for (unit in units) {
            // A part marked page_start begins a new page (the busy page's ready card, after what happened). The parts
            // that lead in at the end of the page before it go on with it, as below.
            if (current.isNotEmpty() && startsPage(unit)) {
                val carried = ArrayList<PageUnit>()
                while (current.isNotEmpty() && leadsIn(current[current.size - 1])) {
                    carried.add(0, current.removeAt(current.size - 1))
                }
                if (current.isEmpty()) {
                    // Nothing but leading parts: they stay on this page with the marked part.
                    current.addAll(carried)
                } else {
                    pages.add(current)
                    current = carried
                    used = 0
                    val start = ArrayList<PageUnit>()
                    for (kept in carried) {
                        used = used + roomAdded(start, kept)
                        start.add(kept)
                    }
                }
            }
            if (current.isNotEmpty() && used >= someContent && used + roomAdded(current, unit) > room) {
                // The parts that lead in, at the end of the page, go on with the next part.
                val carried = ArrayList<PageUnit>()
                while (current.isNotEmpty() && leadsIn(current[current.size - 1])) {
                    carried.add(0, current.removeAt(current.size - 1))
                }
                if (current.isEmpty()) {
                    // Nothing but leading parts: the next part stays on this page with them.
                    current.addAll(carried)
                } else {
                    pages.add(current)
                    current = carried
                    used = 0
                    val start = ArrayList<PageUnit>()
                    for (kept in carried) {
                        used = used + roomAdded(start, kept)
                        start.add(kept)
                    }
                }
            }
            // Lead-ins that may be left out (page_lead 2), alone on a page with a part too tall to share it with them,
            // are left out: on no page, so not shown. They never stand alone on a page.
            if (used + roomAdded(current, unit) > room && onlyLeadInsToLeaveOut(current)) {
                current.clear()
                used = 0
            }
            used = used + roomAdded(current, unit)
            current.add(unit)
        }
        if (current.isNotEmpty() || pages.isEmpty()) {
            pages.add(current)
        }
        if (page >= pages.size) {
            page = pages.size - 1
        }
    }

    // True when [unit] starts a page: it is a part marked page_start, a marked part of a column inside, or the first
    // part of a column inside that is marked.
    private fun startsPage(unit: PageUnit): Boolean {
        val inner = unit.inner
        if (inner != null && inner.getTag(R.id.page_start) != null) {
            return true
        }
        if (unit.part.getTag(R.id.page_start) == null) {
            return false
        }
        return inner == null || unit.index == 0
    }

    // True when [unit] leads into what follows it: Gallito's ask (marked page_lead) or a title (a heading for a screen
    // reader, android:accessibilityHeading in its layout).
    private fun leadsIn(unit: PageUnit): Boolean {
        var view = unit.part
        val inner = unit.inner
        if (inner != null) {
            view = inner
        }
        return view.getTag(R.id.page_lead) != null || view.isAccessibilityHeading
    }

    // True when [unit] is a lead-in that may be left out when it cannot share a page with what it leads into: marked
    // page_lead with the value 2 (an ask the screen's title asks too).
    private fun mayBeLeftOut(unit: PageUnit): Boolean {
        var view = unit.part
        val inner = unit.inner
        if (inner != null) {
            view = inner
        }
        return view.getTag(R.id.page_lead) == "2"
    }

    // True when the page [current] holds something and all of it is lead-ins that may be left out.
    private fun onlyLeadInsToLeaveOut(current: List<PageUnit>): Boolean {
        if (current.isEmpty()) {
            return false
        }
        for (unit in current) {
            if (!leadsIn(unit) || !mayBeLeftOut(unit)) {
                return false
            }
        }
        return true
    }

    // The room [unit] adds to the page [current]: its height, and, when it is the first part of a column inside on that
    // page, that column's padding and margins too (the column draws its frame around its parts on every page it is on,
    // not only on the page of its first and last part).
    private fun roomAdded(current: List<PageUnit>, unit: PageUnit): Int {
        var added = unit.height
        if (unit.inner == null) {
            return added
        }
        var framed = false
        for (other in current) {
            if (other.part === unit.part) {
                framed = true
            }
        }
        if (!framed) {
            added = added + unit.frame
        }
        return added
    }

    // The room a column inside takes around its parts: its own padding and its margins in this column.
    private fun frameOf(column: View): Int {
        var frame = column.paddingTop + column.paddingBottom
        val params = column.layoutParams
        if (params is MarginLayoutParams) {
            frame = frame + params.topMargin + params.bottomMargin
        }
        return frame
    }

    // The units of [parts]: each part, except that a column inside (not paging itself) gives each of its parts as a
    // unit, with the column's padding and margins kept apart as the unit's frame (counted once on each page).
    private fun unitsOf(parts: List<View>): List<PageUnit> {
        val units = ArrayList<PageUnit>()
        for (part in parts) {
            if (part !is PagedColumn || part.paging) {
                units.add(PageUnit(part, null, 0, heightWithMargins(part), 0))
                continue
            }
            val inner = part.lentParts()
            if (inner.isEmpty()) {
                units.add(PageUnit(part, null, 0, heightWithMargins(part), 0))
                continue
            }
            val frame = frameOf(part)
            for (index in inner.indices) {
                units.add(PageUnit(part, inner[index], index, heightWithMargins(inner[index]), frame))
            }
        }
        return units
    }

    // Shows the units of the page shown: their parts, and in each column inside, only its parts on this page (it is
    // measured again for that). Columns inside that are not on the page show every part again.
    private fun showPage(widthMeasureSpec: Int) {
        val windows = HashMap<PagedColumn, IntArray>()
        for (unit in pages[page]) {
            shown.add(unit.part)
            val column = unit.part
            if (unit.inner != null && column is PagedColumn) {
                val window = windows[column]
                if (window == null) {
                    windows[column] = intArrayOf(unit.index, unit.index + 1)
                } else {
                    window[1] = unit.index + 1
                }
            }
        }
        for (entry in windows.entries) {
            entry.key.showWindow(entry.value[0], entry.value[1])
            measureChildWithMargins(entry.key, widthMeasureSpec, 0, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0)
        }
    }

    // When a text box in the column has just taken the focus (the learner types in it), its page is shown.
    private fun followFocus() {
        val focused = findFocus()
        if (focused == null || focused === lastFocus) {
            lastFocus = focused
            return
        }
        lastFocus = focused
        for (index in pages.indices) {
            for (unit in pages[index]) {
                var view = unit.part
                val inner = unit.inner
                if (inner != null) {
                    view = inner
                }
                if (view === focused || isInside(focused, view)) {
                    page = index
                    return
                }
            }
        }
    }

    // True when [view] is inside [part].
    private fun isInside(view: View, part: View): Boolean {
        var parent = view.parent
        while (parent is View) {
            if (parent === part) {
                return true
            }
            parent = parent.parent
        }
        return false
    }

    // The room left in a taller column goes to the parts with a weight, shared by their weights.
    private fun shareRoomLeft(parts: List<View>, widthMeasureSpec: Int, room: Int) {
        var totalWeight = 0f
        for (part in parts) {
            totalWeight = totalWeight + (part.layoutParams as LayoutParams).weight
        }
        if (totalWeight <= 0f) {
            return
        }
        for (part in parts) {
            val weight = (part.layoutParams as LayoutParams).weight
            if (weight <= 0f) {
                continue
            }
            val extra = (room * weight / totalWeight).toInt()
            val height = part.measuredHeight + extra
            measureChildWithMargins(part, widthMeasureSpec, 0, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY), 0)
        }
    }

    // Where [child] starts across a column [width] pixels wide, by its layout_gravity (or the column's gravity).
    private fun leftOf(child: View, params: LayoutParams, width: Int): Int {
        var across = params.gravity
        if (across < 0) {
            across = gravity
        }
        val horizontal = across and Gravity.HORIZONTAL_GRAVITY_MASK
        val room = width - paddingLeft - paddingRight - child.measuredWidth - params.leftMargin - params.rightMargin
        if (horizontal == Gravity.CENTER_HORIZONTAL) {
            return paddingLeft + params.leftMargin + room / 2
        }
        if (horizontal == Gravity.END || horizontal == Gravity.RIGHT) {
            return paddingLeft + params.leftMargin + room
        }
        return paddingLeft + params.leftMargin
    }

    // The keys that turn the page, made and added (as the last child) the first time.
    private fun keysView(): View {
        var keys = pager
        if (keys == null) {
            keys = LayoutInflater.from(context).inflate(R.layout.ui_pager, this, false)
            keys.findViewById<View>(R.id.pager_previous).setOnClickListener({ turn(-1) })
            keys.findViewById<View>(R.id.pager_next).setOnClickListener({ turn(1) })
            pager = keys
        }
        if (keys.parent !== this) {
            addViewInLayout(keys, childCount, keys.layoutParams, true)
        }
        return keys
    }

    // The line "Page 1 of 3" and which keys lead somewhere (only words that change are set again).
    private fun showPageLine() {
        val keys = pager
        if (keys == null) {
            return
        }
        val line = keys.findViewById<TextView>(R.id.pager_line)
        val words = context.getString(R.string.ui_page_of, page + 1, pages.size)
        if (line.text.toString() != words) {
            line.text = words
        }
        val previous = keys.findViewById<View>(R.id.pager_previous)
        val next = keys.findViewById<View>(R.id.pager_next)
        setUsable(previous, page > 0)
        setUsable(next, page < pages.size - 1)
    }

    // A key that leads somewhere is usable; one that leads nowhere is off (and looks so).
    private fun setUsable(key: View, usable: Boolean) {
        if (key.isEnabled != usable) {
            key.isEnabled = usable
        }
        var alpha = 1f
        if (!usable) {
            alpha = 0.38f
        }
        if (key.alpha != alpha) {
            key.alpha = alpha
        }
    }

    // Turns [step] pages on (1) or back (-1).
    private fun turn(step: Int) {
        val next = page + step
        if (next < 0 || next >= pages.size) {
            return
        }
        page = next
        requestLayout()
    }

    // The height [view] takes in the column: its measured height and its top and bottom margins.
    private fun heightWithMargins(view: View): Int {
        var height = view.measuredHeight
        val params = view.layoutParams
        if (params is MarginLayoutParams) {
            height = height + params.topMargin + params.bottomMargin
        }
        return height
    }
}

/**
 * One unit of a page: a [part] of the column, or, when the part is a column inside, its part [inner] (the [index]-th
 * of its parts); [height] is the room it takes on the page, and [frame] the room its column's padding and margins take
 * on each page the column is on (0 for a part of the column itself).
 */
private class PageUnit(val part: View, val inner: View?, val index: Int, val height: Int, val frame: Int)
