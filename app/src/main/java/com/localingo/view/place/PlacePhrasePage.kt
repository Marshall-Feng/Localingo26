package com.localingo.view.place

// PlacePhrasePage.kt
//
// What this file does: it draws the phrase page of a visit to a place: one phrase at a time with its tag, its meaning,
// "Hear it", the way to say it (shown by a tap on the phrase), the reply to expect, the box to rehearse in with its
// soft tip, and the buttons that keep or skip it. It writes the position into the header of the screen. It decides
// nothing.
//
// How it fits: PlacePracticeScreen makes one and calls render while the state is on the PHRASES page. It draws the part
// place_practice_phrases.xml of the screen's layout.

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.place.PlacePracticeActions
import com.localingo.controller.place.PlacePracticeState
import com.localingo.model.app.TipKind
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.toneName
import com.localingo.view.ui.ownText
import com.localingo.view.ui.slantedText
import com.localingo.view.ui.targetText
import com.localingo.view.ui.targetTextInside

/** The phrase part of [root], drawn in [context], calling [actions]; the position goes into [header]. */
class PlacePhrasePage(
    root: View,
    private val context: Context,
    private val actions: PlacePracticeActions,
    private val header: AppHeader,
) {
    private val note: View = root.findViewById(R.id.place_note)
    private val noteText: TextView = note.findViewById(R.id.safety_note_text)
    private val tag: TextView = root.findViewById(R.id.place_tag)
    private val phrase: TextView = root.findViewById(R.id.place_phrase)
    private val meaning: TextView = root.findViewById(R.id.place_meaning)
    private val details: TextView = root.findViewById(R.id.place_details)
    private val hear: Button = root.findViewById(R.id.place_hear)
    private val keepKey: Button = root.findViewById(R.id.place_keep)
    private val noVoiceLine: TextView = root.findViewById(R.id.place_no_voice)
    private val replyBox: View = root.findViewById(R.id.place_reply_box)
    private val reply: TextView = root.findViewById(R.id.place_reply)
    private val box: EditText = root.findViewById(R.id.place_rehearse_box)
    private val tip: TextView = root.findViewById(R.id.place_tip)

    // Purely visual memory: the position of the phrase the rehearsal box was last emptied for.
    private var boxFor: Int = -1

    init {
        hear.setOnClickListener({ actions.hear() })
        phrase.setOnClickListener({ actions.toggleOpen() })
        root.findViewById<View>(R.id.place_rehearse_send).setOnClickListener({ actions.rehearse(box.text.toString()) })
        root.findViewById<View>(R.id.place_keep).setOnClickListener({ actions.keep() })
        root.findViewById<View>(R.id.place_skip).setOnClickListener({ actions.skip() })
    }

    /** Draws the phrase at [PlacePracticeState.index] of [state]; [name] is the place's name for the header. */
    fun render(state: PlacePracticeState, name: String) {
        // Nothing to draw when the position is past the set.
        if (state.index < 0 || state.index >= state.phrases.size) {
            return
        }
        val item = state.phrases[state.index]
        val position = state.index + 1
        val total = state.phrases.size
        // The main key keeps the phrase (it goes to Review) and its words say so; on the last phrase it also ends
        // the visit.
        if (position >= total) {
            keepKey.setText(R.string.place_keep_finish)
        } else {
            keepKey.setText(R.string.place_keep_it)
        }
        header.show(context.getString(R.string.place_practice_caption), name,
            context.getString(R.string.place_position, position, total), position, total)

        // The safety note, only when the set has one.
        if (state.note.isBlank()) {
            note.visibility = View.GONE
        } else {
            note.visibility = View.VISIBLE
        }
        noteText.text = state.note

        // The tag: the tone in words, or the phrase's job when it has no tone.
        val version = item.current
        if (version.tone.isEmpty()) {
            tag.text = item.function
        } else {
            tag.text = toneName(context, version.tone)
        }
        if (tag.text.isNullOrEmpty()) {
            tag.visibility = View.GONE
        } else {
            tag.visibility = View.VISIBLE
        }
        // The keyword colors: a kept phrase inside this one, the learned words in its meaning.
        phrase.text = targetText(context, item.text, state.highlights, true)
        meaning.text = ownText(context, item.meaning, state.highlights)

        // "Hear it": hidden for a language the phone has no name for. With no offline voice the key gives way to a
        // line that says so (a key that can never work would invite a tap that does nothing); while the voice is
        // getting ready the key is off and says so.
        val noVoice = state.voiceTag != null && !state.voiceAvailable && !state.voiceStarting
        if (state.voiceTag == null || noVoice) {
            hear.visibility = View.GONE
        } else {
            hear.visibility = View.VISIBLE
        }
        if (noVoice) {
            noVoiceLine.visibility = View.VISIBLE
        } else {
            noVoiceLine.visibility = View.GONE
        }
        hear.isEnabled = state.voiceAvailable
        if (state.voiceAvailable) {
            hear.setText(R.string.place_hear)
        } else {
            hear.setText(R.string.place_hear_starting)
        }

        // A tap on the phrase shows how to say it (a silent rehearsal).
        if (state.open && version.pronunciation.isNotBlank()) {
            details.visibility = View.VISIBLE
        } else {
            details.visibility = View.GONE
        }
        // How to say it is slanted with the keyword colors on, so it never reads as the meaning.
        details.text = slantedText(context.getString(R.string.place_pronunciation, version.pronunciation), state.highlights)

        // The reply to expect, when the phrase has one.
        if (item.likelyReply.isBlank()) {
            replyBox.visibility = View.GONE
        } else {
            replyBox.visibility = View.VISIBLE
        }
        reply.text = targetTextInside(context, context.getString(R.string.practice_quoted, item.likelyReply),
            item.likelyReply, state.highlights)

        // The rehearsal box is emptied for each new phrase.
        if (boxFor != state.index) {
            box.setText("")
            boxFor = state.index
        }
        renderTip(state)
    }

    // The soft tip of the last rehearsal: never "wrong", only how close it was.
    private fun renderTip(state: PlacePracticeState) {
        val rehearsal = state.rehearsal
        if (rehearsal == null) {
            tip.visibility = View.GONE
            tip.text = ""
            return
        }
        tip.visibility = View.VISIBLE
        tip.text = when (rehearsal.tip) {
            TipKind.SAME -> context.getString(R.string.place_tip_same)
            TipKind.CLOSE -> context.getString(R.string.place_tip_close, rehearsal.expected)
            TipKind.OTHER -> context.getString(R.string.place_tip_other, rehearsal.expected)
        }
    }
}
