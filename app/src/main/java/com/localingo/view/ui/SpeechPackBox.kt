package com.localingo.view.ui

// SpeechPackBox.kt
//
// What this file does: it is what a screen shows in place of the mic when the phone's speech recognizer lacks the
// language's speech pack, as one card: "Speech pack needed", a line that says the phone fetches it once and the voice
// stays on the phone, and the button "Get the speech pack for <language>", which becomes "Getting the speech pack..."
// (dimmed) while the phone fetches it. With the Settings switch "Use the internet" off the button reads "Turn on the
// internet" (a tap turns the switch on; the card then offers the pack) and the line says why (or to type). It draws a PackOffer and decides nothing: the tap goes to onGet. It is hidden
// when there is nothing to offer.
//
// How it fits: the check-in and the practice show it; a screen can add a button beside the pack's with buttons. The
// offer comes from the controller's VoiceOffers.kt.

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.core.PackOffer

/**
 * The speech pack card, in the style Card. "@JvmOverloads" makes the two constructors Android uses (with and without
 * [attrs], the attributes of a layout).
 */
class SpeechPackBox @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs, 0, R.style.Card) {

    private val button: Button
    private val note: TextView

    /** The row of buttons at the bottom of the card, which a screen can add to. */
    val buttons: ButtonRow

    /** Called when the learner presses "Get the speech pack". */
    var onGet: (() -> Unit)? = null

    init {
        View.inflate(context, R.layout.ui_speech_pack, this)
        buttons = findViewById(R.id.pack_buttons)
        button = findViewById(R.id.pack_button)
        note = findViewById(R.id.pack_note)
        button.setOnClickListener({ tellGet() })
    }

    // Tells onGet, when it listens.
    private fun tellGet() {
        val listener = onGet
        if (listener != null) {
            listener()
        }
    }

    /**
     * Shows [offer] for the language called [language] (its saved name, such as "English"); hides the box for
     * PackOffer.NONE.
     */
    fun show(offer: PackOffer, language: String) {
        if (offer == PackOffer.NONE) {
            visibility = GONE
        } else {
            visibility = VISIBLE
        }
        button.isEnabled = offer == PackOffer.GET || offer == PackOffer.INTERNET_OFF
        if (offer == PackOffer.GETTING) {
            button.text = context.getString(R.string.voice_pack_getting)
        } else if (offer == PackOffer.INTERNET_OFF) {
            button.text = context.getString(R.string.voice_pack_turn_on_internet)
        } else {
            // The language's name in lower case, as it stands inside a sentence.
            val name = languageDisplayName(context, language, inSentence = true)
            button.text = context.getString(R.string.voice_pack_get, name)
        }
        // With the internet switch off the pack cannot be fetched: the line says where to turn it on instead of how the
        // pack arrives.
        if (offer == PackOffer.INTERNET_OFF) {
            note.text = appText(context, R.string.voice_pack_internet_off)
        } else {
            note.setText(R.string.voice_pack_note)
        }
    }
}
