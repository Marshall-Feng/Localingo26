package com.localingo.view.practice

// PracticeDonePage.kt
//
// What this file does: it draws the page at the end of the practice (Figma "Interface 1.3.10 Practice result"):
// Gallito happy, "Well done.", each phrase the learner kept with "I used it", the green row "Saved to Review.", the
// optional rating, and "Practice another phrase" and "Back to Today". When there is nothing to practice it says so. It
// draws what the state gives and decides nothing.
//
// How it fits: PracticeScreen makes one and shows it in place of the turn page when the talk is over or missing. Its
// layout is practice_done.xml; a kept phrase is row_kept_phrase.xml; the rating is the shared RatingBox.

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.practice.PracticeActions
import com.localingo.controller.practice.PracticeState
import com.localingo.view.core.bigMomentOnStage
import com.localingo.view.core.celebrateOnStage
import com.localingo.view.core.confettiOnStage
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.RatingBox

/** The end page, with the words of [context], calling [actions]. */
class PracticeDonePage(private val context: Context, private val actions: PracticeActions) {

    /** The page's view tree. */
    val root: View = View.inflate(context, R.layout.practice_done, null)

    // 1. Find the views.
    private val header: AppHeader = root.findViewById(R.id.done_header)
    private val gallito: GallitoView = root.findViewById(R.id.done_gallito)
    private val text: TextView = root.findViewById(R.id.done_text)
    private val phrasesTitle: View = root.findViewById(R.id.done_phrases_title)
    private val phrases: LinearLayout = root.findViewById(R.id.done_phrases)
    private val rating: RatingBox = root.findViewById(R.id.done_rating)
    private val info: View = root.findViewById(R.id.done_info)
    private val infoText: TextView = root.findViewById(R.id.done_info_text)
    private val again: View = root.findViewById(R.id.done_again)

    // Purely visual memory: whether Gallito celebrated this ending already (a screen drawn again does not celebrate
    // again).
    private var celebrated: Boolean = false

    init {
        // 2. Connect the clicks.
        again.setOnClickListener({ actions.practiceAgain() })
        root.findViewById<View>(R.id.done_today).setOnClickListener({ actions.finish() })
        rating.onRate = { answer -> actions.rate(answer) }
        rating.onSkip = { actions.skipRating() }
    }

    /** 3. Draws [state]. */
    fun show(state: PracticeState) {
        // The last of the three practice steps is done: the bar is full.
        header.show(state.title, context.getString(R.string.practice_done_title),
            context.getString(R.string.practice_done_step), 3, 3)
        if (state.missing) {
            text.setText(R.string.practice_missing)
            again.visibility = View.GONE
        } else {
            text.setText(R.string.practice_over)
            again.visibility = View.VISIBLE
        }
        // What was added is a success: Gallito celebrates once (with a flight in the sky above the card), then is happy;
        // with nothing to practice he only waves.
        if (state.missing) {
            gallito.show(GallitoMood.WAVE)
        } else if (celebrated) {
            gallito.show(GallitoMood.HAPPY)
        } else {
            gallito.show(GallitoMood.CELEBRATE)
            // The end of the learner's first practice is a big moment instead: Gallito beams face to face.
            val moment = state.bigMoment
            if (moment != null) {
                bigMomentOnStage(gallito, moment, surprised = false)
            } else {
                celebrateOnStage(gallito)
            }
            celebrated = true
        }
        rating.show(state.rating)

        // "I used it" for the phrases of this check-in that the learner kept.
        val showKept = !state.missing && state.kept.isNotEmpty()
        showIf(phrasesTitle, showKept)
        phrases.removeAllViews()
        if (showKept) {
            for (phrase in state.kept) {
                val row = LayoutInflater.from(context).inflate(R.layout.row_kept_phrase, phrases, false)
                row.findViewById<TextView>(R.id.kept_text).text = phrase.text
                row.findViewById<View>(R.id.kept_used).setOnClickListener({ actions.used(phrase.id) })
                phrases.addView(row)
            }
        }
        // The row under the card: that the phrases are in Review, or that one was just added to the week.
        showIf(info, showKept)
        if (state.usedNotice) {
            infoText.setText(R.string.review_used_notice)
        } else {
            infoText.setText(R.string.practice_saved_review)
        }
        // "I used it" reached the week's goal: Gallito throws his confetti (once for each time the state says so).
        if (state.confetti > 0) {
            confettiOnStage(gallito, state.confetti)
        }
    }

    /** Lets the next ending celebrate again (the learner practices again). */
    fun reset() {
        celebrated = false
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
