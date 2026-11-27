package com.localingo.view.review

// ReviewRoundScreen.kt
//
// What this file does: it draws a round of the spaced review. Before Show it asks the card: what the phrase means
// (large), what it is used for, where it came from, an optional box to type it first, and Show. After Show it shows
// what was typed, the phrase card (labels and culture tip as in Review) with "Hear it", and Again and Got it. At the
// end a summary (ReviewRoundSummary). The box keeps its text across a rotation because the presenter holds it; nothing
// here speaks unless "Hear it" is tapped. It decides nothing.
//
// How it fits: ScreenFactory pairs it with ReviewRoundPresenter (the ReviewRoundActions it calls). The layout is
// review_round_screen.xml, with review_round_card.xml and review_round_summary.xml.

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.review.ReviewRoundActions
import com.localingo.controller.review.ReviewRoundState
import com.localingo.model.app.PhraseItem
import com.localingo.view.core.Screen
import com.localingo.view.core.expressOnStage
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.GallitoExpression
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.phraseLabels
import com.localingo.view.ui.ownText
import com.localingo.view.ui.ownTextInside
import com.localingo.view.ui.slantedText
import com.localingo.view.ui.targetText

// Gallito's beat after an answer lasts one second, then he thinks again.
private const val BEAT_MS: Long = 1000L

