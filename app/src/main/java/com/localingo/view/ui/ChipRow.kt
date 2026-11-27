package com.localingo.view.ui

// ChipRow.kt
//
// What this file does: it is a row of chips (small rounded buttons) or tags that continues on the next line when it
// runs out of room. The framework has no such layout without a library, so this is a small ViewGroup: it measures its
// children one after the other and starts a new line when the next child does not fit.
//
// How it fits: screens fill it with showChips (one choice), showChoices (several) or showTags (a phrase's labels,
// LabelChip); RatingBox uses it for its answers. Other views can be added with addView.

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.localingo.R
import kotlin.math.max

/**
 * Children are laid out left to right, wrapping onto new lines, with a gap of gap_s between them. "@JvmOverloads" makes
 * the two constructors Android uses (with and without [attrs], the attributes of a layout).
 */
class ChipRow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs) {

    // The space between chips, in pixels.
    private val gap: Int = resources.getDimensionPixelSize(R.dimen.gap_s)

    /**
     * The space between two lines, in pixels. It is 0 for chips that are buttons: a chip is 32 dp high in a 48 dp touch
     * target, so two lines already have 16 dp between their shapes. A row of tags (LabelChips), which have no touch
     * target, sets it to gap_xs.
     */
    var lineGap: Int = 0
        set(value) {
            field = value
            requestLayout()
        }

    /**
     * Replaces the children by one chip for each of [labels]. The chip at [selected] (if any) is drawn as chosen, and
     * is marked as selected for the screen reader as well, so the choice does not rest on color. Tapping chip i calls
     * [onTap] with i.
     */
    fun showChips(labels: List<String>, selected: Int? = null, onTap: (Int) -> Unit) {
        val chosen = LinkedHashSet<Int>()
        if (selected != null) {
            chosen.add(selected)
        }
        showChoices(labels, chosen, onTap)
    }

    /**
     * Like showChips, for a row where several chips can be chosen at once: every chip whose index is in [chosen] is
     * drawn as chosen.
     */
    fun showChoices(labels: List<String>, chosen: Set<Int>, onTap: (Int) -> Unit) {
        removeAllViews()
        for (index in labels.indices) {
            // One chip layout: the selected state (set below) is what draws the chosen look.
            val chip = LayoutInflater.from(context).inflate(R.layout.ui_chip, this, false) as TextView
            chip.text = labels[index]
            chip.isSelected = chosen.contains(index)
            if (chosen.contains(index)) {
                // A chosen chip also has a leading check icon (never color alone); its leading space is 8 dp.
                val check = iconDrawable(context, R.drawable.ic_check, R.dimen.size_icon, R.color.accent_strong)
                chip.setCompoundDrawablesRelative(check, null, null, null)
                chip.compoundDrawablePadding = resources.getDimensionPixelSize(R.dimen.gap_s)
                chip.setPaddingRelative(resources.getDimensionPixelSize(R.dimen.gap_s), chip.paddingTop,
                    chip.paddingEnd, chip.paddingBottom)
            }
            chip.setOnClickListener({ onTap(index) })
            addView(chip)
        }
    }

    /**
     * Replaces the children by one tag for each of [labels] (its kind and its word), with the small line gap of a row
     * of tags (tags have no touch target, so two lines need a little room between them). No labels hide the row.
     */
    fun showTags(labels: List<PhraseLabel>) {
        lineGap = resources.getDimensionPixelSize(R.dimen.gap_xs)
        removeAllViews()
        for (label in labels) {
            val tag = LabelChip(context)
            tag.show(label.kind, label.text)
            addView(tag)
        }
        if (labels.isEmpty()) {
            visibility = View.GONE
        } else {
            visibility = View.VISIBLE
        }
    }

    // Children need only the size of their content.
    override fun generateDefaultLayoutParams(): LayoutParams {
        return LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
    }

    // Measures every child at its natural size (no wider than the row) and adds up the lines.
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val available = MeasureSpec.getSize(widthSpec) - paddingLeft - paddingRight
        var x = 0
        var y = 0
        var lineHeight = 0
        var widest = 0
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child.visibility == View.GONE) {
                continue
            }
            child.measure(
                MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            )
            // A child that does not fit on the line goes to the next one (but a line always has at least one child).
            if (x > 0 && x + child.measuredWidth > available) {
                x = 0
                y += lineHeight + lineGap
                lineHeight = 0
            }
            x += child.measuredWidth + gap
            widest = max(widest, x - gap)
            lineHeight = max(lineHeight, child.measuredHeight)
        }
        setMeasuredDimension(
            resolveSize(widest + paddingLeft + paddingRight, widthSpec),
            resolveSize(y + lineHeight + paddingTop + paddingBottom, heightSpec),
        )
    }

    // Puts every child where onMeasure counted it, line by line.
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val available = r - l - paddingLeft - paddingRight
        var x = 0
        var y = 0
        var lineHeight = 0
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child.visibility == View.GONE) {
                continue
            }
            if (x > 0 && x + child.measuredWidth > available) {
                x = 0
                y += lineHeight + lineGap
                lineHeight = 0
            }
            child.layout(paddingLeft + x, paddingTop + y, paddingLeft + x + child.measuredWidth,
                paddingTop + y + child.measuredHeight)
            x += child.measuredWidth + gap
            lineHeight = max(lineHeight, child.measuredHeight)
        }
    }
}
