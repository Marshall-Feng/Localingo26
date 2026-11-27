package com.localingo.view.review

// ReviewRoundSummary.kt
//
// What this file does: it draws the end of a round of the spaced review: Gallito celebrating, the number of cards (or
// "nothing to review"), how many were "Got it" the first time, how many are still due, and the buttons "Another round"
// and "Done". It decides nothing.
//
// How it fits: ReviewRoundScreen makes one and calls render when the round is over. It draws the part
// review_round_summary.xml of review_round_screen.xml.

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.review.ReviewRoundActions
import com.localingo.view.core.celebrateOnStage
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView

/** The summary part of [root], with words of [context], calling [actions]. */
class ReviewRoundSummary(root: View, private val context: Context, private val actions: ReviewRoundActions) {

    private val gallito: GallitoView = root.findViewById(R.id.round_summary_gallito)
    private val title: TextView = root.findViewById(R.id.round_summary_title)
    private val gotItLine: TextView = root.findViewById(R.id.round_summary_got_it)
    private val due: TextView = root.findViewById(R.id.round_summary_due)
    private val another: Button = root.findViewById(R.id.round_another)

    init {
        another.setOnClickListener({ actions.anotherRound() })
        root.findViewById<View>(R.id.round_done).setOnClickListener({ actions.close() })
    }

    /** Draws the summary: [cards] asked, [gotIt] right the first time, [stillDue] still waiting. */
    fun render(cards: Int, gotIt: Int, stillDue: Int) {
        gallito.show(GallitoMood.CELEBRATE)
        if (cards == 0) {
            title.setText(R.string.round_summary_empty)
            gotItLine.visibility = View.GONE
        } else {
            // A round done: Gallito celebrates with a flight in the sky above the card (once per showing).
            celebrateOnStage(gallito)
            val count = context.resources.getQuantityString(R.plurals.round_summary_cards, cards, cards)
            title.text = context.getString(R.string.round_summary_title, count)
            gotItLine.visibility = View.VISIBLE
        }
        gotItLine.text = context.getString(R.string.round_summary_got_it, gotIt)
        due.text = context.resources.getQuantityString(R.plurals.round_summary_due, stillDue, stillDue)
        // "Another round" only when cards are still due.
        if (stillDue == 0) {
            due.visibility = View.GONE
            another.visibility = View.GONE
        } else {
            due.visibility = View.VISIBLE
            another.visibility = View.VISIBLE
        }
    }
}
