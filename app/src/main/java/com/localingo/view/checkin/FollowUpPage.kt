package com.localingo.view.checkin

// FollowUpPage.kt
//
// What this file does: it draws Gallito's follow-up question (the chosen design D-1; Figma "Interface
// 1.3.2", where the learner's first answer shows as their bubble). The understanding step asks it only when what the
// learner said is not enough to write the talk, at most twice, never after a rejection, in the learner's own language.
// The page shows the learner's words and earlier answers as their bubbles, "1 of 2", the question, what Gallito will go
// on with if the learner skips (when the state gives it) and the box. "Answer" sends the box; "Skip this question"
// ends the questions and goes on with Gallito's guess. A new question starts with an empty box. It decides nothing.
//
// How it fits: CheckInScreen makes one and shows it while the bar is InputBar.FollowUp. Its layout is
// checkin_follow_up.xml; a bubble is row_turn_learner.xml.

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.checkin.CheckInActions
import com.localingo.controller.checkin.CheckInState
import com.localingo.controller.checkin.InputBar
import com.localingo.view.core.expressOnStage
import com.localingo.view.core.typingOnStage
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.GallitoExpression
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView

/** The follow-up page, with the words of [context], calling [actions]. */
class FollowUpPage(private val context: Context, actions: CheckInActions) {

    /** The page's view tree. */
    val root: View = View.inflate(context, R.layout.checkin_follow_up, null)

    // 1. Find the views.
    private val header: AppHeader = root.findViewById(R.id.follow_header)
    private val gallito: GallitoView = root.findViewById(R.id.follow_gallito)
    private val answers: LinearLayout = root.findViewById(R.id.follow_answers)
    private val number: TextView = root.findViewById(R.id.follow_number)
    private val question: TextView = root.findViewById(R.id.follow_question)
    private val guess: TextView = root.findViewById(R.id.follow_guess)
    private val box: EditText = root.findViewById(R.id.follow_box)

    // Purely visual memory: the question the box was emptied for (its number and text), so a redraw keeps what the
    // learner is typing. -1 and null: none yet.
    private var askedNumber: Int = -1
    private var askedText: String? = null

    init {
        // 2. Connect the clicks.
        root.findViewById<View>(R.id.follow_answer).setOnClickListener({ actions.answerFollowUp(box.text.toString()) })
        root.findViewById<View>(R.id.follow_skip).setOnClickListener({ actions.skipFollowUp() })
        // Gallito takes notes on a tiny pad while the learner types here.
        typingOnStage(box)
    }

    /** 3. Draws [state] (only while it asks a follow-up question). */
    fun show(state: CheckInState) {
        val bar = state.bar
        if (bar !is InputBar.FollowUp) {
            return
        }
        showStep(header, context, context.getString(R.string.checkin_title_follow_up), FlowStep.TELL, null)
        // The learner's words and earlier answers, each as their bubble.
        answers.removeAllViews()
        for (answer in bar.answers) {
            val bubble = LayoutInflater.from(context).inflate(R.layout.row_turn_learner, answers, false)
            if (bubble is TextView) {
                bubble.text = answer
            }
            answers.addView(bubble)
        }
        number.text = context.getString(R.string.checkin_follow_number, bar.number, bar.of)
        question.text = bar.question
        val guessed = bar.guess
        if (guessed == null || guessed.isBlank()) {
            guess.visibility = View.GONE
        } else {
            guess.visibility = View.VISIBLE
        }
        if (guessed == null) {
            guess.text = null
        } else {
            guess.text = context.getString(R.string.checkin_follow_guess, guessed)
        }
        // A new question starts with an empty box.
        if (askedNumber != bar.number || askedText != bar.question) {
            box.setText("")
            askedNumber = bar.number
            askedText = bar.question
        }
        // He waits for the answer at rest, as on the first question, with a curious look once for each question.
        gallito.show(GallitoMood.IDLE)
        expressOnStage(gallito, GallitoExpression.CURIOUS, bar.question)
    }
}
