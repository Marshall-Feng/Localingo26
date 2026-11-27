package com.localingo.view.core

// FoldingList.kt
//
// What this file does: it is a list on a screen's card that folds when the card is too short for it. It is a plain vertical
// LinearLayout that the screen fills as before. When the card says the screen is too tall, the list hides its last
// entries and ends with a button "See all (12)"; when there is room again, it shows them again, the first hidden first.
// A tap on "See all" opens the whole list as a page of its own: the column around it (PagedColumn) shows only the list and its title, and the list
// shows the entries that fit, with the keys that turn its pages (ui_pager.xml); nothing scrolls. "Show fewer" folds it
// again. A list of groups (a title, then its entries) keeps its first group and never leaves a title
// alone at the end; a plain list (its title stands above it, outside the list) may fold down to the button alone. The
// hidden entries are gone for a screen reader too, and the button says how many entries there are.
//
// How it fits: layouts use it for their long lists (the Review list);
// CardZoom finds the lists in a screen and calls foldBy and unfoldWithin while it fits the screen to its card, and
// pageInto while a list is open. The button is row_see_all.xml, the keys that turn the page ui_pager.xml.

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R

/**
 * A list that folds to fit its card. "@JvmOverloads" makes the two constructors Android uses (with and without
 * [attrs], the attributes of a layout).
 */
