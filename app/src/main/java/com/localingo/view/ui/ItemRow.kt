package com.localingo.view.ui

// ItemRow.kt
//
// What this file does: it is one saved item in a list the learner can manage, as a row of a white card: an optional
// picture, its text, an optional supporting line under it (what the item was used for), an optional link ("Why?"), a
// delete icon button and, for a row that opens something, an arrow. At least 48 dp high.
//
// How it fits: the place profile, My data and Settings list their items with it; addRowWithLine puts rows in a card
// with a thin line between them. Its inside is ui_item_row.xml.

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R

/**
 * One row of a list. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the attributes
 * of a layout).
 */
class ItemRow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    private val text: TextView
    private val caption: TextView
    private val link: TextView
    private val delete: View
    private val leading: ImageView
    private val chevron: View

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = resources.getDimensionPixelSize(R.dimen.size_touch)
        View.inflate(context, R.layout.ui_item_row, this)
        text = findViewById(R.id.item_text)
        caption = findViewById(R.id.item_caption)
        link = findViewById(R.id.item_link)
        delete = findViewById(R.id.item_delete)
        leading = findViewById(R.id.item_leading)
        chevron = findViewById(R.id.item_chevron)
    }

    /**
     * Shows the row with its [text]. The link [linkText] is shown when it is not null, and tapping it calls [onLink].
     * The delete button is shown when [onDelete] is not null. The [caption] under the text is shown when it is not null
     * or empty.
     */
    fun show(text: String, linkText: String?, onLink: (() -> Unit)?, caption: String? = null, onDelete: (() -> Unit)?) {
        this.text.text = text
        this.caption.text = caption
        if (caption == null || caption.isEmpty()) {
            this.caption.visibility = View.GONE
        } else {
            this.caption.visibility = View.VISIBLE
        }
        link.text = linkText
        if (linkText == null) {
            link.visibility = View.GONE
        } else {
            link.visibility = View.VISIBLE
        }
        link.setOnClickListener({
            if (onLink != null) {
                onLink()
            }
        })
        if (onDelete == null) {
            delete.visibility = View.GONE
        } else {
            delete.visibility = View.VISIBLE
        }
        delete.setOnClickListener({
            if (onDelete != null) {
                onDelete()
            }
        })
    }

    /**
     * Shows the picture [drawable] (a drawable resource) before the text, as a 40 dp avatar, or no picture when it is
     * null. The picture is decoration: the text says it all.
     */
    fun setLeading(drawable: Int?) {
        if (drawable == null) {
            leading.visibility = View.GONE
        } else {
            leading.visibility = View.VISIBLE
            leading.setImageResource(drawable)
        }
    }

    /**
     * Makes the whole row tappable (with a ripple), calling [listener], and, when [chevron] is true, draws the arrow of
     * a row that opens something at its end.
     */
    fun setOnTap(chevron: Boolean, listener: () -> Unit) {
        setBackgroundResource(R.drawable.bg_row_tap)
        setOnClickListener({ listener() })
        if (chevron) {
            this.chevron.visibility = View.VISIBLE
        } else {
            this.chevron.visibility = View.GONE
        }
    }
}

/**
 * Adds [row] to [list] with a thin line above it, except for the first row (the list is inside a card, so the lines
 * only separate rows).
 */
fun addRowWithLine(list: LinearLayout, row: View) {
    if (list.childCount > 0) {
        // A View made with the style Divider (its background is the line color); the height is the border width.
        val line = View(list.context, null, 0, R.style.Divider)
        val size = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            list.resources.getDimensionPixelSize(R.dimen.border),
        )
        list.addView(line, size)
    }
    list.addView(row)
}
