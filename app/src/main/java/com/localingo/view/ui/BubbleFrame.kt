package com.localingo.view.ui

// BubbleFrame.kt
//
// What this file does: it is the outer frame of Gallito's speech bubble (gallito_bubble.xml), and it keeps the bubble
// inside the room the stage gives it. A title meant big is drawn in the question style (Text.Question) when the whole
// bubble fits that room, and in the card title style (Text.CardTitle, never smaller) when it does not. Only the title's
// size changes, never its words. When the bubble is still taller than its room, the learner's words in quotes (an
// open check-in's reminder) take one line, then are left out, so the card never cuts them; the title and its line
// stay. With no room given, or when the screen sets the title's style itself, nothing changes.
//
// How it fits: TodayBubble says whether its title is big (bigTitle). A screen that holds the bubble in a limited room
// sets room before it measures it; none does now: Today's words stand in a box at the top of its
// card, with no room given, so the title stays in the question style there and the layout's own
// line limits apply.

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.localingo.R

// The most lines of the learner's words in quotes, as in gallito_bubble.xml.
private const val WORDS_MAX_LINES: Int = 2

/** The frame of Gallito's bubble in [context], made from the layout's [attributes]. */
class BubbleFrame(context: Context, attributes: AttributeSet?) : FrameLayout(context, attributes) {

    /**
     * Whether the title is meant big (the day's question, Gallito's line: true) or in the card title style (a title
     * with a line under it: false). Null: the screen sets the title's style itself, and this frame leaves it alone.
     */
    var bigTitle: Boolean? = null
        set(value) {
            if (field != value) {
                field = value
                chosenFor = null
                requestLayout()
            }
        }

    /** The most height the stage gives the bubble, in pixels; 0: no limit. */
    var room: Int = 0
        set(value) {
            if (field != value) {
                field = value
                chosenFor = null
                requestLayout()
            }
        }

    // What the last choice of the title's style and the quoted words' lines was made for (the title's words, the
    // width, the room, bigTitle, and the quoted words and whether they are shown), so a new measure with the same facts
    // keeps the choice instead of trying again (which would ask for a new layout each time). Null: choose again.
    private var chosenFor: String? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val title: TextView? = findViewById(R.id.bubble_title)
        val wanted = bigTitle
        if (title == null || wanted == null) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }

        // The same facts as last time: the choice made then still holds.
        val words: TextView? = findViewById(R.id.bubble_words)
        var wordsFacts = ""
        if (words != null) {
            wordsFacts = words.visibility.toString() + ":" + words.text.toString()
        }
        val facts = title.text.toString() + "|" + MeasureSpec.getSize(widthMeasureSpec) + "|" + room + "|" + wanted +
            "|" + wordsFacts
        if (facts == chosenFor) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        chosenFor = facts

        // Try the style the title is meant to have, with the quoted words at their usual most lines. A big title that
        // makes the bubble taller than its room is drawn in the card title style instead, and the bubble is measured
        // again.
        showStyle(title, wanted)
        if (words != null) {
            words.maxLines = WORDS_MAX_LINES
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (wanted && room > 0 && measuredHeight > room) {
            showStyle(title, false)
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        // Still taller than its room (a short phone, a long language): the quoted words take one line, and when even
        // that is too tall they are left out (the screen shows them again with its next state). They only remind the
        // learner what they said; the title and its line tell what to do.
        if (room > 0 && measuredHeight > room && words != null && words.visibility == View.VISIBLE) {
            words.maxLines = 1
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            if (measuredHeight > room) {
                words.visibility = View.GONE
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            }
        }
    }

    // Draws [title] in the question style when [big] is true, else in the card title style, in the text color.
    private fun showStyle(title: TextView, big: Boolean) {
        if (big) {
            title.setTextAppearance(R.style.Text_Question)
        } else {
            title.setTextAppearance(R.style.Text_CardTitle)
        }
        title.setTextColor(context.getColor(R.color.text))
    }
}