/** A round of the spaced review, drawn in [context], calling [actions]. */
class ReviewRoundScreen(context: Context, private val actions: ReviewRoundActions) :
    Screen<ReviewRoundState>(context) {

    override val root: View = View.inflate(context, R.layout.review_round_screen, null)

    // The views of the layout.
    private val cardPage: View = root.findViewById(R.id.round_card_page)
    private val gallito: GallitoView = root.findViewById(R.id.says_gallito)
    private val header: AppHeader = root.findViewById(R.id.round_bar)
    private val repeat: View = root.findViewById(R.id.round_repeat)
    private val question: View = root.findViewById(R.id.round_question)
    private val meaning: TextView = root.findViewById(R.id.round_meaning)
    private val function: TextView = root.findViewById(R.id.round_function)
    private val from: TextView = root.findViewById(R.id.round_from)
    private val box: EditText = root.findViewById(R.id.round_box)
    private val answer: View = root.findViewById(R.id.round_answer)
    private val typed: TextView = root.findViewById(R.id.round_typed)
    private val phrase: TextView = root.findViewById(R.id.round_phrase)
    private val phraseMeaning: TextView = root.findViewById(R.id.round_phrase_meaning)
    private val tip: TextView = root.findViewById(R.id.round_tip)
    private val labels: ChipRow = root.findViewById(R.id.round_labels)
    private val hear: Button = root.findViewById(R.id.round_hear)
    private val noVoiceLine: TextView = root.findViewById(R.id.round_no_voice)
    private val pronunciation: TextView = root.findViewById(R.id.round_pronunciation)
    private val summary: View = root.findViewById(R.id.round_summary)
    private val summaryPage: ReviewRoundSummary = ReviewRoundSummary(root, context, actions)

    // Purely visual memory: the position of the card after which Gallito took his beat (so typing in the box does not
    // play it again), and whether the screen itself is putting the presenter's text in the box (that is not reported
    // back as something the learner typed).
    private var beatAt: Int = -1
    private var filling: Boolean = false

    init {
        hear.setOnClickListener({ actions.hear() })
        // Gallito's question in the bubble beside him.
        root.findViewById<TextView>(R.id.says_text).setText(R.string.round_say_it)
        root.findViewById<View>(R.id.round_show).setOnClickListener({ actions.show() })
        root.findViewById<View>(R.id.round_again).setOnClickListener({ actions.again() })
        root.findViewById<View>(R.id.round_got_it).setOnClickListener({ actions.gotIt() })
        box.addTextChangedListener(BoxWatcher())
    }

    // Tells the presenter every text the learner types in the box.
    private inner class BoxWatcher : TextWatcher {
        override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {
        }

        override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
        }

        override fun afterTextChanged(text: Editable?) {
            if (!filling) {
                actions.type(text.toString())
            }
        }
    }

    override fun render(state: ReviewRoundState) {
        val item = state.card
        if (item == null) {
            cardPage.visibility = View.GONE
        } else {
            cardPage.visibility = View.VISIBLE
        }
        val roundSummary = state.summary
        if (roundSummary == null) {
            summary.visibility = View.GONE
        } else {
            summary.visibility = View.VISIBLE
        }
        // The header's card count and bar are for a card; the summary has neither.
        if (item == null) {
            header.show(context.getString(R.string.tab_review), context.getString(R.string.round_title))
        }
        if (roundSummary != null) {
            summaryPage.render(roundSummary.cards, roundSummary.gotIt, roundSummary.stillDue)
            beatAt = -1
        }
        if (item == null) {
            return
        }

        // Gallito thinks before Show; after an answer he takes one beat (happy for Got it, cheering for Again: never a
        // sad face for an answer the learner chose), then thinks again.
        val given = state.answer
        if (state.turned) {
            gallito.show(GallitoMood.IDLE)
        } else if (given != null) {
            if (beatAt != state.position) {
                beatAt = state.position
                if (given) {
                    gallito.pulse(GallitoMood.HAPPY, GallitoMood.THINKING, BEAT_MS)
                } else {
                    gallito.pulse(GallitoMood.CHEER, GallitoMood.THINKING, BEAT_MS)
                }
            }
        } else {
            gallito.show(GallitoMood.THINKING)
            // He asks the card's question: a curious look, once for each card.
            expressOnStage(gallito, GallitoExpression.CURIOUS, state.position)
        }

        header.show(context.getString(R.string.tab_review), context.getString(R.string.round_title),
            context.getString(R.string.round_position, state.position, state.length), state.position, state.length)
        repeat.visibility = visibleIf(state.repeat)
        question.visibility = visibleIf(!state.turned)
        answer.visibility = visibleIf(state.turned)
        meaning.text = item.meaning
        function.text = context.getString(R.string.round_function, item.function)
        function.visibility = visibleIf(item.function.isNotEmpty())
        from.text = context.getString(R.string.round_from, item.source.label)
        from.visibility = visibleIf(item.source.label.isNotEmpty())

        // The box shows what the presenter holds (a new card empties it; a rotation brings the text back). The text is
        // put in only when it differs, so the cursor stays where it is.
        if (box.text.toString() != state.typed) {
            filling = true
            box.setText(state.typed)
            box.setSelection(box.text.length)
            filling = false
        }
        if (state.turned) {
            renderAnswer(state, item)
        }
    }

    // After Show: what was typed (when something was), the phrase card, how to say it, and "Hear it".
    private fun renderAnswer(state: ReviewRoundState, item: PhraseItem) {
        typed.visibility = visibleIf(state.typed.isNotEmpty())
        typed.text = context.getString(R.string.round_typed, state.typed)
        // The keyword colors: another kept phrase inside this one, the learned words in its meaning and tip.
        phrase.text = targetText(context, item.text, state.highlights, true)
        phraseMeaning.text = ownText(context, item.meaning, state.highlights)
        tip.text = ownTextInside(context, context.getString(R.string.ui_phrase_tip, item.cultureTip), item.cultureTip,
            state.highlights)
        tip.visibility = visibleIf(item.cultureTip.isNotEmpty())
        // The tone and job of the phrase as tags (no tags: the row hides).
        labels.showTags(phraseLabels(context, item))
        val how = item.current.pronunciation
        pronunciation.visibility = visibleIf(how.isNotBlank())
        // How to say it is slanted with the keyword colors on, so it never reads as the meaning.
        pronunciation.text = slantedText(context.getString(R.string.round_pronunciation, how), state.highlights)

        // "Hear it": hidden for a language the phone has no name for. With no offline voice the key gives way to a
        // line that says so (no key that does nothing); while the voice is getting ready the key is off and says so.
        val noVoice = state.voiceTag != null && !state.voiceAvailable && !state.voiceStarting
        hear.visibility = visibleIf(state.voiceTag != null && !noVoice)
        noVoiceLine.visibility = visibleIf(noVoice)
        hear.isEnabled = state.voiceAvailable
        if (state.voiceAvailable) {
            hear.setText(R.string.review_hear)
        } else {
            hear.setText(R.string.review_hear_starting)
        }
    }
}

// VISIBLE when [shown] is true, else GONE.
private fun visibleIf(shown: Boolean): Int {
    if (shown) {
        return View.VISIBLE
    }
    return View.GONE
}
