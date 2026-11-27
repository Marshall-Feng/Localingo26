package com.localingo.view.review

// ReviewScreen.kt
//
// What this file does: it draws the Review tab. It shows a ReviewState: at
// the top a card with Gallito and the spaced review (how many phrases are due and Start, or "Nothing to review today"
// and the next day), then the kept phrases by where they came from, newest first: a small title for each source over a
// card of short rows, each with the phrase, its meaning, how many times it was used and a speaker button ("Hear it").
// A tap on a row opens the phrase's sheet with its tags, its tip, "I used it" and Delete (after a question). When
// Today opened a phrase, the screen scrolls to it and opens its sheet. With phrases due, Gallito's hint guides to
// Start. It decides nothing.
//
// How it fits: ScreenFactory pairs it with ReviewPresenter (the ReviewActions it calls). The layout is
// review_screen.xml, with one row_review_group.xml and one row_list_card.xml for each source, and one
// row_review_phrase.xml for each phrase; the sheet is ReviewPhraseSheet.

import android.app.Dialog
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.review.ReviewActions
import com.localingo.controller.review.ReviewPhrase
import com.localingo.controller.review.ReviewState
import com.localingo.view.core.GallitoHint
import com.localingo.view.core.Screen
import com.localingo.view.core.confettiOnStage
import com.localingo.view.ui.Dialogs
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The Review tab, drawn in [context], calling [actions]. */
class ReviewScreen(context: Context, private val actions: ReviewActions) : Screen<ReviewState>(context) {

    override val root: View = View.inflate(context, R.layout.review_screen, null)

    // The views of the layout.
    private val scroll: ScrollView = root.findViewById(R.id.review_scroll)
    private val list: LinearLayout = root.findViewById(R.id.review_list)
    private val empty: View = root.findViewById(R.id.review_empty)
    private val dueBox: View = root.findViewById(R.id.review_due_box)
    private val due: TextView = root.findViewById(R.id.review_due)
    private val next: TextView = root.findViewById(R.id.review_next)
    private val start: Button = root.findViewById(R.id.review_start)
    private val duePicture: GallitoView = root.findViewById(R.id.review_due_picture)
    private val emptyPicture: GallitoView = root.findViewById(R.id.review_empty_picture)

    // Gallito's hint: he guides from the picture of the review to Start. The sheet of one phrase.
    private val hint: GallitoHint = GallitoHint(start, "review", duePicture)
    private val sheet: ReviewPhraseSheet = ReviewPhraseSheet(context, actions)

    // Purely visual memory: the phrase last scrolled to, and the delete question that is open.
    private var scrolledTo: String? = null
    private var dialog: Dialog? = null

    init {
        start.setOnClickListener({ actions.startReview() })
    }

    override fun render(state: ReviewState) {
        renderDue(state)
        list.removeAllViews()
        if (state.groups.isEmpty()) {
            empty.visibility = View.VISIBLE
        } else {
            empty.visibility = View.GONE
        }

        // Each source: its name, then one card with a row for each of its phrases (a thin line between two rows). The
        // row of the focused phrase is kept.
        var focusRow: View? = null
        for (group in state.groups) {
            val heading = LayoutInflater.from(context).inflate(R.layout.row_review_group, list, false) as TextView
            heading.text = group.label
            list.addView(heading)
            val card = LayoutInflater.from(context).inflate(R.layout.row_list_card, list, false) as LinearLayout
            list.addView(card)
            for (phrase in group.phrases) {
                if (card.childCount > 0) {
                    card.addView(LayoutInflater.from(context).inflate(R.layout.row_divider, card, false))
                }
                val row = rowOf(state, phrase, card)
                if (phrase.item.id == state.focused) {
                    focusRow = card
                }
                card.addView(row)
            }
        }

        // Today opened a phrase: the screen scrolls to it and opens its sheet, once for each phrase. "post" waits until
        // the rows are laid out, so the card's top is known.
        val target = focusRow
        val focused = state.focused
        if (target != null && focused != null && scrolledTo != focused) {
            scrolledTo = focused
            scroll.post({ scroll.smoothScrollTo(0, target.top) })
            sheet.show(state, focused)
        }
        if (state.focused == null) {
            scrolledTo = null
        }
        sheet.render(state)
        renderQuestion(state.confirmDelete)
        hint.update(state.needsReview)
        // "I used it" reached the week's goal: Gallito throws his confetti (once for each time the state says so).
        if (state.confetti > 0) {
            confettiOnStage(duePicture, state.confetti)
        }
    }

