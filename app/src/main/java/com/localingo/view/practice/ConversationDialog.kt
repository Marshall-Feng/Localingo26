package com.localingo.view.practice

// ConversationDialog.kt
//
// What this file does: it shows "Show the whole conversation" of the practice: every line so far in a dialog, the
// other person's lines at the start and the learner's at the end.
//
// How it fits: PracticeScreen calls showConversation when the learner taps "Show the whole conversation". The bubbles
// are row_turn_partner.xml and row_turn_learner.xml, as in the practice itself.

import android.app.AlertDialog
import android.content.Context
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.practice.PracticeItem
import com.localingo.model.app.Highlights
import com.localingo.view.ui.targetText

/**
 * Shows [chat] in a dialog of the window [context], with one button that closes it. The lines carry the keyword colors
 * of [highlights] (none when it is null).
 */
fun showConversation(context: Context, chat: List<PracticeItem>, highlights: Highlights?) {
    val list = LinearLayout(context)
    list.orientation = LinearLayout.VERTICAL
    for (item in chat) {
        // The other person's line in their bubble, the learner's words in theirs.
        val layout: Int
        val text: String
        if (item is PracticeItem.Partner) {
            layout = R.layout.row_turn_partner
            text = item.line.target
        } else if (item is PracticeItem.Learner) {
            layout = R.layout.row_turn_learner
            text = item.text
        } else {
            continue
        }
        val bubble = LayoutInflater.from(context).inflate(layout, list, false)
        if (bubble is TextView) {
            bubble.text = targetText(context, text, highlights, false)
        }
        list.addView(bubble)
    }
    // A long conversation scrolls inside the dialog.
    val scroll = ScrollView(context)
    scroll.addView(list)
    val builder = AlertDialog.Builder(context)
    builder.setView(scroll)
    builder.setPositiveButton(R.string.practice_close, null)
    builder.show()
}
