package com.localingo.view.checkin

// ProgressRows.kt
//
// What this file does: it draws the progress list of the thinking page: three rows, one for each model step the
// learner waits for (understanding, the practice talk, the phrases). A step before the one that runs is done and names
// what it made (the situation's intended message, the talk's title, both from the chat); the one that runs turns, with
// "Waiting for the free model" under it during a rate-limit wait; the ones after it wait. It draws what the state
// gives and decides nothing.
//
// How it fits: ThinkingPage makes one for its three rows (thinking_row_1 to 3, each a row_progress.xml).

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.ai.framework.StepId
import com.localingo.controller.checkin.Busy
import com.localingo.controller.checkin.CardStatus
import com.localingo.controller.checkin.ChatItem

// The three marks a row can have.
private enum class Mark { DONE, NOW, LATER }

/** The three rows inside [root], with the words of [context]. */
class ProgressRows(private val context: Context, root: View) {

    // The three rows of the layout, in the order of the steps.
    private val rows: List<View> = listOf(
        root.findViewById(R.id.thinking_row_1),
        root.findViewById(R.id.thinking_row_2),
        root.findViewById(R.id.thinking_row_3),
    )

    // What each row says while its step runs (and, for the first two, if their result is missing when done).
    private val running: List<Int> = listOf(
        R.string.checkin_progress_understand,
        R.string.checkin_progress_talk,
        R.string.checkin_progress_phrases,
    )

    /** Draws the rows for [busy] (the step that runs) with the results of [chat]. */
    fun show(busy: Busy, chat: List<ChatItem>) {
        // The row of the step that runs: the translation and the profile update both belong to the phrases, and the
        // profile update comes after them, so all three rows are done then.
        val now: Int
        if (busy.step == StepId.UNDERSTAND) {
            now = 0
        } else if (busy.step == StepId.CONVERSATION) {
            now = 1
        } else if (busy.step == StepId.TRANSLATE) {
            now = 2
        } else {
            now = rows.size
        }
        for (index in rows.indices) {
            val row = rows[index]
            val mark: Mark
            if (index < now) {
                mark = Mark.DONE
            } else if (index == now) {
                mark = Mark.NOW
            } else {
                mark = Mark.LATER
            }
            showIf(row.findViewById(R.id.progress_done), mark == Mark.DONE)
            showIf(row.findViewById(R.id.progress_now), mark == Mark.NOW)
            showIf(row.findViewById(R.id.progress_later), mark == Mark.LATER)
            val text = row.findViewById<TextView>(R.id.progress_text)
            if (mark == Mark.DONE) {
                text.text = doneText(index, chat)
            } else {
                text.text = context.getString(running[index])
            }
            if (mark == Mark.LATER) {
                text.setTextAppearance(R.style.Text_Body_Soft)
            } else {
                text.setTextAppearance(R.style.Text_Body)
            }
            // The step that runs is bold, as in the design.
            if (mark == Mark.NOW) {
                text.setTypeface(null, Typeface.BOLD)
            } else {
                text.setTypeface(null, Typeface.NORMAL)
            }
            val note = row.findViewById<TextView>(R.id.progress_note)
            note.setText(R.string.checkin_progress_waiting)
            showIf(note, mark == Mark.NOW && busy.retryIn != null)
        }
    }

    // The words of a done row at [index]: what its step made, as [chat] holds it (the newest result that was not turned
    // down). The chat shows every result that was reached, so a done row finds its result; if not, the row keeps its
    // words.
    private fun doneText(index: Int, chat: List<ChatItem>): String {
        if (index == 0) {
            for (position in chat.size - 1 downTo 0) {
                val item = chat[position]
                if (item is ChatItem.Situation && item.status != CardStatus.REJECTED) {
                    return context.getString(R.string.checkin_progress_understood, item.result.intendedMessage)
                }
            }
            return context.getString(running[0])
        }
        if (index == 1) {
            for (position in chat.size - 1 downTo 0) {
                val item = chat[position]
                if (item is ChatItem.ConversationCard && item.status != CardStatus.REJECTED) {
                    return context.getString(R.string.checkin_progress_talk_done, item.result.title)
                }
            }
            return context.getString(running[1])
        }
        return context.getString(R.string.checkin_progress_phrases_done)
    }

    // Shows [view] when [shown] is true, else hides it.
    private fun showIf(view: View, shown: Boolean) {
        if (shown) {
            view.visibility = View.VISIBLE
        } else {
            view.visibility = View.GONE
        }
    }
}
