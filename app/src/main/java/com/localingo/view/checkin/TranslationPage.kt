package com.localingo.view.checkin

// TranslationPage.kt
//
// What this file does: it draws the page where the learner checks the translation when it waits, "Check your
// phrases" (step 3 of 4). It waits only when the learner stepped in earlier (turned a result down, asked again, went
// back) or a safety note came, and Gallito says which in one line (with a note, the note itself comes first). The card
// shows the learner's sentence in its simple and fuller versions with their tone and region, and the key phrases with
// their function, tone and region; when the state gives no key phrases, it shows how many phrases were made instead.
// The buttons: "Looks good" (the learner's yes) and "Make another translation". It decides nothing.
//
// How it fits: CheckInScreen makes one and shows it while the translation waits (InputBar.Confirm for the translate
// step). Its layout is checkin_translation.xml; a key phrase is row_key_phrase.xml.

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.checkin.CheckInActions
import com.localingo.controller.checkin.CheckInState
import com.localingo.controller.checkin.ChatItem
import com.localingo.controller.checkin.KeyLine
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.LabelKind
import com.localingo.view.ui.PhraseLabel
import com.localingo.view.ui.toneName
import com.localingo.view.ui.ownText
import com.localingo.view.ui.targetText

/** The translation page, with the words of [context], calling [actions]. */
class TranslationPage(private val context: Context, actions: CheckInActions) {

    /** The page's view tree. */
    val root: View = View.inflate(context, R.layout.checkin_translation, null)

    // 1. Find the views. Gallito's line and the safety note are small included layouts with their own ids.
    private val header: AppHeader = root.findViewById(R.id.translation_header)
    private val says: View = root.findViewById(R.id.translation_says)
    private val gallito: GallitoView = says.findViewById(R.id.says_gallito)
    private val saysText: TextView = says.findViewById(R.id.says_text)
    private val note: View = root.findViewById(R.id.translation_note)
    private val noteText: TextView = note.findViewById(R.id.safety_note_text)
    private val simple: TextView = root.findViewById(R.id.translation_simple)
    private val fullerBox: View = root.findViewById(R.id.translation_fuller_box)
    private val fuller: TextView = root.findViewById(R.id.translation_fuller)
    private val labels: ChipRow = root.findViewById(R.id.translation_labels)
    private val count: TextView = root.findViewById(R.id.translation_count)
    private val phrasesPart: View = root.findViewById(R.id.translation_phrases_part)
    private val phrases: LinearLayout = root.findViewById(R.id.translation_phrases)

    init {
        // 2. Connect the clicks.
        root.findViewById<View>(R.id.translation_yes).setOnClickListener({ actions.approve() })
        root.findViewById<View>(R.id.translation_again).setOnClickListener({ actions.makeAnotherTranslation() })
    }

    /** 3. Draws [state]: the translation that waits (the newest in the chat). */
    fun show(state: CheckInState) {
        showStep(header, context, context.getString(R.string.checkin_title_check_phrases), FlowStep.TALK, null)
        var card: ChatItem.Translation? = null
        for (item in state.chat) {
            if (item is ChatItem.Translation) {
                card = item
            }
        }
        if (card == null) {
            return
        }

        // A translation waits for one of two reasons: a safety note, or the learner stepped in earlier.
        val hasNote = card.safetyNote.isNotBlank()
        if (hasNote) {
            saysText.setText(R.string.checkin_translation_why_note)
        } else {
            saysText.setText(R.string.checkin_translation_why)
        }
        showIf(note, hasNote)
        noteText.text = card.safetyNote

        val main = card.main
        if (main == null) {
            simple.text = ""
        } else {
            simple.text = targetText(context, main, state.highlights, true)
        }
        val fullerText = card.fuller
        showIf(fullerBox, fullerText != null && fullerText.isNotBlank())
        if (fullerText == null) {
            fuller.text = null
        } else {
            fuller.text = targetText(context, fullerText, state.highlights, true)
        }
        labels.showTags(labelsOf("", card.tone))

        // Without key phrases the page says how many phrases were made.
        showIf(count, card.phrases.isEmpty())
        count.text = context.resources.getQuantityString(R.plurals.translation_count, card.phraseCount,
            card.phraseCount)
        showIf(phrasesPart, card.phrases.isNotEmpty())
        showPhrases(card.phrases, state)
        // The page waits calmly, with or without a note.
        gallito.show(GallitoMood.IDLE)
    }

    // One row for each key phrase of [lines]: the phrase, its meaning (with the keyword colors of [state]), and its
    // labels as tags.
    private fun showPhrases(lines: List<KeyLine>, state: CheckInState) {
        phrases.removeAllViews()
        for (line in lines) {
            val row = LayoutInflater.from(context).inflate(R.layout.row_key_phrase, phrases, false)
            row.findViewById<TextView>(R.id.key_target).text = targetText(context, line.target, state.highlights, true)
            row.findViewById<TextView>(R.id.key_meaning).text = ownText(context, line.meaning, state.highlights)
            row.findViewById<ChipRow>(R.id.key_tags).showTags(labelsOf(line.function, line.tone))
            phrases.addView(row)
        }
    }

    // The tags of a phrase: its [function] and [tone], in that order; only the ones the model gave (not blank). The
    // tone is shown in the app's words. The model's region is kept in the data and never shown: this version has no
    // dialects. A phrase with no tag at all hides its row (ChipRow.showTags).
    private fun labelsOf(function: String, tone: String): List<PhraseLabel> {
        val tags = ArrayList<PhraseLabel>()
        if (function.isNotBlank()) {
            tags.add(PhraseLabel(LabelKind.FUNCTION, function))
        }
        if (tone.isNotBlank()) {
            tags.add(PhraseLabel(LabelKind.TONE, toneName(context, tone)))
        }
        return tags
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
