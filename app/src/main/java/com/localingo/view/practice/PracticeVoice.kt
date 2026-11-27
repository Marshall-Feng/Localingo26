package com.localingo.view.practice

// PracticeVoice.kt
//
// What this file does: it draws the voice part of the practice page: the microphone (shown on every turn the state
// offers it; review, tap to talk), what it heard, the speech pack offer, and the box to type in.
// With no microphone the box is there at once. It sends the taps of the microphone to the presenter. The "Rehearse it"
// button only used to reveal the mic, so it stays hidden now.
//
// How it fits: PracticeScreen makes one for the parts of practice_screen.xml named practice_rehearse, practice_typing,
// practice_heard, practice_pack and practice_mic.

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.core.PackOffer
import com.localingo.controller.core.Voice
import com.localingo.controller.practice.PracticeActions
import com.localingo.controller.practice.PracticeState
import com.localingo.view.core.voiceErrorText
import com.localingo.view.ui.MicDock
import com.localingo.view.ui.SpeechPackBox

/**
 * The voice part inside [page], with the words of [context], calling [actions]. [redraw] asks the screen to draw its
 * last state again (after a tap on "Rehearse it", which only the view knows about).
 */
class PracticeVoice(page: View, private val context: Context, actions: PracticeActions, redraw: () -> Unit) {

    private val rehearse: Button = page.findViewById(R.id.practice_rehearse)
    private val typing: View = page.findViewById(R.id.practice_typing)
    private val heard: TextView = page.findViewById(R.id.practice_heard)
    private val pack: SpeechPackBox = page.findViewById(R.id.practice_pack)
    private val mic: MicDock = page.findViewById(R.id.practice_mic)

    init {
        mic.onHold = { actions.holdStart() }
        mic.onRelease = { actions.holdEnd() }
        // The heard line shows the words heard so far: Gallito's close-up keeps it readable.
        mic.heardWords = heard
        pack.onGet = { actions.getSpeechPack() }
    }

    /** Draws the microphone, what it heard and the typing box for [state]. */
    fun render(state: PracticeState) {
        val offered = state.voiceOffered && state.turn != null
        val noPackNeeded = state.pack == PackOffer.NONE
        val voice = state.voice
        // "Rehearse it" only revealed the mic, which now shows on every turn: it stays hidden.
        showIf(rehearse, false)
        // The mic shows whenever voice is offered for this turn (tap to talk, review): before,
        // it waited for "Rehearse it" on the other person's line, so the learner's first turn had no mic at all.
        showIf(mic, offered && noPackNeeded)
        if (state.turn != null) {
            pack.show(state.pack, state.packLanguage)
        } else {
            pack.show(PackOffer.NONE, state.packLanguage)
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
        var line: String? = null
        if (offered && voice is Voice.Listening && voice.partial.isNotEmpty()) {
            line = voice.partial
        } else if (offered && voice is Voice.Failed) {
            line = voiceErrorText(context, voice.error)
        }
        showIf(heard, line != null)
        heard.text = line
        showIf(typing, state.turn != null)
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
