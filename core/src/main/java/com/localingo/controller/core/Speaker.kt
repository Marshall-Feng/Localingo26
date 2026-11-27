package com.localingo.controller.core

// Speaker.kt
//
// What this file does: it declares the phone's text-to-speech as the plain-Kotlin code sees it ("Hear it" reads a
// phrase aloud), and whether the phone can speak a language.
//
// How it fits: this is a port. The controller is plain Kotlin and cannot call Android, so it declares what it needs
// here and the view (view/platform) fills it in with Android's text-to-speech. The app services (AppServices) hold the
// one Speaker and listen to its changes. Every function is called on the main thread, and every callback is called on
// it too.

/** Whether the phone can speak a language: its speech engine is still starting, it can speak it, or it cannot. */
enum class VoiceStatus { STARTING, READY, NONE }

/** Reading a phrase aloud ("Hear it"). Only on a tap, never by itself. [tag] is a language tag such as "es-MX". */
interface Speaker {

    /**
     * Whether the phone can speak the language [tag]: STARTING while its speech engine starts (the first seconds after
     * the app starts; the answer then changes by itself, see setOnChange), READY when it can, else NONE.
     */
    fun status(tag: String): VoiceStatus

    /** True when the phone can speak the language [tag] now. When false, the screen does not offer "Hear it". */
    fun available(tag: String): Boolean {
        return status(tag) == VoiceStatus.READY
    }

    /**
     * Gives the function to call, on the main thread, when the status may have changed (the engine became ready); null
     * takes it back. Nothing by default.
     */
    fun setOnChange(listener: (() -> Unit)?) {
    }

    /** Reads [text] aloud in the language [tag]. A call while something is being read replaces it. */
    fun speak(text: String, tag: String)

    /**
     * Sets whether the next speak reads slower ([slower] true: at three quarters of the phone's own speed) or at the
     * phone's own speed. The app services call it before every speak (SlowerSpeaker). Nothing by default.
     */
    fun setSlower(slower: Boolean) {
    }
}