    // The spaced review at the top: how many phrases are due and Start, or "Nothing to review today" and the day of the
    // next review. Nothing while no phrase is kept.
    private fun renderDue(state: ReviewState) {
        if (state.groups.isEmpty()) {
            dueBox.visibility = View.GONE
        } else {
            dueBox.visibility = View.VISIBLE
        }
        if (state.dueToday > 0) {
            start.visibility = View.VISIBLE
        } else {
            start.visibility = View.GONE
        }
        // Gallito cheers when phrases are due, and sleeps when nothing is: a quiet day is never a reason to look sad.
        if (state.dueToday > 0) {
            duePicture.show(GallitoMood.CHEER)
        } else {
            duePicture.show(GallitoMood.SLEEPING)
        }
        emptyPicture.show(GallitoMood.WAVE)

        if (state.dueToday > 0) {
            due.text = context.resources.getQuantityString(R.plurals.review_due, state.dueToday, state.dueToday)
            next.visibility = View.GONE
            return
        }
        due.setText(R.string.review_nothing_due)
        val nextDay = state.nextReview
        if (nextDay == null) {
            next.visibility = View.GONE
            next.text = null
        } else {
            next.visibility = View.VISIBLE
            next.text = context.getString(R.string.review_next,
                nextDay.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)))
        }
    }

    // The row of one kept phrase, for the card [card]: its words, its meaning, how many times it was used (or the
    // notice right after "I used it"), and the speaker button. A tap on the row opens the phrase's sheet.
    private fun rowOf(state: ReviewState, phrase: ReviewPhrase, card: LinearLayout): View {
        val item = phrase.item
        val row = LayoutInflater.from(context).inflate(R.layout.row_review_phrase, card, false)
        row.findViewById<TextView>(R.id.review_phrase).text = item.text

        val meaning = row.findViewById<TextView>(R.id.review_meaning)
        meaning.text = item.meaning
        if (item.meaning.isEmpty()) {
            meaning.visibility = View.GONE
        } else {
            meaning.visibility = View.VISIBLE
        }

        val note = row.findViewById<TextView>(R.id.review_note)
        note.text = usesText(context, state, phrase)
        if (note.text.isEmpty()) {
            note.visibility = View.GONE
        } else {
            note.visibility = View.VISIBLE
        }

        // The speaker: hidden without a voice, and with no offline voice for the language (a speaker that can never
        // play would invite a tap that does nothing; the phrase's sheet says why). Its spoken name says when the
        // phone's voice is still getting ready.
        val noVoice = state.voiceTag != null && !state.voiceAvailable && !state.voiceStarting
        val hear = row.findViewById<ImageButton>(R.id.review_hear)
        if (state.voiceTag == null || noVoice) {
            hear.visibility = View.GONE
        } else {
            hear.visibility = View.VISIBLE
        }
        hear.contentDescription = context.getString(hearWords(state))
        hear.isEnabled = state.voiceAvailable
        hear.setOnClickListener({ actions.hear(item.id) })
        row.setOnClickListener({ sheet.show(state, item.id) })
        return row
    }

    // The question about deleting, as a dialog, made once for each question; it closes when no question is open.
    private fun renderQuestion(asking: String?) {
        if (asking == null) {
            closeDialog()
            return
        }
        if (dialog != null) {
            return
        }
        dialog = Dialogs.confirm(
            context,
            context.getString(R.string.review_delete_confirm),
            context.getString(R.string.action_yes),
            context.getString(R.string.action_no),
            { answered(true) },
            { answered(false) },
            true,
        )
    }

    // The learner answered the delete question ([yes] true: delete). The dialog is gone by itself.
    private fun answered(yes: Boolean) {
        dialog = null
        if (yes) {
            actions.confirm()
        } else {
            actions.cancel()
        }
    }

    // Closes the delete question when one is open.
    private fun closeDialog() {
        val open = dialog
        if (open != null) {
            open.dismiss()
        }
        dialog = null
    }

    // The question, the sheet and Gallito's hint go when the screen is hidden.
    override fun onHidden() {
        closeDialog()
        sheet.dismiss()
        hint.stop()
    }
}
