package com.localingo.view.ui

// AppHeader.kt
//
// What this file does: it is the header of a page (Figma: "Daily check-in / What's coming up? / Step 1 of 3" with its
// bar): a round back button, a caption over a title, the step text at the end, the bar of
// steps under them and, in a flow that names its steps (the check-in: Tell, Focus, Your talk, Practice), the names
// under the bar with the current one in terracotta and bold. Every page uses this one header; a page without steps
// shows only the first two parts. The back button does what the system's back gesture does (MainActivity.goBack), so a
// screen needs no code for it. A tab's own page has no back button (showBack false).
//
// How it fits: a page's layout puts one at its top and gives the words the Layout Editor shows (app:caption,
// app:title); the screen's code calls show with the real ones. Its inside is ui_app_header.xml.

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.view.core.mainActivityOf

/**
 * A page's header, in the style Header. "@JvmOverloads" makes the two constructors Android uses (with and without
 * [attrs], the attributes of a layout).
 */
class AppHeader @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs, 0, R.style.Header) {

    private val back: View
    private val caption: TextView
    private val title: TextView
    private val step: TextView
    private val bar: StepBar
    private val labelRow: View

    // The four places for the names of the steps, in order.
    private val labels: List<TextView>

    init {
        View.inflate(context, R.layout.ui_app_header, this)
        back = findViewById(R.id.header_back)
        caption = findViewById(R.id.header_caption)
        title = findViewById(R.id.header_title)
        step = findViewById(R.id.header_step)
        bar = findViewById(R.id.header_bar)
        labelRow = findViewById(R.id.header_labels)
        val found = ArrayList<TextView>()
        for (id in listOf(R.id.header_label_1, R.id.header_label_2, R.id.header_label_3, R.id.header_label_4)) {
            found.add(findViewById(id))
        }
        labels = found
        back.setOnClickListener({ goBack() })
        // What the layout gave (words, step numbers, whether there is a back button) is shown at once. The attributes
        // are given back to Android (recycle) however the reading ends.
        val given = context.obtainStyledAttributes(attrs, R.styleable.AppHeader)
        try {
            var givenTitle: CharSequence? = given.getText(R.styleable.AppHeader_title)
            if (givenTitle == null) {
                givenTitle = ""
            }
            show(
                caption = given.getText(R.styleable.AppHeader_caption),
                title = givenTitle,
                step = given.getText(R.styleable.AppHeader_step),
                done = given.getInt(R.styleable.AppHeader_done, 0),
                total = given.getInt(R.styleable.AppHeader_steps, 0),
            )
            if (given.getBoolean(R.styleable.AppHeader_showBack, true)) {
                back.visibility = VISIBLE
            } else {
                back.visibility = GONE
            }
        } finally {
            given.recycle()
        }
    }

    // The back button: the window goes back, as with the system's back gesture (nothing when the header is not in the
    // main window).
    private fun goBack() {
        val window = mainActivityOf(context)
        if (window != null) {
            window.goBack()
        }
    }

    /**
     * Shows the header:
     * - [caption] over [title] (a null or empty caption hides its line);
     * - [step] at the end (null or empty: none);
     * - a bar of [total] parts with [done] filled (total 0: no bar);
     * - under it, the names of the steps ([names], at most four; empty: no names) with the one at index [here] marked
     *   (color and bold, and the step text says the same in words, so the mark never rests on color).
     */
    fun show(
        caption: CharSequence?,
        title: CharSequence,
        step: CharSequence? = null,
        done: Int = 0,
        total: Int = 0,
        names: List<CharSequence> = emptyList(),
        here: Int = -1,
    ) {
        this.caption.text = caption
        if (caption == null || caption.isEmpty()) {
            this.caption.visibility = GONE
        } else {
            this.caption.visibility = VISIBLE
        }
        this.title.text = title
        this.step.text = step
        if (step == null || step.isEmpty()) {
            this.step.visibility = GONE
        } else {
            this.step.visibility = VISIBLE
        }
        bar.show(total, done)
        if (names.isEmpty()) {
            labelRow.visibility = GONE
        } else {
            labelRow.visibility = VISIBLE
        }
        for (index in labels.indices) {
            val label = labels[index]
            // A place with no name of its own is empty and hidden.
            if (index < names.size) {
                label.text = names[index]
                label.visibility = VISIBLE
            } else {
                label.text = null
                label.visibility = GONE
            }
            // The current step is terracotta and bold; the others keep the quiet caption look.
            if (index == here) {
                label.setTextColor(context.getColor(R.color.accent_strong))
                label.setTypeface(null, Typeface.BOLD)
            } else {
                label.setTextColor(context.getColor(R.color.text_soft))
                label.setTypeface(null, Typeface.NORMAL)
            }
        }
    }

    /** Shows or hides the back button ([visible]); a tab's own page has none. */
    fun setBackVisible(visible: Boolean) {
        if (visible) {
            back.visibility = VISIBLE
        } else {
            back.visibility = GONE
        }
    }
}
