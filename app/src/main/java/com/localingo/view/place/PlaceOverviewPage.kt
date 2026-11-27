package com.localingo.view.place

// PlaceOverviewPage.kt
//
// What this file does: it draws the overview of a new set of phrases for a place (the chosen design): all
// its phrases at once, with their tone and meaning, so the learner confirms the set before practicing it, as the
// check-in confirms its results. "Practice these" is the learner's yes; "Different ones" opens the reason sheet (quick
// reasons as chips, an optional reason of their own) in place of the two buttons. The safety note comes first, calmly.
// Whether the sheet is open is purely visual: the presenter is told only the answer. It decides nothing.
//
// How it fits: PlacePracticeScreen makes one and calls render with every state. It draws the part
// place_practice_overview.xml of the screen's layout, one row_place_overview.xml for each phrase, and uses the
// check-in's reason sheet (ReasonPanel).

import android.content.Context
import android.graphics.Rect
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.place.PlacePage
import com.localingo.controller.place.PlacePracticeActions
import com.localingo.controller.place.PlacePracticeState
import com.localingo.view.checkin.ReasonPanel
import com.localingo.view.ui.toneName

/** The overview part of [root], drawn in [context], calling [actions]. */
class PlaceOverviewPage(root: View, private val context: Context, private val actions: PlacePracticeActions) {

    private val overview: View = root.findViewById(R.id.place_overview)
    private val note: View = root.findViewById(R.id.place_overview_note)
    private val noteText: TextView = note.findViewById(R.id.safety_note_text)
    private val title: TextView = root.findViewById(R.id.place_overview_title)
    private val rows: LinearLayout = root.findViewById(R.id.place_overview_rows)
    private val buttons: View = root.findViewById(R.id.place_overview_buttons)
    private val reason: ReasonPanel = root.findViewById(R.id.place_reason)

    // Purely visual memory: whether the learner opened the reason sheet with "Different ones".
    private var asking: Boolean = false

    init {
        root.findViewById<View>(R.id.place_these).setOnClickListener({ actions.practiceThese() })
        root.findViewById<View>(R.id.place_different).setOnClickListener({ setAsking(true) })
        // The sheet closes, then the presenter hears the answer: a reason, or "again" with none.
        reason.onSend = { text -> sendReason(text) }
        reason.onAgain = { askAgain() }
        reason.onCancel = { setAsking(false) }
    }

    /** Draws the overview when [state] is on it and no step runs; otherwise hides it (and closes the sheet). */
    fun render(state: PlacePracticeState) {
        val shown = state.page == PlacePage.OVERVIEW && state.busy == null
        if (!shown) {
            overview.visibility = View.GONE
            setAsking(false)
            return
        }
        overview.visibility = View.VISIBLE

        // The safety note, only when the set has one.
        if (state.note.isBlank()) {
            note.visibility = View.GONE
        } else {
            note.visibility = View.VISIBLE
        }
        noteText.text = state.note

        val count = state.phrases.size
        title.text = context.resources.getQuantityString(R.plurals.place_overview_title, count, count, state.type)

        // One row for each phrase: its words, its meaning and, when it has one, its tone.
        rows.removeAllViews()
        for (item in state.phrases) {
            val row = LayoutInflater.from(context).inflate(R.layout.row_place_overview, rows, false)
            row.findViewById<TextView>(R.id.overview_target).text = item.text
            row.findViewById<TextView>(R.id.overview_meaning).text = item.meaning
            val tone = row.findViewById<TextView>(R.id.overview_tone)
            val toneWord = item.current.tone
            if (toneWord.isBlank()) {
                tone.text = null
            } else {
                tone.text = toneName(context, toneWord)
            }
            if (tone.text.isNullOrEmpty()) {
                tone.visibility = View.GONE
            } else {
                tone.visibility = View.VISIBLE
            }
            rows.addView(row)
        }
    }

    // The learner sent the sheet with a reason ([text]).
    private fun sendReason(text: String) {
        setAsking(false)
        actions.differentOnes(text)
    }

    // The learner asked for another set without a reason.
    private fun askAgain() {
        setAsking(false)
        actions.differentOnes(null)
    }

    // Opens or closes the reason sheet in place of the two buttons.
    private fun setAsking(open: Boolean) {
        asking = open
        if (asking) {
            buttons.visibility = View.GONE
        } else {
            buttons.visibility = View.VISIBLE
        }
        // The quick reasons: two of the check-in's and one of the place's own.
        val quickReasons = ArrayList<String>()
        quickReasons.add(context.getString(R.string.checkin_quick_formal))
        quickReasons.add(context.getString(R.string.checkin_quick_casual))
        quickReasons.add(context.getString(R.string.place_quick_not_here))
        reason.setOpen(asking, quickReasons)
        // The sheet opens under the phrases: it is scrolled into view, so its buttons are not under the fold. "post"
        // waits until the sheet has its size.
        if (open) {
            reason.post({ reason.requestRectangleOnScreen(Rect(0, 0, reason.width, reason.height)) })
        }
    }
}
