package com.localingo.view.checkin

// DonePage.kt
//
// What this file does: it draws the finished check-in, the payoff (design 06; the chosen designs D-6 and D-7,
//). Gallito says the phrases are ready; "Now you can say it" shows the sentence the learner could not say,
// in the language learned, with its meaning and key phrases; "Gallito will remember" lists what the profile update
// added, with where to see and delete it (above the payoff, so it is never under the pinned bar); then the optional
// rating. "See your phrases" is the one main button: the phrases first, then "Start practice"
// there keeps them and opens the chat (the Figma order). A Diary note's check-in leads to "Try to say it" instead, with
// "See your new phrases" second. A session with a safety note is calm: no profile card (nothing of it is kept), one quiet
// line that says so, and Gallito at rest. Each fact of "Gallito will remember" is on its own line and starts with a
// capital letter (the chosen design "Capitalize, one per line"); the facts are short phrases the model
// proposed, so the page only dresses them. It decides nothing.
//
// How it fits: CheckInScreen makes one and shows it while the bar is InputBar.Done. Its layout is checkin_done.xml;
// a key phrase is row_key_phrase.xml; the rating is the shared RatingBox.

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.checkin.CheckInActions
import com.localingo.controller.checkin.CheckInState
import com.localingo.controller.checkin.ChatItem
import com.localingo.controller.checkin.InputBar
import com.localingo.controller.core.BigMoment
import com.localingo.view.core.bigMomentOnStage
import com.localingo.view.core.celebrateOnStage
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.RatingBox
import java.util.Locale
import com.localingo.view.ui.ownText
import com.localingo.view.ui.targetText

/** The done page, with the words of [context], calling [actions]. */
class DonePage(private val context: Context, actions: CheckInActions) {

    /** The page's view tree. */
    val root: View = View.inflate(context, R.layout.checkin_done, null)

    // 1. Find the views. Gallito's line is a small included layout with its own ids.
    private val header: AppHeader = root.findViewById(R.id.done_header)
    private val says: View = root.findViewById(R.id.done_says)
    private val gallito: GallitoView = says.findViewById(R.id.says_gallito)
    private val saysText: TextView = says.findViewById(R.id.says_text)
    private val payoff: View = root.findViewById(R.id.done_payoff)
    private val sentence: TextView = root.findViewById(R.id.done_sentence)
    private val meaning: TextView = root.findViewById(R.id.done_meaning)
    private val phrases: LinearLayout = root.findViewById(R.id.done_phrases)
    private val remember: View = root.findViewById(R.id.done_remember)
    private val rememberList: TextView = root.findViewById(R.id.done_remember_list)
    private val calmLine: View = root.findViewById(R.id.done_calm)
    private val rating: RatingBox = root.findViewById(R.id.done_rating)
    private val seeMain: View = root.findViewById(R.id.done_see_main)

    init {
        // 2. Connect the clicks.
        seeMain.setOnClickListener({ actions.seeNewPhrases() })
        rating.onRate = { answer -> actions.rate(answer) }
        rating.onSkip = { actions.skipRating() }
    }

    /** 3. Draws [state] (only while the check-in is done). */
    fun show(state: CheckInState) {
        val bar = state.bar
        if (bar !is InputBar.Done) {
            return
        }
        // A check-in with a safety note in any card is calm (idle, never happy) and keeps nothing in the profile.
        val calm = hasSafetyNote(state.chat)
        if (calm) {
            showStep(header, context, context.getString(R.string.checkin_title_finished), FlowStep.PRACTICE, null)
            saysText.setText(R.string.gallito_phrases_ready)
        } else {
            showStep(header, context, context.getString(R.string.checkin_title_done), FlowStep.PRACTICE, null)
            saysText.setText(R.string.checkin_done_says)
        }

        // "Now you can say it": the sentence, its meaning and the key phrases (without their tags).
        val said = bar.payoff
        phrases.removeAllViews()
        if (said == null) {
            payoff.visibility = View.GONE
            sentence.text = null
            meaning.text = null
        } else {
            payoff.visibility = View.VISIBLE
            // The keyword colors: the talk's phrases and the kept ones inside the sentence, the learned words in its
            // meaning.
            sentence.text = targetText(context, said.sentence, state.highlights, true)
            meaning.text = ownText(context, said.meaning, state.highlights)
            for (line in said.phrases) {
                val row = LayoutInflater.from(context).inflate(R.layout.row_key_phrase, phrases, false)
                row.findViewById<TextView>(R.id.key_target).text = targetText(context, line.target, state.highlights, true)
                row.findViewById<TextView>(R.id.key_meaning).text = ownText(context, line.meaning, state.highlights)
                row.findViewById<View>(R.id.key_tags).visibility = View.GONE
                phrases.addView(row)
            }
        }

        // "Gallito will remember": one fact per line, each starting with a capital letter.
        showIf(remember, !calm && bar.remember.isNotEmpty())
        // The first character only, by the rules of the app's language (it changes nothing in Chinese).
        val locale = context.resources.configuration.locales[0]
        val facts = ArrayList<String>()
        for (fact in bar.remember) {
            facts.add(withCapitalFirst(fact, locale))
        }
        rememberList.text = facts.joinToString("\n")
        showIf(calmLine, calm)
        rating.show(state.rating)
        // Gallito celebrates with a flight in the sky above the card (once per showing); never after a safety note. A big
        // moment comes instead: face to face, beaming (startled first on the learner's first check-in).
        val moment = bar.bigMoment
        if (calm) {
            gallito.show(GallitoMood.IDLE)
        } else {
            gallito.show(GallitoMood.HAPPY)
            if (moment != null) {
                bigMomentOnStage(gallito, moment, surprised = moment == BigMoment.FIRST_CHECK_IN)
            } else {
                celebrateOnStage(gallito)
            }
        }
    }

    // True when a situation, a conversation or a translation of [chat] has a safety note.
    private fun hasSafetyNote(chat: List<ChatItem>): Boolean {
        for (item in chat) {
            if (item is ChatItem.Situation && item.result.safetyNote.isNotBlank()) {
                return true
            }
            if (item is ChatItem.ConversationCard && item.result.safetyNote.isNotBlank()) {
                return true
            }
            if (item is ChatItem.Translation && item.safetyNote.isNotBlank()) {
                return true
            }
        }
        return false
    }

    // [text] with its first character in title case by the rules of [locale] ("" stays "").
    private fun withCapitalFirst(text: String, locale: Locale): String {
        if (text.isEmpty()) {
            return text
        }
        return text[0].titlecase(locale) + text.substring(1)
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
