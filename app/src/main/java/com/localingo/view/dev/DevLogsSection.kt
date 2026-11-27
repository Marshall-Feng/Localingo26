package com.localingo.view.dev

// DevLogsSection.kt
//
// What this file does: it draws the logs of Developer options: the model attempts (the newest first; a tap opens the
// page of one attempt over the list, which shows what was sent and what came back), the repairs the code made by
// itself, and the last file write that failed. The page of one attempt is shown while the state has an open attempt.
//
// How it fits: DeveloperScreen makes it with the screen's view (its parts are dev_logs.xml and dev_attempt.xml) and
// calls render with every state; DeveloperScreen also lets the back gesture close the attempt page. A plain line of a
// list is row_day_line.xml (Today's line layout).

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.dev.AttemptDetail
import com.localingo.controller.dev.DevActions
import com.localingo.controller.dev.DevState
import com.localingo.view.ui.ItemRow
import com.localingo.view.ui.addRowWithLine

/** The logs section, inside the screen's view [root]. */
class DevLogsSection(root: View, context: Context, actions: DevActions) : DevSection(root, context, actions) {

    private val attempts: LinearLayout = root.findViewById(R.id.dev_attempts)
    private val repairs: LinearLayout = root.findViewById(R.id.dev_repairs)
    private val writeProblem: TextView = root.findViewById(R.id.dev_write_problem)

    init {
        root.findViewById<View>(R.id.attempt_close).setOnClickListener({ actions.closeAttempt() })
    }

    /** Draws the attempts, the repairs, the last failed write and the open attempt page of [state]. */
    override fun render(state: DevState) {
        // The attempts: one row each (step, model, time, and the error or "ok"), with a chevron that opens its page.
        attempts.removeAllViews()
        if (state.attempts.isEmpty()) {
            addRowWithLine(attempts, line(context.getString(R.string.dev_attempts_none)))
        }
        for (row in state.attempts) {
            var result = context.getString(R.string.dev_attempt_ok)
            val error = row.error
            if (error != null) {
                result = error
            }
            val item = ItemRow(context)
            item.show(context.getString(R.string.dev_attempt_row, row.step, row.model, row.millis, result), null, null,
                null, null)
            item.setOnTap(true, { actions.showAttempt(row.index) })
            addRowWithLine(attempts, item)
        }

        // The repairs: one line each; a whole step that was skipped says so.
        repairs.removeAllViews()
        if (state.repairs.isEmpty()) {
            addRowWithLine(repairs, line(context.getString(R.string.dev_repairs_none)))
        }
        for (repair in state.repairs) {
            val words: Int
            if (repair.fatal) {
                words = R.string.dev_repair_row_fatal
            } else {
                words = R.string.dev_repair_row
            }
            addRowWithLine(repairs, line(context.getString(words, repair.step, repair.text)))
        }

        // The last file write that failed, when one did.
        val problem = state.writeProblem
        if (problem == null) {
            writeProblem.visibility = View.GONE
            writeProblem.text = null
        } else {
            writeProblem.visibility = View.VISIBLE
            writeProblem.text = context.getString(R.string.dev_write_problem, problem)
        }
        renderDetail(state.detail)
    }

    // One line of [text] for a list in a card. The line's layout is one TextView, so the cast ("as") cannot fail.
    private fun line(text: String): View {
        val line = LayoutInflater.from(context).inflate(R.layout.row_day_line, null) as TextView
        line.text = text
        return line
    }

    // The page of one attempt ([detail]) over the list, or the list when no attempt is open (null).
    private fun renderDetail(detail: AttemptDetail?) {
        val pageView = root.findViewById<View>(R.id.dev_attempt_page)
        val listView = root.findViewById<View>(R.id.dev_page)
        if (detail == null) {
            pageView.visibility = View.GONE
            listView.visibility = View.VISIBLE
            return
        }
        pageView.visibility = View.VISIBLE
        listView.visibility = View.GONE
        root.findViewById<TextView>(R.id.attempt_head).text = context.getString(
            R.string.dev_attempt_detail,
            detail.step,
            detail.workflow,
            detail.model,
            detail.promptFile,
            detail.attempt,
            detail.millis,
        )
        val errorView = root.findViewById<TextView>(R.id.attempt_error)
        val error = detail.error
        if (error == null) {
            errorView.visibility = View.GONE
            errorView.text = null
        } else {
            errorView.visibility = View.VISIBLE
            errorView.text = context.getString(R.string.dev_attempt_error) + ": " + error
        }
        // The reply, or a line that says there was none (the call itself failed).
        val reply = detail.reply
        val replyView = root.findViewById<TextView>(R.id.attempt_reply)
        if (reply != null) {
            replyView.text = reply
        } else {
            replyView.text = context.getString(R.string.dev_attempt_none)
        }
        root.findViewById<TextView>(R.id.attempt_user).text = detail.user
        root.findViewById<TextView>(R.id.attempt_system).text = detail.system
    }
}
