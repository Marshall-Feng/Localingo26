package com.localingo.view.checkin

// TurnedDown.kt
//
// What this file does: it draws the folded list of the versions the learner turned down on a confirmation page
// (ui_turned_down.xml): a quiet button with their number opens or closes the list, which shows each version with the
// learner's note. The chat keeps every turned-down result, so nothing is lost by folding it. It draws what it is given
// and decides nothing.
//
// How it fits: FocusPage and ConversationPage each make one for the part of their layout named ..._earlier.

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.localingo.R

/** One version the learner turned down: what it said ([what]) and the learner's note ([note]; null or blank: none). */
class TurnedDownItem(val what: String, val note: String?)

/** The folded list inside [root] (an instance of ui_turned_down.xml), with the words of [context]. */
class TurnedDown(private val context: Context, private val root: View) {

    private val toggle: Button = root.findViewById(R.id.turned_down_toggle)
    private val list: TextView = root.findViewById(R.id.turned_down_list)

    // Purely visual memory: whether the learner opened the list.
    private var open: Boolean = false

    init {
        toggle.setOnClickListener({ flip() })
    }

    // Opens a closed list and closes an open one.
    private fun flip() {
        open = !open
        if (open) {
            list.visibility = View.VISIBLE
        } else {
            list.visibility = View.GONE
        }
    }

    /** Shows [items], the versions turned down, oldest first. No items hide the whole part. */
    fun show(items: List<TurnedDownItem>) {
        if (items.isEmpty()) {
            root.visibility = View.GONE
        } else {
            root.visibility = View.VISIBLE
        }
        toggle.text = context.getString(R.string.checkin_turned_down, items.size)
        // Each version on its own, with a blank line between two of them.
        val texts = ArrayList<String>()
        for (item in items) {
            val note = item.note
            if (note == null || note.isBlank()) {
                texts.add(item.what)
            } else {
                texts.add(context.getString(R.string.checkin_turned_down_item, item.what, note))
            }
        }
        list.text = texts.joinToString("\n\n")
        if (open && items.isNotEmpty()) {
            list.visibility = View.VISIBLE
        } else {
            list.visibility = View.GONE
        }
    }
}
