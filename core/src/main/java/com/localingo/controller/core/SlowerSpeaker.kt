package com.localingo.controller.core

// SlowerSpeaker.kt
//
// What this file does: it is the one place where the Settings switch "Hear it slower" is kept. Before every "Hear it"
// it tells the phone's speaker whether to read slower (three quarters of the phone's own speed) or at the phone's own
// speed.
//
// How it fits: the app services (AppServices) put a SlowerSpeaker in front of the phone's Speaker, so a presenter calls
// services.speaker.speak(...) and never asks about the switch itself, the same way GatedHaptics keeps the switch
// "Vibration".

/**
 * The phone's speaker [inner] behind the switch. [slower] says whether the switch "Hear it slower" is on now; it is
 * asked at every speak, so a change applies at once. Everything else is the phone's speaker's own answer.
 */
class SlowerSpeaker(private val slower: () -> Boolean, private val inner: Speaker) : Speaker {

    override fun status(tag: String): VoiceStatus {
        return inner.status(tag)
    }

    override fun setOnChange(listener: (() -> Unit)?) {
        inner.setOnChange(listener)
    }

    override fun speak(text: String, tag: String) {
        // The speed first, then the words, so the words are read at the speed the switch says now.
        inner.setSlower(slower())
        inner.speak(text, tag)
    }

    override fun setSlower(slower: Boolean) {
        inner.setSlower(slower)
    }
}
