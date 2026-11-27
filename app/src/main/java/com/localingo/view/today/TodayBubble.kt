package com.localingo.view.today

// TodayBubble.kt
//
// What this file does: it fills Gallito's speech bubble on Today with his one line for now. While a check-in is open
// it says where it is: a tag in words ("Waiting for you", "Working", "Paused"), a title, a line for that place and the
// words the learner said, in quotes. A model problem (a busy free model, a step that failed) is never said here: such
// a check-in is simply ready to go on, and its own page shows the problem. "Set up Gallito" while no model can run a
// check-in, and that check-ins are off, are said the same way. Otherwise Gallito says the line the state gives him: a big line, and a small one under it, his own or
// the next step. Before a line is picked it says the day's question, or "You checked in today. Nice." It draws what
// the state gives and decides nothing.
//
// How it fits: TodayScreen makes one and calls render with every state. It fills gallito_bubble.xml, which
// today_screen.xml includes as the first part of Today's card, a box under big Gallito in the sky; the layout keeps the title to two lines and the line under it to three.

import android.content.Context
import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.core.OpenRun
import com.localingo.controller.core.RunPlace
import com.localingo.controller.today.BubbleLine
import com.localingo.controller.today.CheckInStatus
import com.localingo.controller.today.TodayLine
import com.localingo.controller.today.TodayState
import com.localingo.view.ui.BubbleFrame
import com.localingo.view.ui.placeText
import com.localingo.view.ui.appText

/** Gallito's bubble in [root], with words of [context]. */
class TodayBubble(private val context: Context, root: View) {

    private val tag: TextView = root.findViewById(R.id.bubble_tag)
    private val title: TextView = root.findViewById(R.id.bubble_title)
    private val line: TextView = root.findViewById(R.id.bubble_line)
    private val words: TextView = root.findViewById(R.id.bubble_words)

    // The bubble's frame: it draws the title big or in the card title style, and smaller when the stage's room is short.
    private val frame: BubbleFrame = root.findViewById(R.id.bubble_frame)

    /** Fills the bubble for [state]. */
    fun render(state: TodayState) {
        val status = state.checkIn
        val gallitoLine = state.bubble
        val open = status == CheckInStatus.RUNNING || status == CheckInStatus.WAITING || status == CheckInStatus.READY

        // Start from an empty bubble: no tag, no line, no words.
        tag.visibility = View.GONE
        line.visibility = View.GONE
        words.visibility = View.GONE

        if (open) {
            // An open check-in: where its run is, when the state says so, and what the learner said.
            showTitle(R.string.today_card_title_open, false)
            val run = state.open
            if (run != null) {
                showTitle(titleOf(run.place), false)
                tag.setText(placeText(run.place))
                tag.visibility = View.VISIBLE
                showLine(lineOf(run))
            } else {
                showLine(context.getString(statusLineOf(status)))
            }
            val said = state.openWords
            if (said != null && said.isNotBlank()) {
                words.text = context.getString(R.string.practice_quoted, said)
                words.visibility = View.VISIBLE
            }
        } else if (state.needsSetup) {
            // No model can run a check-in yet: Gallito asks to be set up (the main button opens the setup).
            showTitle(R.string.today_setup_title, false)
            showLine(context.getString(R.string.today_setup_text))
        } else if (gallitoLine != null) {
            // Gallito's line while no task is in progress.
            showGallitoLine(gallitoLine)
        } else if (status == CheckInStatus.NONE) {
            // The day's question, big.
            showTitle(R.string.today_question, true)
        } else if (status == CheckInStatus.DONE_TODAY) {
            showTitle(R.string.today_status_done, true)
        } else {
            // The only status left: check-ins are off.
            showTitle(R.string.today_status_off, false)
        }
    }

    // Gallito's [said] line: the big line, then his own small line or, under a greeting, the next step. The day's
    // question stands alone. Small lines are read with getText, which keeps any marks in the words.
    private fun showGallitoLine(said: TodayLine) {
        val line = said.line
        if (line == BubbleLine.WEEK_DAYS) {
            showTitleWords(context.getString(bigWordsOf(line), said.dayCount))
        } else {
            showTitleWords(context.getText(bigWordsOf(line)))
        }
        val small = smallWordsOf(line)
        val nextStep = said.nextStep
        if (small != 0) {
            showLine(appText(context, small))
        } else if (nextStep != null) {
            showLine(appText(context, nextWordsOf(nextStep)))
        }
    }

    // Sets the title to [words], meant big (the frame may draw it smaller on a short phone).
    private fun showTitleWords(words: CharSequence) {
        title.text = words
        frame.bigTitle = true
    }

    // Sets the title to the words [text]: big (the question style) when [big] is true, else the card title style,
    // which fits a title with a line under it.
    private fun showTitle(text: Int, big: Boolean) {
        title.setText(text)
        frame.bigTitle = big
    }

    // Shows [text] as the line under the title.
    private fun showLine(text: CharSequence) {
        line.text = text
        line.visibility = View.VISIBLE
    }

    // The line for each status, when the state does not say where the run is.
    private fun statusLineOf(status: CheckInStatus): Int {
        return when (status) {
            CheckInStatus.NONE -> R.string.today_question
            CheckInStatus.RUNNING -> R.string.today_status_running
            CheckInStatus.WAITING -> R.string.today_status_waiting
            CheckInStatus.READY -> R.string.today_status_ready
            CheckInStatus.DONE_TODAY -> R.string.today_status_done
            CheckInStatus.OFF -> R.string.today_status_off
        }
    }

    // The title for where the run is.
    private fun titleOf(place: RunPlace): Int {
        return when (place) {
            RunPlace.WAITING -> R.string.today_card_title_waiting
            RunPlace.WORKING -> R.string.today_card_title_open
            RunPlace.NEEDS_RETRY -> R.string.today_card_title_open
            RunPlace.PAUSED -> R.string.today_card_title_open
        }
    }

    // The line under the title: what the run is doing. Today's state never carries a model problem or a rate limit's
    // seconds (TodayStateBuilder.todayRunOf), so the line never names one: a failed step reads as ready to go on. The
    // paused line names "Continue", drawn as a mention while the keyword colors are on.
    private fun lineOf(run: OpenRun): CharSequence {
        return when (run.place) {
            RunPlace.WAITING -> context.getString(R.string.today_status_waiting)
            RunPlace.WORKING -> context.getString(R.string.today_status_running)
            RunPlace.NEEDS_RETRY -> context.getString(R.string.today_status_ready)
            RunPlace.PAUSED -> appText(context, R.string.today_status_paused)
        }
    }
}