class FoldingList @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    // The entries this list hid, the last hidden at the end (they come back from the end, so the first hidden comes
    // back last), and the height each one had when it was hidden (a hidden entry is not measured any more).
    private val hidden: MutableList<View> = ArrayList()
    private val hiddenHeights: MutableMap<View, Int> = HashMap()

    // The button at the end ("See all" or "Show fewer"), made the first time it is needed.
    private var button: Button? = null

    // While the list is open: the entries of each page, the page shown (from 0), the entries hidden because they are
    // on another page, and the keys that turn the page (made the first time they are needed).
    private val listPages: MutableList<List<View>> = ArrayList()
    private var listPage: Int = 0
    private val pagedAway: MutableSet<View> = HashSet()
    private var pager: View? = null

    // How the list was last asked to measure its width: hidden entries are measured the same way.
    private var lastWidthSpec: Int = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)

    /** True while the learner has the whole list open ("See all"): it does not fold then. */
    var expanded: Boolean = false
        private set

    init {
        orientation = VERTICAL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        lastWidthSpec = widthMeasureSpec
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /** True when the list has entries hidden now. */
    val folded: Boolean
        get() {
            return hidden.isNotEmpty()
        }

    /**
     * Puts the button back after the screen refilled the list (a refill removes it with the entries): "Show fewer"
     * while the list is open. Called by the card before it measures the screen.
     */
    fun settle() {
        if (expanded) {
            showButton()
        } else if (hidden.isEmpty()) {
            hideButton()
        } else {
            showButton()
        }
    }

    /**
     * Hides entries from the end until about [need] pixels are saved (the button that comes in their place counted),
     * keeping one entry that is not a group title in a list of groups. Gives back the pixels saved; 0 when the list is
     * open or cannot fold more.
     */
    fun foldBy(need: Int): Int {
        if (expanded || need <= 0) {
            return 0
        }
        // Showing the button costs its height once, when the first entry is hidden.
        val wasFolded = hidden.isNotEmpty()
        var saved = 0
        if (!wasFolded) {
            saved = saved - buttonHeight()
        }
        var keep = 0
        if (hasGroupTitles()) {
            keep = 1
        }
        var changed = false
        while (saved < need) {
            val last = lastShownEntry()
            if (last == null) {
                break
            }
            // In a list of groups, the last entry that is not a group title stays.
            if (!last.isAccessibilityHeading && shownEntries() <= keep) {
                break
            }
            saved = saved + heightOf(last)
            hide(last)
            changed = true
            // A group title left at the end goes with its group.
            val title = lastShownEntry()
            if (title != null && title.isAccessibilityHeading) {
                saved = saved + heightOf(title)
                hide(title)
            }
        }
        if (!changed) {
            return 0
        }
        // Folding that saves less than the button takes is undone (the list stays whole).
        if (!wasFolded && saved <= 0) {
            while (hidden.isNotEmpty()) {
                show(hidden[hidden.size - 1])
            }
            return 0
        }
        showButton()
        return saved
    }

    /**
     * Shows hidden entries again, the last hidden first, while they fit in [room] pixels (the button leaves when the
     * last one comes back). Gives back the pixels used.
     */
    fun unfoldWithin(room: Int): Int {
        var used = 0
        while (hidden.isNotEmpty()) {
            // The next entry to come back; a group title comes back only with the entry after it.
            val next = hidden[hidden.size - 1]
            var cost = hiddenHeightOf(next)
            var together: View? = null
            if (next.isAccessibilityHeading && hidden.size >= 2) {
                together = hidden[hidden.size - 2]
                cost = cost + hiddenHeightOf(together)
            }
            var comingBack = 1
            if (together != null) {
                comingBack = 2
            }
            // The last ones to come back also take the button away.
            if (hidden.size == comingBack) {
                cost = cost - buttonHeight()
            }
            if (used + cost > room) {
                break
            }
            show(next)
            if (together != null) {
                show(together)
            }
            used = used + cost
        }
        if (hidden.isEmpty() && !expanded) {
            hideButton()
        }
        return used
    }

    // How many of the list's entries are shown now, group titles and the button not counted.
    private fun shownEntries(): Int {
        var count = 0
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child !== button && child.visibility == View.VISIBLE && !child.isAccessibilityHeading) {
                count = count + 1
            }
        }
        return count
    }

    // True when the list holds group titles (entries marked as headings for a screen reader).
    private fun hasGroupTitles(): Boolean {
        for (index in 0 until childCount) {
            if (getChildAt(index).isAccessibilityHeading) {
                return true
            }
        }
        return false
    }

    // The last entry that is shown, or null.
    private fun lastShownEntry(): View? {
        var index = childCount - 1
        while (index >= 0) {
            val child = getChildAt(index)
            if (child !== button && child.visibility == View.VISIBLE) {
                return child
            }
            index = index - 1
        }
        return null
    }

    // How many entries the list has in all, group titles not counted.
    private fun entryCount(): Int {
        var count = 0
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child !== button && !child.isAccessibilityHeading) {
                if (child.visibility == View.VISIBLE || hidden.contains(child)) {
                    count = count + 1
                }
            }
        }
        return count
    }

    // Hides [entry] and remembers it, with the height it had.
    private fun hide(entry: View) {
        hiddenHeights[entry] = heightOf(entry)
        entry.visibility = View.GONE
        hidden.add(entry)
    }

    // Shows [entry] again (it was hidden by this list).
    private fun show(entry: View) {
        entry.visibility = View.VISIBLE
        hidden.remove(entry)
        hiddenHeights.remove(entry)
    }

    // The height a hidden [entry] had when it was hidden.
    private fun hiddenHeightOf(entry: View): Int {
        val height = hiddenHeights[entry]
        if (height == null) {
            return heightOf(entry)
        }
        return height
    }

    // The height [entry] takes in the list, its margins counted, as last measured.
    private fun heightOf(entry: View): Int {
        var height = entry.measuredHeight
        val params = entry.layoutParams
        if (params is MarginLayoutParams) {
            height = height + params.topMargin + params.bottomMargin
        }
        return height
    }

    // How high the button is in the list: as last measured, or before that about a touch target and the small gap
    // above it.
    private fun buttonHeight(): Int {
        val shown = button
        if (shown != null && shown.measuredHeight > 0) {
            return heightOf(shown)
        }
        return resources.getDimensionPixelSize(R.dimen.size_touch) + resources.getDimensionPixelSize(R.dimen.gap_xs)
    }

    // The button at the end of the list, with the words for the list's state. A screen that refills the list removes
    // it with the entries, so it is added again when it is missing.
    private fun showButton() {
        var shown = button
        if (shown == null) {
            shown = LayoutInflater.from(context).inflate(R.layout.row_see_all, this, false) as Button
            shown.setOnClickListener({ toggle() })
            button = shown
        }
        if (shown.parent !== this) {
            addView(shown)
        }
        // New words only when they change (setting the same words again would lay the card out again for nothing).
        var words = context.getString(R.string.action_see_all, entryCount())
        if (expanded) {
            words = context.getString(R.string.action_show_fewer)
        }
        if (shown.text.toString() != words) {
            shown.text = words
        }
    }

    // Takes the button away (nothing is hidden and the list is not open).
    private fun hideButton() {
        val shown = button
        if (shown != null && shown.parent === this) {
            removeView(shown)
        }
    }

    // "See all" opens the whole list; "Show fewer" folds it again (the card folds it to fit on the next layout).
    private fun toggle() {
        expanded = !expanded
        if (expanded) {
            while (hidden.isNotEmpty()) {
                show(hidden[hidden.size - 1])
            }
            listPage = 0
            showButton()
        } else {
            // The entries of the other pages come back; the card folds the list to fit on the next layout.
            for (entry in pagedAway) {
                entry.visibility = View.VISIBLE
            }
            pagedAway.clear()
            hideKeys()
            hideButton()
        }
        requestLayout()
    }

    /**
     * While the list is open: shows its entries in pages of at most [room] pixels for the whole list (its keys and its
     * button counted), the page the learner turned to, and the keys that turn the page when there is more than one.
     * Only the entries whose state changes are shown or hidden. Called by the card while it fits the screen.
     */
    fun pageInto(room: Int) {
        if (!expanded) {
            return
        }
        // Every entry is measured at the list's width, also the ones on another page.
        val entries = ArrayList<View>()
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child === button || child === pager) {
                continue
            }
            if (child.visibility != View.VISIBLE && !pagedAway.contains(child)) {
                continue
            }
            measureChildWithMargins(child, lastWidthSpec, 0, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0)
            entries.add(child)
        }
        // The room for entries on one page, the keys and the button taken off.
        val keys = keysView()
        measureChildWithMargins(keys, lastWidthSpec, 0, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0)
        val entryRoom = room - paddingTop - paddingBottom - buttonHeight() - heightOf(keys)
        splitIntoPages(entries, entryRoom)

        // One page: every entry, no keys. More: the page shown, and the keys.
        var onPage: List<View> = entries
        if (listPages.size > 1) {
            onPage = listPages[listPage]
        }
        for (entry in entries) {
            val wanted = onPage.contains(entry)
            if (wanted && entry.visibility != View.VISIBLE) {
                entry.visibility = View.VISIBLE
                pagedAway.remove(entry)
            } else if (!wanted && entry.visibility == View.VISIBLE) {
                entry.visibility = View.GONE
                pagedAway.add(entry)
            }
        }
        if (listPages.size > 1) {
            showKeys()
        } else {
            hideKeys()
        }
    }

    // Splits [entries] into pages of at most [room] pixels, at least one entry a page; a group title never ends a page
    // (it goes on to the next one, with its entries).
    private fun splitIntoPages(entries: List<View>, room: Int) {
        listPages.clear()
        var current = ArrayList<View>()
        var used = 0
        for (entry in entries) {
            val height = heightOf(entry)
            if (current.isNotEmpty() && used + height > room) {
                // A title at the end of the page goes on to the next page.
                val last = current[current.size - 1]
                var carried: View? = null
                if (last.isAccessibilityHeading && current.size > 1) {
                    current.removeAt(current.size - 1)
                    carried = last
                }
                listPages.add(current)
                current = ArrayList()
                used = 0
                if (carried != null) {
                    current.add(carried)
                    used = heightOf(carried)
                }
            }
            current.add(entry)
            used = used + height
        }
        if (current.isNotEmpty() || listPages.isEmpty()) {
            listPages.add(current)
        }
        if (listPage >= listPages.size) {
            listPage = listPages.size - 1
        }
    }

    // The keys that turn the page, made the first time.
    private fun keysView(): View {
        var keys = pager
        if (keys == null) {
            keys = LayoutInflater.from(context).inflate(R.layout.ui_pager, this, false)
            keys.findViewById<View>(R.id.pager_previous).setOnClickListener({ turn(-1) })
            keys.findViewById<View>(R.id.pager_next).setOnClickListener({ turn(1) })
            pager = keys
        }
        return keys
    }

    // Puts the keys that turn the page just before the button, with the line "Page 1 of 3".
    private fun showKeys() {
        val keys = keysView()
        if (keys.parent !== this) {
            var at = childCount
            val shownButton = button
            if (shownButton != null && shownButton.parent === this) {
                at = indexOfChild(shownButton)
            }
            addView(keys, at)
        }
        val line = keys.findViewById<TextView>(R.id.pager_line)
        val words = context.getString(R.string.ui_page_of, listPage + 1, listPages.size)
        if (line.text.toString() != words) {
            line.text = words
        }
        setUsable(keys.findViewById(R.id.pager_previous), listPage > 0)
        setUsable(keys.findViewById(R.id.pager_next), listPage < listPages.size - 1)
    }

    // Takes the keys that turn the page away.
    private fun hideKeys() {
        val keys = pager
        if (keys != null && keys.parent === this) {
            removeView(keys)
        }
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
        val next = listPage + step
        if (next < 0 || next >= listPages.size) {
            return
        }
        listPage = next
        requestLayout()
    }

    // A screen that refills the list (removeAllViews) drops the entries this list hid: they are forgotten (an open list
    // stays open; settle puts its button back).
    override fun onViewRemoved(child: View) {
        super.onViewRemoved(child)
        hidden.remove(child)
        hiddenHeights.remove(child)
        pagedAway.remove(child)
    }
}
