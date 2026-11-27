package com.localingo.view.review

// ReviewPhraseSheet.kt
//
// What this file does: it is the sheet of one kept phrase in Review, fixed to the bottom of the window: the phrase,
// what it means, its labels (tone, function), the culture tip, how many times it was used (or, right after "I
// used it", the notice), and the buttons "Hear it", "I used it" (the main button) and Delete (red). Delete closes the
// sheet and asks the presenter, which asks the learner first. It draws what it is given and decides nothing.
//
// How it fits: ReviewScreen makes one, opens it when a phrase row is tapped (or when Today opened a kept phrase), and
// gives it every new state while it is open. Its layout is review_phrase_sheet.xml.

import android.app.Dialog
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.review.ReviewActions
import com.localingo.controller.review.ReviewPhrase
import com.localingo.controller.review.ReviewState
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.phraseLabels

/** The sheet of one kept phrase over [context]'s window; its buttons call [actions]. */
class ReviewPhraseSheet(private val context: Context, private val actions: ReviewActions) {

    // The sheet that is open and the id of its phrase, or null.
    private var dialog: Dialog? = null
    private var phraseId: String? = null

    /** Opens the sheet for the phrase [id] of [state]. A sheet that is open is closed first. */
    fun show(state: ReviewState, id: String) {
        dismiss()
        val sheet = Dialog(context, R.style.Theme_Localingo_Sheet)
        sheet.setContentView(R.layout.review_phrase_sheet)
        sheet.findViewById<View>(R.id.sheet_close).setOnClickListener({ sheet.dismiss() })
        sheet.findViewById<View>(R.id.sheet_hear).setOnClickListener({ actions.hear(id) })
        sheet.findViewById<View>(R.id.sheet_used).setOnClickListener({ actions.used(id) })
        sheet.findViewById<View>(R.id.sheet_delete).setOnClickListener({
            // The question about deleting comes from the screen, over the page, once the sheet is gone.
            sheet.dismiss()
            actions.askDelete(id)
        })

        // Fixed to the bottom, as wide as the window.
        val window = sheet.window
        if (window != null) {
            window.setGravity(Gravity.BOTTOM)
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        sheet.setOnDismissListener({
            dialog = null
            phraseId = null
        })
        dialog = sheet
        phraseId = id
        if (!fill(sheet, state, id)) {
            dismiss()
            return
        }
        sheet.show()
    }

    /** Draws [state] again in the sheet when it is open; closes it when its phrase is gone (deleted). */
    fun render(state: ReviewState) {
        val open = dialog
        val id = phraseId
        if (open != null && id != null) {
            if (!fill(open, state, id)) {
                dismiss()
            }
        }
    }

    /** Closes the sheet if it is open. */
    fun dismiss() {
        val open = dialog
        if (open != null) {
            open.dismiss()
        }
        dialog = null
        phraseId = null
    }

    // Fills [sheet] with the phrase [id] of [state]. Returns false when the state has no such phrase.
    private fun fill(sheet: Dialog, state: ReviewState, id: String): Boolean {
        val phrase = findPhrase(state, id)
        if (phrase == null) {
            return false
        }
        val item = phrase.item
        sheet.findViewById<TextView>(R.id.sheet_phrase).text = item.text

        val meaning = sheet.findViewById<TextView>(R.id.sheet_meaning)
        meaning.text = item.meaning
        showIf(meaning, item.meaning.isNotEmpty())

        // The tone and job of the phrase as tags (no tags: the row hides).
        sheet.findViewById<ChipRow>(R.id.sheet_labels).showTags(phraseLabels(context, item))

        val tip = sheet.findViewById<TextView>(R.id.sheet_tip)
        tip.text = context.getString(R.string.ui_phrase_tip, item.cultureTip)
        showIf(tip, item.cultureTip.isNotEmpty())

        val note = sheet.findViewById<TextView>(R.id.sheet_note)
        note.text = usesText(context, state, phrase)
        showIf(note, note.text.isNotEmpty())

        // "Hear it": hidden for a language the phone has no name for. With no offline voice the key gives way to a
        // line that says so (no key that does nothing); while the voice is getting ready the key is off and says so.
        val noVoice = state.voiceTag != null && !state.voiceAvailable && !state.voiceStarting
        val hear = sheet.findViewById<Button>(R.id.sheet_hear)
        showIf(hear, state.voiceTag != null && !noVoice)
        showIf(sheet.findViewById(R.id.sheet_no_voice), noVoice)
        hear.setText(hearWords(state))
        hear.isEnabled = state.voiceAvailable
        return true
    }

    // The phrase with the id [id] in [state], or null.
    private fun findPhrase(state: ReviewState, id: String): ReviewPhrase? {
        for (group in state.groups) {
            for (phrase in group.phrases) {
                if (phrase.item.id == id) {
                    return phrase
                }
            }
        }
        return null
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

/**
 * How many times [phrase] was used ("Used 2 times"), with, right after "I used it", the notice before it ("Added to
 * your week"); empty when there is nothing to say. Words of [context]; [state] says which phrase was just used.
 */
internal fun usesText(context: Context, state: ReviewState, phrase: ReviewPhrase): String {
    var uses = ""
    if (phrase.timesUsed > 0) {
        uses = context.resources.getQuantityString(R.plurals.review_times_used, phrase.timesUsed, phrase.timesUsed)
    }
    if (state.justUsed != phrase.item.id) {
        return uses
    }
    if (uses.isEmpty()) {
        return context.getString(R.string.review_used_notice)
    }
    // The notice, then the times used, joined as the app language writes two sentences.
    return context.getString(R.string.join_sentence_after_notice, context.getString(R.string.review_used_notice), uses)
}

/** The words of "Hear it" for [state]: ready, getting the voice ready, or no offline voice. */
internal fun hearWords(state: ReviewState): Int {
    if (state.voiceAvailable) {
        return R.string.review_hear
    }
    if (state.voiceStarting) {
        return R.string.review_hear_starting
    }
    return R.string.review_hear_none
}
