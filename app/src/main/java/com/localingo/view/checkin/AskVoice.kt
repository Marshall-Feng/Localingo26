package com.localingo.view.checkin

// AskVoice.kt
//
// What this file does: it draws the microphone of the first page of the check-in: its words, the text heard so far,
// or why the last hold gave no text; the speech pack of the language is offered in its place while the phone lacks
// it. It sends the holds of the microphone to the presenter.
//
// How it fits: AskPage makes one for its speech pack card (ask_pack), its heard line (ask_heard) and its mic dock
// (ask_mic).

import android.content.Context
import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.checkin.CheckInActions
import com.localingo.controller.checkin.CheckInState
import com.localingo.controller.checkin.InputBar
import com.localingo.controller.core.PackOffer
import com.localingo.controller.core.Voice
import com.localingo.view.core.voiceErrorText
import com.localingo.view.ui.MicDock
import com.localingo.view.ui.SpeechPackBox

/** The microphone inside [root], with the words of [context], calling [actions]. */
class AskVoice(root: View, private val context: Context, actions: CheckInActions) {

    private val pack: SpeechPackBox = root.findViewById(R.id.ask_pack)
    private val heard: TextView = root.findViewById(R.id.ask_heard)
    private val mic: MicDock = root.findViewById(R.id.ask_mic)

    init {
        mic.onHold = { actions.holdStart() }
        mic.onRelease = { actions.holdEnd() }
        // The heard line shows the words heard so far: Gallito's close-up keeps it readable.
        mic.heardWords = heard
        pack.onGet = { actions.getSpeechPack() }
    }

    /** Draws the microphone for [state]; [offered] is true while the learner may speak. */
    fun render(state: CheckInState, offered: Boolean) {
        val voice = state.voice
        // The speech pack is offered while the learner may speak, and on the question page.
        if (offered || state.bar is InputBar.Typing) {
            pack.show(state.pack, state.packLanguage)
        } else {
            pack.show(PackOffer.NONE, state.packLanguage)
        }
        if (offered && state.pack == PackOffer.NONE) {
            mic.visibility = View.VISIBLE
        } else {
            mic.visibility = View.GONE
        }

        // The mic's words: getting ready (before the recognizer listens), "release" while listening, else "hold".
        val label: Int
        if (voice is Voice.Listening && voice.startedAt == null) {
            label = R.string.voice_starting
        } else if (voice is Voice.Listening) {
            label = R.string.voice_listening
        } else {
            label = R.string.voice_tap_to_talk
        }
        // The phone really listens once the recognizer is ready: then Gallito comes close.
        val hearing = voice is Voice.Listening && voice.startedAt != null
        mic.show(voice is Voice.Listening, context.getString(label), true, hearing)

        // The line under it: the text heard so far, or why the last hold gave no text.
        var text: String? = null
        if (offered && voice is Voice.Listening && voice.partial.isNotEmpty()) {
            text = voice.partial
        } else if (offered && voice is Voice.Failed) {
            text = voiceErrorText(context, voice.error)
        }
        if (text == null) {
            heard.visibility = View.GONE
        } else {
            heard.visibility = View.VISIBLE
        }
        heard.text = text
    }
}
